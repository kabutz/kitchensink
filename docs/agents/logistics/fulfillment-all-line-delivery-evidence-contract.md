<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fulfillment all-line delivery-evidence contract — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-340 / issue #1134; parent #218; evidence boundary [#912](https://github.com/kabutz/kitchensink/issues/912).
- **Status:** **PROPOSED, documentation only.** This document adds no API, schema, delivery policy, OTIF rule, or implementation and makes no owner-approval claim.
- **Evidence baseline:** integrated `origin/master` `5408fab22c05d9ce0be74e0d26646b9014042768`. The Sales proposal from #1133 is integrated by [PR #1144](https://github.com/kabutz/kitchensink/pull/1144) but remains **PROPOSED**; the submitted-order cohort from #1416 is integrated and supplies this contract's Sales line population.

## Ownership and boundary

Fulfillment owns persisted shipment, tracking, delivery-proof and shipment-to-Sales-line links. Inventory owns physical issue movements and their base-unit quantities. Sales owns order and order-line identity and all customer commitment, promise, amendment and cancellation evidence. A later Reporting consumer may compose these public reads; it must not join module tables.

This contract defines only the physical delivery evidence Fulfillment can expose. It does not define whether an order or line is eligible for an OTIF cohort, a promised quantity/date, customer-accepted changes, on-time/late classification, an OTIF numerator or denominator, or a KPI. Those remain outside Fulfillment and must not be inferred from `SalesOrder.orderDate`, shipment status, dispatch, a carrier quote, or shipped quantity. The accepted #912 evidence boundary requires authoritative Sales commitments and complete Fulfillment outcomes before a report can be available.

## Existing evidence and gap

- `FulfillmentService.openDeliveredEvidenceSnapshot` captures an inclusive `asOf` and a tracking-event high-watermark. `searchDeliveredEvidence` then requires an exact SKU/batch/serial, an Inventory issue link, and matching persisted `DELIVERED` proof/event evidence. A valid identity with no delivered matches is an empty complete page; `BULK` is `UNTRACEABLE`, and an identity without movement evidence is `UNAVAILABLE`.
- The existing query pages delivered shipment/movement evidence, not the population of Sales lines. It cannot return a Sales line that has never been shipped, and its lot/serial identity filter cannot provide bulk evidence.
- Fulfillment already stores the Sales order ID on the wave/shipment and `salesLineNumber` on the wave/shipment line. The shipment line also identifies its wave line and, after issue, the Inventory movement. `FulfillmentStockEffect` exposes the immutable movement ID and movement-line number. The stable cross-module line key is therefore `(entityId, salesOrderId, salesLineNumber)`, not SKU, order reference, reservation ID, recipient, or shipment line alone.
- The existing Sales-owned `SalesService.searchSubmittedOrderCohort` from #1416 supplies the submitted-order line population: each `SalesSubmittedOrderCohort` carries immutable first-submission line snapshots, and its bounded page exposes a stable `snapshotToken`, `snapshotWatermark` and total. Use those lines, including lines with no Fulfillment shipment; no second Sales line enumerator is needed. This source is administrator-only, so the composite must preserve that authorization unless the Project Owner approves a different source/access contract.
- `SalesService.searchOrderPromiseEvidence` from #1219 is not that population. It pages promise, amendment and cancellation evidence; its `NO_PROMISE` row is order-level and has no line number or SKU. It cannot enumerate every submitted order line, so do not substitute it or infer the population from shipments.
- The submitted-order cohort is individually stable, but its implementation runs `REQUIRES_NEW` and cannot join the shared Reporting/Fulfillment capture described below. Until that existing public read can participate in the coordinator's transaction, independent source tokens do not prove one consistent cut and the composite result remains `UNAVAILABLE`.
- The merged Sales proposal #1133 describes proposed commitment evidence, not an accepted delivery rule. Its promise date/quantity rules, amendment semantics, cancellation choices and legacy-order policy remain Sales/owner decisions. This document neither changes nor relies on those choices.

## Proposed result and line mapping

The outcome page should contain one row per Sales order line in the Sales source population bound to the snapshot, including lines with no shipment or delivery proof. A Sales line maps by `(entityId, salesOrderId, salesLineNumber)`; `skuId` and base-unit identity are consistency checks, not substitutes for that key. Repeated SKU lines remain distinct.

Each line row should provide:

