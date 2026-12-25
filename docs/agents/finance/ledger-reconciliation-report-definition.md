<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Ledger reconciliation report — proposed definition

AI-generated educational example. Not production software.

- **Work package:** KS-REC-512 / issue #1533.
- **Status:** **PROPOSED.** This documentation-only contract does not implement a report or make an owner choice final.
- **Source baseline:** `origin/master` at `5408fab22c05d9ce0be74e0d26646b9014042768`.
- **Scope:** Reconcile one entity's receivables, payables, bank, inventory, WIP and fixed-asset subledgers with the corresponding Accounting control balances at one inclusive cutoff. No journal, stock, allocation or subledger changes are made.

## Proposed report contract

Read [`specs/24-reporting.md`](../../../specs/24-reporting.md) and the financial ownership rules in [`specs/00-architecture.md`](../../../specs/00-architecture.md): Accounting owns the general ledger, Inventory owns physical quantities and FIFO layers, and reports consume owner-module public APIs. The required report is a read-only comparison, not a second accounting ledger and not a correction workflow.

| Invariant | Proposed definition |
| --- | --- |
| Scope | One authorized legal entity and one `LocalDate asOf`, inclusive through the end of that entity-local business date. Never combine entities. |
| Currency | Show all comparable values in the entity's functional currency. Do not silently convert foreign-currency bank balances; keep them separate or report that comparison as `UNAVAILABLE` until an owner-approved as-of translation source exists. |
| Date basis | Compare events effective for the financial posting on or before `asOf`; show invoice, document, statement and physical movement dates as evidence, not as interchangeable cutoffs. A source that cannot select or reconstruct the same cutoff cannot produce a complete total. |
| Ledger side | Use Accounting's balance through `asOf` for the control account(s) selected by role. Normalize the normal balance to positive: debit-normal for assets and credit-normal for liabilities and contra-assets. Keep the account ID/code and mapping evidence with the result. |
| Variance | `ledger normal balance - subledger balance`. A zero variance is exact to the entity's currency scale; use `BigDecimal`, not floating-point tolerances. Fixed assets show cost, accumulated depreciation and impairment separately, plus net carrying value. |
| Row states | `RECONCILED` means complete evidence and zero variance; `UNRECONCILED` means complete evidence and a nonzero variance; `UNAVAILABLE` means a source, cutoff, currency or mapping is incomplete or unprovable. Never substitute zero or a current value for missing history. |
| Overall state | `UNAVAILABLE` if any required row is unavailable; otherwise `UNRECONCILED` if any row differs; otherwise `RECONCILED`. Do not add unlike asset and liability balances into a meaningless grand total. |
| Causes | Show a cause only when owner evidence supports it (for example, a control journal without a matching subledger source), with stable source/journal references. Otherwise say `UNEXPLAINED`; do not infer a cause from the amount or auto-post an adjustment. A cause explains evidence, not whether an entry is correct. |
| Consistency | One read-only `REPEATABLE_READ` snapshot and one displayed `generatedAt`; all owner reads must join that snapshot. Exclude drafts/unposted items and apply reversals from their own effective dates. |
| Access and effects | Recommend administrator-only, entity-authorized access, matching the existing fixed-asset reconciliation. The report is read-only: it neither repairs differences nor marks them approved. |
| Presentation | Show each subledger total, mapped role/account, ledger control amount, variance, state, coverage/limitation and available cause references. HTML, print and CSV must agree; unavailable values remain unavailable in every format. |

This compares financial subledgers to financial control accounts. It is separate from the cash-conversion proposal's ledger-based DIO, which explicitly does not gate on physical-stock reconciliation. It also does not claim that a balanced general ledger proves complete source-module evidence.

### Component scope

