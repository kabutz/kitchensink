<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workforce service-appointment contract proposal

AI-generated educational example. Not production software.

**Status: PROPOSED — no appointment API or Workflow orchestration is available.**
This revision is based on current integrated `origin/master`
`d92763d7e98984f38ae4ea18319c0a3adfdfd70b`. Core #501 accepted only its stated
timezone/shift interpretation and Workflow composition. Integration #502
recorded `REVISE` on proposal source
`3a77b5b2c754cdfad08219c9b207a9f0065ed41f`; this revision addresses its
findings on Service-owned skill evidence, ticket eligibility, one-active-
appointment policy, idempotency, durable relationship, atomic rollback/recovery,
and ticket transitions. It also incorporates the availability corrections
requested by Manufacturing in #568 and the separate parts-completion guard,
typed conflict, and rollback requirements from PR #618, correcting the findings
on PR #603's proposal blob `351ee80076f179f6a0c1b8f43234b06ec04967c5`.
Earlier decisions apply only to their stated boundaries and reviewed revisions;
obtain explicit Operations, Core, Integration, and Service/Manufacturing
`ACCEPT` or `REVISE` decisions on this exact revision before treating it as
available or unblocking dependent work.

## Ownership and current source boundary

- **Service** owns ticket state/SLA and the controlled classification that
  determines required skills. It must snapshot the classification revision,
  skill references, and minimum illustrative levels on the ticket. Service
  does not depend on Workforce or read Workforce tables.
- **Workforce** owns the persistent employee appointment, employee/skill
  assessment and availability checks, appointment lifecycle, and its audit.
  The ticket identifier stored by Workforce is an opaque same-entity source
  reference; Workforce neither reads Service data nor claims to validate a
  ticket.
- **Workflow** is the sole cross-module coordinator. It validates the ticket
  through the public Service API, passes the immutable Service skill snapshot
  to the public Workforce API, and owns the durable ticket-to-appointment
  relationship and its history. No Service-to-Workforce edge, foreign-table
  access, or direct writes to Service/Workforce tables are permitted.

The earlier source baseline `4d389963fa7057126ac525de37c9bb259b250e2f` is
historical. At current integrated baseline
`d92763d7e98984f38ae4ea18319c0a3adfdfd70b`, `ServiceTicket` still has no
required-skill snapshot and its states are `OPEN`, `IN_PROGRESS`,
`WAITING_FOR_PARTS`, `COMPLETED_NO_PARTS`, `COMPLETED_WITH_PARTS`, and
`CANCELLED`. `ServiceTicketService.ticket(Actor, long, long)` provides the
entity-scoped read; the ticket has no appointment eligibility or skill mapping.
`ServiceTicketService.transition` is public, and
`/service/tickets/{ticketId}/transition` calls it directly. The separate public
`ServiceTicketService.completeWithParts` method transitions to
`COMPLETED_WITH_PARTS`; generic `transition` rejects `COMPLETE_WITH_PARTS`
because it requires a persisted billable-work source.
`JdbcServiceBillingEvidenceService.recordCompletion` inserts billable-work
evidence and lines before calling `completeWithParts` for work with parts, then
records Platform audit in the same Service transaction. The current Service
implementation has no appointment guard. `ServiceTicketController.transition`
currently catches `IllegalArgumentException` and `SecurityException` and shows
them as a flash error; no billable-work MVC route exists. `WorkforceService`
exposes generic shifts and fictional skill-assessment history, but no
appointment command. `WorkforceShift` stores zone-less `LocalDateTime` bounds;
`scheduleShift` is not a customer booking. The assessment records are explicitly
fictional and not verified credentials. There is no `erp-workflow` module or
appointment relationship API. These contracts therefore remain proposed and
must not be presented as implemented.

## Service-owned skill evidence and ticket eligibility

Service must derive required skills from a controlled, Service-owned mapping
for the ticket's normalized classification. At ticket creation, it stores an
immutable `org.kitchensink.erp.service.api.ServiceTicketSkillSnapshot`
containing a mapping status, mapping revision, and stable ordered list of
`org.kitchensink.erp.service.api.ServiceTicketSkillRequirement` values. Each
requirement has the proposed shape
`ServiceTicketSkillRequirement(String skillReference, String minimumIllustrativeLevel)`.
The snapshot shape is
`ServiceTicketSkillSnapshot(MappingStatus mappingStatus, String mappingRevision, List<ServiceTicketSkillRequirement> requirements)`,
where `MappingStatus` is `RESOLVED` or `UNRESOLVED`.
The level is a Service-owned token (`BASIC`, `INTERMEDIATE`, or `ADVANCED`),
not a Workforce type; Workflow maps it to the corresponding Workforce level.
`mappingStatus=RESOLVED` requires a revision and may have an empty list only for
an explicitly mapped no-skill classification. `mappingStatus=UNRESOLVED` has no
revision and cannot be booked.
An absent or unknown mapping is not an empty requirement and fails booking
closed. Later mapping edits do not change an existing ticket snapshot.
`ServiceTicket` returns this immutable snapshot through its public API; these
Service-owned types must not import Workforce types.

