<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Dashboard metric sources and read contracts — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REQ0001-07 / issue #801. Parent epic #794. Requirement REQ-0001 (R4, R5, R6); UI specification `specs/30-ui-design.md` sections 6 and 11.
- **Status:** **PROPOSED, documentation only.** No application code, migration or registration is added. Every signature below is a proposal; nothing is `AVAILABLE`. This file records the verdicts and does not decide business definitions that belong to an owning role. Those are listed as **decisions requested**.
- **Evidence baseline:** `origin/master` `a1e76cc7be9e0b6dbb83ed26dc9f80ee765c3a6f`. Method names and records below were read from the public `api` packages at that SHA. `erp-reporting` currently exposes only `ReportingService.financialDashboard`, `projectMargin`, `inventoryAging` and `overdueBalances`. The dashboard (`dashboard.html:58-63`) shows Open Orders, Inventory Value, Aging Receivables, Purchase Pipeline, Service Tickets and Risk Alerts as "Not available", and has no Revenue YTD card, charts, transaction table, task panel or store panel.

## 1. Cross-cutting rules (apply to every contract)

1. **Read only, entity scoped.** Every method takes `(Actor actor, long entityId, ...)`, requires entity read access (`SecurityException` otherwise), writes nothing and records no audit. The dashboard GET stays free of mutation.
2. **Authorization per source.** A metric is shown only if the owning API authorizes the actor. A `SecurityException` from one source suppresses that card (listed as "not available to this persona"), not the whole page.
3. **Currency.** Receivables posting (`requireFunctionalCurrency`), Accounting statements and Inventory FIFO valuation are in the entity functional currency. Purchase orders carry a supplier `currency` and may differ. Any amount that can mix currencies is returned **per currency**, never summed. No conversion is invented; FX conversion is not claimed.
4. **As-of semantics.** Receivables `aging(asOf)` and Inventory `valuation` read **current** open balances and FIFO layers: `asOf` only moves the aging bucket boundary. They cannot reproduce a past date. A metric computed this way gets **no comparator** ("No comparison available") until its owner provides a historical read. A true zero is shown as zero, absence as "not yet reported".
5. **Bounded reads.** Existing search APIs cap `size` at 100 and `page` at 1000. A contract that would need to page through every row to total it is classified as **needs a new owner aggregate**. Counts derived from `Page.total` with `size = 1` are acceptable (one call per status).
6. **Module edges.** `erp-reporting` presently requires foundation, platform, accounting, risk and projects (`docs/module-dependencies.md:25`). Reading the sources below adds `reporting -> sales, receivables, procurement, inventory, service, catalog, storefront` (and `payables` for tasks). None of these modules requires Reporting (only `app` does), so the graph stays acyclic. **Core owns** the `module-info`, Maven and `docs/module-dependencies.md` change as a prerequisite leaf (contract R0).
7. **Drilldown.** Every card links to its owner's existing filtered list (for example `/sales?status=...`). The link target and filter are part of each contract's UI follow-up and are not new routes.

## 2. Verdict table

