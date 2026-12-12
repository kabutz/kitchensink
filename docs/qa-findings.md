# QA Findings

AI-generated QA record maintained by Junie Lite.

As of 2026-12-12, Treasury finding `QA-0001` and Accounting finding `QA-0002`
are VERIFIED. The Treasury regression was
added against source baseline
`cfb790c5c021e6d06169b5b7dafe52e522794b13` in test commit `1b70af4`; Treasury
fixed it in `e7e49503fb8ec7b38ae6a941d893989da7f09125`, independently verified
against source revision `2d5349b1458bb19999437ee6910712109b8a9ba7`. The targeted
Accounting regression for `QA-0002` and its focused reactor verification pass
against Finance fix `efcab894f217bad39ddce577cf30a2545729f506` at tested source
revision `e61a34dfb7c98ec43986397cac3313c0c63e1b5d`. Existing Accounting,
Inventory and Fulfillment improvements remain passing; earlier Java 25
clean-reactor and Acceptance results are recorded in `qa-progress.md`. QA made
no business-logic, schema, API, POM or coverage-gate changes.

## QA-0001 — Treasury reconciliation omits credit cash balances

- Severity: High — financial reconciliation can conceal a credit balance.
- Confidence: Confirmed.
- Module/owner: Treasury / Treasury module owner.
- Status: VERIFIED (history: OPEN → FIXED_PENDING_VERIFICATION → VERIFIED,
  2026-12-12).
- Base commit: `cfb790c5c021e6d06169b5b7dafe52e522794b13`.
- Spec/rule: `specs/13-treasury.md`, Business invariants and mandatory tests —
  “reconcile ledger to statement”; the public contract is
  `TreasuryService.reconcileReport`.
- Relevant source: at the finding baseline, `JdbcTreasuryService.cashBookBalance`
  read only `TrialBalanceRow.debitBalance` (then lines 996–1003). The fix at
  `e7e4950` calculates debit minus credit in the current method (lines
  1218–1224).
- Expected: for mapped CASH with debit 0.00 and credit 50.00, the signed book
  balance is −50.00 (debits less credits). With statement closing 50.00, the
  report should show a 100.00 difference.
- Actual at the finding baseline: `reconcileReport` returned book balance 0
  instead of −50.00. The independent trial-balance setup and statement-balance
  assertion passed before the regression failed at the book-balance assertion.
  After the fix, the same regression passes.
- Reproduction: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
  erp-treasury -am -Dtest=TreasuryQaCashBookBalanceTest
  -Dsurefire.failIfNoSpecifiedTests=false test`.
- Evidence/test: `TreasuryQaCashBookBalanceTest.reconciliationReportsCashOverdraftAsNegativeBookBalance`.
  At baseline it failed for the expected mismatch (1 failure, 0 errors/skips);
  against tested revision `2d5349b1458bb19999437ee6910712109b8a9ba7`, the targeted
  run passed 1/1 and `./mvnw -B -pl erp-treasury -am verify` passed all 16
  Treasury tests with 0 failures, errors or skips.
- Original business impact: before the fix, an overdraft or other credit cash
  balance was omitted from the ledger side of the bank reconciliation, making
  the reported financial position and reconciliation difference inaccurate.
  The verified fix resolves this impact for the regression scenario.
- Fix/verification SHA: fix `e7e49503fb8ec7b38ae6a941d893989da7f09125`;
  independently verified at tested source revision
  `2d5349b1458bb19999437ee6910712109b8a9ba7`.

## QA-0002 — Accounting reversal is blocked after account deactivation

- Severity: High — a posted ledger entry can remain uncorrectable through the reversal contract.
- Confidence: Confirmed.
- Module/owner: Accounting / Finance module owner (`feature/finance`).
- Status: VERIFIED (history: OPEN → FIXED_PENDING_VERIFICATION → VERIFIED, 2026-12-12).
- Base commit: `e2e61e2c767c3eff38a5ba16db882eb73a5b423c` (Accounting application source snapshot).
- Spec/rule: `specs/05-accounting.md`, Business invariants and mandatory tests — immutable posted journals and reversal links. `AccountingService.reverseJournal` promises exact opposite lines, and `erp-accounting/README.md` § Journal rules says reversal writes exact opposite lines as a new posted journal linked to the original.
- Relevant source: at the finding baseline, `JdbcAccountingService.reverseJournal` copied original account IDs into the reversed lines and called `createJournal`; `validateLines` rejected an inactive account with `Inactive accounts cannot be used for new journals.` Fix `efcab89` makes `createJournal` allow inactive account/cost-center references only when creating a reversal; new ordinary journals remain subject to the active-reference checks.
- Expected: reversing an otherwise valid posted journal should create and post its exact opposite entry and link it to the original even after a referenced account is deactivated; the account's signed ledger balance should return to zero.
- Actual at the finding baseline: after posting EUR 42.00 through an active asset account and deactivating it, `reverseJournal` threw `IllegalArgumentException: Inactive accounts cannot be used for new journals.` The test failed at `assertDoesNotThrow`; initial fiscal-period/account creation and posting succeeded. No reversal was created, so the existing posting remained on the ledger. Against the owner fix, the same test now passes and confirms reversal linkage, opposite lines, and zero debit/credit totals for the deactivated account.
- Reproduction: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am -Dtest=AccountingQaReversalInactiveAccountTest -Dsurefire.failIfNoSpecifiedTests=false test`.
- Evidence/test: `AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated`; test-only regression commit `00743fd`. Baseline execution: 1 test, 1 assertion failure, 0 errors and 0 skips; the expected assertion failure wraps the inactive-account rejection, not a setup failure. Independent verification at `e61a34dfb7c98ec43986397cac3313c0c63e1b5d`: the targeted command passed 1/1 and `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-accounting -am verify` passed 24 tests (4 Foundation, 20 Accounting), 0 failures, errors or skips.
- Business impact: before the fix, deactivating an account after posting could prevent an authorized accounting correction from reversing that entry through the public service, leaving the original amount and status in the ledger unless the account was reactivated or another workaround was used. The verified fix resolves this impact for the regression scenario.
- Fix/verification SHA: Finance fix `efcab894f217bad39ddce577cf30a2545729f506`; independently verified at tested source revision `e61a34dfb7c98ec43986397cac3313c0c63e1b5d`.