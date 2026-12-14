<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Service

AI-generated educational example. Not production software.

This module contains evidence-backed installed-asset persistence, pure warranty-eligibility and business-time SLA calculations. Installed assets can be registered only from the exact serialized unit on a delivered Fulfillment shipment; Service resolves its Sales order, CRM customer, Catalog SKU and latest Inventory trace through public APIs. The operator supplies warranty dates with a cited evidence reference because Catalog does not publish a warranty term. Registration does not reserve or change stock, create a ticket, schedule a technician, estimate charges or bill.

## Installed equipment (`SRV-ASSET-01`–`SRV-ASSET-08`)

- `InstalledAssetService.registerFromDeliveredShipment` requires an administrator, an entity-owned delivered shipment, one exact `SHIPMENT_ISSUE` effect for the serial, the matching Sales line and serial-tracked Catalog SKU, and a latest Inventory trace pointing to that same movement line.
- Service derives and snapshots the CRM account, SKU and source document references. A stable entity-scoped request key is idempotent only for the same payload; `(entity, SKU, serial)` is unique. Asset terms and initial history are immutable through the public API.
- `V16001` creates the asset snapshot/history tables; `V16002` creates a Service-owned entity write-lock table so concurrent registrations serialize before retry and uniqueness checks.
- Warranty start/end dates are inclusive, and excluded issue codes and a non-empty evidence reference are persisted. Eligibility preview is informational and does not create a ticket or determine a charge.
- `/service/assets` provides entity-scoped literal search, bounded paging and an administrator registration form. `/service/assets/{id}` displays source/history snapshots and a non-posting warranty preview.
- `InstalledAssetServiceTest` covers exact lineage, inclusive dates/exclusions, duplicate/changed sequential and concurrent retries, stale/missing/non-serial source rejection, entity access, literal search/paging, rollback on audit failure, and the rendered HTTP routes.

## Diagnostic tickets (`SRV-TICKET-01`–`SRV-TICKET-05`)

- `ServiceTicketService.openTicket` requires an existing installed-asset snapshot and operator-supplied SLA target, working calendar and agreement reference. It snapshots warranty eligibility on the opening date in the calendar time zone and derives customer/equipment/source lineage from the asset.
- `V16003` persists entity-scoped tickets, SLA/calendar snapshots, holiday/weekday rows and append-only event/note history. Asset and ticket writes share the `V16002` per-entity lock; ticket creation and event retries are idempotent and audit-transactional.
- State commands are limited to `OPEN`, `IN_PROGRESS`, `WAITING_FOR_PARTS`, `COMPLETED_NO_PARTS` and terminal `CANCELLED`; waiting does not reserve stock, and completion explicitly does not claim parts use. No Inventory, Fulfillment, Manufacturing or accounting effect is performed.
- `/service/tickets` provides bounded search/open forms; `/service/tickets/{id}` displays warranty/SLA snapshots, current business-time status, history, notes and allowed administrator transitions.
- Ticket contracts are proposed in `docs/agents/manufacturing/service-ticket-contract.md`; remain PROPOSED pending owner review and Core's canonical module registration.

## Non-persisting estimate preview (`SRV-ESTIMATE-01`–`SRV-ESTIMATE-03`)

- An administrator may calculate a preview from an active ticket using an operator-entered price evidence reference, labor hours/rate and up to 100 part lines. The reference is not independently verified; parts are validated as active, same-entity Catalog SKUs, with quantities in each SKU's base unit. Every amount uses the legal entity's functional currency.
- `ServiceEstimateCalculator.calculate(ServiceEstimateRequest)` computes `labor = hourly charge × hours`, `part extension = unit charge × quantity`, and `total = labor + all part extensions`. All `BigDecimal` operations are exact and unrounded; taxes, discounts and currency conversion are excluded. At least labor or one part line is required, hours are bounded to 10,000, and part line numbers must be unique.
- The estimate uses the ticket's immutable warranty-eligibility snapshot from opening. `COVERED` requires `WARRANTY_REVIEW_REQUIRED`; all other eligibility results require `CUSTOMER_CHARGE_REVIEW_REQUIRED`. Neither status is a final coverage, customer-liability or billing decision.
- The form on `/service/tickets/{id}` posts to `/service/tickets/{id}/estimate-preview`. It displays a flash-only calculation and does not persist an estimate, approve work, reserve/consume stock, calculate tax, or create an invoice/accounting entry. Both coverage and customer-charge responsibility still require human review.
- Worked example: `1.25 hours × EUR 80.00 + 2 EA × EUR 12.50 + 0.5 EA × EUR 5.25 = EUR 127.6250` before tax. The displayed pre-tax total retains exact decimal precision.

