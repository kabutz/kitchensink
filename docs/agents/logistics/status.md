# Logistics status

AI-generated educational example. Not production software.

Branch: feature/logistics. Base: 16edff5a74faaed8de5af7254879f4acc808d6e3.
Worktree verified: /Users/heinz/git/kitchensink-logistics. Reserved HTTP port: 8084.
No manually started application server or persistent runtime database.

## Module state

- Inventory PARTIAL: existing warehouse/bin, movement, receipt, reservation,
  transfer, count, adjustment, return, reorder, valuation and trace pages/APIs
  preserved. This session adds concurrent receipt retry safety, complete issue
  selection retry checks, active-storage allocation eligibility, return cent
  conservation and an authorized exact movement-ID read.
- Procurement PARTIAL: existing supplier sourcing, PO, approval/amendment,
  acknowledgment, partial receipt and vendor return workflows preserved. Added
  concurrent partial receipt retry/return reconciliation test. Purchasing receipts
  still do not create physical stock or journals.
- Fulfillment PARTIAL: existing picking, packing, carrier simulation, partial
  shipment, tracking, delivery and return/quarantine logic preserved. Added explicit
  physical-only/pending-accounting notices to index/shipment/return pages.
- Coupled posting BLOCKED: no Workflow orchestration or owner-accepted posting
  contract in this baseline. Integration must verify the spec 00 numerical case.
  This is not READY_FOR_REVIEW for the full assigned scope.

## Commits and files

- 0e1f3fd: receipt post retry returns original event; concurrent database regression;
  initial status, handoff and real public contract proposal.
- ab14033: issue selection retry checks, inactive allocation eligibility,
  concurrent reserve and procurement receipt tests, fulfillment labels and docs.
- Return/read checkpoint (this commit): InventoryService API/JdbcInventoryService/InventoryServiceTest,
  inventory README and logistics docs for return-cost conservation and movement read.

No POM, module edge, root wiring, shared presentation resource or migration changed.
Existing reserved migrations: V06001–V06999 / V07001–V07999 / V10001–V10999.

## Rules and evidence

| Rule | Regression evidence |
|---|---|
| INV-IDEM-01 | simultaneous and sequential receipt retries return one event; 10 units, one layer, value 400.00; viewer denied |
| INV-IDEM-02 | same SKU selections may regroup; changed lot/serial/bin/date rejected without a new event |
| INV-ALLOC-01 | inactive bin/warehouse cannot supply new reservations; failed request leaves no allocation; reactivation recovers |
| INV-ALLOC-02 | two synchronized requests for 6 of 10 yield one reservation, 6 reserved and 4 available |
| INV-COST-01 | original issue 3 units / 0.02; single-unit returns restore 0.01 / 0.00 / 0.01; mixed scrap/restock preserves allocated cost |
| INV-READ-01 | exact movement snapshot, original cost, missing ID, cross-entity ID and viewer denial |
| PROC-IDEM-01 | concurrent 4-unit receipt retry against PO 10 creates one receipt; one return yields 4 received / 1 returned; no physical movement invented |

## Actual commands

All final checks select Java 25 with
`JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home`.

- `./mvnw -pl erp-inventory -am clean verify`: PASS for initial receipt slice.
- `./mvnw -pl erp-inventory -am verify`: PASS after retry/allocation changes
  (12 inventory tests, zero failures/errors/skips), and after return correction.
- `./mvnw clean verify` outside sandbox: PASS at ab14033; inventory 12,
  procurement 11, fulfillment 5, DistributionIT 11; zero failures/errors/skips.
  Tests include packaged named-module launch, HTTP and restart persistence.
- `./mvnw -pl erp-inventory -am verify javadoc:javadoc`: PASS after return/read
  additions, inventory 14 and catalog 12 tests, zero failures/errors/skips.
  Javadoc emitted existing missing documentation warnings (inventory output capped
  at 100 warnings); no doclint suppression was added.
- Final `./mvnw clean verify` after return/read additions: PASS outside sandbox,
  2026-12-11 23:04:52 Europe/Athens. All suites: 154 tests, zero failures/errors/
  skips. Inventory 14, procurement 11, fulfillment 5, DistributionIT 11.
  Packaged module-path and existing HTTP/restart workflows passed.

Earlier failures: shell default Java 27 caused unsupported JaCoCo instrumentation;
that run was stopped. Mixed execution data then broke a report; focused clean
verify resolved it. Sandbox root verification reached procurement, whose eight
DB tests passed but three HTTP tests errored with SocketException: Operation not
permitted. Authorized unrestricted verification passed. Standalone
`javadoc:javadoc` without packaging could not resolve unpublished reactor jars;
`verify javadoc:javadoc` resolved this without installing shared snapshots.

Final per-module JaCoCo unit/database/MVC reports (line / branch): inventory
83.43% / 60.94%; procurement 83.12% / 57.18%; fulfillment 81.12% / 59.26%.
Targets are not met. The existing acceptance coverage gate omits these modules
(Core/QA request in handoff); its pass is not proof of their compliance.
No tests, thresholds, doclint or module checks disabled.

## Outstanding and next action

See contracts.md and handoff.md for owner requests. Preserve physical/accounting
ownership; do not describe stock POSTED as journal posted. Agree typed immutable
sales-line reservation ownership, partial consume/release and exact receipt/AP/
COGS/return event/currency snapshots before dependent production implementation.
Owner acceptance/merge is pending; no E2E journal posting was performed.

Next inventory work: correct pagination of zero-stock reorder points (currently
appended only on page zero), review terminal retries and transfer reversals, then
expand negative/rollback/traceability tests and coverage. Complete per-module UI
shell after UI handoff; inspect the full remaining procurement/fulfillment rule
matrix rather than relying on stale global completion claims. No upgrade from a
prior integration database was tested; this session adds no migration.

## Continuation from synchronized baseline cedf54e

Worktree/branch reverified clean at cedf54ec8eae023bfdac00e5e700e64524dfa15e.
Previous logistics commits and QA's independently named rollback regression are
present; no branch sync or merge was performed by this continuation.
INV-READ-02/03 reproduced two failures on the existing implementation (2 tests,
2 assertion failures, no errors): omitted never-stocked reorder SKU and false
hasNext for reorder-only pages. Correction combines stock/transit and zero reorder
rows before SQL filtering/order/paging, and captures SKU snapshot when setting a
threshold. Focused `./mvnw -pl erp-inventory -am verify` with Java 25 PASS after
correction. Additional real dashboard pagination regression added; verification
pending. No migration, dependency or shared file changed.

Pagination UI checkpoint: `JAVA_HOME=/Library/Java/JavaVirtualMachines/jdk-25.jdk/Contents/Home
./mvnw -pl erp-inventory -am verify` PASS including the 21-bin real dashboard
second-page regression. No disabled tests or schema changes. Full reactor validation
will run after the next owned transfer-reversal slice; per-slice full clean cadence
is superseded by the parallel-development assignment.
