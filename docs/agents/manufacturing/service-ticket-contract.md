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

Status: **PROPOSED** for Service, Finance and Integration acceptance. This
contract review adds no application code, API, migration, Receivables edge or
journal path. Audit/source SHA named by #399 is
`772bd1a4362bd20c0939d1e8b13c287d708f0564`. Integration reviewed the merged
proposal at `3a77b5b2c754cdfad08219c9b207a9f0065ed41f` (PR #421, merge
`a8799053c9b7bbba86c3abeea0d2bbc617bb17ab`) and requested the revisions below.
The cited `docs/planning/reconciliation/2026-12-15.json` is not present in this
checkout, so no unprovided reconciliation evidence is claimed.

### Existing evidence and blocking gaps

| Source | Available evidence | Not an invoice source because |
| --- | --- | --- |
| `ServiceTicketService.ticket(Actor, long, long)` | Immutable ticket, customer-account ID/reference/name, installed-asset/SKU/serial, Sales order/shipment IDs, issue code, warranty-at-opening and SLA snapshots. | Current terminal completion is `COMPLETED_NO_PARTS`; there is no completed-with-parts outcome, actual labor record, customer approval, charge decision or billable-work ID. |
| `ServicePartConsumptionService.consumption/history` | Service link to a posted `InventoryMovement`; actual SKU, quantity, unit, lot/serial, movement ID/line and Inventory FIFO cost. | FIFO cost is Inventory valuation, not a customer selling price. An issue is not proof that repair work was completed or billable. |
| `ServiceEstimateCalculator` / `ServiceCoveredChargeCalculator` | Exact pre-tax amount from operator-entered price evidence and the ticket's immutable warranty-eligibility snapshot; candidate allocation is conserved. | `priceEvidenceReference` is an opaque caller string. `WARRANTY_REVIEW_REQUIRED` and `CUSTOMER_CHARGE_REVIEW_REQUIRED` are not coverage, customer-liability, tax or invoice decisions. No rate source is validated and no quote/approval is persisted. |
| `PricingService.contractPriceRecord(...)` / `contractPrice(...)` | Entity-, customer-, Catalog-SKU- and date-scoped negotiated part selling price, with an immutable record ID and effective dates. | This is not a labor-rate source and must be tied to the same ticket customer, SKU and approved effective date. It does not authorize work or customer charges by itself. |
| `CrmService.addresses(...)` / `CrmAddress` | Current entity/account address rows include address type, full postal fields, country and revision. | `ServiceTicket` snapshots customer identity but no billing address; a live CRM read alone is not an immutable invoice bill-to snapshot. |
| `ReceivablesService.createSalesInvoice(...)` | Draft invoice source keyed to Sales order line/shipment quantities. | A Service ticket is not a Sales order and must not be passed as one; posting reconciles Sales invoiced quantities. |
| `ReceivablesService.createManualInvoice(...)` / `postInvoice(...)` | Manual invoice accepts CRM account, currency, invoice date, country and lines; Pricing resolves the effective tax rule by invoice date. Invoice lines preserve category, rate, inclusive flag and exact net/tax/gross; entity + `sourceKey` is idempotent. | `ReceivableInvoiceSourceType` is only `SALES`/`MANUAL`; the manual path lacks Service work and approval evidence. Its line snapshot does not expose a tax-rule ID, and posting does not convert transaction currency to entity functional currency. It is not an accepted Service source; Service must not create invoices or journals directly. |

### Proposed Service authorization and billable source

The proposal is an immutable
`org.kitchensink.erp.service.api.ServiceBillableWork`, created only from a
verified terminal work-completion command and a separately recorded,
entity-scoped `ServiceChargeAuthorization`. The authorization is the commercial
approval, not an estimate: it binds the ticket's snapshotted customer to an
immutable customer-approved agreement/work-authorization reference and
revision, the exact approved labor/part rates and currency, customer acceptance
evidence, the approving Service actor and approval instant. A free-text
`priceEvidenceReference`, caller-entered estimate amount or Inventory cost is
not sufficient evidence. The completed source also records the completion
outcome/time, actual labor quantities, and each actual consumed part's
`ServicePartConsumption` ID plus Inventory movement and line identity. It
retains the ticket's customer, asset, serial and warranty snapshots; later
source changes are represented by a new linked event, never by editing this
record.

