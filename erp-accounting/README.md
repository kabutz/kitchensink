<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Accounting

AI-generated educational example. Not production software.

`erp-accounting` owns the entity-scoped general ledger and depends directly
only on `erp-foundation` and `erp-platform`. It persists chart accounts,
dimensions, journal headers and line snapshots, lifecycle history, accounting
period-close overlays, recurring accrual templates and non-posting
consolidation worksheets. It does not write other modules' tables.

## Journal rules

An entry has 2–200 lines. Each line has exactly one positive debit or credit.
Amounts use functional currency and two decimal places without implicit
rounding; total debit must equal total credit. New entries snapshot the account
code/name and optional cost-center code. Drafts may be posted once or
cancelled; posted journals are immutable. Reversal writes exact opposite lines
as a new posted journal and links both headers. Reversals themselves are not
reversed by this slice.

`postBalanced` is the integration command for an atomic source event. The
entity/source-type/source-reference key is stable: an identical retry returns
the first journal, while a changed payload conflicts. Posting checks the
accounting close overlay and Platform's open fiscal period inside one
transaction. Posting, close and other accounting writes serialize on the
legal-entity row.

`postBalancedBatch` accepts 1–100 balanced journals for the same entity and
date, records the batch and its ordered journal identifiers, and commits the
batch only when every journal posts. Its entity/source-type/source-reference
key covers the entire request: an exact retry returns the saved batch, while
changed content, duplicate child references/sources, a closed period or any
invalid journal rolls back all batch and journal writes. This public command is
the explicit entry point for import and scheduled posting jobs; the linked
journal records remain the ledger's authoritative entries.

| Rule | Invariant | Behavioral regression |
| --- | --- | --- |
| ACCT-BATCH-01 | Batch size is 1–100; child amounts are nonnegative exact cents. | `batchJournalCountBoundariesAreEnforced`, `invalidAmountsDoNotCreateBatchOrJournals` |
| ACCT-BATCH-02 | Exact normalized retries return the persisted batch; changed batch/child content or order conflicts without new effects. | `batchPostingIsDurableIdempotentAndSearchable` |
| ACCT-BATCH-03 | Batch identity, child journals and reads are scoped to one entity; foreign accounts cannot enter a batch. | `batchSourceAndReadsAreEntityScoped` |
| ACCT-BATCH-04 | Concurrent exact requests serialize to one batch and one ordered set of child journals. | `concurrentExactRetriesCreateOneBatch` |
| ACCT-BATCH-05 | A late invalid child or date outside the open period rolls back the batch, links, journals, lines, status history and audit events; the source is reusable after correction. | `invalidChildRollsBackEntireBatch`, `dateOutsideOpenPeriodRollsBackBatchAndAllowsCorrection` |
| ACCT-BATCH-06 | Only administrators post; authorized viewers can query batches and pages. | `batchPostingIsDurableIdempotentAndSearchable` |

## Reports and worked example

Trial balance totals only POSTED and REVERSED journal lines through the
inclusive report date. P&amp;L uses inclusive date bounds, presents revenue as
positive and expense as negative, and reports net income as their sum.
`AccountingService.revenueByPeriod` uses the same posted/reversed journal set
and revenue-account sign, returning functional-currency amounts in inclusive
calendar-day or calendar-month buckets. Month boundaries are clipped to the
requested range, empty buckets are returned as `0.00`, and requests are limited
to 366 buckets. Summing the buckets matches P&amp;L revenue rows, not its net
result when expenses are present.
Balance sheet account rows show natural balances; its synthetic
`CURRENT-RESULT` row carries cumulative earnings and its total is a
reconciliation check (zero when balanced). All presentation/report amounts
are exact cents. Consolidation multiplies each source balance by an explicit
positive rate and rounds each account side to cents `HALF_UP`; elimination
pairs affect only the saved worksheet.