- the entity/order/line identity and SKU identity needed to join to Sales evidence through public APIs;
- the Inventory Catalog base-unit code and `deliveredBaseQuantity` as of the snapshot;
- an explicit line evidence state, such as `PROOF_AVAILABLE`, `NO_PROOF_AS_OF`, or `UNKNOWN`;
- the distinct proof-backed movement-line evidence contributing to the quantity, including shipment ID and line reference, Inventory movement ID and line number, delivery-event ID, base quantity, carrier-reported `deliveredAt`, Fulfillment `evidenceRecordedAt`, and a local proof reference.

The line page is ordered deterministically by `(salesOrderId, salesLineNumber)`, not by shipment or event. For every Sales line in the snapshot, emit a row even when its evidence list is empty. `NO_PROOF_AS_OF` may carry zero delivered quantity only when the Sales population and Fulfillment sources are complete at the requested cutoff. If the line or its physical evidence cannot be authoritatively reconciled, retain an explicit `UNKNOWN` state; do not omit it or disguise missing evidence as zero.

## Delivery-proof and split-shipment rules

- Count physical quantity only when an immutable Inventory issue movement line is linked to the Sales line through the Fulfillment shipment line and has matching persisted `DELIVERED` tracking-event and proof evidence. A confirmation, dispatch, `IN_TRANSIT` state, exception, rate quote, or recipient text alone is not delivery proof.
- Use the Inventory movement's base-unit quantity and unit code. Do not convert through the current Catalog factor or use mutable Sales quantities as a substitute for physical evidence.
- For split shipments, return each distinct qualifying movement-line proof and sum its base quantity once under the Sales line key. Retries or duplicate tracking/proof rows must not count the same `(entityId, inventoryMovementId, movementLineNumber)` more than once. Conflicting Sales, shipment, Inventory or proof links are an invariant failure or explicit `UNKNOWN`, never a successful zero.
- Bulk lines are eligible for the same proof path without batch or serial identity: the exact Inventory movement line and Sales-line link provide physical quantity. Do not carry forward the current exact-identity query's `UNTRACEABLE` result as a bulk policy for this all-line contract.
- A later return does not erase the fact or time of an earlier delivery proof. This read does not calculate net retained quantity; any return-adjusted customer commitment or KPI treatment is a separate Sales/Reporting decision.
- Delivery evidence reports physical proof and timestamps only. It does not decide whether a delivered quantity was in full or on time; the consumer must use an independently accepted Sales commitment and its captured date interpretation.

## As-of snapshot and completeness

The snapshot uses an inclusive UTC `Instant asOf`. Include a delivery proof only when its carrier-reported `deliveredAt` and Fulfillment-recorded `evidenceRecordedAt` are both at or before `asOf`, its tracking event is within the captured committed-event watermark, its persisted proof agrees with that event, and its shipment/Inventory link was recorded by the cutoff. A backdated carrier time recorded after `asOf` is absent from that earlier snapshot. A later snapshot may include it. Preserve the actual Instants; Sales owns any promised-date time-zone interpretation.

The opaque snapshot token must bind the entity, `asOf`, the `searchSubmittedOrderCohort` source token and watermark, the Fulfillment tracking-event high-watermark, and any filters. Recheck entity read access on every page; reject malformed, expired, mismatched or cross-entity tokens. Do not assume a database identity value by itself is commit order. The Sales cohort token freezes its own population, but its current independent transaction does not align that population with the Fulfillment cutoff; both the Sales token and a shared capture boundary are prerequisites for all-line completeness.

The future Reporting coordinator must own the composite capture transaction. Choose one inclusive UTC `asOf`, then capture the Sales cohort token/watermark and Fulfillment tracking-event high-watermark from the same commit-visible database snapshot in one `REPEATABLE_READ` boundary.

Fulfillment's existing `openDeliveredEvidenceSnapshot` and `searchDeliveredEvidence` use default `REQUIRED` propagation and can join that boundary. The snapshot opener also takes a legal-entity `FOR UPDATE` lock; Integration must verify whether the supported H2/Spring path permits that lock in a `readOnly=true` coordinator. If not, the owner must explicitly accept a non-mutating `REPEATABLE_READ` coordinator with the read-only flag disabled; it still performs no business writes.

Sales' existing `searchSubmittedOrderCohort` uses `REQUIRES_NEW`, which suspends the coordinator; the smallest source change is for Sales to make that existing public read participate with `REQUIRED` while retaining `REPEATABLE_READ` when called standalone. Reporting starts the shared boundary and binds the exact source cutoffs, `asOf`, entity, actor and filters into the composite cursor; reuse them unchanged on every page. Event timestamps determine whether evidence is within `asOf`; they do not prove that a row was committed at capture, and an identity maximum alone is not a committed-source watermark. A row committed after capture must not appear on a later page of that cursor, even when its recorded time is at or before `asOf`.

