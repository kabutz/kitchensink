<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quality

AI-generated educational example. Not production software.

This module implements deterministic sample-evaluation and caller-snapshot recall-impact trace rules, entity-scoped persisted nonconformance/CAPA/supplier complaint history, and persisted finding-only plans/results for actual posted receipt lines (`V15003`). Explicit quarantine/release decisions that drive Inventory-owned holds are persisted under `V15005`; `V15006` adds the persisted core for immutable recall evidence reports. Quality has no module-owned screen or integrated HTTP route, and no production implementation of the recall evidence provider is wired yet. Required-receipt gating and scrap/override remain unimplemented; an acceptable finding does not release stock and a rejected finding does not hold it.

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

## Persisted receipt-line inspection findings (`QLT-INSPECT-01`–`QLT-INSPECT-09`)

`QualityInspectionPlanService` opens a finding-only plan against an actual,
posted, entity-owned Inventory receipt line read through `InventoryService`.
It snapshots the immutable receipt reference, selected SKU/unit/lot/expiry,
quantity/cost evidence and sampling policy in `quality_inspection_plan`.
Sampling treats an exact positive integer base-unit quantity as the lot size;
fractional base quantities are rejected because the current sampling contract
counts discrete units. Inventory remains the source owner and can be re-read
through the plan's `sourceReceipt`/`sourceLine` values.

- Plans begin `OPEN`. Result requests contain cumulative inspected/defect
  counts, a required evidence reference and note. Counts must advance
  monotonically; policy/status is recalculated by the existing
  `InspectionSamplingCalculator` before an immutable event is appended to
  `quality_inspection_result`.
- `IN_PROGRESS`, `SAMPLE_ACCEPTABLE` and `SAMPLE_REJECTED` are Quality findings
  only. An acceptable result does not release inventory; a rejected result
  does not quarantine it. No stock, receipt, movement, reservation or cost row
  is written or changed.
- Plan and result UUID keys are entity/plan scoped and exact-payload
  idempotent. Conflicting reuse, decreasing counts, additional results after a
  terminal finding, missing/draft/foreign receipts, invalid line numbers and
  missing evidence fail without partial history/audit.
- Plans/results are administrator-written and entity-authorized for reads.
  Search uses literal receipt/plan/SKU/lot references with page 0–1000 and size
  1–100. `V15003` creates Quality-owned plan and append-only result tables;
  `V15004` removes the unused duplicated unit-cost snapshot;
  Quality is not yet in canonical app composition or its explicit Flyway path.
  Core must verify fresh and prior-`V25001` schema equivalence under the
  configured out-of-order policy before registration. Evidence strings are
  required operator-entered references, not resolved file attachments. This
  explicit service API has no Quality HTTP page.

| Rule | Test evidence |
| --- | --- |
| QLT-INSPECT-01 actual posted receipt and exact plan retry | `opensPostedReceiptPlanAndReturnsExactRetry` |
| QLT-INSPECT-02 cumulative partial and accepted result with evidence | `recordsPartialAndAcceptedResultsWithoutReleasingStock` |
| QLT-INSPECT-03 rejection remains finding-only | `persistsEarlyRejectedFindingWithoutQuarantiningOrReleasingStock` |
| QLT-INSPECT-04 draft/foreign/missing/fractional source rejection | `rejectsNonPostedForeignMissingAndFractionalReceiptLines` |
| QLT-INSPECT-05 administrator/entity and changed retry | `enforcesAdminWritesAndRejectsChangedPlanRetry` |
| QLT-INSPECT-06 transactional audit rollback and recovery | `rollsBackPlanAndResultOnAuditFailureThenRecovers` |
| QLT-INSPECT-07 literal state-filtered paging | `searchesReceiptPlansWithStateAndPaging` |
| QLT-INSPECT-08 concurrent exact plan retry | `serializesConcurrentExactPlanRetries` |
| QLT-INSPECT-09 file-backed plan/result reload | `reloadsInspectionPlanAndResultsAfterFileDatabaseRestart` |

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

The focused H2/Flyway suite uses a fixed UTC clock and file-backed databases;
it covers creation, transitions, audit rollback/recovery, concurrent exact
retries, entity/role checks, constraints, paging and context restart. It applies
the module's namespaced migration locations but does not prove canonical app
startup/discovery or schema equivalence on a fresh and previous-`V25001`
application database. Core has not yet registered Quality or added its
explicit Flyway location.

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

## Persisted recall evidence report core (`QLT-RECALL-CORE-01`–`QLT-RECALL-CORE-08`)

`QualityRecallReportService` persists a source identity and factual reason with
independent production-genealogy, exact-identity Inventory, and delivered-proof
snapshots. The request does not accept caller-supplied evidence. Quality exposes
`QualityRecallEvidenceProvider` as its owner-neutral port; until Workflow supplies
a production provider, report creation fails closed. The test provider verifies
the core without introducing a competing source implementation.

- Each source retains its own opaque token, inclusive cutoff, capture time,
  optional native high-water mark, evidence total, and completeness. Combining
  these snapshots does not claim one globally consistent database cut.
