<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Local demo guide

AI-generated educational example. Not production software.

For default application startup, persona selection, demo-data seeding and H2
backup/reset, see the [operator guide](operator-guide.md). This guide documents
business workflows; its first section below describes the optional UI-worktree
profile on port 8081, not the default application port or database.

## UI shell and local preview

After `./mvnw clean verify`, run the packaged application in the UI worktree
with `SPRING_PROFILES_ACTIVE=ui ./scripts/run.sh`. The UI profile listens on
`http://127.0.0.1:8081` and uses the separate `./data/kitchensink-ui` H2 file;
the default application port and database are unchanged. Open `/dashboard` for
the executive overview, `/` for the platform workspace, `/ui-gallery` for
clearly labeled component examples, and `/about` for the educational notice.
Dashboard metrics without a reporting contract are shown as unavailable, not
filled with sample business values. Global search is not implemented yet.

## Quotations

Open **Customer quotations** to search the quote pipeline by reference or
customer and filter by current revision status. Administrators can build priced
drafts from active CRM customers, active Catalog SKUs and active Pricing books.
Each quote has up to ten alternatives; each alternative needs at least one
required line and may include optional lines. The chosen configuration is
reviewed, while optional lines are selected separately at acceptance. The
customer detail, Catalog, Pricing and Inventory links are local; no external
proposal is sent. The proposal view is printable HTML, not a generated PDF.

Submit a draft for review to capture the customer's current CRM credit status.
Approval is rejected until CRM credit is APPROVED, and the status is refreshed
in the revision snapshot at approval. A discount strictly above the configured
threshold or a margin strictly below the floor requires an override reason.
Rejected or expired offers can be revised; each new revision preserves the
prior pricing and status history. The `valid through` date includes its final
day; the expiration action records a supplied business date and is allowed
only after that day.

Prices and taxes are snapshotted from Pricing as of quote creation; shipping
is excluded. For example, two required units at EUR 25.00 with 19% tax have
EUR 50.00 subtotal, EUR 9.50 tax and EUR 59.50 gross. At EUR 10.00 estimated
cost per unit, estimated margin is 60.00%. Alternative summaries include
required lines only. Acceptance captures all required lines plus optional
lines explicitly selected by line number; its total is the sum of their
snapshotted gross amounts. An exact acceptance retry is idempotent.

After acceptance, record eligible quantities using a unique conversion
reference; partial quantities are supported and cumulative eligibility cannot
exceed the accepted snapshot. An exact reference/payload retry returns the
prior preview. This is intentionally a safe intermediate step: no Sales order
is created, no Inventory quantity is reserved and no Accounting entry is
posted. Those cross-module effects are deferred to Workflow prompt 23. Only
the local administrator can change quote records; local personas are not
authentication.

## Sales orders

Open **Sales** to create a direct order or convert one or more eligible lines
from an accepted quotation. Direct entry provides three line slots; leave an
unused slot blank, and enter a reason whenever a negotiated unit price is
provided. The service snapshots CRM customer, Catalog SKU/unit and current
Pricing/tax data on creation. A reference retry is accepted only when the
normalized order payload matches exactly. Quote conversions preserve accepted
price snapshots and cannot exceed any accepted line's remaining eligible
quantity.

Submit an order to check current CRM credit. APPROVED orders become OPEN;
other credit states create an ON_HOLD order. Release the hold only after CRM
shows APPROVED. The order detail timeline reports credit, amendments,
reservations, shipment and cancellation. The backlog and hold queues support
literal text search and paging.

Reserve partial quantities from an eligible order line; Inventory allocates
physical stock and owns lot/serial batches. A stable reservation key can be
retried only with the same order, line, quantity, date, lot and serial values.
Release returns the quantity to backlog. Fulfill an active reservation to
record an Inventory issue and shipped quantity. Split reservations and
partial shipments are supported. Cancel remaining quantity to release active
reservations and cancel only unshipped remainder; shipped units cannot be
cancelled.

Request a return only for shipped quantities. REQUESTED and APPROVED returns
both count against the line's available shipped quantity; an administrator
approves or rejects with a reason. Approval is not a physical return receipt,
refund or credit note; those effects remain for Workflow prompt 23. The return
detail page includes its lifecycle timeline.

