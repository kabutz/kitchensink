<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Service

AI-generated educational example. Not production software.

This module contains evidence-backed installed assets, diagnostic tickets, Service charge authorization and billable-work evidence, RMA persistence, Inventory-owned ticket part issues, pure warranty-eligibility and business-time SLA calculations, and non-posting covered-charge candidates. Installed assets can be registered only from the exact serialized unit on a delivered Fulfillment shipment; Service resolves its Sales order, CRM customer, Catalog SKU and latest Inventory trace through public APIs. The operator supplies warranty dates with a cited evidence reference because Catalog does not publish a warranty term. Asset registration does not reserve or change stock, create a ticket, schedule a technician, estimate charges or bill.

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
- State commands include `OPEN`, `IN_PROGRESS`, `WAITING_FOR_PARTS`, `COMPLETED_NO_PARTS`, evidence-guarded `COMPLETED_WITH_PARTS` and terminal `CANCELLED`; waiting does not reserve stock. Parts completion requires the dedicated Service billable-work source operation and never uses a generic transition. No Fulfillment, Manufacturing or accounting effect is performed.
- `/service/tickets` provides bounded search/open forms; `/service/tickets/{id}` displays warranty/SLA snapshots, current business-time status, history, notes and allowed generic administrator transitions. Billing authorization and source APIs remain service-only with no web route.
- The ticket/source contract is documented in `docs/agents/manufacturing/service-ticket-contract.md`; Finance/Integration accepted the invoice boundary, implemented by the Workflow/Receivables handoff described below.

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

## Service RMA and covered-charge candidates (`SRV-RMA-01`–`SRV-RMA-11`)

- `ServiceRmaService.openRma` creates a persisted RMA from a same-entity,
  non-cancelled Service ticket. Completed `COMPLETED_NO_PARTS` and
  `COMPLETED_WITH_PARTS` tickets remain valid sources for a later return. The RMA references the ticket through the
  public `ServiceTicketService`; customer, asset, serial, Sales order, shipment
  and warranty evidence remain owned by the immutable ticket snapshot.
- The request must repeat the ticket's exact warranty snapshot. Part estimates
  require active same-entity Catalog SKUs and base units. Labor hours, part
  quantities and operator-entered hourly/part prices use exact `BigDecimal`
  arithmetic in entity functional currency, with a cited price-evidence
  reference; no Catalog price or tax calculation is inferred.
- For `labor = hours × hourly rate`, `parts = Σ(quantity × unit charge)`, and
  `estimate = labor + parts`, a `COVERED` eligibility snapshot assigns the
  whole exact estimate to a warranty-review candidate and zero to customer
  charge. `NOT_YET_ACTIVE`, `EXPIRED` and `EXCLUDED` assign zero to the warranty
  candidate and the whole estimate to customer-charge review. The allocations
  always conserve the estimate; they are provisional review values, not a
  warranty approval, customer liability decision, invoice or journal.
- RMA states and permitted commands are `REQUESTED → AUTHORIZED` or
  `REQUESTED → DECLINED`, `AUTHORIZED → RECEIVED`, and `RECEIVED → CLOSED`.
  `DECLINED` and `CLOSED` are terminal. Recording `RECEIVED` means an operator
  confirms Service custody only; it does not create an Inventory receipt,
  reserve/consume parts, or alter the ticket.
- Entity-scoped request keys and references make exact open retries
  idempotent; a conflicting payload fails. Each transition has its own
  entity/RMA-scoped command key and required explanation; exact retries add no
  event or audit, and changed reuse or out-of-order transitions fail. The
  Service entity lock serializes changes. RMA, part estimates, event history
  and Platform audit share one transaction and recover together on failure.
- `V16005` creates Service-owned `service_rma`, `service_rma_part` and
  append-only `service_rma_event` tables. Exact decimal strings preserve input
  precision. Search is literal and entity-scoped over RMA/ticket reference,
  serial, customer and SKU with bounded 0–1000 paging, page sizes 1–100.
- `/service/rmas` provides entity-scoped literal search, status filtering and
  bounded paging; `/service/rmas/{id}` displays ticket lineage, immutable
  warranty evidence, exact estimate/candidate allocations and append-only
  history. Administrators may open requests from non-cancelled tickets and
  apply only the action allowed by the current state; viewers can read but not
  mutate. Ticket details link to the prefilled RMA form.
