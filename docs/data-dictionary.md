<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Platform, CRM, Catalog, Pricing, Accounting, Inventory, Procurement, Sales and Storefront data dictionary

AI-generated educational example. Not production software.

This describes the schema after platform migrations V01001–V01026, CRM
migrations V02001–V02002, Catalog migration V03001, Pricing migration V04001,
Accounting migration V05001, Inventory migrations V06001–V06003, Procurement
migrations V07001–V07003, Sales migrations V09001–V09005 and Storefront
migrations V21001–V21003. Each module owns and writes its listed tables; other
modules must use published APIs rather than writing them. See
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
| `fiscal_year` | `id`, `entity_id BIGINT`, `name VARCHAR(40)`, `starts_on DATE`, `ends_on DATE` | Name is unique per entity; inclusive start must not exceed end. The service serializes creation and rejects overlaps. Ranges are explicit and immutable through the API; gaps and entities without a configured year are valid. |
| `organization_unit` | `id`, `entity_id BIGINT`, `code VARCHAR(20)`, `name VARCHAR(120)`, `parent_id BIGINT` nullable, `active BOOLEAN` | Code is unique per entity. Composite parent foreign key confines the hierarchy to the entity; database rejects a self-parent and the service rejects longer cycles. Active defaults to true. |
| `platform_location` | `id`, `entity_id BIGINT`, `code VARCHAR(20)`, `name VARCHAR(120)`, `active BOOLEAN`, `unit_id BIGINT` nullable, `address VARCHAR(240)` | Code is unique per entity; composite unit foreign key requires the same entity. Active defaults to true and address to empty. Status and assignment are informational until stock integrations exist. |
| `local_attachment` | `id`, `entity_id BIGINT`, `filename VARCHAR(120)`, `content BLOB`, `byte_count INTEGER`, `actor_id VARCHAR(40)`, `created_at`, `archived BOOLEAN`, `location_id BIGINT` nullable | Byte count is 1–1,048,576; filename and content are validated by the service. Archived defaults to false. Composite location foreign key requires the same entity. The blob is stored in the database, not at a filename-derived path. |
| `configuration_snapshot_job` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `completed_at`, `open_periods BIGINT`, `active_locations BIGINT`, `inactive_locations BIGINT`, `active_units BIGINT`, `inactive_units BIGINT` | Completed counts are nonnegative historical values, not live totals. Indexed by entity and ID. |
| `configuration_readiness_job` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `completed_at`, `open_periods BIGINT`, `active_locations BIGINT`, `status VARCHAR(6)` | Counts are nonnegative. PASSED requires both counts positive; FAILED requires at least one zero. Indexed by entity and ID. |
| `job_execution_failure` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `job_type VARCHAR(30)`, `failed_at`, `failure_reference VARCHAR(36)` nullable | Actor references `local_persona`; job type is CONFIGURATION_SNAPSHOT or CONFIGURATION_READINESS. Diagnostic references are unique when present; legacy rows may have none. The record contains no exception details. |
| `platform_sample_marker` | `id INTEGER`, `entity_id BIGINT` | Primary key is constrained to 1; the entity reference is unique. The marker distinguishes the optional synthetic fixture from an unrelated entity using the same code. |
| `crm_account` | `id`, `entity_id BIGINT`, `reference VARCHAR(40)`, `name VARCHAR(120)`, `account_type VARCHAR(16)`, `parent_account_id BIGINT` nullable, `customer_identifier VARCHAR(40)` nullable, `supplier_identifier VARCHAR(40)` nullable, `credit_status VARCHAR(12)`, `marketing_consent BOOLEAN`, `merged_into_account_id BIGINT` nullable, `territory_id BIGINT` nullable, `created_at` | Reference and optional identifiers are unique per entity. Composite self-foreign keys constrain parent and merge target to the same entity; territory references a CRM territory in the same entity. Self-parent and self-merge are prohibited. Merged sources remain searchable; writes to them are rejected. |
| `crm_contact` | `id`, `entity_id BIGINT`, `account_id BIGINT`, `name VARCHAR(120)`, `title VARCHAR(80)`, `email VARCHAR(254)`, `phone VARCHAR(40)`, `marketing_consent BOOLEAN`, `created_at` | Composite account foreign key enforces entity ownership. Consent is a local flag; contact data is never sent. Merge reassigns the contact to the surviving account. |
| `crm_address` | `id`, `entity_id BIGINT`, `account_id BIGINT`, `address_type VARCHAR(8)`, `line1 VARCHAR(120)`, `line2 VARCHAR(120)`, `city VARCHAR(80)`, `region VARCHAR(80)`, `postal_code VARCHAR(20)`, `country_code CHAR(2)`, `revision INTEGER` | Address type is BILLING, SHIPPING or OTHER; revision starts at 1 and increments on material edits. Composite account foreign key enforces entity ownership. |
| `crm_address_history` | `entity_id BIGINT`, `address_id BIGINT`, `revision INTEGER`, prior `address_type`, `line1`, `line2`, `city`, `region`, `postal_code`, `country_code`, `changed_by VARCHAR(40)`, `changed_at` | Composite primary key is `(entity_id, address_id, revision)`; each row is a complete immutable prior snapshot. |
| `crm_account_merge_history` | `id`, `entity_id BIGINT`, `source_account_id BIGINT`, `target_account_id BIGINT`, `merged_by VARCHAR(40)`, `merged_at` | At most one successful merge per source per entity. Source and target must differ and both belong to the entity. |
| `crm_territory` | `id`, `entity_id BIGINT`, `reference VARCHAR(40)`, `name VARCHAR(120)`, `active BOOLEAN` | Reference is unique per entity. Only active territories may be newly assigned; deactivation does not erase existing assignments. |
| `crm_account_credit_history` | `entity_id BIGINT`, `account_id BIGINT`, `revision INTEGER`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, account_id, revision)`; V02002 seeds the current account state as revision 1. |
| `crm_account_territory_history` | `entity_id BIGINT`, `account_id BIGINT`, `revision INTEGER`, nullable `from_territory_id`, nullable `to_territory_id`, `changed_by`, `changed_at` | Composite key `(entity_id, account_id, revision)`; null denotes unassigned. Both optional territory references are constrained to the same entity. |
| `crm_territory_status_history` | `entity_id BIGINT`, `territory_id BIGINT`, `revision INTEGER`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, territory_id, revision)`; status is ACTIVE or INACTIVE. |
| `crm_lead` | `id`, `entity_id BIGINT`, `reference VARCHAR(40)`, `name VARCHAR(120)`, `organization_name VARCHAR(120)`, `account_type`, `email VARCHAR(254)`, `phone VARCHAR(40)`, `source VARCHAR(60)`, `status`, nullable `converted_account_id`, `created_at` | Reference is unique per entity. Status is NEW, QUALIFIED, DISQUALIFIED or CONVERTED. A converted lead must point to a same-entity account, and a lead can convert to only one account. |
| `crm_lead_status_history` | `entity_id BIGINT`, `lead_id BIGINT`, `revision INTEGER`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, lead_id, revision)`; ordered, append-only transition snapshots. |
| `crm_opportunity` | `id`, `entity_id BIGINT`, `account_id BIGINT`, `reference VARCHAR(40)`, `name VARCHAR(120)`, `estimated_value DECIMAL(19,2)`, `currency CHAR(3)`, `expected_close_date DATE`, `stage`, nullable `territory_id`, `created_at` | Reference is unique per entity; account and territory references are entity-constrained. Values are nonnegative and are illustrative only. Stage is PROSPECTING, QUALIFICATION, PROPOSAL, NEGOTIATION, WON or LOST. Territory is captured from the account at creation. |
| `crm_opportunity_stage_history` | `entity_id BIGINT`, `opportunity_id BIGINT`, `revision INTEGER`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, opportunity_id, revision)`; append-only stage transitions. |
| `crm_opportunity_revision` | `entity_id BIGINT`, `opportunity_id BIGINT`, `revision INTEGER`, `estimated_value DECIMAL(19,2)`, `expected_close_date DATE`, `changed_by`, `changed_at` | Composite key `(entity_id, opportunity_id, revision)`; each row is the complete previous estimate/date before a material amendment. |
| `crm_activity` | `id`, `entity_id BIGINT`, exactly one nullable `account_id`, `lead_id` or `opportunity_id`, `activity_type`, `subject VARCHAR(120)`, `details VARCHAR(1000)`, nullable `due_date` and `follow_up_date`, `status`, `created_by`, `created_at`, nullable `completed_at` | Composite foreign keys enforce same-entity ownership; a check constraint requires exactly one subject. Status is OPEN, COMPLETED or CANCELLED. COMPLETED requires a timestamp; communications are not sent. |
| `crm_activity_status_history` | `entity_id BIGINT`, `activity_id BIGINT`, `revision INTEGER`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, activity_id, revision)`; append-only status transitions. |
| `crm_campaign` | `id`, `entity_id BIGINT`, `reference VARCHAR(40)`, `name VARCHAR(120)`, nullable `target_account_type`, `status`, `created_at` | Reference is unique per entity. Status is DRAFT, ACTIVE or CLOSED; type filtering is optional. No external campaign or delivery exists. |
| `crm_campaign_member` | `entity_id BIGINT`, `campaign_id BIGINT`, `account_id BIGINT`, `account_reference VARCHAR(40)`, `account_name VARCHAR(120)`, `added_at` | Composite key `(entity_id, campaign_id, account_id)`; stores the consent-eligible account identity snapshot at activation. Merge may deduplicate membership while preserving the original snapshot values. |
| `crm_campaign_status_history` | `entity_id BIGINT`, `campaign_id BIGINT`, `revision INTEGER`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, campaign_id, revision)`; append-only lifecycle transitions. |
| `crm_account_note` | `id`, `entity_id BIGINT`, `account_id BIGINT`, `author_id VARCHAR(40)`, `note_text VARCHAR(2000)`, `created_at` | Account-scoped append-only notes; merge moves notes to the target account. |

