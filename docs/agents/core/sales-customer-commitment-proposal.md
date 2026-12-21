<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Sales customer-commitment contract for OTIF — OWNER-DECIDED SALES SCOPE

AI-generated educational example. Not production software.

- **Work package:** KS-REC-339 / issue #1133; parent issue #218; prerequisite evidence boundary #912; Sales read implementation #1219 / KS-REC-371.
- **Status:** Owner decisions 1–7 below were ratified in issue #1219 on 2026-12-21. Sales read-slice implementation is assigned to #1219; delivery rules, OTIF calculation and Reporting composition remain unapproved and out of scope.
- **Evidence baseline:** this proposal was written against integrated `origin/master` `a91dc1ac821d8912ec63ac2577ce8bcd72e7cc2c`. The accepted Logistics proposal is blob `1eea6e87e2657f101ece6696ce88d6dfd344eef0`, integrated in the earlier `origin/master` baseline `38f66b055af54dfb29e3d60721ffe5548dc9d548` and unchanged in the current tree.

## Pre-commitment baseline and evidence boundary

- At the proposal baseline, `SalesOrder` recorded `orderDate` as a business `LocalDate` and had no customer promise date. Current `SalesOrderLine` still owns mutable ordered, reserved, shipped, cancelled and returned quantities; customer promise revisions are separate immutable evidence.
- `submitOrder` records an internal CRM credit decision and can leave an order `ON_HOLD`; it is not proof of customer acceptance. Accepted quotation conversion and `orderDate` likewise do not establish a delivery commitment; the explicit Sales commitment command is separate.
- `amendLine` records internal quantity/price changes in `sales_order_amendment`; `cancelRemaining` releases active reservations and cancels remaining quantities with an operator reason. Neither is silently promoted to customer-accepted evidence.
- `fulfillReservation(..., shippedOn)` records a physical shipment date, not delivery or customer acceptance. Sales must not infer a promise from shipment, fulfillment status, a carrier rate, or another module's tables.
- Platform exposes `entityTimeZone(actor, entityId)`. Following #912's evidence boundary, the captured zone must accompany a promised `LocalDate` so later entity-setting changes cannot reinterpret the recorded date.
- The accepted #912 boundary assigns immutable customer-commitment evidence to Sales, complete delivery outcomes to Fulfillment, and any later report to a public-API consumer. Sales commitment choices are ratified in #1219; OTIF remains unavailable until complete delivery outcomes and separately approved composition semantics exist.

## Sales-owned commitment record

An explicit customer-commitment event creates immutable Sales-owned evidence, separate from `SalesOrder` status and its current mutable line quantities. The event identifies the entity and order, revision and preceding-revision IDs, the in-app event itself as its evidence reference, customer-acceptance and actual Sales-recording `Instant`s, the promised `LocalDate`, and captured entity time zone. Each event line retains Sales line/SKU identity, committed quantity and `unitCode`, plus optional Catalog-converted base quantity and base unit. No external document reference is recorded. `recordedAt` is the actual Sales persistence time; it must not be supplied as a backdated value.

Amendments and customer-accepted cancellations are separate append-only events, never edits to an earlier revision. An amendment links its prior revision and records the newly accepted complete commitment snapshot. A cancellation records the customer-accepted quantities by line and both event times; its effective-commitment behavior follows the ratified rule above. An exact retry must not add another event; a changed retry must be rejected. These records remain Sales-owned and transactional with their Sales audit evidence. Existing `amendLine`, `cancelRemaining`, order status history, and shipment operations retain their current meanings and are not silently promoted to customer-accepted events.

## Owner decisions with worked alternatives

The Project Owner ratified the following choices in issue #1219: commitment point B, acceptance evidence A, date granularity A, date zone A, amendment visibility A, cancellation effect A, and legacy orders A. The #912 recommendations informed review but are not independent authorization.

