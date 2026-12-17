<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Manufacturing contracts for owner review

AI-generated educational example. Not production software.

Cross-module production, genealogy and recall contracts remain PROPOSED pending the applicable domain-owner and Integration decisions. Manufacturing and Quality are registered in the current root Maven/JPMS application and canonical Flyway locations; that registration does not accept any proposed consumer API. The persisted Manufacturing BOM, routing and draft work-order services are implemented, but no production Inventory/Accounting adapter or authoritative genealogy/recall workflow is available.

## Pure BOM calculation API

Package: `org.kitchensink.erp.manufacturing.api` in named module `org.kitchensink.erp.manufacturing`.

The current additive pure API is `BomExplosionCalculator.explode(BomExplosionRequest) -> BomExplosion`. It has no persistence, authorization, external calls, inventory effects or journal effects. It consumes immutable snapshots:

- `BomRevision(id, parentSkuId, revisionCode, outputUnitCode, effectiveFrom, effectiveThrough, components)`; a null end date is open-ended and both supplied endpoints are inclusive.
- `BomComponent(lineNumber, skuId, unitCode, quantityPer, expectedScrapFraction)`; quantity is per one parent base unit and is expected from the caller in the component SKU's Catalog base unit. Scrap is a fraction in `[0, 1)`.
- `BomExplosionRequest(rootSkuId, rootUnitCode, requiredQuantity, requiredOn, revisions)`; quantity and date are exact caller inputs.
- `BomExplosion` returns deterministic path-level `ExplodedComponent` rows and SKU-sorted `ComponentTotal` gross requirements. IDs are opaque Catalog SKU/revision identifiers; errors for invalid snapshots, ambiguity, unit mismatch, missing effective subassembly revision or cycle are `IllegalArgumentException`.

For each BOM line, gross quantity is `parent requirement × quantity per ÷ (1 - expected scrap fraction)`. A nonzero scrap fraction rounds that line to 12 decimal places `HALF_UP`; zero-scrap multiplication and aggregation remain exact. No currency or cost is represented. The standalone calculator does not itself validate or convert Catalog units or enforce legal-entity authorization; a future persisted adapter must validate every referenced SKU and BOM in the same entity.

## Proposed pure MRP netting API

Status: PROPOSED; the pure calculator is implemented on this branch, but no consumer adapter exists.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`.

The proposed entry point is `MrpPlanner.plan(MrpPlanRequest) -> MrpPlan`, consuming immutable caller-built snapshots:

- `MrpPlanRequest(LocalDate asOf, LocalDate through, List<MrpDemand> demands, List<MrpSupply> supplies, List<MrpPolicy> policies)` uses an inclusive planning horizon.
- `MrpDemand(long skuId, String unitCode, BigDecimal quantity, LocalDate requiredOn, String sourceReference)` is a positive, unit-tagged gross requirement due within the horizon.
- `MrpSupply(long skuId, String unitCode, BigDecimal quantity, LocalDate availableOn, MrpSupplyType type, String sourceReference)` represents usable stock or a future confirmed supply. `MrpSupplyType` is `ON_HAND`, `CONFIRMED_PURCHASE` or `FIRM_WORK_ORDER`; on-hand must be dated on/before `asOf`, while open confirmed purchase/work-order supply must be dated after `asOf` (overdue promises are rejected).
- `MrpPolicy(long skuId, String unitCode, MrpSourcingMethod sourcingMethod, int leadTimeDays, BigDecimal safetyStock, BigDecimal minimumOrderQuantity, BigDecimal orderMultiple)` provides one `MAKE`/`BUY` method and lot-sizing policy per referenced SKU.
- `MrpPlan` returns SKU-sorted `MrpSkuPlan` rows (`openingAvailable`, confirmed horizon supply, gross demand, projected ending balance and suggestions). `MrpOrderSuggestion` includes SKU/unit, sourcing method, quantity, shortage before the suggestion, need/release dates, expedite flag and sorted source references.

For each date in order, confirmed supply is added before demand is subtracted. If projected balance falls below safety stock, shortage is `safety stock - projected balance`; suggested quantity is the smallest positive multiple of `orderMultiple` at least `max(shortage, minimumOrderQuantity)`. Suggestions enter the projected balance for later dates but are not persisted. Release date is need date minus calendar `leadTimeDays`; it is expedited when earlier than `asOf`. All arithmetic is exact `BigDecimal` arithmetic with no quantity rounding; there is no currency or cost.

Input must have one policy and one base unit per referenced SKU, unique source references per SKU and date-bounded demands/supplies. Missing policies, duplicate source references, inconsistent units and invalid horizons are errors. Callers are responsible for supplying only truly available quantities, excluding reservations, quarantine, expiry and other blocks, and for enforcing entity ownership. Identical input snapshots produce identical sorted plans; the calculator creates no purchase orders, work orders, inventory movements or journal entries. Connecting MRP to BOM, Inventory and Procurement remains blocked pending accepted owner/workflow contracts.

## Proposed combined BOM-to-MRP preview API

Status: PROPOSED; the pure calculator is implemented on this branch. It combines caller-supplied BOM and MRP snapshots but does not read Inventory, Procurement or persisted work orders, or create any application workflow.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`.

The entry point is `BomMrpPlanner.plan(BomMrpPlanRequest) -> BomMrpPlan`:

- `ProductionRequirement(reference, skuId, unitCode, quantity, componentsRequiredOn)` describes planned finished output and the explicit date on which its components are needed; it does not persist or release a work order.
- `BomMrpPlanRequest(asOf, through, productionRequirements, revisions, supplies, policies)` contains an inclusive horizon, effective-dated BOM snapshots, caller-confirmed usable supply and one MRP policy for each referenced component or supply SKU. Production references are unique and component-required dates must fall within the horizon.
- Each production requirement is exploded with `BomExplosionCalculator` on `componentsRequiredOn`. For each per-SKU component total, the planner creates one `MrpDemand` with the same required date and the deterministic source reference `<production reference>/SKU-<sku id>`. Intermediate assemblies and their descendants both remain demands; a MAKE policy describes a planned work-order suggestion while descendant demands are netted independently.
- `BomMrpPlan` returns reference-sorted `ProductionMaterialBreakdown` snapshots plus the existing SKU-sorted `MrpPlan`. Identical request snapshots produce identical results. BOM effectivity, cycle, unit and scrap-rounding behavior are unchanged; MRP supply dates, order multiples and suggestion rules are unchanged.

