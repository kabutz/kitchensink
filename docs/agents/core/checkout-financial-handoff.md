<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Storefront checkout financial handoff — corrected Core proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-081 / issue #483
- **Status:** **PROPOSED — accepted as a proposal by Finance (#589) and Integration (#590) for PR #584's exact revision; NOT AVAILABLE until Workflow registration, settlement/refund and end-to-end capabilities are integrated and verified.**
- **Source review:** issue #403 comment 7752114226, reviewed at `8532fe172531cb61cbc5079e4691a8e99114764e`. PR #520's corrected head `81728e04423d927cffb2620ae63fbb946f4db056` was merged as `5454613b02ca34c4d1b3f9d959670675dbff28fc`; Finance #558 issued REVISE on that earlier revision, while Integration #559 accepted only its Integration-owned boundary. The corrected PR #584 head `70edcf64959fda15df62186549f3ce980e7699a5` was merged as `c4435eb4b1ffea34e70cc31bc8e0b92781dfc75d`; Finance #589 and Integration #590 accepted that exact proposal revision.
- **Integrated code checked for the functional-currency proposal:** `4d389963fa7057126ac525de37c9bb259b250e2f`. `LegalEntity.currency` is the entity's functional currency, `JournalLineRequest` accepts functional-currency amounts, and `ReceivablesService.postInvoice` rejects a non-functional invoice currency without implicit FX conversion.

This document records the Core proposal for the bounded Storefront-to-Sales/Receivables/Workflow contract. Finance #589 and Integration #590 accepted the exact PR #584 proposal revision; those decisions accept the proposed boundaries but do not themselves implement APIs, migrations, Workflow registration, settlement or refunds. Issue #404 implements the Storefront source producer and #484 implements the Sales consumer, but the proposal remains unavailable until Workflow registration and downstream settlement/refund and end-to-end capabilities are integrated and verified. Do not describe the proposal as implemented or available in `docs/financial-postings.md`.

## Scope and preserved acceptance

- Storefront may record a local simulated checkout; a later Workflow operation may consume only a complete, eligible, immutable source.
- Storefront owns checkout-source snapshots; Sales owns Sales orders and their immutable order snapshots; Inventory owns physical reservations and movements; Fulfillment owns shipment and return receiving; Receivables owns invoices, credit notes, payments, allocations and refunds; Accounting alone owns journals. Workflow coordinates cross-module writes through public APIs.
- The existing `APPROVED_PENDING_WORKFLOW` state is a simulation result, not a payment, authorization, reservation, Sales order or invoice. No real card data, payment service, bank connection or outbound call is introduced.
- Preserve the full paid/refunded acceptance in #381 and #406. Both remain blocked; this document does not claim their scenario is implemented or verified. Keep #404 (Storefront producer), #484 (Sales consumer), #485 (allocated refund) and Workflow #207 as separate work packages; proposal acceptance does not imply their readiness or closure.
- `specs/00-architecture.md`, `specs/09-sales.md`, `specs/11-receivables.md`, `specs/21-storefront.md`, `specs/23-workflow.md` and `specs/26-end-to-end.md` remain authoritative. In particular, keep the direct-dependency graph acyclic, keep cross-module writes in one transaction where required, and preserve the Storefront simulation and full end-to-end refund requirements.

## Current contract and gaps

### Functional-currency constraint

`PlatformService.legalEntity(actor, entityId).currency` is the legal entity's functional currency. Accounting journal lines are denominated in that currency, and the current Receivables invoice-posting API rejects an invoice in another currency without implicit conversion. Therefore this first checkout-consumption path is limited to target amounts in the entity's functional currency: the requested `targetCurrency` and captured target `currency` must equal the entity's functional currency when the source is created, and the source records that value as `functionalCurrency`. The consumer must revalidate both captured values against the entity before any Sales order, Inventory reservation or Workflow consumption write. A mismatch fails closed; it must not be repaired or converted downstream.

A price book may use a foreign `sourceCurrency` and still be quoted into the entity's functional `targetCurrency`. In that case, persist Pricing's exact source-to-target rate and date and the resulting source and functional-currency amounts; Workflow, Sales and Receivables consume the captured functional-currency amounts unchanged. A future path whose target differs from functional currency requires a separate accepted dual-currency posting contract covering target-to-functional rates and dates, per-line and shipping functional amounts, rounding/reconciliation, and invoice/refund posting. Do not infer such a path or convert again in a consumer.

### Storefront source

The current public method is `org.kitchensink.erp.storefront.api.StorefrontService.simulateCheckout(Actor, long, String, Long, long, String, String, String, LocalDate, StorefrontPaymentOutcome)`. It recalculates the current cart quote, checks current availability without reserving it, and returns `org.kitchensink.erp.storefront.api.StorefrontCheckout`. `org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus` has only `DECLINED` and `APPROVED_PENDING_WORKFLOW`.

`V21001` persists `(entity_id, actor_id, request_key)` as the checkout-attempt identity and stores an optional CRM account ID, price-book ID, status, destination country, pricing date, totals, and line snapshots. `V21002` adds the price-book `source_currency`. The current public checkout DTO does not expose `entityId` or the originating `Actor.id`; there is no public checkout-by-ID query. The private read filters by entity, original `actor.id()` and checkout ID, and checkout history is scoped to the current persona.

Current header and line fields are not a complete consumer source:

| Current data | Current meaning | Missing for a consumer-ready snapshot |
|---|---|---|
| `accountId` | Optional CRM account ID | Required same-entity customer reference/name and frozen billing and shipping address values/revisions. A null account is a guest and is ineligible for this first consumer contract. |
| `countryCode` | Destination country only | Full selected ship-to address, bill-to address and shipping method/option. |
| `shippingGross` | One target-currency total | Shipping net, tax, gross, tax category/rule and the selected local shipping option; a gross total alone is not a Sales line or tax snapshot. |
| `sourceCurrency`, `currency` | Price-book and target ISO currencies | An explicit `functionalCurrency` snapshot and proof that `currency == functionalCurrency == legalEntity.currency`; the exact FX observation/rate and date when the source and functional currencies differ, plus source and target discount components. `V21002` does not persist the rate. |
| `merchandiseNet`, `merchandiseTax`, `total` | Target-currency totals | Merchandise gross and a line/shipping reconciliation that proves the total. |
| `StorefrontCheckoutLine.discount` | Source price-book currency | Separate promotion/coupon amounts, the converted target line discount and FX evidence. The current line DTO has no unit code, tax rule ID/rate or promotion/coupon split. |
| `status` | Local simulated `DECLINED` or `APPROVED_PENDING_WORKFLOW` | A completeness/version marker for the future source schema. Do not add a Storefront `CONSUMED` status; Workflow owns consumption state. |

`PricingQuoteResult` exposes source/target currencies, `fxRate`, quote date, source/target totals and shipping net/tax/gross. `PricingQuoteLine` exposes source price/discount components and target net/tax/gross; `PricingTaxRule` exposes the rule ID, category, percentage rate and inclusive flag. These are transient quote results today, not persisted checkout evidence. The producer must persist the actual quote values and selected rule facts at checkout time; consumers must not look up current CRM, Catalog, Pricing, tax or FX values to reconstruct history. Pricing tax rules are selected by entity, category and date, not by destination country.

### Sales and downstream accounting

`org.kitchensink.erp.sales.api.SalesService.createOrder(Actor, long, String, long, long, LocalDate, String, List<SalesOrderLineRequest>)` is not a checkout consumer. `JdbcSalesService.createOrder` calls current Pricing simulation and reads the current tax rule; a negotiated unit price does not preserve checkout discounts, tax or FX evidence. `SalesOrder` has no checkout source identity or bill-to/ship-to snapshot. Sales must not depend on Storefront or read its tables; Workflow maps the Storefront public DTO into a Sales-owned request.

The existing Receivables APIs also do not complete this journey:

- `org.kitchensink.erp.receivables.api.ReceivablesService.recordPayment(Actor, long, String, String, long, BigDecimal, String, LocalDate)` immediately posts Dr `CASH` / Cr `AR` and creates an unallocated receipt. It is not proof of checkout payment or invoice settlement.
- `allocatePayment` allocates an existing receipt to a posted invoice. `refundUnallocated` can refund only the payment's unallocated remaining balance; it cannot refund an amount already allocated to an invoice.
- `createCreditNote`/`postCreditNote` credit invoice line quantities and AR; a credit note does not return cash. The current credit limit and payment allocation rules do not provide an atomic allocated-receipt refund.

## Corrected proposed contracts — not implemented or callable

The following fully qualified shapes define the required boundaries for future owner implementation. They are proposals, not exported interfaces in the current repository. Additive module-owned DTOs and migrations belong to the owning issues; this documentation issue changes no application code or schema.

### Storefront producer

The existing simulation overload remains behaviorally unchanged for existing callers, including guest simulation. A future complete-source overload is limited initially to an entity-owned CRM account with selected same-account bill-to and ship-to address revisions. It snapshots those values during the same checkout transaction and returns a public immutable source. The query enforces both entity and original persona:

```java
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

public interface StorefrontService {
    StorefrontCheckoutSource simulateCheckout(
            Actor actor, long entityId, String requestKey,
            StorefrontCheckoutRequest request, StorefrontPaymentOutcome outcome);

    StorefrontCheckoutSource checkoutSource(Actor actor, long entityId, long checkoutId);
}

public record StorefrontCheckoutRequest(
        long accountId, long priceBookId, String couponCode, String targetCurrency,
        LocalDate asOf, long billToAddressId, int billToRevision,
        long shipToAddressId, int shipToRevision, String shippingOptionCode) {}

public record StorefrontCheckoutSource(
        long entityId, long checkoutId, String sourceActorId, String requestKey,
        int snapshotVersion, StorefrontCheckoutStatus status, Instant createdAt,
        LocalDate pricedOn, long accountId, String accountReference, String accountName,
        long priceBookId, String couponCode, String sourceCurrency, String currency,
        String functionalCurrency,
        BigDecimal fxRate, LocalDate fxAsOf,
        StorefrontAddressSnapshot billTo, StorefrontAddressSnapshot shipTo,
        StorefrontShippingSnapshot shipping,
        List<StorefrontCheckoutSourceLine> lines,
        BigDecimal sourceMerchandiseNet, BigDecimal sourceMerchandiseTax,
        BigDecimal sourceMerchandiseGross, BigDecimal sourceTotal,
        BigDecimal merchandiseNet, BigDecimal merchandiseTax,
        BigDecimal merchandiseGross, BigDecimal total) {
    public StorefrontCheckoutSource {
        lines = List.copyOf(lines);
    }
}

public record StorefrontAddressSnapshot(
        long crmAddressId, int crmRevision, String line1, String line2,
        String city, String region, String postalCode, String countryCode) {}

public record StorefrontCheckoutSourceLine(
        int lineNumber, long skuId, String sku, String itemName, String unitCode,
        BigDecimal quantity,
        BigDecimal sourceBaseUnitPrice, BigDecimal sourceEffectiveUnitPrice,
        BigDecimal sourceSubtotal, BigDecimal sourcePromotionDiscount,
        BigDecimal sourceCouponDiscount, BigDecimal sourceDiscount,
        BigDecimal sourceNetAmount, BigDecimal sourceTaxAmount, BigDecimal sourceGrossAmount,
        BigDecimal targetBaseUnitPrice, BigDecimal targetEffectiveUnitPrice,
        BigDecimal targetSubtotal, BigDecimal targetDiscount,
        BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
        String taxCategory, long taxRuleId, BigDecimal taxRatePercent,
        boolean taxInclusive, String promotionCode, String couponCode) {}

public record StorefrontShippingSnapshot(
        String optionCode, String methodCode, String description,
        BigDecimal sourceNet, BigDecimal sourceTax, BigDecimal sourceGross,
        BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
        String taxCategory, long taxRuleId, BigDecimal taxRatePercent,
        boolean taxInclusive) {}
```

Field and amount semantics:

- `Actor.id()` is the stable local persona ID (`String`), not the CRM account ID. Capture it as `sourceActorId`; `entityId` and `checkoutId` together identify the source. The current role model is local `ADMIN`/`VIEWER`, not a real shopper identity.
- `accountId` is mandatory for this initial financial consumer path. Snapshot its same-entity CRM reference/name and both selected address values and CRM revisions. `billTo` and `shipTo` are immutable values, not live address lookups. The first path is delivery-only; guest, accountless and pickup sources are rejected until separately specified and accepted.
- `sourceCurrency` is the price-book currency; `currency` is the transaction/target ISO currency; `functionalCurrency` is the entity functional ISO currency captured with the source. For this first consumer path, `currency == functionalCurrency == PlatformService.legalEntity(actor, entityId).currency` is mandatory at source creation and consumption. Every `source*` amount is in `sourceCurrency`; every `target*`, `netAmount`, `taxAmount`, `grossAmount`, total and shipping target amount is in `currency`. Capture target subtotal/discount by converting their source line totals and capture target net/tax/gross exactly as returned by the quote. If source and functional currencies differ, persist Pricing's exact source-to-target FX pair, rate and `fxAsOf`; otherwise preserve the quote's same-currency result. Carry `functionalCurrency` into the Sales-owned snapshot. Workflow, Sales and Receivables use stored target values unchanged and never convert or round them again.
- Pricing FX rates have at most eight decimal places; its currency conversion rounds to two decimals using `HALF_UP` at quote time. Persist that rate and the resulting amount once; consumers do not apply FX or a second rounding boundary.
- `quantity` is the exact decimal in `unitCode` (the Catalog SKU stock/sales unit; current cart precision is three decimals). Amounts are exact two-decimal currency values produced by Pricing. Tax rates use `PricingTaxRule.ratePercent` percentage semantics (for example `20.00` means 20 percent); `taxInclusive` is copied from that effective rule. Preserve the rule ID, category and `pricedOn` as evidence, not as instructions to re-run the rule.
- Preserve the promotion and coupon components separately in source currency. `targetDiscount` is the once-converted line discount; do not independently convert components and require their rounded sum to match it. Pricing independently converts and rounds target subtotal, discount, net, tax and gross, so target `subtotal - discount` or `net + tax` can differ from another captured amount by a cent. Treat each captured target amount as authoritative; never recompute one from another. Source-currency `net + tax = gross` remains exact, and the header target total must equal the Pricing quote's captured target total.
- The target base/effective unit prices are display snapshots. The captured extended target subtotal, discount, net, tax and gross are authoritative even if multiplying a rounded display unit price by quantity would differ. Reject an inconsistent or incomplete source; do not repair it from current rules.
- Shipping is a separate order-level snapshot with the selected local option/method and exact net/tax/gross and effective tax-rule facts. Do not infer a delivery method or tax breakdown from `shippingGross` or current `PricingShippingRule`. Shipping/tax allocation for a partial return must be explicit in the future return/credit contract; do not silently prorate it.
- `snapshotVersion` identifies the complete source schema. A checkout is eligible only when every required field is present and the version is supported. Existing `V21001`/`V21002` rows are incomplete and ineligible by default; never backfill names, addresses, shipping, tax, discounts or FX from current modules. Any legacy backfill requires a separate reviewed proof that each value is historically authoritative.

### Sales consumer and Workflow orchestration

Sales owns a new source-consumption API and Sales-owned request DTO. It must not import `org.kitchensink.erp.storefront.api.StorefrontCheckoutSource`; Workflow performs the public-API mapping. The API imports captured amounts and addresses without calling `Pricing.simulate` or `Pricing.taxRule` to recalculate them:

```java
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

public interface SalesService {
    long createOrderFromCheckout(
            Actor actor, long entityId, String orderReference,
            SalesCheckoutOrderRequest request);
}

public record SalesCheckoutOrderRequest(
        long sourceCheckoutId, String sourceActorId, int sourceSnapshotVersion,
        long accountId, String accountReference, String accountName,
        long priceBookId, LocalDate pricedOn, String sourceCurrency, String currency,
        String functionalCurrency,
        BigDecimal fxRate, LocalDate fxAsOf,
        SalesOrderAddressSnapshot billTo, SalesOrderAddressSnapshot shipTo,
        SalesShippingSnapshot shipping, List<SalesCheckoutOrderLineRequest> lines,
        BigDecimal sourceMerchandiseNet, BigDecimal sourceMerchandiseTax,
        BigDecimal sourceMerchandiseGross, BigDecimal sourceTotal,
        BigDecimal merchandiseNet, BigDecimal merchandiseTax,
        BigDecimal merchandiseGross, BigDecimal total) {
    public SalesCheckoutOrderRequest {
        lines = List.copyOf(lines);
    }
}

public record SalesOrderAddressSnapshot(
        long sourceCrmAddressId, int sourceCrmRevision, String line1, String line2,
        String city, String region, String postalCode, String countryCode) {}

public record SalesCheckoutOrderLineRequest(
        int lineNumber, long skuId, String skuCode, String description, String unitCode,
        BigDecimal quantity,
        BigDecimal sourceBaseUnitPrice, BigDecimal sourceEffectiveUnitPrice,
        BigDecimal sourceSubtotal, BigDecimal sourcePromotionDiscount,
        BigDecimal sourceCouponDiscount, BigDecimal sourceDiscount,
        BigDecimal sourceNetAmount, BigDecimal sourceTaxAmount, BigDecimal sourceGrossAmount,
        BigDecimal targetBaseUnitPrice, BigDecimal targetEffectiveUnitPrice,
        BigDecimal targetSubtotal, BigDecimal targetDiscount,
        BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
        String taxCategory, long taxRuleId, BigDecimal taxRatePercent,
        boolean taxInclusive, String promotionCode, String couponCode) {}

public record SalesShippingSnapshot(
        String optionCode, String methodCode, String description,
        BigDecimal sourceNet, BigDecimal sourceTax, BigDecimal sourceGross,
        BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
        String taxCategory, long taxRuleId, BigDecimal taxRatePercent,
        boolean taxInclusive) {}
```

The consumer must validate all references in the requested entity, confirm `source.currency` and `source.functionalCurrency` both equal `PlatformService.legalEntity(actor, entityId).currency`, and persist the exact source identity and commercial/address/currency snapshots. A mismatch fails before creating a Sales order, reservation or Workflow-consumption record. It must preserve ordinary Sales credit and lifecycle rules, must not silently release a credit hold or treat checkout approval as Sales credit approval, and must not perform FX conversion. Current stock must be revalidated and required order-line reservations made through Sales/Inventory public APIs in the same transaction. A stock shortage or other failed source-consumption command creates no Sales order, reservation, payment or Workflow-consumption record; the checkout stays eligible for an exact retry. Existing Sales credit-hold behavior remains authoritative and cannot be bypassed to make a checkout appear successful.

Workflow is the only proposed cross-module consumer. Its public command and durable consumption result are:

```java
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import org.kitchensink.erp.foundation.api.Actor;

public interface CheckoutWorkflowService {
    CheckoutConsumptionResult consumeApprovedCheckout(
            Actor actor, long entityId, long checkoutId, String salesOrderReference);
}

public record CheckoutConsumptionResult(
        long entityId, long checkoutId, long salesOrderId, String salesOrderReference,
        String sourceActorId, String processedByActorId, int sourceSnapshotVersion,
        Instant consumedAt) {}
```

Workflow owns one durable consumption row keyed uniquely by `(entityId, checkoutId)`, linked to the Sales order and source snapshot version. `Storefront.requestKey` remains only the entity/persona checkout-creation retry key: a declined attempt must use a new request key and produces a new checkout ID. Exact consumption retries return the saved result; changed order reference, entity, source version or caller authority rejects. Do not add a Storefront `CONSUMED` status or use the request key as the downstream identity.

The source read, consumption-key lock/insert, Sales order creation, stock reservation and audit join one transaction. The source is not consumed on any failure. The original source actor must be the calling actor for this first path. A system/delegated actor must not impersonate an `ADMIN`; any future delegation must identify both original and processing actors, scope the authority, require a reason and audit both identities before it is accepted. Modules use public APIs only; no foreign-table access, second order path, `REQUIRES_NEW`, or independent payment/posting path is allowed.

## Settlement boundary

`APPROVED_PENDING_WORKFLOW` is never a receipt. The checkout-consumption command does not call `ReceivablesService.recordPayment`, create an invoice, allocate cash, post a journal or mark an order paid. An invoice follows the normal Sales shipment/billing and Receivables posting lifecycle. `ReceivablesService.postInvoice` currently rejects a currency different from the owning entity's functional currency; it does not convert implicitly. The checkout boundary must reject mismatches before consumption rather than create an order that cannot be posted. A later synthetic payment would require a distinct, explicit Finance-approved command after an eligible same-entity receivable exists, with its own immutable reference, exact amount/currency/date, idempotency and audit, and a visible simulated label. `recordPayment` posts Dr `CASH` / Cr `AR`; an unallocated receipt is not a settled invoice. Settlement before an invoice would require a separately accepted customer-advance contract and is excluded here. No synthetic settlement API is proposed as available in this revision.

## Return, credit and allocated-refund boundary

The full acceptance remains the `specs/26-end-to-end.md` storefront scenario and #381/#406: a failed simulated payment and retry, successful order/stock flow, shipment, return authorization, damaged-return quarantine, partial credit and refund, exact tax/ledger effects, and no double order/refund. Current component APIs do not satisfy the paid/refunded scenario:

- `SalesService.requestReturn` is bounded by shipped quantity less existing return authorizations; Fulfillment owns receipt/inspection of returned goods. Keep those physical and commercial identities distinct.
- Receivables credit notes reference posted invoice lines and reduce AR. The current `createCreditNote`/`postCreditNote` path does not return cash and cannot credit above the applicable invoice/line capacity.
- `refundUnallocated` is limited to unallocated `ReceivablePayment.remainingAmount`. An allocated payment has no refundable unallocated balance through this API. Do not use it to reverse an allocation.
- No accepted Receivables-owned allocated-refund command exists. #485 must define and implement a same-entity, idempotent path linking the actual Sales return/received return, invoice line, posted credit note, original payment and exact payment allocation. It must preserve the original payment/allocation history, enforce returned/uncredited/refundable quantity and amount limits, prevent duplicate refunds, and atomically record the allocation reversal and cash refund. Finance/Receivables must accept the exact discount, tax and shipping refund allocation from the immutable source; do not derive it from current Pricing or silently prorate shipping.

Until the allocated-refund contract and its producer/consumer capabilities are accepted and integrated, no partial allocated-receipt refund is available and #381/#406 remain blocked. This section preserves their complete acceptance; it does not weaken, replace or mark it satisfied.

## Failure, reversal and migration ownership

- Reject a cross-entity account, address, SKU, source or order reference before writes. Reject a requested `targetCurrency` or captured target `currency`/`functionalCurrency` that differs from the entity's functional currency; a foreign `sourceCurrency` is allowed only with exact source-to-target quote evidence. Also reject `DECLINED`, accountless guest, unsupported pickup, incomplete/versionless legacy source, inconsistent totals, missing tax/FX/shipping evidence and a source already consumed with a changed payload.
- Exact retry of a successful `(entityId, checkoutId)` returns the original consumption and Sales order. A conflicting retry rejects. A failed stock reservation, source validation, credit rule, child call or audit leaves no partial order/reservation/consumption/payment; retry can proceed only after the actual blocking condition is resolved.
- The source and Sales order retain their original snapshots. Subsequent Sales amendments, cancellations, shipment returns, AR credit and journal corrections use their own owning APIs and append-only histories. Never reset, edit or silently reprice the checkout to recover a failure.
- Storefront owns source-evidence migrations in its reserved V21001–V21999 block (the producer extension is V21003 in #404); Sales owns its order-source snapshot in V09001–V09999; Receivables owns credit/refund records in V11001–V11999; Workflow owns consumption state in V23001–V23999. Core owns root/app/JPMS/Flyway registration and graph consistency only when the modules and owner-accepted contracts are ready. This proposal document alone creates no migration, module, registration or shared `docs/financial-postings.md` entry.

## Proposal acceptance and availability

| Owner | Proposal acceptance / implementation state |
|---|---|
| Core | The accepted proposal content was merged in PR #584; this status correction does not claim implementation. |
| Storefront | Issue #404 implements the source producer; it does not create a Sales order or make the cross-module contract available. |
| Sales | Issue #484 implements the snapshot-preserving order/reservation consumer; no Workflow source mapping invokes it yet. |
| Storefront | Issue #404 implements the source producer; this does not implement the consumer or make the cross-module contract available. |
| Sales | The checkout consumer remains unimplemented and gated on owner issue #484. |
| Finance / Receivables | **ACCEPT as proposal** — issue #589 accepted PR #584's exact revision, including the functional-currency constraint. |
| Integration / Workflow | **ACCEPT as proposal** — issue #590 accepted PR #584's exact revision and its Integration-owned boundary. |
| Logistics / Fulfillment | Existing return-receipt and quarantine ownership remains unchanged; no new fulfillment API is accepted here. |

Finance #589 and Integration #590 accepted the exact PR #584 proposal revision (`70edcf64959fda15df62186549f3ce980e7699a5`, integrated as `c4435eb4b1ffea34e70cc31bc8e0b92781dfc75d`). This proposal acceptance does not make the contract **AVAILABLE**: Workflow registration, settlement/refund capabilities and full end-to-end behavior remain gated on their owner implementations being integrated and verified. The Storefront producer #404 and Sales consumer #484 do not satisfy those remaining gates. #404 and #484 follow their normal issue lifecycle; this implementation does not change the status of #485, #207, #381 or #406.
Finance #589 and Integration #590 accepted the exact PR #584 proposal revision (`70edcf64959fda15df62186549f3ce980e7699a5`, integrated as `c4435eb4b1ffea34e70cc31bc8e0b92781dfc75d`). This proposal acceptance does not make the contract **AVAILABLE**: the Sales consumer, Workflow registration, settlement/refund capabilities and full end-to-end behavior remain gated on their owner implementations being integrated and verified. The Storefront producer in #404 alone does not satisfy those downstream gates. This implementation does not change the status of #484/#485, #207, #381 or #406.
