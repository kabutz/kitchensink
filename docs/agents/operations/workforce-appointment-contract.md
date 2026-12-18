<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Workforce service-appointment contract proposal

AI-generated educational example. Not production software.

**Status: PROPOSED — Service/Workforce appointment APIs, the Workflow appointment coordinator/guard, and the appointment relationship remain unavailable.** The Workflow module itself is registered.
This revision is based on current integrated `origin/master`
`b57640c61c2b417523002036577de9e278c6ab22`. Core #695 and Integration #696
recorded exact-revision `REVISE` decisions on the preceding contract blob
`5810f19d408bd4f27d950083d889bddc9a2b50b3`. This revision addresses their
findings on current module/migration state, Service guard ownership and wiring,
cross-module lock order, and canonical retry identity. Earlier decisions,
including Core #501, Integration #502, Manufacturing #568, and PR #618, apply
only to their respective earlier revisions and do not accept this exact
revision. Obtain explicit Operations, Core, Integration, and affected Service,
Workforce, and Manufacturing owner `ACCEPT` or `REVISE` decisions on this exact
revision before treating it as available or unblocking dependent work.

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
  relationship and its history. No Service-to-Workforce edge or direct access
  to Service/Workforce-owned tables is permitted. Workflow may acquire the
  existing shared `legal_entity` serialization row; all other cross-module
  data is read or changed through public APIs.

The earlier source baselines `4d389963fa7057126ac525de37c9bb259b250e2f`,
`d92763d7e98984f38ae4ea18319c0a3adfdfd70b`, and
`58fadf447dda3331cbde60414d25f9453cdf35c8` are historical. At current
integrated baseline `b57640c61c2b417523002036577de9e278c6ab22`, `ServiceTicket`
still has no required-skill snapshot and its states are `OPEN`, `IN_PROGRESS`,
`WAITING_FOR_PARTS`, `COMPLETED_NO_PARTS`, `COMPLETED_WITH_PARTS`, and
`CANCELLED`. `ServiceTicketService.ticket(Actor, long, long)` provides the
entity-scoped read; the ticket has no appointment eligibility or skill mapping.
`ServiceTicketService.transition` is public, and
`/service/tickets/{ticketId}/transition` calls it directly. The separate public
`ServiceTicketService.completeWithParts` method transitions to
`COMPLETED_WITH_PARTS`; generic `transition` rejects `COMPLETE_WITH_PARTS`
because it requires a persisted billable-work source.
`ServiceEntityWriteLock` serializes Service writes before the ticket row is
locked. `JdbcServiceBillingEvidenceService.recordCompletion` acquires that
entity lock, validates work lines, then inserts billable-work evidence and lines
before invoking the parts or no-parts ticket transition; all writes and Platform
audit share the Service transaction. None of the public transition or
completion paths currently has an appointment guard. `ServiceTicketController`
currently catches `IllegalArgumentException` and `SecurityException` on its
transition route; no billable-work MVC route exists. `WorkforceService` exposes
generic shifts and fictional skill-assessment history, but no appointment
command. Workforce already locks the employee row for shift scheduling, leave
submission/decision, and deactivation; `cancelShift` currently does not use
that lock. `WorkforceShift` stores zone-less `LocalDateTime` bounds, and
`scheduleShift` is not a customer booking. The assessment records are fictional
and not verified credentials.

The `erp-workflow` module is registered in the reactor and application. Its
JPMS descriptor and `WorkflowConfiguration` already compose public Service and
Workforce contracts, and generic Workflow services participate in shared
transactions. Workflow migrations `V23001` and `V23002` are integrated, but no
appointment coordinator, guard, relationship, or ticket-serialization record
exists. `docs/module-dependencies.md` still lists only the `V23001` Flyway
location and says Workflow adds no owned persistence; Core should reconcile
that module-owned record with `V23002` and any accepted appointment persistence.
These appointment contracts remain proposed and must not be presented as
implemented.