Commission pages show estimates using the entity rate (default 5.000%).
Commission is `round(net × rate / 100, 2)` with HALF_UP; for EUR 240.37 net at
5%, estimate is EUR 12.02. Cancellation proportionally reduces the estimate.
Billing candidates show shipped quantity less prior allocations. Recording an
allocation with a stable source key is idempotent and prevents overbilling,
but does not create a Receivables invoice or Accounting entry.

## Procurement

Open **Procurement and suppliers** to search supplier contracts/catalog
snapshots, requisitions, RFQs, purchase orders, receipts and vendor returns.
Requisition, RFQ and order lifecycle filters are separate because each
document has different valid statuses. All records and searches are scoped to
the selected legal entity.

Administrators can block a CRM supplier from new contracts, supplier-catalog
entries, RFQ invitations, bids and purchase-order commitments. A block requires
a reason and is audited; it does not erase previous work or prevent completion
of an already acknowledged order. Unblock also requires a reason. Supplier
accounts are created in CRM and must have a supplier identifier.

Create a draft requisition with an active Catalog SKU, quantity, compatible
unit, currency and estimated unit price. Submit it to snapshot the functional
currency amount and explicit FX rate; the latest rate on or before the
submission business date is used, or same-currency amounts use 1.00000000.
The final functional amount is the source-currency line sum multiplied by FX,
rounded once to cents HALF_UP. For example, 10 EA at USD 10.00 totals
USD 100.00; at USD→EUR 0.90000000 its approval amount is EUR 90.00. Approve
only within the configured entity limit, or reject/cancel with a reason.

Create an RFQ only from an approved requisition and invite 2–20 distinct
unblocked suppliers by CRM account ID. Open it for local bid entry. Each
supplier may submit one bid in requisition currency, quoting every SKU at the
exact requested quantity and unit. Bid totals round each line to cents
HALF_UP and display lowest total first; the administrator explicitly selects
a bid and records the rationale. Submitted bids may be withdrawn while the
RFQ is open. Close an unawarded draft/open RFQ with a reason; remaining
submitted bids become NOT_SELECTED. An award can create a purchase-order
draft.

Direct or awarded purchase orders are submitted for approval. Submission
captures the dated FX rate and functional amount; approval above the entity
limit is rejected. An acknowledged order line may be amended if the new
quantity is not below already received plus cancelled quantities, and the
amended functional total remains within the limit. The previous quantity and
price are retained in amendment history. Cancelling open quantities records
the remainder instead of deleting the order.

Record receipts only against acknowledged open orders. Enter the unit shown
on the selected order line. At the default 5% tolerance, an order for 10 units
allows up to 10.500000 received; the policy permits a configured 0–100%.
Every source key is entity-unique. Reusing the key with the exact same order,
reference, date and line payload returns the original receipt; a changed retry
is rejected. Receipt creation and received-quantity updates are atomic. Return
quantities are capped by the unreturned quantity on that specific receipt
line; gross received history remains unchanged and returned totals are
separately recorded.

Supplier performance ratings accept delivery, quality and service scores from
1–5. The displayed weighted score is
`delivery × 0.40 + quality × 0.40 + service × 0.20`, rounded to two places
HALF_UP; 4, 5 and 3 produce 4.20. Landed cost is an explanatory estimate per
order line and does not change purchase price or accounting.

Procurement receipts and returns are local purchasing facts only. They do not
change Inventory stock or post Accounting entries, and no supplier or
external system is contacted. Workflow prompt 23 is the planned orchestration
boundary for those effects. Local personas are a teaching convenience, not
authentication.

## Inventory

Select **Inventory and stock** to view on-hand, reserved, available and
in-transit quantities by warehouse, bin, SKU and batch. Search the document
directory by reference, description, SKU or bin; receipt, transfer and count
lists have separate lifecycle filters and paging. Open a receipt, transfer,
reservation or count to review captured lines and available lifecycle actions.
Warehouses may optionally link to an active Platform location. Inactive
warehouses and bins remain visible but cannot receive new stock.

Receive stock as a draft and review its SKU, quantity, unit, cost and optional
lot/expiry or serial details before posting. Posting creates stock and FIFO
valuation; cancelling a draft has no stock effect. Issues consume FIFO lots
and reject insufficient or expired stock. Enter a quantity in any unit
configured for the SKU; it is converted to the base unit through Catalog.
For example, 2 PACK at 6 base units per PACK creates 12 units. Unit cost is
per base unit: at EUR 2.00 the layer value is EUR 24.00. Quantity conversion
rounds once to six places HALF_UP, and layer values round to cents HALF_UP.

