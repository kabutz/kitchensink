# Integration handoff

AI-generated educational example. Not production software.

## Checkpoint and verification

- Worktree/branch: `/Users/heinz/git/kitchensink-integration` / `feature/integration`.
- Base reviewed: `ec6d06a4e8547845209d4153590f45d58c0d1314` (`ec6d06a`); the branch was two commits ahead of `origin/feature/integration` (`e2e61e2`) before this task's changes.
- New Integration-owned deliverables: `docs/acceptance-matrix.md`, `docs/reconciliation-guide.md`, `docs/agents/integration/status.md`, and this handoff.
- Java 25 packaged verification passed: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify`; 13 `DistributionIT` tests, 0 failures/errors/skips. This is not root `clean verify` or cross-module financial acceptance.

## Contracts and dependencies

- No Workflow, Reporting, or Demo Data module/API is registered. Before consumers are implemented, publish and review fully qualified contract names/signatures, DTO precision/units/currency, entity scope, stable retry/source IDs, error/state semantics, and transaction ownership. Keep proposals marked **PROPOSED** until accepted and merged.
- First proposed implementation slice: spec-00 EUR/FIFO quote-to-cash reference case (`E2E-01`), with public source reads/commands from Sales, Fulfillment, Inventory, Receivables, Accounting, Treasury and Platform. The exact public entry points and atomic transaction boundary still require source/API inspection and owner acceptance; this note intentionally does not invent method signatures.
- Purchase-to-pay (`E2E-02`) follows after Procurement, Inventory, Payables, Accounting and Treasury receipt/invoice/payment source IDs and rollback boundaries are accepted. Manufacturing, Service, Projects, Workforce, Assets, Subscriptions and Storefront journeys follow their owning API proposals. Local previews/drafts stay clearly non-posting until an accepted orchestration flow exists.
- `docs/module-dependencies.md` omits `erp-projects`, `erp-workforce`, and `erp-assets`, although the root reactor, app POM and app descriptor currently include them. **Core action requested:** reconcile the canonical graph and startup boundary proof; Integration will not edit Core-owned files.
- `docs/agents/operations/status.md` reports a Flyway head above Projects/Workforce/Assets migrations and marks previous-revision upgrade order unverified. **Core/Operations/Integration action requested:** agree deterministic discovery and verify fresh plus previous-integrated DB paths without `outOfOrder`, repair, baseline, or migration rewrite.
- `.github/copilot-instructions.md` points to missing `specs/agents/00-shared-contract.md`. **Owner/Core action requested:** identify the intended committed instruction file or correct the pointer.

## Integration queue

1. Confirm baseline/registered source changes and reviewed module owner commits; do not infer acceptance from a different branch's status report.
2. Foundation/platform/catalog/pricing/accounting/inventory; then procurement/quotations/sales; then fulfillment, receivables/payables, manufacturing/service/quality, operations, subscriptions/storefront, and treasury/risk as their DAG and contracts permit.
3. Implement and verify Workflow orchestration, then Reporting reads/KPI/export semantics and Demo Data profiles; add acceptance journeys only against accepted public contracts.
4. Perform fresh and upgrade migration checks, full clean verify, coverage/doclint, distribution launch/restart and release manifest. No publish, tag, or push without owner authorization.

## QA coordination

- The current matrix is in `docs/acceptance-matrix.md`; QA’s `docs/qa-progress.md` is independent evidence, not a substitute for re-running changed-source acceptance.
- The QA note says storefront checkout is absent, but the inspected `DistributionIT` has `storefrontCheckoutPersistsWithoutPostingOrReserving`; the matrix records its limited pending-workflow behavior as partial and still calls out missing payment/return/refund acceptance.
- QA reports `QA-0001` as fixed and verified at its recorded source revision. Reconfirm that fix and its regression test against the exact integrated source before release; no separate merge/reproduction was attempted here.

## Migration and release status

- Reserved Integration migration ranges: Workflow `V23001`–`V23999`, Reporting `V24001`–`V24999`, Demo Data `V25001`–`V25999`, each namespaced under its own module path. No migration exists for these modules at this checkpoint.
- No owner module commit was merged or cherry-picked during this task, and no external branch sync was attempted. The pre-existing local history includes the UI merge commit `ec6d06a`; it was preserved. No changes were made to root POM, app composition, global implementation status, QA files, or another owner's source.
- Current scope is PARTIAL / NOT READY_FOR_REVIEW; see `status.md` for evidence, blockers and next action.
