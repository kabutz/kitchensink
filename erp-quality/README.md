<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quality

AI-generated educational example. Not production software.

This module implements deterministic sample-evaluation and caller-snapshot recall-impact trace rules, plus entity-scoped persisted nonconformance, CAPA and supplier complaint history. Quality remains outside the root reactor and canonical application; the history service has no module-owned screen or integrated HTTP route. Inspection decisions, quarantine/release, authoritative lot genealogy and recalls remain unimplemented.

## Inspection sample rule (`QLT-SAMPLE-01`–`QLT-SAMPLE-03`)

- The effective sample size is the smaller of lot quantity and policy sample quantity.
- For a smaller full-census lot, the effective acceptance number is `min(policy acceptance number, effective sample size - 1)`, and the early-rejection number is `min(policy rejection number, effective sample size)`.
- Reaching the effective rejection number rejects immediately. Before sample completion, all other observations remain `IN_PROGRESS`. At completion, defects up to the effective acceptance number produce `SAMPLE_ACCEPTABLE`; more defects produce `SAMPLE_REJECTED`.
- These are simple teaching rules, not a statistical sampling standard. `SAMPLE_ACCEPTABLE` is not a stock release and must never be treated as permission to make Inventory available.

Example: with sample size 5, acceptance 1 and rejection 3, two inspected units with one defect remain in progress; five inspected with one defect are acceptable; three observed defects reject early. A two-unit lot is fully inspected with an effective acceptance number of 1.

| Rule | Test evidence |
| --- | --- |
| QLT-SAMPLE-01 sample size and full census | `performsFullCensusAndTightensAcceptanceForSmallLots` |
| QLT-SAMPLE-02 partial inspection and acceptance | `keepsPartialSampleInProgress`, `acceptsCompletedSampleAtAcceptanceBoundary` |
| QLT-SAMPLE-03 reject thresholds and input validation | `rejectsAsSoonAsRejectionNumberIsReached`, `rejectsCompletedSampleBetweenAcceptanceAndRejectionNumbers`, `rejectsInvalidPolicyLotAndObservationCounts` |

## Persisted quality record history (`QLT-HISTORY-01`–`QLT-HISTORY-08`)

`QualityService` owns nonconformance, CAPA and supplier complaint records in
`quality_record`, with append-only lifecycle events in
`quality_record_history`. The namespaced migrations are `V15001` and `V15002`.
References are unique per entity and record type; new writes require the
administrator, while reads delegate selected-entity access to Platform.

- Nonconformances open in `OPEN`; permitted transitions are
  `OPEN → UNDER_REVIEW → ACTION_REQUIRED → UNDER_REVIEW`, then
  `UNDER_REVIEW → RESOLVED → CLOSED`. Investigation may instead move directly
  from `UNDER_REVIEW` to `RESOLVED`. Other transitions are rejected.
- CAPAs require a same-entity nonconformance, an operator-entered owner and a
  due date. Their path is `OPEN → IN_PROGRESS → COMPLETED → VERIFIED → CLOSED`.
  The owner string is not a Workforce assignment.
- Supplier complaints require a same-entity Procurement supplier, validated
  through `ProcurementService.supplierBlocked`. A blocked supplier can still
  have complaint history; Quality makes no Procurement write. The persisted
  supplier ID is not a supplier-name snapshot.
- Supplier complaints follow `OPEN → AWAITING_SUPPLIER → SUPPLIER_RESPONDED`;
  a response may return to `AWAITING_SUPPLIER` or resolve the complaint, and
  `RESOLVED → CLOSED` is permitted.
- Each record opens with one history event. Lifecycle changes append the prior
  and new status, required note, local actor ID and injected-clock instant.
  Record/state changes, history and Platform audit share one transaction.
- Exact create retries with the same type/reference and normalized payload
  return the original ID without another history or audit event; changed
  payloads fail. Repeating the latest target with the same note is a no-op.
- Search is entity/type scoped, literal and case-insensitive across reference,
  description and source reference. Pages are zero-based (0–1000), sized 1–100;
  history is ordered by its increasing ID. Source references are caller-owned
  strings and are not resolved to receipts or inspection documents.
- Database constraints enforce type-specific statuses, supplier presence,
  entity/type history linkage and same-entity CAPA parent linkage. No monetary,
  inventory, quarantine, WIP or ledger effect is created by these records.