Reservations reduce available quantity without changing on-hand. Dated lots
are reserved FEFO and cannot be picked after expiration; fulfillment issues
the exact reserved allocations, while release makes them available again.
Transfers have separate draft, dispatch and receipt steps: dispatch removes
source stock and makes it visible as in transit; receipt adds it to the
destination. A cycle count snapshots expected bin quantities; enter counted
quantities and post to create audited variance movements, or cancel the draft.
Positive adjustments require a unit cost; negative adjustments consume stock.
Returns must reference an issued movement line and are capped at its unreturned
quantity. Restockable returns restore the original FIFO cost; non-restockable
returns are recorded without adding available stock. The ordinary return form
accepts only verified-unlinked issue lines; WIP-linked and unknown legacy lines
are rejected, including exact retries.

Movement history, lot expiry, serial status and the FIFO valuation report are
available from the dashboard. A worked FIFO case is in
`erp-inventory/README.md`: receiving 10 units at EUR 4.00 and 5 at EUR 6.00,
then issuing 12 costs EUR 52.00 and leaves 3 units valued at EUR 18.00.
Physical inventory valuation does not post to the general ledger. Accounting
and commercial source-document effects remain deferred to Workflow prompt 23.
Only the local administrator can change stock; personas are educational
selectors, not authentication.

## Product catalog

Select **Product catalog** to browse the current entity's SKUs or use the
administrator forms to create a family, family attributes, category nodes,
units and a first draft product/SKU. Category selectors show existing
entity-scoped nodes; a child category is created under an optional parent.
Search accepts literal case-insensitive text and optional family, category and
lifecycle filters. Open a SKU for its product variants, attributes, lifecycle
history, packaging/barcodes and linked compatibility, bundle, supersession or
alternate references. SKU detail links let you follow related products. A
comparison accepts two to four distinct SKU IDs.

Lifecycle changes are checked by the server: a draft can be activated or
inactivated; an active SKU can be inactivated or discontinued; an inactive SKU
can be reactivated or discontinued; a discontinued SKU is terminal. A repeated
status is a no-op. Draft SKUs are excluded from new catalog publications.
Dimensions and weight are expressed in millimeters and grams. A product family
can define required attributes and optional allowed values. Variant attributes
use `CODE=value;CODE=value`, and variants with the same case-insensitive
attribute combination are duplicates.

Select **Unit conversion** to view configured units and convert a quantity.
Each unit factor is base units per unit; source and target dimensions must
match. The final converted quantity is rounded to six decimal places using
`HALF_UP`. For example, with kilogram factor 1 and gram factor 0.001,
`2.5 kg` is `2500.000000 g`. No inventory quantity is changed by a conversion.

An administrator may add packaging with a positive base-unit quantity.
Barcode uniqueness applies across the SKU's default each-package and all
additional entity packaging. Product relationships require a distinct SKU in
the same entity. Bundle component quantities are positive; bundle and
supersession chains cannot form cycles. Compatibility and alternate relations
are descriptions only, not stock availability or automatic substitutions.

Upload a PNG, JPEG, GIF or WebP product image up to 1 MiB. It is stored in the
local database and can be replaced; it is not written to a filesystem path.
Catalog images and all product master records are local to the selected legal
entity.

Use **Catalog publications** to create a DRAFT for B2B, B2C, WHOLESALE or
REPAIR. Add active SKUs from a detail page or publication form, review draft
members and activate only when at least one included SKU is active. ACTIVE
publications can be closed; CLOSED is final. Draft and closed publication
membership remains reviewable. Channel pages show only currently active
publications and currently active included SKUs; an inactive SKU disappears
from new channel search without erasing its publication history. Nothing is
transmitted to a storefront or external system.

**CSV import** requires the exact header
`sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes`.
Use one row per draft product and the same attribute-pair syntax. Quoted CSV
fields may contain commas and use doubled quotes. Choose **Validate only** to
review line-level issues without writes. **Import all valid rows atomically**
creates every row only when the complete file validates; one invalid or
duplicate SKU prevents all rows from that file from being written.

Catalog write forms are shown to administrators. The server independently
enforces administrator access, legal-entity scope and CSRF protection. Catalog
does not reserve stock, calculate prices, make sales, post financial records
or contact external channels. Those operations belong to future modules and
the later workflow integration.

## Accounting