| Rule | Invariant | Behavioral regression |
| --- | --- | --- |
| `ACCT-REPORT-01` | Revenue buckets use entity-scoped posted/reversed ledger activity, include zero buckets, and reconcile to revenue statement rows. | `revenueByPeriodReturnsCalendarBucketsAndReconcilesToProfitAndLoss`, `revenueByPeriodIsEntityScoped`, `revenueByPeriodRejectsInvalidAndOversizedRanges` |

The statements page offers `GET /accounting/reports.csv` for `trial-balance`,
`profit-and-loss`, and `balance-sheet`, using the same inclusive date filters,
session-selected entity, access checks, and existing report queries. Exports are
UTF-8 CSV with CRLF records and preserve source row order and exact decimal
strings. Text cells are quoted, embedded quotes doubled, and formula-like text
prefixed with an apostrophe; numeric values are not rewritten. Trial balance
ends with a `TOTAL` row summing its debit/credit activity and balances. P&amp;L
ends with a `NET_RESULT` row; balance sheet ends with a `BALANCE_CHECK` row
whose amount is the report's reconciliation residual, not net assets. Unknown
report names, malformed dates, reversed date ranges, and entities outside the
selected viewer's membership are rejected. Export does not add another ledger
query or posting path.

Architecture reference scenario (EUR, no opening balances):

| Event | Debit | Credit |
| --- | --- | --- |
| Receive 10 units at EUR 40 | Inventory 400 | Receipt accrual 400 |
| Supplier invoice, 20% illustrative input tax | Receipt accrual 400; input tax 80 | Payables 480 |
| Pay supplier | Payables 480 | Cash 480 |
| Ship 3 units at FIFO cost EUR 40 | COGS 120 | Inventory 120 |
| Invoice 3 units at EUR 70 plus 20% illustrative tax | Receivables 252 | Revenue 210; output tax 42 |
| Receive customer payments | Cash 100 and 152 | Receivables 100 and 152 |

Expected balances: inventory debit 280, COGS debit 120, receivables/payables/
receipt accrual zero, cash credit 228, net income 90, and balance-sheet
reconciliation zero after current earnings. Tax values are invented teaching
figures, not compliant tax advice.

## Local screens and lifecycle

The local pages provide chart and cost-center maintenance, searchable/paged
journals, draft creation, preview/detail, post/cancel/reversal, trial balance,
P&amp;L, balance sheet, period close/reopen, accrual schedule generation, and
consolidation snapshot/elimination editing. The ledger page also supports
atomic batch posting, paged batch search and batch detail with journal links.
All mutations require the local administrator persona and append Platform
audit history transactionally.
Accrual generation creates a draft and advances its schedule atomically; a
cancelled generated draft is not automatically re-created. Platform fiscal
period closure remains irreversible; the accounting close overlay may be
reopened with a reason.

### Fiscal close and reversals

New journal postings and reversals must fall within both an open Platform fiscal
period and an open accounting close overlay. Closing a period leaves previously
posted journals intact; a journal in a closed period can be reversed in a later
open period without reopening the original period. Reversal dates may equal or
follow the original journal date but cannot precede it, so historical trial
balances never show a correction before its source. Failed closed-period or
backdated attempts leave the original journal and its history unchanged. An
identical retry of a successful reversal returns the same journal even if its
period has since been closed.

Entity-scoped **account mappings** bind posting roles (`CASH`,
`ACCOUNTS_RECEIVABLE`, `ACCOUNTS_PAYABLE`, `INVENTORY`, `RECEIPT_ACCRUAL`,
`INPUT_VAT`, `OUTPUT_VAT`, `REVENUE`, `COGS`, `EXPENSE`) to active chart
accounts. Consumers call `requireMappedAccount` instead of hard-coding account
IDs. Entity 1 is seeded to the default chart codes; other entities must map
roles before posting consumers can resolve accounts.