Workflow may create an appointment only after it reads the ticket through
`ServiceTicketService.ticket(actor, entityId, ticketId)`, confirms the returned
entity is the requested entity, and confirms state `OPEN` or `IN_PROGRESS`.
It passes the ticket's immutable skill snapshot; callers and UI forms cannot
submit or override required skills. `WAITING_FOR_PARTS`, `COMPLETED_NO_PARTS`,
`COMPLETED_WITH_PARTS`, `CANCELLED`, missing tickets, foreign tickets, or
tickets without a resolved skill snapshot are rejected. This proposal does not
add the currently missing Service skill mapping or API.

Workforce compares each required reference exactly against its own employee
assessment history. For each skill it uses the latest assessment with
`assessedOn` not later than the appointment's entity-local start date; the
proficiency must meet or exceed the required illustrative level, and a
non-null `validUntil` must be on or after the appointment's entity-local end
date (inclusive). A null `validUntil` means the fictional record has no
recorded expiry; it is not external verification. Missing, stale, lower-level,
or mismatched assessments make the employee ineligible. These assessments
must never be described as professional or safety credentials.

## Proposed Workforce API

Add these methods and immutable DTOs to
`org.kitchensink.erp.workforce.api.WorkforceService` (all are proposed, not
available):

```java
WorkforceService.createServiceAppointment(
    Actor actor, long entityId, WorkforceServiceAppointmentRequest request)
    -> WorkforceServiceAppointment

WorkforceService.serviceAppointment(
    Actor actor, long entityId, long appointmentId)
    -> WorkforceServiceAppointment

WorkforceService.cancelServiceAppointment(
    Actor actor, long entityId, long appointmentId, String externalKey, String reason)
    -> WorkforceServiceAppointment
```

`WorkforceServiceAppointmentRequest` contains the opaque `serviceTicketId`,
entity-owned `employeeId`, Workflow-provided `skillMappingRevision` and
immutable required-skill list, entity-local `startsAt`/`endsAt`, optional
`startOffset`/`endOffset`, and the caller's stable `externalKey`. A
`WorkforceServiceAppointmentSkillRequirement` contains exactly a stable
`skillReference` and `WorkforceSkillLevel minimumLevel`. Workflow constructs
this request from the current same-entity Service ticket and never accepts
skill values directly from the operator.

In `org.kitchensink.erp.workforce.api`, the proposed immutable request fields
are `String externalKey`, `long serviceTicketId`, `long employeeId`,
`String skillMappingRevision`,
`List<WorkforceServiceAppointmentSkillRequirement> requiredSkills`,
`LocalDateTime startsAt`, nullable `ZoneOffset startOffset`,
`LocalDateTime endsAt`, and nullable `ZoneOffset endOffset`. The returned
`WorkforceServiceAppointment` exposes the entity/employee/ticket identifiers,
skill snapshot, local inputs, zone/offset and resolved-instant snapshots,
create/cancel replay keys, `BOOKED`/`CANCELLED` state, and immutable creation
and cancellation audit facts. Reads and writes are entity-scoped. Create/cancel
require an administrator; reads require an actor authorized for the entity.
Expected errors are `SecurityException` for denied access,
`IllegalArgumentException` for malformed or missing/foreign references and
changed-key payloads, and `IllegalStateException` for an ineligible
ticket/employee or availability/lifecycle conflict. No method changes Service
ticket state, creates a shift, records attendance, or writes payroll/time-entry
data.

## Time-zone, shift, and availability rules

Use the current `PlatformService.entityTimeZone(actor, entityId)` when resolving
each new appointment and its unbooked shift bounds. This is the explicit
appointment use accepted by Core #501; it does not change Platform's existing
display-zone contract or `scheduleShift` validation. Resolve local start/end
values in that zone: reject daylight-saving gaps; for a repeated local time,
require an explicit offset valid for that zone; reject any supplied invalid
offset. When a local value has one valid offset, omission selects that offset.
Require the resolved `startInstant` to be strictly before `endInstant`.