- **Commitment point — Sales and Project Owner:** (A) record customer acceptance when the customer accepts/submits the order, even if later internal credit review places it on hold; or (B) require credit approval and a distinct, explicit customer-commitment event. Current `submitOrder` alone proves neither customer acceptance nor option B. Example: an order is submitted at 09:00, the customer accepts at 10:00, CRM credit is approved at 15:00. Option A records the verified 10:00 acceptance; option B records a separate confirmed commitment after 15:00. Owner decision #1219 selected B: require approved credit and an explicit commitment event.
- **Acceptance evidence — Project Owner and Sales:** (A) treat an explicit in-app, simulated customer acceptance as the evidence, or (B) require a local non-PII reference to an independently recorded acceptance artifact. Example: an authorized local persona records a customer-confirmed acceptance at 15:15; option A stores that event, while option B also references the existing local document ID. Owner decision #1219 selected A: the in-app event is the evidence; no external document reference is recorded.
- **Promise-date granularity — Sales and Project Owner:** (A) one order-level date, with a promised quantity snapshot for every line; or (B) a date for each promised line. Example: six units are discussed for 10 July and four for 17 July. Option A can record only one order date; option B preserves both line dates and requires downstream reporting to retain line-level commitments. Owner decision #1219 selected A: one order-level date with a complete line-quantity snapshot.
- **Date zone — Project Owner with Sales:** (A) interpret the `LocalDate` in the entity's zone captured at commitment, or (B) define it as a UTC calendar date. For a `2030-07-10` Berlin promise, `2030-07-10T22:30:00Z` is already `2030-07-11` in `Europe/Berlin`. Owner decision #1219 selected A: preserve the captured entity zone. Never use the JVM default or silently apply a later entity zone.
- **Amendment visibility — Sales and Project Owner:** the event must preserve the prior promise and both customer-acceptance and recording times. Option A makes a replacement commitment effective only when both events are recorded before the prior promised date; option B allows a later accepted revision to govern future views while preserving what was visible at earlier report snapshots. Example: a 10 July promise is changed to 12 July; an amendment accepted and recorded on 9 July is visible before the old date, while one recorded on 11 July cannot rewrite a snapshot taken on 10 July. Owner decision #1219 selected A; no prior event may be overwritten or backdated.
- **Customer cancellation and quantity — Sales and Project Owner:** a customer cancellation requires its own accepted event and per-line quantities; internal `cancelRemaining` is not that evidence. Option A reduces the remaining commitment only for a customer-accepted cancellation both accepted and recorded before the prior date; option B preserves the originally committed quantity for the report even when a cancellation is accepted. Example: ten units are promised for 10 July, two are cancelled on 8 July, and eight remain. Option A's new snapshot contains eight; option B retains ten. If the cancellation is recorded on 11 July, it cannot alter the 10 July evidence snapshot. Owner decision #1219 selected A; this defines no delivery outcome.
- **Legacy orders — Sales and Project Owner:** (A) return no-promise evidence for every order without a recorded commitment, or (B) import only independently verifiable historical customer-acceptance evidence, preserving its evidenced acceptance time, actual import `recordedAt`, and source reference. Example: an old order has `orderDate` 1 July and `shippedOn` 5 July but no customer evidence; neither date creates a promise. A verified 30 June acceptance may be imported as evidence recorded today, not fabricated as a contemporaneous database event. Owner decision #1219 selected A: return `NO_PROMISE` where no event is visible; do not infer or import legacy commitments.

## Accepted public read contract

Issue #1219 adds this extension to `org.kitchensink.erp.sales.api.SalesService`:

```java
package org.kitchensink.erp.sales.api;

import java.time.Instant;
import org.kitchensink.erp.foundation.api.Actor;

public interface SalesService {
    SalesOrderPromiseEvidencePage searchOrderPromiseEvidence(
            Actor actor, long entityId, Instant asOf, String snapshotToken, int page, int size);
}
```

`SalesOrderPromiseEvidencePage` returns a deterministic bounded page of Sales-owned promise evidence, the inclusive UTC `asOf` cutoff, captured Sales-event watermark/token and `hasNext`. It includes only orders whose actual `SalesOrder.createdAt` is at or before `asOf`; each order has an explicit `NO_PROMISE` row if no customer commitment is visible. Immutable `PROMISE`, `AMENDMENT` and `CUSTOMER_CANCELLATION` event-line rows are visible in that snapshot. A promise or amendment emits one row per committed line; a cancellation emits one row per affected line; a `NO_PROMISE` row has no event, revision, line or promise fields.

Include an event only when both `customerAcceptedAt` and `recordedAt` are at or before `asOf` and the event is visible in the captured Sales snapshot. A transaction-serialized Sales watermark covers new order and commitment-event inserts; database identity values alone do not represent commit order. Each event row retains order and line IDs, event/revision IDs and type, accepted/recorded instants, date and captured zone, the in-app event ID as its evidence reference, and committed/base quantities and units where applicable. No external document reference is stored. Order events sort by `(orderId, eventId, lineNumber)`; page sizes are 1–100 and page indexes 0–1000. A null token starts the snapshot; subsequent pages reuse its returned opaque token so concurrent changes cannot shift the traversal. The persisted UUID token expires after 30 minutes and binds the actor ID and role, entity, and exact `asOf`; reject expired or mismatched tokens rather than silently restarting a page sequence. Require a recognized actor with access to `entityId`; reject invalid dates or paging without exposing other entities.

