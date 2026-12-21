<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Sales customer-commitment contract for OTIF — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-339 / issue #1133; parent issue #218; prerequisite evidence boundary #912.
- **Status:** **PROPOSED, documentation only.** No Sales API, schema, customer promise, delivery rule, OTIF calculation, or implementation is added or approved here.
- **Evidence baseline:** current integrated `origin/master` `a91dc1ac821d8912ec63ac2577ce8bcd72e7cc2c`. The accepted Logistics proposal is blob `1eea6e87e2657f101ece6696ce88d6dfd344eef0`, integrated in the earlier `origin/master` baseline `38f66b055af54dfb29e3d60721ffe5548dc9d548` and unchanged in the current tree.

## Existing Sales evidence and boundary

- `SalesOrder` records `orderDate` as a business `LocalDate`; it has no customer promise date. `SalesOrderLine` records mutable ordered, reserved, shipped, cancelled and returned quantities, but no promised-quantity revision.
- `submitOrder` records an internal CRM credit decision and can leave an order `ON_HOLD`; it is not proof of customer acceptance. Accepted quotation conversion and `orderDate` likewise do not establish a delivery commitment.
- `amendLine` records internal quantity/price changes in `sales_order_amendment`; `cancelRemaining` releases active reservations and cancels remaining quantities with an operator reason. Generic append-only `SalesHistory` records status, note, actor and time, but neither operation records customer acceptance or a promise revision.
- `fulfillReservation(..., shippedOn)` records a physical shipment date, not delivery or customer acceptance. Sales must not infer a promise from shipment, fulfillment status, a carrier rate, or another module's tables.
- Platform exposes `entityTimeZone(actor, entityId)`. Following #912's evidence boundary, the captured zone must accompany a promised `LocalDate` so later entity-setting changes cannot reinterpret the recorded date.
- The accepted #912 boundary assigns immutable customer-commitment evidence to Sales, complete delivery outcomes to Fulfillment, and any later report to a public-API consumer. OTIF remains unavailable until those sources and owner-approved semantics exist.

## Proposed Sales-owned commitment record

An explicit customer-commitment event would create an immutable `OrderPromiseRevision`, separate from `SalesOrder` status and its current mutable line quantities. A revision should identify the entity and order, revision and preceding-revision IDs, a non-PII acceptance-evidence reference, the customer-acceptance and system-recording `Instant`s, the promised `LocalDate`, the captured `ZoneId`, and a complete line snapshot. Each line snapshot should retain Sales line/SKU identity, committed quantity and `unitCode`, plus the Catalog-converted base quantity and base unit required by #912. `recordedAt` is the actual Sales persistence time; it must not be supplied as a backdated value.

Amendments and customer-accepted cancellations are separate append-only events, never edits to an earlier revision. An amendment links its prior revision and records the newly accepted complete commitment snapshot. A cancellation records the customer-accepted quantities by line, acceptance evidence and both event times; whether it changes the commitment is an owner decision below. An exact retry must not add another event; a changed retry must be rejected. These records remain Sales-owned and transactional with their Sales audit evidence. Existing `amendLine`, `cancelRemaining`, order status history, and shipment operations retain their current meanings and are not silently promoted to customer-accepted events.

## Owner decisions with worked alternatives

No option below is accepted by this proposal. The Core recommendation in #912 is guidance for owner review, not an implemented or approved business rule.

