# Integration status

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/integration` / `/Users/heinz/git/kitchensink-integration`.
- Continuation base: `51dcadb6d0cb1dd111bf5f1bdeece21b58c01d46` (`51dcadb`) on `feature/integration`; the working tree was clean before this contract proposal.
- Current scope state: **PARTIAL / NOT READY_FOR_REVIEW**. The acceptance evidence and a first Workflow contract proposal are documented; the contract is unaccepted, and workflow implementation, reporting, demo data, cross-module reconciliation, and release gates remain incomplete.
- No fetch, merge, branch switch, push, or integration operation has been performed during this continuation.

## Owned-scope inventory

| Slice | State | Evidence / next action |
| --- | --- | --- |
| Workflow (spec 23) | PROPOSED / BLOCKED | `docs/agents/integration/workflow-shipment-posting-contract.md` proposes a `ShipmentPostingWorkflowService` to atomically wrap shipment confirmation and post role-mapped COGS by Inventory movement line. Core, Logistics, and Finance review is required; the Workflow module is absent/unregistered, direct UI confirmation currently bypasses journal posting, and the proposed minimal edge set needs reconciliation with the broader Workflow graph in spec 00. No implementation or migration exists; reserve range `V23001`–`V23999`. |
| Reporting (spec 24) | NOT STARTED | No `erp-reporting` module or reporting API is registered. Define KPI denominator, as-of/date/timezone, entity and currency semantics against available public reads; do not publish fabricated dashboard numbers. Reserve `V24001`–`V24999`. |
| Demo data (spec 25) | NOT STARTED | No `erp-demo-data` module/profile seed exists in the reactor. Need stable seed/version/hash, fixed reference date, public-API/import boundary, rollback/restart and reconciliation before dataset volume work. Reserve `V25001`–`V25999`. |
| Acceptance (spec 26) | PARTIAL | Created `docs/acceptance-matrix.md` and `docs/reconciliation-guide.md`; current run of 13 packaged `DistributionIT` tests passed. Ten spec-26 scenarios remain partial or not evidenced; exact crosswalk is in the matrix. |
| Documentation/release (spec 27) | PARTIAL | Acceptance/reconciliation guides, status/handoff, and the proposed Workflow contract are recorded. No release manifest, coverage inventory, clean root verify, aggregate Javadoc/doclint record, final distribution archive/restart, demo counts/performance, previous-revision migration upgrade, or Windows launcher verification has been produced. |

## Module and contract observations

- `pom.xml`, `erp-app/pom.xml`, and `erp-app/src/main/java/module-info.java` register Projects, Workforce, and Assets. The current `docs/module-dependencies.md` registered graph omits those three, and Operations handoff calls their Core review and migration-upgrade ordering pending. Core owns the graph; request reconciliation rather than editing Core-owned docs here.
- The current root POM lists 20 feature modules plus `erp-app` and `erp-acceptance-tests` (22 child modules; 23 reactor projects including the parent). The app descriptor requires those 20 feature modules. Workflow, Reporting, Demo Data, Manufacturing, Quality, and Service are not registered in the current root POM. Verify directory/source presence separately before claiming implementation.
- Shared contracts currently documented in `docs/module-dependencies.md` include Foundation, Platform, CRM, Catalog, Pricing, Inventory, Sales, Subscriptions and Storefront signatures. Several finance, logistics, manufacturing and operations changes are only owner handoff proposals or local checkpoints; proposals are not treated as accepted contracts.
- The existing `.github/copilot-instructions.md` asks agents to read `specs/agents/00-shared-contract.md`, but that file is absent from the inspected `specs/agents/` tree. This mismatch is recorded for owner/Core clarification; no instruction file was changed.
- Ops reports migration versions Projects `V17001`–`V17003`, Workforce `V18001`, Assets `V19001`, and a later integrated Flyway head `V22001`; fresh startup passed there, but upgrade ordering from a previous integrated revision is unverified. No out-of-order mode, repair, baseline, or applied migration edit is proposed.

## Verification

- Command: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify`
- Result: PASS on inspected base `ec6d06a`; all 13 packaged `DistributionIT` tests passed, with 0 failures, 0 errors and 0 skips. The acceptance reactor built 23 projects. This verifies packaged HTTP/module-path flows, not completion of the ten spec-26 scenarios and not a clean full-reactor release run.
- The run used fresh temporary H2 files in the packaged tests and includes restart checks for individual feature journeys. It did not test workflow atomicity, profile reseeding, prior-version migration upgrade, or the spec-00 reconciliation reference case.
- Coverage was not measured for this Integration scope. No Javadoc/doclint, distribution archive, full `./mvnw clean verify`, or Windows launcher run was performed.

## Next action

Request Core, Logistics, and Finance to accept or revise the proposed shipment-posting contract and confirm root registration, the direct UI route replacement, source-key granularity, and migration ordering. After acceptance and registration, implement the Workflow vertical slice and failure-injection acceptance test; do not expose shipment confirmation as financially complete before COGS posting is wired. Continue the integration queue dependency-first; do not mark any spec-26 scenario complete based on documentation or the prior packaged compile/run.
