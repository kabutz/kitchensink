<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Cash conversion cycle: ledger sources and denominator gaps

AI-generated educational example. Not production software.

- **Work package:** KS-24-012 / issue #915, child of #218.
- **Status:** **PROPOSED.** Candidate definitions and evidence requirements only; no accepted accounting policy or cash-conversion report is established.
- **Source baseline:** `origin/master` at `afd7fbada2b3d99fa4991aef1501718a925805e9`.
- **Scope:** This document changes no API, schema, report, or other policy. All formulas and values below are illustrative until the owner accepts the decisions listed here.

## Candidate definitions for owner review

For a single legal entity and one reporting period, a conventional candidate is:

| Measure | Candidate definition | Required numerator basis | Required period denominator |
| --- | --- | --- | --- |
| Days sales outstanding (DSO) | `average trade receivables / net credit sales × N` | Average eligible customer receivable at opening and closing cutoffs | Credit sales for the period, net of linked credits/returns; not all revenue |
| Days inventory outstanding (DIO) | `average eligible inventory carrying value / cost of goods sold × N` | Average eligible stock at actual carrying cost | Period COGS; not purchase orders, landed-cost estimates, or accrued receipts |
| Days payable outstanding (DPO) | `average trade payables / net credit purchases × N` | Average eligible supplier trade payable | Period credit purchases, net of supplier credits/returns; not COGS |
| Cash conversion cycle (CCC) | `DSO + DIO - DPO` | The three measures above on compatible scope and currency bases | Days, not a monetary total |

Here `N` is proposed as the actual inclusive number of business-calendar dates, `DAYS.between(startsOn, endsOn) + 1`. Opening balances would be measured as of `startsOn.minusDays(1)` and closing balances as of inclusive `endsOn`; the simple candidate average is `(opening + closing) / 2`. Period flows use inclusive Accounting posting dates `startsOn..endsOn`. These are explicit proposal choices, not accepted rules: daily or monthly averages, an elapsed-day count, and 360-/365-day annualization are consequential alternatives for the owner.

Keep each calculation within one entity's functional currency and do not aggregate entities or convert currencies implicitly. Reporting/Accounting dates are business `LocalDate` posting cutoffs with no timezone conversion. Round day outputs only at a separately accepted display boundary. A zero denominator makes the corresponding measure `UNAVAILABLE`, not zero; `0 / 0` is also `UNAVAILABLE` unless the owner explicitly defines another empty-period convention. Do not compute CCC when any component is unavailable, and do not clamp a negative result to zero.

The numerator and denominator must describe compatible populations and amounts. Two material basis alternatives need owner selection: either use tax-exclusive trade balances with tax-exclusive flows, or use gross trade balances with gross credit flows. The mapped AR/AP controls and existing aging currently expose gross invoice balances, while invoice DTOs separately expose net, tax, and gross. The proposal does not decide tax treatment, eligible source types, or whether outstanding receipt accrual belongs in any payable numerator; the candidate DPO numerator excludes `RECEIPT_ACCRUAL` because goods received but not invoiced are not an AP invoice balance.

## Hypothetical worked example

Assume one EUR-functional-currency entity, no FX, one 30-day inclusive period from 2030-01-01 through 2030-01-30, no tax-basis mismatch, and complete eligible historical evidence. These values illustrate arithmetic only; they are not amounts exposed by the current report APIs.

| Input | Opening | Closing | Average / period flow | Calculation |
| --- | ---: | ---: | ---: | --- |
| Eligible trade receivables | EUR 40 | EUR 80 | Average EUR 60 | DSO = `60 / 600 × 30 = 3` days, with EUR 600 net credit sales |
| Eligible inventory at carrying cost | EUR 60 | EUR 180 | Average EUR 120 | DIO = `120 / 400 × 30 = 9` days, with EUR 400 COGS |
| Eligible trade payables | EUR 20 | EUR 40 | Average EUR 30 | DPO = `30 / 240 × 30 = 3.75` days, with EUR 240 net credit purchases |

The candidate CCC is `3 + 9 - 3.75 = 8.25` days. The example deliberately uses credit purchases, not COGS, for DPO; replacing EUR 240 with COGS would produce a different and semantically unsupported result. The current modules cannot prove these hypothetical opening/closing trade balances, credit-only flows, or complete stock costs.