`viewer_entity_membership` was replaced by `persona_entity_membership` in
V01020; the migration preserves existing viewer grants and notification IDs.
It is not a current table. Flyway's schema-history table is managed by Flyway,
not by platform use cases.

CRM tables are created by V02001–V02002 and owned by `erp-crm`; entity authorization
and audit rows remain platform-owned. Timestamps on CRM history use the
database transaction clock. CRM credit and consent fields are illustrative
and are not integrated with accounting, outbound communications or sales
documents. Lead conversion coordinates CRM account/contact APIs in one local
transaction and assigns an entity-unique customer identifier derived from the
lead ID. Campaign activation snapshots account-level consent; it performs
no communication. Opportunity outcomes do not create orders or financial
postings.

Catalog tables are created by V03001 and owned by `erp-catalog`:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `catalog_unit` | `id`, `entity_id`, `code VARCHAR(20)`, `name VARCHAR(80)`, `dimension VARCHAR(20)`, `factor_to_base DECIMAL(19,8)` | Code is entity-unique; factor must be positive. Factor expresses base units per configured unit. |
| `catalog_family` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(120)` | Code is unique per entity. |
| `catalog_category` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(120)`, nullable `parent_id` | Code is unique per entity; composite self-FK confines parent to same entity; self-parent is prohibited. |
| `catalog_attribute_definition` | `id`, `entity_id`, `family_id`, `code VARCHAR(30)`, `name VARCHAR(80)`, `required BOOLEAN`, `allowed_values VARCHAR(1000)` | Code unique within family; allowed values are comma-separated choices validated by the service. |
| `catalog_product` | `id`, `entity_id`, `family_id`, `category_id`, `base_unit_id`, `name VARCHAR(160)`, `description VARCHAR(2000)`, `created_by`, `created_at` | Family, category and base-unit FKs include entity ID. |
| `catalog_sku` | `id`, `entity_id`, `product_id`, `sku VARCHAR(40)`, `variant_key VARCHAR(500)`, `variant_name VARCHAR(160)`, `unit_id`, `tracking_policy`, `lifecycle`, dimensions and weight `DECIMAL(12,3)`, `created_at` | SKU is entity-unique; canonical variant key unique per product; lifecycle is DRAFT/ACTIVE/INACTIVE/DISCONTINUED; dimensions are nonnegative; all FKs are entity-scoped. |
| `catalog_sku_attribute` | `entity_id`, `sku_id`, `attribute_id`, `attribute_value VARCHAR(500)` | Composite primary key ensures one value per defined attribute and SKU; both FKs enforce entity ownership. |
| `catalog_sku_lifecycle_history` | `entity_id`, `sku_id`, `revision`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, sku_id, revision)`; append-only transition snapshots through the API. |
| `catalog_packaging` | `id`, `entity_id`, `sku_id`, `code VARCHAR(30)`, `name VARCHAR(100)`, `units_per_package DECIMAL(19,6)`, nullable `barcode VARCHAR(80)`, packaging dimensions and weight | Code unique per SKU; non-null barcode unique across the entity; positive base-unit quantity; initial SKU barcode is kept on the `EA` package. |
| `catalog_relationship` | `id`, `entity_id`, `source_sku_id`, `target_sku_id`, `relationship_type`, nullable `component_quantity DECIMAL(19,6)`, `note VARCHAR(500)`, `created_by`, `created_at` | Unique by entity/source/target/type; self-relations prohibited; bundle quantity is positive and required only for BUNDLE_COMPONENT; both SKU FKs are entity-scoped. |
| `catalog_publication` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(120)`, `channel`, `status`, `created_by`, `created_at` | Code is unique per entity; channels B2B/B2C/WHOLESALE/REPAIR; states DRAFT/ACTIVE/CLOSED. |
| `catalog_publication_sku` | `entity_id`, `publication_id`, `sku_id`, `included_by`, `included_at` | Composite primary key prevents duplicate inclusion; publication and SKU FKs are same-entity. |
| `catalog_publication_history` | `entity_id`, `publication_id`, `revision`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, publication_id, revision)`; append-only status snapshots. |
| `catalog_sku_image` | `entity_id`, `sku_id`, `filename VARCHAR(120)`, `media_type VARCHAR(40)`, `content BLOB`, `byte_count`, `changed_by`, `changed_at` | One image per SKU; media type is allowlisted; byte count is 1–1,048,576; image FK is same-entity. |

Catalog uses the platform `legal_entity` key but never modifies platform-owned
tables. Optional barcodes are stored on packaging records so the generated
`EA` each-package can carry the initial SKU barcode and uniqueness can be
enforced uniformly across package levels. The service also validates product
variant keys, relationship cycles and lifecycle transitions; those rules are
not fully expressible as SQL constraints. The public `productBaseUnit` read
returns the unit referenced by `catalog_product.base_unit_id`; consumers use
`convertQuantity` rather than reading Catalog-owned tables.

Pricing tables are created by V04001 and owned by `erp-pricing`:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `pricing_price_book` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(120)`, `channel`, `currency CHAR(3)`, nullable `customer_account_id`, `markup_percent DECIMAL(7,4)`, `status`, `created_by`, `created_at` | Code is unique per entity; channel is B2B/B2C/WHOLESALE/REPAIR; currency is EUR/GBP/USD; markup is 0–500%; state is DRAFT/ACTIVE/CLOSED. Optional customer ID is CRM-owned and checked through its API. |
| `pricing_tax_category` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(100)` | Code is unique per entity. V04001 seeds STANDARD and ZERO categories for entity 1. |
| `pricing_price_book_item` | `entity_id`, `price_book_id`, `sku_id`, `unit_price DECIMAL(19,4)`, `tax_category_id` | Composite key `(entity_id, price_book_id, sku_id)`; book and tax category are same-entity foreign keys. SKU ID is Catalog-owned and checked through its API. |
| `pricing_volume_tier` | `entity_id`, `price_book_id`, `sku_id`, `minimum_quantity DECIMAL(19,6)`, `unit_price DECIMAL(19,4)` | Composite primary/foreign key requires an existing same-book item; minimum quantity is positive and unique for that SKU/book. |
| `pricing_price_book_status_history` | `entity_id`, `price_book_id`, `revision`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, price_book_id, revision)`; stores the initial DRAFT state and immutable transitions through the service. |
| `pricing_promotion` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(120)`, nullable `sku_id`, `discount_kind`, `discount_value DECIMAL(19,4)`, `priority`, `stackable`, `starts_on`, `ends_on`, `status`, `created_by`, `created_at` | Code is unique per entity; optional SKU is a Catalog API reference. Effective dates are inclusive. Discount kind is PERCENT or FIXED; state is DRAFT/ACTIVE/CLOSED. |
| `pricing_promotion_status_history` | `entity_id`, `promotion_id`, `revision`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, promotion_id, revision)`; stores immutable lifecycle transitions. |
| `pricing_coupon` | `id`, `entity_id`, `code VARCHAR(30)`, `name VARCHAR(120)`, `discount_kind`, `discount_value DECIMAL(19,4)`, `starts_on`, `ends_on`, `status`, `created_by`, `created_at` | Code is unique per entity; effective dates are inclusive; discount kind is PERCENT or FIXED and state is DRAFT/ACTIVE/CLOSED. |
| `pricing_coupon_status_history` | `entity_id`, `coupon_id`, `revision`, nullable `from_status`, `to_status`, `changed_by`, `changed_at` | Composite key `(entity_id, coupon_id, revision)`; stores immutable lifecycle transitions. |
| `pricing_contract_price` | `id`, `entity_id`, `account_id`, `sku_id`, `unit_price DECIMAL(19,4)`, `starts_on`, `ends_on`, `created_by`, `created_at` | Account/SKU IDs are public CRM/Catalog references. The service rejects overlapping ranges for the same account/SKU; each row is an immutable price snapshot. |
| `pricing_tax_rule` | `id`, `entity_id`, `tax_category_id`, `rate_percent DECIMAL(7,4)`, `inclusive`, `starts_on`, `ends_on`, `created_by`, `created_at` | Rate is 0–100%; category foreign key is same-entity. Effective ranges may not overlap per category. |
| `pricing_fx_rate` | `id`, `entity_id`, `source_currency CHAR(3)`, `target_currency CHAR(3)`, `as_of`, `rate DECIMAL(19,8)`, `created_by`, `created_at` | One explicit positive rate per entity/pair/date; supported currencies are EUR/GBP/USD and must differ. Rates are historical observations, not live provider data. |
| `pricing_shipping_rule` | `id`, `entity_id`, `channel`, `country_code CHAR(2)`, `currency CHAR(3)`, `flat_fee DECIMAL(19,2)`, `per_gram DECIMAL(19,6)`, nullable `free_over DECIMAL(19,2)`, `tax_category_id` | Unique per entity/channel/country/currency; nonnegative amounts; tax category foreign key is same-entity. A save replaces the estimate for that scope. |

