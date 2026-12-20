<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Manufacturing

AI-generated educational example. Not production software.

This module contains deterministic BOM explosion, MRP netting, date-level capacity scheduling and production-cost variance calculations, plus entity-scoped persisted BOM revisions, MRP plan runs, routings, work centers, production work orders and partial output reports. Work orders snapshot the effective BOM and routing, start through verified component-issue evidence, and persist operation confirmations with immutable labor and overhead allocations. Confirmations can be reversed before any allocation is consumed; Workflow marks allocations against an output-report reference, and completion requires every frozen operation to have an active confirmation, every active allocation to be consumed, at least one frozen operation and at least one consumed output-report mark. Manufacturing stores good/scrap/rework quantities and explicit input/operation genealogy, but owns no Inventory, Workflow or Accounting records. Optional posted-receipt snapshots come through Workflow's Inventory evidence port; Manufacturing never posts receipts or accounting entries. MRP suggestions remain in the `PLANNED` state. Module-owned BOM editor/explosion, scheduling/configuration and work-order list/detail pages are implemented, but Core has not registered Manufacturing in the root reactor or canonical app, so the routes are not yet part of the integrated application. MRP currently has no dedicated screen.

## BOM explosion policy (`MFG-BOM-01`)

- Revision effective dates are inclusive. A required root SKU must have exactly one revision effective on the requested date. A child SKU with no supplied revision is treated as purchased; a child with revisions but none effective is rejected rather than silently treated as purchased.
- A BOM line quantity must be supplied in its component SKU's Catalog base unit per one base unit of the parent; this pure calculator does not validate or convert Catalog units. Unit codes are normalized to uppercase. A selected child revision must use the same output unit as the parent's line.
- Gross quantity is `parent requirement × quantity per ÷ (1 - expected scrap fraction)`. When the scrap fraction is nonzero, that line's gross result is rounded to 12 decimal places using `HALF_UP`; otherwise multiplication remains exact. Aggregation does not round.
- Results retain every occurrence, including intermediate assemblies, in depth-first line-number order. Aggregated gross requirements include intermediates and leaf/purchased items, grouped by SKU and sorted by Catalog SKU ID. Cycles, overlapping effective revisions, unit inconsistencies and effective-date gaps fail the entire calculation.

Worked example: a requirement of 2 `EA` uses 1.5 `EA` subassemblies per finished unit with 25% expected scrap, requiring 4 `EA` subassemblies. Each subassembly uses 2.5 `KG` raw material, requiring 10 `KG`; a separate line uses 3 `EA` fasteners, requiring 6 `EA`.

## Persisted BOM revisions (`MFG-BOM-INT-001`–`MFG-BOM-PERSIST-04`)

`BomRevisionService` provides an administrator-only, entity-scoped create command, revision reads, literal bounded search, and a Catalog-backed explosion preview. It validates active parent/component SKUs and component base units through `CatalogService`, persists immutable effective-dated revisions using migration `V14001`, and appends the Platform audit event in the same transaction. Exact request-key retries return the stored revision; changed replays, duplicate revision codes, and inclusive date overlaps are rejected. Corrections require a new revision. Search pages are limited to 0–1000 and sizes 1–100.

The persisted service delegates date selection, scrap gross-up, lineage, unit consistency and cycle handling to `BomExplosionCalculator`; it never reserves or changes stock. Integration tests exercise same-entity isolation, retries, audit, multilevel explosion and cycle rejection, Catalog lifecycle/unit validation, bounded literal search, and rollback after a component insert fails after an earlier line has been written.

`GET /manufacturing/boms` lists persisted revisions and active Catalog SKUs. Administrators can submit an immutable effective-dated revision through `POST /manufacturing/boms`; the form accepts up to 100 component lines as line number, SKU ID, unit, quantity per parent and scrap fraction. The same page provides `GET /manufacturing/boms/explosion`, a read-only multilevel preview against persisted revisions. The editor uses Manufacturing and Catalog public APIs, creates no inventory or procurement effects, and remains outside the canonical application until Core registers the module. `ManufacturingControllerTest` covers page rendering, persisted multi-level revision creation and explosion, malformed component input, and non-administrator submission (`MFG-BOM-UI-01–02`).