- **Commitment point — Sales and Project Owner:** (A) record customer acceptance when the customer accepts/submits the order, even if later internal credit review places it on hold; or (B) require credit approval and a distinct, explicit customer-commitment event. Current `submitOrder` alone proves neither customer acceptance nor option B. Example: an order is submitted at 09:00, the customer accepts at 10:00, CRM credit is approved at 15:00. Option A records the verified 10:00 acceptance; option B records a separate confirmed commitment after 15:00. #912 recommends B for this model, pending owner ratification.
- **Acceptance evidence — Project Owner and Sales:** (A) treat an explicit in-app, simulated customer acceptance as the evidence, or (B) require a local non-PII reference to an independently recorded acceptance artifact. Example: an authorized local persona records a customer-confirmed acceptance at 15:15; option A stores that event, while option B also references the existing local document ID. Decide what evidence is sufficient without adding an external communication channel or storing unnecessary customer data.
- **Promise-date granularity — Sales and Project Owner:** (A) one order-level date, with a promised quantity snapshot for every line; or (B) a date for each promised line. Example: six units are discussed for 10 July and four for 17 July. Option A can record only one order date; option B preserves both line dates and requires downstream reporting to retain line-level commitments. The owner must select the customer contract shape; this proposal chooses neither.
- **Date zone — Project Owner with Sales:** (A) interpret the `LocalDate` in the entity's zone captured at commitment, or (B) define it as a UTC calendar date. For a `2030-07-10` Berlin promise, `2030-07-10T22:30:00Z` is already `2030-07-11` in `Europe/Berlin`. #912 recommends preserving the captured zone; the owner must ratify the date interpretation. Never use the JVM default or silently apply a later entity zone.
- **Amendment visibility — Sales and Project Owner:** the event must preserve the prior promise and both customer-acceptance and recording times. Option A makes a replacement commitment effective only when both events are recorded before the prior promised date; option B allows a later accepted revision to govern future views while preserving what was visible at earlier report snapshots. Example: a 10 July promise is changed to 12 July; an amendment accepted and recorded on 9 July is visible before the old date, while one recorded on 11 July cannot rewrite a snapshot taken on 10 July. The owner must choose the effective-time rule; no prior event may be overwritten or backdated.
- **Customer cancellation and quantity — Sales and Project Owner:** a customer cancellation requires its own accepted event and per-line quantities; internal `cancelRemaining` is not that evidence. Option A reduces the remaining commitment only for a customer-accepted cancellation both accepted and recorded before the prior date; option B preserves the originally committed quantity for the report even when a cancellation is accepted. Example: ten units are promised for 10 July, two are cancelled on 8 July, and eight remain. Option A's new snapshot contains eight; option B retains ten. If the cancellation is recorded on 11 July, it cannot alter the 10 July evidence snapshot. Choose whether and when accepted cancellations adjust quantity; this proposal defines no delivery outcome.
- **Legacy orders — Sales and Project Owner:** (A) return no-promise evidence for every order without a recorded commitment, or (B) import only independently verifiable historical customer-acceptance evidence, preserving its evidenced acceptance time, actual import `recordedAt`, and source reference. Example: an old order has `orderDate` 1 July and `shippedOn` 5 July but no customer evidence; neither date creates a promise. A verified 30 June acceptance may be imported as evidence recorded today, not fabricated as a contemporaneous database event. #912 rejects inferring a promise from `orderDate`; the owner must decide whether verified historical evidence may be imported.

## Proposed public read signature

The following is an illustrative extension to `org.kitchensink.erp.sales.api.SalesService`, not an existing API:

```java
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import org.kitchensink.erp.foundation.api.Actor;

public interface SalesService {
    SalesOrderPromiseEvidencePage searchOrderPromiseEvidence(
            Actor actor, long entityId, Instant asOf, String snapshotToken, int page, int size);
}
```

`SalesOrderPromiseEvidencePage` should return a deterministic bounded page of Sales-owned promise evidence, the inclusive UTC `asOf` cutoff, the captured Sales-event watermark/token and `hasNext`. Include only orders whose actual `SalesOrder.createdAt` is at or before `asOf`; each order has an explicit `NO_PROMISE` row if it has no customer commitment. Immutable `PROMISE`, `AMENDMENT` and `CUSTOMER_CANCELLATION` event-line rows are visible in that snapshot. A promise or amendment emits one row per committed line; a cancellation emits one row per affected line; a `NO_PROMISE` row has no event, revision, line or promise fields.

Include an event only when both `customerAcceptedAt` and `recordedAt` are at or before `asOf` and the event is visible in the captured Sales snapshot. The opaque token represents a stable committed-event watermark; it must not assume database identity values alone reflect commit order. Each event row retains order and line IDs, event/revision IDs and type, accepted/recorded instants, date and captured zone, acceptance-evidence reference, and committed/base quantities and units where applicable. Order events sort by `(orderId, eventId, lineNumber)`; page sizes are 1–100 and page indexes 0–1000. A null token starts the snapshot; subsequent pages must reuse its returned opaque token so concurrent changes cannot shift the traversal. Bind the token to the actor, entity, `asOf` and filters; reject expired or mismatched tokens rather than silently restarting a page sequence. Require a recognized actor with access to `entityId`; reject invalid dates or paging without exposing other entities.