This calculation performs no Catalog lookup, inventory query, reservation, work-order or purchase-order creation, capacity check, movement, or posting. The caller must pass base-unit BOM snapshots and exclude reserved, quarantined, expired and otherwise unavailable quantities from `MrpSupply`; it must choose the component-required dates and enforce entity ownership. `BomMrpPlannerTest` covers a two-level BOM with scrap, MAKE/BUY results and usable-stock netting, repeated-run determinism, combined source references, cycles, date bounds, missing policies and immutable inputs.

## Proposed routing and capacity schedule API

Status: PROPOSED; the pure schedule preview is implemented on this branch. Persisted routing/work-center data and a draft work-order API exist separately; there is no scheduler persistence, capacity reservation or integrated work-order lifecycle.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`.

The proposed entry point is `CapacityScheduler.schedule(CapacityPlanRequest) -> CapacityPlan`, a pure backward capacity preview over caller-selected routing and calendar snapshots:

- `RoutingSnapshot(long skuId, String outputUnitCode, String revisionCode, List<RoutingOperation> operations)` is the selected immutable route for a SKU. `RoutingOperation(int sequence, long workCenterId, BigDecimal setupMinutes, BigDecimal runMinutesPerUnit)` has a unique positive sequence, non-negative one-time setup and positive per-unit run minutes.
- `CapacityWorkOrder(String workOrderReference, long skuId, String unitCode, BigDecimal quantity, LocalDate dueDate, RoutingSnapshot routing)` supplies a stable reference, positive quantity and already-selected route snapshot.
- `WorkCenterCapacity(long workCenterId, LocalDate operatingDate, BigDecimal capacityMinutes, BigDecimal committedMinutes)` supplies total capacity and already-booked minutes for one work-center/day; a pair is unique, and dates before `asOf` are invalid.
- `CapacityPlanRequest(LocalDate asOf, List<CapacityWorkOrder> workOrders, List<WorkCenterCapacity> capacities)` contains the proposed work and date windows. `CapacityPlan` returns work-order schedules with per-operation date/minute allocations or capacity conflicts.
- `OperationAllocation` identifies sequence, work center, total required minutes, start/finish dates and daily allocations. `CapacityConflict` identifies the blocked sequence/work center plus required, available and shortage minutes. On any conflict, the work order is unscheduled, its operation allocation list is empty and all tentative allocations for that order are discarded.

Requests are processed by ascending due date and then stable work-order reference. Each routing's operations are allocated in reverse sequence, using `setupMinutes + runMinutesPerUnit × quantity`; quantities and minutes remain exact `BigDecimal` values with no rounding. An operation may span daily windows, allocated latest-first no later than its successor's start date; same-day operation precedence is date-granular, not a claim about intra-day start times. Free capacity is `max(0, capacityMinutes - committedMinutes - previously scheduled minutes)`. A failed tentative order consumes no capacity for later requests. Scheduling dates use inclusive day windows from `asOf` through each due date; missing capacity for a needed work center/day is zero available capacity.

References and routing SKU/base unit must match; route sequences, work-order references and work-center/day windows must be unique. Invalid input is rejected. This API does not create work orders, reserve capacity, persist routing/work-center master data, choose an effective routing revision, change stock or post cost. A future adapter must select the routing for the planned start date, validate entity ownership and persist/authorize the schedule under an accepted workflow contract.

## Proposed pure work-order transition rule

Status: PROPOSED; the pure transition rule is implemented on this branch. A separate persisted draft/list/detail workflow supports creation and cancellation only; there are no persisted RELEASE, START or COMPLETE commands, component inventory commands or full production lifecycle.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`. The pure entry point is `WorkOrderLifecycle.transition(WorkOrderState current, WorkOrderCommand command) -> WorkOrderState`.

Allowed transitions are `DRAFT + RELEASE -> RELEASED`, `DRAFT + CANCEL -> CANCELLED`, `RELEASED + START -> IN_PROGRESS`, `RELEASED + CANCEL -> CANCELLED`, and `IN_PROGRESS + COMPLETE -> COMPLETED`. Every other pair throws `IllegalStateException`; `COMPLETED` and `CANCELLED` are terminal. Repeated completion is therefore rejected at the state-rule level, while cross-request idempotency remains a persistence/workflow responsibility.

This status transition is descriptive only: `RELEASE` does not reserve components, `START` does not issue stock, `COMPLETE` does not receive finished goods or post WIP/cost, and `CANCEL` does not unwind prior operations. Production adapters must couple these changes to real Inventory/Accounting effects under the owner-approved transaction boundary before exposing them as operational lifecycle actions.

## Proposed production cost variance API

