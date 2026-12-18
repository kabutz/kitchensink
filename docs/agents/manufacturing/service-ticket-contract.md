<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Service ticket and billable-work contract

AI-generated educational example. Not production software.

Status: The Service ticket and Service-local charge-authorization/work-source APIs are implemented in this slice. The end-to-end Finance/Workflow invoice boundary was accepted under #399 after PR #525 and Finance/Integration acceptance; its Receivables/Workflow implementation remains outstanding. Generic ticket commands do not claim technician dispatch, parts consumption, manufacturing work orders, repair returns, or invoicing; the separate billable-work operation records only Service-owned evidence.

## Service public API

Named module: `org.kitchensink.erp.service`; package: `org.kitchensink.erp.service.api`.

```java
ServiceTicketService.openTicket(
    Actor actor, long entityId, ServiceTicketOpenRequest request) -> ServiceTicket
ServiceTicketService.ticket(Actor actor, long entityId, long ticketId) -> ServiceTicket
ServiceTicketService.searchTickets(
    Actor actor, long entityId, String text, String state, int page, int size) -> ServiceTicketPage
ServiceTicketService.transition(
    Actor actor, long entityId, long ticketId, ServiceTicketTransitionRequest request) -> ServiceTicket
ServiceTicketService.completeWithParts(
    Actor actor, long entityId, long ticketId, long billableWorkId) -> ServiceTicket
ServiceTicketService.addWorkNote(
    Actor actor, long entityId, long ticketId, ServiceTicketWorkNoteRequest request) -> ServiceTicket
ServiceTicketService.slaStatus(
    Actor actor, long entityId, long ticketId, Instant measuredAt) -> ServiceTicketSlaStatus
```

`ServiceTicketOpenRequest` contains an entity-scoped idempotency key, existing Service asset ID, issue code, description, `ServiceSlaPolicy`, `BusinessHoursCalendar`, and required SLA-agreement evidence reference. It contains no customer, serial, shipment, or SKU selector: Service resolves those from the immutable installed-asset snapshot. No money or quantity is calculated. `ServiceTicket` returns immutable customer/equipment/source snapshots, opening instant, issue, status, warranty eligibility as of opening, SLA/calendar snapshot, evidence reference, and append-only event history. Search is literal and bounded (page 0–1000, size 1–100).

## State and effect boundary

Initial state is `OPEN`. Allowed commands: `OPEN -> IN_PROGRESS` (`START_WORK`); `OPEN -> CANCELLED` (`CANCEL`); `IN_PROGRESS -> WAITING_FOR_PARTS` (`WAIT_FOR_PARTS`); `WAITING_FOR_PARTS -> IN_PROGRESS` (`RESUME_WORK`); `IN_PROGRESS -> COMPLETED_NO_PARTS` (`COMPLETE_NO_PARTS`); `COMPLETED_NO_PARTS -> OPEN` (`REOPEN`). A separate `COMPLETE_WITH_PARTS` operation transitions `IN_PROGRESS -> COMPLETED_WITH_PARTS` only when a persisted billable-work source for the ticket includes a posted Service-linked Inventory issue line; the generic `transition` command rejects it. `COMPLETED_WITH_PARTS` and `CANCELLED` are terminal. Exact transition-command-key retries return the current ticket without another event/audit; changed content with the same key fails. Work notes are append-only and independently idempotent.

`COMPLETE_NO_PARTS` is for diagnosis or labour-only work and has no Inventory, Fulfillment, Manufacturing, or accounting effect. `WAITING_FOR_PARTS` records only the Service ticket state; it does not reserve or promise stock. Warranty eligibility is a snapshot, not an authorization to bill or guarantee payment. The Service-local authorization/work-source APIs record customer-approved rates or coverage, actual completed quantities and issue lineage, but do not create an invoice or calculate tax. SLA checks use the per-ticket policy/calendar supplied from the cited agreement and `Clock`; a query takes an explicit measurement instant for deterministic results. Inclusive business-hour boundaries retain the existing calculator semantics.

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

Service owns the ticket, SLA snapshot, charge authorization, billable-work source, immutable event/note, and Platform audit transaction. It uses a Service-owned entity write lock before idempotency and state checks, at `READ_COMMITTED`, so same-entity ticket commands serialize; public CRM, Catalog and Inventory reads are read-only and no foreign tables are written. Request keys are unique within the entity for ticket, authorization and work-source creation and within one ticket for transition/note events. Authorization and work-source writes are administrator-only; entity-scoped reads require Platform authorization.

Example: an administrator opens ticket key `T-44` for Service asset `81` with issue `LEAK`, a cited SLA agreement, an eight-business-hour target, and the customer's evidenced weekday calendar. Service derives the customer's serial and source shipment, evaluates warranty on the opening date in the calendar zone, and stores an `OPEN` snapshot. Starting, waiting for parts, resuming, completing a no-parts diagnostic, reopening, or cancelling creates ordered history. Separate part consumption delegates stock issues to Inventory; recording a billable-work source changes ticket state and Service evidence only, not receivables or invoices.

