<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment on-time-in-full evidence — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-24-011 / issue #912.
- **Parent:** [#218](https://github.com/kabutz/kitchensink/issues/218).
- **Status:** Proposal only. Current Sales has no customer promise snapshot; OTIF is **UNAVAILABLE**, not zero.
- **Issue baseline:** `93d7d3d4`; reviewed integrated `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`.

## Existing evidence and gap

- `SalesOrder` stores `orderDate`; `SalesOrderLine` stores original/ordered/reserved/shipped/cancelled/returned quantities and `unitCode`, but neither promises a date or quantity revision ([order](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesOrder.java#L10-L17), [line](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesOrderLine.java#L7-L16), [schema](../../../erp-sales/src/main/resources/META-INF/kitchensink/sales/db/migration/V09001__sales_orders_and_fulfillment.sql#L10-L89)). `orderDate` is not a delivery commitment.
- `amendLine` snapshots prior/new quantity and price, not a promise date; `cancelRemaining` updates `cancelled_quantity` and writes a reason/time, not a structured customer-accepted line cancellation ([API](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesService.java#L63-L68), [amendment](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/internal/JdbcSalesService.java#L512-L526), [cancellation](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/internal/JdbcSalesService.java#L680-L708)). `fulfillReservation` records shipment quantity/date, not delivery ([API](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesService.java#L77-L98)).
- `FulfillmentService.searchDeliveredEvidence` requires SKU plus lot/serial and returns proof-backed shipment lines; `BULK` is `UNTRACEABLE`, and the query cannot enumerate undelivered/unshipped order lines ([contract](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentService.java#L105-L139), [evidence](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/DeliveredShipmentEvidence.java#L29-L36)). Its snapshot already binds `asOf` and a tracking-event high-watermark; it filters both carrier event time and evidence-recorded time ([snapshot](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/internal/JdbcFulfillmentService.java#L1222-L1233), [query](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/internal/JdbcFulfillmentService.java#L1265-L1299)).
- `DELIVERED` proof—not shipment confirmation, dispatch, or a rate quote—is required; `ShippingRate` is explicitly non-binding ([tracking API](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentService.java#L249-L265), [rate](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/ShippingRate.java#L8-L13)). Reporting has no current OTIF implementation despite the requirement in [`specs/24-reporting.md`](../../../specs/24-reporting.md#L6-L12).
- Platform offers an IANA entity time zone, default UTC; changing it does not change stored event instants ([API](../../../erp-platform/src/main/java/org/kitchensink/erp/platform/api/PlatformService.java#L524-L543)). Capture the zone used to interpret a promise so later settings cannot rewrite its date outcome.
- Original module contracts leave Sales order data with Sales, delivery proof with Fulfillment, and require cross-module consumers to use public APIs ([`specs/09-sales.md`](../../../specs/09-sales.md#L7-L19), [`specs/10-fulfillment.md`](../../../specs/10-fulfillment.md#L7-L19), [`specs/00-architecture.md`](../../../specs/00-architecture.md#L22-L25)).

## Proposed source and eligibility

Sales should own an immutable customer-visible `OrderPromiseRevision`: entity/order ID, revision ID, acceptance and recording instants, promised delivery `LocalDate`, interpretation `ZoneId`, and a line snapshot of Sales line/SKU, promised quantity/unit, converted base quantity and base unit. A date/quantity change appends a revision; it never overwrites the promise used by an earlier report vintage. No such event currently exists.

**Capture-point options for Sales:** (A) record it when the customer accepts/submits the order, even if an internal credit hold follows; or (B) record it only at a separate, explicit confirmed-commitment transition after credit approval. The first reflects an earlier customer promise; the second avoids promising before credit clearance. Sales must select and document the actual customer-facing event—neither current `submitOrder` status nor an operator-entered date is proof by itself.

An accepted promise amendment is effective only from its acceptance/recording instant. Before the old due date it may revise the remaining commitment; after the due date it cannot erase or backdate a miss. As-of reports include only revisions visible at their captured Sales-event watermark. A cancellation reduces promised quantity only when a distinct customer-accepted cancellation is effective before due; internal `cancelRemaining` alone is not that evidence.

Fulfillment should expose a complete, stable, entity-scoped delivery-outcome query keyed to Sales order lines and immutable Inventory movement lines. It must include zero-delivery and undelivered lines, bulk quantities, split shipments, proof status, delivered/recorded instants and completeness—not only traced lots/serials. Preserve an `asOf` instant and event high-watermark, and report `COMPLETE`, `INCOMPLETE`, `UNKNOWN` or unavailable explicitly. Reporting reads Sales/Fulfillment public APIs; it must not join their tables.

Candidate query names are `SalesService.searchOrderPromiseEvidence(actor, entityId, asOf, token, page, size)` and `FulfillmentService.searchDeliveryOutcomeEvidence(actor, entityId, asOf, token, page, size)`. The Sales result must include orders without a promise; the Fulfillment result must include lines with no shipment/proof. No such public methods currently exist; Core/Integration must accept the contracts and access rules before implementation.

Proposed eligible population: submitted customer orders with an accepted promise and positive physical line quantities, matured past the promise date, with complete promise and delivery-source evidence. Drafts, quotations and orders with no accepted promise are not late. Once a promise is customer-committed, an internal credit hold or shipment state does not erase it. Freeze promised quantities in base units at commitment using Catalog conversion; compare delivered base quantities against that snapshot, not mutable unit factors or current Sales quantities.

Sales `FULFILLED` or `PARTIALLY_FULFILLED` status alone does not prove delivery by the promise date.

The first proposal uses one order-level promise date with immutable quantities for every Sales line. If customers may receive different line dates, represent each line/date commitment separately and report promise-line OTIF with a promise-line denominator; do not combine that rate with order-level OTIF.

## Proposed measurement rules

- Cohort by promised delivery date in the promise's captured entity time zone, never order/ship date. A cohort matures only after that local promise date has ended. `deliveredAt` is on time when its local date is on or before the promise date.
- Use an inclusive UTC report `asOf` and stable Sales-revision/Fulfillment-event watermarks. Count proof only when both `deliveredAt` and `evidenceRecordedAt` are at or before `asOf`. A backdated proof recorded later cannot alter an earlier snapshot; a later snapshot may include it.
- For an order with a single promised date, denominator = eligible matured orders due in the cohort; numerator = orders whose every committed line quantity is delivered by its promise date. OTIF is `numerator / denominator`. Sum distinct proof-backed movement-line quantities across split shipments; do not double-count retries or treat shipped quantity as delivered.
- An accepted customer cancellation recorded before the due date may reduce the future committed quantity through a new revision. A cancellation after due cannot erase a miss. Internal `cancelRemaining` without an accepted promise/cancellation event is insufficient evidence; Sales must decide this rule. If line-specific promise dates are required, represent line-date commitments explicitly rather than collapsing them to the order header.
- After a matured due date, no delivery plus a complete authoritative source is `LATE`; missing promise, untraceable bulk, missing proof, or incomplete source is `UNKNOWN`, not late. Do not publish an unqualified rate when source/promise coverage is incomplete.
- Zero semantics: no eligible matured orders is `N/A`, not 0%; a nonempty denominator with no OTIF orders is 0%; missing promise/source coverage is `UNAVAILABLE`, with unknown counts shown separately.

## Exact illustrative outcomes (all rules remain PROPOSED)

| Case | Expected outcome |
| --- | --- |
| 10 units promised; 6 delivered with proof by due date, 4 after | `0/1` orders OTIF; on-time quantity diagnostic `6/10 = 60%`; order is not in-full on time. |
| 10 units overdue, no delivery proof, complete source | `0/1` OTIF and `0/10` on-time quantity; `LATE`, not unknown. |
| 10 promised; 2 customer-cancelled before due; remaining 8 delivered on time | New commitment is 8; `1/1` OTIF. If cancellation is after due, denominator stays 10: `0/1` OTIF, `8/10` on-time quantity. |
| Bulk SKU with a `DELIVERED` proof | Current exact-identity query returns `UNTRACEABLE`; current metric is unavailable. A future complete line-level source may count it only with authoritative quantity and proof. |
| No accepted promise, or no eligible orders due | Missing promise is `UNKNOWN`/metric `UNAVAILABLE`; empty matured cohort is `N/A`. Neither is a late order or a zero-percent result. |
| Timezone boundary: promise is `2030-07-10` in `Europe/Berlin` | `2030-07-10T22:30:00Z` is local `2030-07-11 00:30`; it is late. Use the promise’s captured zone, not server UTC or a later entity setting. |
| Backdated delivery proof recorded after an earlier `asOf` | It is absent from the earlier stable snapshot; a later snapshot may count it by its carrier-reported `deliveredAt`. |

## Owners and open decisions

- **Sales:** choose the customer commitment point, order- vs line-level promise dates, immutable amendment/cancellation event and which cancellations adjust quantity. Until that contract exists, historical orders have no defensible promised date.
- **Fulfillment:** define complete delivery proof for bulk and undelivered lines, as-of completeness, split-shipment aggregation and traceable mapping to Sales lines. Keep dispatch/confirmation distinct from proof of delivery.
- **Reporting / Core / Integration:** agree order-level denominator, entity-zone snapshot, unknown/coverage presentation, stable source snapshots, public API composition and dependencies before reporting code is assigned. Planning should split Sales promise capture, Fulfillment outcome evidence and Reporting aggregation into dependent leaves.
- **Planning:** sequence the Sales promise-revision, Fulfillment all-line evidence and Reporting aggregation work packages; state which source-completeness and authorization gates must pass before enabling the KPI.
## Existing test anchors and required future regressions

- [`SalesServiceTest.reservationFulfillmentBillingAndCancellationReconcile`](../../../erp-sales/src/test/java/org/kitchensink/erp/sales/internal/SalesServiceTest.java#L493-L591) covers shipped/cancelled quantities; [`FulfillmentServiceTest.deliveredEvidenceRequiresProofAndPreservesBackdatedSnapshotPages`](../../../erp-fulfillment/src/test/java/org/kitchensink/erp/fulfillment/internal/FulfillmentServiceTest.java#L1335-L1444) covers proof, traceable lines and stable cutoffs.
- Test draft/no-promise, committed promise, and immutable amendment/cancellation revisions both before and after due; confirm old orders remain `UNAVAILABLE` until evidence exists.
- Test split shipments totaling 6 on time + 4 late, overdue/unshipped with complete source, bulk proof, duplicate movement links, and Catalog conversion into frozen base quantities.
- Test due-date timezone boundary, proof recorded after `asOf`, event high-watermark stability, incomplete pages, and unknown-versus-late classification.
- Test empty cohort `N/A`, nonempty cohort with zero OTIF `0%`, incomplete/missing source unavailable, pagination completeness, entity isolation, and read authorization failures.

This proposal adds no delivery policy or implementation and makes no approval claim. Until Sales promise capture and complete Fulfillment outcome evidence are accepted and integrated, OTIF remains **UNAVAILABLE**; no fallback to order date, carrier quote, dispatch, or shipped quantity is permitted.