- The workbench uses the existing Service, Catalog and Platform contracts.
  RMA estimates remain provisional review values, and recording receipt means
  Service custody only; no Inventory receipt, repair scheduling, customer
  billing, carrier charge or financial posting is created. `V16005` remains
  included in canonical app Flyway discovery for fresh and out-of-order upgrades.

| Rule | Test evidence |
| --- | --- |
| SRV-RMA-01 exact covered RMA creation and retry | `opensCoveredRmaAndReturnsExactCreateRetry` |
| SRV-RMA-02 inclusive coverage, expired/future candidate allocation | `opensCoveredRmaAndReturnsExactCreateRetry`, `allocatesExpiredWarrantyEstimateToCustomerChargeReview` |
| SRV-RMA-03 authorized, declined, receipt and close transitions | `recordsRmaLifecycleAndRejectsOutOfOrderCommands` |
| SRV-RMA-04 conflicting retries, source coverage and active Catalog parts | `rejectsChangedRmaRetryDuplicateReferenceAndInvalidSourceData` |
| SRV-RMA-05 cancelled-ticket rejection and completed-ticket return | `rejectsCancelledTicketButAllowsCompletedTicketAndProtectsEntityOwnership` |
| SRV-RMA-06 entity/role access | `enforcesEntityAndRoleBoundaries` |
| SRV-RMA-07 audit rollback and recovery | `rollsBackRmaAndHistoryWhenAuditFailsThenRecovers` |
| SRV-RMA-08 literal search, state filter and paging | `searchesRmasByTicketEvidenceWithStatusAndPaging` |
| SRV-RMA-09 file-backed persistence reload | `reloadsRmaEstimateAndHistoryAfterContextRestart` |
| SRV-RMA-10 concurrent exact create serialization | `serializesConcurrentExactOpenRetries` |
| SRV-RMA-11 exact labor/part and candidate conservation | `coveredChargeCandidatesConserveLaborAndPartEstimateExactly` |
| SRV-RMA-UI-01–04 search, viewer access, opening, lifecycle and invalid requests | `ServiceRmaWorkbenchWebTest` |

## Ticket-linked Inventory part consumption (`SRV-PARTS-01`–`SRV-PARTS-08`)

- `ServicePartConsumptionService.consumeParts` accepts an administrator's
  entity-owned ticket, source bin, movement date and bounded part lines. The
  ticket must not be `CANCELLED`, `COMPLETED_NO_PARTS` or
  `COMPLETED_WITH_PARTS`; `OPEN` starts work
  after a successful issue, `WAITING_FOR_PARTS` resumes it, and an
  `IN_PROGRESS` ticket remains in progress.
- Each line resolves an active same-entity Catalog SKU and validates its unit
  through `CatalogService.convertQuantity`. Inventory revalidates physical
  bin/availability and owns unit conversion, lot/serial selection, FIFO layer
  consumption, movement IDs and actual issue cost. Service writes no stock
  balance, cost layer or issue line of its own.
- A canonical UUID request key and SHA-256 fingerprint cover the ticket,
  entity, bin, date, description and normalized part selections. An exact
  retry returns the linked immutable Inventory movement without reissuing
  stock, even if a SKU/bin is later inactive; changed payload reuse fails.
  `V16007` supplies a collision-free compact `SVP` + base-36 sequence reference
  within Inventory's 20-character bound.
- The Service-owned `service_part_consumption` row links the request key,
  ticket, bin/date and exact Inventory reference/movement ID. `consumption` and
  paged `history` read movement details through `InventoryService.movement`;
  `InventoryMovement` remains authoritative for actual quantities, lots,
  serials, FIFO cost and line-level evidence.
- Inventory issue, the optional ticket start/resume command, the Service link
  and Platform audit share one entity-locked transaction. Validation, stock
  shortage, ticket transition or audit failure rolls back every participant;
  receipt/return, chargeable billing and accounting are separate operations.
- `V16006` adds the entity/ticket-scoped immutable link and request fingerprint;
  `V16007` adds the short-reference sequence. Both migrations are included in
  canonical Flyway discovery and apply out of order on an existing `V25001`
  baseline. Service is registered in the root reactor; no parts HTTP route is
  claimed.