Open **General ledger** to search and page through the chart and journal
directory, add accounts and cost centers, create a balanced draft, and manage
the accounting close overlay. Journal lines use
`account-id:debit:credit:memo` tuples separated by semicolons; each line must
have exactly one positive amount, and total debits must equal total credits
to the cent. The chart shows account IDs for this entry form. New journals
snapshot account and cost-center labels. Create a draft, inspect its detail and
status history, then post or cancel. Only a posted journal can be corrected,
by creating a linked reversal; posted amounts cannot be edited.

The public posting command uses an entity/source-type/source-reference key.
Identical retries return the first journal; a different payload under that
key is rejected. Posting requires an open Platform fiscal period and open
accounting overlay. Closing the accounting overlay requires a reason and no
draft journals in the period; it may be reopened separately from Platform's
irreversible fiscal close.

**Financial statements** shows trial balance through an inclusive date, P&amp;L
over inclusive dates, and a balance sheet with a current-result row. P&amp;L
revenue is positive and expense negative. The balance-sheet reconciliation
check is zero when assets equal liabilities plus equity and current earnings.
Reports ignore draft and cancelled journals. **Recurring accruals** creates
monthly or quarterly schedules; generation produces a draft and advances its
next date atomically. Review and post or cancel that draft; cancellation does
not roll the schedule back. **Consolidation worksheet** creates a dated,
read-only snapshot across selected legal entities. Conversion rates multiply
source balances and round to cents HALF_UP. Elimination pairs change only the
worksheet and never post to a member ledger.

The 2030 reference scenario documents each accounting entry and expected
inventory 280, COGS 120, receivables/payables/receipt accrual zero, cash credit
228, net income 90 and zero balance-sheet check in `erp-accounting/README.md`.
All tax and financial policies are educational simulations. Cross-module
commercial posting is deferred until workflow orchestration in prompt 23;
these screens do not create or alter stock, orders or invoices.

## Pricing

Open **Pricing workbench** to configure price books, contract prices,
promotions, coupons, tax rules, FX observations and shipping estimates for the
selected entity. Create and fill a DRAFT book with active Catalog SKUs, then
activate it; ACTIVE books can be closed but not edited or reopened. A book may
be restricted to one CRM account. Optional volume tiers use the greatest
minimum quantity reached, while a matching account/SKU contract price takes
precedence over the book price and markup.

Promotions and coupons have inclusive effective dates and must be activated
before use. The simulator accepts up to 50 distinct `SKU-ID:quantity` lines
separated by semicolons, a quote date, destination country, target currency,
optional CRM account and coupon code. It shows calculation traces, discounts,
tax, shipping and converted totals. Tax and FX values are synthetic local
configuration; FX requires an explicit source-to-target rate on or before the
quote date. The seeded STANDARD tax rate is 19% exclusive, ZERO is 0%, and the
illustrative EUR/USD and EUR/GBP rates and B2C/DE/EUR shipping estimate are
not current or jurisdictionally valid values.

Catalog bundle SKUs are priced from their own explicit book item; the simulator
does not expand their component relationships or reserve stock. Quote
simulation is not persisted and has no audit, sales, inventory, accounting,
tax-filing or external-network side effects. These calculations are
educational examples, not production pricing, accounting or tax software.

Start the application as described in the root README. The first page shows
the fictional organization. A new session starts as Viewer; select
Administrator and submit the persona form to reveal the rename form and audit
trail. Renaming requires a nonblank name of at most 200 characters. The
change and its audit event are committed together, and both survive restart.
Switch back to Viewer to hide the administrative controls. All personas can
be selected freely; this is a teaching convenience, not secure login.
Administrators can create additional viewer or administrator
personas. Identifiers are 1–40 lowercase ASCII letters, digits, hyphens or
underscores and must begin with a letter or digit. Names are 1–80 characters
after trimming. Administrators may rename personas. Identifiers cannot be
changed and personas cannot be removed.
Administrators can change additional personas' roles, including while inactive;
previous viewer memberships are preserved on promotion and demotion, and
demoted administrators receive default-entity access. Role changes affect the
next request. Original admin and viewer roles cannot change.
Administrators can deactivate and reactivate additional
personas; their memberships and notifications are retained, but they cannot be
selected, act or receive new notifications while inactive. The original admin
and viewer cannot be deactivated. A session using a deactivated persona is
rejected until its dashboard returns it to Viewer. Any user can switch to any
active persona, including an
administrator, so these controls provide no real security.
Administrators can use **Search personas** to find identifiers, names or roles
as case-insensitive literal substrings and filter active or inactive personas.
The search and dashboard management list use pages of ten. The freely
selectable persona switcher shows the first ten active personas and the current
selection; use **Search active personas** to select another. Membership
controls for the selected entity display viewers on the current persona
management page; change that page to manage other viewers.