The exact DTO, token encoding/expiry and whether to split the query into separate summary/detail reads remain open for Core/Sales review. Reporting must consume this public contract, never query Sales tables. A later Reporting composition should follow the accepted #912 boundary: read Sales and Fulfillment through their APIs with a shared report `asOf`, source watermarks and a read-only `REPEATABLE_READ`/`REQUIRES_NEW` snapshot where the integrated wiring supports it. Sales must not depend on Fulfillment or Reporting.

## Implementation slices and owners

1. **Project Owner and Sales/Core:** ratify the commitment trigger, date granularity and zone, amendment timing, cancellation effect, and legacy-evidence policy above. Keep this contract PROPOSED until accepted and merged; no downstream implementation is authorized by this document.
2. **Sales:** after acceptance, implement the append-only commitment, amendment and customer-cancellation records and authorized, idempotent commands in Sales-owned storage. Capture the zone and actual event times, preserve existing order lifecycle behavior, add a new migration rather than editing applied V09001, and cover transaction rollback and entity isolation.
3. **Sales:** publish the bounded `searchOrderPromiseEvidence` contract, including orders without a promise, deterministic paging, event history and a stable Sales watermark. Add public-interface tests for all owner-approved event rules, retries, pagination, as-of boundaries and concurrent changes.
4. **Fulfillment and Integration/Reporting:** independently accept and implement complete delivery-outcome evidence, then compose it with the Sales read through public APIs under separately assigned issues. Planning should sequence Sales evidence and Fulfillment evidence before any OTIF aggregation; this proposal adds no dependency edge, metric, denominator, or delivery policy.

## Existing test anchors and required future regressions

- `SalesServiceTest.reservationFulfillmentBillingAndCancellationReconcile` and `SalesServiceTest.negotiatedPriceAmendmentCommissionAndValidation` cover current internal quantity amendment/cancellation behavior; `SalesServiceTest.datedReservationFulfillmentUsesPhysicalDateAndRejectsConflictingRetries` distinguishes shipment date from a commitment.
- Test that draft creation, quote conversion, `submitOrder`, internal amendment, `cancelRemaining`, and shipment alone produce no customer-promise event. Verify only the selected explicit customer-acceptance command can create one.
- Test order- and line-date alternatives, captured-zone stability after Platform settings change, unique append-only revision identity, accepted/recorded timestamp boundaries, changed retries, rollback, authorization and cross-entity isolation.
- Test customer cancellation with several lines and partial quantities before and after the prior date; prove old revisions remain unchanged and later-recorded evidence does not alter an earlier watermark. Test legacy orders with no evidence and verified imports without deriving dates from order or shipment fields.
- Test stable first/last/empty/max-size pages, no-promise rows, deterministic event ordering, token reuse across concurrent updates, and invalid or cross-entity tokens. These are future implementation tests; this issue adds documentation only.

## References

- `specs/00-architecture.md` (UTC event instants, business dates, entity zones, public API ownership and read snapshots).
- `specs/09-sales.md`, `specs/10-fulfillment.md`, and `specs/24-reporting.md`.
- `docs/agents/logistics/fulfillment-otif-proposal.md` (accepted evidence boundary; Sales promise and quantity decisions remain PROPOSED).
- `erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesService.java`, `SalesOrder.java`, `SalesOrderLine.java`, and `SalesHistory.java`.
- `erp-sales/src/main/java/org/kitchensink/erp/sales/internal/JdbcSalesService.java` (`submitOrder`, `amendLine`, `cancelRemaining`, dated `fulfillReservation`).
- `erp-sales/src/main/resources/META-INF/kitchensink/sales/db/migration/V09001__sales_orders_and_fulfillment.sql` (`sales_order`, `sales_order_line`, `sales_order_amendment`, `sales_order_history`).
- `erp-sales/src/test/java/org/kitchensink/erp/sales/internal/SalesServiceTest.java` (current amendment, cancellation and dated-shipment regression anchors).
- `erp-platform/src/main/java/org/kitchensink/erp/platform/api/PlatformService.java` (`entityTimeZone`).