| Rule | Test evidence |
| --- | --- |
| SRV-PARTS-01 exact FIFO issue, actual cost and ticket start | `postsFifoConsumptionAndRetriesWithoutReissuingStock` |
| SRV-PARTS-02 explicit lot/serial selection | `consumesExplicitLotAndSerialSelectionsThroughInventory` |
| SRV-PARTS-03 shortage rollback and ticket waiting/resume | `rollsBackPartialIssueAndRecoversAfterMissingStockArrives` |
| SRV-PARTS-04 audit rollback and safe retry | `rollsBackInventoryAndTicketWhenServiceAuditFailsThenRecovers` |
| SRV-PARTS-05 changed/inactive/Viewer/entity denial | `rejectsChangedRetryInactiveSkuAndViewerWithoutSideEffects` |
| SRV-PARTS-06 bounded ticket history and detail ownership | `readsTicketConsumptionHistoryWithStablePaging` |
| SRV-PARTS-07 concurrent exact issue retry | `serializesConcurrentExactConsumptionRetries` |
| SRV-PARTS-08 file-backed link/movement reload | `reloadsServiceLinkAndInventoryMovementAfterFileDatabaseRestart` |

## Customer-authorized completion evidence (`SRV-BILL-01`–`SRV-BILL-06`)

- `ServiceChargeAuthorizationService` persists an entity/ticket/customer-bound
  authorization with the approved source reference and revision, effective
  date, evidence, functional currency and a revisioned CRM `BILLING` address
  snapshot. Chargeable labor and Catalog part lines retain the approved unit
  rate, net/gross basis, source revision, effective date and tax category;
  covered/waived lines require explicit evidence and carry a zero rate.
- Chargeable part authorization validates the same-entity Catalog SKU and
  base unit. Every part line, including covered/waived lines, must resolve to
  that same SKU/unit. The request's rate-source metadata is an immutable
  caller-provided snapshot; Service does not depend on Pricing or infer a rate
  from an estimate or Inventory FIFO cost.
- `ServiceBillableWorkService.recordCompletion` stores actual labor/part
  quantities, exact approved-rate extensions, completion evidence/date and
  references to the Service part-consumption and posted Inventory movement
  line. A part quantity cannot exceed its same-SKU, same-unit issue line.
  `ServiceBillableWork.sourceKey()` returns `SERVICE:<id>`; `CHARGEABLE`,
  `MIXED` and `NO_CHARGE` are derived from the actual completed lines.
- Authorization, work source, ticket completion event and Platform audit use
  the entity write lock and one transaction. Exact UUID/payload retries return
  the immutable source; changed reuse fails. `COMPLETE_WITH_PARTS` is accepted
  only through the dedicated guarded completion operation when the work source
  contains a linked Inventory issue line; the generic transition command is
  rejected. Work with no issued parts completes through the no-parts state.
- `V16008` adds the Service-owned authorization, work-source and line tables,
  composite entity/ticket constraints, and the parts-completion state. Service
  records no invoice, tax result, payment, receivable or journal, and adds no
  Workflow/Receivables dependency or HTTP route. The evidence is an operator
  assertion, not independent proof of repair.

| Rule | Test evidence |
| --- | --- |
| SRV-BILL-01 authorization and chargeable labor/parts snapshots | `recordsImmutableChargeableWorkAndRetriesWithoutDuplicatingCompletion` |
| SRV-BILL-02 covered/no-charge and mixed completion | `recordsCoveredWorkAsNoChargeWithoutInventoryEffects`, `derivesMixedOutcomeFromCompletedChargeableAndCoveredLines` |
| SRV-BILL-03 role, entity, address revision/customer and currency checks | `rejectsAuthorizationWithoutCurrentSameCustomerBillingEvidence` |
| SRV-BILL-04 audit rollback and recovery | `rollsBackAuthorizationAndCompletionWhenAuditFailsThenRecovers` |
| SRV-BILL-05 actual part issue-line quantity bound | `rejectsUnmatchedIssuedPartQuantityWithoutCompletingTicket` |
| SRV-BILL-06 concurrent exact completion retry and file-backed reload | `serializesConcurrentExactBillableWorkCompletionRetries`, `recordsImmutableChargeableWorkAndRetriesWithoutDuplicatingCompletion` |

