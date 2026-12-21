<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Data ownership

AI-generated educational example. Not production software.

For current columns, types, keys and constraints, see the
[platform data dictionary](data-dictionary.md).

## Cross-module transaction boundary

Inventory alone owns physical stock quantities and cost layers; Accounting
alone owns journals. When one business operation must change both, the intended
boundary is for Workflow to coordinate the modules through their public APIs
within one transaction. Modules do not write each other's tables or create
competing posting paths. This is the target architecture, not current runtime
behavior: Workflow is not registered on master, so no coordinated
stock-and-journal operation is claimed. See the
[registered runtime graph](module-dependencies.md#registered-runtime-graph)
and the [financial posting ownership map](financial-postings.md).

Platform owns `organization` and `organization_audit`, created by immutable
migration `V01001__create_organization.sql`. The former currently contains
one fictional organization; the latter records actor, description and UTC
event time. Only platform writes these tables. Audit entries are appended via
the service; the demo database itself does not prevent an operator from
modifying them directly.
Migration V01010 expands audit descriptions to 500 characters so maximum-length
location rename events, including old and new names, fit without truncation.
Audit searches use a parameterized query over platform-owned audit descriptions;
an optional literal actor-identifier filter is applied before pagination. They
do not modify events or create additional audit records.

Platform owns `legal_entity`, introduced by V01002, with a unique reference,
name and supported functional currency. `local_notification`, introduced by
V01003, references the owning legal entity and stores recipient, message and
timestamps. Inbox queries and updates constrain both the selected entity and
recipient; notifications and their audit records are committed atomically.
An entity's display name can be changed by an administrator; its reference
and functional currency are immutable. Actual name changes and their audit
events commit together.
Entity search uses persona membership in its query before applying pagination;
it reads but does not modify entity or membership records.
Migration V01022 adds the entity list page size, constrained to 5, 10, 20 or
50 with a default of 10. Changes and audit commit atomically.
Migration V01009 originally added `viewer_entity_membership`. V01020 replaces
it with `local_persona` and `persona_entity_membership`, migrating existing
viewer grants. It also copies existing notifications and preserves their IDs,
read timestamps and next ID. The original viewer retains access to existing
entities and receives access to new entities; additional viewers start with
default-entity access only. Administrators may change individual viewer grants
except on the default entity, and changes are audited transactionally.
Administrator personas have access to all entities.
Migration V01021 adds a persona active flag, defaulting existing personas to
active. Status changes and audit commit together; deactivation retains
memberships and notification history.
Role changes preserve existing viewer membership rows, create a default-entity
membership when needed for demotion, and commit with audit. Changes to a
persona's role or membership serialize on its persona row.
Persona search reads the registry by literal identifier, display name or role,
with an optional active-state filter, without changing persona or audit data.
The public teaching-persona selection search returns only active personas;
the switch and notification commands still recheck status.
Other future business tables must independently enforce their own entity scope.
Platform owns `number_series` and `number_allocation`, created by
[migration V01004](../erp-platform/src/main/resources/META-INF/kitchensink/db/migration/V01004__number_series.sql).
Both use the entity and series code as part of their keys. An allocation is
scoped by entity, series code and request key; the service locks the series
row, and an exact retry returns its previously allocated reference without
incrementing the series or adding another audit event. On first success, the
allocation ledger row, incremented next value and audit event are written in
the caller's transaction and persist together only if that transaction commits.
If it rolls back, none of those writes persists, so the sequence remains
available. See [`JdbcPlatformService.allocateNumber`](../erp-platform/src/main/java/org/kitchensink/erp/platform/internal/JdbcPlatformService.java#L1188),
[`DatabaseTest.numberSeriesValidationAndRollback`](../erp-app/src/test/java/org/kitchensink/erp/app/DatabaseTest.java#L1751)
and [`NumberSeriesConcurrencyTest.concurrentRequestsAreSerializedAndIdempotent`](../erp-app/src/test/java/org/kitchensink/erp/app/NumberSeriesConcurrencyTest.java#L40)
for the implementation and executable evidence. Series search reads
entity-owned codes, prefixes and next values without allocating a number or
adding audit history.
Platform owns `fiscal_period`, created by V01005, with an entity reference,
name, inclusive date boundaries and open/closed state. Creation serializes on
the legal-entity row to reject concurrent overlaps; creation and closure are
audited in the same transaction. The platform posting guard locks the matching
open period until its caller's transaction ends. Future posting workflows must
call it within their own transaction; no posting workflow exists yet.
Period search reads entity-owned periods by literal name and status without
locking them for posting or changing data.
Platform also owns `fiscal_year`, introduced by V01026, as a separate entity-
scoped collection of explicit inclusive date ranges. Creation serializes on the
legal-entity row, rejects any overlap and commits its audit event in the same
transaction. Fiscal-year ranges are immutable through the API; gaps and
entities without configured years are valid, and no range is inferred from
fiscal periods or calendar dates. Consumers read them through `PlatformService`.
Platform owns `platform_location`, introduced by V01006, with an entity
foreign key, per-entity unique reference and display name. Location creation
and its audit event commit atomically.
The location search reads the same entity-owned records by literal
case-insensitive reference, name or address and optional active status; it
does not modify data or audit history.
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
Unit search reads entity-owned references and names as case-insensitive literal
substrings and optionally filters status; it has no write or audit effects.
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
Platform owns `configuration_readiness_job`, introduced by V01019. It stores
the two measured counts and a passed/failed business outcome for each run,
with a check constraint enforcing consistency. Run history and audit commit
together; infrastructure or transaction failures do not leave a readiness row.
Platform owns `job_execution_failure`, introduced by V01024. After a
standalone monitored job encounters an unexpected runtime exception, the runner
logs a diagnostic reference and exception type and attempts a separate transaction to record the entity, actor,
job type and time with an audit entry. Failure details are not stored. Recording
itself can fail, and failures from direct transaction-joining service calls or
process termination are not captured.
Migration V01025 adds a unique diagnostic reference to failure history. Existing
rows retain a null reference; new monitored records store the same reference shown
to the operator and logged with the exception type.
Readiness outcome and execution failure job-type filters select entity-owned
history before pagination. Failure references can also be searched literally;
legacy null references match only an empty reference filter. These searches do
not modify history or audit events.
Platform owns `local_attachment`, introduced by V01016. The content is stored
as a bounded database blob rather than using the submitted filename as a path.
Servlet multipart handling can use container-managed temporary files. Metadata,
content and upload audit commit atomically; reads are constrained to the
selected entity and viewer membership.
Migration V01017 adds an archive flag. Archived content is retained but
unavailable through the download API; archive and restore changes and their
audit records commit together.
Migration V01018 adds an optional location reference to attachments and a
composite foreign key enforcing that the location belongs to the same entity.
Existing attachments remain unassigned. Assignment changes and audit events
commit together; neither archived nor inactive status prevents assignment.
Entity and location attachment searches can filter metadata by literal filename
and archive status before pagination without modifying attachments or their
audit history.
Platform owns the singleton `platform_sample_marker` from V01023. It
references the optional fixture's legal entity, distinguishing it from an
unrelated entity with the same reference. The marker, synthetic records and
audit entries share one transaction; the organization row serializes creation.

CRM owns its account, contact, address, lead, opportunity, activity, campaign,
territory, note and history tables, introduced by V02001–V02002. Every record
is scoped to a legal entity. Composite foreign keys keep hierarchy and all
cross-record references within that entity. CRM services authorize reads and
writes through the platform API; only administrators may mutate CRM records.
CRM does not write platform tables directly: its public shared-audit operation
appends the audit event in the same transaction as each state-changing CRM
command. A failed operation rolls back both.

V02002 adds account credit/territory history and lead, opportunity, activity,
campaign and account-note records. Lifecycle histories are immutable revisions.
Lead conversion creates its account and contact through CRM's public account
API inside one local transaction, then links the converted lead. A retry
returns the original account; an aborted conversion rolls all coupled writes
and audit rows back. It does not create an order or send a communication.

Opportunity estimates and stages are pipeline metadata. Estimates use the
legal entity's functional currency and do not post financial entries. Amendments
retain the entire prior amount/date pair. Territory is copied to an opportunity
when created; later account assignment changes do not rewrite that opportunity.
Merge moves opportunities to the surviving account while preserving their
captured territory. Won/lost stages are terminal but are not sales conversion.
Prompt 23 is the integration boundary for future workflow orchestration.

Activities are local, append-only descriptions linked to exactly one account,
lead or opportunity. Follow-ups are due-dated tasks; completion and cancellation
are terminal. The application sends no email, makes no calls, and schedules no
external work. Territory assignment is account metadata; deactivation prevents
new assignments but does not erase existing ones. Account notes cannot be
edited or deleted; merge moves them to the target.

Campaign activation materializes the currently eligible, non-merged accounts
whose account-level marketing consent is true and whose type matches the
optional segment. It stores account identity fields and the activation time.
Consent changes after activation do not alter this historical snapshot. Merge
deduplicates source/target memberships, keeps the existing target snapshot if
present, otherwise preserves the source snapshot values under the surviving
account key. Campaign activation sends no communication. Contact-level consent
is recorded separately and is not part of this account-level segment.

CRM address history stores the prior complete address values and actor each
time a material revision is made; a no-op edit creates neither a history row
nor an audit event. Contact and account marketing consent are local flags only.
Credit status is illustrative and does not change financial documents.

The local session stores the selected persona and entity. It is not persisted
across restart and is not an authentication credential. Tests use isolated
in-memory or temporary file databases, not the distribution demo database.

Pricing owns `pricing_price_book`, `pricing_price_book_item`,
`pricing_volume_tier`, their status history, promotion/coupon records and
histories, `pricing_contract_price`, `pricing_tax_category`,
`pricing_tax_rule`, `pricing_fx_rate` and `pricing_shipping_rule`, introduced
by V04001. Every pricing row is scoped to a legal entity. Composite foreign
keys constrain local book, tier, tax-category and history references to that
entity. Account and SKU references are validated through CRM and Catalog
public APIs; Pricing does not write their tables. Successful configuration
mutations and platform audit events share a local transaction.

Price books, promotions and coupons use DRAFT/ACTIVE/CLOSED lifecycles with
append-only status snapshots. Contract prices are immutable, dated snapshots;
the service prevents overlapping account/SKU periods. Tax rules are effective
on inclusive dates and cannot overlap within a category. FX rates are explicit
historical source-to-target values and are never fetched externally.

Quote simulation is read-only and transient. It does not create quote records,
reserve stock, send data to other systems, post accounting entries or create
sales documents. Catalog bundle relationships are not expanded: a bundle
requires an explicit book item and uses that item's tax category. V04001 seeds
illustrative STANDARD/ZERO tax categories, a 19% standard rate, historical
EUR/USD and EUR/GBP observations and a B2C/DE/EUR shipping estimate for entity
1; none is a current or jurisdictionally valid commercial value.

Catalog owns `catalog_unit`, `catalog_family`, `catalog_category`,
`catalog_attribute_definition`, `catalog_product`, `catalog_sku`,
`catalog_sku_attribute`, `catalog_sku_lifecycle_history`,
`catalog_packaging`, `catalog_relationship`, `catalog_publication`,
`catalog_publication_sku`, `catalog_publication_history` and
`catalog_sku_image`, introduced by immutable migration V03001. All rows are
scoped by legal entity and composite foreign keys keep family, category, unit,
product, SKU, publication and image references within that entity. Catalog
authorizes through the platform API and writes audit events through the shared
platform contract; it does not write platform or CRM-owned tables.

The optional SKU barcode is stored on the generated `EA` packaging record.
That makes SKU and package barcodes share one per-entity unique constraint.
Pack quantities are exact base-unit counts. Unit factors are base-units per
unit; conversion only joins matching dimensions and rounds the final quotient
to six decimal places, `HALF_UP`. Variant identity is a canonical sorted
attribute key; service validation enforces required and allowed values before
insertion. Bundle and supersession cycle checks serialize on the entity row.
SKU/publication lifecycle snapshots and platform audit events share the
mutating command transaction.

An active publication is a local list of eligible SKU references, not an
external channel transfer. Historical membership remains queryable after an
SKU becomes inactive, while channel search filters to currently active SKUs.
Image bytes are stored in the `catalog_sku_image` BLOB with a strict size/type
allowlist; uploaded filenames are never paths. CSV imports validate the entire
batch before creating any SKU and persist all rows and audit events atomically.
Catalog has no stock, accounting, pricing, sales, or outbound-network side
effects. Later modules must use these public API contracts and the prompt-23
workflow boundary for any coupled operations.

Accounting owns the chart, cost centers, journal headers and immutable line
snapshots, journal and period-close histories, recurring accrual schedules and
consolidation worksheets introduced by V05001. All accounting commands are
entity-scoped and administrator-only; reads require platform entity access.
Accounting accesses Platform's public entity, fiscal-period and audit
contracts, and writes no CRM, Catalog, Pricing or Platform-owned tables.
Account/cost-center labels and journal source references are captured locally
for historical reporting. New source-driven postings use
`postBalanced(actor, entity, reference, sourceType, sourceReference, date,
description, lines)`; a repeated entity/source key returns the existing journal
only when its request payload matches exactly.

Posting, close, account and schedule mutations lock the legal-entity row and
write their audit events in the command transaction. Posting invokes
Platform's open-period guard within that same transaction and checks the
reopenable accounting close overlay before the status change. Posting and
period-close therefore serialize; closing refuses while any period journal is
a draft. Platform period closure remains owned and irreversible in Platform.
Posted journals and their lines are immutable through the API. A correction
is a new posted journal with opposite amounts and a link to the original.

Reports read only POSTED and REVERSED journals whose date is within the
inclusive report boundary. Draft and cancelled lines have no financial effect.
The trial balance exposes debit/credit totals and natural balances; its debit
and credit totals reconcile. P&amp;L presents income positive and expenses
negative. The balance sheet shows account natural balances plus cumulative
current earnings, with a balance-check total of zero for reconciled entries.
Consolidation reads each selected entity through the accounting API and stores
a dated balance snapshot with caller-supplied rates; translated account amounts
are rounded to cents HALF_UP. Elimination pairs belong only to the worksheet
and never change source ledgers. Recurring accrual generation creates a draft
and advances the next date atomically; generated drafts require review and
explicit posting.

Cross-module source mappings for inventory receipt/accrual, supplier and
customer documents, payment, shipment, manufacturing, assets and payroll are
not yet wired. Accounting publishes the stable balanced-posting contract, but
does not create those source documents or duplicate their financial effects.
The workflow module in prompt 23 is the planned orchestration boundary.

Inventory owns the `inventory_*` warehouse, bin, SKU snapshot, batch, serial
state, balance, FIFO layer, movement, receipt, reservation, transfer, count,
reorder-point, return and document-history tables introduced by V06001, the
WIP source-line provenance table introduced by V06003, and the append-only WIP
disposition event table introduced by V06004. Every business row
is constrained by legal entity and composite foreign keys keep document, bin,
SKU and batch references in the same entity. Catalog is read through its
public SKU and unit-conversion APIs; optional location references are validated
through Platform. Inventory does not write Platform, Catalog or Accounting
tables.

Receipt, transfer and count drafts retain line snapshots and append status
history; posting and their inventory movements share one transaction with the
Platform audit event. Posted movement headers and lines are immutable through
the service. Reservations hold exact batch/bin allocations and release or
fulfillment updates availability transactionally. FIFO layers preserve their
remaining value across partial consumption. Entity-row locking serializes
mutations, including concurrent stock issues. New issue and fulfilled
reservation lines record `VERIFIED_UNLINKED` provenance; a legacy line with no
state row is `UNKNOWN`. Ordinary returns classify and lock the source line
before retry lookup and proceed only for verified-unlinked lines. The optional
Workflow verifier establishes exact WIP links in Inventory state; a prior
ordinary return prevents linking, and linked/unknown lines fail closed for
ordinary return commands. Linked production allocations and WIP returns require
separate exact-event authorization and append event evidence while advancing the
same source-line quantity/cents totals. Restockable WIP returns create a FIFO
layer at their allocated source value; non-restockable returns create a
zero-value movement while preserving source cost in the event. These effects
and the Platform audit commit in one local transaction. The canonical app has
no Workflow disposition adapter yet, so missing verification fails closed. No
receipt-accrual or shipment journal is created; Workflow prompt 23 coordinates
future cross-module physical and financial effects.

Procurement owns its `procurement_*` supplier controls, contracts, catalogs,
requisitions, RFQs, bids, sourcing decisions, purchase orders, amendments,
acknowledgments, receipts, supplier returns, ratings and history introduced by
V07001–V07002, with receipt-time matching evidence added by V07003. Composite
foreign keys constrain its supplier and document references to the owning legal
entity; CRM supplier and Catalog SKU identity and units are validated through
public APIs and copied into local historical snapshots.
Procurement uses Platform entity access, row serialization and audit APIs and
Pricing's explicit historical FX observations. Blocking a supplier prevents
new sourcing commitments but does not erase existing documents.

Requisition/order approval snapshots the calculated functional amount and FX
rate; receipts are idempotent by entity/source key and commit their source
header, lines, order received quantities, history and audit atomically.
New receipt lines also preserve the PO source unit price, currency and rounded
source extension. Same-functional-currency evidence is `AVAILABLE`, foreign
currency is `HELD`, and pre-V07003 rows remain `UNAVAILABLE` without backfill.
Returns are capped cumulatively per receipt line and recorded independently
from gross receipt history. Procurement does not write CRM, Catalog, Pricing,
Inventory, Accounting or Platform-owned tables. Receiving and vendor returns
do not post stock or financial effects; these snapshots are purchasing evidence,
not Inventory cost or posting authorization. Workflow prompt 23 owns that future
integration.

Quality owns its `quality_record` and append-only `quality_record_history`
tables introduced by `V15001`–`V15002`, plus receipt-line plan/result tables in
`V15003`. `V15004` removes the unused cost copy from plan rows; receipt cost
remains Inventory-owned. Case records, plans and events are entity-scoped;
CAPAs reference a same-entity nonconformance, and constraints keep history
type/status aligned. New supplier complaints validate suppliers through
Procurement's public `supplierBlocked` query; blocked suppliers remain eligible
for complaint history. Inspection plans resolve a posted receipt/line through
Inventory's public API and retain only the selected non-cost receipt-line
snapshot. Quality does not write Inventory, Procurement, Fulfillment,
Manufacturing, Accounting or Platform-owned tables. `SAMPLE_ACCEPTABLE` is not
a stock release and `SAMPLE_REJECTED` is not quarantine; holds, release and
real recall remain unimplemented pending accepted source-lineage and Inventory
availability contracts.

Quotations owns its `quotation_*` policy, quote/revision, line, alternative,
acceptance, conversion-eligibility and history tables introduced by V08001,
plus the quote-level cancellation record introduced by V08002.
Quote records are entity-scoped; customer and SKU references are validated
through CRM and Catalog APIs, and their names, SKU codes, descriptions,
quantities and priced amounts are copied into revision or acceptance
snapshots. Pricing simulation supplies dated price, discount and tax snapshots;
shipping estimates are deliberately excluded from quote totals. Policy
thresholds and lifecycle changes commit with Platform audit events.

Revisions and accepted lines are immutable through the service. Conversion
eligibility records are idempotent by entity/reference and exact normalized
payload, and cumulative converted quantities are serialized by the quote row.
Cancellation records bind once to the current unaccepted revision; reads project
that revision as `CANCELLED` without changing the V08001 status constraint or
accepted/conversion snapshots. Cancellation, lifecycle history and Platform
audit commit under the same quote-row lock and local transaction.
Quotations does not write CRM, Catalog, Pricing, Inventory, Accounting or
Sales-owned tables. Acceptance is not a Sales order; conversion previews do
not reserve stock or post financial entries. Workflow prompt 23 is the future
boundary for downstream order and fulfillment effects.

Sales owns the `sales_*` order, line, amendment, reservation-link, return,
history, commission-setting, invoice-allocation, checkout-source and customer-
commitment tables introduced by V09001 and extended by V09002–V09005. Each
record is scoped to a legal entity. V09003 adds explicit in-app promise,
amendment and customer-cancellation events with immutable line snapshots; it
does not infer or backfill commitments for existing orders. Exact retry keys,
accepted and Sales-recorded instants, captured entity time zones and
effectiveness remain Sales-owned evidence, separate from the Sales order
lifecycle and quantities. V09004 stores optional product-base quantity/unit
snapshots using Catalog's public lookup/conversion API and leaves them null if
the conversion is unavailable; existing events are not backfilled. CRM customer
details, Catalog SKU identity and unit, Pricing currency/price/discount/tax,
and accepted quote line amounts are
snapshots captured through public APIs; Sales does not re-write those modules'
tables. Sales reads accepted-quote cohorts only through Quotations' public
contract and does not query Quotations-owned tables. V09005 adds a
transaction-serialized evidence watermark to new orders and commitment events;
legacy rows remain at zero without inferred history. The bounded
`searchOrderPromiseEvidence` contract uses a 30-minute persisted token scoped to
actor, entity and inclusive cutoff, and reads only Sales-owned order/event/line
snapshots. Expired tokens are removed when a new snapshot starts; no reporting
module or cross-module table query is introduced.

Inventory exclusively owns reservation allocations, batch quantities and
stock movements. Sales invokes Inventory reservation/release/fulfillment
operations transactionally, stores the returned Inventory identifiers and
reconciles reserved/shipped quantities in its own line rows. Return
authorizations reserve no stock. Billing allocations are Sales-owned
cross-references to already shipped quantities, not Receivables invoices.
Sales does not write Accounting journals, CRM credit state, Inventory stock,
or Receivables documents. Order/return changes and Platform audit/history are
committed in one local database transaction; Workflow prompt 23 is the future
boundary for coordinated return receipts, receivables and financial postings.

Service owns the `service_*` installed-asset, diagnostic-ticket, maintenance,
RMA, ticket-to-Inventory link, charge-authorization and billable-work tables
introduced by V16001–V16006 and V16008; V16007 adds a compact
Inventory-reference sequence. Installed assets and tickets retain immutable
same-entity customer, Catalog, Sales, shipment and warranty references
validated through public APIs. `service_rma` references its Service-owned
ticket by `(entity_id, ticket_id)`; RMA part-estimate lines and append-only
command events belong only to Service. Exact candidate amounts use the ticket's
warranty snapshot and operator-provided evidence-backed prices; they do not
authorize warranty coverage or customer liability. RMA receipt records Service
custody only.

`ServicePartConsumptionService` validates ticket/Catalog identity through
public APIs, then delegates the physical issue and FIFO valuation to
`InventoryService.issue` in the same entity-locked transaction as the ticket
start/resume, Platform audit and Service-owned request/movement link. Service
stores no stock quantities, layers or costs; link reads resolve the immutable
movement through `InventoryService.movement`. Failed inventory, ticket or audit
steps roll back the whole issue transaction. This does not create an Inventory
return, replacement receipt, customer charge or ledger posting. Service state
and RMA writes do not directly modify Fulfillment returns, Sales orders,
Receivables invoices or Accounting journals. `V16005`–`V16008` remain
module-local and outside canonical Flyway discovery pending an approved
upgrade path for databases whose history already contains V25001.

`service_charge_authorization` and its line table store immutable customer
approval, effective rate/coverage evidence, functional currency and a
revisioned CRM billing-address snapshot. `service_billable_work` and its line
table bind actual completed quantities to that authorization, the ticket and
ticket-linked Service/Inventory issue evidence. `V16008` adds these entity-
scoped tables and the guarded `COMPLETED_WITH_PARTS` state. Service validates
CRM, Catalog and Inventory references through public APIs and stores local
snapshots; it does not write those modules' tables. Completion and audit share
the Service transaction. The source key `SERVICE:<id>` is a future handoff
identifier only: Service does not create an invoice, select or calculate tax,
post a payment/journal, or link a receivable. Finance/Workflow retains those
financial and cross-module responsibilities.

Storefront owns its `storefront_*` carts, wish lists, checkout simulations and
line snapshots, introduced by V21001 and extended by V21002. Rows are scoped
to the legal entity and local persona; CRM account, Pricing book and Catalog
SKU references are validated through public APIs and are not written by
Storefront. `source_currency` preserves the Price Book currency for discounts,
while persisted line and total amounts use the quote target currency. V21002
backfills existing checkout rows from their Pricing book where possible.

Each cart is serialized by its entity/persona key. Checkout retry keys are
unique to that owner and payload-hashed; exact retries return the original
immutable snapshot, and changed retries fail. Storefront appends Platform
audit entries in the same transaction as state changes. Inventory is read
only for availability snapshots and a final simulation-time quantity check:
Storefront does not reserve stock, create Sales orders, post payments or
create journals. A decline is terminal; an approved simulation remains
`APPROVED_PENDING_WORKFLOW`. Workflow prompt 23 owns the future coupled order,
reservation and payment integration.

Demo Data owns only its V25001 seed-control, manifest and scenario tables, the
V25002 per-part progress table and V25003 Sales/Receivables count columns. Its
explicit SMALL/MEDIUM recipes create
fictional entities and invoke Foundation, Platform, Accounting, CRM, Catalog,
Pricing, Inventory, Procurement, Quotations, Sales, Fulfillment, Receivables,
Projects and Workforce public commands in ordered per-part transactions. The
fiscal-opening parts
create entity-owned monthly periods and call Accounting's public
`postOpeningBalances` operation for one balanced cash-in-hand/equity `OPENING`
journal per entity; no Treasury bank account or bank balance is asserted. This
is the opening journal created by the seed; the B2B history also posts Sales
invoices and their cash-in-hand payment journals through Receivables. Demo Data
does not insert into those modules' tables or create purchase invoices, stock-cost
journals, assets, subscriptions, production orders or service tickets. Workforce
continues to own the seeded employee records. Seeding is administrator-only and
opt-in, never automatic on ordinary application startup. The entity and
transaction records remain owned by their respective modules. An exact
profile/date/recipe retry returns the saved immutable manifest, while changed
parameters fail; use a separate database for another profile.

Workflow owns `workflow_wip_source_event`, introduced by V23010. For each
verified Manufacturing production-run line, `ProductionRunWorkflowServiceImpl`
stores the exact Inventory movement line, work order, run and frozen material
line before asking Inventory to establish its public WIP source link. The event,
Inventory issue, Manufacturing run, Inventory provenance state and audit events
share the existing REQUIRED transaction; exact retries reuse the same event.
Workflow stores only the cross-module provenance identifiers and does not write
Inventory or Manufacturing tables. Inventory remains the owner of the source
classification, return gate, physical quantities and FIFO values. This slice
does not create WIP disposition events, finished-goods receipts or ledger
postings.
