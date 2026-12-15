<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Service diagnostic-ticket contract proposal

AI-generated educational example. Not production software.

Status: PROPOSED for owner review. This `ServiceTicketService` slice builds on the installed-asset API in `d17efae` and the public SLA/warranty rule values already present in the module. It includes a non-persisting estimate preview; ticket commands themselves do not claim technician dispatch, parts consumption, manufacturing work orders, repair returns, persisted quotes/customer approval, or billing.

## Proposed public API

Named module: `org.kitchensink.erp.service`; package: `org.kitchensink.erp.service.api`.

```java
ServiceTicketService.openTicket(
    Actor actor, long entityId, ServiceTicketOpenRequest request) -> ServiceTicket
ServiceTicketService.ticket(Actor actor, long entityId, long ticketId) -> ServiceTicket
ServiceTicketService.searchTickets(
    Actor actor, long entityId, String text, String state, int page, int size) -> ServiceTicketPage
ServiceTicketService.transition(
    Actor actor, long entityId, long ticketId, ServiceTicketTransitionRequest request) -> ServiceTicket
ServiceTicketService.addWorkNote(
    Actor actor, long entityId, long ticketId, ServiceTicketWorkNoteRequest request) -> ServiceTicket
ServiceTicketService.slaStatus(
    Actor actor, long entityId, long ticketId, Instant measuredAt) -> ServiceTicketSlaStatus
```

`ServiceTicketOpenRequest` contains an entity-scoped idempotency key, existing Service asset ID, issue code, description, `ServiceSlaPolicy`, `BusinessHoursCalendar`, and required SLA-agreement evidence reference. It contains no customer, serial, shipment, or SKU selector: Service resolves those from the immutable installed-asset snapshot. No money or quantity is calculated. `ServiceTicket` returns immutable customer/equipment/source snapshots, opening instant, issue, status, warranty eligibility as of opening, SLA/calendar snapshot, evidence reference, and append-only event history. Search is literal and bounded (page 0–1000, size 1–100).

## State and effect boundary

Initial state is `OPEN`. Allowed commands: `OPEN -> IN_PROGRESS` (`START_WORK`); `OPEN -> CANCELLED` (`CANCEL`); `IN_PROGRESS -> WAITING_FOR_PARTS` (`WAIT_FOR_PARTS`); `WAITING_FOR_PARTS -> IN_PROGRESS` (`RESUME_WORK`); `IN_PROGRESS -> COMPLETED_NO_PARTS` (`COMPLETE_NO_PARTS`); `COMPLETED_NO_PARTS -> OPEN` (`REOPEN`). `CANCELLED` is terminal. Exact transition-command-key retries return the current ticket without another event/audit; changed content with the same key fails. Work notes are append-only and independently idempotent. The ticket state machine does not itself issue parts or claim a parts-based repair is complete.

`COMPLETE_NO_PARTS` is for diagnosis or labour-only work and has no Inventory, Fulfillment, Manufacturing, or accounting effect. `WAITING_FOR_PARTS` records only the Service ticket state; it does not reserve or promise stock. Warranty eligibility is a snapshot, not an authorization to bill or guarantee payment. SLA checks use the per-ticket policy/calendar supplied from the cited agreement and `Clock`; a query takes an explicit measurement instant for deterministic results. Inclusive business-hour boundaries retain the existing calculator semantics.

## Non-persisting estimate preview

`ServiceEstimateCalculator.calculate(ServiceEstimateRequest) -> ServiceEstimatePreview` is a pure, exact, pre-tax calculation. `ServiceTicketController` exposes an administrator-only `POST /service/tickets/{id}/estimate-preview` on an active diagnostic ticket. It uses the ticket's immutable warranty-eligibility snapshot from opening, takes an operator-entered price evidence reference and labor hours/hourly charge, and accepts up to 100 part rows containing line number, Catalog SKU ID, quantity and unit charge. Part SKUs are resolved through same-entity `CatalogService.sku`, must be `ACTIVE`, and quantities use their Catalog base units. All amounts use the legal entity's functional currency.

The formula is `laborAmount = laborHourlyCharge × laborHours`, `partExtension = unitCharge × quantity`, and `totalAmount = laborAmount + sum(partExtensions)`. Decimal arithmetic is exact with no rounding; tax, discounts, FX and price-source verification are not included. `COVERED` maps to `WARRANTY_REVIEW_REQUIRED`; `NOT_YET_ACTIVE`, `EXPIRED` and `EXCLUDED` map to `CUSTOMER_CHARGE_REVIEW_REQUIRED`. Neither classification is final. The page shows a flash-only result; it does not persist a quote/history, approve coverage or customer liability, authorize work, reserve/consume stock, or create an invoice or journal.