## MRP preview (`MFG-MRP-01`–`MFG-MRP-04`)

`MrpPlanner` nets caller-provided gross demands against usable on-hand stock and future confirmed supply. On-hand snapshots must be available on or before the planning date; open purchase/work-order supplies must be dated in the future, so overdue promises cannot be mistaken for available stock. It does not retrieve inventory, create work orders or purchase orders, reserve stock or post cost. The caller must filter out reserved, quarantined, expired and otherwise unavailable quantities before creating `MrpSupply` snapshots. On future dates, confirmed receipts are available before same-day demand. If the projected quantity falls below safety stock, the planner suggests the smallest order multiple that covers the shortage and minimum order quantity; suggestions feed later projected dates. Lead times use calendar days, and release dates before the planning date are marked expedited. Arithmetic stays exact `BigDecimal` with no rounding.

Worked example: at 2026-04-01, 2 `EA` on hand, demand of 7 `EA` on 2026-04-05, safety stock 1, minimum order 5, order multiple 4 and ten calendar days' lead time produce a shortage of 6, a preview suggestion of 8, projected ending balance 3 and release date 2026-03-26 (expedited). The pure `MrpPlanner` returns a preview; persisted runs are described below.

## Persisted MRP plan runs (issue #153)

`MrpPlanService.createPlan` runs `MrpPlanner` over caller-supplied `MrpPlanRequest` snapshots, verifies that every referenced SKU and base unit belongs to the selected entity through Catalog's public API, and atomically stores the original demand, supply and policy rows, calculated SKU balances, planned-order suggestions, source references, creation history and Platform audit event using `V14004`. Run detail reloads the input snapshots and result; bounded search accepts an optional inclusive planning-date range and returns stable pages.

The request key is unique per legal entity. A SHA-256 fingerprint of the full input makes numerically equivalent `BigDecimal` scales replay the original run and stable planned-order IDs; changed input under the same key is rejected. An entity-scoped database lock serializes concurrent requests, and all input, result, history and audit rows roll back together on failure.

Persisted suggestions remain `PLANNED`: they are not purchase orders or released work orders, and they do not reserve or change stock, capacity, WIP or accounting. Supply classifications and usable quantities are still caller-attested; this service does not query Inventory or Procurement and does not calculate money. Cross-module snapshots remain blocked until their public contracts support the required availability and quarantine semantics. The service is available when the standalone Manufacturing configuration is composed; there is not yet a user-facing MRP page or canonical-app route.

## Combined BOM-to-MRP preview (`MFG-MRP-BOM-01`)

`BomMrpPlanner` joins dated planned finished output to the existing BOM explosion and MRP rules. Each `ProductionRequirement` supplies its Catalog base unit, stable reference, quantity and explicit component-required date. The selected effective BOM is exploded for that date; every SKU total, including intermediate assemblies and their descendants, becomes a dated MRP demand with a stable production/SKU reference. `MrpPolicy` then distinguishes `MAKE` from `BUY` suggestions and applies safety stock and lot sizing. Repeated identical snapshots produce the same per-production breakdown and SKU-sorted plan.

Worked example: a requirement for 2 `EA` on 2026-04-05 needs 1.5 `EA` subassemblies per finished unit with 25% expected scrap, 3 `EA` fasteners per finished unit and 2.5 `KG` raw material per subassembly. Gross requirements are 4 subassemblies, 6 fasteners and 10 `KG` raw material. With 1 subassembly, 6 fasteners and 4 `KG` raw material usable on hand, a `MAKE` multiple of 1 for subassemblies, and a `BUY` multiple of 4 for raw material, the preview suggests making 3 subassemblies and buying 8 `KG`; it suggests no fasteners. Neither suggestion creates an order.