`AccountingService.postedCogsByPeriod` reads inclusive journal-date bounds
directly from the entity's posted and reversed journals. It returns a functional-
currency net amount (debits less credits), the COGS mapping history in force,
and source/reversal links for every matching journal. A reversal retains the
COGS account attributed to its original journal, and credits such as customer
returns reduce the period amount. Mapping changes and clears are recorded
append-only in the same transaction as the current mapping change. V05007 takes
a current-state snapshot only; it does not invent earlier mapping or journal
history. The first fully covered date is the day after that snapshot. A period
before coverage, a posting older than the snapshot, an unmapped interval, or
ambiguous timestamps returns `UNAVAILABLE` with a null amount rather than a
partial total. The read does not infer inventory or Workflow events.

## Read-only fiscal close checklist and source drilldown

`AccountingService.periodCloseChecklist` reads one Platform fiscal period,
counts its draft and posted/reversed journal entries, and returns a bounded
page of the actual Accounting journals. It does not close/reopen the Platform
period or Accounting overlay, create a readiness decision, or query owner
modules. `ACCOUNTING_CHECKS_CLEAR` means only that no Accounting draft blocks
the existing close command; Workflow close/job evidence is explicitly marked
unavailable.

`AccountingService.sourceJournals` performs an exact, entity-scoped lookup by
normalized source type and exact source reference. The result links only real
Accounting journals and labels owner-module detail as unavailable rather than
inferring a ticket, invoice, or inventory record. No source owner tables are
queried.

`GET /accounting/periods/{id}/checklist` is linked from the existing fiscal
period table. `GET /accounting/source-journals?sourceType=...&sourceReference=...`
is linked from the journal directory and checklist. Both are read-only and use
the selected session entity; the existing Accounting close/reopen actions
remain the only overlay mutation paths.

| Rule | Invariant | Behavioral regression |
| --- | --- | --- |
| `ACCT-CLOSE-01` | Count period-bounded drafts and posted journals without mutating close state or claiming cross-module readiness. | `AccountingCloseChecklistTest.reportsDraftBlockersAndExactSourceJournalsWithoutMutatingCloseState` |
| `ACCT-SOURCE-01` | Drill down only by exact entity/source identity and show an explicit owner-evidence limitation. | `AccountingCloseChecklistTest.reportsDraftBlockersAndExactSourceJournalsWithoutMutatingCloseState`, `rejectsInvalidPagingAndInaccessibleSourceQueries` |

The existing Workflow integrations coordinate shipment stock posting and
completed-Service billing through their own APIs and transactions. They do not
change this Accounting checklist into a cross-module close authority.
Consolidation worksheets are snapshots, not official group reports.
This module simulates accounting for education and is not production software.

## Verification

`AccountingServiceTest` exercises posting, idempotency, reversal, reports,
period close, concurrency, recurring accruals, entity/role boundaries,
consolidation, and the worked reference scenario. `AccountingCogsPeriodTest`
verifies mapping-history coverage, mapped-account attribution, source/reversal
links, credit-only returns, entity isolation, and an unpaged 101-journal result;
`AccountingRoleMigrationUpgradeTest` verifies the V05007 no-backfill snapshot.
`AccountingPostingBatchTest`
verifies canonical amount-scale retries, changed-payload conflicts, paging,
1/100 count boundaries, concurrent replay, entity isolation, write
authorization, database rereads, and late-child/period rejection rollback
with corrected source recovery. `AccountingWebTest` covers rendered local pages and
form/redirect behavior, batch creation and detail, per-test rollback, CSV date
validation, exact reversal totals, draft exclusion, selected-entity currency,
Viewer access, and download headers. `AccountingCsvTest` verifies stable headers, row ordering,
quote and formula escaping, exact totals, and distinct statement reconciliation
records. `DistributionIT` exercises the named-module distribution, role checks,
and CSV download and totals across the file-backed persistence restart.
See `docs/business-rules.md` and `docs/implementation-status.md` for the
current matrix and measured verification results.
