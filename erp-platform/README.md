<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Platform module

AI-generated educational example. Not production software.

This module currently owns organization naming and the append-only-through-
the-service audit trail, basic legal entity creation, and a local
entity/persona-scoped notification inbox. The administrator-only `PlatformService.searchAudit`
performs a case-insensitive literal description search, ordered by descending
event ID. An optional literal actor-identifier substring can be combined with
the description before pagination, including for inactive personas. Page numbers range from 0 to 1000 and sizes from 1 to 100; the web
UI uses 10 entries per page. For example, searching `pump` finds a description
containing `Pump`, while `%` searches for a literal percent sign. Results
are live rather than a snapshot, so concurrent inserts can shift page
boundaries.

Administrators can create or rename local administrator or viewer personas and deactivate
or reactivate them without deleting history. Administrators can change
additional personas' roles while preserving viewer memberships. Original
personas cannot be deactivated or have their roles changed; identifiers are
immutable.
Administrators can search persona identifiers, names and roles literally, with
an active-state filter. The search and dashboard management list are paged at
ten; entity membership controls show viewers on the current persona page.
The freely selectable persona switcher shows the first ten active personas and
the current choice; paged search selects others. The notification form's
recipient list is similarly bounded, with a paged recipient-search form.
An optional administrator-created platform sample provides a separate
fictional entity and related configuration. Creation is transactional and
serialized; retries return the existing sample without resetting user changes.
An unrelated entity using `KS-DEMO` causes a collision error. The fixture does
not implement business-module demo data.
Administrators may view every legal entity. The original viewer is granted
membership for existing and newly created entities; additional viewers start
with only default-entity access. Individual viewer memberships can be revoked
or restored by an administrator, except for the default entity. Personas and
roles are freely selectable teaching conveniences, not authentication.
Entity search applies membership before paginating literal reference, name or
currency matches; selection rechecks access. The dashboard chooser shows the
first ten accessible entities and the current selection; search selects others.
Only administrators can create or rename entities and send notifications.
Entity references and functional currencies are immutable. Inbox results
are limited to the newest 100 messages on the dashboard. Search provides
case-insensitive literal matching and bounded pages for the selected entity
and recipient, with optional read/unread filtering. Messages are persisted locally, have an idempotent read
transition, and are never delivered externally.
`PlatformService.unreadNotificationCount` returns the exact unread total for an
authorized persona and entity; it does not derive the count from the capped inbox.

The entity display time zone defaults to UTC and can be changed by an
administrator to an available Java time-zone region ID. Changes are audited;
event instants are preserved. Notification timestamps use the selected entity's
zone, while the global audit remains in UTC.
The entity list page size defaults to 10 and can be set to 5, 10, 20 or 50.
It affects the entity notification, unit, location, fiscal-period and
number-series management and search, attachment and job-history screens;
global audit paging is independent.

Organizational units belong to an entity and can be created, renamed or moved by an
administrator. Their hierarchy is independent of access permissions; moves
are serialized per entity and cycles are rejected. Activation and deactivation
are informational, independent of hierarchy and access, and audited. Locations
can be assigned to units in the same entity regardless of either record's
status; staff links are not yet implemented. Unit search filters literal code or
name and active state, with bounded pages ordered by reference. Dashboard
assignment selectors use the current unit page and retain existing selections;
search results provide actions for other unit and location assignments.

The local job console currently supports a synchronous, administrator-only
configuration count snapshot with entity-scoped paginated completed-run history.
Runs and audit entries are transactional. A separate readiness check records
passed and failed outcomes based on whether an open period and active location
exist, with independently paged history. The interactive console and direct
standalone callers use `PlatformJobRunner`, which logs database and other
unexpected runtime exception types using a diagnostic reference and attempts
to record a separate execution failure and audit transaction with the same
reference; it does not persist exception details. The runner rejects an ambient
transaction; callers that need a job to join their own transaction can use
`PlatformService` directly, but that path does not record execution failures.
If the
database is unavailable, the process terminates, or the job is invoked outside
the runner, a failure may not be recorded. A failure during transaction
completion can leave the outcome uncertain; inspect history before retrying.
Background scheduling and accounting
or inventory validations are not implemented.
Administrators can filter readiness history by outcome and execution failure
history by job type or literal diagnostic reference, with filtering applied
before pagination. Legacy failures without references appear only for an
empty reference filter.

