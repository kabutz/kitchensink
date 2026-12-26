<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# REQ-0002 stage 4B: DEMO-MFG source-cost history contract

AI-generated educational example. Not production software.

**Status: #1586 implementation slice in `loader-engine-v32`.** Finance accepted this design in #1585. This change implements the dated Workforce/Workflow payroll and Payables overhead sources described here; it does not create production orders or output and does not change Workflow's recognized-expense guard. #1566 remains the separate dependent production-history slice.

**Proposal audit baseline:** `origin/master` `ec8cba15465632baf2de5b15147077568c81af03`. The accepted proposal is integrated in `origin/master` `ae8420e55f551ecb0e99291eab2178c94a705e97`.

## Accepted design

Seed a small, date-bounded DEMO-MFG payroll and workshop-overhead history through existing Workforce, Workflow, Payables, and Accounting public operations. Production must continue to consume actual persisted `ProductionCostAllocation`s; the loader supplies no production cost and does not change Workflow's recognized-expense guard.

The live `JdbcProductionWipAccountingPostingService.requireRecognizedExpenseBalance` reads the mapped expense account's `debitBalance` from `AccountingService.trialBalance(entityId, businessDate)` and rejects a positive production allocation when that balance is below the allocation. Labor requires prior `PAYROLL_EXPENSE`; overhead requires prior `EXPENSE`. Stage 4B must preserve this check and demonstrate that its real allocation events pass it.

## Public source paths

### Labor

`MasterDataPart` already creates the DEMO-MFG employees from the profile's employee target and assigns illustrative hourly rates from EUR 18 through EUR 24. Reuse those employees; do not make a second roster. `ProjectHistoryPart` already records and approves one four-hour Workforce time entry per history month for each company, including DEMO-MFG.

For each covered calendar month, the loader sequence is:

1. Record any additional, deterministic manufacturing timesheet lines with `WorkforceService.recordTimeEntry`, using actual fictional hours, stable entity-scoped references, and no project/task reference. Approve them with `decideTimeEntry(..., APPROVED, ...)`. Keep them separate from project-cost snapshots.
2. Generate one monthly snapshot with `generatePayrollPreview` for the first through last day of that calendar month and a stable month key; approve it with `approvePayrollPreview`.
3. Post it with `WorkforcePostingWorkflowService.postPayrollRun`.

The existing Workflow operation posts on the snapshot's `periodEndsOn`: debit gross to `PAYROLL_EXPENSE`, credit the mapped illustrative-withholding and net-payable liabilities, retain the Payroll source marker, and audit the operation. It does not pay employees. Map the three required DEMO-MFG roles to same-entity accounts of types `EXPENSE`, `LIABILITY`, and `LIABILITY`, respectively; use public Accounting operations and preserve any existing mappings. Payroll expense is the gross amount, not the net-pay amount.

### Overhead

Use the existing DEMO-MFG supplier `DEMO-SUP-1` for one non-PO monthly fictional workshop-overhead invoice when that month has production. Create it through `PayablesService.createExpenseInvoice` with a stable source key/reference, the DEMO-MFG functional currency, an explicit in-window invoice date, and an `ExpenseLineRequest`; submit, approve, then post it through Payables. Use the existing `DEMO-STANDARD` tax category. The recognized source is the line's net amount: Payables posts Dr `EXPENSE` / Dr `INPUT_VAT` / Cr `ACCOUNTS_PAYABLE` for net, tax, and gross. Do not count VAT or the AP gross amount as overhead cost and do not settle these invoices from the opening-cash balance.

Before posting, ensure the DEMO-MFG `EXPENSE`, `INPUT_VAT`, and `ACCOUNTS_PAYABLE` roles are mapped to valid same-entity accounts, reusing rather than remapping the existing accounts. The new overhead invoice is an ordinary Payables document, not a journal supplied by the loader.

## Ordering, payroll locks, and dates

Recommended order in the existing DemoPart sequence:

| Order | Part | Reason |
| ---: | --- | --- |
| 415 | Move `ProjectHistoryPart` from its current order 500 | It creates approved time entries in every history month; those must exist before a payroll preview locks the month. Its projects and employees already exist from master-data parts. |
| 420 | Existing Manufacturing recipe and component-supply part | Establishes the current Manufacturing master and input supply. |
| 425 | New DEMO-MFG source-cost part | Posts the monthly payroll and overhead sources before any production output. |
| 430 | Stage 4B production-history part | Its release/issue/confirmation/report/receipt dates use the same month-end, after source posting. |
| 460 / 480 | Existing fixed-asset history / MFG supplier settlement | Their existing order remains unchanged; the MFG settlement must include the new overhead invoices in its AP reconciliation. |

This changes scenario registration order for the project-overrun story; update manifest tests to assert stable scenario identity/content and links, not an accidental old ordinal. Do not leave `ProjectHistoryPart` after payroll previews: Workforce period locks prevent adding/approving more time in those months.

Let `start = endDate.minusMonths(24).plusDays(1)`. Seed timesheet `workDate`s inside `[start, endDate]`. For each intersecting calendar month whose month-end is not after `endDate`, post the Workforce journal and any overhead bill on that month-end. The first month's payroll period may begin before `start`, but its work entries are in-window and its journal date is within the window. Do not preview/post the final partial calendar month if its month-end would exceed `endDate`; the preceding complete month supplies any production dated in the partial month. Schedule the production events only on or after the month's already-posted source date and never after `endDate`.

No restricted past-date Workforce operation is needed. `recordTimeEntry` accepts a non-future work date, payroll period dates are public inputs, and `postPayrollRun` uses the persisted period end as the Accounting journal date. Audit timestamps remain the actual load time. If a target end date is today's date, only complete payroll periods ending on or before that date are posted.

## Deterministic sizing and worked example

The following is a conservative sizing fixture, not a replacement cost calculator or an assumption that stage 4B has already fixed its output quantities. For the worksheet only, assume two operations per work order with **explicit actual confirmations of 60 minutes each** (not routing-planned minutes): forming at EUR 42/hour with 25% overhead and assembly at EUR 36/hour with 20% overhead, as configured by the existing recipe part. The accepted confirmation rules round labor and overhead to cents. This yields EUR 42.00 + EUR 36.00 = **EUR 78.00 labor**, and EUR 10.50 + EUR 7.20 = **EUR 17.70 overhead** per work order. Before implementation, #1566 must fix its actual confirmation-minute and order schedule fixtures; if those values are higher, size sources upward and keep the same guard.

Assign the complete production-order target to DEMO-MFG, the company whose REQ-0002 character includes manufacturing. Spread the count evenly over the 24 covered month-ends, giving any remainder to the earliest months. For a month with `n` orders, use these minimums:

- Labor source target: at least `1.25 × EUR 78.00 × n` in that month's gross posted payroll expense. The existing ProjectHistory entry contributes at least `4 × EUR 18 = EUR 72.00`; supplement with `ceil(max(0, target - 72) / 18)` approved hours at the existing minimum employee rate. Calculate using the real selected employees' rates and actual hours, not this minimum-rate bound.
- Overhead source invoice: net line amount at least `ceil-to-cent(1.25 × EUR 17.70 × n)`. Create no overhead invoice for a month with zero production orders.

This adds a 25% source-cost margin to each month's planned labor and overhead allocations. Because earlier allocations credit their source expense accounts, tests must also check the live as-of debit balance before every event; monthly totals alone are not proof that the next posting is funded. The source part verifies its deterministic budget, and the production part independently verifies that actual allocations are funded by the owner read APIs and unchanged Workflow guard. If actual values exceed the budget, the production part must fail/roll back; never pass estimated values into a production command or weaken the guard.

| Profile | DEMO-MFG employees | Production orders | Max orders/month | Supplemental payroll hours at max | Minimum gross payroll at max | Minimum overhead invoice net at max |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Tiny | 2 | 3 | 1 | 2 | EUR 108.00 | EUR 22.13 |
| Small | 10 | 60 | 3 | 13 | EUR 306.00 | EUR 66.38 |
| Medium | 34 | 300 | 13 | 67 | EUR 1,278.00 | EUR 287.63 |
| Big | 100 | 1,200 | 50 | 267 | EUR 4,878.00 | EUR 1,106.25 |
| Huge | 500 | 6,000 | 250 | 1,351 | EUR 24,390.00 | EUR 5,531.25 |