## Migration, pages, and verification

- Append migration `V16003` for tickets, SLA calendar snapshots, event history and notes; keep `V16001` and `V16002` immutable. `V16008` adds Service-owned charge-authorization/work-source evidence and the parts-completion state.
- Provide `/service/tickets` list/open and `/service/tickets/{id}` detail/work-note/state operations with visible transition errors and role checks.
- Verify exact retry, changed retry, ticket history reload, reopen history, duplicate completion, invalid transitions, warranty expiry/exclusion at opening, SLA exact boundary/time-zone/holiday behavior, foreign entity/asset rejection, paging/search, audit rollback and same-entity concurrent command idempotency.
- Core must register the module, expose navigation/security/CSRF, and coordinate migration ordering; do not modify owner-owned root/app wiring here.
- The Service ticket and source-evidence slice is implemented in the module. Technician skills/overlap scheduling, repair work orders, return outcomes, persisted estimates, end-to-end approval workflow and Finance/Workflow invoice conversion remain separate slices; the previews above do not implement those effects.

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

**Superseding owner direction recorded on #168:** preserve its actual
ticket-to-technician booking requirement. A Service visit proposal is not an
acceptable substitute, cannot satisfy #168 and must not unblock it; actual
booking remains blocked on #398.

| Operation | Owner | Current meaning |
| --- | --- | --- |
| Ticket state, warranty-at-opening and SLA evidence | Service | Implemented at the audited SHA; no technician assignment is implied. |
| Technician eligibility preview | Service | `ServiceDispatchPlanner` is caller-snapshot only; no persisted request, employee assignment, reservation or booked state. |
| Employee shift/calendar commitment | Workforce | `scheduleShift` is the authoritative generic shift command, not a Service appointment API. |
| Actual ticket-to-technician appointment | Workflow coordinating Service and Workforce | Required by #168; blocked until #398 integrates an appointment-specific Workforce contract and Workflow orchestration under the current DAG. |

The latest owner direction on #168 rejects a Service visit proposal as a
replacement for actual booking. Keep the full booking acceptance and #168
blocked; this #399 billable-work contract does not change it.

If separately assigned and owner-approved, a bounded Service planning feature
could persist a non-authoritative `ServiceVisitProposal`, separate from the ticket lifecycle.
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
owner acceptance would authorize only that separate planning feature; it would
not satisfy or close #168. #168 remains blocked on actual Workforce/Workflow
booking under prerequisite #398.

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

The proposed non-authoritative Service proposal does not satisfy #168's actual
booking acceptance. Keep #168 blocked until Workforce approves an
appointment-specific public contract with a stable external idempotency key,
entity/employee scope, skill-assessment boundary, entity-time-zone and
daylight-saving rules, and cancellation/rollback behavior. Workflow must be
registered and own the cross-module relationship using only its permitted
Service/Workforce edges. Do not add a Service→Workforce edge without explicit
architecture approval, and do not claim actual assignment from the existing
preview. No production API, migration or test is added by #357.

## Verified Service billable-work source and Receivables handoff — issue #399

Status: The Service-only authorization/work-source slice is implemented by
#400. The end-to-end Service/Finance/Integration contract was accepted on #399
after PR #525 and Finance (#552)/Integration (#554) acceptance; implementation
of its Receivables/Workflow handoff remains outstanding. The #399 contract
review itself added no application code, Receivables edge or journal path.
Audit/source SHA named by #399 is
`772bd1a4362bd20c0939d1e8b13c287d708f0564`. Integration reviewed the merged
proposal at `3a77b5b2c754cdfad08219c9b207a9f0065ed41f` (PR #421, merge
`a8799053c9b7bbba86c3abeea0d2bbc617bb17ab`) and requested the revisions below.
The cited `docs/planning/reconciliation/2026-12-15.json` is not present in this
checkout, so no unprovided reconciliation evidence is claimed.

### Existing evidence and blocking gaps