Status: PROPOSED; the pure calculator is implemented, but no production cost source, work-order reporting adapter or posting operation exists.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`; the module now has a direct, transitive public dependency on Foundation for `Money` and `Quantity`.

The entry point is `ProductionCostCalculator.calculate(ProductionCostRequest) -> ProductionCostReport`. The caller supplies the work-order reference, planned/good/scrapped output quantities in one Catalog base unit, and material/labor/overhead `ProductionCostInput(standardCostPerUnit, actualCost)` values in one explicit currency. `ProductionCostReport` returns those quantities, `unreportedPlannedOutput`, ordered category comparisons and exact standard/actual/variance totals. Planned quantity must equal good plus scrap plus unreported output; reported output must be positive and no greater than plan. Costs must be non-negative and currency-consistent.

For each category, `standardCost = standardCostPerUnit × (goodOutput + scrappedOutput)` and `variance = actualCost − standardCost`; positive variance is unfavorable. Totals are exact `Money` sums; this pure preview does not round, inspect Inventory movement costs, post WIP/finished goods, mutate stock or write journals. Its caller must supply actual cost snapshots matching the reported output, and this calculation does not allocate rework or costs to unreported output. The worked EUR example and rule/test IDs are documented in `erp-manufacturing/README.md`.

## Proposed Quality inspection sample API

Status: PROPOSED; the pure sample calculator is implemented on this branch, but no inspection persistence, quarantine control, disposition workflow or trace adapter exists.

Module/package: `erp-quality` / `org.kitchensink.erp.quality.api`. The independent pure entry point is `InspectionSamplingCalculator.evaluate(InspectionSampleRequest) -> InspectionFinding`.

- `InspectionSamplingPolicy(int sampleUnits, int acceptanceNumber, int rejectionNumber)` has a positive maximum sample, a non-negative acceptance number, and `acceptanceNumber < rejectionNumber <= sampleUnits`.
- `InspectionSampleRequest(long entityId, String sourceLotReference, long lotUnitCount, int inspectedUnits, int observedDefects, InspectionSamplingPolicy policy)` carries an opaque source lot/receipt/production reference and cumulative observations. It validates positive entity/lot quantity and `0 <= observedDefects <= inspectedUnits <= effective sample size`.
- Effective sample size is `min(lotUnitCount, sampleUnits)`. For a full-census lot smaller than the policy sample, effective acceptance is clamped to at most `effective sample size - 1`; effective early-rejection threshold is `min(rejectionNumber, effective sample size)`.
- `InspectionFinding` returns entity/source reference, lot/sample/inspected/defect counts and `InspectionSampleStatus` (`IN_PROGRESS`, `SAMPLE_ACCEPTABLE`, `SAMPLE_REJECTED`). At/above the effective rejection threshold the sample is rejected immediately; before sample completion it otherwise remains in progress; at completion, defects above effective acceptance reject it, otherwise the sample is acceptable.

These are illustrative deterministic sample rules, not a statistical/industry sampling standard. `SAMPLE_ACCEPTABLE` is not a physical-stock release. The pure API neither proves the source reference exists nor writes history/quarantine. A future entity-scoped adapter must resolve actual Inventory receipts/lots and manufacturing lots through public APIs; Inventory currently has no quality quarantine/release effect, and manufacturing lineage is not persisted here. Therefore actual stock blocking, release atomicity, trace-to-customer and recall remain blocked.

## Persisted nonconformance, CAPA and supplier complaint history — issue #161

Status: implemented as a standalone Quality case-history slice and registered
in the root Maven/JPMS application and canonical Flyway locations. The module
has no Quality HTTP route; its case/inspection APIs do not create stock
disposition or recall behavior.
Issue #362 adds a separate finding-only receipt-inspection API in `V15003`–`V15004`;
neither slice is a stock-disposition or recall workflow.

`QualityService` creates and reads entity-scoped `NONCONFORMANCE`, `CAPA` and
`SUPPLIER_COMPLAINT` records. Exact entity/type/reference/payload retries
return the existing record without duplicate history/audit; conflicting
payloads fail. CAPAs require a same-entity nonconformance, operator-entered
owner and due date. New supplier complaints validate the same-entity supplier
through `ProcurementService.supplierBlocked`; the returned blocked state does
not prevent complaint history and Quality performs no Procurement write.

Allowed lifecycle paths are documented with rule IDs `QLT-HISTORY-01`–`08` in
`erp-quality/README.md` and `docs/business-rules.md`. Every create appends an
initial status event; permitted transitions append immutable history and share
the Platform audit transaction. Entity-row locking serializes creation and
state changes. Literal bounded search and typed detail/history reads are
entity-scoped. Case/inspection migrations `V15001`–`V15004` remain Quality-owned;
the root app registers Quality and its explicit Flyway path. The existing
`QualityFlywayRegistrationTest` checks fresh and licensed prior-`V25001` schema
equivalence. There is still no Quality HTTP route.

`QualityServiceTest` covers case creation/state, retries, concurrency,
entity/role checks, audit rollback, schema constraints and file restart.
Case source-reference strings remain caller-owned; the case service does not
resolve receipts or change stock.

## Receipt inspection plans and findings — issue #362

Status: implemented as a standalone, finding-only Quality API through
`QualityInspectionPlanService` and `V15003`–`V15004`. It reads posted receipt/line
evidence through `InventoryService.receipt`; the source receipt remains
Inventory-owned. It persists sample policy, immutable line snapshot, evidence
references and cumulative results with exact plan/result retry keys, monotonic
counts, same-entity authorization and transactional Platform audit.

`QualityInspectionPlanServiceTest` covers posted/draft/foreign/fractional
sources, partial/accepted/rejected results, evidence, retries, role/entity
checks, audit rollback, concurrency, paging, stock invariance and file restart.
Quality is registered in the root module composition and Flyway locations.
`spring.flyway.out-of-order=true` and validation are configured; the existing
registration test checks fresh and licensed prior-`V25001` histories and
schema equivalence. Findings never release stock or create quarantine;
authoritative genealogy, trace-to-customer and recall remain unclaimed.

## Evidence-backed production genealogy and delivered-lot recall — issue #336

Status: PROPOSED. `docs/agents/manufacturing/quality-recall-contract.md`
defines future public Manufacturing producer/read contracts and Quality's
immutable report consumer; `QualityRecallTraceCalculator` remains a
caller-snapshot preview, not authoritative evidence. This documentation issue
adds no API, migration, adapter, UI or stock behavior.

Manufacturing would own immutable links from actual Inventory component-issue
lines to actual finished-receipt lines. `WorkOrderMaterial` remains planned BOM
data; the current `WorkOrderService` persists drafts/cancellation only. The
Inventory trace snapshot API (#373) and Fulfillment delivered-evidence APIs
(#374) are already implemented and registered, but no Quality consumer or
persisted recall report is available. Fulfillment still lacks a return/reversal
lookup by known production serial, and Inventory's public `issue` Javadoc still
needs its exact retry/conflict semantics documented.

A future Quality report must retain the separate source snapshot tokens and
completeness values. Inventory and Fulfillment open their snapshots under
separate owner locks; a common `asOf` does not prove a global consistent cut.
Do not claim one cross-module snapshot unless a future Workflow/Core contract
proves common transaction/isolation semantics and tests source commits between
token creation and report persistence. The report's exact retry, immutable
history, partial-production/converging-path examples and future rollback,
concurrency and idempotency tests are detailed in
`quality-recall-contract.md`.

Workflow, not Manufacturing, must own the outer cross-module production
transaction and retry boundary. Manufacturing owns genealogy persistence and
Inventory owns physical issue/receipt commands. Workflow is not currently
available in the integrated application; no producer adapter is claimed.
Quality currently has no direct Maven/JPMS edge to Manufacturing or
Fulfillment; add both direct public-API dependencies only with an accepted
Quality consumer implementation.

The current app already registers Manufacturing and Quality and sets
`spring.flyway.out-of-order=true` with migration validation. Existing module
registration tests cover Manufacturing `V14001`–`V14004` and Quality
`V15001`–`V15004` on fresh and licensed prior-`V25001` databases and compare
the resulting schemas. Do not describe out-of-order discovery as disabled.
Candidate `V14005`/`V15005` migrations do not exist; Core/Integration must
verify the exact migration and fresh/upgrade path when implementation is
assigned. No migration version is approved by this proposal.

Planning must keep #154/#162 blocked until their producer, evidence, cost,
consumer and migration prerequisites are integrated and reviewed; split the
producer scope if it exceeds 1,000 production LOC. This contract remains
PROPOSED until the applicable owners record acceptance and implementation
leaves are merged.

## Service warranty, SLA and diagnostic-ticket integration status

Status: PROPOSED for cross-module consumption and canonical-app registration. Pure warranty/SLA calculators, Service-owned installed-asset/diagnostic-ticket persistence, and a non-persisting estimate preview are implemented in `erp-service`; issue #170 adds ticket-linked parts issue through Inventory's public API. Technician dispatch, repair returns, persisted quotes and billing remain unimplemented.

Module/package: `erp-service` / `org.kitchensink.erp.service.api`. The pure warranty entry point is `WarrantyCoverageCalculator.evaluate(InstalledAssetSnapshot, WarrantyEvaluationRequest) -> WarrantyCoverageResult`:

- `InstalledAssetSnapshot(long entityId, long customerAccountId, long skuId, String serialCode, long sourceSalesOrderId, long sourceShipmentId, LocalDate coverageStartsOn, LocalDate coverageEndsOnInclusive, Set<String> excludedIssueCodes)` preserves opaque references and the agreed warranty snapshot.
- `WarrantyEvaluationRequest(long entityId, long customerAccountId, long skuId, String serialCode, LocalDate ticketOpenedOn, String issueCode)` identifies the ticketing party/item and reported issue.
- Entity, account, SKU and serial must match or evaluation fails with `IllegalArgumentException`. Coverage endpoints are inclusive; precedence is `NOT_YET_ACTIVE`, `EXPIRED`, `EXCLUDED`, then `COVERED`.
- The calculator result is a coverage classification only; it creates no work order, estimate, reservation, parts consumption or invoice. `InstalledAssetService` persists a snapshot only after resolving the customer through the source Sales order/CRM account and validating the delivered serialized Fulfillment effect against the latest Inventory trace. Warranty dates/exclusions and evidence references are supplied by an administrator because Catalog has no published warranty term.

The pure SLA entry point is `ServiceSlaCalculator.evaluate(Instant openedAt, Instant measuredAt, ServiceSlaPolicy, BusinessHoursCalendar) -> ServiceSlaEvaluation`. `BusinessHoursCalendar(ZoneId, Set<DayOfWeek>, LocalTime opensAt, LocalTime closesAt, Set<LocalDate> holidays)` defines one same-day local work window; overnight windows and breaks are not modeled. It sums exact elapsed `Duration` intersections with working, non-holiday windows after resolving local boundaries with Java `atZone`. The positive `ServiceSlaPolicy(Duration targetBusinessTime)` is met through the exact target boundary; `breached` becomes true only when elapsed business time is greater than the target. Reversed instants and invalid calendars/policies are rejected. `ServiceTicketService` persists the evidenced SLA/calendar snapshot, opening warranty classification, append-only diagnostic ticket history and exact business-time SLA query. Technician assignment, dispatch, repair returns and billing remain outside this slice; issue #170 handles actual parts issues through the Inventory API.

### Service estimate preview — safe intermediate operation

`ServiceEstimateCalculator.calculate(ServiceEstimateRequest) -> ServiceEstimatePreview` calculates an exact, pre-tax amount breakdown without persistence or posting. The administrator-only `POST /service/tickets/{id}/estimate-preview` accepts operator-entered evidence reference, labor hours/hourly charge and up to 100 part rows (`lineNumber,skuId,quantity,unitCharge`). `CatalogService.sku` resolves each part within the actor's entity; only active SKUs are accepted and quantities use their Catalog base unit. The entity's functional currency is applied to labor and part charges.

Formula: `laborAmount = laborHourlyCharge × laborHours`; `partExtension = unitCharge × quantity`; `totalAmount = laborAmount + sum(partExtensions)`. `BigDecimal` calculations are exact with no rounding; tax, discounts, FX and price-source verification are excluded. The preview uses the ticket's immutable warranty-eligibility snapshot from opening. `COVERED` requires `WARRANTY_REVIEW_REQUIRED`; all other eligibility results require `CUSTOMER_CHARGE_REVIEW_REQUIRED`. Neither review state decides coverage, customer liability or billing.

The preview is flash-only: it creates no estimate document/history, customer approval, work authorization, stock reservation/consumption, invoice or journal. A persisted quote and approval workflow, authoritative price/terms, and charge handoff remain follow-up contracts. The worked example `1.25 × EUR 80.00 + 2 EA × EUR 12.50 + 0.5 EA × EUR 5.25 = EUR 127.6250` is before tax. `SRV-ESTIMATE-01`–`03`, `SRV-ESTIMATE-CONTRACT-01` and `SRV-ESTIMATE-UI-01`–`02` map to calculator and route tests in `erp-service/README.md`.

## Service RMA and covered-charge candidates — issue #169

Status: implemented as a standalone Service API and module-local persistence
slice. The Service billable-source contract is accepted; canonical app
registration remains outstanding. `V16005` is not in application Flyway
discovery because the prior integrated migration head is `V25001` and no
deterministic upgrade path is approved.

`ServiceRmaService.openRma` accepts a same-entity non-cancelled Service ticket,
including `COMPLETED_NO_PARTS` and `COMPLETED_WITH_PARTS`, and preserves that
ticket as the source of customer, asset, serial, Sales/shipment and warranty snapshots. It validates
the exact ticket warranty snapshot and same-entity active Catalog SKUs/base
units; operator-provided prices cite a price-evidence reference and remain in
functional currency. `ServiceRmaService.rma`, `searchRmas` and `transition`
provide entity-scoped detail/search and administrator commands. No new module
dependency or cross-module write was introduced.

For `laborAmount = hourlyRate × hours`, `partExtension = unitCharge × quantity`
and `total = laborAmount + Σ(partExtension)`, `COVERED` produces the full exact
estimate as a provisional warranty candidate; every other eligibility status
produces the full estimate as a provisional customer-charge candidate. The
other candidate is zero, so allocation conserves the total exactly. These are
review candidates, not a coverage decision, customer liability, invoice or
journal.

RMA transitions are `REQUESTED → AUTHORIZED | DECLINED`,
`AUTHORIZED → RECEIVED`, and `RECEIVED → CLOSED`; decline and close are terminal.
Receipt records Service custody only and does not change the ticket or create
an Inventory return. `V16005` owns RMA/part-estimate/event tables, exact create
and per-RMA command retries, entity-lock serialization and transactional
Platform audit. `ServiceRmaServiceTest` covers inclusive warranty boundary,
future/expired review, active SKU validation, full state paths, conflicts,
entity/role checks, rollback/recovery, bounded search, concurrent retry and
file-backed restart. Service has no RMA-specific HTTP page/route and claims no
parts reservation/consumption, repair work order, carrier charge or billing.

## Ticket-linked Inventory part consumption — issue #170

Status: implemented as a standalone Service service/API slice. `V16006` owns
the ticket-to-movement link and canonical request fingerprint; `V16007` owns a
monotonic sequence for Inventory-safe compact issue references. Existing
ticket/SLA snapshots (`V16003`) and preventive-maintenance plans/history
(`V16004`) are preserved. No root reactor/app or migration-order registration
is claimed.

`ServicePartConsumptionService.consumeParts(Actor, long entityId, long ticketId,
ServicePartConsumptionRequest)` is administrator-only. Lines carry an active
same-entity Catalog SKU, quantity in a Catalog-convertible unit and optional
exact lot/serial/memo selections. Service validates Catalog SKU lifecycle and
unit conversion, then delegates the stock issue to the public
`InventoryService.issue`; Inventory owns physical quantities, FIFO layers,
actual cost, movement lines and availability. Service does not duplicate stock
or costing rows. The returned `ServicePartConsumption` links the ticket to the
exact committed Inventory movement; reads call `InventoryService.movement`.

A UUID request key and persisted SHA-256 fingerprint cover the entity, ticket,
bin/date, description and normalized lines. An exact retry reads the original
movement without reissuing or revalidating mutable Catalog/bin status; changed
payload reuse fails. `SVP` plus a Service-generated base-36 sequence creates a
unique issue reference within Inventory's 20-character bound. The sequence may
skip values on rollback; it is not itself a business identifier.

Only `OPEN` tickets transition to `IN_PROGRESS` after a successful issue;
`WAITING_FOR_PARTS` resumes after successful issue; an `IN_PROGRESS` ticket
remains in progress. Cancelled, `COMPLETED_NO_PARTS` and
`COMPLETED_WITH_PARTS` tickets reject new issues. Exact historical retries
return before current-state checks. The Inventory issue, ticket command,
Service link and Platform audit share one
Service entity-locked transaction; insufficient stock, invalid ticket state,
or audit failure rolls back the movement and link. This command does not create
a return, repair work order, customer charge, invoice or journal.

The focused H2 suite uses actual Platform, Catalog, Inventory and Service
services. `ServicePartConsumptionServiceTest` covers bulk FIFO valuation,
explicit lot/serial issue, partial-allocation rollback/recovery, audit rollback,
changed and exact retries (including after SKU deactivation), entity/role
denial, history paging, concurrent requests and file-backed database
shutdown/reopen. The full Service module suite also preserves existing
inclusive SLA and preventive-maintenance lifecycle tests. These lower-version
Service migrations remain outside canonical app discovery pending the
Core/Integration plan for fresh and previous-`V25001` upgrades.

## Persisted BOM revision API — implemented here; cross-module proposal pending review

Status: IMPLEMENTED in `feature/manufacturing`; cross-module contract remains PROPOSED pending owner review and Core reactor/app registration. This slice is limited to entity-scoped BOM revision persistence and explosion; production lifecycle, stock and accounting effects remain out of scope.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`. Direct upstream dependencies are the existing public `CatalogService`, `PlatformService`, and Foundation `Actor` contract; Manufacturing owns all BOM tables and does not read or write Catalog tables directly.

