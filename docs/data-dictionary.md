# Platform and CRM data dictionary

AI-generated educational example. Not production software.

This describes the schema after platform migrations V01001–V01025 and the
current CRM migration V02001. Each module owns and writes its listed tables;
other modules must use published APIs rather than writing them. See
[data ownership](data-ownership.md) for transaction and integration
boundaries and [business rules](business-rules.md) for validation, state
transitions and tests. SQL constraints do not replace service validation.

Unless stated otherwise, columns are `NOT NULL`, `id` is a generated `BIGINT`
primary key, entity references point to `legal_entity(id)`, and platform
timestamps are `TIMESTAMP WITH TIME ZONE` recording event instants. Nullable
columns are marked explicitly. CRM `changed_at` is a database-generated
`TIMESTAMP` for the address revision. Actor identifiers represent local
teaching personas, not authenticated identities.

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `organization` | `id BIGINT`, `name VARCHAR(200)` | Explicit primary key; the service uses the seeded row `id=1`. |
| `organization_audit` | `id`, `actor_id VARCHAR(40)`, `description VARCHAR(500)`, `occurred_at` | Events are append-only through the service; the database does not prevent direct modification. The actor is stored as text, not a foreign key. |
| `legal_entity` | `id`, `code VARCHAR(20)`, `name VARCHAR(120)`, `currency CHAR(3)`, `time_zone VARCHAR(100)`, `page_size INTEGER` | Code is unique; currency is EUR, GBP or USD. Time zone defaults to UTC; page size defaults to 10 and is constrained to 5, 10, 20 or 50. |
| `local_persona` | `id VARCHAR(40)`, `display_name VARCHAR(80)`, `role VARCHAR(6)`, `active BOOLEAN` | Identifier is the primary key; role is ADMIN or VIEWER. Active defaults to true; original personas and their roles are protected by service rules. |
| `persona_entity_membership` | `persona_id VARCHAR(40)`, `entity_id BIGINT` | Composite primary key and foreign keys to persona and entity. Viewer access is determined from these rows; administrators access all entities. |
| `local_notification` | `id`, `entity_id BIGINT`, `recipient VARCHAR(40)`, `message VARCHAR(240)`, `created_at`, `read_at` nullable | Recipient references `local_persona`; null `read_at` means unread. Indexed by entity, recipient and ID. This is a local inbox, not outbound mail. |
| `number_series` | `entity_id BIGINT`, `code VARCHAR(20)`, `prefix VARCHAR(20)`, `next_value BIGINT` | Composite primary key `(entity_id, code)`; next value is 1–1,000,000,000, where the upper value represents exhaustion. Allocation serializes on the series row. |
| `number_allocation` | `entity_id BIGINT`, `series_code VARCHAR(20)`, `request_key VARCHAR(64)`, `sequence_value BIGINT`, `reference VARCHAR(30)` | Composite primary key `(entity_id, series_code, request_key)` and composite foreign key to the series; sequence is unique per series. Retry keys preserve allocations across retries. |
| `fiscal_period` | `id`, `entity_id BIGINT`, `name VARCHAR(40)`, `starts_on DATE`, `ends_on DATE`, `status VARCHAR(6)` | Name is unique per entity; inclusive start must not exceed end; status is OPEN or CLOSED. The service serializes creation and rejects overlaps. |
| `organization_unit` | `id`, `entity_id BIGINT`, `code VARCHAR(20)`, `name VARCHAR(120)`, `parent_id BIGINT` nullable, `active BOOLEAN` | Code is unique per entity. Composite parent foreign key confines the hierarchy to the entity; database rejects a self-parent and the service rejects longer cycles. Active defaults to true. |
| `platform_location` | `id`, `entity_id BIGINT`, `code VARCHAR(20)`, `name VARCHAR(120)`, `active BOOLEAN`, `unit_id BIGINT` nullable, `address VARCHAR(240)` | Code is unique per entity; composite unit foreign key requires the same entity. Active defaults to true and address to empty. Status and assignment are informational until stock integrations exist. |
| `local_attachment` | `id`, `entity_id BIGINT`, `filename VARCHAR(120)`, `content BLOB`, `byte_count INTEGER`, `actor_id VARCHAR(40)`, `created_at`, `archived BOOLEAN`, `location_id BIGINT` nullable | Byte count is 1–1,048,576; filename and content are validated by the service. Archived defaults to false. Composite location foreign key requires the same entity. The blob is stored in the database, not at a filename-derived path. |
| `configuration_snapshot_job` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `completed_at`, `open_periods BIGINT`, `active_locations BIGINT`, `inactive_locations BIGINT`, `active_units BIGINT`, `inactive_units BIGINT` | Completed counts are nonnegative historical values, not live totals. Indexed by entity and ID. |
| `configuration_readiness_job` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `completed_at`, `open_periods BIGINT`, `active_locations BIGINT`, `status VARCHAR(6)` | Counts are nonnegative. PASSED requires both counts positive; FAILED requires at least one zero. Indexed by entity and ID. |
| `job_execution_failure` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `job_type VARCHAR(30)`, `failed_at`, `failure_reference VARCHAR(36)` nullable | Actor references `local_persona`; job type is CONFIGURATION_SNAPSHOT or CONFIGURATION_READINESS. Diagnostic references are unique when present; legacy rows may have none. The record contains no exception details. |
| `platform_sample_marker` | `id INTEGER`, `entity_id BIGINT` | Primary key is constrained to 1; the entity reference is unique. The marker distinguishes the optional synthetic fixture from an unrelated entity using the same code. |
| `crm_account` | `id`, `entity_id BIGINT`, `reference VARCHAR(40)`, `name VARCHAR(120)`, `account_type VARCHAR(16)`, `parent_account_id BIGINT` nullable, `customer_identifier VARCHAR(40)` nullable, `supplier_identifier VARCHAR(40)` nullable, `credit_status VARCHAR(12)`, `marketing_consent BOOLEAN`, `merged_into_account_id BIGINT` nullable, `created_at` | Reference and optional identifiers are unique per entity. Composite self-foreign keys constrain parent and merge target to the same entity. Self-parent and self-merge are prohibited. Merged sources remain searchable; writes to them are rejected. |
| `crm_contact` | `id`, `entity_id BIGINT`, `account_id BIGINT`, `name VARCHAR(120)`, `title VARCHAR(80)`, `email VARCHAR(254)`, `phone VARCHAR(40)`, `marketing_consent BOOLEAN`, `created_at` | Composite account foreign key enforces entity ownership. Consent is a local flag; contact data is never sent. Merge reassigns the contact to the surviving account. |
| `crm_address` | `id`, `entity_id BIGINT`, `account_id BIGINT`, `address_type VARCHAR(8)`, `line1 VARCHAR(120)`, `line2 VARCHAR(120)`, `city VARCHAR(80)`, `region VARCHAR(80)`, `postal_code VARCHAR(20)`, `country_code CHAR(2)`, `revision INTEGER` | Address type is BILLING, SHIPPING or OTHER; revision starts at 1 and increments on material edits. Composite account foreign key enforces entity ownership. |
| `crm_address_history` | `entity_id BIGINT`, `address_id BIGINT`, `revision INTEGER`, prior `address_type`, `line1`, `line2`, `city`, `region`, `postal_code`, `country_code`, `changed_by VARCHAR(40)`, `changed_at` | Composite primary key is `(entity_id, address_id, revision)`; each row is a complete immutable prior snapshot. |
| `crm_account_merge_history` | `id`, `entity_id BIGINT`, `source_account_id BIGINT`, `target_account_id BIGINT`, `merged_by VARCHAR(40)`, `merged_at` | At most one successful merge per source per entity. Source and target must differ and both belong to the entity. |

`viewer_entity_membership` was replaced by `persona_entity_membership` in
V01020; the migration preserves existing viewer grants and notification IDs.
It is not a current table. Flyway's schema-history table is managed by Flyway,
not by platform use cases.

CRM tables are created by V02001 and owned by `erp-crm`; entity authorization
and audit rows remain platform-owned. Timestamps on CRM history use the
database transaction clock. CRM credit and consent fields are illustrative
and are not integrated with accounting, outbound communications or sales
documents.