Issue #1219 uses `SalesOrderPromiseEvidence` rows, `SalesOrderPromiseEvidencePage`, and the persisted UUID/30-minute token described above; it does not split the read into separate summary/detail operations. Reporting must consume this public contract, never query Sales tables. A later Reporting composition should follow the accepted #912 boundary: read Sales and Fulfillment through their APIs with a shared report `asOf`, source watermarks and a read-only `REPEATABLE_READ`/`REQUIRES_NEW` snapshot where the integrated wiring supports it. Sales must not depend on Fulfillment or Reporting.

## Implementation slices and owners

1. **Project Owner and Sales/Core:** ratified the commitment trigger, evidence mode, date granularity and zone, amendment timing, cancellation effect, and legacy-evidence policy in #1219.
2. **Sales:** the existing V09003/V09004 implementation provides append-only commitment, amendment and customer-cancellation records, authorized idempotent commands, captured zone/event times, and optional Catalog base snapshots without changing order lifecycle behavior.
3. **Sales:** issue #1219 adds the bounded `searchOrderPromiseEvidence` contract, including orders without a promise, deterministic paging, event history and a transaction-serialized Sales watermark, with public-interface tests for approved event rules, pagination, as-of boundaries, token scope/expiry and concurrent changes.
4. **Fulfillment and Integration/Reporting:** independently accept and implement complete delivery-outcome evidence, then compose it with the Sales read through public APIs under separately assigned issues. Planning should sequence Sales evidence and Fulfillment evidence before any OTIF aggregation; this proposal adds no dependency edge, metric, denominator, or delivery policy.

## Existing test anchors and required future regressions

- `SalesServiceTest.reservationFulfillmentBillingAndCancellationReconcile` and `SalesServiceTest.negotiatedPriceAmendmentCommissionAndValidation` cover current internal quantity amendment/cancellation behavior; `SalesServiceTest.datedReservationFulfillmentUsesPhysicalDateAndRejectsConflictingRetries` distinguishes shipment date from a commitment.
- Test that draft creation, quote conversion, `submitOrder`, internal amendment, `cancelRemaining`, and shipment alone produce no customer-promise event. Verify only the selected explicit customer-acceptance command can create one.
- Test the ratified order-level date, captured-zone stability after Platform settings change, unique append-only revision identity, accepted/recorded timestamp boundaries, changed retries, rollback, authorization and cross-entity isolation; no line-date variant is authorized.
- Test customer cancellation with several lines and partial quantities before and after the prior date; prove old revisions remain unchanged and later-recorded evidence does not alter an earlier watermark. Test legacy orders with no evidence and no imports; never derive dates from order or shipment fields.
- Test stable first/last/empty/max-size pages, no-promise rows, deterministic event ordering, token reuse across concurrent updates, and invalid or cross-entity tokens. Issue #1219 supplies these Sales read regressions; no Reporting tests are added.

## References

- `specs/00-architecture.md` (UTC event instants, business dates, entity zones, public API ownership and read snapshots).
- `specs/09-sales.md`, `specs/10-fulfillment.md`, and `specs/24-reporting.md`.
- `docs/agents/logistics/fulfillment-otif-proposal.md` (accepted evidence boundary; Sales decisions are ratified in #1219, while Fulfillment and Reporting remain separately scoped).
- `erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesService.java`, `SalesOrder.java`, `SalesOrderLine.java`, and `SalesHistory.java`.
- `erp-sales/src/main/java/org/kitchensink/erp/sales/internal/JdbcSalesService.java` (`submitOrder`, `amendLine`, `cancelRemaining`, dated `fulfillReservation`).
- `erp-sales/src/main/resources/META-INF/kitchensink/sales/db/migration/V09001__sales_orders_and_fulfillment.sql`, V09003, V09004, and V09005 (Sales orders, commitment events, line snapshots and evidence watermarks/tokens).
- `erp-sales/src/test/java/org/kitchensink/erp/sales/internal/SalesServiceTest.java` (current amendment, cancellation and dated-shipment regression anchors).
- `erp-platform/src/main/java/org/kitchensink/erp/platform/api/PlatformService.java` (`entityTimeZone`).