## Warranty coverage (`SRV-WARRANTY-01`–`SRV-WARRANTY-02`)

- The installed asset snapshot carries entity, CRM customer, Catalog SKU, serial, source Sales order and source Fulfillment shipment identifiers plus inclusive start/end dates and normalized excluded issue codes.
- Ticket entity, customer, SKU and serial must all match the asset snapshot or evaluation fails with `IllegalArgumentException`.
- Coverage precedence is `NOT_YET_ACTIVE` before the start, `EXPIRED` after the inclusive end, `EXCLUDED` for an active-date issue code exclusion, and `COVERED` otherwise. This is eligibility only, not a guarantee of warranty payment or a billing decision.

## Business-time SLA (`SRV-SLA-01`–`SRV-SLA-02`)

`ServiceSlaCalculator` intersects the ticket interval with a local daily open/close window for configured weekdays, excluding holidays, and resolves dates in the configured `ZoneId`. Overnight shifts and breaks are not modeled. It preserves exact `Duration`; elapsed time equal to the SLA target is not breached, and breach begins strictly after that boundary.

Example: with Europe/Berlin hours 09:00–17:00 Monday–Friday, a ticket opened at 09:00 local and measured at 11:00 local has exactly two business hours elapsed. A two-hour target is still met at 11:00 and is breached one second later.

