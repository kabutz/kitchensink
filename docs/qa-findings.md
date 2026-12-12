# QA Findings

AI-generated QA record maintained by Junie Lite.

As of 2026-12-12, Treasury finding `QA-0001` is VERIFIED. The regression was
added against source baseline
`cfb790c5c021e6d06169b5b7dafe52e522794b13` in test commit `1b70af4`; Treasury
fixed it in `e7e49503fb8ec7b38ae6a941d893989da7f09125`, independently verified
against source revision `2d5349b1458bb19999437ee6910712109b8a9ba7`. The targeted
regression and Treasury reactor verification now pass. Existing Accounting,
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