- `BomRevisionRequest(String requestKey, long parentSkuId, String revisionCode, LocalDate effectiveFrom, LocalDate effectiveThrough, List<BomComponent> components)` carries a stable entity-local idempotency key and the complete immutable revision content. Revision codes are unique per entity and parent SKU; a request key replay with identical content returns the original revision, while reuse with changed content fails. The returned `BomRevision` contains its persisted ID and derives `outputUnitCode` from Catalog.
- `BomRevisionService.createRevision(Actor, long entityId, BomRevisionRequest) -> BomRevision` is administrator-only. It validates the parent and every component via entity-scoped `CatalogService.sku`, requires active SKUs, validates Catalog base units through `CatalogService.unit`, and requires each component line to use its component SKU base unit. Quantities are per one parent base unit; no implicit unit conversion or rounding occurs.
- `BomRevisionService.revision(Actor, long entityId, long revisionId) -> BomRevision`, `searchRevisions(Actor, long entityId, Long parentSkuId, String text, int page, int size) -> BomRevisionPage`, and `explode(Actor, long entityId, long rootSkuId, BigDecimal quantity, LocalDate requiredOn) -> BomExplosion` are entity-scoped queries. Search is literal and bounded to pages 0–1000 and sizes 1–100. Explosion snapshots every revision in the entity and delegates all effectivity, unit, cycle and quantity rules to `BomExplosionCalculator`.
- Revision content is append-only; corrections require a new revision. Inclusive effective-date ranges for one parent may not overlap, while adjacent dates are permitted. Creation persists header and component lines and appends the Platform audit event in one transaction. Reads and calculation never mutate data.
- Migration `V14001` is under `META-INF/kitchensink/manufacturing/db/migration/`. `BomRevisionServiceTest` verifies exact retry/conflicting retry, active Catalog SKU and base-unit validation, inclusive effectivity selection/overlap, persistence reload, multi-level Catalog-backed explosion, cycle rejection, entity isolation, read/write roles, bounded literal search, and rollback after a later component insert fails after an earlier line has been written.

