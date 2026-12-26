<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Restricted production-loader contract — PROPOSED

AI-generated educational project. Not production software.

- **Work package:** KS-REC-529 / issue #1576; parent #819.
- **Status:** **PROPOSED, documentation only.** This proposal adds no application API, migration, seed content, or behavior. Integration review is tracked by #1577; the implementation follow-up is #1578.
- **Source audit baseline:** `origin/master` `a7b4f1f20b1baaf9c13b749bd836f239cca8a1ca`.
- **Related stage:** REQ-0002 stage 4B / issue #1566. Stage 4A is integrated in #1575. At this audit, #1566 and #1578 are blocked pending this contract; no open PR conflicts with the loader or Manufacturing files.

## Decision

Add one Manufacturing-owned, loader-only operation to release an existing work-order draft on an explicit historical business date. Keep the ordinary `WorkOrderProductionService.release` signature, current-time behavior, route selection and authorization unchanged. The new operation supplies the release business date needed by the already-existing `confirmOperation` lower-bound check; it does not backdate recording timestamps or introduce another production, Inventory, WIP, or accounting path.

Illustrative contract:

```java
public interface WorkOrderProductionLoaderService {
    WorkOrder releaseAsOf(Actor actor, long entityId, long workOrderId,
                          String reason, LocalDate releaseDate);
}
```

Place this contract in a dedicated `org.kitchensink.erp.manufacturing.loader` package and qualify-export that package only to `org.kitchensink.erp.demodata`. Register its bean in Manufacturing configuration and inject it only into the Demo Data loader. Do not add a controller, ordinary-user form, route, or `erp-app` loader consumer. A qualified JPMS export narrows named-module compile-time access, but is not a security boundary inside Manufacturing; every invocation must still require `Actor.Role.ADMIN` and verify the actor's access to the selected entity before any mutation.

The implementation should reuse the existing locked, transactional release path. The ordinary method derives its current UTC business date from the same `Instant` it records as `occurredAt`; the loader method uses the supplied `releaseDate` and separately records the actual current instant. Both call Platform audit at the real processing time. The effective routing revision is selected using the release business date, not the loader's current date, then frozen as it is today. The existing BOM snapshot remains selected by `WorkOrderDraftRequest.requiredOn` at draft creation.

## Production-path time audit

| Path | Current business date and `clock.instant()` behavior | Effect on dated history |
| --- | --- | --- |
| Release — `WorkOrderProductionService.release` / `JdbcWorkOrderProductionService.release` | `clock.instant()` becomes the release event's `occurredAt`; its UTC date also selects the effective routing revision. The history event has no separate business-date column. | **Blocks.** When a Tiny/Small/Medium fixture is released during a later load, `confirmOperation` sees the load-day UTC date as the release date. A confirmation on or before the fixed demo `endDate` is then rejected as pre-release. Route selection would also use the wrong date even if only that comparison were relaxed. |
| Component issue — `recordComponentIssueRun` and Workflow `issueComponents` | `ProductionIssueCommand.issueDate` is passed to Inventory and the Manufacturing run. Manufacturing separately records `recordedAt = clock.instant()`; the first `IN_PROGRESS` event uses that actual recording instant. `ProductionRunWorkflowServiceImpl.issueComponents` does not call `clock.instant()` itself; its participant writes and audit remain at actual processing time. | Does not require a new as-of API: the business date is already explicit and the recorded/audit time remains actual. The current path does not enforce the loader's `endDate` or sequence every issue date after release; the Demo Data part must enforce those bounds before calling it. |
| Operation confirmation — `confirmOperation` | `OperationConfirmationRequest.confirmedOn` selects the effective work-center rate and is persisted separately from `confirmedAt = clock.instant()`. The service rejects future dates and dates earlier than the UTC date of the release event. The request fingerprint includes `confirmedOn`; Platform audit time is actual. | **Blocked only by the release-date source.** Keep the same inclusive “on or after release” and “not in the future” rules, but read a persisted release business date when present. For legacy events without one, fall back to `LocalDate.ofInstant(occurredAt, UTC)` to retain current behavior. |
| Output report — `recordOutputReport` and Workflow `recordOutputReport` | `OutputReportRequest.businessDate` is persisted separately from Manufacturing `recordedAt = clock.instant()`. `JdbcOutputReportWorkflowService.recordOutputReport` does not call `clock.instant()` itself; it passes that business date to Manufacturing and the explicit `receiptDate` to finished-output posting. It rejects a receipt date before the report date and includes the date/bin in retry matching. Workflow and participant audit events remain actual recording times. | Does not require a new as-of API. Manufacturing and Workflow do not know the Demo Data `endDate` and do not enforce the full prior-event sequence; the seed part must do so. Workflow already owns the single accepted-output receipt path. |