This remains a pure preview over caller-supplied BOM, inventory, supply and policy snapshots. The caller chooses the component-required date and must exclude reserved, quarantined, expired or otherwise unusable stock. It does not retrieve inventory, create work orders or purchase orders, reserve stock, schedule capacity or post cost.

A live inventory/procurement adapter is intentionally blocked: Inventory's public balance snapshot has no quarantine disposition, and purchase-order snapshots do not include supplier-confirmed availability dates. Current supplier-catalog lead days are estimates, not dated confirmed receipts; do not infer `MrpSupply` records from those values or query upstream tables directly.

## Routing capacity preview (`MFG-ROUTE-01`–`MFG-ROUTE-04`)

`CapacityScheduler` accepts already-selected route and daily work-center capacity snapshots. Work orders are prioritized by due date then stable reference; each route is allocated backward by operation sequence, using `setup minutes + run minutes per unit × quantity` and exact minute arithmetic. Operations may span daily windows, with same-day sequence precedence only at date granularity. Existing commitments reduce available capacity. An optional per-order release date is an inclusive lower bound for every operation; earlier capacity is never borrowed to make a plan appear feasible. If any operation cannot fit, that entire work order is returned unscheduled with a capacity shortage and none of its tentative allocations are retained, so later requests can use those minutes. `RoutingService.previewSchedule` resolves persisted routes and entity-owned work centers before delegating to this pure scheduler, while capacity/commitment windows remain caller inputs. Neither interface reserves capacity or persists a work order.

Worked example: a two-unit order needs 25 minutes at work center 1 (5 setup + 10 per unit) and 8 minutes at work center 2 (2 setup + 3 per unit). With 25 free minutes on April 9 at center 1 and 8 free on its April 10 deadline at center 2, the backward preview schedules the first operation on April 9 and the second on April 10.

## Persisted routings and work centers (`MFG-ROUTE-PERSIST-01`–`MFG-ROUTE-PERSIST-04`)

`RoutingService` provides entity-scoped work-center creation/read/search and immutable effective-dated routing revisions. It validates active Catalog SKUs and same-entity work centers through public APIs, appends Platform audit history in the same transaction, and uses `V14002`. Revision request keys are idempotent only for exact content; revision-code duplicates and inclusive date overlaps are rejected. Corrections require a new non-overlapping revision. Search pages are limited to 0–1000 and sizes 1–100.

`previewSchedule` accepts an explicit route-selection date, planned output quantity, due date, and caller-supplied daily capacity/commitment snapshots. It resolves the persisted route and base unit, verifies center ownership, and returns the deterministic schedule without persisting an order, reserving capacity, reading stock or writing accounting entries. Work-center calendars and live committed load remain inputs; the scheduling page is a draft preview, not an operational reservation system.

## Routing configuration and scheduling page (`MFG-SCHED-UI-01`–`MFG-SCHED-UI-05`)

`GET /manufacturing/schedule` shows the first 100 same-entity work centers and routing revisions, active Catalog SKUs, and current-date defaults. Administrators can create a work center with `POST /manufacturing/work-centers` and save an immutable, effective-dated route via `POST /manufacturing/routings`; both delegate to `RoutingService`, including entity/role validation, request-key idempotency and transactional Platform audit. Operations are entered as `sequence,workCenterId,setupMinutes,runMinutesPerUnit`; the UI requires persisted center IDs and active Catalog SKU IDs.

The schedule form submits one preview work order with explicit routing-effective date, first schedulable date, optional earliest release date, due date and daily capacity windows encoded as `workCenterId,date,totalCapacityMinutes,alreadyCommittedMinutes`. When supplied, the release date must be on or after the first schedulable date and on or before the due date. It displays either the complete route allocations or capacity shortages; an unschedulable order retains no partial allocation. The route and capacity inputs are bounded to 100 lines and 16,000 characters. These capacity snapshots are operator-supplied, not live calendar data; the preview creates no work order, reservation, audit event or accounting effect. Core still needs to register the module and verify canonical navigation, CSRF and application security.