| # | Metric | Owner | Existing public read (at `a1e76cc7`) | Verdict | Contract |
| --- | --- | --- | --- | --- | --- |
| 1 | Revenue YTD | Accounting | `AccountingService.profitAndLoss(actor, entityId, from, to)` returns `StatementRow(accountId, accountCode, accountName, amount)` (revenue positive); `accounts(actor, entityId, activeOnly)` gives `AccountType` (`REVENUE`). Comparator through a second `profitAndLoss` call on the prior year | **Buildable from existing contracts**, subject to **decision D1** (fiscal-year start) | R2 |
| 2 | Open Orders | Sales | `SalesService.searchOrders(actor, entityId, text, SalesOrderStatus, page, size)` returns `SalesPage(entries, total, hasNext)`; `SalesOrder` has `status`, `currency`, `netAmount`, `grossAmount`, `orderDate` | **Count buildable** from `total` per status, subject to **D2**. Order value needs an owner aggregate | R1 |
| 3 | Inventory Value | Inventory | `InventoryService.valuation(actor, entityId, warehouseId)` returns `InventoryValuation(totalValue, rows)` (FIFO, current) | **Buildable** (current value only, no comparator) | R3 |
| 4 | Aging Receivables | Receivables | `ReceivablesService.aging(actor, entityId, asOf)` returns all five `AgingBucket(code, amount, invoiceCount)`, including empty ones; `CURRENT`, `DAYS_1_30`, `DAYS_31_60`, `DAYS_61_90`, `DAYS_90_PLUS` | **Buildable** (current open balances, no comparator). Overdue = all buckets except `CURRENT` | R4 |
| 5 | Purchase Pipeline | Procurement | `ProcurementService.searchPurchaseOrders(actor, entityId, text, String status, page, size)`; `PurchaseOrder(total, currency, status, lines)`; `PurchaseOrderLine.outstandingQuantity()` and `unitPrice` | **Needs a new owner aggregate** (per-currency remaining value would need every PO paged). Net/gross convention is **D3** | R6 |
| 6 | Service Tickets | Service | `ServiceTicketService.searchTickets(actor, entityId, text, String state, page, size)` returns a page with a total; `ServiceTicketState` | **Buildable** from per-state counts (`OPEN`, `IN_PROGRESS`, `WAITING_FOR_PARTS`) | R5 |
| 7 | Risk Alerts | Risk | `RiskService.searchRiskItems(..., RiskItemStatus, ...)`, `searchIncidents`, `score(...)` (`RiskBand`). `RiskItem` has `inherentScore`, no severity or "alert" | **Not yet reported**: no alert or severity definition exists (**D4**) | R9 |
| 8 | Sales trend (revenue and order count) | Accounting and Sales | Revenue: `profitAndLoss` per bucket. Order count by date: **absent** (`searchOrders` has no date filter) | Revenue series **buildable but one call per bucket**; order series **needs a Sales aggregate**. Series is "not yet reported" until both exist | R2b, R1b |
| 9 | Inventory by category | Inventory and Catalog | `valuation` rows carry `skuId` only; category is `CatalogSku.categoryCode` (`CatalogService.searchSkus`, paged) | **Needs an Inventory aggregate** (join belongs in Inventory, which already requires Catalog) | R3b |
| 10 | Receivables aging chart | Receivables | Same read as row 4 | **Buildable**; chart total equals the card total by construction | R4 |
| 11 | Recent transactions | Accounting (journals) and owners | `searchJournals(actor, entityId, text, JournalStatus, page, size)` returns `JournalEntry(reference, sourceType, sourceReference, journalDate, description, status, currency, lines)`. No customer or supplier, no document type taxonomy | **Not yet reported**: needs a cross-owner feed definition (**D5**) | R8 |
| 12 | Workflow tasks and approvals | Several | No task or inbox contract. Approval states exist per owner (`PayableInvoiceStatus.PENDING_APPROVAL`, Procurement `SUBMITTED` POs and requisitions, `SalesService.holdQueue`, Risk `SUBMITTED`). `PlatformService.searchNotifications` holds messages, not actionable tasks | **Not yet reported** | R10 |
| 13 | Online-store panel | Storefront and Catalog | `StorefrontService.searchProducts(actor, entityId, text, page, size)` returns `StorefrontItem(skuId, sku, name, categoryCode, unitCode, weightGrams, available)`; `CatalogImage` exists. **No price** in `StorefrontItem` (`previewCart` is cart-bound) | **Products and availability buildable**; **price not available** (omit price, never invent) | R7 |

## 3. Per-metric analysis and PROPOSED contracts

All types in `org.kitchensink.erp.reporting.api`. The Reporting service composes owner public APIs inside one read-only, repeatable-read transaction, as `financialDashboard` already does (`reporting-ledger-dashboard-contract.md`). A common envelope keeps availability honest:

```java
public enum MetricAvailability { AVAILABLE, NOT_YET_REPORTED, NOT_AUTHORIZED }

/** One KPI. Only AVAILABLE carries a value; a zero is a real zero. */
public record DashboardMetric(String code, MetricAvailability availability, BigDecimal value,
        String currency,                    // null for counts
        Optional<MetricComparison> comparison,
        String detailPath,                  // existing filtered list
        LocalDate asOf) {}

/** Present only when a real prior value was read. */
public record MetricComparison(String label, BigDecimal previous, BigDecimal delta) {}

public record DashboardMetrics(LegalEntity entity, LocalDate asOf, List<DashboardMetric> metrics) {}
// ReportingService: DashboardMetrics dashboardMetrics(Actor actor, long entityId, LocalDate asOf);
```

`NOT_YET_REPORTED` and `NOT_AUTHORIZED` metrics are returned so the page names them in the single muted line below the strip (REQ-0001-R5). The page never fabricates a card.

### 3.1 Revenue YTD (R2) — buildable from existing contracts

- **Source:** `AccountingService.profitAndLoss(actor, entityId, startsOn, asOf)`. Revenue rows are positive. Posted revenue excludes tax because VAT posts to liability accounts, and credit notes post against revenue, so "net of credits, exclusive of tax" follows from the ledger. Reporting selects rows whose account is `AccountType.REVENUE` using `accounts(actor, entityId, false)`; no foreign table is read.
- **Currency:** entity functional currency, single value.
- **Comparator:** the same date range one year earlier, with a second `profitAndLoss` call. "No comparison available" when the prior range has no posted revenue rows **and** precedes the first fiscal period. A prior range with periods but no revenue is a real zero.
- **D1 (Finance/Core):** the `fiscalPeriods`/`fiscalPeriodOn` API has named periods, not a "fiscal year" with a start date. **Decide** how `startsOn` is derived (for example the start of the earliest consecutive fiscal period in the as-of calendar year, or 1 January). This document does not choose.
- **Precision:** the existing statement rounds to two decimals; no extra rounding.