`JdbcWorkOrderService.createDraft` also uses `clock.instant()` for `createdAt` and the initial DRAFT event. These are real record/audit times, not a prior historical production business event; do not backdate them or compare `releaseDate` with them. A work order's `requiredOn` selects its BOM snapshot and is not the release event date. Stage 4 does not need `WorkOrderProductionService.complete`: the production plan requires accepted finished goods, not a competing final-WIP close.

## Business dates, audit time, and validation

- The loader passes deterministic business dates derived from the fixed seed and its `DemoLoadContext`; it never manipulates the `Clock`. Manufacturing verifies `releaseDate` is not after its current UTC date. The Demo Data part independently verifies that every completed production business date is within the run's history window and no later than its `endDate`, as required by REQ-0002-R2. Manufacturing and Workflow do not receive that run end date and must not accept it as caller-asserted authority.
- For a work order, the seed part keeps the dated production sequence nondecreasing: `releaseDate` ≤ each component `issueDate` ≤ its operation `confirmedOn` dates ≤ each output `businessDate` ≤ the associated finished-goods `receiptDate`. Apply the same rule across repeated issue runs and partial output reports. `receiptDate` may equal, but cannot precede, the report business date. Scheduled/planned dates may follow the end date where REQ-0002-R2 permits; completed production events may not.
- The release date is the first production business event. There is no historical DRAFT-creation date to compare against: `createdAt` and the DRAFT `occurredAt` remain the real time the loader created the draft. Do not reinterpret `requiredOn` as a previous event.
- Preserve existing validation and state rules: only an authorized administrator can release a DRAFT; freeze the unique route effective on `releaseDate`; only RELEASED/IN_PROGRESS work orders can issue material; confirmations still require an IN_PROGRESS work order, a frozen operation, no active duplicate confirmation, an effective rate, `confirmedOn` on or after release and no later than today; reports still require valid, explicit material/cost evidence and an IN_PROGRESS routed order. Do not relax stock, quantity, lineage, cost-allocation, output-disposition, entity, or transaction validation.
- Keep `release` retries atomic and deterministic. A `releaseAsOf` retry on an already RELEASED work order returns the original snapshot only when its normalized reason and persisted `releaseDate` match exactly; a changed date or reason is a conflicting replay and fails without another event or audit. A first successful call writes one release event/audit; a transaction failure rolls all its writes back. Do not add a second request-key scheme to this one-time transition.
- Existing issue-run, confirmation, and output-report retries continue to include their business dates in the stored request match/fingerprint. A changed date under a reused key fails; an exact retry creates no duplicate Inventory movement, run, confirmation, allocation, report, receipt, journal, or audit. The Demo Data part retains its existing atomic-per-part rollback and same-version/profile/end-date resume behavior.
- Event `occurredAt`, run `recordedAt`, `confirmedAt`, report `recordedAt`, Inventory recording instants, and Platform/Workflow audit instants always represent actual processing time. Store business dates separately; never convert a past business date to midnight or substitute it for an audit timestamp.

## Additive schema and module boundaries

The Manufacturing migration directory currently ends at `V14012__manufacturing_output_report_accepted_evidence.sql`. Append `V14013__manufacturing_work_order_release_business_date.sql`; do not edit V14001–V14012. Add nullable `release_business_date DATE` to `manufacturing_work_order_event`, meaningful only for the RELEASED transition. New ordinary releases persist the UTC date of their real release instant; loader releases persist the supplied date. Keep existing rows null rather than backfilling an inferred business date. Expose the optional release date on `WorkOrderHistoryEntry`; for an old row with no value, confirmation retains its existing `occurredAt`-UTC fallback. Fresh-install and V14012-upgrade tests must both pass.