Because current `WorkforceShift` bounds have no stored zone or offset, resolve
both bounds using the same current entity zone at booking time. If either bound
falls in a gap or has more than one valid offset, fail closed; do not guess an
offset. A booking must fit wholly inside one `SCHEDULED` shift after resolving
both intervals to instants. Persist the appointment's exact instants together
with the original local inputs, zone ID, and offsets. Later entity-zone changes
never move an existing appointment; they may change how an unbooked local shift
is interpreted for a future booking, as accepted by Core #501.

An appointment is a positive half-open interval `[start, end)`. Adjacent
appointments are allowed; any overlap with another active appointment for the
employee is rejected. The employee must be active in the requested entity.
Any `SUBMITTED` or `APPROVED` leave covering a local calendar date from the
appointment's local start date through its local end date makes the employee
unavailable. The appointment is not a replacement for a scheduled shift and
does not consume or alter the shift.

Serialize create/cancel and every availability-changing command on the same
entity-owned employee lock. Acquire it before reading employee status,
assessments, shifts, leave, or appointments; re-read and validate those facts
under the lock before writing, and retain the lock through commit. This applies
to `scheduleShift`, `cancelShift`, `requestLeave`, `decideLeave`, and
`deactivateEmployee` as well as appointment create/cancel. Concurrent
overlapping appointments have one winner, even when requests use different
tickets or idempotency keys. Preserve the existing generic shift overlap/rest
rules; do not reinterpret them as appointment rules.

An active appointment does not get silently displaced by later availability
changes:

- Reject a `requestLeave` whose inclusive date range intersects any `BOOKED`
  appointment's entity-local start-to-end dates. `decideLeave(APPROVED)` must
  repeat this check under the employee lock and reject approval if a conflict
  exists; `decideLeave(REJECTED)` remains allowed. A rejected request/approval
  writes no leave decision, history, or audit event. Explicitly cancel every
  conflicting appointment before submitting or approving that leave.
- Reject `deactivateEmployee` while the employee has any `BOOKED` appointment,
  including one whose end instant has passed. Explicitly cancel appointments
  first; deactivation never cancels them implicitly.
- Reject `cancelShift` when the scheduled shift contains a `BOOKED` appointment.
  Explicitly cancel that appointment first; a failed shift cancellation leaves
  the shift scheduled and records no cancellation event.

If an availability command and a booking race, both use the same employee
lock: whichever commits first determines the next command's validation. A
submitted leave blocks a later booking; a booking blocks a conflicting leave
submission or approval, shift cancellation, and employee deactivation until
the appointment is explicitly cancelled.

## Lifecycle, idempotency, and ticket relationship

The Workforce appointment state is `BOOKED` or `CANCELLED`; cancellation
retains the record and history and releases the employee interval. In the same
Workflow transaction, Workflow marks its relationship cancelled and appends
relationship history. There is no implicit expiration or completion when an
appointment's end instant passes. A past `BOOKED` appointment remains active.
This proposal defines no completion command: another appointment for the same
ticket requires explicit cancellation first and a new create key. Changing an
employee or time also requires cancellation and a new appointment; existing
records are never edited.

Replay keys are unique in `(entityId, operation, externalKey)`, with operation
names `SERVICE_APPOINTMENT_CREATE` and `SERVICE_APPOINTMENT_CANCEL`. Workflow
passes the canonical key to Workforce. A create key binds the ticket,
employee, full skill snapshot and mapping revision, local window, offsets,
resolved zone, and resolved instants. Exact replay returns the original
appointment and relationship; changed payload under the key conflicts. A
cancellation key binds the exact appointment and reason; exact replay returns
the prior cancellation, while a different key against an already-cancelled
appointment is an invalid transition. A replacement after cancellation uses a
fresh create key.

Workflow persists an entity-scoped `ServiceAppointmentRelationship` and
append-only relationship history containing entity ID, opaque Service ticket
ID, Workforce appointment ID, canonical create key, lifecycle state, and
timestamps. Enforce at most one active relationship for `(entityId, ticketId)`
under a ticket-scoped serialization guard; do not add a foreign-key constraint
to another module's table. Independently, at most one active appointment may
exist for each `(entityId, ticketId)` in Workforce. Replaying a create must
return the same persisted Workforce appointment and Workflow relationship.