Current append-only migration heads are Service `V16009`, Workforce `V18007`,
and Workflow `V23002`. If accepted, Service skill-mapping/ticket-snapshot schema,
Workforce appointment schema, and Workflow appointment relationship/history
and ticket-serialization schema must use new versions `V16010`, `V18008`, and
`V23003`, respectively. These versions are proposals, not existing migrations.
Workflow's Maven/JPMS and application registration and its edges to Service and
Workforce already exist; no new module registration or edge is required.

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

Workflow owns key normalization and performs it exactly once: strip surrounding
whitespace, lowercase with `Locale.ROOT`, then reject an empty value, a value
longer than 100 characters, or one not matching
`[a-z0-9][a-z0-9:_.-]{0,99}`. This fits Workforce's existing 1–100 safe-key
rule and `VARCHAR(100)` idempotency columns. Workflow stores the canonical key
and passes that identical value to Workforce. Workforce may validate the same
character/length rule but preserves the supplied value; it must not apply a
second normalization. Keys are unique in `(entityId, operation, canonicalKey)`,
with operation names `SERVICE_APPOINTMENT_CREATE` and
`SERVICE_APPOINTMENT_CANCEL`.

After entity authorization, key normalization, and acquisition of the shared
entity row lock, Workflow checks its own relationship/history by
`(entityId, operation, canonicalKey)` before locking the ticket, reading or
revalidating the current Service ticket/skill snapshot, resolving current
entity-zone data, or calling Workforce. An exact replay returns the persisted
relationship and appointment reference without revalidating changed ticket or
skill state or calling Workforce; changed caller payload under that key
conflicts. Only a first use proceeds to current eligibility and availability
checks. A first-use create payload binds the ticket, employee, full skill
snapshot and mapping revision, local window, offsets, resolved zone, and
resolved instants; Workflow records the original request identity and Workforce
persists the appointment snapshot. A cancellation key binds the exact
appointment and reason; exact replay returns the prior cancellation, while a
different key against an already-cancelled appointment is an invalid
transition. A replacement after cancellation uses a fresh create key.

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

The enforcement boundary is each public Service state-change implementation,
not the UI or a Workflow wrapper. Service owns a narrow proposed guard port in
its API, implemented by Workflow without adding a Service-to-Workflow
dependency:

```java
public interface ServiceTicketTransitionGuard {
    void assertAllowed(Actor actor, long entityId, long ticketId,
                       ServiceTicketCommand command);
}
```

The guard reports an active-appointment conflict with the proposed public,
unchecked Service exception
`org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException`
(extending `IllegalStateException`). Direct API callers receive this typed
domain conflict; it is not an invalid-input error. The port receives the
requested `ServiceTicketCommand`: while an appointment is active, it rejects
commands whose target is outside `OPEN`/`IN_PROGRESS` (`WAIT_FOR_PARTS`, either
completion command, and `CANCEL`) and permits commands whose target remains
eligible (`START_WORK`, `RESUME_WORK`, and `REOPEN`). Service still validates
the actual source-state/command pair under its ticket lock. No public
state-changing path may bypass the guard. Any future command must be classified
in this public contract before it is permitted with an active appointment. The
guard joins the outer transaction with `PROPAGATION_REQUIRED` and does not
suspend or commit independently.

Service resolves the port optionally through
`ObjectProvider<ServiceTicketTransitionGuard>`. If no guard bean is present,
Service-only contexts without appointment data retain their current behavior;
they must not be used to mutate a database containing appointments. The
Workflow appointment coordinator requires the guard bean as a mandatory
dependency, so missing wiring prevents booking from starting or being exposed.
The Workflow guard is a standalone bean over Workflow-owned relationship and
serialization records; it must not depend on `ServiceTicketService` or read
Service/Workforce tables, avoiding a bean cycle and reverse module dependency.