| Rule | Test evidence |
| --- | --- |
| SRV-ASSET-01 delivered serial and immutable lineage | `registersDeliveredSerialAndReturnsExactRetryWithoutAnotherAudit` |
| SRV-ASSET-02 changed retries and duplicate serial | `rejectsChangedRetryAndDuplicateInstalledSerial` |
| SRV-ASSET-03 source state, serial and latest physical trace | `rejectsUndeliveredMissingAndStaleOrBulkShipmentEvidence` |
| SRV-ASSET-04 entity, role, literal search and paging | `enforcesEntityRoleAndLiteralBoundedSearch` |
| SRV-ASSET-05 transactional rollback | `rollsBackAssetAndHistoryWhenAuditFails` |
| SRV-ASSET-06 invalid entity and request bounds | `rejectsSearchBoundsAndInvalidEntityIdentity` |
| SRV-ASSET-07 inconsistent source references and physical trace | `rejectsInconsistentSalesCrmAndInventoryLineage` |
| SRV-ASSET-08 concurrent identical registration | `concurrentIdenticalRequestsProduceOneInstalledAsset` |
| SRV-ASSET-CONTRACT-01 immutable DTO constraints | `rejectsInvalidAssetRequestsAndPublicValueObjects` |
| SRV-ASSET-UI-01 real module pages and registration | `rendersAssetPagesAndRegistersThroughTheActualServiceRoute` |
| SRV-TICKET-01 coverage/SLA snapshots and transitions | `opensTicketSnapshotsWarrantyAndSlaAndPreservesIdempotentHistory` |
| SRV-TICKET-02 audit rollback | `rollsBackTicketAndCalendarWhenAuditFails` |
| SRV-TICKET-03 concurrent open idempotency | `concurrentIdenticalTicketRequestsCreateOneTicket` |
| SRV-TICKET-04 expired warranty eligibility | `snapshotsExpiredWarrantyWhenOpeningTicketWithoutBilling` |
| SRV-TICKET-05 idempotency and search boundaries | `rejectsChangedTicketOpenSnapshotsAndInvalidTicketSearches` |
| SRV-TICKET-STATE-01–02 allowed and forbidden transitions | `ServiceTicketLifecycleTest` |
| SRV-TICKET-CONTRACT-01 bounded immutable values | `ServiceTicketContractTest.rejectsMalformedTicketRequestsAndSnapshots` |
| SRV-TICKET-UI-01 Service Desk routes and detail | `rendersServiceDeskAndTicketDetailRoutes` |
| SRV-ESTIMATE-01 exact labor/part amounts and covered review | `ServiceEstimateCalculatorTest.calculatesExactLaborAndPartExtensionsForWarrantyReview` |
| SRV-ESTIMATE-02 non-covered results and input bounds | `ServiceEstimateCalculatorTest.classifiesNoncoveredWarrantyResultsAsCustomerChargeReview`, `rejectsMalformedEstimateInputsAndMixedCurrencies` |
| SRV-ESTIMATE-CONTRACT-01 public estimate snapshots | `ServiceEstimateCalculatorTest.rejectsInconsistentPublicPreviewValuesAndPartExtensions` |
| SRV-ESTIMATE-UI-01–02 admin preview, Catalog validation and no side effects | `InstalledAssetServiceTest.previewsEvidenceBasedEstimateWithoutPersistingOrTouchingStock`, `rejectsViewerAndInactiveSkuEstimatePreviewsWithoutSideEffects` |
| SRV-DISPATCH-01 skill matching and deterministic selection | `ServiceDispatchPlannerTest.selectsLowestIdTechnicianWithAllSkillsRegardlessOfInputOrder` |
| SRV-DISPATCH-02 half-open booking availability | `ServiceDispatchPlannerTest.allowsExactBookingBoundariesAndRejectsOverlappingAvailability` |
| SRV-DISPATCH-03 unavailable and unqualified roster outcomes | `ServiceDispatchPlannerTest.classifiesMissingSkillsAndAcceptsAnUnskilledSnapshot` |
| SRV-DISPATCH-CONTRACT-01–02 validation and immutable snapshots | `ServiceDispatchPlannerTest.rejectsInvalidDispatchInputsAndInconsistentResultSnapshots`, `sortsAndDefensivelyCopiesCallerSnapshots` |
| SRV-PM-01 recurrence and inclusive schedule dates | `MaintenanceSchedulePlannerTest.calculatesAnchoredRecurrencesAndClassifiesInclusivePlanningDate`, `includesAnOccurrenceOnTheInclusiveHorizonAndExcludesTheNextOne` |
| SRV-PM-02 entity, input and expansion bounds | `MaintenanceSchedulePlannerTest.rejectsMalformedScopeDatesAndPlanCollections`, `rejectsExpansionBeyondOccurrenceBoundBeforeBuildingResults`, `defensivelyCopiesSnapshotsAndValidatesPreviewValues` |
| SRV-WARRANTY-01 inclusive expiry and start | `treatsCoverageStartAndExpiryAsInclusive` |
| SRV-WARRANTY-02 exclusions and ownership | `excludedIssueRemainsChargeableDuringActiveWarrantyDates`, `rejectsDifferentEntityCustomerSkuOrSerial`, `rejectsInvalidAssetTermsAndTicketIdentity` |
| SRV-SLA-01 business hours/holiday/zone arithmetic | `excludesClosedHoursWeekendsAndConfiguredHolidays`, `resolvesBusinessWindowsInTheCalendarZoneAcrossDaylightSavingChange`, `returnsZeroBusinessTimeOutsideTheWorkingCalendar` |
| SRV-SLA-02 exact target boundary and validation | `targetBoundaryIsMetAndOneSecondAfterIsBreached`, `rejectsReversedIntervalsInvalidPoliciesAndInvalidCalendars` |

## Non-persisting technician dispatch eligibility preview (`SRV-DISPATCH-01`–`SRV-DISPATCH-03`)