Pricing is entity-scoped and writes only its owned tables. Customer, account and
SKU references are validated through CRM and Catalog public APIs; pricing does
not write those modules' records. Quote simulations are transient calculations:
there is no quote table, lifecycle, stock or posting effect. Seeded FX and
shipping values are illustrative only. Application validation and transaction
rules are documented by PR-001–PR-010 in the business-rule matrix.

Accounting tables are created by V05001 and owned by `erp-accounting`:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `accounting_account` | `id`, `entity_id`, `code VARCHAR(20)`, `name VARCHAR(120)`, `account_type`, nullable `parent_id`, `active`, `created_by`, `created_at` | Code is unique per entity; types are ASSET, LIABILITY, EQUITY, REVENUE and EXPENSE. Composite self-FK confines parent accounts to the entity. |
| `accounting_cost_center` | `id`, `entity_id`, `code VARCHAR(20)`, `name VARCHAR(120)`, `active`, `created_by`, `created_at` | Code is unique per entity; optional journal-line dimension. |
| `accounting_journal` | `id`, `entity_id`, `reference VARCHAR(30)`, `source_type VARCHAR(30)`, `source_reference VARCHAR(80)`, `journal_date`, `description VARCHAR(240)`, `currency CHAR(3)`, `status`, nullable reversal links, creation/posting actors and timestamps | Entity/reference and entity/source/type pairs are unique. States are DRAFT, POSTED, REVERSED and CANCELLED. Reversal links are entity-constrained; posted lines are immutable through the service. |
| `accounting_journal_line` | `entity_id`, `journal_id`, `line_number`, `account_id`, account code/name snapshots, `debit DECIMAL(19,2)`, `credit DECIMAL(19,2)`, nullable `cost_center_id`/code snapshot, `memo VARCHAR(240)` | Composite primary/foreign keys enforce same-entity journal, account and dimension references. Exactly one side is positive. Code/name snapshots preserve the historical label. |
| `accounting_journal_status_history` | `entity_id`, `journal_id`, `revision`, nullable `from_status`, `to_status`, `changed_by`, `changed_at`, `reason VARCHAR(240)` | Composite key `(entity_id, journal_id, revision)`; stores immutable lifecycle history through the service. |
| `accounting_period_close` | `entity_id`, `fiscal_period_id`, `closed`, `reason`, `changed_by`, `changed_at` | One reopenable accounting overlay per platform fiscal period/entity. It does not change Platform's irreversible period status. |
| `accounting_period_close_history` | `entity_id`, `fiscal_period_id`, `revision`, `closed`, `reason`, `changed_by`, `changed_at` | Composite key records every close/reopen revision. |
| `accounting_recurring_accrual` | `id`, `entity_id`, `code VARCHAR(30)`, `description VARCHAR(240)`, debit/credit account IDs, `amount DECIMAL(19,2)`, `interval_months`, `next_date`, `active`, creator and timestamp | Code is entity-unique, accounts are entity-constrained and distinct, amount is positive and cadence is one or three months. Generation creates a draft and advances the date atomically. |
| `accounting_consolidation_worksheet` | `id`, `owner_entity_id`, `group_currency CHAR(3)`, `as_of`, `created_by`, `created_at` | Entity/currency/date snapshot; not a posted ledger or statutory group statement. |
| `accounting_consolidation_member` | `owner_entity_id`, `worksheet_id`, `source_entity_id`, `rate_to_group DECIMAL(19,8)`, `source_currency CHAR(3)` | Composite key per worksheet/source; rates must be positive; foreign keys bind worksheet and source entity. |
| `accounting_consolidation_line` | `owner_entity_id`, `worksheet_id`, `line_number`, `source_entity_id`, account code/name, `debit DECIMAL(19,2)`, `credit DECIMAL(19,2)`, `elimination`, `memo VARCHAR(240)` | Worksheet-owned snapshot rows; a balanced elimination pair is stored as two non-posting rows. |