Example: 1.25 labor hours at EUR 80.00, two EA at EUR 12.50, and 0.5 EA at EUR 5.25 gives EUR 127.6250 before tax and requires warranty review if the ticket snapshot is `COVERED`. `ServiceEstimateCalculatorTest` covers exact arithmetic, all warranty classifications, malformed bounds/currencies and public immutable-result conservation; `InstalledAssetServiceTest` verifies the actual ticket route, role/Catalog rejection and absence of stock/ticket-state side effects.

## Proposed non-persisting technician dispatch eligibility preview

`ServiceDispatchPlanner.preview(ServiceDispatchRequest) -> ServiceDispatchPreview` is a pure rule over an entity-scoped Service ticket ID, proposed `[start, end)` interval, required skill codes, and caller-supplied technician snapshots. It sorts by technician ID and selects the lowest ID whose snapshot contains every required skill and has no existing half-open booking intersecting the proposed interval. A booking ending exactly at the proposed start or beginning exactly at its end is available. Outcomes distinguish `ASSIGNABLE`, `NO_SKILLED_TECHNICIAN`, and `NO_AVAILABLE_TECHNICIAN`.

Skill and booking snapshots are bounded and immutable after construction. This API has no `entityId` or authenticated `Actor`: its caller must authorize and resolve the ticket and build a complete, current, same-entity roster snapshot. The planner does not verify ticket state, ownership, technician employment/skills, roster completeness, booking freshness, business hours, travel time or Workforce qualifications. It has no controller or persistence, does not reserve a time slot, and cannot be treated as an assignment. The proposed API must not be used to claim that a technician was dispatched.

Rule evidence: `ServiceDispatchPlannerTest` covers deterministic selection, all-required-skill matching, exact half-open boundaries, overlap, unskilled/missing roster outcomes, invalid values and defensive copying (`SRV-DISPATCH-01`–`03`, `SRV-DISPATCH-CONTRACT-01`–`02`). Persisted dispatch, authoritative Workforce roster integration and time reservation remain separate work requiring owner review and a concurrency-safe persistence contract.

## Ownership and errors

All records are scoped to one `entityId`; the owning customer and equipment are derived from `InstalledAssetService`. Writes require `ADMIN`; reads require successful `PlatformService.legalEntity` authorization. Denied writes throw `SecurityException`; invalid inputs, foreign/missing asset/ticket references, changed idempotency retries, and forbidden transitions throw `IllegalArgumentException`. Inconsistent stored rows throw `IllegalStateException`.

Service owns the ticket, SLA snapshot, immutable event/note, and Platform audit transaction. It uses a Service-owned entity write lock before idempotency and state checks, at `READ_COMMITTED`, so same-entity ticket commands serialize; public InstalledAsset reads are read-only and no foreign tables are written. Request keys are unique within the entity for ticket creation and within one ticket for transition/note events.

Example: an administrator opens ticket key `T-44` for Service asset `81` with issue `LEAK`, a cited SLA agreement, an eight-business-hour target, and the customer's evidenced weekday calendar. Service derives the customer's serial and source shipment, evaluates warranty on the opening date in the calendar zone, and stores an `OPEN` snapshot. Starting, waiting for parts, resuming, completing a no-parts diagnostic, reopening, or cancelling creates ordered history; no operation changes stock or invoices.

## Migration, pages, and verification

- Append migration `V16003` for tickets, SLA calendar snapshots, event history and notes; keep `V16001` and `V16002` immutable.
- Provide `/service/tickets` list/open and `/service/tickets/{id}` detail/work-note/state operations with visible transition errors and role checks.
- Verify exact retry, changed retry, ticket history reload, reopen history, duplicate completion, invalid transitions, warranty expiry/exclusion at opening, SLA exact boundary/time-zone/holiday behavior, foreign entity/asset rejection, paging/search, audit rollback and same-entity concurrent command idempotency.
- Core must register the module, expose navigation/security/CSRF, and coordinate migration ordering; do not modify owner-owned root/app wiring here.
- Remain PROPOSED until owner review. Technician skills/overlap scheduling, actual parts rollback/consumption, work orders, return outcomes, persisted estimate/customer-approval workflows and Finance/Workflow billing remain separate slices; the preview above does not implement these effects.

## Technician scheduling ownership decision — issue #357

Audit base: `a2e13184e51acdba656fe682c559585e868d0d1e`. The implemented
`ServiceTicketService` lifecycle (open, transition, reopen, cancel, notes,
SLA/history) is available at that SHA; technician booking is not. The
`ServiceDispatchPlanner` remains an ephemeral, non-persisting eligibility
preview over caller-supplied technician/skill/booking snapshots. Its
`ASSIGNABLE` result means only “eligible under these supplied snapshots”; it
does not identify an authoritative roster, reserve time or book an employee.

### Ownership decision (proposed; owner approval required)

Do not add a direct Service→Workforce dependency or a second Service-owned
technician calendar. Service remains authoritative for ticket state and SLA;
Workforce remains authoritative for employee identity, skill assessments and
employee time commitments. The lawful cross-module orchestrator under the
current direct-dependency DAG is **Workflow**, whose allowed dependencies
include both Service and Workforce. Workflow is not implemented or registered
in the root reactor/application, so no actual ticket-to-technician booking is
available today. The ticket-lifecycle acceptance in #168 is complete; its
persisted booking criterion remains blocked.

