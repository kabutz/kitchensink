# Data ownership

AI-generated educational example. Not production software.

Platform owns `organization` and `organization_audit`, created by immutable
migration `V01001__create_organization.sql`. The former currently contains
one fictional organization; the latter records actor, description and UTC
event time. Only platform writes these tables. Audit entries are appended via
the service; the demo database itself does not prevent an operator from
modifying them directly.

The local session stores only the selected persona. It is not persisted across
restart and is not an authentication credential. Tests use isolated in-memory
or temporary file databases, not the distribution demo database.