This proposal adds no Inventory, Procurement, Quality, or Accounting dependency or effect. BOM reads do not imply component availability, reservation, MRP firming, work-order creation, cost posting, or finished-goods receipt. Core registration and canonical navigation for the module-owned pages remain a separate required handoff.

## BOM revision and explosion pages — module-owned UI, canonical registration pending

The module-owned Thymeleaf pages are served at `GET /manufacturing/boms` and `GET /manufacturing/boms/explosion`. `BomRevisionController` obtains the session persona/entity through `PlatformService`, loads active Catalog SKUs through `CatalogService`, and delegates revision persistence and explosion to `BomRevisionService`; it does not query upstream tables. Revision searches support parent SKU, literal revision text and bounded pagination. The page lists saved component snapshots and exposes a revision form only to administrators.

`POST /manufacturing/boms` accepts a stable request key, parent SKU ID, revision code, inclusive effective dates and at most 100 component lines, each encoded as line number, Catalog SKU ID, base unit, quantity per parent and expected scrap fraction. `BomRevisionRequest` and the persistence API validate the authoritative inputs, entity ownership, Catalog lifecycle/units and immutable effective-date rules. The controller displays input or authorization errors without claiming a save; successful revisions redirect to their parent-SKU list. The explosion form selects a finished SKU, positive quantity and required date, then renders aggregated gross requirements and each nested BOM path. This operation is read-only and does not reserve stock, create work orders/procurement, or post cost.