Local attachments use a database blob rather than a user-supplied filesystem
path. Filename and size validation, entity-scoped reads, transactional upload
audit, literal filename search, pagination, archive/restore and forced downloads
are implemented. Entity and location attachment lists can filter available or
archived metadata and literal filenames before pagination. Administrators may assign attachments to locations within the
same entity, including inactive locations and archived files; assignment changes
are audited. Authorized personas can page through a location's attachments. Permanent
deletion, versioning, malware scanning and links to business documents are not.
The attachment location selector shows the first location page and retains the
current assignment; location search provides an assignment form for other
locations using an attachment ID.

Basic locations belong to an entity and have a per-entity unique code and
display name. Administrators create them transactionally with an audit event;
authorized personas can list them. Administrators can rename, set a display
address, deactivate and reactivate them; inactive locations remain visible.
Entity-scoped location search filters literal code, name or address text and
active state, with bounded pages ordered by reference. The dashboard management
list is also paged; management actions return to its first page.
Links to stock workflows remain future work.

The fiscal calendar supports paged entity-scoped name and status search and a
date lookup, including closed
periods and inclusive boundaries. The lookup is informational. A separate
administrator-only posting guard requires an existing transaction and locks
the matching open period until that transaction ends, preventing a concurrent
close from overtaking posting. Future posting workflows must call it within the
same transaction as their effects; none are implemented yet.

Fiscal years are separate, explicitly configured inclusive ranges, not
posting periods. An administrator creates an entity-scoped, immutable range;
creation is serialized on the entity row, rejects overlap and commits its audit
event transactionally. Authorized personas can list ranges or use
`PlatformService.fiscalYearOn` for an inclusive date lookup. Gaps and entities
without a configured year remain unknown; names, posting periods and calendar
years are not used to infer one.

Number series belong to one entity; each new series begins at 1. Allocation
serializes on its series row and accepts a stable per-series request key for
idempotent retries. Allocation, increment and audit join the caller's
transaction. References are unique within a series only, and the maximum
sequence is 999999999. See PL-013 and PL-014 for test traceability.
Administrators can search entity series by literal code or prefix; the search
and dashboard list are paged. The dashboard allocation selector follows the
current page; search results provide allocation forms for other series.

Fiscal periods have inclusive boundaries and cannot overlap within an entity,
even after closure. Only administrators can create or close them; closure is
irreversible. Entity-row locking serializes creation, and each change and its
audit record commit together. Periods are calendar configuration only and do
not yet enforce posting restrictions. See PL-015 and PL-016.

The audit search does not create financial or stock effects. For rule and
test mapping see `docs/business-rules.md`, schema details see
`docs/data-dictionary.md`; for remaining platform work see
`docs/implementation-status.md`. Existing migration versions are immutable.

## Shared presentation shell

The platform owns `platform/layout :: page(title, activeNav, actor,
currentPersona, selectedEntity, entities, personaChoices, unreadCount,
content)`, which composes the sidebar, topbar, page content and footer. Pages
pass their existing session context and content fragment; the shell does not
compute business metrics or grant access. Navigation destinations are limited
to implemented routes, and feature handlers remain responsible for authorization.
The responsive navigation button controls `#ks-sidebar` and exposes an
`aria-expanded` value that follows the desktop collapsed state or mobile
offcanvas state. The desktop collapsed preference is cosmetic and stored only
in local storage. See `docs/ui-design-system.md` and `docs/ui-navigation.md` for
fragment usage and the published route list.

The framework-independent shell metadata contracts are `NavigationEntry`,
`ModuleNavigationContributor` and `ShellContext`. `NavigationRegistry` combines
contributions, checks entry IDs and route ownership, validates bundled icon IDs
and concrete internal landing-route metadata, resolves exact page patterns, and
applies `minimumRole` as a presentation visibility filter. These checks do not
prove that a live MVC handler exists, and visibility does not replace route or
service authorization; the MVC bridge and module providers are later work.