- **Receivables:** Sum posted customer obligations, credits, receipts/allocations, refunds and write-offs as of the cutoff, in the AR subledger's normal-side amount. Exclude drafts and documents not yet posted. Reversals and allocations affect the balance only from their effective dates.
- **Payables:** Sum posted supplier obligations, credits and payments/allocations as of the cutoff. Compare trade AP only to `ACCOUNTS_PAYABLE`; do not fold `RECEIPT_ACCRUAL` into trade payables. A separate receipt-accrual reconciliation is a later scope choice.
- **Bank:** Compare the Treasury-owned entity-wide bank-book total in functional currency with the `CASH` control balance once. Do not sum a per-bank reconciliation's repeated entity-wide GL balance. State which bank accounts and statement coverage are included; a missing statement is not a zero balance.
- **Inventory:** Recommend the owner's on-hand FIFO carrying value at the cutoff, with reserved and quality-held units included once because they remain on hand. Exclude in-transit value unless a separately mapped in-transit control is approved. Do not use a present-day valuation for a historical date.
- **WIP:** Show the remaining accepted material/labor/overhead value not yet released to finished inventory, scrap, or a supported return, against a distinct `WORK_IN_PROGRESS` control account. Do not also count released value in Inventory. Missing source cost or an unconfigured/shared WIP mapping is unavailable, not zero.
- **Fixed assets:** Reuse the existing posted-evidence reconciliation for gross cost, accumulated depreciation, accumulated impairment and net carrying value. Exclude unposted estimates; include a disposal or reversal only from its supported effective date. Provide source evidence for nonzero variances before claiming a cause.

## Integrated public reads and known gaps

The audit below is against the stated `origin/master` baseline. These sources are public module APIs; an eventual implementation must not read another module's tables or internal classes.