## Descriptive work-order states (`MFG-WO-01`)

`WorkOrderLifecycle` allows `DRAFT -> RELEASED -> IN_PROGRESS -> COMPLETED`, and cancellation from `DRAFT` or `RELEASED`. All skipped, repeated and terminal transitions fail. This pure rule only computes the next state: it does not reserve/issue components, start a transaction, write production history or receive finished goods. Persisted production transitions and their completion gate are described below.

## Persisted draft work orders (`MFG-WO-PERSIST-01`–`MFG-WO-PERSIST-04`)

`WorkOrderService.createDraft` persists an entity-scoped draft from an active Catalog finished SKU and its effective BOM on the explicit required date. The header snapshots Catalog SKU code/name/base unit; ordered path-level material rows preserve exact gross quantities and every Catalog SKU, BOM revision and component-line identifier on each explosion path. `V14003` owns the work-order, material/path and append-only state-event tables. Exact request-key retries return the original snapshot even if Catalog/BOM data later changes; changed retries and duplicate entity-local business references fail.

`cancelDraft` is administrator-only and permits only `DRAFT -> CANCELLED`. It records the normalized reason, actor and injected UTC event time alongside Platform audit in one transaction. Repeating cancellation with the same reason returns the prior order; a different reason is rejected. Bounded literal search and detail reads require access to the owning entity. Production release freezes the effective routing; the first verified component issue starts the order. Manufacturing does not reserve components or post finished-goods receipts. Output reports record good, scrap and rework quantities with immutable genealogy; canonical-app navigation and root/app registration remain outside this slice.

## Operation costs, reversals and completion gate (issues #841–#842)

`WorkOrderProductionService.confirmOperation` accepts actual minutes for one frozen operation and snapshots its effective-dated work-center hourly rate, overhead percentage, entity currency and rounded labor/overhead amounts. Confirmations are administrator-only and entity-scoped, retry by an entity-local request key, and retain two immutable allocation rows. An unconsumed confirmation can be reversed with its own idempotency key and operator reason; both rows remain as reversed evidence, freeing the active-operation marker for a new confirmation with new allocation IDs. A reversal is refused after either allocation is consumed or after the order is completed.

Workflow calls `markAllocationsPosted` in its transaction after taking the legal-entity lock. Manufacturing locks only the work-order row, validates distinct allocation IDs in ascending order, and atomically stores the output-report reference, actor and UTC timestamp. Exact retries are no-ops; an allocation cannot be marked by a different report or after reversal. Completion requires at least one frozen operation, one active confirmation per operation, no unconsumed active allocations, and at least one consumed output-report mark. Zero-cost confirmations still require a mark; no-routing orders cannot complete. The separate output-report command does not change this completion gate.

## Partial output reports (issue #1051)

`WorkOrderProductionService.recordOutputReport` appends an immutable, entity-scoped report only for an in-progress work order with a frozen route. Each line snapshots the finished SKU/base unit, quantity and `GOOD`, `SCRAP` or `REWORK` disposition; their cumulative quantity cannot exceed the planned order quantity, and rework is counted once. Entity-local request keys and SHA-256 fingerprints make exact retries stable across decimal scales; changed content under a used key is rejected. Reports retain explicit allocations to same-order production-run lines and active, unconsumed operation-cost allocation IDs without recalculating costs. Input quantities cannot exceed their captured run-line quantities.

An optional receipt link is accepted only from a posted, same-entity Inventory receipt snapshot supplied through `ProductionIssueEvidence`; its SKU, base unit, destination, lot/serial and Inventory-provided FIFO costs are retained as evidence, not recalculated or posted by Manufacturing. Workflow owns the legal-entity and Inventory source-line locks before calling; Manufacturing reads receipt evidence before taking the work-order row lock. Report creation and Platform audit are atomic. Output reports do not post receipts, create journals or complete the work order; Workflow separately marks the referenced operation allocations consumed.