### Cutoff, reversal, zero-turnover, and missing-stock cases

- **Invoice paid after cutoff:** Assume a customer invoice is posted on 2030-01-20 for EUR 250 net plus EUR 50 tax (EUR 300 gross), is unpaid at the 2030-01-30 cutoff, and is paid on 2030-02-05. The historical ledger cutoff includes EUR 300 AR at 2030-01-30. If `ReceivablesService.aging(actor, entityId, 2030-01-30)` is called after settlement, its implementation reads the invoice's current `open_balance` (now zero); `asOf` only chooses the due-date bucket. That result cannot stand in for historical closing AR or be repaired by changing the requested aging date.
- **Later reversal:** Assume an Accounting journal posts Dr AR EUR 600 / Cr revenue EUR 600 on 2030-01-20 and is exactly reversed with a 2030-02-10 reversal date. A January 30 balance-sheet cutoff and January P&L range include the original posting; the later reversal appears from its own posting date and does not rewrite the January cutoff. This is a general-ledger illustration only: a direct journal reversal does not prove a corresponding Receivables credit/allocation or a credit-sale source event.
- **Zero turnover:** If average trade AR is EUR 100 and net credit sales are zero, DSO is `UNAVAILABLE`, not zero days. If average inventory is EUR 500 and COGS is zero, DIO is `UNAVAILABLE`; if average AP is EUR 25 and credit purchases are zero, DPO is `UNAVAILABLE`. Empty numerator and denominator are likewise not assigned a fabricated zero by this proposal.
- **Incomplete stock/accrual evidence:** A current Inventory FIFO valuation of EUR 100 is not evidence of an EUR 100 historical inventory asset or matching COGS/accrual posting. Inventory movement and FIFO valuation are physical-stock records and do not post Accounting entries; Procurement's `landedCostEstimate` is an estimate, and receipt lines lack immutable receipt-time amount/FX/landed-cost evidence. Until reconciled, DIO and any dependent CCC are `UNAVAILABLE`; do not combine current physical value, a mapped ledger balance, an estimate, and incomplete COGS as though they were one snapshot.

## Existing public evidence and limits