`ManufacturingControllerTest` verifies real page rendering and database-backed revision creation followed by a persisted multilevel explosion (`MFG-BOM-UI-01`), plus malformed component input and rejection of viewer submission (`MFG-BOM-UI-02`). The pages remain module-owned: canonical route registration, navigation, CSRF and application security behavior must be verified by Core after module registration.

## Persisted routing and work-center API — implemented here; cross-module proposal pending review

Status: IMPLEMENTED in `feature/manufacturing`; cross-module contract remains PROPOSED pending owner review and Core reactor/app registration. The pure `CapacityScheduler` remains available for caller-supplied snapshots.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`.

- `WorkCenterRequest(String code, String name)` creates an entity-owned work-center identity; `WorkCenter(long id, String code, String name)` is its immutable public snapshot. Codes are unique within an entity. `RoutingService.createWorkCenter(Actor, long entityId, WorkCenterRequest) -> WorkCenter`, `workCenter(Actor, long entityId, long workCenterId) -> WorkCenter`, and `searchWorkCenters(Actor, long entityId, String text, int page, int size) -> WorkCenterPage` provide admin create and entity-scoped read/search.
- `RoutingRevisionRequest(String requestKey, long skuId, String revisionCode, LocalDate effectiveFrom, LocalDate effectiveThrough, List<RoutingOperation> operations)` carries a stable idempotency key and a complete immutable route. Existing `RoutingOperation(sequence, workCenterId, setupMinutes, runMinutesPerUnit)` uses exact minutes and work-center IDs owned by the same entity.
- `RoutingRevision(long id, long skuId, String outputUnitCode, String revisionCode, LocalDate effectiveFrom, LocalDate effectiveThrough, List<RoutingOperation> operations)` is the persisted immutable result. `createRoutingRevision(Actor, long entityId, RoutingRevisionRequest) -> RoutingRevision` validates an active same-entity Catalog SKU and all work centers. A matching request-key retry returns the original revision; changed content, duplicate codes and inclusive date overlaps fail. Effective date endpoints are inclusive; corrections require a new non-overlapping revision.
- `routingRevision(Actor, long entityId, long routingRevisionId) -> RoutingRevision`, `searchRoutingRevisions(Actor, long entityId, Long skuId, String text, int page, int size) -> RoutingRevisionPage`, and `effectiveRouting(Actor, long entityId, long skuId, LocalDate effectiveOn) -> RoutingSnapshot` are entity-scoped reads. The effective lookup requires exactly one matching route.
- `RoutingWorkOrderRequest(String workOrderReference, long skuId, BigDecimal quantity, LocalDate routingEffectiveOn, LocalDate dueDate, Optional<LocalDate> releaseOn)` supplies the explicit route-selection date and an optional inclusive earliest capacity date; the legacy five-argument constructor leaves the date absent. `RoutingScheduleRequest(LocalDate asOf, List<RoutingWorkOrderRequest> workOrders, List<WorkCenterCapacity> capacities)` combines requests with caller-supplied daily capacity/commitment snapshots. A supplied release date must be on or after `asOf` and on or before `dueDate`; it is propagated to `CapacityWorkOrder` and every route operation is constrained not to allocate earlier. Without it, existing `asOf` behavior is preserved. `previewSchedule(Actor, long entityId, RoutingScheduleRequest) -> CapacityPlan` resolves the Catalog base unit and effective persisted route, verifies all centers belong to the entity, then delegates to `CapacityScheduler`.
- Work-center and routing mutations require an administrator, append Platform audit history in the same transaction, and write only Manufacturing-owned tables. Read and schedule operations require entity access. Migration `V14002` is under `META-INF/kitchensink/manufacturing/db/migration/`. `RoutingServiceTest` covers exact retry/conflict, inclusive overlap/effectivity, Catalog/center ownership, bounded literal search, schedule determinism, release-date propagation, no-mutation behavior and rollback after a later operation insert fails; `RoutingContractsTest` covers invalid date bounds, snapshots and defensive copies. This API never reserves capacity, persists work orders, reads/writes stock or posts cost; capacity/commitment snapshots remain inputs until a work-order owner is integrated.

### Routing configuration and schedule preview pages — canonical registration pending

The module-owned `GET /manufacturing/schedule` page displays up to 100 entity-owned work centers, routing revisions and active Catalog SKUs. Administrators may submit `POST /manufacturing/work-centers` and `POST /manufacturing/routings`; both call `RoutingService` so service-level ownership, role checks, idempotency, Catalog validation and same-transaction Platform audit remain authoritative. Route operation rows are entered as `sequence,workCenterId,setupMinutes,runMinutesPerUnit`; a stable request key is included for revision retry handling.

The same page posts a single planned request to `/manufacturing/schedule/preview` with explicit first schedulable and route-effective dates, an optional inclusive earliest release date, a due date and at most 100 caller-supplied capacity windows (`workCenterId,date,totalCapacityMinutes,alreadyCommittedMinutes`). A supplied release date must fall between the first schedulable date and due date; capacity before it is excluded from every route operation. The page renders complete allocations or conflicts with shortage minutes; a shortage retains no partial allocation. No capacity is reserved and no work order, audit entry, stock movement or accounting effect is created. `ManufacturingControllerTest` covers setup form persistence, valid and shortage rendering, release-date input, malformed/bounded input and entity/role access (`MFG-SCHED-UI-01`–`05`). Core must register the module, expose Flyway migrations and verify canonical navigation, CSRF and application security before integrated use.

## Proposed persisted draft work-order API

Status: IMPLEMENTED on `feature/manufacturing`; this contract remains PROPOSED pending owner review and Core reactor/app registration. The API persists and cancels **drafts only**. It does not release or start production, reserve or issue components, receive finished goods, record WIP, or post cost/accounting. It uses only Manufacturing-owned persistence and the existing public Catalog, BOM and Platform contracts.

Package/module: `org.kitchensink.erp.manufacturing.api` / `org.kitchensink.erp.manufacturing`.

- `WorkOrderDraftRequest(String requestKey, String reference, long skuId, BigDecimal quantity, LocalDate requiredOn)` describes planned finished output. Catalog resolves its entity-owned SKU code, name and base unit; `BomRevisionService.explode` selects and explodes the effective immutable BOM for the required date. The returned `WorkOrder` snapshots those header values, the full path-level `ExplodedComponent` material breakdown and its initial status history.
- `WorkOrderService.createDraft(Actor, long entityId, WorkOrderDraftRequest) -> WorkOrder` requires an administrator. The request key and business reference are independently unique within the entity. An identical request-key retry returns the original persisted snapshot; reuse with changed content fails. All component path, revision and line identifiers are retained so later Catalog/BOM changes cannot rewrite the draft's material lineage.
- `WorkOrderService.workOrder(Actor, long entityId, long workOrderId) -> WorkOrder` and `searchWorkOrders(Actor, long entityId, String text, String state, int page, int size) -> WorkOrderPage` are entity-scoped reads. Text search is literal, state is an optional enum name, and paging follows the existing bounded 0–1000 page and 1–100 size convention.
- `WorkOrderService.cancelDraft(Actor, long entityId, long workOrderId, String reason) -> WorkOrder` allows only `DRAFT -> CANCELLED`; exact retries with the same normalized reason return the cancelled order, while changed reasons and other states fail. Status events and Platform audit are committed atomically with order changes. The event timestamp uses an injected UTC `Clock`.
- The module-owned Thymeleaf pages are served at `GET /manufacturing/work-orders` and `GET /manufacturing/work-orders/{id}`. Administrator-only `POST /manufacturing/work-orders` creates a draft; `POST /manufacturing/work-orders/{id}/cancel` cancels one. Viewer detail/search is entity-scoped, form values render escaped, and the pages explicitly state that drafts have no stock, capacity or cost effects. Core must register the module, add canonical navigation and verify its CSRF/security configuration before integrated-app use.
- Migration `V14003` owns the work-order header, immutable material/path snapshot and append-only status-event tables. `WorkOrderServiceTest` covers multilevel BOM snapshot persistence/reload, retry/conflict, entity and role isolation, cancellation boundaries, literal bounded search, deterministic time, and transaction rollback after partial detail/path writes. `WorkOrderContractsTest` covers immutable DTO validation; `ManufacturingControllerTest` renders the list/detail pages and exercises draft submission/cancellation and role-sensitive controls.

This draft boundary is a safe persisted planning operation only. The module-owned list/detail pages are implemented, but Core still needs to register the module and add its route to the canonical application/navigation. The existing pure `WorkOrderLifecycle` documents future transitions, but this adapter intentionally does not expose RELEASE, START or COMPLETE until Logistics/Workflow accepts the component reservation/issue/rollback and finished-receipt transaction boundary; no full production workflow is claimed by this proposal.

## Upstream contracts and integration gates

- Catalog is present at this base. `CatalogService.sku(Actor, long entityId, long skuId)` returns an entity-scoped `CatalogSku` including SKU code and `unitCode`; `unit` and `convertQuantity` provide entity-owned conversions rounded once to six places `HALF_UP`. A future BOM editor must validate active Catalog SKUs, snapshot SKU identity and convert user quantities to base units at the documented boundary. No Catalog implementation is copied here.
- Inventory is present, but component reservations/issues must remain blocked pending Logistics acceptance of the required whole/partial work-order issue and rollback contract. `InventoryService` owns stock; no manufacturing method may duplicate inventory tables, movement writes, or cost layers. Existing `fulfillReservation` consumes a whole reservation, so it is not silently treated as a partial work-order issue API.
- Procurement exposes entity-scoped purchase-order and receipt snapshots; receipts are purchasing records only and do not imply physical stock or accounting effects. MRP suggestions must not create supplier commitments until a separately accepted orchestration flow exists.
- No root/app/module-path registration, canonical-app navigation, operational work-order lifecycle or Quality/Integration publication is included in this contract. Core owns the minimal reactor/app registration. Workflow owns coupled production stock/accounting effects.

## Live MRP snapshot integration — blocked on owning contracts

Manufacturing cannot safely turn the current public inventory/procurement reads into dated `MrpSupply` records:

- `InventoryService.searchStock` returns `InventoryBalance` values with `onHand`, `reserved`, `available` and `inTransit`, but no quality-quarantine disposition. `InventoryService.searchLots` documents expiry exclusion, not quarantine exclusion, and there is no public quarantine/release API in the current inventory contract. Do not equate `available` with inspection-released stock or let MRP consume quarantined goods.
- `ProcurementService.purchaseOrder` returns `PurchaseOrder` with only an order date/status and `PurchaseOrderLine` quantities, not a confirmed availability/delivery date. `acknowledgePurchaseOrder` records a supplier reference and acknowledgement date only. `SupplierCatalogItem.leadDays` is a mutable sourcing estimate, not the supplier's confirmed delivery promise; it must not be used to fabricate a dated confirmed receipt.
- Request Inventory/Quality to publish a public, entity-scoped snapshot that distinguishes usable, reserved, in-transit, expired and quarantined quantities, and Procurement to expose entity-owned outstanding confirmed PO lines with the supplier-confirmed availability date and stable source-line references. Contracts must define base units, partial receipt/cancellation behavior, retry semantics, visibility and deterministic date snapshots before Manufacturing implements a consumer.
- Required owner tests include quarantined/expired/reserved stock exclusion, in-transit separation, partial receipt and cancelled-quantity netting, exclusion of lead-time estimates, stable source references, entity isolation and unchanged source state after MRP preview. Until accepted APIs exist, the pure caller-supplied `MrpSupply` workflow is the only supported planning operation.

## Quality and Service integration boundaries

Current public APIs still do not support general Quality inspection/quarantine; Service has a bounded ticket-linked part issue but no authoritative dispatch, repair work order or financial posting:

- Quality: `InventoryService.receipt` and `searchStock` do not expose a general quarantine/inspection gate. Fulfillment's `inspectReturnLine` and `postReturnDisposition` safely cover its own returned-goods quarantine, but that contract must not be copied or treated as an incoming/in-process/final inspection API. `WorkOrderService` persists only `DRAFT`/`CANCELLED`; it produces no released manufacturing batch, output serial or consumption genealogy.
- Service: the current public `FulfillmentService.shipmentStockEffects` provides exact shipment/Sales-line/SKU/serial/Inventory-movement identity, and `InventoryService.traceBatch` verifies whether that issue remains the latest physical trace. The installed-asset slice in `erp-service` uses these APIs and derives the buyer from the Sales order/CRM account. `CatalogSku` still has no warranty term; Service therefore requires operator-entered inclusive warranty dates/exclusions and a cited evidence reference rather than inferring a term. Persisted tickets snapshot coverage and SLA/calendar terms; `ServicePartConsumptionService` delegates ticket-linked issues to Inventory. Neither operation assigns technicians or creates a repair work order.
- No further serial-to-customer data API is requested for this Service slice. The existing ticket issue is an Inventory-owned posted movement and does not reserve stock; returns and broader repair-work-order rollback remain separate. Catalog may publish approved warranty terms later, but their absence does not prevent evidence-backed manual coverage snapshots.
- Quality requires a general owner-approved receipt/production/shipment source identity plus an atomic hold/release boundary that makes quarantined quantities unavailable to Inventory, Fulfillment and MRP. Keep Fulfillment's returned-goods quarantine authoritative for returns. Owner tests must cover quarantined-stock exclusion, actual source lineage, immutable inspection history, entity scope, retry/rollback, serial-to-customer shipment proof, warranty expiry boundary and parts consumption rollback. Service now owns authorization and completed-work evidence; Finance/Workflow owns invoice/tax conversion, and Service has no invoice generator.

## Expected verification when expanded

The focused standalone module verification covers pure calculations, persisted BOM/work-order operations, Service assets and diagnostic tickets, and module-owned UI behavior, including reload, idempotency/concurrency, entity isolation, audit rollback, SLA/warranty snapshots, source-lineage rejection and form routes. Service's upstream reads use test doubles against public DTO contracts; root-reactor integration, named-module canonical-app launch/navigation, root security/CSRF behavior and manufacturing-to-Inventory/Quality/Service live end-to-end workflows remain unverified and require owner registration and accepted transaction/stock contracts.

## Service preventive-maintenance plans — PROPOSED

- Public module API: `org.kitchensink.erp.service.api.MaintenancePlanService`. Signatures are `createPlan(Actor, long, MaintenancePlanCreateRequest): MaintenancePlan`, `plan(Actor, long, long): MaintenancePlan`, `searchPlans(Actor, long, String, MaintenancePlanState, int, int): MaintenancePlanPage`, `recordCompletion(Actor, long, long, MaintenancePlanCompletionRequest): MaintenancePlan`, `cancelPlan(Actor, long, long, MaintenancePlanCommandRequest): MaintenancePlan`, and `previewSchedule(Actor, long, LocalDate, LocalDate): MaintenanceSchedulePreview`. All types except `Actor` are in `org.kitchensink.erp.service.api`; `Actor` is `org.kitchensink.erp.foundation.api.Actor`. This is a Service-owned contract proposal, not an accepted upstream transaction contract.
- Creation is administrator-only and entity-scoped. It resolves `installedAssetId` through the existing `InstalledAssetService`, then snapshots its serial and Catalog SKU identity. `MaintenancePlanCreateRequest(requestKey, planReference, installedAssetId, firstDueOn, intervalDays, evidenceReference)` accepts an overdue initial date and a positive calendar-day interval from 1 through 3650. The entity and plan reference are unique; exact request retries return the current plan, while changed content is rejected.
- State transitions are `CREATED: absent → ACTIVE`, `COMPLETED: ACTIVE → ACTIVE`, and `CANCELLED: ACTIVE → CANCELLED`. Completion uses `MaintenancePlanCompletionRequest(requestKey, completedOn, evidenceReference)`; its date cannot be future, precede UTC plan creation, or repeat/go backward from the last completion. Successful completion sets `lastCompletedOn = completedOn` and `nextDueOn = completedOn + intervalDays`. It can occur early; it does not infer a technician work record beyond the cited operator evidence. `MaintenancePlanCommandRequest(requestKey, reason)` cancels an active plan; cancellation is terminal.
- The entity-scoped `V16004__service_preventive_maintenance.sql` migration owns plan headers and append-only event rows with the existing installed-asset composite foreign key. Each creation/completion/cancellation, audit event and header update runs transactionally under the shared Service entity lock. Request keys are unique per entity/plan, and changed payload or event-type reuse is rejected; no stock, accounting, ticket or asset-history table is written.
- `searchPlans(actor, entityId, text, state, page, size)` uses literal escaped text matching over plan reference, serial, SKU code/name, optional exact state, stable due-date order and page bounds (page 0–1000; size 1–100). The page uses 20 rows. `previewSchedule` loads active persisted plans (maximum 500) and returns at most 10,000 occurrences; it uses the next due date inclusively, calendar-day recurrence, overdue/due/upcoming status, and deterministic date/reference/asset ordering.
- Missing or foreign assets, malformed values, changed idempotency content and unsupported bounds fail with `IllegalArgumentException`; mutation by a non-administrator fails with `SecurityException`. Reads require platform legal-entity access. Same-entity Service mutations serialize under the shared entity lock, and audit/header/event changes share the database transaction.
- Worked example: next due 2026-04-08, interval 7, `asOf` 2026-04-15 and inclusive horizon 2026-04-29 yields April 8 (`OVERDUE`), April 15 (`DUE`), and April 22/29 (`UPCOMING`). The page is `/service/maintenance`; plan detail `/service/maintenance/{planId}` exposes immutable history and completion/cancel actions. The form requires a registered asset selected from its existing detail page.
- `SRV-PM-01`–`SRV-PM-02` cover the pure recurrence contract in `MaintenanceSchedulePlannerTest`; `SRV-PM-PERSIST-01`–`SRV-PM-PERSIST-10` and `SRV-PM-UI-01` cover actual plan persistence, event replay, completion advancement, cancellation, concurrent retry, isolation, rollback, search bounds, schedule limits and page behavior in `MaintenancePlanServiceTest`. Fresh migration startup was verified; upgrade from the previous integrated schema was not.
- This contract remains PROPOSED pending Core/Integration review and root/app registration. Completion is an operator assertion only; authoritative dispatch, service work orders, warranty coverage, parts reservation/consumption, estimates and billing remain blocked on Workforce, Inventory, Warranty and Finance/Workflow contracts. Module-owned routes are not verified in the canonical app, and no integration acceptance is claimed.