## Workflow billing link (`SRV-BILL-07`–`SRV-BILL-08`)

- `ServiceBillableWorkService.linkInvoice` records one immutable link from a
  same-entity completed-work source to the already-posted Receivables invoice
  and preserves every chargeable Service-line / Receivables-line / tax-rule
  correspondence. `invoiceLink` reads that evidence through Service's public
  API; Service does not query Receivables tables or verify the foreign invoice.
- `recordNoCharge` persists an explicit `NO_CHARGE` outcome only when every
  completed-work extension is zero. It records no invoice ID or invoice lines.
  Exact link/no-charge retries return their saved result; changed invoice IDs,
  line mappings, source keys or outcome re-use fail closed.
- `V16009__service_billable_invoice_link.sql` owns the append-only Service link
  and line-correspondence tables. The migration stores only the foreign
  Receivables invoice ID and tax-rule IDs; it adds no Service dependency on
  Receivables, no update/delete command, and no UI route.

| Rule | Test evidence |
| --- | --- |
| SRV-BILL-07 immutable invoice link and exact line/tax mapping | `recordsImmutableChargeableWorkAndRetriesWithoutDuplicatingCompletion` |
| SRV-BILL-08 explicit no-charge result and changed-outcome rejection | `recordsCoveredWorkAsNoChargeWithoutInventoryEffects` |
| Cross-module post/link rollback and persistence | Workflow `ServiceBillingWorkflowTest.rollsBackInvoiceAndLinkWhenAccountingPostFailsThenRetries`, `invoiceAndServiceLinkSurviveFileDatabaseReload` |

## Non-persisting technician dispatch eligibility preview (`SRV-DISPATCH-01`–`SRV-DISPATCH-03`)

- `ServiceDispatchPlanner.preview(ServiceDispatchRequest)` selects the lowest technician ID whose supplied skill snapshot contains every required skill and whose supplied bookings do not overlap the proposed interval. Both proposed and existing intervals are half-open `[start, end)`, so exact adjacency is available.
- `NO_SKILLED_TECHNICIAN` means no supplied snapshot has all required skills; `NO_AVAILABLE_TECHNICIAN` means at least one skilled snapshot exists but each overlaps a booking; `ASSIGNABLE` carries the selected ID. Technicians with no skill codes are valid snapshots but cannot satisfy a non-empty requirement.
- Roster/skill/booking snapshots are caller-provided, bounded, and defensively copied. The calculation does not verify the ticket, entity ownership, technician employment or skills, roster completeness, booking freshness, business hours, travel time or qualifications against Workforce. It has no controller or persistence, does not reserve a time slot, and is not an authoritative dispatch; availability can change immediately after preview.

## Workflow-coordinated technician appointments (`SRV-APPT-01`–`SRV-APPT-04`)