- A report is `COMPLETE` only when all three required sources are complete. An
  incomplete, unavailable, or untraceable source remains `INCOMPLETE`; absence
  of evidence is not a verified no-impact conclusion. Workflow owns genealogy
  traversal and must reject reachable cycles before returning a complete trace.
- `V15006` stores report headers, per-source metadata, genealogy movement links,
  exact physical Inventory movement lines, and delivered shipment/customer/proof
  snapshots as append-only entity-scoped history. Exact request-key retries
  return the original report; changed payload reuse fails. Report rows and the
  Platform audit event share one transaction.
- Report creation is administrator-only; detail and literal search reads use
  Platform entity authorization. Creation and reads do not change stock,
  quarantine, fulfillment, customer notifications, or recall status. No UI or
  HTTP route is part of this slice.
- Source evidence is bounded at 10,000 genealogy links, 100,000 Inventory lines,
  and 50,000 delivered shipment lines. The Workflow provider must scope evidence
  to the requested trace, deduplicate converging paths, and reject reachable
  genealogy cycles before returning a complete source snapshot.

| Rule | Test evidence |
| --- | --- |
| QLT-RECALL-CORE-01 immutable evidence and exact retry | `persistsEvidenceAndReturnsTheOriginalReportOnExactRetry` |
| QLT-RECALL-CORE-02 incomplete/unavailable/untraceable evidence status | `persistsIncompleteEvidenceWithoutClaimingCompleteness`, `persistsUnavailableSourceAsIncompleteEvidence`, `retainsPartialRowsFromUntraceableSource` |
| QLT-RECALL-CORE-04 changed key reuse | `rejectsChangedRequestKeyReuseWithoutPartialRowsOrAudit` |
| QLT-RECALL-CORE-05 audit rollback | `auditFailureRollsBackReportAndEvidence` |
| QLT-RECALL-CORE-06 entity/role access | `enforcesWriteRoleAndEntityBoundReads`, `rejectsEvidenceFromAnotherEntity` |
| QLT-RECALL-CORE-07 literal, filtered paging | `searchesWithLiteralTextAndStatusFilters` |
| QLT-RECALL-CORE-08 file-backed persistence | `reloadsPersistedReportFromFileDatabase` |

`QualityFlywayRegistrationTest.freshAndLicensedUpgradeApplyEquivalentQualitySchema`
verifies `V15006` on fresh and licensed-baseline upgrade databases. The service
remains an evidence-report core only; Workflow source acquisition and a live
recall process are separate follow-up work.

## Blocked integrations

Inventory currently reports available stock as on-hand less active reservations and exposes no quality quarantine gate. The recall report core has no live provider; the caller-snapshot trace preview cannot prove actual customer impact, quarantine, release or recall. Those workflows remain blocked until source acquisition and atomic availability enforcement are implemented through their owning modules.

The proposed Inventory-owned hold/release boundary is recorded in the
[logistics contract handoff](../docs/agents/logistics/contracts.md#inventory-owned-quality-holdrelease-proposal-ks-rec-011).
It is not a callable API and does not change current availability. Do not create
a Quality-owned stock ledger or treat sample acceptance as release. Issue #160
remains blocked on its prerequisites (#362 and #376) and acceptance of the
Inventory enforcement API; this proposal does not change that status.

## Quarantine and release dispositions (`QLT-DISP-01`–`QLT-DISP-06`)

`QualityInspectionDispositionService.record` persists an explicit, evidence-backed
administrator decision (`V15005`) and applies it through the public
`InventoryService.placeQualityHold`/`releaseQualityHold` API in the caller's
transaction. Quality keeps no held-quantity ledger; Inventory owns availability.

- `QUARANTINE`: allowed once per plan unless the finding is `SAMPLE_ACCEPTABLE`; holds the whole receipt line in
  the receipt's bin (lot code, `@BULK`, or one hold per serial in sorted order).
- `RELEASE`: requires a `SAMPLE_ACCEPTABLE` plan and a prior quarantine; partial and bounded by the remaining
  held quantity, allocated over the plan's holds in order. `SAMPLE_ACCEPTABLE` alone never releases stock.
- Exact retries (plan-scoped UUID key) return the stored disposition and per-hold effects without another
  Inventory call; changed payloads are rejected. Entity scope and administrator-only writes are enforced; a
  Platform audit failure rolls back Quality rows and Inventory holds together.
- Not covered: inspection-required receipt gating/Workflow orchestration, scrap, overrides, restockable returns.
  Serialized lines whose receipt unit cannot express one base unit exactly are rejected.

| Case | Test |
|---|---|
| QLT-DISP-01 quarantine and exact retry | `quarantineHoldsWholeLineAndReplaysExactRetry` |
| QLT-DISP-02 release preconditions | `releaseRequiresAcceptableFindingAndQuarantine` |
| QLT-DISP-03 partial release bounds/replay | `partialReleasesAreBoundedAndReplayOriginalResult` |
| QLT-DISP-04 serial fan-out | `serialStockUsesOneHoldPerSerial` |
| QLT-DISP-05 permissions, entity, rollback | `enforcesPermissionsEntityScopeAndRollsBackOnAuditFailure` |
| QLT-DISP-06 reserved stock | `reservedStockCannotBeQuarantinedAndLeavesNoDisposition` |