The employee figures are `DemoTargets.share(profile.targets().employees(), 0)`; production-order figures are the full configured profile targets. For profiles with fewer than the maximum monthly order count, compute hours and bill net per month with the formulas above. Distribute supplemental time deterministically over existing employees and in-window workdays, keeping each entry within Workforce daily/weekly limits. For example, 1,351 Huge-profile hours can be spread across a stable crew rather than assigned to one employee. Actual posted pay may exceed the table because employee rates are EUR 18–24 and existing approved time is included.

### Tiny worked example

For Tiny with `endDate = 2025-11-30`, the history starts `2023-12-01`. The two existing DEMO-MFG employees have rates EUR 18 and EUR 19. In December 2023, ProjectHistory supplies an approved four-hour entry for the first employee (EUR 72 gross); the source part adds one approved hour for each employee on in-window workdays. The monthly run therefore recognizes EUR 109 gross payroll and posts on `2023-12-31`.

Schedule one of Tiny's three production orders in that month. Its two 60-minute actual confirmations yield EUR 78.00 labor and EUR 17.70 overhead. Before output, the as-of trial balance has EUR 109.00 debit in `PAYROLL_EXPENSE` and the period's EUR 22.13 net overhead bill in `EXPENSE`; both exceed the EUR 97.50 and EUR 22.125 (rounded up to EUR 22.13) 25%-margin budgets. The overhead bill at the 20% tax rate posts EUR 4.43 input VAT and EUR 26.56 AP gross. #1586 verifies the source balances and unchanged guard inputs; #1566 owns production-output events and their accepted WIP/output dispositions. Repeat the same construction for the other two Tiny orders in distinct months.

## Reconciliation, existing parts, and R13

- `FiscalOpeningPart` creates the open date-bounded periods and posts opening cash/inventory through existing operations; it recognizes no payroll or overhead cost. Leave its balances and opening journals unchanged. Payroll and Payables postings use their normal in-period dates and balanced public posting operations.
- `SupplierPayablesHistoryPart` runs at order 480, after the new overhead invoices and fixed-asset history. Today its AP check compares all Payables aging and the AP control account with only receipt-matched invoices plus `DEMO-FA-INV-*` invoices. Extend the DEMO-MFG collection/check to include the new `DEMO-MFG-PROD-OH-*` invoices, or its company-wide aging/AP equality will fail. Keep the overhead invoices open and outside the receipt-payment proposal; then their gross open balances are present in both Payables aging and AP control. Do not change Wholesale/Retail collections or use the receipt-accrual path for overhead.
- The MFG fixed-asset part creates non-PO Payables invoices at order 460, then Workflow posts an equal-date `Dr FIXED_ASSET_COST / Cr EXPENSE` capitalization for each source line. Those paired asset invoices contribute no net `EXPENSE` balance and must not be counted as production-overhead sources. Production overhead bills use separate references and remain uncapitalized. Receipt-matched supplier invoices debit receipt accrual, not the required prior `EXPENSE` balance; do not rely on their variance or on another legal entity's accounts.
- Payroll posting credits payroll liabilities and does not create cash/bank effects. The unpaid illustrative payroll liabilities are expected, distinct from AP, and must remain balanced. Do not make a fake payroll payment, cash journal, opening balance, or balancing journal. The overhead bill's AP and input-VAT effects must remain visible and reconcile; the complete load still has a zero trial balance and unchanged non-MFG subledgers.

Normal R4 recovery uses the loader's existing one-transaction-per-part boundary. Keep one stable source-cost part key and stable employee-time, payroll, invoice, and source references derived from the entity and period. `generatePayrollPreview` and `postPayrollRun` support exact replay; `createExpenseInvoice` is idempotent for an identical entity/source-key payload. Keep creation, approval, and posting inside the part transaction: a part failure must roll back its timesheets, run snapshots, journals, bills, audit rows, and count row together. A completed source part is skipped when a later production part retries. Test this boundary; do not assume Payables lifecycle transitions alone are an R4 checkpoint. A changed recipe/part list requires the loader's normal version/fresh-database transition.

