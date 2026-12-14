<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Service diagnostic-ticket contract proposal

AI-generated educational example. Not production software.

Status: PROPOSED for owner review. This Service-owned slice builds on the installed-asset API in `d17efae` and the public SLA/warranty rule values already present in the module. It now includes a non-persisting estimate preview, but does not claim technician dispatch, parts use, manufacturing work orders, repair returns, persisted quotes/customer approval, or billing.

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

Initial state is `OPEN`. Allowed commands: `OPEN -> IN_PROGRESS` (`START_WORK`); `OPEN -> CANCELLED` (`CANCEL`); `IN_PROGRESS -> WAITING_FOR_PARTS` (`WAIT_FOR_PARTS`); `WAITING_FOR_PARTS -> IN_PROGRESS` (`RESUME_WORK`); `IN_PROGRESS -> COMPLETED_NO_PARTS` (`COMPLETE_NO_PARTS`); `COMPLETED_NO_PARTS -> OPEN` (`REOPEN`). `CANCELLED` is terminal. Exact transition-command-key retries return the current ticket without another event/audit; changed content with the same key fails. Work notes are append-only and independently idempotent. There is deliberately no command that claims parts were consumed or a parts-based repair was completed.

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