| Owner | Integrated public evidence | Gap for this report |
| --- | --- | --- |
| Accounting | [`AccountingService.trialBalance`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/AccountingService.java) returns entity-scoped ledger balances through an inclusive date. [`accountMappings`](../../../erp-accounting/src/main/java/org/kitchensink/erp/accounting/api/AccountingService.java) and `requireMappedAccount` resolve the currently mapped role; `AccountRole` includes `ACCOUNTS_RECEIVABLE`, `ACCOUNTS_PAYABLE`, `CASH`, `INVENTORY`, `WORK_IN_PROGRESS`, and the three fixed-asset control roles. | The mapping read is current-state only, not the role/account mapping that was in force at an arbitrary historical cutoff. A public mapping-history and as-of control-balance contract is needed before historical remapping can be proven. `trialBalance` is ledger evidence, not a substitute for any subledger. |
| Receivables | [`ReceivablesService.aging`](../../../erp-receivables/src/main/java/org/kitchensink/erp/receivables/api/ReceivablesService.java) and `customerStatement` are available; statements are per customer. | `aging(asOf)` uses current mutable `open_balance` and applies `asOf` to due-date buckets; it is not an entity-wide historical AR balance. A complete entity-level cutoff total and source/reversal evidence read is missing. |
| Payables | [`PayablesService.aging`](../../../erp-payables/src/main/java/org/kitchensink/erp/payables/api/PayablesService.java) and `supplierStatement` are available; statements are per supplier. | `aging(asOf)` also buckets current mutable `open_balance`; supplier totals are per supplier. An entity-wide historical AP balance and source/reversal evidence read is missing. |
| Treasury | [`TreasuryService.reconcileReport`](../../../erp-treasury/src/main/java/org/kitchensink/erp/treasury/api/TreasuryService.java) and `BankReconciliation` report one account's latest statement closing and a date-bounded mapped-CASH trial-balance amount. | The implementation returns zero if no statement exists, while missing coverage must be `UNAVAILABLE`. Its mapped-CASH book amount is entity-wide, so repeating it per bank account would duplicate the ledger total. `BankAccount.bookBalance` has no cutoff argument, the reconciliation result has no currency field, and there is no complete entity-wide functional-currency bank snapshot. Foreign bank currencies are not safely additive without an accepted FX source. |
| Inventory | [`InventoryService.valuation`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java) reads FIFO valuation at current posted movements; stock and trace reads are current or bounded to an exact stock identity. | There is no integrated entity-wide valuation at an arbitrary business-date cutoff. The daily historical valuation in [open PR #1535](https://github.com/kabutz/kitchensink/pull/1535), linked to issue #1523, is still unmerged and is not an available dependency for this proposal. |
| Manufacturing / WIP | `WorkOrderProductionService.yieldSnapshot` and persisted output/disposition evidence describe production quantities and events. `AccountRole.WORK_IN_PROGRESS` exists. The Finance [WIP posting proposal](production-posting-roles.md) explicitly records that a complete production-cost posting/source contract is not available. | No public entity-wide WIP carrying-value snapshot at a cutoff exists; output yield and event lookups do not prove a complete remaining-cost balance. Accepted cost sources, release/return treatment, and a WIP evidence aggregate are missing. |
| Assets | [`AssetService.ledgerReconciliation`](../../../erp-assets/src/main/java/org/kitchensink/erp/assets/api/AssetService.java) is already administrator-only, entity-scoped, inclusive-date, and `REPEATABLE_READ`; it compares posted capitalization/depreciation/impairment/disposal evidence with mapped ledger amounts, including linked reversal timing. | It supplies aggregate variances but not source-level variance causes, and it resolves current mappings rather than proving historical role mappings. Reuse the supported totals; add public evidence detail only if the owner accepts cause drilldown as a report requirement. |
| Reporting | [`ReportingService.financialDashboard`](../../../erp-reporting/src/main/java/org/kitchensink/erp/reporting/api/ReportingService.java) reads a P&L range and balance-sheet cutoff; current reports also expose distinct operational measures. | No cross-subledger reconciliation report exists. `financialDashboard` starts `REQUIRES_NEW` and does not include subledger reads; the new composition must own its snapshot and call the owner APIs directly rather than delegate to it. |

The Treasury behavior above is visible in [`JdbcTreasuryService.reconcileReport`](../../../erp-treasury/src/main/java/org/kitchensink/erp/treasury/internal/JdbcTreasuryService.java): it selects the latest statement at or before the date and calculates mapped `CASH` from the full entity trial balance. The integrated Asset read is a genuine fixed-asset reconciliation, but its aggregate-only response does not itself enumerate the sources of a variance.

Open PR #1537 (issue #1524) proposes COGS role-history support. It is not integrated and does not supply historical mappings for all control roles; it must not be cited as an available read. Neither that PR nor the Inventory PR blocks this definition: the proposal reports those gaps and requires future implementation slices to start from integrated public contracts.

## Hypothetical worked example

Assume one EUR entity and inclusive cutoff `2030-01-31`; all six owner reads and mapping evidence are complete. The example's manual journals are deliberately unmatched source evidence, not a recommendation to accept them.

| Component | Subledger | Ledger normal balance | Ledger − subledger | State and evidence |
| --- | ---: | ---: | ---: | --- |
| Receivables | EUR 12,300.00 | EUR 12,300.00 | EUR 0.00 | `RECONCILED` |
| Payables | EUR 7,500.00 | EUR 7,450.00 | EUR -50.00 | `UNRECONCILED`; manual journal `J-204` debits AP EUR 50.00 and has no Payables source link. |
| Bank | EUR 8,000.00 | EUR 8,000.00 | EUR 0.00 | `RECONCILED`; all included accounts are EUR and statement coverage is complete. |
| Inventory | EUR 6,000.00 | EUR 6,150.00 | EUR 150.00 | `UNRECONCILED`; manual journal `J-205` debits Inventory EUR 150.00 without an Inventory movement link. |
| WIP | EUR 2,000.00 | EUR 2,000.00 | EUR 0.00 | `RECONCILED` |
| Fixed-asset gross cost | EUR 6,000.00 | EUR 6,000.00 | EUR 0.00 | `RECONCILED` |
| Fixed-asset accumulated depreciation | EUR 1,000.00 | EUR 1,000.00 | EUR 0.00 | `RECONCILED` |
| Fixed-asset accumulated impairment | EUR 200.00 | EUR 200.00 | EUR 0.00 | `RECONCILED` |
| Fixed-asset net carrying value | EUR 4,800.00 | EUR 4,800.00 | EUR 0.00 | `RECONCILED`; cost less depreciation and impairment. |

The overall report is `UNRECONCILED`. It displays the two exact journal references and their missing source links for review; it does not call those entries valid, change either ledger, or post a balancing amount. If the WIP snapshot were missing, the WIP row and overall state would instead be `UNAVAILABLE`, with no invented zero WIP value.

## Cutoff, remapping, completeness and access

1. **One date and snapshot.** Accept one inclusive `asOf` date; return the entity timezone/currency context and `generatedAt`. Use the source's effective posting date for balance changes. A reversal affects a cutoff only on/after its reversal date. A later backdated posting may change a rerun; the generated timestamp identifies when the snapshot was read, not a promise of immutable historical output.
2. **Mapping at cutoff.** Resolve control roles through Accounting, never hard-coded account IDs. A role remapped after `asOf` must not silently make its new account the historical control account. Until effective-dated mapping evidence proves the account in force, return `UNAVAILABLE` for that comparison. Detect a missing or ambiguous mapping, and detect `INVENTORY`/`WORK_IN_PROGRESS` sharing one account if they are shown as separate rows. Fixed-asset cost and contra roles must remain distinct as required by the existing Asset contract.
3. **Data completeness.** Return `UNAVAILABLE` for missing owner coverage, legacy records without reconstructable history, missing bank statement coverage, unmapped roles, unsupported currency conversion, inconsistent source/posting dates, or an owner read that cannot join the report's snapshot. Do not convert an empty page, missing statement, or missing evidence into a zero balance. Report exactly which source and date boundary is unavailable.
4. **Read isolation.** The eventual Reporting operation should begin one read-only `REPEATABLE_READ` transaction and call participating public APIs on the same DataSource. Owner reads must join rather than start `REQUIRES_NEW`; `financialDashboard` is not a suitable wrapper because it starts a separate transaction. No cross-module table reads, internal imports, writes, audit changes, or correction postings are part of this report.
5. **Evidence-based explanations.** A complete nonzero variance remains `UNRECONCILED`, even when a likely cause is displayed. Link matched and unmatched journals, invoices, payments, stock movements, WIP events, bank statements or asset postings using stable public identifiers. If evidence cannot establish causality, display `UNEXPLAINED`; the operator follows the owning module's normal correction/reversal process separately.
6. **Access.** Recommend administrator-only access, checked for the selected entity on every request and source read. Never include a second entity's accounts, counterparties, bank rows or values. Do not expose foreign currency as a functional-currency amount without an approved translation rate and its as-of evidence.

### Explicit owner choices and recommendations

| Decision for owner | Recommendation | Reason |
| --- | --- | --- |
| Balance date basis: document date, source effective date, or GL posting date | Use the date on which the source becomes a posted financial effect, aligned with the linked journal date; show document dates as evidence. | Avoids comparing a posted GL cutoff with mutable invoice-date or due-date balances. Existing owner APIs must explicitly support this date or return `UNAVAILABLE`. |
| Bank currencies | First slice compares only accounts with a provable functional-currency balance; foreign-currency accounts make the bank total `UNAVAILABLE` until Treasury exposes functional values and an approved as-of FX policy. | Prevents summing unlike currencies or misusing the per-account statement report's entity-wide CASH balance. |
| Inventory/WIP boundary | Keep Inventory and WIP as separate rows/accounts; include reserved and held on-hand value once, exclude in-transit unless separately mapped, and transfer cost exactly once between WIP and finished inventory. | Matches module ownership and avoids double-counting the same physical/source cost. |
| Mapping changes | Require append-only effective-dated role mappings and expose the account history used by every cutoff; fail closed where the history does not prove coverage. | Current mappings alone cannot identify a former control account. The unmerged COGS-history PR does not settle this for other roles. |
| Role with no evidence or unexplained variance | Keep row-level `UNAVAILABLE` distinct from a complete nonzero `UNRECONCILED` difference; do not suppress a row or auto-correct. | Missing data is not zero, and cause review is not posting authorization. |
| Access | Administrator-only, with entity authorization and identical HTML/print/CSV outputs. | Consistent with existing Asset reconciliation and the sensitivity of complete entity control balances. |

These are recommendations for owner approval, not decisions already accepted by issue #1533. Any accepted change to numbered specifications belongs to the Architect; this document is a source-backed Finance proposal only.

## Bounded implementation slices (estimates, not assignments)

Each slice is independently bounded; production and test line estimates are separate. Planning should check live issue/PR dependencies and actual module ownership before marking any implementation ready. The Reporting composition must wait for the required owner reads to be integrated; no slice may implement a substitute by reading another module's schema.

| Order | Owner / slice | Scope and dependency | Production estimate | Test estimate |
| --- | --- | --- | ---: | ---: |
| 1 | Finance / Accounting control read | Append-only effective-dated history for every supported control role; entity/date-scoped mapping evidence and normal-side ledger balances. Review the unmerged COGS-history work first; it is not a complete role-history API. | 140–220 | 180–280 |
| 2 | Finance / Receivables cutoff read | Entity-wide posted AR balance and source events through `asOf`, including credits, allocations, refunds, write-offs and reversals; keep mutable current aging separate. | 130–210 | 170–260 |
| 3 | Finance / Payables cutoff read | Entity-wide posted AP balance and source events through `asOf`, including supplier credits, payment allocations/reversals and clear exclusion of receipt accrual. | 130–210 | 170–260 |
| 4 | Finance / Treasury cutoff read | Complete entity-wide bank balance and statement-coverage result by bank account, with functional-currency basis, explicit missing/foreign-currency states, and no repeated cash-control total. | 120–200 | 160–250 |
| 5 | Logistics / Inventory valuation cutoff | Entity-wide FIFO carrying value for one business date and explicit history completeness. Review PR #1535 if it integrates; otherwise implement from the current public contract, never from another module's tables. | 140–230 | 180–300 |
| 6 | Manufacturing / WIP value snapshot | Accepted source-cost and disposition evidence for remaining WIP at one cutoff, reconciled to `WORK_IN_PROGRESS`; depends on accepted WIP posting/source ownership and cannot be inferred from yield quantities. | 160–250 | 200–320 |
| 7 | Assets / variance evidence detail | Extend the existing aggregate `ledgerReconciliation` with public linked source evidence for nonzero variances; retain its current posted-only, cutoff and reversal behavior. | 100–160 | 130–220 |
| 8 | Integration / Reporting composition | One authorized snapshot, six row states, mapping and cause evidence, consistent HTML/print/CSV and no posting path; depends on integrated required owner reads. | 180–300 | 230–350 |

No additional Assets aggregate is proposed: the integrated `AssetService.ledgerReconciliation` already supplies the as-of posted totals and variances. Slice 7 adds the evidence links needed to explain an asset variance. Each implementation issue needs its own observable regressions, including entity isolation, inclusive cutoff, remap, reversal, missing history/source, zero balance, foreign bank currency, and one nonzero variance with linked evidence.

## Scope and verification record

This issue adds a proposal only. No application API, migration, report, business-rule acceptance, or tests are included; no build is appropriate. Source checks were performed against `origin/master` SHA `5408fab22c05d9ce0be74e0d26646b9014042768`, including the existing owner API contracts and open PR list. PR #1535 and PR #1537 remain pending and were treated as unavailable, not as integrated dependencies.