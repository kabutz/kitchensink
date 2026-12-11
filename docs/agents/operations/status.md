# Agent 07 — Operations status

AI-generated educational example. Not production software.

## Checkpoint

- Branch: `feature/operations`
- Worktree: `/Users/heinz/git/kitchensink-operations`
- Base revision: `ccc574e6d41cd924357aff7666d1fe26145f0355`
- `origin/master` is 10 commits ahead of this checkout. No sync/merge was performed; owner authorization is required before merging.
- Core registration commit: `c657007` (`Register Projects module in app`); Projects module commit: `3a02172` (`Implement Projects execution and cost snapshots`). Core review/acceptance and Operations note commit are pending.

## Module inventory

| Module | State | Evidence / next action |
| --- | --- | --- |
| Projects (spec 17) | PARTIAL | Implemented portfolio/WBS, dependencies, task lifecycle, milestone acceptance/preview, approved Workforce cost snapshots/corrections and budget estimates. `ProjectsServiceTest`: 15/15 pass; JaCoCo 90.0% line / 86.0% branch. Still missing resource allocation, change requests, accepted source integration, navigation handoff, migration upgrade order and packaged acceptance. |
| Workforce (spec 18) | NOT STARTED | `erp-workforce` is absent. Accounting source/API is available; payroll mappings and final journal orchestration remain unconfirmed. Keep payroll simulated/draft until mappings and Workflow are accepted. Workforce remains authoritative for timesheets and expense claims. |
| Assets (spec 19) | NOT STARTED | `erp-assets` is absent. Catalog and Accounting are present; confirm asset-account mappings/ownership with Finance before posting. Depreciation and disposal must remain previews until approved orchestration is available. |

## Ownership and blockers

- Core owns root reactor/app wiring, Flyway registration, and startup dependency-boundary checks. Minimal registration was committed separately under the local-verification exception; Core review and `docs/module-dependencies.md` update remain pending.
- Integration/Reporting own downstream use of module contracts; the Projects and Workforce snapshot proposals in `handoff.md` remain PROPOSED pending acceptance/merge.
- Current integrated migration head is `V22001`, above Projects `V17001`–`V17003`; fresh startup passed, but upgrade ordering requires Core/Integration coordination. Out-of-order migration is not enabled.
- Shared UI navigation is UI-owned. Request a Projects navigation entry; feature pages use shared published layout/fragments.
- Global `docs/implementation-status.md`, shared navigation, and financial posting maps are not Operations-owned and have not been edited.

## Verification

- Initial checkout inspection: branch/worktree correct, clean at base `ccc574e6d41cd924357aff7666d1fe26145f0355`; no `AGENTS.md` found.
- Baseline numbers in `docs/implementation-status.md` are historical and were not rerun as a full suite.
- `./mvnw -pl erp-projects -am -Dtest=ProjectsServiceTest -Dsurefire.failIfNoSpecifiedTests=false verify` passed 15 tests; module coverage was 721/801 lines (90.0%) and 270/314 branches (86.0%).
- `./mvnw -pl erp-app -am -Dtest=UiWebTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 3 tests across 19 reactor modules after app/migration/template registration.
- `./mvnw -pl erp-projects -am compile javadoc:javadoc` succeeded. JaCoCo 0.8.14 logged non-fatal instrumentation errors on JDK class-file major version 71. Full root `clean verify`, upgrade migration test and named-module distribution launch remain unrun; the IntelliJ MCP build endpoint timed out.

## Next action

Continue the ready Workforce and Assets slices in execution order. Return to Projects resource allocation and source integration when their accepted contracts are available; Core/UI/Integration review remains pending.