Only `OPEN` and `IN_PROGRESS` tickets can receive an appointment. A transition
to `WAITING_FOR_PARTS`, `COMPLETED_NO_PARTS`, or `CANCELLED` cannot leave an
active relationship behind. The separate `completeWithParts` path to
`COMPLETED_WITH_PARTS` is also ineligible while a `BOOKED` relationship exists;
the caller must explicitly cancel the appointment before either kind of
completion. Generic `transition` must continue to reject
`ServiceTicketCommand.COMPLETE_WITH_PARTS` without its required billable-work
source; the dedicated completion path is guarded as well. No path may cancel
an appointment implicitly or mark an elapsed appointment complete.

The enforcement boundary is the public Service transition implementation, not
the UI or a Workflow wrapper. Service owns a narrow proposed guard port in its
API, implemented by Workflow without adding a Service-to-Workflow dependency:

```java
public interface ServiceTicketTransitionGuard {
    void assertAllowed(Actor actor, long entityId, long ticketId,
                       ServiceTicketState currentState, ServiceTicketState targetState);
}
```

The guard reports an active-appointment conflict with the proposed public,
unchecked Service exception
`org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException`
(extending `IllegalStateException`). Direct API callers receive this typed
domain conflict; it is not an invalid-input error. `ServiceTicketService.transition`
and `ServiceTicketService.completeWithParts` both invoke the same guard in
their existing transaction before changing ticket state. Parts completion
passes `COMPLETED_WITH_PARTS`; no public state-changing path may bypass the
guard. The guard joins the outer transaction with `PROPAGATION_REQUIRED` and
does not suspend or commit independently.

`ServiceTicketController.transition` explicitly catches the conflict exception,
adds a user-visible `error` flash message, and redirects to the ticket rather
than allowing an unhandled server error. There is no current billable-work MVC
route; any future route must map the same exception to a user-visible conflict.
When `ServiceBillableWorkService.recordCompletion` writes work evidence and
lines before calling `completeWithParts`, a blocked result propagates through
that shared Service transaction and rolls back the evidence, lines, ticket
state/history, and Platform audit. A direct blocked `completeWithParts` call
also writes no ticket event or audit. Exact retry may succeed after the
appointment is explicitly cancelled.

Workflow's guard acquires an entity/ticket serialization record, checks its
own active relationship, and keeps that lock until the outer Service
transaction commits. Appointment booking acquires the same record before
reading ticket state and holds it through appointment and relationship
persistence. Thus if booking wins first, every transition—including parts
completion—is rejected until cancellation; if a transition wins first, later
booking is rejected because the ticket is no longer eligible. An
appointment-enabled application must not enable booking without the guard
implementation; missing guard wiring fails closed. Service does not read or
write Workflow tables, and Workflow remains the sole owner of its relationship
and serialization record.

The `ServiceTicketTransitionGuard` and this wiring are proposed, not available.

## Workflow transaction boundary

Add an ordinary, explicit
`org.kitchensink.erp.workflow.api.ServiceAppointmentWorkflowService` with
entity-scoped booking, cancellation, relationship-read, and guarded ticket
transition commands (all proposed, not available):

```java
ServiceAppointmentWorkflowService.bookServiceAppointment(
    Actor actor, long entityId, long ticketId, ServiceAppointmentBookingRequest request)
    -> ServiceAppointmentRelationship
ServiceAppointmentWorkflowService.cancelServiceAppointment(
    Actor actor, long entityId, long ticketId, String externalKey, String reason)
    -> ServiceAppointmentRelationship
ServiceAppointmentWorkflowService.serviceAppointment(
    Actor actor, long entityId, long ticketId)
    -> ServiceAppointmentRelationship
ServiceAppointmentWorkflowService.transitionTicket(
    Actor actor, long entityId, long ticketId, ServiceTicketTransitionRequest request)
    -> ServiceTicket
```

The Workflow transition wrapper handles supported generic commands. Parts
completion remains Service-owned and enters
`ServiceTicketService.completeWithParts`; that public path uses the same guard
and is not an unguarded exception.

