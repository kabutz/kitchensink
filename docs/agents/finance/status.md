<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Finance agent status

AI-generated educational example. Not production software.

## Current issue #485 checkpoint

- Dispatcher assignment: #485 / KS-REC-080, based on `origin/master` at
  `1e8f1fca3b17b9ad1810816ab894580adf40f9b8` after accepted checkout contract
  #483. Finance #589 and Integration #590 accepted that contract.
- Branch: `issue/485-ks-rec-080-implement-accepted-allocated-receipt-refund-capabilit`.
- Scope: add an AR-owned allocated-receipt refund service path, immutable
  allocation/return/credit/refund links and `V11007`; do not implement
  Storefront/Workflow behavior, external payments or shipping proration.
- Verification: `./mvnw -B -pl erp-receivables -am test` passed all 12 reactor
  modules, including **49 Receivables tests** with 0 failures, errors or skips.
  `scripts/check-licenses.sh` inspected 1,598 files with 0 errors;
  `git diff --check` passed; reactor Javadoc generation succeeded with warnings.
- PR: [#620](https://github.com/kabutz/kitchensink/pull/620) targets `master`
  and closes #485. Implementation commit `750548f28d565fbb08ce6ddbe561def5ec91d578`
  is pushed; the PR head will include this handoff/status update. GitHub
  reported no checks at initial publication.
- Status: implementation and regression coverage are complete; issue remains
  `status:in-progress` until this documentation update is pushed, the final PR
  head is verified and the issue transitions to review. Checkout settlement
  and acceptance #381/#406 remain gated.
- Next: push the handoff/status update, record the exact final PR head on #485,
  transition it to review, then park on `feature/finance` and use the dispatcher
  for another independent issue.

## Previous issue #29 checkpoint

| Field | Value |
| --- | --- |
| Issue | #29 / KS-19-007 — fixed-asset posting ownership decision |
| Branch | `issue/29-ks-19-007-agree-the-fixed-asset-posting-map-and-ownership-of-acq` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Base / audited source | `8dada80c9d0b5e0014827f9fc43a6dc02abe8700` |
| Scope | Finance proposal in `docs/agents/finance/fixed-asset-posting-decision.md`; no runtime code or shared posting document changes |
| Published checkpoint | Proposal commit `7d33fef`; draft [PR #266](https://github.com/kabutz/kitchensink/pull/266) |
| Verification | `git diff --check` passed; independent arithmetic checks passed for balanced examples 008–014. No application tests run (documentation-only decision). |
| Current state | Finance accepts its proposal portion; Operations, Integration and Core acceptance was requested in [issue comment](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7676242420) and remains outstanding. Issue #29 is `status:blocked` as recorded [here](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7676258146); the overall record is not approved/available. |
| Blocker | Required cross-owner decisions are outstanding. `origin/master` advanced to `570aa58` after assignment; this branch is two commits behind. No merge was attempted. |
| Next action | Keep PR #266 draft and the issue blocked pending owner decisions; resume only through the dispatcher/owner process. |

## Previously verified integrated-baseline checkpoint

| Field | Value |
| --- | --- |
| Branch | `issue/127-ks-11-001-complete-invoice-and-credit-replay-rollback-boundaries` |
| Worktree | `/Users/heinz/git/kitchensink-finance` |
| Verified source SHA | `341974b0b39becd63830b8d1aac2706398e3476f` (issue #127 commit plus verified master synchronization; Java 25 clean verification passed) |
| Receivables module SHA | `8413ac5d47a9e73515d9c75dc096a95bcb4dc21b` (refund-reference idempotency) |
| Receivables wiring SHA | `ecb2fcc9485886345950d1cda303e8d4aebce495` |
| Payables module SHA | `ebcf7240dff0e5d9911fae44f2ffb48f3c550a29` (approval override, proposal payload idempotency, coverage) |
| Payables wiring SHA | `47258fc873c9a6956d734e50462c44324dc95706` (root/app; Core review) |
| Treasury module SHA | `2085f117e484e3f25102609451f8622287045dcf` (partial matching, V13002 payload hashes, forecast fallback) |
| Treasury wiring SHA | `9071e95f7596574848e8262be9a93ead96698a23` (root/app; Core review) |
| Risk module SHA | `f761a554ca09a64c2aa9c3e279d6755f0d2335af` (coverage and exposure cleanup) |
| Risk wiring SHA | `7109676964b1296d041fefececa06f43a5346aa6` (root/app; Core review) |
| Operator UI polish SHA | `cd206c3e82451fc069103018e3221b36a0a2c0ce` |
| QA-0001 fix SHA | e7e49503fb8ec7b38ae6a941d893989da7f09125 |
| Branch sync | Issue #127 was dispatched from `origin/master` at `59503df0821c4013e55b0d3502b9f872593cf0b9`, then synchronized with verified `origin/master` at `2ad233f` (includes PR #283). Issue #80 was merged in PR #279. |
| QA-0001 | **VERIFIED** by QA; `docs/qa-findings.md` records independent verification at source `2d5349b` |
| QA-0002 | **VERIFIED** by QA; `docs/qa-findings.md` records independent verification at tested source `e61a34d`, included in the current integrated revision |
| Overall finance | **PARTIAL / NOT READY_FOR_REVIEW** — all five assigned module coverage gates pass, but the cross-module financial reference flow and Workflow registration/graph review remain open. PR #284 has a requested review correction for Sales-sourced invoice rollback; the correction is now implemented and verified on the reactivated issue branch. Current Receivables JaCoCo reports 84.2% line / 80.3% branch overall and 95.5% / 85.9% in `internal`. PR #279 for issue #80 and PR #272 for issue #79 are merged. |
| HTTP port | `8083` assigned; no standalone server launched during this continuation (distribution tests use ephemeral ports) |
| DB path | Default is `jdbc:h2:file:./data/kitchensink` relative to launch working directory; acceptance tests used temporary databases; standalone path resolution was not rechecked |

## Previous assignment: issue #127

- **State:** Reviewer-requested correction implemented, verified and pushed to [PR #284](https://github.com/kabutz/kitchensink/pull/284); issue #127 has been returned to `status:review`.
- **Branch/base:** `issue/127-ks-11-001-complete-invoice-and-credit-replay-rollback-boundaries`, based on `origin/master` at `59503df0821c4013e55b0d3502b9f872593cf0b9`, synchronized with `origin/master` at `2ad233f`; verified source `341974b0b39becd63830b8d1aac2706398e3476f`.
- **Scope:** Invoice and credit-note create retries with a matching entity/source key now additionally require the original reference to match. The check is separate from the persisted payload hash to preserve compatibility with existing stored hashes; no migration or public API signature changed.
- **Regression coverage:** `ReceivablesReplayBoundaryTest` exercises rollback and exact retry recovery for invoice create, invoice post, and credit create/post; it checks persisted state/history/audit/journal effects, exact amounts, entity isolation, and Viewer write denial. The reviewer-requested Sales-sourced posting test now proves final-audit failure also rolls back Sales billing quantity, billing candidates, Sales history and ledger effects; retry records the allocation exactly once. `ReceivablesServiceTest.duplicateSourceKeyConflict` covers changed-reference rejection for a reused source key.
- **Focused verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-receivables -am verify` passed **25 Receivables tests**, 0 failures/errors/skips.
- **Packaged verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am -Dtest=ReceivablesReplayBoundaryTest -Dsurefire.failIfNoSpecifiedTests=false verify` passed the selected test and all **14 `DistributionIT` tests**.
- **Full verification:** The first `clean verify` on the assigned base stopped in untouched `erp-subscriptions` at `SubscriptionBillingRangeTest.overflowingFullChargeAndProratedChargeFailBeforePreviewInsert` (23 tests, 0 failures, 1 error). After merging verified master commit `2ad233f` (PR #283 fixes the regression), the previous source passed with 464 Surefire + 14 Failsafe tests. With the review correction, `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed: **479 Surefire + 14 Failsafe tests**, 0 failures/errors/skips; the updated `ReceivablesReplayBoundaryTest` passes 4/4.
- **Coverage:** Current focused JaCoCo report is **84.2% line / 80.3% branch** for Receivables and **95.5% / 85.9%** for `internal`; both module and business-logic targets pass.
- **PR state:** Open at PR #284 with the reviewer-requested Sales-sourced rollback/retry coverage. Implementation is `b82066f`; status and handoff updates are pushed on the same branch.
- **Next:** Confirm the worktree is clean and request the next assignment through `./scripts/assign-issue.sh finance --next`.

## Prior assignment: issue #79

- **State:** Implementation and verification complete; commit `1473b54` was merged in [PR #272](https://github.com/kabutz/kitchensink/pull/272), and issue #79 is closed.
- **Scope:** Complete regression coverage and public API/module documentation for source-batch replay, conflict, entity, authorization, boundary, concurrency, and transaction rollback behavior. The existing atomic posting implementation was retained; no posting behavior or migration changed.
- **Changed files:** Accounting batch regression tests, Accounting API Javadocs, `erp-accounting/README.md`, this status, the Finance handoff, and `docs/implementation-status.md`.
- **Focused verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -pl erp-accounting -am verify -B` passed 29 Accounting and 4 Foundation tests; the batch test class passed 8/8.
- **Packaged verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -pl erp-acceptance-tests -am verify -B` passed all 13 packaged `DistributionIT` tests.
- **Full verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed 437 Surefire and 13 Failsafe tests, with 0 failures, errors, or skips. At verification, this branch was eight commits behind `origin/master` at `1520560`; those changes do not require synchronization for this bounded issue.

## Module inventory

| Module | State | Evidence / notes |
| --- | --- | --- |
| accounting (05) | **PARTIAL** | Chart, journals, mappings, reports, periods, reversals, recurring accruals, consolidation and persistent atomic posting batches are implemented. On the separate issue #80 snapshot, 28 module tests pass and module coverage is `86.7%` line / `85.6%` branch; internal package `96.3%` / `88.5%`. On the issue #79 snapshot, 29 Accounting tests pass; coverage was not re-measured. Migration `V05003`; cross-module financial acceptance remains open. |
| receivables (11) | **PARTIAL** | Invoice/credit/debit/write-off, payment/allocation/refund, aging, collections, statements, dunning, pro forma, posting preview and print are implemented. Issue #127 focused verification passes 25 tests; current module coverage `84.2%` line / `80.3%` branch, internal `95.5%` / `85.9%`. Coverage targets pass; migrations through `V11005`. |
| payables (12) | **PARTIAL** | Supplier invoices, three-way match, tolerances, approvals, credits, payments/allocation, schedules, aging, disputes, proposals, expenses and statements are implemented. 32 tests pass; module coverage `86.6%` line / `79.8%` branch; internal `95.7%` / `85.4%`. Coverage floors pass; migrations through `V12003`. |
| treasury (13) | **PARTIAL** | Simulated banks, CSV preview/import, matching, charges, FX transfers, forecast, reconcile and payment batches are implemented. 17 tests pass in the current full-reactor verification; previously measured module coverage is `84.4%` line / `82.0%` branch, internal `96.7%` / `86.3%`. Coverage floors pass; **QA-0001 is independently verified and closed** in `docs/qa-findings.md`. Migrations through `V13002`. |
| risk (22) | **PARTIAL** | Register, credit exposure, concentration, overdue, FX sensitivity, obsolescence, scoring, mitigations and stress snapshots use public APIs. Issue #200 passes 24 Risk tests; coverage is `83.16%` line / `83.61%` branch for the module and `95.32%` / `85.51%` for `internal`. Supplier commitments exclude posted billed quantities even after settlement; migrations remain through `V22002`. |

## Receivables gap-fill evidence

- Command: `./mvnw -pl erp-receivables -am test -Dsurefire.failIfNoSpecifiedTests=false -B`
- Earlier gap-fill verification: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-receivables -am verify -B` → **21 module tests, 0 failures, 0 errors, 0 skipped** at that earlier snapshot. Issue #127 verification and coverage are recorded above.
- Migrations: `V11002__receivables_writeoff_dunning_debit.sql`, `V11003__receivables_pro_forma.sql`, `V11004__receivables_payment_refunds.sql`
- Write-off: Dr EXPENSE / Cr AR, `CUSTOMER-WRITEOFF`, idempotent `sourceKey`
- Debit note: Dr AR / Cr REVENUE / Cr OUTPUT_VAT, `CUSTOMER-DEBIT`, increases open balance
- Dunning: L1≥1 / L2≥30 / L3≥60 days overdue; persist run snapshot; non-posting
- Refunds retain original payment amount and enforce `allocated + remaining + refunded = amount`; full/partial refunds and refund-after-allocation preserve status and journal history.
- Screens: `/receivables/statements`, `/receivables/dunning`, `/receivables/invoices/{id}/print`, posting preview on draft detail
- Nav links from receivables index only (no erp-app wiring in this commit)

## Risk evidence

- Previous integrated-baseline command: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-risk -am verify -B`
- Previous result: **16 tests, 0 failures, 0 errors, 0 skipped**; module `81.8%` line / `83.2%` branch; internal `93.9%` / `85.2%`.
- Issue #199 command: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am verify`
- Issue #199 result: **20 Risk tests, 0 failures, 0 errors, 0 skipped** across the 16-module reactor; module coverage is `82.99%` line / `83.98%` branch; internal is `95.26%` / `85.92%`. Both coverage gates pass.
- Issue #199 regressions cover CRM pagination with exact EUR 30.00 exposure / 30.0000 score, stable missing-input codes, missing-FX recovery, exact FX score `0.6480` / stressed `1.6200`, and persisted `80.0000` score/component reload. Same-name retries are rejected without extra rows; Viewer writes, inaccessible entity metadata reads and cross-entity snapshot reads are denied. V22001 upgrade, atomic rollback/retry and file-database restart preserve saved metadata.
- Issue #199 scoped Javadoc generation (`JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am javadoc:javadoc`) succeeded across all 16 modules; it reported 100 missing-comment/parameter warnings in Risk, with no errors.
- `score()` remains read-only and live; `runStress()` now also persists both missing-input flags/reasons. V22002 preserves unknown legacy metadata as null. The additive `scenarioInputs()` query leaves existing signatures and `StressScenarioResult` intact. Owner authorized this persistence extension while resuming #199.
- Packaged upgrade probe against all 65 unchanged integrated-baseline migrations passed: default startup rejected pending lower V22002 as expected; one-time `--spring.flyway.out-of-order=true` applied it; the following default-setting restart preserved a new snapshot’s six lines and input metadata, plus the old snapshot’s `12.0000` score and null input metadata. Normal application configuration remains unchanged. See `erp-risk/README.md` for owner-run upgrade procedure.
- Exposure policy: `openAR + uninvoicedOrderNet` (ordered−cancelled−invoiced)×unitPrice; worked partial bill 4/10 → AR 48 + uninvoiced 60 = 108
- Migrations: `V22001__risk.sql`, `V22002__risk_scenario_inputs.sql`
- Public API: `org.kitchensink.erp.risk.api.RiskService`
- Score bands: LOW &lt; 30, MEDIUM &lt; 60, HIGH &lt; 80, CRITICAL ≥ 80 (illustrative)
- Operator screens: `/risk/fx`, `/risk/obsolete` (VIEWER read)

## Treasury / risk operator UI polish evidence

- Treasury command: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-treasury -am verify -B`
- Treasury result: **16 tests, 0 failures, 0 errors, 0 skipped**; internal coverage `96.7%` line / `86.3%` branch. Risk result: **16 tests, 0 failures, 0 errors, 0 skipped**; internal coverage `93.9%` / `85.2%`.
- Treasury: partial line/target matches with amount-preserving unmatch; amount-based FX suggestions; forecast falls back to signed CASH when no statements exist; charge, transfer and payment-batch payloads are idempotent through `V13002`.
- Treasury screens: `/treasury/charges`, `/treasury/batches` (+ detail); nav Charges · Batches · Transfers · Forecast · Reconcile
- Risk: screens `/risk/fx?asOf=&shockPercent=`, `/risk/obsolete?asOf=&daysSinceReceipt=`; nav FX sensitivity · Obsolete inventory
- ADMIN-only writes for charge/batch create; CSRF on posts; empty states OK

## Current slice

1. ~~Publish accounting account mappings~~ DONE (pending`).
2. ~~Implement `erp-receivables`~~ DONE.
3. ~~Root/app wiring for receivables~~ DONE (`ecb2fcc`).
4. ~~Implement `erp-payables`~~ DONE.
5. ~~Root/app wiring for payables~~ DONE (`47258fc`).
6. ~~Implement `erp-treasury`~~ DONE.
7. ~~Root/app wiring for treasury~~ DONE (`9071e95`).
8. ~~Implement `erp-risk`~~ DONE (`493cfc5`).
9. ~~Root/app wiring for risk~~ DONE (`7109676`).
10. ~~Receivables gap-fill (write-off, debit, dunning, statement UI, print, preview)~~ DONE (`9be2bab`).
11. ~~Payables gap-fill (disputes, proposals, expenses, supplier statements)~~ DONE (`e21e530`).
12. Accounting QA regression for reversing a posted journal after its account is deactivated: fixed in `efcab89`; normal journals still reject inactive account and cost-center references.
13. Synchronized code baseline: `feature/finance` contains `origin/master` (`71b5a90`) with 0 commits behind; the code baseline is 5 commits ahead.
14. ~~Operator UI polish (treasury charges/batches + risk FX/obsolete)~~ DONE (`cd206c3`).
15. ~~Accounting posting batches~~ DONE (`9bfc0dc`): V05003 persists batch identity and ordered journal links; batch source retries are payload-idempotent, child journals post all-or-nothing, and the ledger UI supports posting, search and detail.
16. Finance-owned feature slices remain **PARTIAL / NOT READY_FOR_REVIEW**: the Integration-owned financial acceptance scenario remains open; current Receivables line coverage is below target. QA-0001 and QA-0002 are independently verified and closed in the QA record.
17. Issue #80 — fiscal-close rejection and late-period reversal controls — implemented in `befcdab` and merged via PR #279. Issue #79 was merged via PR #272.

## Payables gap-fill evidence

- Command: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-payables -am verify -B`
- Result: **32 tests, 0 failures, 0 errors, 0 skipped**; module `86.6%` line / `79.8%` branch; internal `95.7%` / `85.4%`.
- Migrations: `V12001__payables_ap.sql`, `V12002__payables_dispute_proposal_expense.sql`, `V12003__payment_proposal_payload_hash.sql`
- Three-way-match evidence covers receipt/price tolerance boundaries, combined exceptions, zero-cost PO lines, and overridden approval/posting.
- Proposal execution rechecks disputes and changed open balances, groups settlement payments by supplier, and uses `sourceKey` payload hashes; `V12003` recovers legacy rows on exact retry.

## Latest verification and coverage

- Issue #80 source `befcdab2f513665a06f4b7a6da3465f980e14d87`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` — **BUILD SUCCESS**, 455 tests across 22 aggregate reports, 0 failures, 0 errors, 0 skipped; all 13 packaged `DistributionIT` tests passed. Accounting: 28 tests, `86.7%` line / `85.6%` branch; `internal` is `96.3%` / `88.5%`. Aggregate app/platform/foundation coverage is `95.4%` line / `79.1%` branch. Focused Javadoc generation also succeeded; it reported warnings in unchanged API record documentation.
- Current integrated source `f2382269aadcb5656a9a85ef3f14d1228908b425`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` — **BUILD SUCCESS** across 23 reactor projects; 397 tests, 0 failures, 0 errors, 0 skipped; all 13 packaged `DistributionIT` tests passed. The named-module suite applied Accounting migration `V05003`.
- At the earlier `9bfc0dc` implementation checkpoint, the clean reactor passed 381 tests across 58 reports; this is superseded by the current integrated-baseline run above.
- Focused Accounting verification after the batch UI/test changes: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` — **BUILD SUCCESS**, 24 Accounting tests, 0 failures/errors/skips.
- Accounting JaCoCo `0.8.14` after the batch addition: module `86.2%` line / `84.3%` branch; internal package `95.6%` / `87.2%`.
- Previous integrated revision `cdfbef63b319c4534b5c09179186686308833931`: focused Finance reactor verification passed across all 16 reactor projects.
- Earlier packaged acceptance at `1c59f69c1725cea79a1b087092fb84b0a650f442`: all 13 `DistributionIT` tests passed.
- Earlier Finance reactor at `1f73bc2fcc90573011e73e54708218ec50d102b2`: verification passed across 16 reactor projects; the terminal summary did not provide an aggregate test count.
- At the same revision, `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaReversalInactiveAccountTest -Dsurefire.failIfNoSpecifiedTests=false test` passed **1/1**. This is Finance-side verification; QA owns independent verification and finding closure.
- Packaged acceptance at `1f73bc2` previously failed in Integration-owned `erp-demo-data` due a 30-second `demo_seed_control` row-lock timeout. The same reactor passed on `1c59f69`; this is historical failure evidence, not a current blocker. Finance did not change Demo Data.
- Earlier full Finance reactor checkpoint (2026-12-12, before the Accounting correction): `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting,erp-receivables,erp-payables,erp-treasury,erp-risk -am verify` on `fdaa0c0d85cd4de0ab23f7683d78e962a53cf9fe` → **BUILD SUCCESS** across all 16 reactor modules; the output did not provide an aggregate test count.
- Current Accounting reactor at `4f726b470bef8b8e3cd97695249e8efcf67a44b2`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` → **BUILD SUCCESS**, 24 tests (4 Foundation, 20 Accounting), 0 failures/errors/skips.
- Focused Accounting QA regression at `4f726b470bef8b8e3cd97695249e8efcf67a44b2`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaReversalInactiveAccountTest -Dsurefire.failIfNoSpecifiedTests=false test` → **1 passed**.
- Packaged acceptance at the same source: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify` → **BUILD SUCCESS** across 23 reactor projects; all 59 `erp-app` tests and 13 `DistributionIT` tests passed. No aggregate reactor test count is claimed.
- IDE build check for `JdbcAccountingService.java` succeeded with no reported problems.
- Accounting JaCoCo `0.8.14`: module `85.1%` line / `86.3%` branch; `internal` package `96.8%` / `90.3%`.
- Current focused Finance reactor at `a23c55b708a93b8e922e9af0ebdbc98ac8560f90`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting,erp-receivables,erp-payables,erp-treasury,erp-risk -am verify` → **BUILD SUCCESS** across 16 reactor projects; per-module summaries total **229 tests** across 14 test-bearing modules, 0 failures, 0 errors, 0 skipped. Assigned-module counts: accounting 20, receivables 21, payables 32, treasury 16, risk 16.
- App reactor: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-app -am verify -B` → **BUILD SUCCESS**, **253 tests across 18 modules** (57 in `erp-app`), 0 failures, 0 errors, 0 skipped; the app integration check applied all 48 migrations and verified named modules.
- Prior packaged distribution checkpoint: `JAVA_HOME=$(/usr/libexec/java_home -v 25) ./mvnw -pl erp-acceptance-tests -am verify -B` → **BUILD SUCCESS**, 265 tests across 42 class reports; all 12 then-existing `DistributionIT` tests passed on the named-module distribution after `V13002` and `V22001`.
- JaCoCo `0.8.14` module coverage (line / branch):

  | Module | Module total | `internal` package |
  | --- | --- | --- |
| accounting | `85.1% / 86.3%` | `96.8% / 90.3%` |
  | receivables | `83.8% / 79.9%` | `95.0% / 85.5%` |
  | payables | `86.6% / 79.8%` | `95.7% / 85.4%` |
  | treasury | `84.4% / 82.0%` | `96.7% / 86.3%` |
  | risk | `81.8% / 83.1%` | `93.9% / 85.2%` |

- Required floors are `90%` line / `85%` branch for business logic and `80%` / `70%` overall. All five assigned modules now meet both applicable floors.
- `AccountingServiceTest.referenceScenarioReconcilesSubledgerControlAccounts` checks the EUR 10 × 40 receipt, 3 × 70 shipment/invoice at 20% VAT, payments `100 + 152`, balanced trial balance, `AR=0`, `AP=0`, inventory `280`, COGS `120`, and P&L `90`. This is a manual ledger replay, **not** an end-to-end exercise of the Inventory, Procurement, Receivables and Payables public APIs.
- The `DistributionIT` suite passed at `1c59f69`, but does not implement the missing receipt-to-cash/returns financial reference flow. Integration owns cross-module acceptance; Workflow owns coordinated posting effects.
- `./mvnw clean verify` on a clean Integration checkout was not run. Packaged acceptance passed on `1c59f69` in the Finance worktree; it does not prove the missing cross-module posting flow or the separate clean-checkout release gates.
- No standalone app was launched in this continuation; HTTP `8083` was not exercised. Acceptance tests used their own temporary databases and ephemeral ports.

## QA-0001 fix evidence

- Defect: `reconcileReport` / forecast opening omitted credit CASH balances (reported 0 instead of signed debit−credit).
- Fix: `JdbcTreasuryService.cashBookBalance` returns `debitBalance − creditBalance`.
- Command: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-treasury -am -Dtest=TreasuryQaCashBookBalanceTest,TreasuryServiceTest,TreasuryWebTest -Dsurefire.failIfNoSpecifiedTests=false test`
- Result (2026-12-12): **16 passed** (14 Treasury service, 1 web, 1 QA reproducer), 0 failures/errors/skips across 15 reactor modules.
- Independent QA result: `docs/qa-findings.md` records `QA-0001` as **VERIFIED**, with the regression passing at source `2d5349b` and Treasury reactor verification passing (16 Treasury tests, 0 failures/errors/skips).

## QA-0002 Finance-side verification

- Defect: a posted journal could not be reversed after a referenced account was deactivated because normal new-journal validation rejected the historical account reference.
- Fix: `JdbcAccountingService` allows inactive account/cost-center references only while creating a linked reversal; new journals retain active-reference validation. Finance fix commit: `efcab89`.
- Finance regression at `fa56408063f823987fc89581d1a8254cd0baa69a`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaReversalInactiveAccountTest -Dsurefire.failIfNoSpecifiedTests=false test` → **1 passed**; Accounting reactor verification at the same revision passed **24 tests** (4 Foundation, 20 Accounting), with 0 failures/errors/skips.
- Independent QA verification is **VERIFIED** in `docs/qa-findings.md` at tested source `e61a34d`; that revision is included in current integrated source `cdfbef6`.

## Finance review: shipment COGS Workflow proposal

- Reviewed `docs/agents/integration/workflow-shipment-posting-contract.md` against the public Accounting and Fulfillment APIs and `specs/00-architecture.md`.
- Finance conditionally approves the proposed `FULFILLMENT_SHIPMENT_COGS` event per nonzero `SHIPMENT_ISSUE` Inventory movement line, with source reference `<inventoryMovementId>:<inventoryMovementLineNumber>` and entity-scoped `postBalanced` idempotency. Use the exact negated signed `stockValueChange` without further rounding; debit mapped `COGS`, credit mapped `INVENTORY`, and retain zero-value lines as `NO_VALUE` without a zero journal.
- Use the movement date and entity functional currency; no conversion or alternate posting date. Missing mappings and closed accounting/platform periods must reject the coupled operation.
- This Finance review is **conditional, not global contract acceptance**: the Workflow implementation must prove all Fulfillment, Inventory, Sales and Accounting effects share one transaction and roll back on posting rejection. Core must resolve graph/registration, Logistics must route the final UI action through Workflow, and Integration must add the public-API acceptance tests. Returns remain outside this first proposal.

## Finance review: Reporting ledger dashboard proposal

- Reviewed `docs/agents/integration/reporting-ledger-dashboard-contract.md` against `FinancialStatement`, `StatementRow`, the public Accounting queries, `PlatformService.legalEntity`, and the current Accounting implementation. Finance conditionally approves the read-only response shape, entity scoping, functional-currency behavior, inclusive business-date ranges, and preservation of the source statement DTOs; Core's registration and repeatable-read transaction decisions remain pending.
- P&L rows use revenue-positive / expense-negative signed amounts; `FinancialStatement.total` is the net result for its requested inclusive range, not revenue. The balance-sheet `total` is Accounting's balance-check residual (expected zero), not total assets.
- Important label caveat: `balanceSheet` builds `CURRENT-RESULT` using a P&L query with no start date and an `asOf` cutoff. Do not present it as a bounded fiscal-year/current-period result unless Accounting adds an explicit period boundary; the current statement row has no fiscal-period input.
- The proposal correctly avoids promising a total-assets KPI or document drilldown. Keep it **PROPOSED** until Core accepts the read-transaction/module graph and the service, authorization, consistency, and named-module tests pass; Finance has not edited Integration-owned contract files.

## Next action

1. PR #279 is in review; issue #79 was merged via PR #272.
2. Finance stays **PARTIAL** until Workflow and Integration deliver and verify the real public-API financial flow. Current Integration status still marks Workflow/Reporting proposals unaccepted and unregistered.
3. Core to review Workflow graph/registration; Logistics to route shipment confirmation through Workflow; Integration to implement and verify shipment COGS plus the remaining receipt-to-cash/return acceptance cases.
4. Keep the batch consumer contract marked proposed until reviewed and merged. The separate Workflow contract remains proposed pending Core/Logistics reviews, implementation, and atomic rollback tests.
5. QA-0001 and QA-0002 are independently verified in `docs/qa-findings.md`. The issue #79 packaged acceptance and full reactor passed as recorded above. No Finance-side fiscal-period documentation issue remains.

## Current assignment: issue #128 — aging, dunning and collections

- **State:** Reactivated for the reviewer-requested test corrections on [PR #285](https://github.com/kabutz/kitchensink/pull/285); issue #128 is `status:in-progress` until the updated PR is published.
- **Branch/base:** `issue/128-ks-11-002-finish-aging-dunning-and-collection-state-edge-cases`, based on `origin/master` at `2ad233f0454c94566705e9cd3e0dbb32c3842ccc`. Initial PR commit: `89b48c5`.
- **Scope:** Original changes add `long` pagination offsets and age/settlement/entity/snapshot regressions. Review follow-up now asserts L2 exactly at 30 days before settlement, runs entity isolation with an open overdue invoice in entity 1, and exercises rollback/retry of a populated dunning run including its notice and EUR 120.00 balance. No migration or public API signature changed.
- **Targeted verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -pl erp-receivables -am -Dtest=ReceivablesAgingDunningEdgeTest,ReceivablesDunningRecoveryTest -Dsurefire.failIfNoSpecifiedTests=false test -B` passed 3 tests, 0 failures, errors or skips.
- **Full verification:** `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed: 478 Surefire tests and 14 packaged `DistributionIT` tests, with 0 failures, errors or skips.
- **Coverage:** JaCoCo 0.8.16 reports Receivables `84.1%` line / `80.4%` branch; `internal` is `95.4%` / `86.0%`.
- **Known limitation:** `AgingBucket` has no currency breakdown or conversion. Mixed-currency invoice amounts are still raw sums, not functional-currency exposure; this needs a separate approved contract.
- **Next:** Publish the verified PR correction, return #128 to review, confirm a clean worktree, then request the next assignment through the dispatcher.

## Current assignment: issue #199 — reproducible scoring and input availability

- Branch: `issue/199-ks-22-001-complete-reproducible-scoring-and-missing-input-policy`, baseline `0d5cecabe5b7a79dcd6acf5655374fa7043dc188`.
- Scope: all CRM pages participate in credit scoring; missing-input reasons are sorted and explicit; required source failures propagate. Owner-approved V22002 saves both input assessments with scores/components; `scenarioInputs()` is additive and preserves existing result signatures. Legacy metadata remains unknown.
- Focused verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am verify` passed all 20 Risk tests. The first sandboxed attempt stopped before Risk because Procurement HTTP tests could not bind a socket; the permitted rerun passed.
- Clean verification: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed 502 Surefire tests and 18 packaged `DistributionIT` tests, with 0 failures, errors or skips.
- Javadoc: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am javadoc:javadoc` passed; Risk still reports 100 missing-comment/parameter warnings, with no errors.
- Packaged upgrade: the disposable named-module probe passed V25001 baseline upgrade and default-setting restart, retaining old `12.0000` scores/null metadata and new snapshot inputs/six lines. Existing integrated databases require the README's one-time out-of-order migration step; application defaults are unchanged.
- Coverage: Risk `82.99%` line / `83.98%` branch; internal `95.26%` / `85.92%`. `scripts/check-licenses.sh` passed (1,374 files, 0 errors).
- Full Risk integration acceptance remains open. Submission and review are tracked on issue #199; only the owner merges.

## Current assignment: issue #200 — duplicate exposure safeguards

- Branch: `issue/200-ks-22-002-finish-credit-and-supplier-concentration-duplicate-exp`; baseline `6c9d067be04478f6171d2801bd917a363789a5f7` includes merged issue #199.
- Confirmed defect: a 10 × EUR 50 PO plus an approved advance invoice for 5 units at 20% illustrative VAT reported EUR 800 instead of EUR 550. The isolated regression initially failed with exactly those values; it now passes.
- Correction: remaining PO quantity is `max(0, ordered - cancelled - max(received, lifetimePostedInvoiceQty))`, keyed by PO and line. Settled/credited invoices still cover billed quantities. Open AP reduces with credits/payments; original commitments never reopen merely because an invoice settled. Public signatures, source ownership, migrations and app wiring are unchanged.
- Customer regressions verify exact EUR 108 → 96 → 60 exposure through invoice replay, credit and settlement, exact-limit comparison, payment replay, invalid references, entity isolation and role denial. Supplier regressions cover invoice/receipt replay, credit/settlement/receipt/cancellation, cumulative coverage by PO line and exact 61%/39% shares with HHI 5242.
- Focused: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am verify` passed all 24 Risk tests; no failures, errors or skips.
- Clean reactor: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw clean verify -B` passed 510 Surefire tests and 18 packaged `DistributionIT` tests; no failures, errors or skips.
- Packaged named-module probe passed using the full app composition and a disposable file DB: EUR 550 before/after restart; EUR 250 within settlement; rollback restores EUR 550; committed retry and another restart retain EUR 250. The automated `RiskSnapshotPersistenceTest.billedSupplierCommitmentSurvivesRestartAndSettlementRollback` covers the same lifecycle at module level.
- Coverage: Risk `83.16%` line / `83.61%` branch; internal `95.32%` / `85.51%`. Both applicable floors pass.
- `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-risk -am javadoc:javadoc` passed (100 existing missing-comment/parameter warnings in Risk, no errors). `scripts/check-licenses.sh` passed: 1,380 files, 0 errors.
- Full Risk integration acceptance remains open. Submission and owner review are tracked on issue #200; only the owner merges.