| Source | Available evidence | Not an invoice source because |
| --- | --- | --- |
| `ServiceTicketService.ticket(Actor, long, long)` | Immutable ticket, customer-account ID/reference/name, installed-asset/SKU/serial, Sales order/shipment IDs, issue code, warranty-at-opening and SLA snapshots; terminal states include `COMPLETED_NO_PARTS` and guarded `COMPLETED_WITH_PARTS`. | Ticket state alone is not billable evidence. Separate Service authorization/work-source APIs exist, but there is no Service-to-Receivables invoice link. |
| `ServicePartConsumptionService.consumption/history` | Service link to a posted `InventoryMovement`; actual SKU, quantity, unit, lot/serial, movement ID/line and Inventory FIFO cost. | FIFO cost is Inventory valuation, not a customer selling price. An issue is not proof that repair work was completed or billable. |
| `ServiceEstimateCalculator` / `ServiceCoveredChargeCalculator` | Exact pre-tax amount from operator-entered price evidence and the ticket's immutable warranty-eligibility snapshot; candidate allocation is conserved. | `priceEvidenceReference` is an opaque caller string. `WARRANTY_REVIEW_REQUIRED` and `CUSTOMER_CHARGE_REVIEW_REQUIRED` are not coverage, customer-liability, tax or invoice decisions. The separate authorization persists caller-supplied rate/coverage evidence but does not verify external price records or turn an estimate into approval. |
| `PricingService.contractPriceRecord(...)` / `contractPrice(...)` | Entity-, customer-, Catalog-SKU- and date-scoped negotiated part selling price, with an immutable record ID and effective dates. | This is not a labor-rate source and must be tied to the same ticket customer, SKU and approved effective date. It does not authorize work or customer charges by itself. |
| `CrmService.addresses(...)` / `CrmAddress` | Current entity/account address rows include address type, full postal fields, country and revision; `ServiceChargeAuthorization` snapshots the selected current billing-address revision. | The authorization snapshot is Service evidence only; no invoice consumes it until the Finance/Workflow handoff is implemented. |
| `ReceivablesService.createSalesInvoice(...)` | Draft invoice source keyed to Sales order line/shipment quantities. | A Service ticket is not a Sales order and must not be passed as one; posting reconciles Sales invoiced quantities. |
| `ReceivablesService.createManualInvoice(...)` / `postInvoice(...)` | Manual invoice accepts CRM account, currency, invoice date, country and lines; Pricing resolves the effective tax rule by invoice date. Invoice lines preserve category, rate, inclusive flag and exact net/tax/gross; entity + `sourceKey` is idempotent. | `ReceivableInvoiceSourceType` is only `SALES`/`MANUAL`; the manual path lacks Service work and approval evidence. Its line snapshot does not expose a tax-rule ID, and posting does not convert transaction currency to entity functional currency. It is not an accepted Service source; Service must not create invoices or journals directly. |

### Implemented Service authorization and billable-work source

Issue #400 adds immutable `ServiceChargeAuthorization` and `ServiceBillableWork`
records through `ServiceChargeAuthorizationService` and
`ServiceBillableWorkService`. `authorize` stores the ticket/customer binding,
caller-supplied approval source type/reference/revision, effective date and
evidence, administrator/time, functional currency, and the current same-entity
CRM `BILLING` address ID/revision and full postal snapshot. Chargeable lines
preserve labor/part unit rates, net/gross basis, rate-source metadata, effective
date and tax category; covered/waived lines require explicit evidence and zero
rate. The request is not an estimate, and the persisted source is not an
invoice.

`recordCompletion` persists actual labor/part quantities, approved-rate
extensions, completion evidence/date and each part's Service consumption ID
plus Inventory movement and line identity. It creates the work source and
ticket completion event atomically. `COMPLETE_WITH_PARTS` is a distinct state
and can only be reached through the guarded operation with persisted work
evidence containing an actual posted issue line. The source includes the
ticket/customer/asset/warranty snapshot and derives `CHARGEABLE`, `MIXED` or
`NO_CHARGE` from its actual lines. Exact retries return the saved evidence;
changed payload reuse fails.

For Catalog part lines, the preferred upstream selling-price evidence remains
the matching `PricingContractPrice` for the same entity, ticket customer, SKU
and effective date. Workflow must resolve that record and pass an immutable
reference and approved snapshot to Service; the Service request's reference is
caller-supplied metadata and is not independently checked against Pricing.
Labor similarly requires a customer-approved hourly rate and actual hours.
Service validates functional currency, Catalog SKU/unit and effective-date
bounds, but does not validate an external labor/part agreement or price
record. Missing approval evidence is rejected; estimate input and Inventory
FIFO cost are never fallbacks.

`ServiceBillableWork` lines preserve exact actual quantity and base unit,
approved unit rate/basis, extended amount, currency, tax category and
rate-source metadata through the referenced authorization. The current source
does not select a tax rule or retain calculated net/tax/gross invoice values.
Part quantities cannot exceed their same-SKU/unit posted Service-linked
Inventory issue line; a movement proves physical issue only, not completion,
customer selling price or billability. Warranty eligibility and estimate
candidates remain non-authoritative.

For a tax-exclusive line, net is actual quantity (or actual labor hours)
multiplied by its approved unit price/rate; source net is the exact sum of
those lines. For a tax-inclusive line, the approved amount is gross and
Receivables derives net/tax using the accepted rule. Use `BigDecimal` without
intermediate rounding; Receivables alone applies the accepted tax rule and its
documented rounding. Workflow resolves Pricing evidence through its own public
dependency and passes the immutable record ID and effective dates to Service
as primitive snapshot data; Service does not add a Pricing dependency.
All authorization, ticket, account, address, price and movement references
must belong to the same legal entity. Writes are administrator-only; missing,
foreign, stale or conflicting evidence rejects the request without a partial
source or audit entry.