Until the Sales participant change and shared capture are accepted, integrated and used, the result is `UNAVAILABLE`, not `COMPLETE` based on independently captured sources. The proposed #1133 promise-event token is not a substitute for the submitted-order line population.

Page-level completeness is distinct from a line's proof state:

- `COMPLETE` means the entire Sales line population and every relevant Fulfillment source at the snapshot are represented across the bounded result; a line with no qualifying proof is then explicitly `NO_PROOF_AS_OF`.
- `INCOMPLETE` means a source page or the allowed result-page range was truncated or could not be fully traversed. Consumers must not interpret absent rows as undelivered.
- `UNKNOWN` means a line is present but one or more shipment, movement or proof links cannot establish its outcome authoritatively. Preserve the line and reason rather than return a false zero.
- `UNAVAILABLE` means a required public source or stable source snapshot is not available. Do not fall back to mutable current reads or foreign-table access.

No report may publish an unqualified rate from an `INCOMPLETE`, `UNKNOWN` or `UNAVAILABLE` result. These states describe evidence coverage, not an OTIF result or customer-facing delivery status.

## Candidate paged public read

The names and DTOs below are proposals, not existing APIs. Preserve the existing exact-identity `searchDeliveredEvidence` contract for its current consumers; the all-line read is a separate query over Sales-line identity.

```java
FulfillmentDeliveryOutcomeSnapshot openDeliveryOutcomeSnapshot(
        Actor actor, long entityId, Instant asOf);

FulfillmentDeliveryOutcomePage searchDeliveryOutcomeEvidence(
        Actor actor, long entityId, String snapshotToken, int page, int size);
```

The snapshot response should expose the entity, inclusive `asOf`, Fulfillment event watermark, opaque Sales population token and the opaque paging token. Each page should carry the same snapshot identity, zero-based `page`, `size`, exact line `total`, `hasNext`, page-level completeness, and immutable line rows. Use the existing Fulfillment bounds of page 0–1000 and size 1–100 unless Core/Integration accepts a shared alternative. The token must be reused for every page; a changed or expired token fails rather than silently restarting. Recheck the selected authorization on every page; because the reused Sales cohort is administrator-only, the composite must preserve that gate unless the Project Owner approves a different source/access contract. Report invalid paging/token or missing entity normally, and perform no stock, Sales, audit or journal mutation.