### 3.2 Open Orders (R1) and order-count series (R1b)

- **Existing:** `searchOrders` with a status returns `total`. Open = confirmed and nonterminal. Statuses at `a1e76cc7`: `DRAFT` (not confirmed), `ON_HOLD`, `OPEN`, `PARTIALLY_RESERVED`, `READY_TO_FULFILL`, `PARTIALLY_FULFILLED` (open), `PARTIALLY_CANCELLED`, `FULFILLED`, `CANCELLED` (terminal).
- **D2 (Sales):** whether `ON_HOLD` (submitted, awaiting credit review) counts as open. Proposal for review: include it, because the order is confirmed and not terminal, and name the rule on the card. Sales decides.
- **Proposed Sales contract (value and trend):**

```java
public record SalesOrderSummary(String currency, long orderCount, BigDecimal netAmount) {}
// SalesService (PROPOSED): List<SalesOrderSummary> openOrderSummary(Actor actor, long entityId);   // per currency
public record SalesOrderDayCount(LocalDate day, long orderCount) {}
// SalesService (PROPOSED): List<SalesOrderDayCount> orderCountByDay(Actor actor, long entityId,
//         LocalDate from, LocalDate to);   // inclusive, excludes DRAFT and CANCELLED, by orderDate
```

- The card can ship first with a count only (existing `total` calls, at most six per page load). Value and the sales trend wait for the Sales aggregates. Comparator for the count needs a historical count; the order-day series provides it, so "No comparison available" until R1b.

### 3.3 Inventory Value (R3) and inventory by category (R3b)

- **Existing:** `valuation(actor, entityId, null)` returns `totalValue`, FIFO carrying cost, functional currency. The UI specification asks for the "existing accounting policy"; Inventory's documented policy is FIFO carrying cost, and this document does not claim it reconciles to the ledger inventory account. Label the card "FIFO carrying cost".
- **Comparator:** none (current layers only). "No comparison available."
- **Category chart:** `InventoryValuationRow` has no category. Proposed Inventory contract, since Inventory already requires Catalog:

```java
public record InventoryCategoryValue(String categoryCode, String categoryName, BigDecimal value, BigDecimal quantityShare) {}
// InventoryService (PROPOSED): List<InventoryCategoryValue> valuationByCategory(Actor actor, long entityId, Long warehouseId);
```

Sum of categories equals `valuation(...).totalValue` (exactly, same transaction); SKUs without a category are grouped under an explicit `UNCATEGORIZED` row. Top-N plus "Other" is a presentation rule applied after the exact list.

### 3.4 Aging Receivables (R4) — card and chart

- **Existing:** `aging(actor, entityId, asOf)` returns five buckets with `amount` and `invoiceCount`. Card value = total open (sum of buckets); overdue shown separately = sum of the four overdue buckets. Chart slices = the five buckets; the donut total equals the card total. A zero total shows the empty state.
- **Caveat:** the implementation sums `open_balance` of `POSTED` invoices for the entity with no date reconstruction, and posting requires functional currency, so the single currency is the entity currency. Customer-level or past as-of reads are not available.
- **Existing Risk read** `overdue(...)` returns ledger-keyed `OverdueBalance`; the dashboard uses the Receivables API as the owner so card and detail agree.

### 3.5 Purchase Pipeline (R6) — needs an owner aggregate

- **Gap:** remaining committed value is `sum(outstandingQuantity x unitPrice)` over lines of open POs; `searchPurchaseOrders` has no aggregate, caps `size` at 100 and PO currency may differ from functional, so Reporting would have to page every PO.
- **D3 (Procurement):** net or gross convention and whether `SUBMITTED` (awaiting approval) is committed. The UI spec asks for the convention to be documented; Procurement decides. Proposal for review: statuses `APPROVED`, `ACKNOWLEDGED`, `PARTIALLY_RECEIVED`, line net price excluding tax and landed-cost estimates.

```java
public record PurchasePipelineLine(String currency, long orderCount, BigDecimal remainingNet) {}
// ProcurementService (PROPOSED): List<PurchasePipelineLine> purchasePipeline(Actor actor, long entityId);   // per currency
```

- Until it exists, **Purchase Pipeline is "not yet reported".**

### 3.6 Service Tickets (R5) — buildable

- **Existing:** `searchTickets(actor, entityId, null, state, 0, 1).total()` per state. Nonterminal = `OPEN`, `IN_PROGRESS`, `WAITING_FOR_PARTS`. Note `COMPLETED_NO_PARTS` may return to `OPEN` (`ServiceTicketLifecycle`), so completed is not strictly terminal; the card counts the current state only.
- **Comparator:** none. "Fewer is better" is not asserted until a metric is defined by the Service owner.
- **Cost:** three one-row calls per load. A single `ticketCountsByState` Service aggregate is an optional later optimization, not required.

