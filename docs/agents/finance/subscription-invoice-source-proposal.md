<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Subscription preview to receivable source — Finance proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-029 / issue #366
- **Related work:** Subscription source issue #13; consumer/workflow issue #210
- **Audited baseline:** `ed47e4991010d52e21ec0405a837dcb84ca5d187`
- **Status:** Receivables exposes a subscription-sourced draft operation; the automated consumer and Workflow outcome remain unimplemented.

## Current public boundary

| Source | Integrated contract | What it does not establish |
| --- | --- | --- |
| Subscription contract | `org.kitchensink.erp.subscriptions.api.SubscriptionContract` stores entity-scoped `accountId`, contract reference and currency snapshot. Contract creation requires a same-entity, unmerged CRM account with a customer identifier. | No billing address, tax country, tax category, invoice amount basis, invoice ID or consumed state. |
| Billing preview | `SubscriptionBillingPreview` stores preview/contract IDs, contract reference, service `periodStart`/`periodEnd`, scheduled `dueOn`, usage, amount, currency and `PREVIEW` status. V20001 constrains status to `PREVIEW`. | No tax rate, country/category, net/tax/gross split, tax-inclusive flag, bill-to address, Receivables link or consumption record. The amount is not a tax determination. |
| Billing source | `SubscriptionService.resolveBillingSource(Actor, long entityId, long previewId)` returns a read-only `SubscriptionBillingSource(entityId, accountId, preview, sourceKey)`. It validates entity access and rejects a missing/foreign preview; it does not write or consume it. | It does not revalidate the customer's current CRM state or select a tax location/category. Its key is not proof that an invoice exists. |
| Receivables | `ReceivablesService.createSubscriptionInvoice` creates a `SUBSCRIPTION` draft with explicit CRM account, currency, invoice date, country code and per-line tax category; it requires an exclusive, effective Pricing rule and posting remains separate. `ReceivableInvoice` owns invoice ID, source key, current customer snapshots, tax snapshots, status and journal ID. | No Subscription or Workflow consumer, source-consumption outcome, or country-specific Pricing lookup is provided. |
| Pricing and CRM | `PricingService.taxRule(Actor, long, String categoryCode, LocalDate asOf)` resolves an entity/category/date rule with explicit `inclusive` semantics. CRM exposes entity-owned accounts and addresses. | Pricing tax rules are not country-specific. The subscription source has no selected billing address; CRM can have multiple address records and does not provide a subscription tax-country choice. |
| Workflow | The module is not registered. Issue #210 is `status:blocked`; #13 is now integrated, but this consumer handoff and other prerequisites remain outstanding. | No cross-module invoice creation, source-consumption result, or retry/rollback operation is available. |

The producer lookup was integrated by #13 in commit
`6ebc16953d86a9e04a5f8940185294d41129262b` (current source is in the audited
`origin/master` baseline above).
That API availability is separate from implementation of the consumer. The
customer, tax, invoice and reversal semantics were accepted through #366/#507;
do not add a Subscriptions-to-Receivables dependency or treat the preview as
posted, invoiced or consumed.

## Accepted Finance contract: eligibility, amount and tax

1. **Customer:** use exactly `SubscriptionBillingSource.accountId` in the same
   entity. At contract creation, Subscriptions verifies a customer identifier
   and that the CRM account is not merged. On the first invoice creation,
   `ReceivablesService.createSubscriptionInvoice` validates the current same-entity
   CRM customer and rejects a missing customer identifier or merged account.
   An exact source-key retry returns the existing invoice before re-resolving
   CRM; it creates no new customer/invoice effect. If no invoice exists and
   the account has since merged, reject; do not silently replace the
   contract's account ID with `mergedIntoAccountId`. Receivables snapshots the
   current account reference/name at invoice creation; the subscription
   source does not promise a historical customer-name snapshot.
2. **Currency:** require the source currency to equal the entity functional
   currency. Subscription plan creation already enforces that equality and
   plan changes retain it. Revalidate it against the entity when consuming;
   no FX conversion or currency inference is part of this source contract.
3. **Amount basis:** the accepted #366/#507 decision treats
   `SubscriptionBillingPreview.amount` as the service charge **before tax
   (net)**: the current renewal calculation applies plan fee, usage, minimum
   commitment and proration, but no tax. The public DTO currently says only
   “amount in the contract currency” and has no `amountBasis`; the future
   consumer must apply the accepted net interpretation and require an exclusive
   Pricing tax rule. Reject an inclusive rule rather than reinterpret the
   source amount as gross.