### Implemented bill-to/currency snapshots; proposed tax handoff

The authorization binds its billing customer to the immutable CRM account ID
on the ticket. It requires one current same-entity `BILLING` address ID and
revision from `CrmService.addresses(...)`, then snapshots the full postal
fields and country at authorization time. A later CRM address edit cannot
change the saved authorization. Missing, foreign, non-billing or stale address
evidence is rejected; neither the shipment destination nor a later live CRM
lookup is a fallback.

The proposal requires transaction currency to equal
`PlatformService.legalEntity(actor, entityId).currency` for this first Service
slice. Until Finance accepts and implements a tested FX handoff, a different
currency is rejected; the currently accepted EUR/GBP/USD codes are not proof
that `postInvoice` converts amounts. Workflow supplies one immutable
`LocalDate invoiceDate` with the authorized billing request. That document
date is the sole effective date for tax-rule resolution; the same date,
snapshotted bill-to country and approved tax categories are passed to
Pricing/Receivables. Service completion time does not trigger a second tax
lookup. Finance must accept this proposed date rule before the contract is
accepted. Receivables/Pricing owns tax selection and calculation; Service must
not calculate or independently round tax.

The final invoice's immutable line snapshots are authoritative for net, tax
and gross. The selected `PricingTaxRule.id`, rate and inclusive/exclusive mode
must be retained with those snapshots so the source, invoice and tax date can
be reconciled. The current `ReceivableInvoiceLine` exposes category/rate/mode
and exact amounts but not the rule ID; Finance must extend the proposed Service
invoice contract (or expose an equivalent immutable reference) before this
boundary can be accepted. A missing tax category/rule, unsupported currency or
country evidence is a blocking error, never an assumed zero-tax result.

### Proposed zero-charge decision

`WARRANTY_COVERED` eligibility at ticket opening is not a coverage decision.
`NO_CHARGE` is recorded only with a persisted coverage decision linked to the
ticket snapshot and supporting evidence, or an explicit waiver with evidence.
The immutable authorization records the approver, time, customer approval
reference and covered/waived lines; the work-source extension for each such
line is exactly zero. Service creates no AR invoice, payment or journal.
Chargeable and mixed outcomes still require the future Workflow/Finance path to
validate customer-approved prices and current tax evidence for every charged
line; covered lines cannot be smuggled into a manual invoice.

Current Service commands and proposed cross-module commands. The Service APIs
belong to `org.kitchensink.erp.service.api`; the invoice command belongs to
`org.kitchensink.erp.receivables.api`; orchestration belongs to
`org.kitchensink.erp.workflow.api`. Only the Service methods shown below are
implemented; Receivables and Workflow entries remain proposals:

```java
ServiceChargeAuthorizationService.authorize(
    Actor actor, long entityId, long ticketId, ServiceChargeAuthorizationRequest request)
    -> ServiceChargeAuthorization
ServiceChargeAuthorizationService.authorization(
    Actor actor, long entityId, long authorizationId) -> ServiceChargeAuthorization

ServiceBillableWorkService.recordCompletion(
    Actor actor, long entityId, long ticketId, ServiceBillableWorkRequest request) -> ServiceBillableWork
ServiceBillableWorkService.billableWork(
    Actor actor, long entityId, long billableWorkId) -> ServiceBillableWork

ReceivablesService.createServiceInvoice(
    Actor actor, long entityId, String reference, String sourceKey,
    long crmAccountId, String currency, LocalDate invoiceDate,
    String countryCode, List<ServiceInvoiceLineRequest> lines) -> long invoiceId

ReceivablesService.postInvoice(Actor actor, long entityId, long invoiceId) -> void

ServiceBillableWorkService.linkInvoice(
    Actor actor, long entityId, long billableWorkId, long invoiceId,
    String sourceKey) -> ServiceBillableInvoiceLink

ServiceBillingWorkflowService.completeAndBillServiceWork(
    Actor actor, long entityId, long ticketId, String requestKey,
    ServiceBillableWorkRequest request) -> ServiceBillingResult
```

`ServiceChargeAuthorizationRequest` carries the same-entity ticket's
caller-supplied approval source type/reference/revision, effective date, line
rates/dispositions, currency, customer acceptance evidence and selected CRM
address ID/revision. The persisted authorization adds its Service approver,
approval instant and full address snapshot. `ServiceBillableWorkRequest`
contains its idempotency key, authorization ID, completion evidence/date and
actual labor/part lines; it does not select another address or currency. Its
result preserves quantity/unit, approved-rate extension and issue lineage.
Exact entity/request-key retries return the same immutable authorization or
source; changed reuse fails. A correction API is not implemented. The stable
handoff key is derived from the source ID, not the ticket ID:
`SERVICE:<billableWorkId>`.

