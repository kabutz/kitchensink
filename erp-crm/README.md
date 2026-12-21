<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
<!-- AI-generated educational example. Not production software. -->
# CRM

The `erp-crm` named module provides an entity-scoped local CRM directory and
workflow slice: accounts and hierarchy, identifiers, credit/consent flags,
contacts, address revisions, duplicate review and merge, leads and conversion,
opportunities and pipeline stages, activities and follow-ups, territories,
campaign segment snapshots and append-only account notes. It is an educational
example, not production software.

Reads require access to the selected legal entity. Mutations are
administrator-only and audited in the same local transaction as the CRM
change. CRM owns its schema and migrations V02001–V02002; platform owns entity
membership and audit records. Business modules are not allowed to share CRM's
internal implementation or write its tables directly.

Account merges lock their entity and selected accounts. Concurrent requests to
merge the same source into the same target are idempotent; if competing targets
are requested, one merge commits and the other is rejected without a second
history entry, audit event or relationship transfer.

**Safe integration boundary:** an opportunity is an illustrative estimate in
the legal entity's functional currency. WON/LOST do not create a quote, order,
stock movement or financial posting. Qualified-lead conversion creates one
local account and contact with a stable entity-unique customer identifier
(`LEAD-{leadId}`; an incrementing suffix is added on collision). Exact retries
return that same account. Campaign activation snapshots non-merged
accounts that currently match the optional account-type filter and have
account-level marketing consent. It sends nothing; later consent changes do
not rewrite the snapshot. Activity CALL/MEETING values are local notes, not
communication commands. Workflow orchestration for future downstream modules
belongs to prompt 23.

**Operator screens:** account directory and 360, contact/address editors,
duplicate merge preview, lead directory/detail/conversion review, pipeline
board, activity timeline, territory management, campaign preview/snapshot,
and notes. Mutating forms use POST/redirect/GET and display errors. Bootstrap
is loaded locally; no external service is contacted.

**Verification from the repository root:**

```sh
./mvnw -pl erp-crm -am verify
./mvnw -pl erp-acceptance-tests -am \
  -Dit.test=DistributionIT#crmAccountsMergeAndPersistAcrossRestart \
  -Dfailsafe.failIfNoSpecifiedTests=false verify
./mvnw clean verify javadoc:javadoc javadoc:aggregate
```

See [business rules](../docs/business-rules.md) for rule IDs, lifecycle and
feature/test matrix; [data ownership](../docs/data-ownership.md) for
transaction and integration boundaries; [data dictionary](../docs/data-dictionary.md)
for schema semantics; and [implementation status](../docs/implementation-status.md)
for current evidence and unresolved work across the ERP.