For an intentional correction after a completed load, use owner-module reversal/credit-note operations with their normal dates and evidence. Never reverse a Payroll or Payables journal directly in Accounting. A reversal after production has consumed a source is not an ordinary seed retry; preserve the linked production disposition and get owner review before changing the source history.

## Module edges, estimates, tests, and performance

No new Maven/JPMS edge is proposed: `erp-demo-data` already directly depends on Accounting, CRM, Payables, Projects, Workforce, Workflow, and Platform in its POM and `module-info.java`, and `docs/module-dependencies.md` records those edges. The new part and the `ProjectHistoryPart` order change use public APIs only; no owner tables are read or written.

Implementation slice #1586: record actual production/test LOC in its PR, including the source-cost part, account-role setup, part-order/AP-reconciliation integration, and tests. The package must remain within the 100–750 production-LOC limit; request a split if measured scope exceeds it.

Required behavioral evidence:

1. Tiny fixed-date source history: existing employees and project time feed 24 approved monthly runs; payroll journals debit gross to `PAYROLL_EXPENSE`; actual non-PO invoices supply net `EXPENSE`; the as-of source balances cover the planned labor/overhead budgets. Production output and dispositions are verified by the dependent #1566 slice.
2. Fixed-date coverage for the first partial history month, full months, final partial month, and no posting after `endDate`; payroll and invoice business dates stay inside the history window. Verify the calendar-month payroll lock and that ProjectHistory time is approved before the lock. The dependent #1566 slice schedules each output only after its recognized source date.
3. Deterministic profile counts and amounts for Tiny/Small/Medium, with parameterized coverage for configured Big/Huge; 25% planned-source margins and owner read-API debit-balance evidence after each source posting. The dependent #1566 slice verifies actual allocations against the unchanged guard and fails closed when underfunded.
4. DEMO-MFG isolation: no payroll source or overhead invoice in Wholesale/Retail; Payroll liabilities, Payables aging/AP control, input VAT, cash/bank and complete trial balance reconcile. Check that the fixed-asset invoice/capitalization pair is not treated as source expense.
5. Injected source-part failure after posting activity: assert the part transaction rolls back every source effect, then retry with no duplicate Workforce lines, payroll journals, expense invoices, audit events, or count rows. Inject a later-part failure and prove the completed source part is skipped on retry.
6. Preserve tests for AP settlement and project-overrun scenario identity after the part-order move; verify module registration consistency without adding a direct edge.

Owner-approved #1568 load budgets (2 CPUs, file-backed H2, Java 25; Tiny has no time limit): Small 5 minutes, Medium 20 minutes, Big 2 hours and Huge 10 hours, with Big/Huge limits to be revisited after the Medium measurement. Existing 121-second Small and 615-second Medium figures are in-memory baselines, not comparable file-backed measurements. The new history adds 24 payroll cycles per profile, up to 24 non-PO overhead invoices, and monthly supplemental time entries (at the max-order month: 2/13/67/267/1,351 hours for Tiny/Small/Medium/Big/Huge); distribute hours into valid lines. Measure Tiny first, then Small/Medium on fresh file-backed databases and record duration, database size, environment, counts, and reconciliation. Do not promise the budget or enable Big/Huge until measured; report an overrun rather than cutting source evidence.

## Live dependencies and verification baseline

At review of this proposal's baseline, #1566 was `status:blocked` on this missing cost source; #1568 was blocked pending Stage 4; #1585 (Finance review) and #1586 (implementation) were blocked behind this proposal; and #1506 was closed. GitHub reported no open issue-branch PRs. Recheck these before the dependent implementation is resumed; this document alone is not an acceptance or unblock.

The exact source SHA reviewed is `ec8cba15465632baf2de5b15147077568c81af03`. The #1566 Tiny reproduction on that SHA is recorded in its blocker comment: `./mvnw -B -o -pl erp-demo-data -am -Dtest=DemoDataTinyPageTest -Dsurefire.failIfNoSpecifiedTests=false test` reaches Workflow output and errors because no recognized production expense balance exists. No application tests were run for this documentation-only proposal. `scripts/check-licenses.sh` and `git diff --check` are the documentation-change checks before submission.