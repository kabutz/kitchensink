<!-- AI-generated educational example. Not production software. -->
# CRM

This module provides the first CRM slice: entity-scoped account directory and
account detail, account hierarchy and identifiers, contact records, consent
flags, billing/shipping/other addresses with revision history, duplicate
review and confirmed account merge. It is an educational example, not
production software or a complete CRM.

The local persona selector is not authentication. Reads require access to the
selected legal entity; writes are administrator-only. Contact information is
stored locally and no email, phone call or other communication is sent.
Account merges retain the source account as a searchable reference and move
its contacts, addresses and child accounts to the target in one transaction.
Address changes retain the previous values. Credit status is illustrative.

CRM owns its tables and migration V02001. It uses platform's public API for
entity authorization and append-only audit events; the account mutation and
audit event share the caller's transaction. No CRM implementation package or
table is a cross-module API.

Run the focused checks from the repository root:

```sh
./mvnw -pl erp-crm -am verify
./mvnw -pl erp-acceptance-tests -am \
  -Dit.test=DistributionIT#crmAccountsMergeAndPersistAcrossRestart \
  -Dfailsafe.failIfNoSpecifiedTests=false verify
```

See [business rules](../docs/business-rules.md), [data ownership](../docs/data-ownership.md),
[data dictionary](../docs/data-dictionary.md) and
[implementation status](../docs/implementation-status.md) for rule IDs,
schema semantics, test evidence and incomplete prompt 02 capabilities.

Leads and conversion, opportunities and stages, activities and follow-ups,
campaigns and segmentation, territory assignment, notes and the broader CRM
acceptance matrix remain unimplemented.