Accounting owns only these accounting tables and appends audit events through
Platform's public API in the same transaction. Seeded entity 1 has a compact
chart and a GENERAL cost center. No other module writes accounting records
until public source contracts are integrated by workflow in prompt 23.
Journal input rejects overprecision instead of rounding; report translation
is the sole operation that rounds per-line results, to cents HALF_UP.

Inventory tables are created by V06001 and owned by `erp-inventory`. V06002 appends
`inventory_balance.quality_held` (check `reserved + quality_held <= on_hand`) and the
`inventory_quality_hold` and append-only `inventory_quality_hold_event` tables.
V06003 adds WIP source-line provenance without backfilling existing issue lines;
an absent provenance row is classified as `UNKNOWN`:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `inventory_warehouse` | `id`, `entity_id`, `code VARCHAR(20)`, `name VARCHAR(120)`, nullable `platform_location_id`, `active`, `created_by`, `created_at` | Code is unique per entity; active defaults true. Optional Platform location is validated through the public API. |
| `inventory_bin` | `id`, `entity_id`, `warehouse_id`, `code VARCHAR(20)`, `name VARCHAR(120)`, `active`, creator and timestamp | Code is unique within its entity/warehouse; composite FK confines warehouse to its entity. |
| `inventory_sku_snapshot` | `entity_id`, `sku_id`, `sku_code`, `product_name`, `unit_code`, `tracking_policy`, `lifecycle`, `updated_at` | Composite key `(entity_id, sku_id)`; stores the Catalog identity used by inventory history. Policies are BULK, LOT or SERIAL. |
| `inventory_batch` | `id`, `entity_id`, `sku_id`, `batch_code`, `tracking_policy`, nullable `expires_on`/`serial_code`, `last_unit_cost`, `created_at` | Batch code and serial are unique per entity/SKU. Serial batches use serial as batch code; BULK uses `@BULK`. |
| `inventory_serial_state` | `entity_id`, `sku_id`, `batch_id`, `serial_code`, `status`, nullable `current_bin_id`, `last_movement_date`, `last_reference` | Composite batch and bin FKs enforce entity scope; states are AVAILABLE, RESERVED, IN_TRANSIT, ISSUED, SCRAPPED or MISSING. |
| `inventory_balance` | `entity_id`, `bin_id`, `sku_id`, `batch_id`, `on_hand DECIMAL(19,6)`, `reserved DECIMAL(19,6)` | Composite primary key per entity/bin/SKU/batch; checks require nonnegative quantities and reserved ≤ on-hand. Available is derived as on-hand minus reserved. |
| `inventory_fifo_layer` | `id`, entity/bin/SKU/batch, nullable source movement/line, `received_at`, `quantity_received`, `quantity_remaining DECIMAL(19,6)`, `value_remaining DECIMAL(19,2)`, `unit_cost DECIMAL(19,6)` | FK requires a matching balance; FIFO index orders by entity/bin/SKU/received time/ID. Remaining value is tracked separately to preserve partial-layer rounding. |
| `inventory_movement` | `id`, `entity_id`, `reference`, `source_type`, `source_reference`, `movement_date`, `status`, `description`, `created_by`, `created_at` | Entity/reference and entity/source/type are unique. Status is always POSTED; movement history is immutable through the service. |
| `inventory_movement_line` | entity/movement/line, SKU and name snapshots, `unit_code`, nullable from/to bins, batch/serial snapshots, `quantity DECIMAL(19,6)`, `unit_cost DECIMAL(19,6)`, `extended_cost DECIMAL(19,2)`, memo and optional source issue line | Composite FKs constrain movement, batch and bins to the entity. At least one movement direction is required. |
| `inventory_receipt`, `inventory_receipt_line`, `inventory_receipt_serial` | Receipt header, line-level Catalog snapshots, entered/base quantities, unit cost, optional lot/expiry and serial numbers | Receipt reference is unique per entity. Header states are DRAFT, POSTED or CANCELLED; composite keys keep lines/serials with their receipt. |
| `inventory_reservation`, `inventory_reservation_allocation` | Reservation identity/status and SKU snapshot; per-line exact bin/batch allocation and quantity | Reference is unique per entity; allocations point to the entity-owned reservation and balance. States are ACTIVE, RELEASED or FULFILLED. |
| `inventory_transfer`, `inventory_transfer_line`, `inventory_transfer_allocation` | Transfer header, SKU/quantity snapshots and dispatched FIFO batch, quantity and cost allocations | Reference is unique per entity; source and destination bins must differ. States are DRAFT, DISPATCHED, RECEIVED or CANCELLED. |
| `inventory_count`, `inventory_count_line` | Count header and per-SKU/batch expected and nullable counted quantities | Reference is unique per entity; one line per SKU/batch. States are DRAFT, POSTED or CANCELLED. |
| `inventory_reorder_point` | `entity_id`, `bin_id`, `sku_id`, `threshold DECIMAL(19,6)`, actor and change time | Composite primary key per bin/SKU; threshold is nonnegative. |
| `inventory_return` | `id`, `entity_id`, `reference`, issue movement/line, `quantity DECIMAL(19,6)`, `restockable`, `wip_linked BOOLEAN`, creator and timestamp | Reference is unique per entity; composite FK requires an existing movement line. `wip_linked` defaults false and distinguishes Workflow-authorized returns from ordinary customer returns; each path applies its own source-line rules. |
| `inventory_wip_disposition_state` | entity/issue movement/line key, `source_classification`, nullable work-order/run/material-line/Workflow-event IDs, `cumulative_quantity DECIMAL(19,6)`, `cumulative_source_cost DECIMAL(19,2)`, creator/updater and timestamps | Composite FK binds to the Inventory movement line. `LINKED` requires complete positive Workflow IDs; `VERIFIED_UNLINKED` and `UNKNOWN` carry none. New issue/fulfilled-reservation lines start verified-unlinked; no row means unknown. |
| `inventory_wip_disposition_event` | entity/issue movement/line, `sequence_number`, `workflow_event_id`, `kind`, `request_hash`, `quantity DECIMAL(19,6)`, `allocated_source_cost DECIMAL(19,2)`, cumulative quantity/cost, `outcome`, nullable physical `movement_id`, actor and recorded time | Append-only source-line event stream. One Workflow event may cover multiple source lines; the composite identity makes retries source-line scoped. Production and WIP returns share the state row's cumulative totals; only returns link to a physical return movement. |
| `inventory_document_history` | entity/document type/document ID/revision, nullable prior status, new status, actor, time and reason | Composite key per document/revision; types are RECEIPT, TRANSFER, COUNT or RESERVATION. |