Administrators can select **Search all audit events** to search descriptions
case-insensitively and optionally filter by a literal actor identifier substring,
including identifiers of inactive personas. The search treats punctuation,
including `%` and `_`, as literal text. Results are newest first in pages of ten; previous/next links
retain the search. Because the list is live, new events can shift page
boundaries while browsing. The description accepts up to 100 characters, the
actor filter up to 40, and search
supports at most 1,001 pages.

The entity chooser defaults to KitchenSink Europe. Administrators may create
another fictional legal entity with a unique uppercase reference and EUR, GBP
or USD functional currency; creating one records an audit event. Administrators
can select any entity and grant or revoke viewer access to each non-default
entity. Existing and newly created entities initially grant the original
`viewer` persona access. Additional viewer personas initially have access only
to the default entity; administrators can grant access individually. Every
viewer always has access to the default entity. If a viewer's selected entity
is revoked, the next dashboard visit selects the default instead. Administrators may rename the selected entity;
its reference and functional currency cannot be changed. The choice remains
in the current session, but a new session starts with the default entity. These
freely selectable personas are not authentication or a production security
boundary.
Use **Search legal entities** to find accessible entities by reference, name
or currency and select one from the results. Search is case-insensitive and
literal, with ten results per page. Membership restrictions are applied before
pagination. The dashboard chooser lists the first ten accessible entities and
the current selection; use search to select any other accessible entity.

An administrator can select **Create platform sample** on the dashboard to
create a separate fictional `KS-DEMO` entity. Select it in the entity chooser
to explore Operations and Warehouse units, an active depot, an inactive service
center, closed FY29 and open FY30 periods, a `DEMO-SALES` number series and a
local Viewer notification. The fixed dates are synthetic, not current-year
setup. Repeating the action returns the same entity and preserves subsequent
edits; it does not reset or restore the sample. If an unrelated entity already
uses `KS-DEMO`, the action reports an error instead of changing it.

Administrators can change the selected entity's display time zone from UTC to
an available Java region ID such as `Europe/London`. Both the dashboard and
notification search display creation times in that zone, including daylight
saving where applicable. Existing event instants do not change; the global
audit trail continues to show UTC.
Administrators can also set the entity list page size to 5, 10, 20 or 50.
This controls notification search, unit, location, fiscal-period and
number-series management and search, attachment lists and job histories for the
selected entity. The default is 10; the global audit search stays at 10.

Administrators can open **Configuration snapshot history** from the job
console and run a synchronous count of open fiscal periods and active and
inactive locations and organizational units. The results are historical,
entity-scoped snapshots, not a financial or stock validation. Each request
records a new completed run. The job and audit roll back together on error;
failed attempts do not create completed snapshot rows. History uses the entity page size.
From the job console, open **Configuration readiness history** to run a
separate check for at least one open fiscal period and one active location.
Each check records either PASSED or FAILED with its counts; if it fails,
configure the missing items and run it again. Past results do not change.
This limited check does not authorize or validate posting or stock operations.
An infrastructure error does not create a readiness result. The separate
**Job execution failure history** lists unexpected runtime failures
observed by the standalone job runner, if they could be recorded after the
failed transaction. The failure message and recorded history include a reference
for the server log, which records the exception type without its message.
Older history may have no reference. Investigate the environment
and retry.
Administrators can filter readiness history by passed or failed outcome and
execution failure history by job type. Both default to all results and retain
the chosen filter while paging; new results can shift later pages.
Failure history can also search by a case-insensitive literal diagnostic
reference substring of at most 36 characters. Older records without references
only appear when that filter is empty.
An unavailable database or terminated process can prevent a failure record;
the application reports an error if recording fails. A transaction completion
error can leave the job outcome uncertain; inspect completed history before
retrying. Transaction-joining service calls are not monitored; standalone
programmatic callers can instead use the monitored job runner.

