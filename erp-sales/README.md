<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Sales

AI-generated educational example. Not production software.

`erp-sales` owns direct and quote-backed sales orders, credit decisions,
commercial amendments, order-linked Inventory reservations and issues, return
authorizations, commission estimates and shipped-quantity billing allocations.
Its only business-module dependencies are the public APIs of Platform, CRM,
Catalog, Pricing, Inventory and Quotations. Sales does not write tables owned
by those modules.

## Order creation and credit

Direct orders snapshot customer identity from CRM, SKU identity and units from
Catalog, and dated price, discount, tax and currency values from Pricing.
Negotiated prices are allowed only with a reason and are marked separately
from catalog pricing. An accepted quote can be converted only for eligible
accepted quantities; conversion eligibility and the Sales order are recorded
in the same local transaction. Unique entity-scoped references and exact
normalized payloads make creation retries idempotent.

Draft orders become OPEN when submitted against an APPROVED CRM credit status;
otherwise submission records an ON_HOLD order. Releasing a hold checks current
CRM credit again. No order changes CRM credit, creates a receivable or posts a
ledger entry.

## Accepted checkout-source import

`createOrderFromCheckout` accepts a complete version-1 source snapshot without
calling Pricing to recalculate its amounts. The source persona must be the
calling administrator, the target and captured functional currencies must
match the current entity currency, and the same-entity customer, source
price-book currency, and current SKU code/base unit are checked through public
APIs. Sales retains the source identity, address revisions, shipping/tax data,
FX evidence, and source/target line amounts in its own immutable tables.

The order follows normal credit policy: only an APPROVED CRM account proceeds
to submission and stock reservation. Every line is reserved through Inventory
inside the same transaction; an invalid source, credit hold or stock shortage
leaves no partial order, source snapshot, reservation, history or audit. The
entity/source-checkout identity and order reference bind exact retries to one
payload; conflicting retries fail. Direct and accepted-quote order creation
retain their original Pricing behavior. This public operation is intended for
the future Workflow source mapping and is not wired into the current web or
Storefront path. It creates no invoice, payment, refund or accounting posting.

## Quantities and lifecycle

Each line tracks ordered, reserved, shipped, cancelled, returned and invoiced
quantities independently. The database enforces
`reserved + shipped + cancelled <= ordered`,
`returned <= shipped`, and `invoiced <= shipped`. A reservation is for a
specific line quantity and delegates stock allocation to Inventory. Releasing
an active reservation restores backlog quantity; fulfillment issues stock
through Inventory and atomically transfers the quantity from reserved to
shipped. Stable request hashes reject changed retries. Split reservations and
partial shipments are supported. An amendment requires a positive quantity at
six-decimal precision no lower than reserved + shipped + cancelled units;
equality is allowed. Quote-based orders cannot exceed their accepted quantity
or change the quoted unit price. Each permitted amendment keeps its before/after
commercial snapshot and history.

Orders transition from DRAFT to ON_HOLD or OPEN, then through PARTIALLY_RESERVED,
READY_TO_FULFILL, PARTIALLY_FULFILLED, FULFILLED, PARTIALLY_CANCELLED or
CANCELLED as their quantities change. A hold can only be released after CRM
approval. Shipped quantities cannot be cancelled; cancelling remaining
quantities releases active reservations and preserves the shipped history.
Lifecycle events, amendment snapshots and Platform audit events are recorded
transactionally.

Returns follow REQUESTED → APPROVED or REJECTED. Pending and approved
authorizations both consume the available return allowance, so requests cannot
exceed shipped quantity less existing authorizations. Approval rechecks the
limit under the order lock. This is an authorization only: it does not receive
stock, create a credit note or refund money. Those downstream effects belong
to Workflow prompt 23.

## Customer commitments

An administrator may record one simulated in-app customer commitment when the
current CRM credit status is APPROVED; the Sales order may remain ON_HOLD until
the separate hold-release command. The append-only event captures the
customer-promised date, entity time zone, accepted and Sales-recorded instants,
and every order line's quantity and unit. When Catalog can resolve conversion,
each line also snapshots its product-base quantity and unit; otherwise both
base fields remain null. Exact entity-scoped request retries are idempotent; no
external document reference is recorded and
the Sales order status and quantities do not change.

