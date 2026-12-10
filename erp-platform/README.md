# Platform module

AI-generated educational example. Not production software.

This module currently owns organization naming and the append-only-through-
the-service audit trail, basic legal entity creation, and a local
entity/persona-scoped notification inbox. The administrator-only `PlatformService.searchAudit`
performs a case-insensitive literal description search, ordered by descending
event ID. Page numbers range from 0 to 1000 and sizes from 1 to 100; the web
UI uses 10 entries per page. For example, searching `pump` finds a description
containing `Pump`, while `%` searches for a literal percent sign. Results
are live rather than a snapshot, so concurrent inserts can shift page
boundaries.

Administrators may view every legal entity. Viewer membership is granted
initially for existing and newly created entities and can be revoked or
restored by an administrator, except for the default entity. This is a
deliberately simplified local policy, not production authentication.
Only administrators can create or rename entities and send notifications.
Entity references and functional currencies are immutable. Inbox results
are limited to the newest 100 messages on the dashboard. Search provides
case-insensitive literal matching and bounded pages for the selected entity
and recipient. Messages are persisted locally, have an idempotent read
transition, and are never delivered externally.

The entity display time zone defaults to UTC and can be changed by an
administrator to an available Java time-zone region ID. Changes are audited;
event instants are preserved. Notification timestamps use the selected entity's
zone, while the global audit remains in UTC.

Organizational units belong to an entity and can be created, renamed or moved by an
administrator. Their hierarchy is independent of access permissions; moves
are serialized per entity and cycles are rejected. Activation and deactivation
are informational, independent of hierarchy and access, and audited. Locations
can be assigned to units in the same entity regardless of either record's
status; staff links are not yet implemented.

The local job console currently supports a synchronous, administrator-only
configuration count snapshot with entity-scoped paginated completed-run history.
Runs and audit entries are transactional. Failed runs, background scheduling,
and accounting or inventory validations are not implemented.

Local attachments use a database blob rather than a user-supplied filesystem
path. Filename and size validation, entity-scoped reads, transactional upload
audit, literal filename search, pagination, archive/restore and forced downloads
are implemented; permanent deletion, versioning, malware scanning and links to
documents are not.

Basic locations belong to an entity and have a per-entity unique code and
display name. Administrators create them transactionally with an audit event;
both local personas can list them. Administrators can rename, set a display
address, deactivate and reactivate them; inactive locations remain visible.
Links to stock workflows remain future work.

Number series belong to one entity; each new series begins at 1. Allocation
serializes on its series row and accepts a stable per-series request key for
idempotent retries. Allocation, increment and audit join the caller's
transaction. References are unique within a series only, and the maximum
sequence is 999999999. See PL-013 and PL-014 for test traceability.

Fiscal periods have inclusive boundaries and cannot overlap within an entity,
even after closure. Only administrators can create or close them; closure is
irreversible. Entity-row locking serializes creation, and each change and its
audit record commit together. Periods are calendar configuration only and do
not yet enforce posting restrictions. See PL-015 and PL-016.

The audit search does not create financial or stock effects. For rule and
test mapping see `docs/business-rules.md`; for remaining platform work see
`docs/implementation-status.md`. Existing migration versions are immutable.
