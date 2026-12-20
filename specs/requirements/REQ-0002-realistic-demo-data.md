<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# REQ-0002: Realistic demo data for three working companies

AI-generated educational project. Not production software.

## Outcome

After loading the demo data, KitchenSink ERP looks and behaves like a system three companies have used for two years. Every dashboard widget shows meaningful figures, lists have believable content, and a student can follow a figure from the dashboard to the documents behind it. All data is fictional.

## Current behavior

Inspected at `origin/master` `ea0c05ccc233059045f1603c47809cbff58e9371`.

- `erp-demo-data` loads three fictional companies with products, customers, suppliers, projects and employees, plus 26 guided scenarios. Transactions are a handful of examples, the same at every size: 6 sales orders, 3 purchase orders, 66 stock movements. There are no invoices, payments, journals, subscriptions, assets, production orders or service tickets.
- Three sizes exist: Small, Standard and Large. The default reference date is 2026-01-01, while the dashboard reports as of today.
- Most business operations accept a past business date. Creating quotations and opening service tickets use the current date, so neither can be given a history today.
- Receivables invoices and payments, supplier invoices and payments, and shipment costs post to the ledger. Goods receipts do not (#209). A supplier invoice for a purchase order therefore clears an accrual that was never recorded, and a shipment cost reduces an inventory account that purchases never increased.
- Manufacturing can release work orders and issue components, but cannot receive finished goods (#742, waiting for reviews of the cost contract in #774).
- The dashboard's data sources are listed in `docs/agents/integration/dashboard-metric-sources.md`. Connecting them belongs to REQ-0001.

## Required behavior

### Loading

1. **REQ-0002-R1, sizes.** The administrator chooses Small, Medium, Big or Huge, as defined in the table below. Small is the preselected size. Loading stays an explicit action; a normal start never loads data.
2. **REQ-0002-R2, end date.** History covers the 24 months up to and including an end date. The end date defaults to the day of loading, and the administrator may choose another date that is not in the future. No completed transaction is dated after it; due dates, deliveries and planned work may be.
3. **REQ-0002-R3, repeatable.** The same version, size and end date always produce the same business content. Automated tests use a fixed end date.
4. **REQ-0002-R4, progress and recovery.** The page shows which part is loading and how far it has got. An interrupted or failed load never leaves data that looks complete: it is either removed or can be continued without duplicates. Repeating a completed load changes nothing. Choosing another size or date needs a fresh database, as today.
5. **REQ-0002-R5, summary.** After loading, the page shows actual record counts, the end date, the time taken, and any part of the story not yet available.

### Content

6. **REQ-0002-R6, three companies.** Each has its own character and a full dashboard:

| Company | Currency | Character |
|---|---|---|
| DEMO-MFG | EUR | Makes sinks, taps and assemblies; parts lists, production, inspections, component suppliers |
| DEMO-WHOLESALE | GBP | Sells to hotels, restaurants and shops; large orders, credit holds, late payers |
| DEMO-RETAIL | USD | Online store; many small orders, returns, a peak before Christmas |

7. **REQ-0002-R7, linked history.** Records follow real sequences: order, reservation, shipment, invoice, payment; or purchase order, receipt, supplier invoice, payment. Most are complete, and those near the end date are at every intermediate stage.
8. **REQ-0002-R8, believable patterns.** Sales are placed on working days, except in the online store. They grow moderately year on year and vary by season. A minority of customers and products brings most of the revenue. Names, descriptions, prices and units suit the product. Numbered filler such as "Customer 0417" does not appear on the first pages of any list.
9. **REQ-0002-R9, figures that fit.** For each company, over the last 12 months: gross margin 25–45%; stock worth 2–4 months of cost of sales; receivables equal to 30–60 days of gross sales, with 10–30% of them overdue and something in every aging bucket; open purchase orders equal to 4–8 weeks of purchases; open sales orders equal to 1–3 weeks of sales.
10. **REQ-0002-R10, every widget.** Each company has the data below. A widget whose source is connected shows it, at every size.

| Widget | Data present |
|---|---|
| Revenue and sales trend | Posted sales in each of the 24 months |
| Open orders | Orders in each open status |
| Inventory value and status | Stock in at least six categories |
| Receivables and aging | Open invoices in every bucket |
| Purchase pipeline | Approved orders, some partly received |
| Service tickets | Open, in progress and waiting for parts |
| Risk alerts | Open risks and incidents of differing severity |
| Recent transactions | At least 50 in the last 30 days, of every type |
| Tasks and approvals | At least five items awaiting approval, of three or more kinds |
| Online store | At least three published products, with price and stock |

11. **REQ-0002-R11, stories to find.** The existing guided scenarios stay. Each size adds at least these, listed on the demo page with links: a supplier whose deliveries are getting later; a failed inspection and its consequences; a large customer who stopped paying; a product that repeatedly runs out; a customer who returns goods unusually often; a project running over budget. A story appears once the modules it needs support it.

### Integrity

12. **REQ-0002-R12, real operations only.** All records are created through the modules' public business operations, with their normal validation, stock and ledger effects. The loader never writes to another module's tables and never posts a journal to make a report look right. Opening balances use the existing opening-balance operation.
13. **REQ-0002-R13, accounts agree.** Receivables, payables, bank and stock totals equal their ledger accounts, and the trial balance is zero, as of the end date. Until goods receipts post to the ledger, the loader leaves out supplier invoices for purchase orders, and the cost of shipments, instead of creating a misleading balance sheet. Stock then differs from its ledger account, and profit shows no cost of sales; the summary says so.
14. **REQ-0002-R14, dated honestly.** Quotations and service tickets need a history too. Their modules must let the loader create them as of a past business date. This is not offered to ordinary users. Audit records keep the real time of loading.
15. **REQ-0002-R15, fictional.** No real people, companies, bank details or remote images. Email addresses use `example.invalid`.

### Sizes

Approximate totals over all three companies. Actual counts are reported and never padded to reach a target.

| Records | Small | Medium | Big | Huge |
|---|---:|---:|---:|---:|
| Products | 1,200 | 4,000 | 12,000 | 60,000 |
| Customers | 800 | 2,500 | 8,000 | 40,000 |
| Suppliers | 60 | 200 | 600 | 3,000 |
| Employees | 30 | 100 | 300 | 1,500 |
| Sales orders | 1,500 | 7,500 | 30,000 | 150,000 |
| Purchase orders | 300 | 1,500 | 6,000 | 30,000 |
| Production orders | 60 | 300 | 1,200 | 6,000 |
| Service tickets | 100 | 400 | 2,000 | 10,000 |
| Projects | 30 | 100 | 300 | 1,500 |
| Subscriptions | 50 | 250 | 1,000 | 5,000 |
| Fixed assets | 50 | 250 | 1,000 | 5,000 |

About 40% of sales orders belong to Wholesale, 45% to Retail and 15% to Manufacturing. Invoices, payments, movements and journals follow from these records.

Small is for daily use and class exercises, Medium for demonstrations, Big for realistic volume, and Huge for performance exercises.

## Worked example

Medium, end date 2026-12-31, DEMO-WHOLESALE. It places 3,000 orders in 24 months: 1,425 in 2025 and 1,575 in 2026, averaging GBP 7,600.00 net.

| Figure | Calculation | Result (GBP) |
|---|---|---:|
| Revenue 2026 | 1,575 × 7,600 | 11,970,000 |
| Cost of sales at 35% margin | 65% of revenue | 7,780,500 |
| Stock, 3 months | 7,780,500 × 3 ÷ 12 | 1,945,125 |
| Receivables, 45 days, with 20% VAT | 11,970,000 × 1.2 × 45 ÷ 365 | 1,770,904 |
| Open purchases, 6 weeks | 7,780,500 × 6 ÷ 52 | 897,750 |
| Open orders, 10 of 252 working days | 1,575 × 10 ÷ 252 | about 62 orders |

These illustrate the proportions in R9. The loaded figures differ, but stay inside the ranges.

## Impact

| Area | Owning role | Effect |
|---|---|---|
| Loader, sizes, stories, summary page | Integration | Extends `erp-demo-data` |
| Goods receipt posting | Integration (Workflow), with Logistics and Finance | Needed for stage 2; existing issue #209 |
| Quotations and service tickets as of a past date | Core; Operations | New restricted capability |
| Finished production | Manufacturing | Needed for stage 4; existing issue #742 |
| Dashboard sources | As assigned under REQ-0001 | Their tests may use this data |
| Verification | QA | Reconciliation and repeatability |

- **Dependencies:** `erp-demo-data` needs further module dependencies. Specification 00 already allows them, and nothing except the application depends on it.
- **Data:** databases with earlier demo data are neither upgraded nor changed. Owners of earlier data load the new set into a fresh database.
- **Amended by this PR:** `specs/25-demo-data.md` and scenario 10 of `specs/26-end-to-end.md`.

## Acceptance criteria

1. Each size can be selected on the page and at startup, and reports its actual counts (R1, R5).
2. Loading without choosing a date ends the history on the current day. Loading with 2026-06-30 gives transactions from July 2024 to June 2026 and none later (R2).
3. Two fresh databases loaded with the same size and end date have the same counts, totals and document references (R3).
4. A load interrupted midway is not shown as complete, and the next attempt ends with the same totals as an uninterrupted one (R4).
5. For each company, every widget with a connected source shows a nonzero value or at least one entry, for Small and for Medium (R6, R10).
6. For each company the ratios in R9 are within range, measured at the fixed test date (R9).
7. Receivables, payables, bank and stock totals equal their ledger accounts, and the trial balance is zero; before stage 2 this excludes payables and stock (R13).
8. No record is created outside the public operations of its owning module (R12).
9. Each listed story opens the records that show it (R11).
10. Small is checked in the normal build at a reduced cost that Planning agrees with Integration. Medium, Big and Huge are run on demand, with the measured time and database size documented (R1).

## Exclusions

- Continuous simulation: data does not grow after loading.
- Changing the size or date of an existing database, and resetting from the page. The existing reset script remains.
- New business features, other than those named as prerequisites.
- Product photographs.

## Decisions and assumptions

Decided by the owner on 2026-12-19:

- History ends on the day of loading, and another date can be chosen.
- There are four sizes: small, medium, big and huge.
- Delivery is in stages.
- All three companies have a full dashboard.

Assumptions:

- Big and Huge take over the volumes of the former Standard and Large sizes, and replace those names. Medium is new.
- The order of magnitude of each size is fixed here; loading times are not yet known. Small should load within about five minutes on a current laptop. If measurement shows otherwise, report it to the owner instead of cutting content silently.
- Revenue for the year is naturally small when the end date is early in January.

## Suggested delivery order

1. **A living dashboard.** Sizes, end date, progress and recovery; better names; opening balances and fiscal periods; sales from order to payment; purchase orders and stock; current service tickets, risks and items awaiting approval. Small and Medium only. This supplies data for every widget.
2. **Complete books.** Once goods receipts post to the ledger: supplier invoices, payments and shipment costs, with full reconciliation.
3. **The rest of the business.** History for quotations and service; returns, projects, staff, subscriptions and fixed assets.
4. **Production.** Once finished goods can be received: parts lists, production orders, costs and inspections over the full history.
5. **Volume.** Big and Huge, with measured loading times.

Each stage is a new version of the data set and is loaded into a fresh database.
