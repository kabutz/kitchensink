<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# REQ-0002 stages 4–5: production history and volume plan

AI-generated educational example. Not production software.

**Audit baseline:** `origin/master` `4d1371077be081fdd301febbb8d0c24fc8dcc16d`.
This is a planning document only; it does not authorize demo-data or module
implementation in this issue.

## Integrated baseline and boundaries

- REQ-0002 stages 1–3 are present in `erp-demo-data`: purchase receipts,
  receipt-matched supplier settlement, return/refund history, and the DEMO-MFG
  receiving-inspection story are already separate ordered `DemoPart` beans.
  `DemoQualityInspectionHistoryPart` runs at order 410 and owns the failed
  inspection, Inventory quarantine and `ACTION_REQUIRED` nonconformance story.
  Do not recreate that story or consume its held receipt line.
- The public production path is available. Manufacturing owns BOM revisions,
  work centers, routing revisions, effective-dated work-center rates, work
  orders, confirmations and cost allocations. Workflow's
  `ProductionRunWorkflowService.issueComponents` issues actual Inventory stock
  and records the Manufacturing run atomically. Its
  `OutputReportWorkflowService.recordOutputReport` records explicit material
  and operation allocations and posts accepted good lines to finished-goods
  Inventory; scrap and rework do not enter finished stock.
- `OutputReportWorkflowService` already calls
  `WorkflowFinishedOutputService.postAcceptedOutput`. A seed part must not
  post the same report a second time. WIP returns are a distinct Workflow
  command and are not implicit output or stock adjustments.
- `WorkOrderProductionService.complete(Actor, entityId, workOrderId)` exists,
  but it is a Manufacturing state gate, not a Workflow final-WIP close. Stage 4
  only needs good finished goods to be receivable; it does not depend on #742's
  remaining terminal-close work and should not call `complete` or add a competing
  completion operation.
- The current `erp-demo-data/pom.xml`, `module-info.java` and
  `docs/module-dependencies.md` already include direct `erp-workflow` edges,
  but not `erp-manufacturing`. Calling BOM, Routing, WorkCenterRate or
  WorkOrderProduction APIs requires a direct Maven dependency on
  `erp-manufacturing` and `requires org.kitchensink.erp.manufacturing;`. The
  implementation PR should coordinate the corresponding direct-edge table
  update with Core; this planning issue does not edit the canonical graph.

## Stage 4 — production for DEMO-MFG

The target table gives production orders as a total but does not state their
company allocation. Proposed interpretation: put all production orders in
DEMO-MFG, the only company whose R6 character includes manufacturing; ask
Planning/owner to record this assumption before the implementation issues are
marked ready. Do not reuse the unrelated 15% Manufacturing share of sales orders.

Proposed ordered slices (estimates are planning ranges, not measured counts):

| Slice | Owner and estimate | Scope and acceptance |
| --- | --- | --- |
| 4A — manufacturing recipe and input supply | Integration; 180–300 production LOC, 150–250 test LOC. Manufacturing, Logistics and Finance review the owner APIs and postings. | After existing master/fiscal/purchase and order-410 Quality parts, add stable DEMO-MFG component/finished SKUs, effective BOM and routing revisions, work center/rate setup, and sufficient available component stock. Use Catalog, Manufacturing, Procurement, Inventory and Workflow public operations. Any new PO receipt must use `PurchaseReceiptPostingWorkflowService` and be included in matched settlement, or use the existing documented opening-stock operation; do not leave unexplained Inventory/accrual balances. Tests cover effective dates, retry and that quarantined stock is unavailable. |
| 4B — deterministic production history and output | Integration; 350–650 production LOC, 300–450 test LOC. Depends on 4A and the integrated #1053–#1056 output chain, #1529 returns where used, and the accepted #774 cost boundary. | Add an ordered production `DemoPart` after order 410 and the input supply, before supplier settlement at orders 480–482. For Small/Medium, target 60/300 work orders in DEMO-MFG and distribute their business dates through the 24-month window. Release each order; issue actual source quantities through `ProductionRunWorkflowService`; confirm frozen operations using `OperationConfirmationRequest.confirmedOn`; read the resulting `ProductionCostAllocation`s; then record explicit good/scrap/rework output shares through `OutputReportWorkflowService`. Good lines create the real finished receipt; scrap, rework and residual value remain in their accepted WIP/ledger states. Publish one distinct DEMO-MFG production scenario that links to a real existing view. |
| 4Q — independent composed acceptance | QA; 0 production LOC, 300–450 test LOC. Begins after 4B is integrated. | Verify the real public-API journey at Tiny and Small/Medium, including deterministic reload, injected part failure/retry, good receipt, scrap/rework, residual WIP and final stock/ledger reconciliation. Preserve #229's existing company-wide reconciliation; extend evidence only for production effects rather than duplicating its tests. |

### Stage 4 invariants