The Sales population source already exists as `SalesService.searchSubmittedOrderCohort` (#1416); reuse its immutable first-submission lines, not `searchOrderPromiseEvidence` or a duplicate enumerator. Its current `REQUIRES_NEW` transaction is not aligned with the Fulfillment snapshot, so the composite remains `UNAVAILABLE` until the existing Sales read can join Reporting's shared capture. Do not infer the population from shipment rows or access Sales storage directly.

## Implementation slices and owners

Estimates are rough focused engineer-days, excluding review/CI and contingent on the owner's decisions; they are planning guidance, not approval to implement.

1. **Project Owner (decision; about 0.5 day):** approve Reporting as owner of the outer shared capture; decide whether the existing Sales cohort read may change from `REQUIRES_NEW` to `REQUIRED`, or must expose an explicit transaction-participating variant; decide whether the Fulfillment `FOR UPDATE` lock is supported with `readOnly=true` or requires a non-mutating coordinator with that flag disabled; and confirm whether the composite remains administrator-only. Recommendation: reuse `searchSubmittedOrderCohort` with `REQUIRED`, preserve its standalone `REPEATABLE_READ` transaction and administrator gate, and retain read-only mode if Integration confirms the lock works there; otherwise allow only the lock-required transaction mode with no business writes. Do not add another line enumerator or broaden Sales access implicitly. Keep #1133 customer-promise and KPI choices separate and PROPOSED.
2. **Sales (implementation; 1–2 days) / Core (contract review; about 0.5 day):** make the existing public `searchSubmittedOrderCohort` participate in a caller's shared `REPEATABLE_READ` transaction, retain its stable token/watermark and standalone behavior, preserve its administrator authorization, and add focused participation/token regression coverage. Core reviews the public boundary; Sales owns the service change.
3. **Fulfillment (implementation; 4–6 days):** add the proposed outcome DTOs and paged public read, bind the participating Sales cohort and existing Fulfillment event watermark, map each line by entity/order/line identity, and aggregate only distinct proof-backed Inventory movement lines in base units. Preserve the existing exact-identity query and module-owned persistence.
4. **Reporting (implementation; 2–3 days):** own the read-only `REPEATABLE_READ` composite coordinator, capture both source tokens in its one shared transaction, and reuse those cutoffs for every page. Reuse the already-declared Sales and Fulfillment Maven/JPMS edges; no dependency addition is needed. Reporting owns eligibility and KPI calculations, which this proposal does not add.
5. **Fulfillment QA (verification; 2–3 days):** cover bulk proof, no shipment, unproven shipment, split shipments, duplicate/retried evidence, conflicting links, exact `asOf` boundaries, late-recorded backdated proof, stable paging, page-bound incompleteness, actor/entity isolation, the shared commit-visible cut and read-only side effects.
6. **Integration (verification; about 0.5 day):** confirm the existing Reporting-to-Sales and Reporting-to-Fulfillment edges, module graph acyclicity and startup wiring; do not add duplicate declarations.

## Required future regression examples

- Bulk Sales line with a 10-base-unit Inventory issue, 6 units delivered with matching proof before `asOf`, and 4 delivered after: the earlier snapshot exposes only the first 6; the later snapshot can expose both distinct movement lines. No on-time percentage is computed here.
- A Sales line with no shipment appears with zero quantity and `NO_PROOF_AS_OF` only when the complete Sales population and Fulfillment evidence have been traversed.
- A split line with proof for multiple shipments is returned once as a Sales-line row with separate movement/proof references and a sum that cannot double-count a repeated event or retry.
- After capturing the Sales source token and Fulfillment watermark and reading page one, concurrently commit a Sales population/source row and qualifying Fulfillment proof whose source times are within the fixed `asOf`. Every remaining page using the original composite cursor must retain its captured total and ordering and exclude those late commits; a fresh composite capture may include them only if they satisfy the same cutoff rules. Exercise a sales-line key that would otherwise sort into an already-read page, and verify the test uses public APIs and committed-source barriers rather than assuming maximum identity is commit order.
- A backdated `deliveredAt` whose proof is recorded after an earlier `asOf` is excluded from that snapshot; an event or proof link outside the captured watermark cannot shift an existing page sequence.
- A missing Sales population page, a page-bound truncation, or a conflicting Inventory movement link yields `INCOMPLETE`, `UNAVAILABLE` or `UNKNOWN` as defined above, never an omitted line interpreted as zero.
- Verify repeated page reads do not change Sales, Fulfillment, Inventory, audit or journal state; verify foreign-entity identifiers and tokens are denied.

## References

- [`specs/00-architecture.md`](../../../specs/00-architecture.md) (public API ownership, entity boundaries and no foreign-table reads).
- [`specs/09-sales.md`](../../../specs/09-sales.md), [`specs/10-fulfillment.md`](../../../specs/10-fulfillment.md), and [`specs/24-reporting.md`](../../../specs/24-reporting.md).
- [`docs/module-dependencies.md`](../../module-dependencies.md), `erp-reporting/pom.xml` and `erp-reporting/src/main/java/module-info.java` already declare the Reporting-to-Sales and Reporting-to-Fulfillment edges. Reuse both; this proposal adds no dependency declaration.
- [`fulfillment-otif-proposal.md`](fulfillment-otif-proposal.md) (accepted evidence boundary; Sales promise and reporting decisions remain separate).
- [`sales-customer-commitment-proposal.md`](../core/sales-customer-commitment-proposal.md) and [issue #1133](https://github.com/kabutz/kitchensink/issues/1133) (reference only; still PROPOSED).
- [`FulfillmentService`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentService.java), [`FulfillmentDeliveryEvidenceSnapshot`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentDeliveryEvidenceSnapshot.java), [`DeliveredShipmentEvidence`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/DeliveredShipmentEvidence.java), [`DeliveredEvidenceCompleteness`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/DeliveredEvidenceCompleteness.java), and [`FulfillmentStockEffect`](../../../erp-fulfillment/src/main/java/org/kitchensink/erp/fulfillment/api/FulfillmentStockEffect.java) (existing traceable evidence and movement mapping).
- [`SalesService`](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesService.java), [`SalesOrder`](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesOrder.java), and [`SalesOrderLine`](../../../erp-sales/src/main/java/org/kitchensink/erp/sales/api/SalesOrderLine.java) (current public identity and mutable order snapshots).