Inventory owns only these tables and calls public Platform and Catalog
contracts for authorization, audit, location and SKU/unit data. It does not
write Catalog, Accounting or Platform tables. Physical quantity and FIFO
valuation are independent from general-ledger posting; workflow prompt 23 is
the future boundary for accounting and commercial source-document effects.
All quantities are stored in the Catalog SKU base unit with six decimal
places; per-layer value is rounded to cents HALF_UP.

Procurement tables are created by V07001 and extended by V07002 and V07003; they are owned by `erp-procurement`:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `procurement_settings` | `entity_id`, `approval_limit DECIMAL(19,2)`, `over_receipt_percent DECIMAL(5,2)`, `updated_by`, `updated_at` | One row per entity; limits and tolerance are nonnegative and tolerance is at most 100. Defaults are applied by the service when no row exists. |
| `procurement_supplier_control` | `entity_id`, `supplier_id`, `blocked BOOLEAN`, `reason VARCHAR(240)`, `updated_by`, `updated_at` | Composite primary/foreign key to the same-entity CRM account. Missing row means eligible; each actual block/unblock change has Procurement history and a Platform audit event. |
| `procurement_supplier_contract` | `id`, `entity_id`, `supplier_id`, `supplier_name VARCHAR(120)`, `reference VARCHAR(40)`, `currency CHAR(3)`, `starts_on`, `ends_on`, `status`, `created_by`, `created_at` | Reference is unique per entity; supplier FK is entity-scoped; date order is checked; status is DRAFT/ACTIVE/CLOSED. Supplier name is a historical snapshot. |
| `procurement_supplier_catalog` | `id`, `entity_id`, `supplier_id`, `supplier_name`, `sku_id`, `sku_code VARCHAR(40)`, `description VARCHAR(160)`, `supplier_item_code VARCHAR(60)`, `unit_code VARCHAR(20)`, `unit_price DECIMAL(19,4)`, `currency CHAR(3)`, `lead_days INTEGER`, creator and time | One row per entity/supplier/SKU; supplier item code is unique per supplier. CRM and Catalog references are validated through public contracts; identity labels are stored as snapshots. |
| `procurement_requisition` | `id`, `entity_id`, `reference VARCHAR(40)`, `required_by`, `currency`, `functional_currency`, `functional_amount DECIMAL(19,2)`, `approval_fx_rate DECIMAL(19,8)`, `status`, `decision_note`, creator and time | Reference is entity-unique; amount is nonnegative, FX is positive, states are DRAFT/SUBMITTED/APPROVED/REJECTED/CANCELLED. Submission captures functional amount and FX. |
| `procurement_requisition_line` | `entity_id`, `requisition_id`, `line_number`, `sku_id`, `sku_code`, `description`, `quantity DECIMAL(19,6)`, `unit_code`, `estimated_unit_price DECIMAL(19,4)`, `approved_quantity DECIMAL(19,6)` | Composite primary/foreign key binds line to its requisition; line number is positive, quantity positive, prices/approved quantity nonnegative. Catalog identity is captured as a snapshot. |
| `procurement_rfq` | `id`, `entity_id`, `reference VARCHAR(40)`, `requisition_id`, `closes_on`, `status`, creator and time | Reference is entity-unique; requisition FK is entity-scoped; status is DRAFT/OPEN/AWARDED/CLOSED. |
| `procurement_rfq_supplier` | `entity_id`, `rfq_id`, `supplier_id`, `supplier_name VARCHAR(120)` | Composite primary key permits one invitation per supplier/RFQ; composite FKs bind RFQ and supplier to the same entity. Name is an invitation-time snapshot. |
| `procurement_bid` | `id`, `entity_id`, `rfq_id`, `supplier_id`, `supplier_name`, `currency`, `valid_through`, `status`, `total DECIMAL(19,2)`, submitter and time | One bid per invited supplier/RFQ; composite foreign key requires an invitation. Status is SUBMITTED/SELECTED/NOT_SELECTED/WITHDRAWN. |
| `procurement_bid_line` | `entity_id`, `bid_id`, `line_number`, `sku_id`, `sku_code`, `quantity DECIMAL(19,6)`, `unit_code`, `unit_price DECIMAL(19,4)`, `line_total DECIMAL(19,2)` | Composite primary/foreign key binds lines to bid; quantity and price are positive/nonnegative. SKU, quantities, units and quoted prices are immutable bid snapshots. |
| `procurement_sourcing_decision` | `id`, `entity_id`, `rfq_id`, `bid_id`, `supplier_id`, `supplier_name`, `quoted_total DECIMAL(19,2)`, `rationale`, decision actor and time | One award per RFQ; composite FKs constrain RFQ, bid and CRM supplier to the entity. The decision retains the selected supplier/price snapshot. |
| `procurement_purchase_order` | `id`, `entity_id`, `reference VARCHAR(40)`, `supplier_id`, `supplier_name`, `currency`, `order_date`, nullable `requisition_id`/`rfq_id`/`bid_id`, `functional_currency`, `functional_amount DECIMAL(19,2)`, `approval_fx_rate DECIMAL(19,8)`, `status`, creator and time | Reference is entity-unique; optional source documents and supplier are entity-constrained. States are DRAFT/SUBMITTED/APPROVED/REJECTED/ACKNOWLEDGED/PARTIALLY_RECEIVED/RECEIVED/CANCELLED. |
| `procurement_purchase_order_line` | `entity_id`, `purchase_order_id`, `line_number`, SKU/code/description snapshots, `ordered_quantity`, `received_quantity`, `returned_quantity`, `cancelled_quantity DECIMAL(19,6)`, `unit_code`, `unit_price DECIMAL(19,4)`, `landed_cost_estimate DECIMAL(19,2)`, `landed_cost_basis` | Composite primary/foreign key binds to order; quantities are nonnegative, ordered quantity positive, cancellation cannot exceed ordered quantity. `outstanding = ordered - received - cancelled`; returned quantity is separately tracked and does not reopen a commitment. |
| `procurement_order_amendment` | `id`, `entity_id`, `purchase_order_id`, `line_number`, old/new quantity and unit price, `reason VARCHAR(240)`, actor and time | Composite foreign key binds to the amended order line; records each previous and replacement snapshot. |
| `procurement_supplier_acknowledgment` | `entity_id`, `purchase_order_id`, `supplier_reference VARCHAR(60)`, `acknowledged_on`, `acknowledged_by` | One acknowledgment per order, keyed by entity/order. |
| `procurement_receipt` | `id`, `entity_id`, `purchase_order_id`, `source_key VARCHAR(80)`, `reference VARCHAR(40)`, `received_on`, `status`, creator and time | Source key and reference are entity-unique; order FK is entity-scoped. The source key makes receipt retries idempotent when payloads match. |
| `procurement_receipt_line` | `entity_id`, `receipt_id`, `purchase_order_id`, `line_number`, `order_line_number`, `sku_id`, `sku_code`, `quantity DECIMAL(19,6)`, `unit_code`, `lot_code`, `supplier_serial`, nullable `source_currency CHAR(3)`, `source_unit_price DECIMAL(19,4)`, `source_extension DECIMAL(19,2)`, `valuation_status` | Composite keys bind to receipt, order and order line in the same entity. New lines snapshot current PO price/currency and per-line rounded source extension. `AVAILABLE` means source currency equals entity functional currency; `HELD` means foreign currency; legacy rows remain `UNAVAILABLE` with null amounts and are never backfilled. |
| `procurement_supplier_return` | `id`, `entity_id`, `reference VARCHAR(40)`, `receipt_id`, `line_number`, `quantity DECIMAL(19,6)`, `returned_on`, `reason`, `status`, creator and time | Reference is entity-unique; composite FK binds return to a recorded receipt line. Service caps net returns per receipt line; the original row is never edited or deleted. |
| `procurement_supplier_return_reversal` | `id`, `entity_id`, `supplier_return_id`, `reference VARCHAR(40)`, `reversed_on`, `reason VARCHAR(240)`, `created_by`, `created_at` | Unique `(entity_id, reference)` and `(entity_id, supplier_return_id)`; composite FK binds reversal to one same-entity return. Append-only reversal makes the original return read as `REVERSED` and restores net returned quantity once; no Inventory or journal write. |
| `procurement_supplier_rating` | `id`, `entity_id`, `supplier_id`, `rated_on`, delivery/quality/service scores, `weighted_score DECIMAL(4,2)`, `note`, `rated_by`, `created_at` | Same-entity CRM supplier FK; each score and weighted value is constrained to 1–5. Ratings are append-only observations. |
| `procurement_history` | `id`, `entity_id`, `document_type VARCHAR(24)`, `document_id`, `status VARCHAR(20)`, `note VARCHAR(240)`, `changed_by`, `changed_at` | Indexed by entity/type/document/ID; stores append-only status and decision notes for supplier controls, contracts, requisitions, RFQs, bids, orders, receipts and returns, including `REVERSED` return events. |