For Catalog part lines, the proposed preferred selling-price evidence is the
matching `PricingContractPrice` record for the same entity, ticket customer,
SKU and approved effective date. If an explicit customer-approved work
authorization supplies a different part price, its immutable ID/revision and
approval must be captured instead; the estimate and Inventory FIFO cost are
never fallbacks. Labor requires an approved per-hour rate on the cited
customer agreement/work authorization, plus actual recorded hours. The current
Service agreement evidence is SLA-only and there is no persisted commercial
rate/authorization API. That new evidence contract is a prerequisite to
chargeable implementation; until it is available and accepted, missing or
unverifiable labor/part authorization rejects the billable source rather than
creating a provisional invoice.

`ServiceBillableWork` lines preserve exact actual quantity and base unit,
approved unit price/rate basis, currency, tax category and rate-source
type/ID/revision. Final net/tax/gross values and the selected tax-rule snapshot
are retained by the linked invoice line. Part quantities must reconcile to
posted Service-linked Inventory issue lines; a movement proves physical issue
only, not completion, customer selling price or billability. A parts-based
terminal outcome must be separate from the current `COMPLETE_NO_PARTS`; current
ticket status, estimate and covered-charge candidate remain non-authoritative.
The source is not created until the work completion and its authorization
evidence are both valid.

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

### Proposed bill-to, currency and tax snapshots

Workflow must bind the invoice customer to the immutable CRM account ID on the
ticket. The customer authorization names one same-entity `BILLING` address ID
and revision from `CrmService.addresses(...)`; the source snapshots that
revision's full postal fields and country at the authorization instant. A
later CRM address edit cannot change the approved work or invoice. Missing,
foreign, non-billing or unapproved address evidence is rejected; neither the
shipment destination nor a later live CRM lookup is a fallback.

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
`NO_CHARGE` is recorded only with a persisted, authorized coverage decision
linked to the ticket snapshot and supporting evidence, or an explicit
authorized waiver with reason and evidence. The immutable decision records the
approver, time, customer authorization reference and covered/waived lines. It
has exactly zero customer net, tax and gross and creates no AR invoice,
payment or journal. Chargeable and mixed outcomes require customer-approved
prices and current tax evidence for every charged line; covered lines cannot
be smuggled into a manual invoice.

Proposed future public commands (not available). Service APIs belong to
`org.kitchensink.erp.service.api`; the invoice command belongs to
`org.kitchensink.erp.receivables.api`; orchestration belongs to
`org.kitchensink.erp.workflow.api`. These are contracts only, not current
classes:

```java
ServiceChargeAuthorizationService.authorize(
    Actor actor, long entityId, long ticketId, String requestKey,
    ServiceChargeAuthorizationRequest request) -> ServiceChargeAuthorization

ServiceBillableWorkService.recordCompletion(
    Actor actor, long entityId, long ticketId, String requestKey,
    ServiceBillableWorkRequest request) -> ServiceBillableWork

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

`ServiceChargeAuthorizationRequest` identifies the same-entity ticket and
customer-approved price/coverage source type, immutable source ID/revision,
effective date, exact line rates/currency and customer acceptance evidence.
The persisted authorization adds its Service approver and approval instant.
`ServiceBillableWorkRequest` includes the validated completion evidence,
authorization ID, actual labor and consumed-part lines, selected bill-to
address revision, approved currency, invoice date and tax categories. The
invoice line DTO carries a stable Service line reference, description,
quantity/unit, approved unit price and tax category; it contains no Service
implementation type. Exact entity/request-key retries return the same
immutable authorization/source; changed reuse fails. A correction appends a
new source event referring to the prior billable-work ID and reason. The
invoice key is derived from the immutable source ID, not ticket ID or caller
request key: `SERVICE:<billableWorkId>`.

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

The proposed ownership is Service for verified completion, approval evidence
and the immutable billable source; Receivables for invoice/credit/debit
documents and tax/GL snapshots; and Workflow for conversion, posting and
atomic cross-module transactions. Finance must accept the commercial price
authorities, explicit bill-to revision/effective instant, functional-currency
rule, invoice-date tax authority, `SERVICE` source type/key, rule-ID snapshot,
zero-charge evidence and correction examples. Integration must accept the
single `PROPAGATION_REQUIRED` boundary, persisted link, idempotency and failure
recovery semantics. The review tasks #465 (Finance) and #466 (Integration)
record those owner decisions; this proposal remains **PROPOSED** until both
accept the revised contract. The cited reconciliation artifact remains absent
and is not replaced by an invented source.

No source type, API, service rate schedule, address snapshot, transaction or
tax behavior is marked AVAILABLE. Until the proposed contract is accepted and
implemented, #168 remains blocked on the billable-work criterion.

### Acceptance matrix for the proposed source (future implementation)

| Case | Required observable result |
| --- | --- |
| Completed parts-based repair | A new parts-based completion outcome is required; the current `COMPLETE_NO_PARTS` is not reused. Every billed part line matches an actual posted Service-linked Inventory movement line and every labor line records actual hours. |
| Approved rates | Each line cites a durable customer-approved agreement/work authorization ID, revision, effective date and approval evidence; Catalog part rates may cite the matching same-entity/customer/SKU `PricingContractPrice`. Missing rate authority cannot fall back to estimate input or FIFO cost. |
| Bill-to and currency | The selected CRM `BILLING` address ID/revision and full snapshot are tied to the ticket's customer at the authorization instant. A foreign/missing address fails. Invoice currency must equal the entity functional currency until an accepted FX path exists. |
| Tax and exact example | For 1.25 labor hours × EUR 80.00 and 2 EA × EUR 12.50, net is EUR 125.00. Under an illustrative 20% exclusive rule effective on the recorded invoice date, tax is EUR 25.00 and gross is EUR 150.00. The source key is `SERVICE:<billableWorkId>`; the linked invoice's category, rule ID, rate, inclusive mode and amounts match exactly. This is an illustrative proposed case, not an implemented result. |
| Covered work | Eligibility alone is insufficient. An authorized coverage decision or waiver and evidence are required; fully covered work persists `NO_CHARGE` with zero net/tax/gross and no Receivables invoice, payment or journal. |
| Missing/foreign evidence | Missing ticket/customer/address, mismatched entity, absent completion, movement, rate/coverage approval, tax rule or unsupported currency is rejected without a billable source or invoice; Viewer cannot create/approve it. |
| Retry/conflict | Exact entity/request-key replay returns the same immutable source and source-to-invoice link without another invoice; changed ticket, amount, evidence, address revision or line conflicts. Concurrent exact calls produce one source/invoice. |
| Failure/recovery | Failure during Workflow completion, invoice creation/posting or link persistence rolls back the transaction's Service source, invoice, journal and link; an earlier committed parts movement remains. Exact retry after recovery posts once. |
| Correction/reversal | A correction uses a new immutable work-source ID/key. Draft invoice cancellation and posted credit/debit notes use Receivables; the original posted invoice and links are never edited. Duplicate correction/reversal keys have no second financial effect. |

These are proposed acceptance cases, not executable claims for #399. Finance
and Integration must accept the price-source, bill-to, currency, tax, source
type and transaction boundaries. `ReceivableInvoiceSourceType` currently lacks
a Service value, the current invoice line lacks a tax-rule ID, and the manual
invoice API must not be silently relabeled as a Service source.