Customer-accepted amendments append a complete replacement line snapshot;
customer cancellations append selected line quantities and available base
snapshots. Both affect the effective commitment only when acceptance and Sales
recording occur before the previous promised date begins in its captured time
zone. Late events are
retained as ineffective history and do not change Sales lifecycle or quantities.
Existing orders are not backfilled with inferred customer commitments.

`SalesService.searchOrderPromiseEvidence` exposes a bounded, deterministic
order/event/line history read. It includes orders created by the inclusive
`asOf` cutoff, every promise event whose customer-accepted and Sales-recorded
instants are also at or before that cutoff, and one `NO_PROMISE` row for an
order without visible commitment evidence. A null token starts page zero;
the returned UUID token binds the actor, entity, exact cutoff and committed
Sales watermark for 30 minutes. New orders and commitment events receive a
transaction-serialized watermark so an in-flight write or a later write cannot
shift pages; legacy rows remain at watermark zero. This Sales-owned read does
not query another module or add a Reporting screen.

The public accepted-quote cohort API reads Quotations acceptance history, and
the Sales conversion API counts linked order creation instants for the accepted
revision in the exact 30-day observation window and through the supplied
inclusive cutoff. These bounded module APIs do not add a Reporting screen or
read another module's tables.

## Calculations

Money uses EUR or the selected Pricing book currency, two decimal places and
HALF_UP rounding. Quantities use six decimal places. For negotiated
tax-exclusive pricing, `extended = round(quantity × unit price, 2)`,
`tax = round(extended × tax rate, 2)` and `gross = extended + tax`. For
tax-inclusive pricing, gross is the rounded extension,
`net = round(gross / (1 + tax rate), 2)`, and `tax = gross - net`.

For 2 units at EUR 80.123 with 19% exclusive tax, extended/net rounds from
EUR 160.246 to EUR 160.25; tax rounds from EUR 30.4475 to EUR 30.45; gross is
EUR 190.70. Amending to 3 units recalculates from unit price rather than
scaling the already-rounded old total: net EUR 240.37, tax EUR 45.67 and gross
EUR 286.04. At a 5% commission estimate rate, commission is
`round(net × rate / 100, 2)` = EUR 12.02. Commission is an estimate only and
is reduced proportionally for cancelled quantities; it has no payroll or
Accounting effect.

## Operator workflow and verification

The local Sales pages provide multi-line direct and accepted-quote order entry,
order search/detail and timeline, credit holds, backlog, return decisions,
commission estimates and billing candidates. Billing candidates include
shipped quantity less prior allocations. The public billing API records
allocations only up to the shipped, uninvoiced remainder. Exact entity/source/
order/line/quantity retries are no-ops; changed quantities on the same key are
rejected without duplicate history or audit. Allocations do not create invoices.
Concurrent exact fulfillment retries return the original Inventory movement;
concurrent exact invoice-allocation retries do not duplicate quantities,
history or audit events, even when the remaining billable quantity is smaller.
A rejected over-allocation does not consume its source key: correcting the
quantity and retrying with that key records one allocation, and an exact replay
remains a no-op.
All routes are local,
entity-scoped and use the repository's persona model; personas are not
production authentication.

Migrations V09001 through V09005 own the Sales schema. SA-001 through SA-019 in
`docs/business-rules.md` link the rules to service/database, MVC and packaged
distribution tests. Schema and ownership are listed in
`docs/data-dictionary.md` and `docs/data-ownership.md`; the integration
boundaries and operator steps are in `docs/financial-postings.md`,
`docs/module-dependencies.md` and `docs/user-guide.md`.

## Fulfillment handoff

The packaged HTTP acceptance flow reserves a Sales order line, creates and packs
a Fulfillment shipment, restarts the named-module application, then confirms
the shipment. Replaying confirmation leaves the shipment confirmed and the
Sales shipped quantity unchanged; the flow also verifies the order quantities
after restart. Fulfillment owns shipment persistence and inventory issue
effects, while Sales owns the resulting shipped-quantity snapshot.