Procurement writes only its owned tables and calls public Platform, CRM,
Catalog and Pricing contracts for access, audit, supplier/SKU identity, unit
conversion, entity currency and explicit FX observations. The receipt and
return tables are purchasing facts only; neither table posts to Inventory or
Accounting. Workflow prompt 23 is the integration boundary for those effects.

Quotations tables are created by V08001 and extended by V08002; they are owned by `erp-quotations`:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `quotation_settings` | `entity_id`, `discount_approval_percent DECIMAL(5,2)`, `minimum_margin_percent DECIMAL(5,2)`, updater and time | One row per entity; discount is 0–100%, margin floor −100–100%; service defaults are 10% and 15%. |
| `quotation_quote` | `id`, `entity_id`, `reference VARCHAR(40)`, `account_id`, `account_name VARCHAR(120)`, `current_revision`, creator and time | Reference is entity-unique; current revision points to the active immutable revision. Account identity is validated through CRM and name is captured as a snapshot. |
| `quotation_revision` | entity/quote/revision key, status, `valid_through`, `price_book_id`, `currency CHAR(3)`, `country_code CHAR(2)`, selected alternative, `credit_status`, subtotal/discount/net/tax/required total/cost/margin snapshots, decision note, actor and time | Revision number is positive; V08001 status constraint remains unchanged. The service projects `CANCELLED` for the current revision when a cancellation record exists; prior revision statuses remain unchanged. Composite FK binds to the quote. `valid_through` is inclusive. |
| `quotation_line` | entity/quote/revision/line key, alternative identity, `sku_id`, `sku_code`, description, quantity `DECIMAL(19,6)`, unit, optional flag, lead estimate, estimated cost `DECIMAL(19,4)`, subtotal/discount/net/tax/gross, tax category and inclusive flag | Composite FK binds to the revision; quantities are positive, lead days 0–3650, costs and line monetary values nonnegative. Catalog and Pricing values are historical snapshots. |
| `quotation_alternative` | entity/quote/revision/alternative key, name, subtotal, discount, discount percent, net, tax, required total, estimated cost and margin | Composite FK binds to revision. Summaries include required lines only; optional-line amounts remain on detail lines. |
| `quotation_acceptance` | entity/quote key, accepted revision, alternative, `accepted_total`, actor and time | One immutable acceptance per quote; composite FK binds to revision. |
| `quotation_acceptance_line` | entity/quote/line key, SKU identity/description snapshot, accepted quantity, unit, unit price and gross amount | Foreign key binds to acceptance; includes required lines and only selected optional lines. |
| `quotation_cancellation` | entity/quote key, current `revision_number`, `cancelled_on`, `reason VARCHAR(240)`, `cancelled_by`, `cancelled_at` | One record per quote; composite FK binds to the cancelled revision. The row represents the quote-level terminal cancellation state and is created with lifecycle history and Platform audit in one transaction. |
| `quotation_conversion` | `id`, `entity_id`, `quote_id`, `revision_number`, `reference VARCHAR(40)`, status, creator and time | Reference is entity-unique; status is ELIGIBLE; composite FK binds to the accepted revision. No Sales order or Inventory reservation is represented. |
| `quotation_conversion_line` | entity/conversion/line key, SKU code, quantity, unit, unit price and allocated gross amount | Composite FK binds to conversion; positive quantity. Accepted quantities and amounts are only partially allocated by the service. |
| `quotation_history` | `id`, entity, quote, revision, status, note, actor and time | Indexed by entity/quote/ID; append-only lifecycle history through the service, including `CANCELLED`. |