4. **Tax eligibility:** a preview is invoice-eligible only after the consumer
   has an explicit tax `countryCode` and line
   `taxCategoryCode`, and Pricing has a rule for that category on the chosen
   invoice date. Neither value is in the contract, plan, preview or source.
   Do not infer either from currency, plan code/name, a Catalog SKU, entity
   country, CRM address, or a hard-coded default (including the Sales path's
   illustrative country fallback). Missing or ambiguous tax inputs block
   invoice creation.
5. **Tax limitation:** Receivables requires and snapshots `countryCode`, but
   `PricingTaxRule` is selected by entity, category and date only; it is not
   selected by country. The accepted #366/#507 semantics treat country as an
   explicit invoice snapshot, not a country-to-category/rate mapping, and do
   not claim statutory tax correctness.
6. **Zero amount:** subscription plans allow zero fees and previews can
   therefore have `amount = 0.00`. Propose a Workflow-owned, idempotent
   `NO_CHARGE` outcome for that source key, with no Receivables invoice,
   tax calculation or journal. Do not fabricate a zero-value invoice or
   equate a no-charge outcome with a posted invoice.

## Stable key and invoice linkage

Use the exact producer-supplied key
`SUBSCRIPTION-<entityId>-<previewId>`; do not rebuild it from contract text or
replace it with a caller-generated retry key. With positive `long` IDs (at
most 19 decimal digits each), the key is at most 52 characters and fits
Receivables' 60-character source-key limit. For example,
`entityId=7`, `previewId=2405` yields `SUBSCRIPTION-7-2405`. Different persisted
period previews have different IDs and therefore distinct source keys.

For one subscription preview, the proposed future consumer uses
`ReceivablesService.createSubscriptionInvoice(Actor, long entityId, String reference,
String sourceKey, long crmAccountId, String currency, LocalDate invoiceDate,
String countryCode, List<ManualInvoiceLineRequest>)`, then
`ReceivablesService.postInvoice(Actor, long entityId, long invoiceId)` in the
same Workflow-owned transaction. Use one non-SKU summary line with quantity
`1`, unit price equal to the immutable preview amount, and a description that
identifies the contract reference and service period. Supply the explicit
approved country/category inputs; never copy a category from a nonexistent
subscription SKU. Keep the invoice reference stable on every retry (a
reserved, bounded `SUB-<previewId>` reference is proposed); Receivables
includes the reference and the full invoice payload in its idempotency check.

The invoice uses the `SUBSCRIPTION` source type. The producer operation does
not depend on the Subscriptions module and does not create a consumer outcome;
`Receivables` remains the owner of the invoice, source key, tax snapshots,
posting status and journal link. The `SUBSCRIPTION-` source-key namespace
continues to identify a specific producer preview and is not itself proof of
consumption.

The key is entity-scoped and idempotent: an exact retry returns the original
invoice ID, including when it is already `POSTED`; a changed reference,
account, currency, date, country, amount, description or tax category under
the same key rejects. A committed cancelled draft also retains its source
key; it cannot be recreated with changed data. Workflow owns the orchestration
and records the returned invoice/journal IDs in its future job result. The
source itself remains `PREVIEW`; it has no consumption write. The durable
Receivables source key prevents a second invoice but is not a tax decision or
a guarantee that an invoice was posted.

On retry, Workflow must read the source-keyed invoice: if it is already
`POSTED`, return the saved outcome without calling `postInvoice` again (the
current post command accepts drafts only). The proposed `INVOICED` result
means a posted invoice with its journal ID, not merely a draft.

For source consumption, propose one Workflow-owned result keyed by
`(entityId, sourceKey)`: `INVOICED` with the Receivables invoice/journal IDs,
or `NO_CHARGE` for an immutable zero-amount preview. Validation or posting
failure commits neither result nor invoice; an identical retry returns the
stored outcome, while a changed payload rejects. This result is distinct from
and does not mutate the subscription's `PREVIEW` status.

### Worked boundary example

For an illustrative persisted preview `entityId=7`, `previewId=2405`, contract
`SUB-42`, period `2026-01-01` through `2026-01-31`, and amount EUR `36.00`, the
source key is `SUBSCRIPTION-7-2405`. The source supplies no tax country or
category, so it cannot create an invoice by itself. A future consumer must
supply explicit accepted tax inputs and may use account ID from that source,
EUR `36.00` as the accepted net line amount, and `invoiceDate` from the billing
date policy below. Receivables then snapshots the effective exclusive Pricing
rate; the preview itself remains unchanged.

## Invoice date, closed periods and corrections

- **Billing date:** propose `preview.dueOn` (scheduled billing date or final
  cancellation date) as `invoiceDate`; retain `periodStart`/`periodEnd` as
  the service period in the invoice description. `dueOn` is not the Receivables
  payment due date: `postInvoice` derives that from entity payment terms.
  Because Pricing rules are date-effective, this invoice date is part of the
  tax and idempotency payload.