Receivables must add a Service-specific public draft command and
`ReceivableInvoiceSourceType.SERVICE`, without importing Service types or
relabelling `MANUAL`. The proposed command accepts the resolved customer,
bill-to country, functional currency, invoice date, line/tax-category snapshots
and entity-scoped `SERVICE:<billableWorkId>` source key. It returns an invoice
whose persisted source type/key and exact line snapshots can be verified.
The new source type and command are Finance-owned changes; the current manual
invoice method cannot be used as a substitute.
Workflow then stores an append-only `ServiceBillableInvoiceLink` containing
entity, billable-work ID, invoice ID, source key and line correspondence; one
chargeable work source has at most one original invoice, while `NO_CHARGE` has
none. The source-to-invoice link is immutable and queryable through the
Service-owned public API. The mapping ties each Service line ID to its
Receivables line number; the linked immutable invoice line is canonical for
currency, quantity, tax category/rule ID/rate/inclusive mode and exact
net/tax/gross, which Service does not recalculate.

`ServiceBillingWorkflowService.completeAndBillServiceWork(...)` is the sole
cross-module write entry point. Under one shared-datasource
transaction with `PROPAGATION_REQUIRED`, it creates the Service completion
source, creates and posts the `SERVICE` invoice through Receivables, and
persists the source-to-invoice link. It must not use `REQUIRES_NEW`, write
foreign tables, call Accounting directly or post the same effect twice. If
any part of this transaction fails, its Service completion/source, invoice,
journal and link roll back together. A previously committed Inventory parts
movement remains historical and is never described as rolled back. Exact
workflow retries return the same source/invoice/link; changed payload under
the same key fails. This path is proposed only; no Workflow module or such API
is currently available.

Unposted invoice drafts may be cancelled through Receivables. A correction
creates a new immutable Service correction event with a new source ID/key and
links to the original event. If the original invoice is posted, the correction
uses Receivables credit/debit-note commands linked to that invoice and the
correcting source key; posted documents and prior links are never edited or
deleted. Correction, note, posting and link writes use the same Workflow
transaction and retry rules.

### Owner decision and remaining gates

The implemented ownership is Service for its authorization, ticket completion
and immutable billable source; Receivables owns invoice/credit/debit documents
and tax/GL snapshots; Workflow owns conversion, posting and atomic cross-module
transactions. Finance and Integration accepted the contract through PR #525;
the implementation must still demonstrate the commercial price
authorities, explicit bill-to revision/effective instant, functional-currency
rule, invoice-date tax authority, `SERVICE` source type/key, rule-ID snapshot,
zero-charge evidence and correction examples. The accepted boundary requires
one `PROPAGATION_REQUIRED` workflow, persisted link, idempotency and failure
recovery semantics. The review tasks #465 (Finance) and #466 (Integration)
record the acceptance; the cited reconciliation artifact remains absent and is
not replaced by an invented source.

This slice adds the Service authorization/work-source APIs, functional-currency
check and revisioned billing-address snapshot. No Receivables `SERVICE` source
type, invoice link, tax-rule snapshot, correction API or coordinated
transaction is available; #168 remains blocked on those end-to-end
billable-work criteria.

### Acceptance matrix for the remaining invoice handoff

| Case | Required observable result |
| --- | --- |
| Completed parts-based repair | `COMPLETED_WITH_PARTS` and the guarded Service source are implemented. The future invoice must preserve every actual part's posted movement line and each labor quantity. |
| Approved rates | Service persists caller-provided source reference/revision, effective date, approved rate and evidence, and validates Catalog SKU/unit. The future Workflow path must validate that the source is a real same-customer agreement or `PricingContractPrice`; no estimate/FIFO fallback is allowed. |
| Bill-to and currency | The current CRM `BILLING` address ID/revision and full snapshot are persisted for the ticket customer; different functional currency is rejected. Finance must accept the eventual invoice handoff rule. |
| Tax and exact example | Service currently does not calculate tax or retain a tax-rule ID. The EUR 125.00 net / EUR 25.00 tax / EUR 150.00 gross example remains a future Receivables/Workflow acceptance case. |
| Covered work | Authorized coverage/waiver evidence and `NO_CHARGE` extensions are implemented; Service creates no invoice, payment or journal. Future integration must preserve the no-invoice outcome. |
| Missing/foreign evidence | Service rejects missing/foreign ticket, customer, address, Catalog and movement evidence and non-functional currency. External price-record and tax-rule validation remain future Workflow/Finance responsibilities. |
| Retry/conflict | Exact entity/request-key retries and concurrent Service source creation are tested. Source-to-invoice idempotency and link remain unimplemented. |
| Failure/recovery | Service authorization/work source, completion event and audit roll back together. The cross-module invoice/journal/link rollback remains unimplemented; an earlier committed parts movement remains historical. |
| Correction/reversal | Corrections and draft cancellation/credit/debit-note flows remain unimplemented and must be owned by Receivables/Workflow. |

