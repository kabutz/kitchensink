# Integration handoff

AI-generated educational example. Not production software.

## Checkpoint and verification

- Worktree/branch: `/Users/heinz/git/kitchensink-integration` / `feature/integration`.
- External branch baseline: `16f19cff33410bf5751f07e2e93a4c69862e85a8` (`16f19cf`) on `feature/integration`; Workflow proposal commit `d85bd0d` is preserved in its history.
- Integration-owned deliverables now include `docs/acceptance-matrix.md`, `docs/reconciliation-guide.md`, this status/handoff, and the proposed shipment-posting contract at `docs/agents/integration/workflow-shipment-posting-contract.md`.
- Java 25 packaged verification passed on `6b8f9d8`: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify`; 23 reactor projects, 59 app tests, and all 13 `DistributionIT` tests passed with 0 failures/errors/skips. Flyway applied 55 migrations through `V22001`. The subsequent `16f19cf` merge changed only `docs/agents/operations/status.md`; the build was not rerun after that documentation-only change. This is not root `clean verify`, prior-revision upgrade, or cross-module financial acceptance.

## Contracts and dependencies

- No Workflow, Reporting, or Demo Data production module/API is registered. A proposed public contract is now published for review; do not treat it as available to consumers until Core, Logistics, and Finance accept the signatures, amount/source semantics, entity scope, retry behavior, errors, and transaction ownership.
- First proposed Workflow implementation slice: shipment confirmation plus COGS posting through `ShipmentPostingWorkflowService.confirmShipmentAndPostCogs(Actor, long, long)`. Existing Fulfillment APIs issue stock and expose movement-line cost evidence; Accounting exposes idempotent balanced posting by stable source; Receivables continues to own invoice/revenue/VAT journals. The proposal requires one linked COGS/Inventory journal per nonzero Inventory movement line, a visible no-journal result for zero-value lines, and transaction rollback verification.
- **Core graph decision required:** the proposed first-slice edges (Foundation, Platform, Fulfillment, Accounting) are a subset of the full Workflow edges listed in `specs/00-architecture.md`; several listed modules are not registered in this checkout. Confirm whether phased registration is allowed or defer registration until the full edge set is available. Do not silently diverge from the canonical graph.
- The current Fulfillment controller exposes `POST /fulfillment/shipments/{id}/confirm` and calls Fulfillment directly, so the final UI action currently bypasses COGS posting. **Logistics action requested:** coordinate a route/link replacement that preserves the allowed dependency DAG; Fulfillment must not depend on Workflow. **Core action requested:** review and register the minimal Workflow slice and update the canonical graph/module-path proof. **Finance action requested:** approve the posting source granularity, mappings, and closed-period behavior.
- Purchase-to-pay (`E2E-02`) follows after Procurement, Inventory, Payables, Accounting and Treasury receipt/invoice/payment source IDs and rollback boundaries are accepted. Manufacturing, Service, Projects, Workforce, Assets, Subscriptions and Storefront journeys follow their owning API proposals. Local previews/drafts stay clearly non-posting until an accepted orchestration flow exists.
- `docs/module-dependencies.md` omits `erp-projects`, `erp-workforce`, and `erp-assets`, although the root reactor, app POM and app descriptor currently include them. **Core action requested:** reconcile the canonical graph and startup boundary proof; Integration will not edit Core-owned files.
- `docs/agents/operations/status.md` reports a Flyway head above Projects/Workforce/Assets migrations and marks previous-revision upgrade order unverified. **Core/Operations/Integration action requested:** agree deterministic discovery and verify fresh plus previous-integrated DB paths without `outOfOrder`, repair, baseline, or migration rewrite.
- `.github/copilot-instructions.md` points to missing `specs/agents/00-shared-contract.md`. **Owner/Core action requested:** identify the intended committed instruction file or correct the pointer.

## Integration queue

1. Confirm baseline/registered source changes and reviewed module owner commits; do not infer acceptance from a different branch's status report.
2. Foundation/platform/catalog/pricing/accounting/inventory; then procurement/quotations/sales; then fulfillment, receivables/payables, manufacturing/service/quality, operations, subscriptions/storefront, and treasury/risk as their DAG and contracts permit.
3. After contract acceptance and root registration, implement and verify the shipment-posting Workflow slice with failure-injection acceptance; then continue quote-to-cash, purchase-to-pay, Reporting reads/KPI/export semantics, and Demo Data profiles only against accepted public contracts.
4. Perform fresh and upgrade migration checks, full clean verify, coverage/doclint, distribution launch/restart and release manifest. No publish, tag, or push without owner authorization.

## QA coordination

- The current matrix is in `docs/acceptance-matrix.md`; QA’s `docs/qa-progress.md` is independent evidence, not a substitute for re-running changed-source acceptance.
- The QA note says storefront checkout is absent, but the inspected `DistributionIT` has `storefrontCheckoutPersistsWithoutPostingOrReserving`; the matrix records its limited pending-workflow behavior as partial and still calls out missing payment/return/refund acceptance.
- QA reports `QA-0001` as fixed and verified at its recorded source revision. Reconfirm that fix and its regression test against the exact integrated source before release; no separate merge/reproduction was attempted here.

## Migration and release status

- Reserved Integration migration ranges: Workflow `V23001`–`V23999`, Reporting `V24001`–`V24999`, Demo Data `V25001`–`V25999`, each namespaced under its own module path. No migration exists for these modules at this checkpoint; proposed Workflow `V23001` must wait for migration-order review.
- External master merge commits `6b8f9d8` and `16f19cf` appeared after `d85bd0d`; Integration did not initiate them. The tested application source is on `6b8f9d8`, and `16f19cf` changes only Operations status documentation. Integration made no root POM, app composition, global implementation-status, QA, or other-owner source edits in this continuation. No push was performed.
- Current scope is PARTIAL / NOT READY_FOR_REVIEW; see `status.md` for evidence, blockers and next action.