### 3.7 Risk Alerts (R9) — not yet reported

- **Gap:** Risk exposes `RiskItem` (`inherentScore`, `RiskItemStatus`), `RiskIncident` (`severity` as an `int`, open/closed) and a weighted `RiskScoreComponents(band)`. None is an "alert", and no severity scale is documented for items.
- **D4 (Risk):** define an actionable alert (for example open incidents by severity, or items in `APPROVED`/`MITIGATING` by score band) and its severity labels. This document does not invent one. **Listed as not yet reported** until Risk publishes a definition and a count read.

### 3.8 Sales trend (R2b, R1b)

- Two series on separate labeled axes. Revenue per bucket from `profitAndLoss` (one call per bucket; for 30 days, a quarter and 12 months the fixed bounds are 30, 13 or 12 calls), or one Accounting aggregate:

```java
public record PeriodAmount(LocalDate from, LocalDate to, BigDecimal amount) {}
// AccountingService (PROPOSED): List<PeriodAmount> revenueByPeriod(Actor actor, long entityId, LocalDate from, LocalDate to, Granularity g);
```

- Order count from R1b. Both series come from posted ledger and order dates and cover the same buckets. **The trend stays "not yet reported" until both exist**, because showing one series under a two-series title would be misleading. Period selectors (30 days, quarter, 12 months) are bucket parameters, not new definitions.

### 3.9 Recent transactions (R8) — decision first

- **Existing:** journals have `sourceType`, `sourceReference`, date, status and currency, but no counterparty and no mapping to All/Sales/Purchases/Payments.
- **D5 (Accounting with Receivables/Payables):** decide the mapping from `sourceType` to the filter groups and where customer/supplier names come from. Reporting must not join foreign tables. Until decided: **not yet reported**. Existing owner lists (invoices, payments, orders) remain the detail pages.

### 3.10 Workflow Tasks and Approvals (R10) — not yet reported

- **Gap:** there is no task inventory, no per-actor "can I approve this" read and no due date concept. Per-owner pending-approval reads would each be new (Payables `PENDING_APPROVAL`, Procurement `SUBMITTED`, Sales `holdQueue`, Risk `SUBMITTED`). Each owner would publish `pendingApprovals(actor, entityId, page)` with the same authorization the approve action uses.
- **Order:** last, after the five decisions above; not part of the first release of the dashboard.

### 3.11 Online Store (R7) — partial

- **Existing:** `searchProducts(actor, entityId, null, 0, 3)` returns items with `available` stock and `categoryCode`. `CatalogImage` gives a local image where one exists, otherwise the category placeholder.
- **Gap:** no price in `StorefrontItem`. **Omit price** until Storefront or Pricing publishes an item price read for a stated price book and currency. No ratings (unsupported).

## 4. Implementation order (one package each)

Each row is one Planning package; each is followed by its card or chart in a UI leaf.

| Order | Package | Owner role | Blocked by |
| --- | --- | --- | --- |
| R0 | Reporting module edges and `DashboardMetric` envelope, `dashboardMetrics` skeleton returning `NOT_YET_REPORTED` for all | Core (edges, `module-info`, docs), Integration (service) | none |
| R4 | Aging Receivables card and aging chart | Integration | R0 |
| R5 | Service Tickets card | Integration | R0 |
| R3 | Inventory Value card | Integration | R0 |
| R2 | Revenue YTD card with prior-year comparator | Integration | R0, D1 |
| R1 | Open Orders count card | Integration | R0, D2 |
| R3b | Inventory-by-category chart: `valuationByCategory` | Inventory, then Integration | R0 |
| R1b, R2b | Sales trend: `orderCountByDay`, `revenueByPeriod` | Sales, Accounting, then Integration | R0, R1 |
| R7 | Online-store panel (no price) | Integration with Storefront | R0 |
| R6 | Purchase Pipeline: `purchasePipeline` | Procurement, then Integration | D3 |
| R9 | Risk Alerts definition and read | Risk, then Integration | D4 |
| R8 | Recent transactions feed | Accounting/Receivables/Payables, then Integration | D5 |
| R10 | Workflow tasks and approvals | Each approving owner, then Integration | R8 decisions |

Rationale: the first five cards use existing contracts and have no cross-owner decision except D1/D2, so they land fastest; aggregates that need an owner leaf follow; items needing a definition come last and stay on the "not yet reported" line meanwhile.

## 5. Metrics listed as "not yet reported" until their producers exist

Purchase Pipeline (R6), Risk Alerts (R9), Sales trend (R1b/R2b), Inventory by category (R3b), Recent transactions (R8) and Workflow tasks (R10). Open Orders value and the store price are also unavailable, but the count card and the product panel respectively do not need them. Revenue YTD is "not yet reported" until D1 is decided.

## 6. Decisions requested