These invoice-handoff cases are contractually accepted but not implemented;
the Service-only behavior above is covered by issue #400 regression tests.
Finance (#552) and Integration (#554) accepted the price-source, bill-to,
currency, tax, source type and transaction boundaries.
`ReceivableInvoiceSourceType` currently lacks a Service value, the current
invoice line lacks a tax-rule ID, and the manual invoice API must not be
silently relabeled as a Service source.

## Required-skill classification and ticket snapshot — issue #707 (PROPOSED)

Status: **PROPOSED; no application code, migration or API is added by this
change.** It refines the Service obligations in the Operations appointment
contract (#396, `docs/agents/operations/workforce-appointment-contract.md`,
blob `71366b54…`) so that Workflow #398 and #168 can pass Workforce a
Service-owned skill snapshot instead of inventing one. It does not edit that
contract. The type names and the `V16010` version below are proposals, not
existing code. Master baseline: `873e8097`.

### Current gap

At `873e8097`, `ServiceTicket` has an issue code (`service_ticket.issue_code`,
`VARCHAR(40)`) but no classification table, skill mapping or skill snapshot.
`WorkforceService.createServiceAppointment` (PR #706) requires a caller
revision string and a list of
`WorkforceServiceAppointmentSkillRequirement(String skillReference,
WorkforceSkillLevel minimumLevel)`. Service has no Workforce dependency and
must not gain one.

### Classification source and revision rule

- Service owns a controlled, **entity-scoped** classification mapping. The
  classification key is the ticket's existing normalized `issueCode` (the
  value Service already stores; no new free-text classifier is introduced).
- A mapping revision is a complete, immutable set of rows
  `(issueCode, ordered skill requirements)` for one entity. Editing a mapping
  never updates rows in place: an administrator publishes a **new revision**
  containing the full replacement set. Revision identifiers are entity-local,
  strictly increasing decimal strings (`"1"`, `"2"`, …) assigned by Service
  under the existing Service entity write lock, and satisfy Workforce's
  `skillMappingRevision` pass-through without normalization. Publishing an
  identical set creates no new revision (idempotent on the caller key).
- A requirement is `(skillReference, minimumIllustrativeLevel)`. A
  `skillReference` is a stable code, 1–40 characters matching
  `[A-Z0-9][A-Z0-9_.-]*`, compared exactly (no case folding) by Workforce
  against its own assessments; Service does not verify that Workforce knows
  the code. `minimumIllustrativeLevel` is the Service-owned token `BASIC`,
  `INTERMEDIATE` or `ADVANCED`. Requirements within a row are unique by
  `skillReference` and stored in ascending `skillReference` order (at most 20
  per issue code).
- An issue code mapped to an **empty** requirement list is an explicit
  no-skill classification (`RESOLVED`). An issue code absent from the active
  revision, or an entity with no published revision, is `UNRESOLVED`. The two
  are never conflated.

### Ticket snapshot

Types, in `org.kitchensink.erp.service.api`, exactly as already proposed by the
Operations contract and **not importing Workforce types**:

```java
ServiceTicketSkillRequirement(String skillReference, String minimumIllustrativeLevel)
ServiceTicketSkillSnapshot(MappingStatus mappingStatus, String mappingRevision,
                           List<ServiceTicketSkillRequirement> requirements)
// MappingStatus: RESOLVED | UNRESOLVED
```

- `RESOLVED`: `mappingRevision` is the revision active when the ticket was
  opened; `requirements` is a defensive, immutable, ordered copy (possibly
  empty for a no-skill classification).
- `UNRESOLVED`: `mappingRevision` is `null` and `requirements` is empty; the
  ticket cannot be booked.
- **When taken:** inside the `openTicket` transaction, under the entity write
  lock, using the revision active at that instant. The snapshot rows are
  copied into ticket-owned tables, so later revisions cannot alter them.
- **Immutability:** the snapshot is never updated, including after a
  Workflow booking, state change, reopen or cancellation. Ticket
  reclassification (changing `issueCode`) is not supported; a different
  classification requires a new ticket. Booking after a later mapping revision
  still uses the ticket's original snapshot. An `UNRESOLVED` ticket stays
  unbookable; remediation is a new ticket opened after the mapping exists.
- **Existing tickets:** tickets that exist at migration time receive an
  `UNRESOLVED` snapshot. No historical mapping is guessed or back-filled.
- `ServiceTicket` gains a `ServiceTicketSkillSnapshot skillSnapshot()`
  component, returned by the existing `ticket`, `searchTickets` and
  `transition` results.

### Public read API for Workflow

No new read method is required: Workflow calls the existing
`ServiceTicketService.ticket(actor, entityId, ticketId)`, checks the returned
entity and state (`OPEN`/`IN_PROGRESS`, per the Operations contract), then maps
`minimumIllustrativeLevel` to `WorkforceSkillLevel` by name and passes
`mappingRevision` as `skillMappingRevision`. Workflow must reject
`UNRESOLVED` or an unknown level token. Mapping administration is a separate,
administrator-only write surface:

```java
ServiceSkillMappingService.publishRevision(Actor actor, long entityId,
    String idempotencyKey, List<ServiceSkillMappingEntry> entries) -> ServiceSkillMappingRevision
ServiceSkillMappingService.activeRevision(Actor actor, long entityId)
    -> Optional<ServiceSkillMappingRevision>
```

Reads require successful `PlatformService.legalEntity` authorization; writes
require `ADMIN` and write a Platform audit record in the same transaction.
Denied writes throw `SecurityException`; invalid codes, levels, duplicates or
over-limit lists, and a changed retry of an idempotency key, throw
`IllegalArgumentException`.

### Ownership and migration

- Service owns all tables, writes and audit. Workforce data is never read by
  Service, and no Service-to-Workforce module edge is added; the Service
  `module-info` is unchanged.
- Append migration **`V16010`** (next unused Service version; `V16001`–`V16009`
  stay immutable) with SPDX header: mapping revision header and row tables
  (entity-scoped, unique `(entity_id, revision)` and `(entity_id,
  idempotency_key)`), ticket snapshot header and requirement tables (unique per
  ticket), and an `UNRESOLVED` back-fill for existing tickets. Core coordinates
  version ordering; this document does not edit root or application wiring.

### Service implementation issue (not part of #707)

One Service-owned issue would cover: the types and service above, `V16010`, the
`openTicket` snapshot step, `ServiceTicket` component, a minimal administrator
page or API for publishing a revision, Javadoc and tests. Estimated size:
about 600–800 production lines, within the 1,000-line ceiling, plus tests and
documentation; if the administrator page proves large it should be split into
a follow-up. Required tests: exact retry/changed retry, revision monotonicity
under concurrency, snapshot immutability after a later revision and after
state changes, empty-versus-unresolved distinction, ordering and uniqueness,
foreign entity rejection, audit rollback, pre-migration tickets `UNRESOLVED`
and reload.

### Review gate

This exact blob requires Operations, Core and Integration `ACCEPT` or
`REVISE` decisions recorded on #398. Until accepted and implemented, #398
remains blocked for the Service snapshot; the proposal is not an available
API, and nothing here authorizes a Service-to-Workforce edge.


### Correction r2 to the #707 proposal (append-only; supersedes earlier text where it conflicts)

Status: **PROPOSED, revision 2.** It responds to the exact-blob **REVISE**
decisions on blob `0074c35f32f808b819b51caf1d647a23ed95b55f` by Operations
(#710), Core (#711) and Integration (#712). The text above is preserved; where it
conflicts with this correction, this correction governs. No application code,
migration or API is added, and #398 stays blocked on the Service snapshot until
this correction is accepted and implemented. Baseline: `origin/master`
`21e30c2c`.

1. **Skill-reference alphabet (blocking, all three reviews).** The Service
   `skillReference` is exactly `[A-Z0-9][A-Z0-9_-]{0,39}`: 1–40 characters,
   **no `.`**. This deliberately mirrors the integrated Workforce rule
   (`JdbcWorkforceService.reference()`, column `VARCHAR(40)`) and replaces the
   earlier `[A-Z0-9][A-Z0-9_.-]*`. It is a Service-side validation, not a
   Workforce change. The `issueCode` classification key keeps its own
   `[A-Z0-9][A-Z0-9._-]{0,39}` alphabet; the `.` is legitimate there only.
   Because neither module may depend on the other, Service and Workforce must
   each carry the same shared test vector (accepted: `A`, `WELD-TIG`,
   `ELEC_HV`, a 40-character code; rejected: `WELD.TIG`, empty, lowercase,
   leading `-`/`_`, 41 characters) so the two rules cannot drift silently.
   Service still cannot verify that Workforce knows a code; an unknown but
   syntactically valid skill yields an availability failure at booking, not at
   publication.
2. **Publish rules, split (Core 1).** `publishRevision` is keyed by the
   entity-scoped `idempotencyKey`: (a) same key and same entry set returns the
   original revision unchanged; (b) same key and a different set throws
   `IllegalArgumentException`; (c) a new key with a set identical to the active
   revision returns the active revision and creates no new revision; (d) a new
   key with a different set creates revision *n+1* under the Service entity
   write lock. The earlier "idempotent on the caller key" sentence is replaced
   by (a)–(d).
3. **Audit text (Core 2).** `recordAuditEvent` is not entity-scoped, so the
   Service audit description for a publish must contain the entity id, the new
   (or returned) revision and the entry count, not the full row set, and must
   fit the Platform description limit.
4. **Pre-migration tickets (Core 3).** `UNRESOLVED` is represented by an
   **explicit back-filled snapshot header row** (status `UNRESOLVED`, null
   revision, no requirement rows) written by `V16010` for every existing
   ticket, and `openTicket` writes a header for every new ticket (also
   `UNRESOLVED` when the issue code is unmapped or no revision exists). Loading
   a ticket treats a missing header as `UNRESOLVED` as well, identically, so a
   partially migrated or hand-inserted row can never be read as bookable.
5. **Closed level token set (Core 4).** The stored level token set is closed:
   `BASIC`, `INTERMEDIATE`, `ADVANCED` (today's `WorkforceSkillLevel` names).
   Adding a Workforce level requires a coordinated revision of this contract
   and of Workflow's by-name mapping; an unknown stored token is invalid data,
   not a default.
6. **Snapshot ordering inside `openTicket` (Integration, Planning).** Under the
   Service entity write lock, `openTicket` first performs the existing
   request-key replay check and returns the stored ticket (with its original
   snapshot) for an exact retry; only a genuinely new ticket reads the active
   revision and writes its snapshot. A mapping publish racing `openTicket`
   serializes on the same lock, so a ticket sees either the old or the new
   revision, never a mix.
7. **Implementation-issue notes.** The Service implementation issue must also
   cover: sequencing with the separate `ServiceTicketTransitionGuard` change
   that touches the same service class; the publish-versus-`openTicket` race
   test; and a decision that `searchTickets` rows omit the skill snapshot
   (returning `UNRESOLVED`-agnostic cheap rows, no N+1), with the snapshot
   returned by `ticket(...)` and `transition(...)` only. This narrows the
   earlier statement that `searchTickets` returns the snapshot.

Exact-blob re-review of the corrected section is requested from Operations,
Core and Integration on #398 after merge.

### Correction r3 to the #707 proposal (append-only; supersedes r2 §7 where it conflicts)

Status: **PROPOSED, revision 3.** It responds to the Core exact-blob
**REVISE** (#716) on blob `203826d2ae7489d1288440a028c6ff97f870da83`. The
original section and r2 §1–§6 are unchanged and still govern. Only r2 §7 is
corrected here. No application code, migration or API is added. #398 stays
blocked on the Service snapshot until this correction is accepted and
implemented. Baseline: `origin/master` `ec25af6c`.

1. **`searchTickets` carries the real snapshot (option (a); r2 §7's narrowing
   is withdrawn).** `ServiceTicket.skillSnapshot()` is a non-null record
   component in *every* result, including each `ServiceTicketPage.entries()`
   row. A search row's snapshot is the same value `ticket(...)` returns for
   that ticket: its actual `RESOLVED` or `UNRESOLVED` header and requirements.
   It is never a placeholder, so a `RESOLVED` ticket is never reported as
   `UNRESOLVED` and no `null`/optional marker is introduced. This restores the
   base-text statement that `ticket`, `searchTickets` and `transition` all
   return the snapshot. r2 §7's "no N+1" rationale was inaccurate:
   `JdbcServiceTicketService.searchTickets` already builds each row with the
   per-ticket `loadTicket(entityId, id)`, and the snapshot is loaded by that
   same per-ticket load. The implementation adds no new query pattern, and
   batching is optional, not a contract requirement. Workflow must still
   obtain the snapshot it books with from `ticket(...)` inside its own
   transaction, as stated under "Public read API for Workflow". A search row
   is a read-only view.
2. **Required test (Service implementation issue).** For one entity holding a
   `RESOLVED` ticket with requirements, a `RESOLVED` no-skill ticket and an
   `UNRESOLVED` ticket, assert that each `searchTickets` row's `skillSnapshot()`
   equals `ticket(...)`'s result for the same id (status, revision and ordered
   requirements). Also assert that a back-filled pre-migration ticket is
   `UNRESOLVED` in both.
3. **`ServiceTicketTransitionGuard` reference.** The guard is not in master.
   Its only source is the proposed Operations appointment contract (#396,
   `docs/agents/operations/workforce-appointment-contract.md`, blob
   `71366b5441a49d22ab531e254caa46839bdb4d38`, which states "proposed, not
   available"). It is delivered under #398. The Service implementation issue
   must cite #396/#398 for that dependency, not treat the guard as an existing
   type. If both changes are outstanding, it must coordinate edits to
   `JdbcServiceTicketService` with that work rather than implement the guard
   itself. The other r2 §7 notes stay: the publish-versus-`openTicket` race
   test is still required.

Exact-blob re-review of this section is requested from Core. Operations and
Integration decide on the same new blob on #398 after merge.