| Source | Integrated fact | Consequence for this proposal |
| --- | --- | --- |
| `specs/24-reporting.md` (KPI/denominator and zero-data invariants); `ReportingService.financialDashboard`; `docs/agents/integration/reporting-ledger-dashboard-contract.md` | The dashboard reads one entity's inclusive P&L date range and inclusive balance-sheet cutoff in functional currency. It has no CCC API, operational subledger data, or cross-entity conversion. The accepted contract explicitly defers cash conversion and requires named public producers, denominators, cutoffs, currency semantics, and tests. The balance-sheet `CURRENT-RESULT` is cumulative through `asOf`; `FinancialStatement.total` on the balance sheet is a balance-check amount, not total assets. | Do not present the ledger dashboard as a CCC report or use its statement total as inventory. The existing repeatable-read dashboard is not an opening-and-closing subledger snapshot. |
| `AccountingService.trialBalance`, `profitAndLoss`, `balanceSheet`; `FinancialStatement`, `StatementRow`, `AccountRole`, `AccountMapping` | Accounting returns entity-scoped, functional-currency rows. P&L uses an inclusive posting-date range; trial balance and balance sheet use inclusive cutoffs. `AccountRole` includes `ACCOUNTS_RECEIVABLE`, `ACCOUNTS_PAYABLE`, `INVENTORY`, `RECEIPT_ACCRUAL`, `REVENUE`, and `COGS`. `accountMappings` maps a role to one currently active same-entity account; the mapping snapshot has no effective-date history. | A mapped role can identify a current control account, not trade-only composition, past mapping, matching operational evidence, or an available credit-only flow. Revenue is not a credit-sales denominator; COGS is not a credit-purchases denominator. |
| `ReceivablesService.aging`; `JdbcReceivablesService.aging`, `JdbcReceivablesService.postInvoice`; `ReceivableInvoice`, `ReceivableInvoiceSourceType`; `ReceivablesAgingDunningEdgeTest` | Aging returns buckets for posted positive invoice balances. The JDBC query reads current `open_balance` and classifies it against `due_date` using `asOf`; settlement changes the result even when the requested date stays fixed. Invoice posting debits mapped AR for gross, credits Revenue for net and Output VAT for tax, then stores gross as current `open_balance`. Invoice snapshots expose net/tax/gross and sources including `SALES`, `MANUAL`, `SUBSCRIPTION`, `SERVICE`, and `ASSET_DISPOSAL`; disposal is not revenue. The edge test demonstrates aging changes after settlement and entity scoping. | Current aging is not a historical AR snapshot. Invoice source types alone do not define eligible credit sales or a net/gross denominator. The mapped AR control can include non-sales receivables. |
| `PayablesService.aging`; `JdbcPayablesService.aging`; `PayableInvoice`, `PayableInvoiceKind`; `PayablesServiceTest.payableAgingBucketsUseExactDayBoundaries` | Aging similarly reads current positive `open_balance` for posted invoices and uses `asOf` for due-date classification. Invoice kinds distinguish PO and non-PO `EXPENSE`; the public API documents expense posting as Dr EXPENSE / Dr INPUT_VAT / Cr AP, without receipt accrual. Invoice snapshots expose net/tax/gross and open balance. | Aging is not historical AP. The mapped AP balance can include non-purchase expenses; a PO invoice or its current open balance alone is not a period total of credit purchases. |
| `InventoryService.valuation`; `InventoryValuation`, `InventoryValuationRow`; `JdbcInventoryService.valuation`; `InventoryServiceTest` | Valuation sums positive remaining FIFO-layer quantities and carrying values for current posted movements, optionally filtered by warehouse. Its API has no `asOf` parameter. Inventory owns physical movements/layers; movement costs are in functional currency but imply no journal. | Current physical stock valuation is not a historical balance-sheet inventory snapshot and cannot on its own establish the Accounting `INVENTORY` asset or complete COGS. Do not substitute purchase-order estimates. |
| `docs/financial-postings.md` §§ 1–36, 54–60, 101–143; `specs/00-architecture.md` §§ Financial integration contracts and Mandatory numerical reference case | Inventory does not post receipt accrual, COGS, tax, or other ledger entries. Procurement receipts and returns do not create Inventory/Accounting effects; receipt/return lines lack immutable functional amount, FX, actual landed cost, or matching journal identity. The architecture requires reconciliation of subledgers, control accounts, valuation, and quantities. | The missing source evidence is explicit; do not infer it from private tables, a mapped role, current aggregate stock, or a landed-cost estimate. |
| `AccountingService.reverseJournal`; `AccountingQaReversalClosedPeriodTest` | A posted journal can be reversed by an exact opposite journal on an allowed date on or after the original; tests verify a later-period reversal leaves the earlier cutoff intact and changes balances at the later date. | Period flows and balances must apply source/reversal dates consistently. Reversal of a GL journal is not automatically a subledger credit, return, or sales classification. |
| GitHub #209, `[KS-23-003] Add stock-cost ledger and batch failure recovery` (checked 2026-12-19); GitHub #218, `[KS-24-003] Add departmental reports and parameter validation` | #209 is `status:blocked` pending #207, #361, #372, and #377; its own scope leaves receipt, return, and WIP posting as follow-ups. #218 remains blocked on bounded, integrated public sources and explicit report semantics. | These are evidence of current gaps, not prerequisites for this documentation proposal and not permission to implement their scope. No report may claim that shipment COGS alone completes stock-cost evidence. |

## Consequential owner decisions