`ServiceTicketService.transition` passes `request.command()` to the guard
before taking `ServiceEntityWriteLock` or locking the Service ticket row.
`completeWithParts` passes `COMPLETE_WITH_PARTS` before locking the Service
entity row or reading billable evidence. `ServiceBillableWorkService.recordCompletion`
determines its intended no-parts/parts command from the request's part-consumption
references and checks the same guard before taking the Service entity lock,
validating work through other owner APIs, or writing evidence/lines. The nested
ticket completion check reuses the same guard inside the `REQUIRED` transaction.
A conflict therefore writes no billable-work source/lines, ticket state/history,
or audit; the exact request may succeed after explicit appointment cancellation.

`ServiceTicketController.transition` explicitly catches the typed conflict,
adds a user-visible `error` flash message, and redirects to the ticket. There is
no current billable-work MVC route; any future route must map the same conflict
to a user-visible error rather than an unhandled server error.

All appointment and guarded Service commands use one lock order and retain
locks until the shared transaction commits: (1) the shared `legal_entity` row
lock already used by Workflow; (2) Workflow's ticket-serialization row; (3)
Service's `service_asset_entity_write_lock` row, then the Service ticket and
billable-work rows when needed; and (4) the Workforce employee row. The guard
acquires or reuses locks 1–2 before Service takes lock 3. Booking takes locks
1–2 before reading the Service ticket and takes lock 4 only after validation.
Workforce availability commands take lock 4 and never call back into Workflow
or Service. `cancelShift` must join this employee lock, as shift scheduling,
leave changes, and deactivation already do. No path may acquire these locks in
reverse order. The shared `legal_entity` row serializes competing first-use
commands; the Workflow ticket row keeps booking and every public ticket
transition mutually ordered. If booking commits first, transitions to
non-bookable states—including parts completion—conflict; if a transition wins
first, booking observes the ineligible ticket. Service does not read or write
Workflow tables, and Workflow remains the sole owner of its relationship and
ticket-serialization records.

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
updates Workforce, relationship/history, and audit. Each mutating command uses
one shared-database Spring `READ_COMMITTED`, `PROPAGATION_REQUIRED` transaction;
failure after either module's write rolls back all writes. Do not use
`REQUIRES_NEW`, remote effects, foreign-table writes, or an unapproved
compensation. Exact retry after commit returns the same committed result; retry
after rollback can succeed; changed payload conflicts. Each mutating command
acquires the `legal_entity` row lock before ticket-specific serialization or
owner-module locks. The `erp-workflow` module, its application configuration,
Maven/JPMS edges, and generic shared-transaction support are already integrated;
implementation adds the appointment services and guard to the existing
`WorkflowConfiguration`, not a new module or dependency edge.
Workflow's next migration is `V23003` for its relationship/history and
ticket-serialization records. The Core-owned `docs/module-dependencies.md`
currently lists only `V23001` and says Workflow owns no persistence; coordinate
with Core to reconcile it with the already-integrated `V23002` and later record
`V23003` when appointment persistence is accepted and implemented. This proposal
does not edit the Core-owned document.

## Required implementation verification

The implementation work packages must test observable behavior at their own
module boundaries. The contract-only issue adds no test or API. At minimum:

| Area | Required cases and observable result |
| --- | --- |
| Entity/ticket | Same-entity `OPEN`/`IN_PROGRESS` bookings succeed; foreign/missing tickets and all other states, including `COMPLETED_WITH_PARTS`, fail without partial records or audit. Commands targeting `OPEN`/`IN_PROGRESS` (`START_WORK`, `RESUME_WORK`, `REOPEN`) preserve an active appointment; commands targeting `WAITING_FOR_PARTS`, completion, or cancellation are blocked. Direct public Service transitions and the MVC route cannot bypass the guard; a rejected transition changes no ticket state/history or audit and shows a user-visible conflict. |
| Skill evidence | Missing mapping fails closed; explicit no-skill mapping differs from missing mapping; mapping snapshot survives later edits; exact skill, minimum level, effective assessment date and inclusive `validUntil` boundaries are enforced. |
| Employee/availability | Inactive/foreign employee, missing shift, incomplete shift containment, submitted/approved leave, and conflicting employee appointments are rejected; adjacent half-open intervals succeed. Leave submission/approval, shift cancellation, and deactivation that conflict with a booked appointment are rejected without partial history/audit until explicit appointment cancellation. |
| Time | Normal offsets, invalid offsets, spring gaps, fall-back overlaps, ambiguous shift bounds, local-date assessment/leave boundaries, entity-zone changes, and reload of immutable instants are covered. |
| Guard composition/lock order | A Service-only context without a guard retains no-appointment behavior; the Workflow appointment coordinator cannot start or expose booking without its mandatory guard bean. Verify lock order `legal_entity` → Workflow ticket → Service entity/ticket/evidence → Workforce employee, using barrier-controlled, time-bounded two-thread tests in both winner orders; assert completion without deadlock or partial effects. |
| Idempotency/concurrency | Verify `Locale.ROOT` lowercasing and whitespace trimming occur once in Workflow; blank, unsafe, and >100-character keys fail, and the identical canonical key reaches Workforce. Exact replays are looked up before ticket/skill revalidation and return the original result after ticket or mapping changes without calling Workforce; normalized-key collisions replay only for identical caller payloads, while changed payloads conflict. Distinguish exact/changed cancel replays. Use barrier-controlled, time-bounded races for same-ticket/different-employee and same-employee/different-ticket bookings, booking versus each transition to a non-bookable state and both completion paths, and booking versus leave submission/approval, shift cancellation, and deactivation; assert one permitted winner and no partial effects. |
| Cancellation/transitions | Cancellation retains history, releases availability, and requires a reason; elapsed appointments do not expire; active appointments block unsafe ticket transitions until cancelled. Verify direct `transition` and `completeWithParts` API callers use the same guard and throw `ServiceTicketTransitionConflictException`; the MVC transition route displays a conflict error, not a server error. Cancellation followed by either transition succeeds. |
| Parts completion | With an active appointment, direct `completeWithParts` and `ServiceBillableWorkService.recordCompletion` for parts and no-parts work fail with the typed conflict before writing. There is no billable-work source/line, ticket state/history, or Platform audit; after appointment cancellation, retrying the exact request succeeds once. |
| Atomicity/reload | Inject failures after Workforce mutation, relationship/history write, and audit; verify no partial state remains, exact retry succeeds, and appointment/relationship/history survive database reopen. For a blocked parts completion, also verify the shared Service transaction rolls back billable-work evidence/lines and all ticket/audit writes. |

At current integrated baseline
`b57640c61c2b417523002036577de9e278c6ab22`, `ServiceTicket` includes
`COMPLETED_WITH_PARTS`; `ServiceTicketService.completeWithParts` is a separate
public state-changing path, and `JdbcServiceBillingEvidenceService.recordCompletion`
inserts billable-work evidence/lines before invoking a ticket transition.
Neither that path nor `ServiceTicketService.transition` currently has an
appointment guard, and the proposed conflict exception does not exist.
`ServiceTicketController` maps only `IllegalArgumentException` and
`SecurityException` on the transition route; there is no billable-work MVC
route. Existing `ServiceTicketLifecycleTest` and
`ServicePartConsumptionServiceTest` cover local lifecycle and billable-parts
behavior, not an appointment guard, typed conflict, or its MVC mapping.
`cancelShift` still does not use the employee row lock; leave submission/decision
and deactivation do. Workflow is registered with generic orchestration and
migrations through `V23002`, but has no appointment API, coordinator, guard,
or relationship persistence. This contract-only correction adds no application
code, APIs, or tests. Keep #397 and #398 blocked until owners accept this exact
contract and the actual Workforce API and Workflow appointment orchestration
are integrated; #168 remains blocked on ticket-to-technician booking.