The current integrated graph already has direct `demo-data -> manufacturing` and `demo-data -> workflow` edges (the Manufacturing edge arrived with stage 4A/#1575). Therefore no new Maven dependency or direct-edge table entry is needed for this proposal. Add only the qualified JPMS export for the loader package. The seed part continues to use `ProductionRunWorkflowService` and `OutputReportWorkflowService`; Workflow continues to call public Manufacturing/Inventory APIs. Do not add a reverse Manufacturing-to-Demo-Data dependency or let Demo Data write Manufacturing, Inventory, Workflow, or Accounting tables.

This proposal supersedes the older source baseline in `docs/agents/integration/req-0002-production-volume-plan.md` for the release-date finding. Its noted missing Manufacturing module edge is stale at this audit baseline; the current `docs/module-dependencies.md`, POM, and module descriptors already register it. The production-volume plan remains the authority for stage-4 quantity/cost/recovery invariants, not permission to implement them in this issue.

## Stage-4 integration guardrails

After #1578 is implemented and accepted, #1566 can use the new release operation alongside the existing public dated issue, confirmation, and output commands. It must use actual Inventory movements, frozen operation confirmations, persisted `ProductionCostAllocation`s, and explicit good/scrap/rework output shares. `OutputReportWorkflowService.recordOutputReport` already posts accepted good output; do not post the same report or receipt a second time. Do not synthesize caller costs or balancing journals, consume the held #1506 receipt line, call `complete`, or duplicate the independent #1506 inspection story. Keep production part writes and its part-status row in the existing single transaction so failure/retry does not leave partial history.

## Worked example

For a Tiny run with `endDate = 2025-11-30`, a DEMO-MFG order may be drafted while the seed is loaded on a later real date. Suppose its first production business events are release `2025-06-03`, component issue `2025-06-04`, operation confirmation `2025-06-05`, output report `2025-06-06`, and finished-goods receipt `2025-06-06`. All completed business dates are within the seed window and no later than `endDate`; the confirmation is after release, and the receipt is not before the report. Persist the release event's `occurredAt`, run `recordedAt`, confirmation `confirmedAt`, report `recordedAt`, and audit instants at their actual later processing times. An exact release retry with the same reason/date is a no-op; changing the date under the released order is rejected.

## Estimate and required verification when implemented

| Follow-up | Estimate | Scope |
| --- | --- | --- |
| Manufacturing contract (#1578) | 150–250 production LOC; 200–350 test LOC | Qualified loader API/configuration, shared release path and date-aware route freeze, release-event business-date persistence/read model, additive migration, and regression coverage. |
| Demo Data stage 4B (#1566) | 350–650 production LOC; 300–450 test LOC | Ordered deterministic production part, dated calls through public APIs, accepted output and scenario wiring, retry/reconciliation coverage, and actual load evidence; recheck the plan estimate against integrated stage 4A before implementation. |

Manufacturing tests must cover: ADMIN and same-entity authorization before side effects; no new MVC route or ordinary-module access to the qualified package; an as-of release selecting the route effective on its date; ordinary release retaining current behavior; release date at today and a past date accepted, future date rejected; exact reason/date retry without duplicate audit/history; conflicting date/reason replay rejected; rollback on audit failure; confirmation immediately before/on/after the release boundary and after today; confirmation using the release business date; and legacy V14012 release rows preserving the old UTC-timestamp boundary. Exercise fresh and V14012-upgrade migration paths with old rows left null.

Stage-4 integration tests must use fixed dates and real public Workflow/Manufacturing/Inventory operations. Verify each completed business date is no later than `endDate` and follows the prior business event; run/output/receipt retries are idempotent and changed-date replays fail; injected part failure rolls back the full part and a same-profile/date retry matches uninterrupted references/counts; actual costs and source movements reconcile; accepted good output is received once; scrap/rework and residual WIP remain correct; and no journal or held inspection receipt is fabricated or duplicated.

## References and evidence

- `specs/requirements/REQ-0002-realistic-demo-data.md` (R2, R12, stage 4) and `specs/25-demo-data.md`.
- `docs/agents/integration/req-0002-production-volume-plan.md` (stage 4 invariants; prior source baseline `4d1371077be081fdd301febbb8d0c24fc8dcc16d`).
- Prior restricted-loader precedent: `docs/agents/core/restricted-quotation-loader-contract.md` and `docs/agents/operations/restricted-service-ticket-loader-contract.md`.
- Current source: `WorkOrderProductionService`, `JdbcWorkOrderProductionService`, `WorkOrderHistoryEntry`, `ProductionRunWorkflowService`, `OutputReportWorkflowService`, `ProductionRunWorkflowServiceImpl`, and `JdbcOutputReportWorkflowService` at `origin/master` `a7b4f1f20b1baaf9c13b749bd836f239cca8a1ca`.
- **Verification:** read-only source audit at the SHA above. No application tests were run because this issue proposes a contract and changes no application code. `scripts/check-licenses.sh` passed (2,471 files, 0 errors); run the staged diff whitespace check before submission.