- `DemoLoadContext.random(partKey)` is the only content RNG; request keys and
  references derive from stable part/entity/order identities, never wall-clock
  time. Use the fixed business dates and the existing owner APIs' real audit
  timestamps. No completed issue, confirmation, report or receipt is dated
  after `endDate`.
- `JdbcDemoDataService` records each part's status independently and runs the
  complete `DemoPart.load` plus its count row in one transaction. A failure
  must roll back that part; a same-version/profile/date retry skips completed
  parts and reruns the failed one without duplicate stock, reports, journals or
  scenarios. Keep part keys stable; changing the part list/version requires a
  fresh database under the current R4 contract.
- Allocate authoritative source material and every active operation cost
  exactly once among good output, scrap, pending rework and explicit residual
  WIP. Zero-minute operations are valid; zero-cost totals are not a substitute
  for a real consumed output report. Do not derive caller costs from the BOM or
  create balancing journals.
- R13 acceptance must include the resulting Inventory quantity/value and mapped
  stock/WIP accounts, output disposition postings, supplier receipt accrual/AP
  treatment and a zero trial balance. Verify through owner read APIs, including
  Accounting and Inventory; no owner-table writes. Keep the existing #229
  Small/Tiny reconciliation gate passing.
- The #1506 inspection story remains its own scenario. Production uses a
  separately available source lot/quantity, never the quarantined failed line;
  the new production story must point to records that actually show the
  accepted output and current stock.

## Stage 5 — volume and profile enablement

The configured production-order targets are Small 60, Medium 300, Big 1,200
and Huge 6,000. `DemoProfile.BIG` and `HUGE` already contain target counts but
have `available=false`; keep them unavailable until every content part, story,
ratio and reconciliation supports those sizes. Scaling only the new production
part is not sufficient.

Current performance evidence is a pre-production baseline: `docs/demo-data-loader.md`
reports 120.667 s for the full Small test and 615.345 s for the full Medium
test, measured on Java 25, two CPUs and **in-memory** H2; these test-method
times include assertions and are not isolated seed-only timings. The
`DemoLoadTimingTest` 1 ms measurement uses one trivial part and measures only
framework overhead. No file-backed database size is recorded. Repeat the
Medium measurement after Stage 4 and capture the closed `.mv.db` byte size;
record the fixed end date, seed version, Java/OS/CPU, elapsed full load and
actual manifest counts. Obtain an owner budget before setting new Big/Huge
time or disk thresholds; do not cut required content to meet an unapproved
budget.

| Slice | Owner and estimate | Scope and acceptance |
| --- | --- | --- |
| 5A — post-production Medium baseline | Integration + QA; 0 production LOC, 150–250 test/report LOC. | Run a fixed-date full Medium seed against a fresh file-backed H2 database after Stage 4; record elapsed time and the database size after clean shutdown, counts, environment and reconciliation results. Compare with the 615.345 s in-memory pre-production baseline; do not treat it as a directly comparable file-H2 measurement. |
| 5B — bounded volume recovery | Integration; 200–350 production LOC, 250–400 test LOC, conditional on measured transaction/runtime risk. | If one production part is too large for safe 1,200/6,000-order loads, add deterministic bounded partitions/checkpoints with stable keys and independent status/transactions. An injected mid-part failure must roll back only that partition; retry must match uninterrupted counts and references. Preserve the current same-recipe key-list check and document any recipe-version/fresh-database transition. |
| 5C — Big/Huge content coverage | Integration; 350–700 production LOC, 350–600 test LOC; split by content domain if forecast exceeds 750 production LOC. | Scale every existing and new content part to the declared size targets and company proportions, including production (1,200/6,000 in DEMO-MFG), without synthetic/orphan records. Verify actual counts, R9 ratios, R11 stories, determinism, R4 recovery and R13 reconciliation on demand. |
| 5D — enablement gate | Integration with independent QA; 100–200 production LOC, 200–350 test LOC. Depends on 5A–5C and owner-approved resource budgets. | Only then set `DemoProfile.BIG/HUGE.available()` true and expose those profiles. A fresh file-backed run at each size must complete, return an accurate manifest, pass recovery/reconciliation checks, and publish measured duration and database bytes. Otherwise leave the profile disabled. |

## Open planning decisions

- Confirm whether the entire production-order target belongs to DEMO-MFG; the
  R6 company descriptions imply it, but the REQ-0002 size table does not give a
  production-order split.
- Decide whether additional component supply is matched through the existing
  supplier-settlement part or funded through an explicitly documented opening
  balance; either path must preserve R13.
- Reconcile the R1 phrase “Small is checked in the normal build” with the
  current README, which runs TINY by default and tags Small/Medium tests `slow`.
- Planning should publish separate ready packages in dependency order after
  resolving these decisions; this document creates no issues and changes no
  application code.

## Verification

Read-only audit of `origin/master` `4d1371077be081fdd301febbb8d0c24fc8dcc16d`;
no application tests were run for this planning-only change. The existing
615.345 s Medium figure is quoted from `docs/demo-data-loader.md`, not rerun.