Actual booking is owned by Workflow (`ServiceAppointmentWorkflowService`, #398) under the accepted Workforce appointment contract (`docs/agents/operations/workforce-appointment-contract.md`). Service has no Workforce edge and keeps no calendar of its own.

- **SRV-APPT-01 booking.** Workflow books a real Workforce appointment for a same-entity `OPEN`/`IN_PROGRESS` ticket with a `RESOLVED` skill snapshot. Required skills come only from that snapshot; Workforce validates the employee, shift containment, leave and skills. Workflow-owned `V23003` persists the ticket-appointment relationship and append-only history.
- **SRV-APPT-02 transition guard.** `ServiceTicketTransitionGuard` is an optional Service port, checked before any Service lock. While an appointment is active, every command that would make the ticket unbookable (waiting for parts, completion with or without parts, billable completion evidence, cancellation) fails with `ServiceTicketTransitionConflictException`; the ticket page shows it as an error. `START_WORK`, `RESUME_WORK` and `REOPEN` are unaffected.
- **SRV-APPT-03 retries and rollback.** Create and cancel keys are canonicalized once; exact replays return the stored relationship without revalidation; changed reuse is rejected. A failure in any participant rolls back the Workforce appointment, relationship, history and audit together.
- **SRV-APPT-04 entity and permission.** Only administrators book or cancel; viewers read. Every lookup is entity-scoped.

| Rule | Regression evidence |
| --- | --- |
| Lifecycle transitions | `ServiceTicketLifecycleTest`, `ServiceTicketContractTest` |
| Booking, replay, ineligible tickets, permissions | Workflow `ServiceAppointmentWorkflowTest` |
| Guard on transition, part completion and billable completion | Workflow `ServiceAppointmentWorkflowTest`; Service `ServiceTicketTransitionConflictWebTest` |
| Rollback, races and file-database reload | Workflow `ServiceAppointmentWorkflowTest` |
| Workforce shift, leave, skill and DST rules | Workforce `WorkforceServiceAppointmentTest`, `WorkforceAppointmentMigrationUpgradeTest` |

## Preventive maintenance (`SRV-PM-01`–`SRV-PM-10`)

- `MaintenancePlanService` persists entity-owned recurrence plans for registered Service assets. Creation verifies the asset through `InstalledAssetService` and stores immutable serial and Catalog SKU snapshots, the plan reference, source evidence, interval and initial due date. Migration `V16004` is Service-owned.
- State transitions are `CREATED: ∅ → ACTIVE`, `COMPLETED: ACTIVE → ACTIVE`, and `CANCELLED: ACTIVE → CANCELLED`. Only administrators create plans, record completion or cancel; entity-accessible users may search and view. Every successful mutation appends history and shared platform audit in one transaction under the existing Service entity write lock.
- Creation and lifecycle commands use stable request keys. Exact retries return the current plan; a changed payload or reuse of a key for another event type is rejected. Cancellation is terminal; create a new plan rather than reopening an old one.
- For an active plan, the next occurrence is `nextDueOn`; later occurrences follow `dueOn(n) = nextDueOn + n × intervalDays` for non-negative `n` through the inclusive horizon. A completion date must not be after today's UTC date, before plan creation, or equal to/before the previous completion; it advances `nextDueOn` to `completedOn + intervalDays` using calendar days.
- `previewSchedule` reads active persisted plans independently of the search filter, with up to 500 plans and 10,000 occurrences. Before `asOf` is `OVERDUE`, on `asOf` is `DUE`, and after is `UPCOMING`; results sort by due date, plan reference and asset ID. Example: next due 2026-04-08, interval 7, `asOf` 2026-04-15 and horizon 2026-04-29 yields April 8 overdue, April 15 due, and April 22/29 upcoming.
- The module page is `/service/maintenance`; an installed-asset detail links to plan creation, and `/service/maintenance/{planId}` shows details/history and admin completion/cancel actions. Search pagination is bounded to 20 results per page in the UI.
- Recording completion is an operator assertion with cited evidence, not proof of technician dispatch or repair. These workflows do not create a service work order, ticket, technician assignment, parts reservation/consumption, warranty adjudication, estimate, asset-history entry or customer charge; those remain blocked on accepted Workforce, Inventory, Warranty and Finance/Workflow contracts.
- `MaintenanceSchedulePlannerTest` covers pure recurrence, due-state boundaries, scope and output bounds. `MaintenancePlanServiceTest` covers persistence, idempotency, completion/cancellation transitions, concurrency, entity isolation, search/pagination, audit rollback, preview limits, migration startup and the module-owned pages. Root page registration and fresh/`V25001`-baseline migration behavior are verified by the app's `UiWebTest` and `ServiceFlywayRegistrationTest`; canonical-app RMA CSRF is verified by `PlatformAdministrationReachabilityWebTest.serviceRmaFormRetainsCanonicalApplicationCsrfProtection`.

## Blocked integrations

Technician appointments are booked through Workflow (see above); no booking UI or automatic technician selection exists. Repair work orders, persisted estimates, and correction workflows remain unimplemented. The dispatch and estimate previews do not replace these workflows. Service billing stays API-only: Workflow coordinates Receivables invoice creation/posting and records the immutable source-to-invoice or no-charge outcome through Service's public link API. The module is registered in the root reactor and canonical application; `ServiceConfiguration` exposes the asset, ticket, maintenance and RMA pages, while no ticket-parts or billing route is claimed.