| Operation | Owner | Current meaning |
| --- | --- | --- |
| Ticket state, warranty-at-opening and SLA evidence | Service | Implemented at the audited SHA; no technician assignment is implied. |
| Requested visit window/proposal | Service | Recommended separate draft record; request/history only, no employee, reservation or booked state. Pending owner approval. |
| Employee shift/calendar commitment | Workforce | `scheduleShift` is the authoritative generic shift command, not a Service appointment API. |
| Actual ticket-to-technician appointment | Workflow coordinating Service and Workforce | Lawful future owner under the current DAG; unavailable until Workflow is registered and Workforce approves an appointment-specific contract. |

The recommended bounded Service planning operation is a persisted,
non-authoritative `ServiceVisitProposal`, separate from the ticket lifecycle.
Its request may record the ticket, an entity-scoped request key, a desired
`[startAt, endAt)` visit window and operator note. The immutable proposal and
its history may have `REQUESTED` and `CANCELLED` states only. It has no
technician ID, Workforce shift ID, `ASSIGNED`, `BOOKED` or `CONFIRMED` state;
creating or cancelling it reserves no time and does not advance the ticket.
`ServiceDispatchPlanner` remains a separate ephemeral candidate preview and
its supplied roster/booking results are not persisted into the proposal.

If the owner selects this path, the proposed public API is:

```java
ServiceVisitProposalService.createProposal(
    Actor actor, long entityId, long ticketId, ServiceVisitProposalRequest request)
    -> ServiceVisitProposal
ServiceVisitProposalService.proposal(Actor actor, long entityId, long proposalId)
    -> ServiceVisitProposal
ServiceVisitProposalService.searchProposals(
    Actor actor, long entityId, long ticketId, int page, int size) -> ServiceVisitProposalPage
ServiceVisitProposalService.cancelProposal(
    Actor actor, long entityId, long proposalId, String requestKey, String reason)
    -> ServiceVisitProposal
```

`ServiceVisitProposalRequest` contains an entity-scoped idempotency key, exact
desired start/end instants and a bounded customer/dispatcher note. It contains
no employee ID, skill qualification claim, Workforce shift ID or assignment
state. The proposal validates the same-entity ticket through
`ServiceTicketService`, enforces `startAt < endAt`, and records append-only
`REQUESTED`/`CANCELLED` history and Platform audit in one Service transaction.
Exact request retries return the original proposal; changed payload reuse
fails. It is not an authorization, confirmed appointment, availability
reservation, technician assignment, dispatch or SLA guarantee. The project
owner must explicitly accept this narrower scope before #168 can close its
scheduling requirement; otherwise #168 remains blocked on the Workforce/
Workflow prerequisite.

Actual ticket-to-technician booking remains a separate cross-module feature.
When authorized, Workflow—not Service—would validate the same-entity ticket,
coordinate a Workforce-owned appointment/availability command, and persist
the ticket-to-booking relationship under one idempotency key. It must join the
same local transaction (or document an owner-approved compensation) and must
not treat a proposal or planner preview as a booking. Workforce may add an
appointment-specific contract; reusing `scheduleShift` for customer visits
would conflate employee work shifts with appointments.

### Current Workforce API gap

`WorkforceService.employees(Actor, long)`,
`skillAssessments(Actor, long, long)`, `shifts(Actor, long)`,
`scheduleShift(Actor, long, long, LocalDateTime, LocalDateTime)` and
`cancelShift(Actor, long, long, String)` are available. `scheduleShift` owns a
generic employee shift and enforces overlap, 11-hour rest and 12-hour maximum
duration under an employee lock; it is not a Service appointment. It has no
external source/ticket reference or request idempotency key, rejects an exact
duplicate interval as overlap, and does not validate Service-required skills.
Skill assessments are returned as historical snapshots, so a booking contract
must define the qualifying assessment as of the requested work date and the
inclusive `validUntil` boundary. Workforce shift times are `LocalDateTime`,
while Service preview windows are `Instant`; entity-zone and daylight-saving
gap/overlap conversion must be specified before adapting the preview.

### Contract and owner gate

Owner acceptance is required for the proposed non-authoritative Service
proposal to satisfy #168's safe intermediate scheduling scope. If actual
booking is required instead, keep #168 blocked until Workforce approves an
appointment-specific public contract with a stable external idempotency key,
entity/employee scope, skill-assessment boundary, entity-time-zone and
daylight-saving rules, and cancellation/rollback behavior. Workflow must be
registered and own the cross-module relationship using only its permitted
Service/Workforce edges. Do not add a Service→Workforce edge without explicit
architecture approval, and do not claim actual assignment from the existing
preview. No production API, migration or test is added by #357.