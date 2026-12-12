# Integration status

AI-generated educational example. Not production software.

## Checkpoint

- Assigned branch/worktree: `feature/integration` / `/Users/heinz/git/kitchensink-integration`.
- Previous Integration checkpoint: `79c4fdc1a9d633543f5c20119c645e73f9174e19` (`79c4fdc`). The latest published baseline observed was external master merge `61070317c9973f67dfd44f8e6d69145b41ab7adc` (`6107031`), already present on `origin/feature/integration`; it was not initiated or pushed by Integration. It adds QA-owned notes and three regression tests, one of which currently fails. The Integration documentation checkpoint is committed locally and has not been pushed.
- Current scope state: **PARTIAL / NOT READY_FOR_REVIEW**. Workflow and Reporting now have reviewable contract proposals, neither accepted or registered. Workflow and Reporting implementation, demo data, cross-module reconciliation, and release gates remain incomplete.

## Owned-scope inventory

| Slice | State | Evidence / next action |
| --- | --- | --- |
| Workflow (spec 23) | PROPOSED / BLOCKED | `docs/agents/integration/workflow-shipment-posting-contract.md` proposes a `ShipmentPostingWorkflowService` to atomically wrap shipment confirmation and post role-mapped COGS by Inventory movement line. Core, Logistics, and Finance review is required; the Workflow module is absent/unregistered, direct UI confirmation currently bypasses journal posting, and the proposed minimal edge set needs reconciliation with the broader Workflow graph in spec 00. No implementation or migration exists; reserve range `V23001`–`V23999`. |
| Reporting (spec 24) | PROPOSED / BLOCKED | `docs/agents/integration/reporting-ledger-dashboard-contract.md` proposes a read-only entity financial snapshot built from existing Platform and Accounting APIs, with inclusive posting-date semantics, functional currency, no FX, and a precise limitation list. Core and Finance review and confirmation of phase-one wiring are required; spec 24 lists permitted, not mandatory, edges. No module, UI, export, or KPI implementation is registered. No migration is needed for the proposed query-only slice; reserve `V24001`–`V24999` if future persistence is approved. |
| Demo data (spec 25) | NOT STARTED | No `erp-demo-data` module/profile seed exists in the reactor. Need stable seed/version/hash, fixed reference date, public-API/import boundary, rollback/restart and reconciliation before dataset volume work. Reserve `V25001`–`V25999`. |
| Acceptance (spec 26) | PARTIAL / BLOCKED | Prior packaged verification passed 59 app tests and all 13 `DistributionIT` tests on `6b8f9d8`. The latest reactor run on `6107031` failed in the newly merged Accounting QA regression before application/packaged acceptance tests; ten spec-26 scenarios remain partial or not evidenced. See the failure details below. |
| Documentation/release (spec 27) | PARTIAL | Acceptance/reconciliation guides, status/handoff, and proposed Workflow and Reporting contracts are recorded. No release manifest, coverage inventory, clean root verify, aggregate Javadoc/doclint record, final distribution archive/restart, demo counts/performance, previous-revision migration upgrade, or Windows launcher verification has been produced. |

## Module and contract observations

- `pom.xml`, `erp-app/pom.xml`, and `erp-app/src/main/java/module-info.java` register Projects, Workforce, and Assets. The current `docs/module-dependencies.md` registered graph omits those three, and Operations handoff calls their Core review and migration-upgrade ordering pending. Core owns the graph; request reconciliation rather than editing Core-owned docs here.
- The current root POM lists 20 feature modules plus `erp-app` and `erp-acceptance-tests` (22 child modules; 23 reactor projects including the parent). The app descriptor requires those 20 feature modules. Workflow, Reporting, Demo Data, Manufacturing, Quality, and Service are not registered in the current root POM. Verify directory/source presence separately before claiming implementation.
- Shared contracts currently documented in `docs/module-dependencies.md` include Foundation, Platform, CRM, Catalog, Pricing, Inventory, Sales, Subscriptions and Storefront signatures. Several finance, logistics, manufacturing and operations changes are only owner handoff proposals or local checkpoints; proposals are not treated as accepted contracts.
- The existing `.github/copilot-instructions.md` asks agents to read `specs/agents/00-shared-contract.md`, but that file is absent from the inspected `specs/agents/` tree. This mismatch is recorded for owner/Core clarification; no instruction file was changed.
- Ops reports migration versions Projects `V17001`–`V17003`, Workforce `V18001`, Assets `V19001`, and a later integrated Flyway head `V22001`; fresh startup passed there, but upgrade ordering from a previous integrated revision is unverified. No out-of-order mode, repair, baseline, or applied migration edit is proposed.

## Verification

- Command: `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify`
- Prior result: PASS on application source revision `6b8f9d8`; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-acceptance-tests -am verify` built 23 reactor projects, with 59 app tests and all 13 packaged `DistributionIT` tests passing (0 failures, errors, or skips). Flyway applied 55 migrations through `V22001`.
- Latest result: FAIL on current branch HEAD `6107031` with the same Java 25 command. The Accounting module ran 20 tests: 19 passed and `AccountingQaReversalInactiveAccountTest.postedJournalRemainsReversibleAfterItsAccountIsDeactivated` failed; downstream modules and packaged acceptance tests were skipped. The regression test expects historical reversal after account deactivation, but `reverseJournal` builds the reversal through `createJournal` and `validateLines`, which rejects inactive accounts. This is Accounting/Finance-owned behavior; preserve the QA test and request an owner fix. The `6107031` merge adds the regression test; Integration did not modify Accounting source or QA test files.
- The prior passing run used fresh temporary H2 files in packaged tests and includes restart checks for individual feature journeys. Neither run tested workflow atomicity, profile reseeding, prior-version migration upgrade, the spec-00 reconciliation reference case, or the full root release gates.
- Coverage was not measured for this Integration scope. No Javadoc/doclint, distribution archive, full `./mvnw clean verify`, or Windows launcher run was performed.

## Next action

Request Accounting/Finance to fix the inactive-account reversal regression without weakening QA coverage, then rerun the acceptance reactor. Request Core and Finance to review the proposed Reporting snapshot contract and confirm phase-one wiring; spec 24's dependency list allows edges without requiring unused dependencies. In parallel request Core, Logistics, and Finance decisions on the blocked shipment-posting contract. Do not publish these Integration changes or mark any KPI/spec-26 scenario complete until the owner fix is verified; the external merge is already present on the corresponding remote branch.
