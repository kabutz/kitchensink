<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# QA Findings

AI-generated QA record maintained by Junie Lite.

As of 2026-12-14, Treasury finding `QA-0001` and Accounting finding `QA-0002`
are VERIFIED; Workforce finding `QA-0003` remains OPEN and Platform finding
`QA-0004` is DISPUTED. The Treasury regression was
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

The original `QA-0004` reproduction ran in the packaged acceptance suite
against source `570aa58594d96fae84fe41213b2bc33c3bcbe3ed` and was initially
classified OPEN. Review of `PL-022`, `PL-033`,
`DatabaseTest.viewerMembershipControlsEntityScope` and the corrected scenario
in `#302`/`#303` reclassified it as DISPUTED; details and current verification
appear below.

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

## QA-0003 — Concurrent payroll preview replay is rejected

- Severity: Medium — one otherwise valid caller receives a failed command response during concurrent duplicate submission; the payroll remains a draft simulation and no journal/payment is produced.
- Confidence: Confirmed.
- Module/owner: Workforce / Workforce module owner.
- Status: FIXED on `feature/workforce-payroll-idempotency`, pending independent QA verification and owner integration (history: OPEN, 2026-12-12; owner fix tested, 2026-12-13).
- Base commit: `b02e155a558e03b9f4ad651ef953cffc0f4c0db8`.
- Spec/rule: `specs/18-workforce.md`, payroll preview/idempotency invariants; `WorkforceService.generatePayrollPreview` documents a “stable period replay key”; `specs/00-architecture.md` § Common contracts requires idempotent repeated commands and concurrent request tests. `erp-workforce/README.md` WF-007 requires one active payroll preview per entity/period.
- Relevant source: `JdbcWorkforceService.generatePayrollPreview` checks `idempotency_key` before acquiring the payroll-period row lock. If another same-key request creates the run while the caller waits, `lockPayrollPeriod` returns its active run ID and the caller throws `IllegalStateException` instead of rechecking the key and returning the existing run.
- Expected: two concurrent commands with identical entity, period and key both return the same persisted `WorkforcePayrollRun`; exactly one draft run and its lines/history remain.
- Actual: the new test ran 8 concurrent same-key pairs. In two separate executions, 4/8 and 2/8 competing calls were rejected with `IllegalStateException: A payroll preview already locks this entity pay period.` Each period retained exactly one run with one payroll line and one history/audit effect; no duplicate payroll was created.
- Reproduction: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-workforce -am -Dtest=WorkforceQaConcurrentPayrollIdempotencyTest -Dsurefire.failIfNoSpecifiedTests=false test`.
- Evidence/test: `WorkforceQaConcurrentPayrollIdempotencyTest.concurrentRequestsWithSameKeyReturnTheSamePayrollRun`, test-only commit `5b6b87f`. Two targeted runs each executed 1 test with 1 assertion failure, 0 errors and 0 skips; the assertion reports the rejected same-key calls and their lock exception. Fixtures and requests were valid; failures occurred after one preview was created, not during setup. Existing `WorkforceServiceTest` passed 20/20 in `erp-workforce -am verify` with 0 failures, errors or skips. The full root `verify` passed before adding this deliberate reproduction.
- Business impact: an administrator submitting an equivalent payroll preview concurrently can see an error from one request despite a valid preview being created by the other. The simulation does not post payroll, initiate payment or create a journal, so the reproduced impact is limited to command reliability; duplicate financial effects were not observed.
- Fix/verification: `feature/workforce-payroll-idempotency` moves the payroll-period lock before the idempotency lookup. The targeted concurrent regression and all 22 `WorkforceServiceTest` tests passed; root `clean verify` passed 423 Surefire and 13 packaged Failsafe tests, with zero failures, errors, or skips. Independent QA rerun and owner integration remain pending; see `docs/implementation-status.md` for exact commands.

## QA-0004 — New legal entities automatically grant Viewer access

- Severity: Unconfirmed (initial assessment: High; the potential impact depends on a disputed interpretation of viewer access).
- Confidence: DISPUTED — the original behavior was reproduced, but `PL-022` requires this membership for the original local viewer.
- Module/owner: Platform / Core and commercial module owner.
- Status: DISPUTED (history: OPEN → DISPUTED, 2026-12-14; see `#302` and `#303`).
- Base commit: `570aa58594d96fae84fe41213b2bc33c3bcbe3ed`.
- Spec/rule: The original report interpreted `specs/01-platform.md` actor/entity
  scope and `PlatformService` documentation as requiring default-entity-only
  access. `PL-022` (`docs/business-rules.md`) states that new and existing
  entities initially grant the local viewer access, which an administrator may
  revoke or restore except for the default entity. `PL-033` limits additional
  viewer personas to default-entity access; it does not change the original
  local viewer's `PL-022` membership. `DatabaseTest.viewerMembershipControlsEntityScope`
  asserts the original viewer can read a notification in a new entity before
  revocation, then verifies revocation and restoration.
- Relevant source: `JdbcPlatformService.createLegalEntity` creates the entity,
  then inserts a viewer membership for every created entity:
  `INSERT INTO persona_entity_membership (persona_id, entity_id) SELECT 'viewer', id FROM legal_entity WHERE code = ?`.
- Original expectation (now disputed): creating entity 2 would leave the
  original local Viewer unable to select or read it until an administrator
  grants access. This conflicts with `PL-022`.
- Actual at the original finding baseline: entity creation automatically
  inserted the original Viewer membership, so `entity/select` succeeded for
  entity 2 and the workspace exposed its name and entity-owned data. This
  behavior is consistent with `PL-022`; the corrected scenario explicitly
  revokes membership before asserting denied access.
- Original reproduction (pre-correction test-only commit `35cc305`):
  `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl
  erp-acceptance-tests -am
  -Dit.test=DistributionIT#platformEntityIsolationPersistsAcrossRetryAndRestart
  verify`.
- Evidence/test: The original `DistributionIT.platformEntityIsolationPersistsAcrossRetryAndRestart`
  on test-only commit `35cc305` ran 1 test and failed at the denied-selection
  assertion because entity 2 remained selected and visible to the original
  Viewer. This was the expected effect of `PL-022`, not a setup or CSRF failure.
  Issue `#302` revised the scenario to revoke that membership explicitly; PR
  `#303` merged the corrected reproduction with fix commit
  `b12b270a979202aaf5b67a7a69959d8d69db8812`. Independent verification at
  tested source revision `6c9d067be04478f6171d2801bd917a363789a5f7` ran the
  targeted command above: all 24 reactor projects succeeded and the packaged
  `DistributionIT` executed 1 test with 0 failures, errors or skips.
- Business impact (initial report, not established): the report inferred that
  the initial membership exposed data without an administrator grant. Access
  for the original Viewer is required by `PL-022`; additional viewers and a
  Viewer whose membership is revoked remain subject to entity isolation.
- Original suggested correction (withdrawn): stop automatically granting the
  original Viewer access to new entities. No application change is warranted
  under the current `PL-022` rule; `#302`/`#303` instead verify isolation after
  explicit revocation.
- Fix/verification SHA: no production fix was required for this disputed
  finding. The corrected test is in `b12b270a979202aaf5b67a7a69959d8d69db8812`,
  independently verified at `6c9d067be04478f6171d2801bd917a363789a5f7`.