- **Closed period:** before any durable invoice/link is created, the future
  Workflow operation must require both Accounting and Platform periods open
  for `invoiceDate`; Receivables posting checks them again. If closed, reject
  the operation without leaving a draft, journal or consumption record. Do
  not silently substitute today, move the invoice into a new period, reopen a
  period, or alter the service dates. An alternate invoice date requires an
  explicit owner-approved decision before the first committed invoice; a
  persisted draft's key/payload cannot be changed.
- **Atomic retry:** execute manual invoice creation and posting in the same
  Workflow transaction for the automated recurring-billing operation. A
  failure in customer/tax validation, account mapping, period validation or
  posting must roll back the draft and all coupled results; only a posted
  invoice is committed as `INVOICED`. This proposal does not add a separately
  committed draft-review lifecycle.
- **Posted correction:** invoices and their journal are immutable. Use
  `ReceivablesService.createCreditNote` linked to the posted invoice and
  `postCreditNote`, which uses the original invoice-line tax snapshots. Never
  mutate the subscription preview or directly reverse the Accounting journal
  in addition to the credit note. Use a distinct stable credit-note key. The
  original subscription source key remains consumed after a credit; do not
  rebill the same preview. Any corrected charge requires a new authorized
  preview/source ID or a separately accepted debit-note adjustment.
- **Credit date:** use an explicit date on or after the original invoice date
  in an open Accounting and Platform period. A closed original period is not
  reopened or backdated; a later-period credit is a new linked Receivables
  event with its own tax and journal snapshots.

## Review and availability record

| Owner / capability | State |
| --- | --- |
| Core producer | `resolveBillingSource` is **AVAILABLE** in integrated commit `6ebc16953d86a9e04a5f8940185294d41129262b`; Core accepted the amount/tax semantics through #565. The producer lookup remains read-only. |
| Finance | The customer, net-basis, explicit-tax, source-key, invoice-link and reversal rules above were accepted through #366/#507; automated consumer orchestration remains **PENDING**. |
| Receivables | `createSubscriptionInvoice` and `postInvoice` support source-typed draft creation and ordinary invoice posting; Workflow consumption remains **PENDING**. Pricing resolves exclusive tax by entity/category/date and does not select rules by country. |
| Integration / Workflow | Consumer transaction, source outcome, invoice ID linkage and job/retry behavior are **PENDING**. #210 remains blocked; as of 2026-12-15 its other prerequisites #32, #207 and #379 are also `status:blocked`. No `erp-workflow` API or implementation is claimed. |

## Verification evidence

**Audited application SHA:** `ed47e4991010d52e21ec0405a837dcb84ca5d187`.
The focused checks below are historical evidence from that integrated baseline;
they predate the `#660` Receivables implementation and do not verify it:

| Command | Result | Relevant existing evidence |
| --- | --- | --- |
| `./mvnw -B -pl erp-subscriptions -am test` | **PASS** — 5 reactor modules, 28 tests, 0 failures/errors/skips. | `SubscriptionServiceTest.billingSourceResolvesImmutablePreviewByEntity` verifies viewer read, same-entity persisted preview/source equality, stable/different preview keys, read-only effects and missing/foreign IDs. |
| `./mvnw -B -pl erp-receivables -am test` | **PASS** — 12 reactor modules, 31 tests, 0 failures/errors/skips. | `ReceivablesReplayBoundaryTest.invoiceCreationRollbackReplayEntityScopeAndPermissions` and `invoicePostingRollsBackLedgerAndDocumentThenRecovers` cover source-key retry, entity/permission checks and transactional recovery; `ReceivablesServiceTest` covers merged/missing customer, invalid country/currency and missing tax-rule rejection. |

These module tests do not establish an integrated subscription-to-invoice
consumer, country-specific tax determination or a source-consumption write;
those remain blocked/pending as stated above.

Future consumer regressions must cover: zero-amount `NO_CHARGE` without any
invoice/tax/journal; entity/permission and merged-customer rejection;
missing/ambiguous country or category and missing date-effective tax rule;
same-key exact replay versus changed payload; concurrent retries producing
one posted invoice; closed-period full rollback; and a linked credit note
using the posted invoice's tax snapshots without mutating its source preview.

Core and Integration accepted the source, amount and tax semantics through
#565/#566 on #507, separately from the already-integrated #13 producer API.
Issue #660 adds only the Receivables source type and draft operation. Until a
separately assigned Workflow consumer is implemented, no subscription preview
is automatically invoiced, tax-determined or consumed.