1. Choose actual inclusive days versus elapsed days or 360-/365-day annualization; choose opening/closing arithmetic averages versus daily/monthly averages; define permitted rounding and negative CCC display.
2. Define DSO numerator scope: trade-only versus all mapped AR; gross versus tax-exclusive; treatment of asset-disposal receivables, credits/returns, manual/service/subscription invoices, and cash versus credit sales. Select the matching credit-sales denominator, not all P&L revenue.
3. Define DIO eligible inventory: GL `INVENTORY` balance versus Inventory FIFO carrying value, treatment of WIP, held/transit/non-sellable stock, write-offs, returns, freight and other landed cost, and how the opening/closing values reconcile to Accounting. Select COGS scope and reversal/return treatment.
4. Define DPO as trade AP versus all AP and select credit-purchase population: PO inventory purchases only or also credit service/operating expenses; decide net/gross tax basis and credit/return timing. Do not substitute COGS for purchases or silently include `RECEIPT_ACCRUAL`.
5. Decide how control-account mappings are historically identified when a role mapping changes, how foreign-currency invoices are translated (or excluded), and whether all source snapshots must share one repeatable-read boundary.
6. Define zero and missing-data behavior explicitly. This proposal marks unsupported, zero-denominator, incomplete, or unreconciled components `UNAVAILABLE`; no partially computed CCC is displayed.

## Public reads needed from owning modules / Integration

No schema or method signature is prescribed. Before an implementation can report these values, owners need to agree and publish reads that are entity-authorized, immutable or historically reconstructible, and consistent at explicit business-date cutoffs:

- **Accounting/Platform:** opening and closing functional-currency balances for the selected mapped roles, with effective mapping history, posting-date and reversal semantics, and a consistent snapshot spanning both cutoffs. Return account rows, not just the balance-check total.
- **Receivables:** historical posted trade AR at a requested cutoff after payments, credits, refunds, and reversals; stable source type and tax basis; and a period aggregate of eligible net credit sales with returns/credits and exclusions identifiable. Preserve invoice/payment event dates rather than reading a mutable current open balance for an old date.
- **Payables/Procurement:** historical trade AP at a requested cutoff after payments and credits, plus an explicitly scoped period net credit-purchase aggregate. Identify PO versus non-PO expense and separate net, tax, gross, returns, and any receipt-accrual balance; expose immutable receipt/invoice matching and applicable purchase value rather than current mutable PO price or estimate.
- **Inventory/Workflow:** historical opening and closing eligible FIFO carrying value in functional currency, reconciled to the mapped inventory asset; complete period COGS and return/write-off/adjustment evidence, with receipt accrual, cost layers, and stock movement coordinated in the owning transaction. Do not read another module's tables to manufacture this evidence.
- **Reporting:** compose only those public reads for one entity, preserve the selected dates/currency and actor authorization, define one consistent snapshot, and return a component availability reason rather than fabricating a total when any required denominator or source is missing.

## Required regression evidence before implementation

These are proposed observable tests, not tests run or delivered by this documentation issue:

1. Reproduce the EUR example exactly: DSO 3 days, DIO 9 days, DPO 3.75 days, CCC 8.25 days. Verify that changing credit purchases to COGS is rejected as a scope substitution, not silently accepted.
2. Test inclusive period boundaries and opening at the day before `startsOn`; postings immediately before, on, and after each cutoff must appear only in the proper balance/flow. Verify the selected business-day rule and that a concurrent posting cannot make the opening and closing snapshots inconsistent.
3. Post a customer invoice before cutoff and settle it after cutoff. Assert a historical cutoff read still reports its cutoff AR and the current aging read is not used as a substitute. Include an invoice credit/return and verify its event date and source linkage.
4. Post and later reverse a journal. Verify original and reversal affect only cutoffs/ranges containing their respective posting dates; test that a GL reversal is not mistaken for a subledger credit.
5. Exercise zero turnover with nonzero balances, zero balances with zero turnover, missing denominators, and incomplete sources. Assert `UNAVAILABLE`, no division-by-zero error, no fabricated zero, and no partial CCC.
6. Compare eligible physical FIFO inventory against the mapped inventory account and COGS; include an unposted receipt/accrual, estimate-only landed cost, return, write-off, and missing COGS. Require reconciliation or an unavailable result.
7. Test credit-only sales versus all revenue, PO purchases versus non-PO expenses, COGS versus credit purchases, gross versus net-of-tax bases, and credits/returns on both flows.
8. Use two entities with different functional currencies and a viewer authorized for only one. Assert no cross-entity rows or currency mixing, denied reads reveal no source values, and no implicit FX conversion occurs.

Until owners accept these boundaries and the required public source reads exist, all CCC values are **PROPOSED** examples and unsupported measures remain **UNAVAILABLE**. This issue is documentation-only: no application tests or report implementation are included.
