# QA Findings

AI-generated QA record maintained by Junie Lite.

As of 2026-12-11, one confirmed Treasury defect is OPEN as `QA-0001`. The
reproduction was added against source baseline
`cfb790c5c021e6d06169b5b7dafe52e522794b13` and committed separately as
`1b70af4`. Existing Accounting, Inventory and Fulfillment improvements remain
passing; the earlier Java 25 clean-reactor and Acceptance results are recorded
in `qa-progress.md`. The Treasury branch now contains an intentionally failing
regression and is not a green release candidate. QA made no business-logic,
schema, API, POM or coverage-gate changes.

## QA-0001 — Treasury reconciliation omits credit cash balances

- Severity: High — financial reconciliation can conceal a credit balance.
- Confidence: Confirmed.
- Module/owner: Treasury / Treasury module owner.
- Status: OPEN.
- Base commit: `cfb790c5c021e6d06169b5b7dafe52e522794b13`.
- Spec/rule: `specs/13-treasury.md`, Business invariants and mandatory tests —
  “reconcile ledger to statement”; the public contract is
  `TreasuryService.reconcileReport`.
- Relevant source: `JdbcTreasuryService.reconcileReport` at lines 725–731 and
  `cashBookBalance` at lines 996–1003; the latter reads only
  `TrialBalanceRow.debitBalance`.
- Expected: for mapped CASH with debit 0.00 and credit 50.00, the signed book
  balance is −50.00 (debits less credits). With statement closing 50.00, the
  report should show a 100.00 difference.
- Actual: `reconcileReport` returns book balance 0 instead of −50.00. The
  independent trial-balance setup and statement-balance assertion pass before
  the regression fails at the book-balance assertion.
- Reproduction: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
  erp-treasury -am -Dtest=TreasuryQaCashBookBalanceTest
  -Dsurefire.failIfNoSpecifiedTests=false test`.
- Evidence/test: `TreasuryQaCashBookBalanceTest.reconciliationReportsCashOverdraftAsNegativeBookBalance`;
  targeted run produced 1 failure, 0 errors and 0 skips for the expected
  mismatch. Existing `TreasuryServiceTest` passed 5 tests.
- Business impact: an overdraft or other credit cash balance is omitted from
  the ledger side of the bank reconciliation, so the reported financial
  position and reconciliation difference are inaccurate.
- Fix/verification SHA: pending Treasury owner fix; independent QA verification
  has not yet been performed.