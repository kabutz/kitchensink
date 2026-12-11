# QA Status

Updated: 2026-12-11

- Branch/worktree: `feature/junie-qa` / `kitchensink-junie-qa`; latest reviewed baseline `be318ad86e8436e3c22cfb86d0e01a62cb78bdf2`.
- Source snapshot: Inventory implementation commit `8e6cb5969727557c05f04ee499968d0cfa90e5ff`; Accounting `cb68ef9f2c96371269805aec4f92b89fb4fe245f`; Fulfillment `16edff5a74faaed8de5af7254879f4acc808d6e3`. No application code, schema, shared API, POM or coverage gate was changed by QA.
- QA status: PARTIAL. Independent Accounting entity-isolation, Inventory issue-rollback and Fulfillment parcel-boundary regressions are verified, but broader module review and the spec-26 scenario audit remain open.
- Module inventory: Foundation, Platform, Accounting, Pricing, Catalog, Inventory, CRM, Procurement, Quotations, Sales, Fulfillment and app/acceptance were included in the clean reactor run. Behavioral review remains PARTIAL for each; see `docs/qa-progress.md` for evidence and coverage.
- Files changed in QA work: three distinct test files, the three `docs/qa-*.md` reports, and `docs/agents/qa/status.md` plus `handoff.md`.
- Passing test commits: `909de54` (`test(qa): cover fulfillment parcel allocation boundary`), `e09c425` (`test(qa): cover accounting entity isolation`) and `d83b824` (`test(qa): cover inventory issue rollback`), each containing only its QA test class.
- Rule/test evidence: `specs/05-accounting.md` § Business invariants and mandatory tests; a balanced journal mixing local and foreign account IDs is rejected and leaves journal and line counts unchanged. `specs/10-fulfillment.md` requires shipment quantity limits; the parcel test rejects one micro-unit over picked quantity and confirms persisted quantity is unchanged.
- Inventory rule/evidence: `specs/06-inventory.md` § Business invariants and mandatory tests requires atomicity and rollback. A valid first issue line followed by a SKU with no stock yields the expected insufficient-stock error; persisted on-hand and FIFO quantity/value, movement counts and movement lines remain unchanged.
- Commands: targeted Inventory test `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-inventory -am -Dtest=InventoryQaIssueRollbackTest -Dsurefire.failIfNoSpecifiedTests=false test` passed 1/1; `JAVA_HOME="$(/usr/libexec/java_home -v 25)" ./mvnw -B -pl erp-inventory -am verify` passed 32 tests across Foundation, Catalog and Inventory, with 0 failures/errors/skips. Accounting targeted and 11-test reactor verification, Fulfillment targeted test, and the earlier 156-test clean verification are recorded in `docs/qa-progress.md`.
- Coverage: clean JaCoCo aggregate includes app, Platform and Foundation only (1433/1492 lines, 675/777 branches); service-class metrics and targets are in `docs/qa-progress.md`.
- Findings: 0 confirmed, 0 suspected, no issue IDs and no failing reproductions. QT-010 remains a documented specification ambiguity, not a defect.
- Blockers/follow-ups: `docs/acceptance-matrix.md` was not found; request Integration's scenario-26 mapping. `docs/implementation-status.md` still labels Fulfillment as backlog; QA did not edit this Integration-owned status.
- Latest QA test commit: `d83b824`; report-only documentation changes are being recorded separately.
- Next: continue high-risk financial/inventory boundary coverage; review scenario-26 cases with Integration; keep passing-test and report-only commits separate.