Quotations writes only its owned tables and uses public Platform, CRM,
Catalog and Pricing contracts. It does not write Inventory, Accounting or
Sales tables; conversion eligibility is a safe intermediate workflow.

Sales tables are created by V09001 and extended by V09002–V09005; they are
owned by `erp-sales`. V09002 adds the `CHECKOUT` source type and persisted source
snapshots; V09003 adds append-only customer commitment events and line snapshots
without backfilling legacy orders; V09004 adds optional base-unit snapshots and
leaves existing rows unconverted; V09005 adds stable promise-evidence watermarks
and short-lived snapshot tokens while leaving legacy watermark values at zero.
No migration rewrites an earlier version.

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `sales_settings` | `entity_id`, `commission_rate DECIMAL(7,3)`, updater and time | One entity row; estimate rate is 0–30% and defaults to 5%. |
| `sales_order` | `id`, `entity_id`, `reference`, payload hash, account ID/reference/name snapshot, status, currency, date, price book ID, source type (`DIRECT`, `QUOTE` or `CHECKOUT`), optional quote/revision/conversion IDs, credit status/hold reason, representative, commission rate/estimate, `promise_evidence_watermark`, creator and time | Reference is entity-unique; quote conversion can be used once; a `CHECKOUT` order has no quotation identity and has one linked `sales_order_checkout_source` row. New order watermark is assigned transactionally; legacy orders remain zero. Foreign business records are read through public APIs. Status is derived from credit and line quantities. |
| `sales_order_line` | entity/order/line key, SKU ID/code/description/unit snapshot, original and current ordered quantities, reserved/shipped/cancelled/returned/invoiced quantities, unit price, subtotal/discount/net/tax/gross, tax category/rate/inclusive flag, price source/reason and optional quote-line number | Quantity checks enforce reserved + shipped + cancelled ≤ ordered, returned ≤ shipped, invoiced ≤ shipped. Values are order-time commercial snapshots. |
| `sales_order_amendment` | `id`, entity/order/line, prior/new quantity, unit price, net and tax snapshots, reason, actor and time | Append-only history of permitted pre-shipment amendments. |
| `sales_order_reservation` | `id`, entity/order/line, request key/hash, Inventory reservation ID, quantity, status, fulfillment key/movement ID and time | Entity/request and Inventory reservation are unique. Hash binds retry to order, line, quantity, date, lot and serial. Fulfilled rows require a unique key and Inventory movement ID. |
| `sales_return_authorization` | `id`, entity/order, reference, source key/payload hash, status, reason/decision reason, creator and time | Entity/reference and source key are unique; status is REQUESTED, APPROVED or REJECTED. Approval has no stock or financial effect. |
| `sales_return_line` | entity/return/order/line keys, authorized and previously authorized quantities | Positive quantity; composite foreign keys bind the authorization and source order line. |
| `sales_order_history` | `id`, entity/order, from/to status, note, actor and time | Append-only order lifecycle and amendment event log, indexed by entity/order/ID. |
| `sales_return_history` | `id`, entity/return, from/to status, note, actor and time | Append-only return lifecycle event log, indexed by entity/return/ID. |
| `sales_invoice_allocation` | `id`, entity, Receivables source key, order/line, quantity, allocator and time | Entity/source/order/line unique; allocated quantity cannot exceed shipped less already invoiced through the service. It is an allocation record, not an invoice. |
| `sales_order_checkout_source` | entity/order key, unique `source_checkout_id`, `source_actor_id`, version, CRM account/reference/name, price-book/date, source/target/functional currencies, captured FX rate/date, bill-to/ship-to identity/revision/value snapshots, shipping option and source/target amounts/tax evidence, source/target merchandise totals and total | Composite order FK and unique `(entity_id, source_checkout_id)` make one immutable checkout source produce at most one Sales order. A check requires target currency to equal functional currency and consistent same-/foreign-currency FX evidence. CRM/Storefront tables are not referenced. |
| `sales_order_checkout_source_line` | entity/order/line key, source SKU/code/description/unit/quantity, source base/effective price, subtotal, promotion/coupon/combined discounts, source net/tax/gross, target base/effective price, subtotal/discount, captured tax category/rule/rate/inclusive flag and applied codes | Composite FK to the same-entity Sales order line. The order line retains target net/tax/gross and unit price; this extension preserves the complete source's additional commercial evidence. |
| `sales_order_commitment_event` | `id`, `entity_id`, `order_id`, event type, `promise_evidence_watermark`, nullable amendment revision/prior event ID, entity request key and SHA-256 payload hash, customer-accepted and Sales-recorded instants, promised date, captured entity time zone, effective flag and actor | Append-only PROMISE/AMENDMENT/CUSTOMER_CANCELLATION events. Entity/request is unique; amendment revision is unique per order; composite FKs bind the order and prior event to the same entity and order. Sales captures the current instant from its trusted `Clock`; callers cannot supply or backdate it. Legacy events remain at watermark zero. |
| `sales_order_commitment_line` | entity/order/event/line key, SKU ID/code/description snapshot, promised quantity `DECIMAL(19,6)`, unit code, nullable Catalog base quantity `DECIMAL(19,6)` and base-unit code | Composite FKs bind the event and current order line to the same entity/order; quantity is nonnegative. PROMISE and AMENDMENT events capture a complete line snapshot. V09004 leaves both base fields null when no Catalog conversion was available and does not backfill earlier events. |
| `sales_order_customer_cancellation_line` | entity/order/event/line key, SKU ID/code/description snapshot, customer-cancelled quantity `DECIMAL(19,6)`, unit code, nullable Catalog base quantity `DECIMAL(19,6)` and base-unit code | Composite FKs bind the cancellation event and order line to the same entity/order; quantity is positive. Accepted cancellation evidence never changes Sales line quantities or order status. Both base fields are null when no Catalog conversion was available. |
| `sales_order_promise_evidence_watermark` | singleton `id = 1`, transaction-serialized `sequence_value BIGINT` | Each new order or commitment event increments and records the value in its write transaction; the row lock orders visible snapshots against in-flight and later writes. |
| `sales_order_promise_evidence_snapshot` | UUID `token`, `entity_id`, `actor_id`, `actor_role`, inclusive `as_of TIMESTAMP(9)`, captured watermark, issue and expiry instants | Binds a bounded evidence traversal to one actor, entity and exact cutoff for 30 minutes. New snapshots remove expired tokens; tokens are not authorization substitutes and each continuation rechecks entity access. |