Use **Local attachments** to list, search by literal filename substring or
download files for the selected entity. The entity and location attachment
lists can also filter available or archived files; the default shows both.
Location attachment lists also support the filename filter. Changes while
browsing can shift later pages.
Administrators can upload files between 1 byte and 1 MiB. Names must start
with an ASCII letter or digit and use only letters, digits, dots, underscores
or hyphens; paths and consecutive dots are rejected. Files are stored in the
local database and are not scanned for malware. Downloads are forced as
attachments; only open files from sources you trust. Uploads above the container
limit receive HTTP 413. Administrators may archive files to prevent downloads
and restore them later; archived metadata remains visible. Permanent deletion,
versioning and links to business documents are not yet available.
Administrators can assign or unassign a file using its location selector;
inactive locations and archived files can be assigned. The location's
**Location attachments** link lists its files, including archived metadata,
in pages. Authorized personas can browse locations accessible in the selected entity;
archived files remain unavailable for download. Location selectors show the
first location page and retain the current assignment, even when it is off-page.
To choose another location, find it in **Search locations** and enter the
attachment ID shown on the attachment list.

Administrators can create and rename organizational units within the selected
entity and move them between top level and other units. References are unique within the
entity. A unit cannot be moved below itself or one of its descendants. Both
personas can see units in entities they can access; unit hierarchy does not
grant or restrict access. Administrators can deactivate or reactivate units;
inactive units remain visible and editable. Status is informational: children
are unaffected and active units can still be placed under an inactive parent.
Use **Search organization units** for a paged, case-insensitive literal
reference or name search with an optional status filter. The dashboard unit
management list is paged too; unit, location, fiscal-period, series and persona page navigation
preserves the other lists' pages. A management action returns them to their first pages.
Parent and location assignment selectors offer units on the current unit page
plus the existing selection. To create a child under another unit or assign a
location to it, find that unit using search and use its action form; location
search displays location IDs. Unit search also lets an administrator move a
unit by entering a parent ID, or clear the parent for a top-level unit.

Authorized personas can see the selected entity's locations. Administrators may
create a location with a per-entity uppercase reference and a name; the same
reference can be used in a different entity. Locations are not linked to stock
workflows. Administrators can set or clear a display address and rename a
location, deactivate it, or reactivate it. Inactive locations remain visible;
their state does not yet constrain stock transactions.
Use **Search locations** to find reference, name or address text as a
case-insensitive literal substring and optionally filter by active state.
Results are ordered by reference, use the entity page size and include links to
location attachments. Changes while browsing can shift later pages. Location
editing remains on the dashboard, whose management list is also paged.
After a management action the dashboard returns to the first location page.
Administrators may assign a location to an organizational unit in the same
entity or leave it unassigned. The assignment is informational and can include
inactive units or locations.

Administrators can send a local notification to any active registered persona within the
selected entity. The recipient sees the newest 100 notices for that entity
and can mark them read. Switching entity or persona changes the inbox; read
state survives restart. Sending and the first read are audited. This is an
in-app simulation and does not send email or make outbound connections. The
dashboard recipient list shows the first ten active personas; use **Search
recipients** to send to another. Use
**Search all notifications** to search the current inbox by case-insensitive
literal message text, including `%` and `_`. Results use the entity page size and can
also be filtered to read or unread notices. Pages can shift when notifications
arrive or their read state changes; marking one read returns to the dashboard.

Administrators can create a document number series in the selected entity.
For example, code `SALES` and prefix `S-` allocate `S-1`, `S-2`, and so on.
Enter a stable retry key for each logical allocation; resubmitting that key
returns the original number without advancing the series. Use a distinct key
for a different allocation. References are unique within a series, not
necessarily across series. A series stops after 999999999, and the number is
only durable after its transaction commits.
Administrators can use **Search number series** to find codes or prefixes as
literal case-insensitive substrings. The search and dashboard list are paged; the
dashboard allocation selector shows the current page, and each search result
provides an allocation form for that series.

Administrators can create a fiscal period for the selected entity using ISO
dates such as `2028-01-01`. Both boundaries are inclusive; periods cannot
overlap, including with closed periods. Closing an open period is irreversible.
Authorized personas can use **Find fiscal period** to look up an open or closed
period covering a date in the selected entity; a gap is shown explicitly.
They can also use **Search fiscal periods** to filter a paged list by literal
name and open/closed state. The dashboard management list is paged separately.
This currently configures the calendar only: posting workflows do not yet
exist. The platform provides a transactional open-period guard for those
future workflows, but the lookup itself does not authorize posting.

If the page is unavailable, check Java 25, the build result, the port and
startup logs. To use a different local port, supply `--server.port=8081` to
the launch script. If H2 reports that its database is locked, stop the other
instance; do not remove its data while it is running. Stop the application
before using the explicitly confirmed reset command in the README.