| # | Question | Decider |
| --- | --- | --- |
| D1 | How is the fiscal-year start for Revenue YTD derived from Platform fiscal periods? | Finance with Core |
| D2 | Does `ON_HOLD` count as an open order? | Sales |
| D3 | Pipeline net/gross convention and whether `SUBMITTED` POs count | Procurement with Finance |
| D4 | What is a risk alert and its severity scale? | Risk |
| D5 | Transaction type groups and counterparty source for the Recent Transactions feed | Accounting, Receivables, Payables |

## 7. Tests the follow-up packages must include

Exact-value tests against a deterministic fixture for each metric; a true zero versus not-yet-reported; entity isolation; viewer versus administrator authorization; chart totals equal card totals and equal the linked detail list; no mutation on GET; per-currency separation for pipeline; no comparator when no prior data exists; query-count bound for the dashboard load.

## 8. Review request

After merge, Planning requests exact-blob reviews from Finance (D1, D3), Sales (D2, R1), Inventory (R3b), Procurement (R6), Risk (R9), Service (R5), Receivables (R4, D5), Accounting (R2, D5), Core (R0) and Storefront (R7), and publishes one implementation package per row in section 4. Open items are the decisions in section 6.

## 9. Correction after exact-blob reviews of `bf45ecba` (PROPOSED, append-only)

