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