Sales writes only its owned tables. `searchOrderPromiseEvidence` pages immutable
order and commitment snapshots as of the order creation and event acceptance/
recording cutoff, producing `NO_PROMISE` when no event is visible. Its token
watermark prevents row shifts between pages while new orders or events commit;
no cross-module tables are queried. Customer commitments are explicit, simulated
in-app acceptance events; no external document reference is recorded and no
commitment is inferred from old orders. Customer, Catalog SKU, Pricing and accepted
quotation snapshots are obtained through public module APIs; checkout snapshots
arrive through the public source DTO and are never loaded from Storefront
tables. Inventory owns
reservations and stock movements; Sales persists the cross-reference and
reconciles order quantities in the same local transaction. No Sales table
posts to Accounting or replaces a Receivables invoice.

Storefront tables are created by V21001 and extended by V21002 and V21003;
`erp-storefront` owns every listed table. V21002 adds the source price-book
currency to prior checkout rows using the corresponding Pricing book when
available, falling back to the recorded target currency for legacy rows
without a book match. V21003 adds complete version-1 source extensions only
for new source-aware checkouts; earlier simulations are not backfilled or
reconstructed as financial sources.

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `storefront_cart` | `entity_id BIGINT`, `actor_id VARCHAR(40)`, `touched_at` | Composite primary key `(entity_id, actor_id)`; entity FK. The actor is a Platform local-persona identifier checked by the service, not an authentication credential. |
| `storefront_cart_line` | `entity_id BIGINT`, `actor_id VARCHAR(40)`, `sku_id BIGINT`, `quantity DECIMAL(12,3)`, `changed_at` | Composite primary key `(entity_id, actor_id, sku_id)` and owner FK to the cart. Quantity is constrained to `(0, 999.999]`; SKU ownership and B2C publication are checked through Catalog. |
| `storefront_wishlist_item` | `entity_id BIGINT`, `actor_id VARCHAR(40)`, `sku_id BIGINT`, `created_at` | Composite primary key `(entity_id, actor_id, sku_id)` and entity FK. The service validates the actor and active B2C SKU; wish-list state is local and non-posting. |
| `storefront_checkout` | `id`, `entity_id BIGINT`, `actor_id VARCHAR(40)`, `request_key VARCHAR(80)`, SHA-256 `request_hash CHAR(64)`, nullable `account_id`, `price_book_id`, `status`, `payment_message VARCHAR(240)`, target `currency CHAR(3)`, `coupon_code VARCHAR(40)`, `country_code CHAR(2)`, `as_of DATE`, `source_currency CHAR(3)`, target merchandise net/tax, shipping gross and total `DECIMAL(19,2)`, `created_at` | Unique `(entity_id, actor_id, request_key)` and `(entity_id, id)`; entity FK. Status is `DECLINED` or `APPROVED_PENDING_WORKFLOW`. Account and price-book references are validated through CRM/Pricing APIs rather than cross-module foreign keys. V21002 backfills source currency from Pricing's book for prior rows. |
| `storefront_checkout_line` | entity/checkout/line key, `sku_id BIGINT`, `sku VARCHAR(40)`, `item_name VARCHAR(160)`, `quantity DECIMAL(12,3)`, target `net_amount`, `tax_amount`, `gross_amount` and source-currency `discount` (`DECIMAL(19,2)`), `tax_category VARCHAR(40)` | Composite primary key `(entity_id, checkout_id, line_number)`; FK to the same-entity checkout. SKU code/name, quantity and calculated amounts are immutable checkout-time snapshots. |
| `storefront_checkout_source` | entity/checkout key, `snapshot_version` (currently 1), CRM account reference/name, `functional_currency CHAR(3)`, captured `fx_rate DECIMAL(19,8)` and optional `fx_as_of`, bill-to/ship-to address IDs, revisions and value snapshots, selected shipping option/method/description, source/target shipping amounts and tax-rule ID/rate/inclusive flag, source merchandise totals and target merchandise gross | Composite primary key and FK to the owning same-entity checkout. Presence identifies a complete source; the existing checkout status remains the simulation result. No CRM, Pricing or Workflow foreign-table reads are implied. |
| `storefront_checkout_source_line` | entity/checkout/line key, Catalog `unit_code`, source base/effective prices, subtotal, promotion/coupon/combined discounts and source net/tax/gross, target base/effective prices, subtotal/discount, effective tax-rule ID/rate/inclusive flag and applied promotion/coupon codes | Composite primary key and FK to the same-entity immutable checkout line. The base checkout line retains target net/tax/gross and source combined discount; this extension records the additional complete-source evidence. |

Storefront writes only these tables and calls public Platform, CRM, Catalog,
Pricing and Inventory APIs. Cart, wish-list, checkout and complete-source
records share a transaction with Platform audit events. Inventory availability
is read-only and informational; no Storefront table represents a reservation,
Sales order, payment or refund. Approved simulations remain pending Workflow,
and declines have no payment effect. Checkout target-currency amounts are
stored as returned by Pricing; line discounts remain in the source price-book
currency, recorded in `source_currency`. Source reads are limited to the
original persona/entity and never synthesize missing legacy evidence.

Workflow's V23010 migration adds the durable Manufacturing-to-Inventory WIP source event:

| Table | Columns and meaning | Keys, constraints and important semantics |
| --- | --- | --- |
| `workflow_wip_source_event` | `id`, `entity_id`, issue movement/line, work-order ID, production-run ID, frozen material-line number, `created_by`, `created_at` | One event per entity/Inventory issue line; entity-scoped with positive source identifiers. Workflow validates and captures the link through public Manufacturing and Inventory operations rather than cross-module foreign keys. Inventory stores the linked classification and event ID in its own provenance state. |

The immutable Workflow event is the durable source reference for Inventory's WIP
provenance link. It records no stock balance, disposition, finished-goods receipt
or accounting posting.