The focused H2/Flyway suite uses a fixed UTC clock and a file-backed database;
it covers creation, transition and audit rollback/recovery, concurrent exact
retries, entity/role checks, constraints, paging and context restart. The
standalone module test does not prove canonical application startup or an
upgrade from a database already at `V25001`.

| Rule | Test evidence |
| --- | --- |
| QLT-HISTORY-01 create validation, normalized references and exact retry | `persistsNonconformanceAndDoesNotDuplicateExactCreateRetries` |
| QLT-HISTORY-02 nonconformance transitions and retry | `enforcesNonconformanceTransitionPathAndExactTransitionRetry` |
| QLT-HISTORY-03 CAPA parent, owner, due date and lifecycle | `linksCapaToNonconformanceAndRejectsInvalidOrDuplicateTransitions` |
| QLT-HISTORY-04 supplier identity, blocked status, history and search paging | `recordsSupplierComplaintLifecycleAndPagedSearch` |
| QLT-HISTORY-05 entity/role access and audit rollback | `enforcesEntityIsolationAndViewerWriteDenial`, `rollsBackCreationWhenSharedAuditFailsAndAllowsRetry` |
| QLT-HISTORY-06 concurrent exact create serialization | `serializesConcurrentExactCreateRetries` |
| QLT-HISTORY-07 database constraints and input boundaries | `rejectsTypeMismatchedStatusesSupplierIdsAndHistoryLinksInDatabase`, `rejectsInvalidDraftShapesAndHistoryNotes` |
| QLT-HISTORY-08 file-backed persistence reload | `reloadsSupplierComplaintAndHistoryAfterContextRestart` |

## Recall-impact trace preview (`QLT-TRACE-01`–`QLT-TRACE-03`)

- `QualityRecallTraceCalculator.trace(QualityRecallTraceRequest)` starts at a supplied source lot and follows each directed `sourceLot -> derivedLot` genealogy link transitively. It includes the target and all reachable derived lots, sorts references deterministically, and rejects a cycle reachable from the target rather than silently truncating the trace. Cycles in disconnected parts of the supplied snapshot do not affect that target's preview.
- Caller-supplied shipment-line snapshots for affected lots are returned once each in stable shipment/line/lot/serial/customer order, preserving the customer reference and optional delivered serial. Identical duplicate edges and shipment evidence do not duplicate output.
- The request asserts one `entityId` across its links and shipment evidence, but does not authenticate that entity or resolve lot, production, fulfillment, shipment, serial or customer ownership. It is not a recall case, notification, quarantine, release or inventory-availability change. Input bounds are 10,000 genealogy links and 50,000 shipment traces, with opaque references limited to 160 characters.
- Worked example (illustrative only): `RAW-01 -> SUB-01 -> FG-01`, plus `RAW-01 -> SUB-02 -> FG-01`, returns `RAW-01`, both sublots and `FG-01` once each; shipment-line snapshots for `FG-01` identify each supplied customer and serial evidence once.

| Rule | Test evidence |
| --- | --- |
| QLT-TRACE-01 transitive genealogy and unique customer shipment/serial evidence | `tracesMultilevelGenealogyToDistinctCustomerShipments` |
| QLT-TRACE-02 reachable cycle rejection | `rejectsReachableCycles` |
| QLT-TRACE-03 disconnected-cycle isolation and target shipment | `ignoresDisconnectedCyclesAndIncludesTargetLotShipments` |
| QLT-TRACE-CONTRACT-01–02 entity/value validation and immutable consistent results | `rejectsInvalidTraceRequestsAndValues`, `defensivelyCopiesSnapshotsAndRejectsInconsistentResults` |

## Blocked integrations

Inventory currently reports available stock as on-hand less active reservations and exposes no quality quarantine gate. Manufacturing persists draft work-order BOM lineage but has no released production-batch genealogy; Fulfillment shipment/serial lineage has not been wired to Quality. The trace preview therefore cannot prove an actual customer impact, quarantine, release or recall; those workflows remain blocked until owner contracts and atomic availability enforcement are accepted.

The proposed Inventory-owned hold/release boundary is recorded in the
[logistics contract handoff](../docs/agents/logistics/contracts.md#inventory-owned-quality-holdrelease-proposal-ks-rec-011).
It is not a callable API and does not change current availability. Do not create
a Quality-owned stock ledger or treat sample acceptance as release. Issue #160
remains blocked on its prerequisites (#362 and #376) and acceptance of the
Inventory enforcement API; this proposal does not change that status.