- `ServiceDispatchPlanner.preview(ServiceDispatchRequest)` selects the lowest technician ID whose supplied skill snapshot contains every required skill and whose supplied bookings do not overlap the proposed interval. Both proposed and existing intervals are half-open `[start, end)`, so exact adjacency is available.
- `NO_SKILLED_TECHNICIAN` means no supplied snapshot has all required skills; `NO_AVAILABLE_TECHNICIAN` means at least one skilled snapshot exists but each overlaps a booking; `ASSIGNABLE` carries the selected ID. Technicians with no skill codes are valid snapshots but cannot satisfy a non-empty requirement.
- Roster/skill/booking snapshots are caller-provided, bounded, and defensively copied. The calculation does not verify the ticket, entity ownership, technician employment or skills, roster completeness, booking freshness, business hours, travel time or qualifications against Workforce. It has no controller or persistence, does not reserve a time slot, and is not an authoritative dispatch; availability can change immediately after preview.

## Preventive maintenance (`SRV-PM-01`–`SRV-PM-10`)

- `MaintenancePlanService` persists entity-owned recurrence plans for registered Service assets. Creation verifies the asset through `InstalledAssetService` and stores immutable serial and Catalog SKU snapshots, the plan reference, source evidence, interval and initial due date. Migration `V16004` is Service-owned.
- State transitions are `CREATED: ∅ → ACTIVE`, `COMPLETED: ACTIVE → ACTIVE`, and `CANCELLED: ACTIVE → CANCELLED`. Only administrators create plans, record completion or cancel; entity-accessible users may search and view. Every successful mutation appends history and shared platform audit in one transaction under the existing Service entity write lock.
- Creation and lifecycle commands use stable request keys. Exact retries return the current plan; a changed payload or reuse of a key for another event type is rejected. Cancellation is terminal; create a new plan rather than reopening an old one.
- For an active plan, the next occurrence is `nextDueOn`; later occurrences follow `dueOn(n) = nextDueOn + n × intervalDays` for non-negative `n` through the inclusive horizon. A completion date must not be after today's UTC date, before plan creation, or equal to/before the previous completion; it advances `nextDueOn` to `completedOn + intervalDays` using calendar days.
- `previewSchedule` reads active persisted plans independently of the search filter, with up to 500 plans and 10,000 occurrences. Before `asOf` is `OVERDUE`, on `asOf` is `DUE`, and after is `UPCOMING`; results sort by due date, plan reference and asset ID. Example: next due 2026-04-08, interval 7, `asOf` 2026-04-15 and horizon 2026-04-29 yields April 8 overdue, April 15 due, and April 22/29 upcoming.
- The module page is `/service/maintenance`; an installed-asset detail links to plan creation, and `/service/maintenance/{planId}` shows details/history and admin completion/cancel actions. Search pagination is bounded to 20 results per page in the UI.
- Recording completion is an operator assertion with cited evidence, not proof of technician dispatch or repair. These workflows do not create a service work order, ticket, technician assignment, parts reservation/consumption, warranty adjudication, estimate, asset-history entry or customer charge; those remain blocked on accepted Workforce, Inventory, Warranty and Finance/Workflow contracts.
- `MaintenanceSchedulePlannerTest` covers pure recurrence, due-state boundaries, scope and output bounds. `MaintenancePlanServiceTest` covers persistence, idempotency, completion/cancellation transitions, concurrency, entity isolation, search/pagination, audit rollback, preview limits, migration startup and the module-owned pages. Root registration, upgrade from the previous integration revision and canonical-app security/CSRF remain unverified.

## Blocked integrations

Authoritative technician roster/skill management and persisted dispatch, actual parts reservation/consumption rollback, repair/return outcomes, persisted estimate/customer-approval workflows and billing remain unimplemented. The dispatch and estimate previews do not replace these workflows. Parts effects require an accepted cross-module transaction boundary; billing remains a Finance/Workflow responsibility. The module declares dependencies on existing public APIs but remains unregistered in the root reactor/canonical application, so the module-owned routes are not yet exposed by the integrated application.