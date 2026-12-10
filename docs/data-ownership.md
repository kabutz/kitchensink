# Data ownership

AI-generated educational example. Not production software.

Platform owns `organization` and `organization_audit`, created by immutable
migration `V01001__create_organization.sql`. The former currently contains
one fictional organization; the latter records actor, description and UTC
event time. Only platform writes these tables. Audit entries are appended via
the service; the demo database itself does not prevent an operator from
modifying them directly.
Migration V01010 expands audit descriptions to 500 characters so maximum-length
location rename events, including old and new names, fit without truncation.
Audit searches use a parameterized query over platform-owned audit descriptions;
they do not modify events or create additional audit records.

Platform owns `legal_entity`, introduced by V01002, with a unique reference,
name and supported functional currency. `local_notification`, introduced by
V01003, references the owning legal entity and stores recipient, message and
timestamps. Inbox queries and updates constrain both the selected entity and
recipient; notifications and their audit records are committed atomically.
An entity's display name can be changed by an administrator; its reference
and functional currency are immutable. Actual name changes and their audit
events commit together.
Migration V01009 adds `viewer_entity_membership`, initially granting access to
all existing entities; creating an entity also grants it. Administrators may
revoke or restore viewer membership except on the default entity, and changes
are audited transactionally. Administrators have access to all entities.
Other future business tables must independently enforce their own entity scope.
Platform owns `number_series` and `number_allocation`, created by V01004.
Both use the entity and series code as part of their keys. The allocation
ledger stores retry keys and immutable sequence values; a row lock serializes
allocations per series. Rollback undoes the increment, ledger and audit together.
Platform owns `fiscal_period`, created by V01005, with an entity reference,
name, inclusive date boundaries and open/closed state. Creation serializes on
the legal-entity row to reject concurrent overlaps; creation and closure are
audited in the same transaction. This calendar does not yet constrain posting.
Platform owns `platform_location`, introduced by V01006, with an entity
foreign key, per-entity unique reference and display name. Location creation
and its audit event commit atomically.
Migration V01008 adds the active state, defaulting existing locations to
active. Location name and status changes lock the entity-owned location and
commit with their audit entries.
Migration V01007 adds the entity's display time zone, defaulting existing and
new entities to UTC. The platform validates changes and audits them in the same
transaction; notification instants are not rewritten when the setting changes.
Platform owns `organization_unit`, introduced by V01011. Its composite parent
foreign key confines each hierarchy to one legal entity. Creation, renames and
moves lock the entity row; moves reject cycles, and changes append their audit
entries transactionally.
Migration V01012 adds organization-unit status, defaulting existing units to
active. Status transitions use the same entity lock and transactional audit.
Migration V01013 adds an optional location-to-unit assignment with a composite
foreign key requiring the same entity. Assignment changes and their audit
events commit together.
Migration V01014 adds an optional location display address, empty by default;
address updates and audit events commit together without copying the address
into the audit description.
Platform owns `configuration_snapshot_job`, introduced by V01015. Each row
records a completed, administrator-requested configuration count snapshot,
the entity, actor and database transaction timestamp. The snapshot and audit
record commit or roll back together; failed transactions do not leave a run.
Platform owns `local_attachment`, introduced by V01016. The content is stored
as a bounded database blob rather than using the submitted filename as a path.
Servlet multipart handling can use container-managed temporary files. Metadata,
content and upload audit commit atomically; reads are constrained to the
selected entity and viewer membership.
Migration V01017 adds an archive flag. Archived content is retained but
unavailable through the download API; archive and restore changes and their
audit records commit together.

The local session stores the selected persona and entity. It is not persisted
across restart and is not an authentication credential. Tests use isolated
in-memory or temporary file databases, not the distribution demo database.