Finance (#816) returned ACCEPT; Core (#814), Logistics (#815) and Manufacturing (#817) returned REVISE on blob `bf45ecbae2e1d282b2dead8b4a81c4d027f091e9`. Sections 1 to 8 stay as merged. Where this section conflicts with them, **this section supersedes them**; the superseded points are listed in 9.7. Everything remains **PROPOSED**; nothing is `AVAILABLE`; no code, migration or registration is added. Source was re-read at `origin/master` `8da8e2ab`.

### 9.1 Service Tickets: a new Service aggregate is needed (blocking, #817)

Section 3.6 and verdict row 6 were wrong: `ServiceTicketPage` is `(entries, page, size, hasNext)` and has **no `total`** (`hasNext` comes from reading `size + 1` ids), so a count cannot be taken from one `size = 1` call. Rule 5 of section 1 ("counts derived from `Page.total`") applies to Sales (`SalesPage.total` exists) but **not** to Service. The "one-row calls" and "three calls per load" text is withdrawn.

**Verdict:** Service Tickets **needs a new Service-owned aggregate**; the card is "not yet reported" until it exists. PROPOSED, owned by Service:

```java
public record ServiceTicketStateCount(ServiceTicketState state, long count) {}
// ServiceTicketService (PROPOSED): List<ServiceTicketStateCount> ticketCountsByState(Actor actor, long entityId);
```

The list contains **every** `ServiceTicketState` in enum order, with `0` for an empty state, so a true zero is distinguishable from an absent source. Entity access is required and the read is read-only. The dashboard value is the sum of `OPEN`, `IN_PROGRESS` and `WAITING_FOR_PARTS`. **`COMPLETED_NO_PARTS` and `COMPLETED_WITH_PARTS` are excluded from the nonterminal sum, as is `CANCELLED`**, even though `COMPLETED_NO_PARTS` may later reopen to `OPEN`; the card counts the current state only. No comparator until Service defines one. In section 4, package R5 becomes "Service `ticketCountsByState` (Service), then the card (Integration)", blocked by R0 only.

### 9.2 Online store: price and currency are required (blocking, #814)

`specs/30-ui-design.md` section 6 requires price and currency on every product card. Section 3.11 and section 5 wrongly said the panel could ship without a price; that is withdrawn. **The Online Store panel is "not yet reported" in full until a price context exists**; products and stock alone do not satisfy the panel.

Source facts: `StorefrontItem` has no price. `PricingService.bookItems(actor, entityId, priceBookId)` returns `PricingBookItem(skuId, sku, name, unitPrice, taxCategoryCode, tiers)`. `PricingPriceBook` carries `currency`, `channel`, `status` and an optional `customerAccountId`. `searchPriceBooks(..., PricingChannel, PricingStatus, page, size)` can filter to B2C and ACTIVE, but the schema permits several books and **no default Storefront book is defined**. `StorefrontService.previewCart` needs an explicit book, target currency and cart, so it cannot supply a general card price.

**D6 (Pricing and Storefront), PROPOSED rule for decision:** the dashboard price context is the entity's single `ACTIVE` B2C price book with no `customerAccountId`. If there is none, or more than one, the panel is `NOT_YET_REPORTED` (no guessing). The displayed price is `PricingBookItem.unitPrice` (the base price, tiers ignored) in that book's `currency`, labeled as tax-exclusive. This uses a **direct `reporting -> pricing` edge** in addition to `reporting -> storefront` and `reporting -> catalog` (image through `CatalogService.image`); Pricing does not depend on Reporting, so the graph stays acyclic and Core owns the `module-info`, Maven and `docs/module-dependencies.md` change inside R0. Stock stays an **informational, non-reserving snapshot** (`StorefrontItem.available`) and is labeled so. No ratings. In section 4, package R7 is blocked by D6 as well as R0.

### 9.3 Inventory by category: value share, not quantity share (blocking, #815)

`InventoryCategoryValue.quantityShare` is meaningless across SKUs with different base units. The record is replaced by:

```java
public record InventoryCategoryValue(String categoryCode, String categoryName, BigDecimal value, BigDecimal valueShare) {}
// valueShare = category FIFO value / total FIFO value, scale 4, HALF_UP; absent (not zero) when the total is 0.00
```

Shares are of **FIFO carrying value** only; quantity is not reported per category. Category values still sum exactly to `valuation(...).totalValue`. A zero total returns the empty list and the chart shows its empty state, never a full ring. Displayed percentages use the consistent rounding of spec section 6; because shares are rounded for display, the exact `value` column is the reconciling figure.

### 9.4 Decisions recorded as PROPOSED positions

| # | Position (not yet a final decision unless stated) | Source of the position |
| --- | --- | --- |
| D1 | Revenue YTD stays `NOT_YET_REPORTED`. `FiscalPeriod` is `(name, startsOn, endsOn, closed)` with no fiscal-year membership. Do not infer a start from a name, a `startsOn` or the calendar year. Core publishes an explicit boundary rule or an annual-period guarantee; then R2 proceeds | Finance #816, Core #814 |
| D2 | Count `ON_HOLD` as open: submitted and nonterminal, with reservation prohibited until credit review. Counted statuses: `ON_HOLD`, `OPEN`, `PARTIALLY_RESERVED`, `READY_TO_FULFILL`, `PARTIALLY_FULFILLED`. Core recommends; Core decides for Sales and has not objected | Core #814 |
| D3 | Net, tax-exclusive PO line price (`unitPrice x outstandingQuantity`), no tax and no landed-cost estimate, **exclude `SUBMITTED`**, count `APPROVED`, `ACKNOWLEDGED` and `PARTIALLY_RECEIVED` only while a line's outstanding quantity is positive, totals per PO currency. The current PO model has no tax amount | Logistics #815 (**Finance concurrence still required**) |
| D4 | An alert is an `OPEN` operational `RiskIncident` (not a register item or entity score). Incident severity is `0-100`; labels reuse the `RiskBand` cutoffs as a proposed display rule: `LOW` 0-29, `MEDIUM` 30-59, `HIGH` 60-79, `CRITICAL` 80-100. `searchIncidents` has no total, so the metric stays unreported until a bounded count-by-severity read exists in Risk | Finance #816 |
| D5 | Filter groups from posting source type. Sales: `CUSTOMER-INVOICE`, `CUSTOMER-CREDIT`, `CUSTOMER-DEBIT`. Purchases: `SUPPLIER-INVOICE`, `SUPPLIER-EXPENSE`, `SUPPLIER-CREDIT`. Payments: `CUSTOMER-PAYMENT`, `CUSTOMER-REFUND`, `SUPPLIER-PAYMENT`. More: `ASSET-DISPOSAL-AR`, `CUSTOMER-WRITEOFF`, reversals and every other or unknown type. Counterparty names come only from Receivables `accountName` and Payables `supplierName` snapshots through owner reads. `JournalEntry` has no counterparty, so the feed stays unreported until a bounded owner-linked read exists | Finance #816 |
| D6 | See 9.2 | Core #814 |

Finance is asked explicitly in the re-review to concur with D3.

### 9.5 Accepted without change

Revenue series from date-bounded `profitAndLoss` and revenue-account selection; Aging Receivables card and chart from `ReceivablesService.aging` with **no historical aging claim and no comparator** (`asOf` only moves bucket boundaries; open balances are current); Inventory Value as current FIFO carrying cost with no ledger-reconciliation claim; the Inventory-owned category aggregate itself; `orderCountByDay` as the order series source.

### 9.6 Effect on implementation order and the "not yet reported" list

| Package | Change |
| --- | --- |
| R5 | Service aggregate `ticketCountsByState` first, then the card. No longer buildable from existing reads |
| R7 | Blocked by D6 and R0; the whole panel is unreported until then |
| R3b | Uses `valueShare` |
| R2 | Blocked by D1 (Core rule) |
| R6, R9, R8 | Positions D3, D4 and D5 recorded above; each still needs its owner aggregate or bounded read |

"Not yet reported" now additionally lists: **Service Tickets** and the **Online Store panel** (in full). The buildable-from-existing-contracts set is reduced to Aging Receivables (card and chart), Inventory Value and the Open Orders count; Revenue YTD waits for D1.

### 9.7 Superseded points and added tests

Superseded: verdict rows 6 and 13 and the two lines of section 2 that describe them; section 3.6 (all of it); section 3.11; the `quantityShare` field of section 3.3; the section 1 rule 5 wording as applied to Service; section 4 rows R5 and R7; the sentences in section 5 that treat the store panel and Service Tickets as buildable; and the "Open Orders value" and "store price" remarks that imply the panel is partly available. Retained: everything else.

Added to section 7: `ticketCountsByState` returns every state including zeros and the dashboard sums exactly `OPEN + IN_PROGRESS + WAITING_FOR_PARTS`; a completed or cancelled ticket never counts; the store panel is `NOT_YET_REPORTED` with zero or two active B2C books and shows price and currency with exactly one; the price shown equals `bookItems.unitPrice` in the book currency; category `valueShare` values are computed from value only, are absent for a zero total, and the category values sum to the valuation total; Open Orders counts `ON_HOLD`.

After merge, Planning publishes new exact-blob reviews for Finance, Core, Logistics and Manufacturing.

## 10. Second correction after exact-blob reviews of `14d96787` (PROPOSED, append-only)

Logistics (#853) returned ACCEPT; Core (#852) and Finance (#854) returned REVISE on blob `14d96787fcecef84cea7bf860b699eed645ab989`; Manufacturing (#855) confirmed the Service, store, category and D1 corrections and flagged the same D2 ownership point as Core. Sections 1 to 9 stay as merged. Where this section conflicts with them it **supersedes them** (listed in 10.3). Everything remains **PROPOSED**; nothing is `AVAILABLE`; no code, migration or registration is added. Source was read at `origin/master` `b3a7198c`.

### 10.1 D2 ownership: a recommendation, not a decision (blocking, #852)

The decision table in section 6 assigns D2 to **Sales**, and Core's earlier decision on #814 said Sales remains the business decider. Section 9.4 wrongly said "Core decides for Sales". No Sales decision exists in the review record. D2 is therefore recorded as:

> **Recommendation (Core, #814; Finance accepts, #854):** count `ON_HOLD` as an open order, together with `OPEN`, `PARTIALLY_RESERVED`, `READY_TO_FULFILL` and `PARTIALLY_FULFILLED`. **Decision pending the owner.** No Sales decision is claimed.

Until the decision is recorded on #801, the R1 package must not hard-code the status set as final.

### 10.2 D6: the book price is a base price only (blocking, #854)

Section 9.2 labelled `PricingBookItem.unitPrice` "tax-exclusive" and the "displayed price". The current Pricing contract does not support either claim:

- `PricingPriceBook` carries `markupPercent` (`PricingPriceBook.java:9`), and `PricingBookItem` carries volume `tiers`; quote calculation applies both before tax.
- `PricingTaxRule.inclusive` (`PricingTaxRule.java:9`) allows gross treatment, and `PricingQuoteLine` exposes `taxInclusive` (`PricingQuoteLine.java:13`). The tax basis of a book price therefore depends on the tax rule for the item's `taxCategoryCode`, which the dashboard does not read.

**Revised D6 (PROPOSED, decision by Pricing and Storefront):** the unique active B2C, no-customer price-book rule of 9.2 (fail closed with zero or several books) is kept as the *context*. `unitPrice` may be shown only if it is explicitly labelled a **base book price** with **no tax-basis and no checkout-price claim** (markup, tiers and tax not applied); or Pricing defines a public read that takes quantity, effective date and tax context and returns the effective price and tax basis. **The Online Store panel stays `NOT_YET_REPORTED` until Pricing and Storefront choose one of these and the price contract is unambiguous.** "Labeled as tax-exclusive" in 9.2 is withdrawn.

### 10.3 Superseded points and added tests

Superseded: the last sentence of the D2 row in 9.4 ("Core recommends; Core decides for Sales and has not objected"); the D6 row of 9.4 where it implies a settled price; in 9.2 the words "the displayed price is `PricingBookItem.unitPrice` ... labeled as tax-exclusive" and the test line "the price shown equals `bookItems.unitPrice` in the book currency" in 9.7 (it applies only if the base-price label option is chosen). Retained: everything else, including Finance's acceptance of D3, D4, D5 and the Logistics acceptance of the Service, category and D1 corrections.

Added to section 7: the Online Store panel is `NOT_YET_REPORTED` until the price contract (base-price label or an effective-price read) is decided; when the base-price label is chosen, the label states that markup, tiers and tax are not applied; the Open Orders status set is read from the recorded Sales decision, not hard-coded from the recommendation.

After merge, Planning publishes new exact-blob reviews for Core, Finance and Manufacturing.

## 11. Third correction after exact-blob reviews of `22770bb8` and integrated fiscal-year reads (PROPOSED, append-only)

Core (#883), Finance (#884) and Manufacturing (#885) returned REVISE on blob `22770bb81f8a6a13f23e2bfe2e114cff096f34fc`; the owner also decided D2 on #801. Sections 1 to 10 remain as history; this section supersedes only the points listed in 11.6. Source was re-read at `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`. Nothing here declares a Reporting contract `AVAILABLE`; no application code, migration or registration is added.

### 11.1 D1: use the explicit Platform fiscal year (R2)

Merged #877 provides `PlatformService.fiscalYearOn(actor, entityId, date)`, returning an optional `FiscalYear(id, name, startsOn, endsOn)`. Its inclusive boundaries are explicitly configured, independent of posting periods and never inferred from a name or calendar year. Use the `FiscalYear` containing `asOf` as the Revenue YTD boundary and call `AccountingService.profitAndLoss(actor, entityId, startsOn, asOf)`; if no configured year contains `asOf`, report Revenue YTD as `NOT_YET_REPORTED` rather than guessing. D1 is no longer an open decision or a blocker for R2 when the API returns a year. No other revenue definition or comparator rule changes.

### 11.2 D2: owner decision includes `ON_HOLD` (R1)

The owner decided **yes** on #801: `ON_HOLD` orders count as open orders. This is an owner decision, not a Core recommendation or a Sales decision still pending. The counted statuses are `ON_HOLD`, `OPEN`, `PARTIALLY_RESERVED`, `READY_TO_FULFILL` and `PARTIALLY_FULFILLED`; `DRAFT` and terminal states are excluded. R1 is no longer blocked by D2. Its reporting regression tests must include `ON_HOLD` and verify draft and terminal states do not contribute.

### 11.3 D3: Finance concurrence received (R6)

Finance (#884) concurs with the proposed net outstanding purchase-pipeline value: `unitPrice × outstandingQuantity`, excluding tax and landed-cost estimates, grouped by each purchase-order currency. Include `APPROVED`, `ACKNOWLEDGED` and `PARTIALLY_RECEIVED` lines only when outstanding quantity is positive; exclude `SUBMITTED` and zero-remaining lines. This records Finance concurrence, not a Procurement decision or an available aggregate; R6 remains proposed pending the Procurement owner and its bounded read. The future R6 exact-value fixture must cover all included and excluded statuses, zero outstanding quantity and separate currencies without conversion or cross-currency summing.

### 11.4 R9 test boundary: include maximum severity

The proposed Risk alert remains `NOT_YET_REPORTED` until Risk provides a bounded count-by-severity read; `searchIncidents` has no total, and no alert definition is claimed. When the dashboard aggregate is implemented, its exact-value tests must count `OPEN` incidents and exclude `CLOSED` incidents, include severity `100` in the proposed `CRITICAL` band (80–100), and verify entity isolation. Existing Risk API boundary coverage for severity 100 is tracked separately in #892; it does not replace the future dashboard-aggregate test.

### 11.5 D6: base book price proposal and fail-closed missing-item rule (R7)

Core (#883) selects the labelled base-book-price option rather than a new effective-price read; Finance (#884) confirms that no tax-exclusive or checkout-price claim is supported. This remains a proposal for Pricing and Storefront, not an `AVAILABLE` price contract. Keep the unique active B2C book with no customer account as the context and fail closed when there are zero or multiple matching books. Show `PricingBookItem.unitPrice` in that book's `PricingPriceBook.currency` only as **Base book price — markup, volume tiers and tax are not applied**. If any displayed Storefront SKU has no matching book item, keep the entire Online Store panel `NOT_YET_REPORTED`; a unique book does not guarantee a row for every displayed SKU. The panel remains `NOT_YET_REPORTED` until Pricing and Storefront accept the price rule and complete product coverage is available.

The future R7 tests must cover zero and multiple eligible books, a displayed SKU with no book item, and the exact base `unitPrice`, currency and label for a book with markup, a volume tier and an inclusive-tax rule. The assertion that the displayed amount equals `bookItems.unitPrice` applies only to this labelled base-price option; do not substitute the tiered, marked-up or tax-calculated quote amount.

### 11.6 Superseded points and added tests

Superseded: the D1 deferral in 3.1, 6, 9.4 and 9.6; the R2 `D1` blocker in section 4 and its D1-only `NOT_YET_REPORTED` condition in section 5; the pending D2 statements in 3.2, 6, 9.4 and 10.1 and the R1 D2 blocker in section 4; the “Finance concurrence still required” phrase in 9.4 D3; the missing-severity-endpoint test plan for R9; and section 10.2–10.3's alternative-price decision and incomplete Storefront fallback. Retained: D1 has no calendar fallback; D3 remains proposed until Procurement provides its read; R9 remains unreported until its owner aggregate exists; R7 remains unreported until Pricing/Storefront accept the base-price rule and every displayed SKU can be priced.

Add to the common test plan in section 7: use the explicit inclusive fiscal-year boundaries and return `NOT_YET_REPORTED` when `fiscalYearOn` is empty; verify the owner-decided `ON_HOLD` count and exclusion of draft/terminal orders; verify R6 exact values, excluded statuses, zero remaining quantity and currency separation; verify R9 open/closed counting and severity 100 in `CRITICAL`; and verify R7 zero/multiple books, missing item fail-closed behavior, exact raw base price/currency/label, and disclosure that markup, tiers and tax are not applied.