`ServiceAppointmentBookingRequest` contains `employeeId`, `externalKey`, local
start/end values, and optional start/end offsets; Workflow obtains the skill
snapshot itself from Service. `ServiceAppointmentRelationship` returns the
entity/ticket/Workforce appointment identifiers, active/cancelled state, and
immutable history. Booking validates the ticket and its skill snapshot via
public Service APIs, calls Workforce's public appointment API, persists the
Workflow relationship/history, and records Platform audit. Cancellation
updates Workforce, relationship/history, and audit. Each command joins one
shared-database Spring `PROPAGATION_REQUIRED` transaction; transaction failure
after either module's write rolls back all writes. Do not use `REQUIRES_NEW`,
remote effects, foreign-table writes, or an unapproved compensation. Exact
retry after commit returns the same committed result; retry after rollback can
succeed; changed payload conflicts. The Workflow module is not registered at
the current baseline, so registration, migration ordering, and the required
shared-transaction wiring remain prerequisites, not available functionality.

## Required implementation verification

The implementation work packages must test observable behavior at their own
module boundaries. The contract-only issue adds no test or API. At minimum:

| Area | Required cases and observable result |
| --- | --- |
| Entity/ticket | Same-entity `OPEN`/`IN_PROGRESS` bookings succeed; foreign/missing tickets and all other states, including `COMPLETED_WITH_PARTS`, fail without partial records or audit. Direct public Service transitions and the existing MVC route cannot bypass the appointment guard; a rejected transition changes no ticket state/history or audit and shows a user-visible conflict. |
| Skill evidence | Missing mapping fails closed; explicit no-skill mapping differs from missing mapping; mapping snapshot survives later edits; exact skill, minimum level, effective assessment date and inclusive `validUntil` boundaries are enforced. |
| Employee/availability | Inactive/foreign employee, missing shift, incomplete shift containment, submitted/approved leave, and conflicting employee appointments are rejected; adjacent half-open intervals succeed. Leave submission/approval, shift cancellation, and deactivation that conflict with a booked appointment are rejected without partial history/audit until explicit appointment cancellation. |
| Time | Normal offsets, invalid offsets, spring gaps, fall-back overlaps, ambiguous shift bounds, local-date assessment/leave boundaries, entity-zone changes, and reload of immutable instants are covered. |
| Idempotency/concurrency | Exact and changed create/cancel replays are distinguished; concurrent same-ticket/different-employee and same-employee/different-ticket races preserve one-active invariants. Race booking against each transition to a non-bookable ticket state and against parts completion: either booking commits and the transition/completion is rejected, or the transition/completion commits and booking is rejected. Race booking against leave submission/approval, shift cancellation, and deactivation with the same one-winner rule. |
| Cancellation/transitions | Cancellation retains history, releases availability, and requires a reason; elapsed appointments do not expire; active appointments block unsafe ticket transitions until cancelled. Verify direct `transition` and `completeWithParts` API callers use the same guard and throw `ServiceTicketTransitionConflictException`; the MVC transition route displays a conflict error, not a server error. Cancellation followed by either transition succeeds. |
| Parts completion | With an active appointment, direct `completeWithParts` and `ServiceBillableWorkService.recordCompletion` for work with parts fail with the typed conflict. The latter leaves no billable-work source/lines, ticket state/history, or Platform audit; after appointment cancellation, retrying the exact request succeeds once. |
| Atomicity/reload | Inject failures after Workforce mutation, relationship/history write, and audit; verify no partial state remains, exact retry succeeds, and appointment/relationship/history survive database reopen. For a blocked parts completion, also verify the shared Service transaction rolls back billable-work evidence/lines and all ticket/audit writes. |

At current integrated baseline
`d92763d7e98984f38ae4ea18319c0a3adfdfd70b`, `ServiceTicket` includes
`COMPLETED_WITH_PARTS`; `ServiceTicketService.completeWithParts` is a separate
public state-changing path, and `JdbcServiceBillingEvidenceService.recordCompletion`
inserts billable-work evidence/lines before invoking it for parts work. Neither
that path nor `ServiceTicketService.transition` has an appointment guard, and
the proposed conflict exception does not exist. `ServiceTicketController`
currently maps only `IllegalArgumentException` and `SecurityException` on the
transition route; there is no billable-work MVC route. Existing
`ServiceTicketLifecycleTest` and `ServicePartConsumptionServiceTest` cover the
local lifecycle and billable-parts behavior, not an appointment guard, typed
conflict, or its MVC mapping. `cancelShift` still does not use the employee
lock, and no appointment API or Workflow registration/orchestration is
available. This contract-only correction adds no application code, APIs, or
tests. Keep #397 and #398 blocked until owners accept this exact contract and
the actual Workforce API and Workflow registration/orchestration are
integrated; #168 remains blocked on actual ticket-to-technician booking.