## Production cost variance preview (`MFG-COST-01`)

`ProductionCostCalculator` compares caller-supplied material, labor and overhead actual totals with their standard cost per output unit. Reported output is accepted good plus scrapped quantity; for each category, standard cost is `standard cost per unit × reported output`, and variance is `actual category total − standard cost` (positive is unfavorable). The report conserves planned output as `good + scrap + unreported planned quantity`. `Money` and `Quantity` keep currency and base units explicit; arithmetic is exact and no rounding, stock mutation, WIP posting or journal entry occurs. The caller must supply actual cost snapshots for the reported quantity. Rework costing, Inventory movement lookup, and any cost allocation/posting remain integration work.

Worked example: a planned 10 `EA` report contains 6.5 good and 0.5 scrap, leaving 3 unreported. Standard material/labor/overhead costs of EUR 40/12/8 per unit give EUR 420 standard for the 7 reported units. Actual totals of EUR 280/90/56 give EUR 426 actual and EUR 6 unfavorable variance.

| Feature | Rule | Test evidence |
| --- | --- | --- |
| Revision selection | MFG-BOM-01 | `selectsRevisionOnInclusiveEffectiveDateBoundaries`, `rejectsOverlappingEffectiveRevisions`, `rejectsSubassemblyRevisionGapInsteadOfTreatingItAsPurchased` |
| Nested explosion, lineage and totals | MFG-BOM-02 | `explodesNestedBomWithIntermediateAssembliesScrapAndStableTotals` |
| Cycle rejection | MFG-BOM-03 | `detectsDirectAndIndirectCycles` |
| Base-unit checks and input validity | MFG-BOM-04 | `rejectsSubassemblyOutputUnitMismatchAndInconsistentUnitsForSameSku`, `validatesInputsAndReturnsImmutableSnapshots` |
| Scrap precision and purchased leaves | MFG-BOM-05 | `treatsSkuWithoutAnyBomAsPurchasedAndRoundsScrapAtTwelvePlaces` |
| Persisted revisions, exact retry, entity scope and audit | MFG-BOM-INT-001 | `persistsIdempotentRevisionsAndEnforcesOwnershipAndEffectiveDates` |
| Catalog-backed multilevel explosion and cycle handling | MFG-BOM-INT-002 | `explodesPersistedMultilevelBomAndRejectsCycles` |
| Catalog validation, search bounds and effectivity | MFG-BOM-PERSIST-03 | `validatesCatalogReferencesUnitsSearchBoundsAndEffectiveDates` |
| Transaction rollback after partial component writes | MFG-BOM-PERSIST-04 | `rollsBackRevisionHeaderAndEarlierLinesWhenAComponentInsertFails` |
| BOM editor, persisted multilevel preview, malformed rows and viewer authorization | MFG-BOM-UI-01–02 | `createsBomRevisionAndPreviewsMultilevelRequirements`, `rejectsMalformedBomFormAndNonAdministratorCreation` |
| Confirmed supply and same-day netting | MFG-MRP-01 | `netsOpeningAndSameDayConfirmedSupplyBeforeDemand` |
| Safety stock and minimum order multiples | MFG-MRP-02 | `suggestsSmallestLotMultipleToCoverSafetyShortageAndMarksExpedite`, `replenishesSafetyStockEvenWhenThereIsNoDatedDemand` |
| Dated suggestions and lead-time boundary | MFG-MRP-03 | `exactLeadTimeBoundaryIsNotExpeditedAndRepeatedPlanningIsDeterministic`, `emitsDatedSuggestionsAndCarriesEarlierSuggestionsIntoLaterNetting` |
| Exact arithmetic and input validation | MFG-MRP-04 | `preservesExactFractionalQuantitiesAndSortsSkuPlans`, `rejectsInvalidHorizonPoliciesReferencesUnitsAndUnavailableDates` |
| Multilevel BOM-to-MRP netting and reproducibility | MFG-MRP-BOM-01 | `explodesMultilevelProductionDemandAndNetsAllMaterialLevels`, `combinesSameSkuRequirementsWithStableSourceReferences`, `rejectsDuplicateReferencesOutOfHorizonDemandsCyclesAndMissingPolicies` |
| Persisted input/output snapshots and exact numeric retry | Issue #153 | `MrpPlanServiceTest.persistsDatedBalancesAndPlannedOrdersAndReturnsExactRetry` |
| Changed request, Catalog SKU/unit validation and administrator-only creation | Issue #153 | `MrpPlanServiceTest.rejectsChangedRetryAndInvalidSkuSnapshotsWithoutWrites` |
| Inclusive plan-date search, paging and entity isolation | Issue #153 | `MrpPlanServiceTest.searchesInclusiveDateRangesAndKeepsRunsEntityScoped` |
| Atomic input, balance, planned-order and audit rollback | Issue #153 | `MrpPlanServiceTest.rollsBackHeaderBalancesAndAuditWhenOrderInsertFails` |
| Concurrent exact request retries | Issue #153 | `MrpPlanServiceTest.concurrentExactRetriesCreateOnlyOneRunAndOrder` |
| Setup/run capacity calculation and backward operations | MFG-ROUTE-01 | `schedulesOperationsBackwardUsingSetupRunRateAndExistingCapacity`, `preservesExactFractionalMinuteArithmetic` |
| Split-day allocation and route precedence | MFG-ROUTE-02 | `splitsOperationAcrossDailyWindowsInLatestFirstAllocationOrder`, `enforcesRoutingSequenceDateDeadline` |
| Capacity conflict priority and rollback | MFG-ROUTE-03 | `reportsCapacityAfterExistingCommitmentsAndOrdersByDueDate`, `releasesTentativeCapacityWhenAnEarlierOperationCannotFit` |
| Route and calendar validation | MFG-ROUTE-04 | `rejectsInvalidRoutesWindowsAndScheduleSnapshots` |
| Per-order release boundary and no pre-release capacity allocation | MFG-ROUTE-05 | `CapacitySchedulerTest.doesNotBorrowCapacityFromBeforeItsReleaseDate`, `RoutingServiceTest.previewScheduleHonorsExplicitReleaseDate` |
| Persisted work centers, routing revisions and inclusive effectivity | MFG-ROUTE-PERSIST-01 | `persistsWorkCentersAndSelectsInclusiveEffectiveRouteRevisions` |
| Exact retry, duplicate code and overlap rejection | MFG-ROUTE-PERSIST-02 | `rejectsChangedRetryDuplicateCodeAndInclusiveOverlap` |
| Catalog/center ownership and bounded literal search | MFG-ROUTE-PERSIST-03 | `validatesCatalogReferencesWorkCenterOwnershipAndSearchBounds` |
| Persisted-route scheduling preview and no-mutation boundary | MFG-ROUTE-PERSIST-04 | `previewsScheduleFromPersistedRouteAndCallerCapacityWithoutMutation` |
| Work-center/routing UI creation and route listing, feasible schedule, shortage, malformed input, bounds and entity scope | MFG-SCHED-UI-01–04 | `ManufacturingControllerTest.rendersPersistedRouteAllocationsAndCapacityShortage`, `rejectsMalformedCapacityWindowInput`, `mapsInvalidScheduleDatesAndEntityScopeToRequestErrors`, `rejectsViewerWorkCenterCreationAndMalformedRoutingRevision` |
| Optional release-date schedule form and date-range validation | MFG-SCHED-UI-05 | `ManufacturingControllerTest.rendersPersistedRouteAllocationsAndCapacityShortage`, `mapsInvalidScheduleDatesAndEntityScopeToRequestErrors`, `RoutingContractsTest` |
| Atomic routing header/operation/audit rollback | MFG-ROUTE-ROLLBACK-01 | `rollsBackRoutingHeaderAndEarlierOperationsWhenALaterOperationFails` |
| Routing input and immutable snapshot validation | MFG-ROUTE-CONTRACT-01 | `RoutingContractsTest` |
| Work-order transitions and duplicate completion | MFG-WO-01 | `allowsOnlyTheDocumentedDraftReleaseStartCompleteAndCancelTransitions`, `rejectsSkippedStepsRepeatedCompletionAndTransitionsFromTerminalStates`, `requiresAnExplicitCurrentStateAndCommand` |
| Persisted multilevel draft, frozen BOM paths and exact retries | MFG-WO-PERSIST-01 | `persistsMultilevelBomLineageAndReturnsExactCreationRetry` |
| Draft cancellation, immutable history, entity/role access, literal search and pagination | MFG-WO-PERSIST-02 | `cancelsDraftOnceAndSearchesByLiteralTextAndPersistedState`, `pagesSearchResultsAndRejectsMissingOrdersAndInvalidBounds` |
| Header/detail/history/audit transaction rollback | MFG-WO-PERSIST-03 | `rollsBackDraftHeaderAndEarlierLineageWhenAPathInsertFails` |
| Inactive Catalog SKU, changed retry, invalid request and oversized explosion rejection | MFG-WO-PERSIST-04 | `rejectsInactiveSkusChangedRetriesAndInvalidDraftValuesWithoutMutation`, `rejectsExplodedQuantitiesBeyondExactStorageBounds` |
| Public work-order DTO validation and immutable snapshots | MFG-WO-CONTRACT-01 | `WorkOrderContractsTest` |
| Operation confirmation rates, rounding, entity scope and exact retry | Issue #841 | `confirmsFrozenOperationWithExactRetryAndRateSnapshot`, `appliesHalfUpRoundingAndPersistsZeroAllocations` |
| Reversal, active-marker reuse, retained rows and new allocation IDs | Issue #842 | `reversesUnconsumedConfirmationAndAllowsReconfirmation`, `refusesToReverseConfirmationAfterAnyAllocationIsConsumed`, `permitsReconfirmationAfterRetainedActiveMarkerRowsAcrossReload` |
| Ordered partial consumption, exact retries, conflicting references and lock order | Issue #842 | `marksPartialAllocationSetsIdempotentlyAndRejectsDifferentReferences`, `respectsCallerOwnedEntityLockForWorkflowAndStandaloneReversal` |
| No-route/no-output and zero-cost completion gates; transactional audit rollback | Issue #842 | `completionRequiresRoutedConfirmedAndConsumedOutput`, `rollsBackReversalMarkAndCompletionWhenAuditFails`, `WorkOrderContractsTest` |
| Partial output, source-allocation limits, receipt evidence, exact retry, concurrency and audit rollback | Issue #1051 | `recordsOutputReportAndRetriesCanonicalRequest`, `rejectsOutputUnitMismatchAndCountsReworkAgainstCapacity`, `requiresFrozenOperationsAndPersistsVerifiedReceiptEvidenceAcrossReload`, `serializesConcurrentOutputReportsAgainstPlannedQuantity`, `rollsBackOutputReportWhenAuditFails` |
| Work-order pages, admin controls, draft submit/cancel and error handling | MFG-WO-UI-01–02 | `ManufacturingControllerTest` |
| Production output and cost conservation | MFG-COST-01 | `reconcilesPartialGoodAndScrapOutputAgainstCategoryStandards`, `preservesFractionalMoneyAndReportsFavorableVarianceWithoutRounding`, `includesAllScrapInCostStandardAndKeepsReportCollectionsImmutable`, `rejectsInvalidOutputConservationUnitsAndReferences`, `rejectsNegativeCostsAndMixedCurrencyWithinACategory`, `reportRejectsBrokenQuantityAndCostConservation` |

The focused standalone-module `clean verify javadoc:javadoc` check requires the local parent, Foundation, Platform and Catalog artifacts installed to the same Maven repository first; it is not root-reactor or canonical-app verification. This is not a complete implementation of specification 14.