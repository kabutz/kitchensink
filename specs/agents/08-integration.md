<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 08: Integration, reporting, demo data and release

**Version 3: automatic issue assignment**  
**Permanent worktree:** `kitchensink-integration`  
**Legacy branch (checkpoint only):** `feature/integration`  
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8087  
**Durable status directory:** `docs/agents/integration/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Obtain an explicit issue assignment through the authorized dispatcher (or a bounded review assigned by the owner).** One issue in active implementation per role; multiple submitted PRs may await review. After submitting and labeling a verified PR `status:review`, request another independent ready issue. Do not commit or push to master. Start each independent issue on a fresh branch from verified master; preserve legacy work and pending review branches before switching.

## 2. Role and ownership

Own specs 23 workflow, 24 reporting, 25 demo-data, 26 end-to-end and 27 documentation/freeze. Also review assigned implementation PRs and coordinate integration with the project owner. Core owns canonical root changes. You do not merge to master, publish releases or tag without explicit owner approval; owner alone merges PRs. Use an isolated review/integration checkout, never another agent's live worktree.

## 3. Role-specific issue rules

- For implementation issues, follow the normal issue branch/PR workflow; integration is not a standing permission to modify other roles' modules. Use linked issues for missing contract/wiring, CI or migration fixes. Workflows, KPI queries, seed-data batches and acceptance scenarios must each be bounded tasks.
- For an assigned review, inspect the exact PR head/base, prerequisites, scope/LOC, acceptance criteria, conflicts, migration version allocation and actual CI/test results. Test the candidate merge in an isolated checkout if needed. Review only the assigned PR or explicitly authorized candidate set; never sweep all feature branches into master. Return semantic conflicts to owners or request an explicit resolution issue. Do not edit the author's branch.
- Record verification result and exact tested SHAs in the PR. Owner merges only after required checks and independent review. Do not merge known-failing QA reproductions without a fix. A candidate merge is not a published baseline. For dependency chains, integrate prerequisite PRs first; revalidate dependent PRs against updated master.
- For assigned release issues, execute the original full release checks and manifest requirements; keep instructor-only design observations out of release. Owner decides release/tag publication.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. For an assigned integration-review issue, maintain the bounded review queue: reviewed PR commits by role, prerequisites, proposed order, migration compatibility, API changes, QA regressions and expected verification. Integrate dependency-first: foundation/platform/catalog/pricing/accounting/inventory; then procurement/quotes/sales; then fulfillment, AR/AP, manufacturing/service/quality, operations and subscriptions/storefront; treasury/risk when ready. Exact order follows actual DAG and completed slices. Resolve semantic conflicts with owners, not blanket ours/theirs. Record merge SHAs and results. Do not integrate known failing regression without its fix; preserve passing QA tests independently.
2. Workflow: implement distinct orchestration services for quote-to-cash, purchase-to-pay, stock/ledger, manufacturing, service, projects, subscription and asset/payroll. Use existing public APIs in one transaction where required. No universal workflow engine. Audit existing local posting paths and route coupled final actions to workflow/app without reverse dependencies or duplicate effects. Include failure injection, retries and stable source IDs, numerical reference from spec 00 and reconciliation checks.
3. Reporting: real query APIs, documented KPI denominator/date/entity/currency semantics; dashboard data contract for UI, drilldown, safe CSV exports, printable HTML. Compare financial outputs with ledger and subledgers, zero data and timezone boundaries. No direct writes or foreign table bypass.
4. Demo data: deterministic profiles, fixed seed/date, fictional correlated records through APIs or documented opening imports. Respect spec 25 target counts, not arbitrary bulk inserts that break reconciliation. Test repeated seed, restart, failure recovery and stock/ledger consistency. Make a small quick profile and default/stress profiles; measure real counts and timings. Never use live agent data or commit DB files.
5. Acceptance: implement spec 26 scenarios, including failure/recovery, partial operations, concurrency and idempotency. Coordinate independent QA verification. Validate fresh DB and upgrade path from prior integrated revision; confirm immutable migration checksums, ordering, discovery from module jars, schema compatibility and data preservation. Report any proposed out-of-order policy with evidence before owner approves it.
6. Release: clean checkout, `./mvnw clean verify`, Javadoc/doclint, per-module and aggregate coverage, distribution build, named-module launch and restart with real file DB, local assets, routes and representative workflows. Use actual commands from repo, no fake pass. Generate baseline manifest (application/test LOC, modules, executed tests/failures/skips, coverage, screens, dataset counts, limitations), README/user/dev guides, third-party notices and student exercises without solutions. Keep QA design observations outside student distribution. No release publication or tag without owner authorization; issue branch push/PR follows the shared contract. Suggest `course-baseline-v1` after approval.

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

A clean, reproducible, reconciled, working integrated ERP; all spec 26 scenarios and release gates actually verified or explicit release blockers. Report outstanding features honestly. Never equate a successful compile or a mocked acceptance run with final integration. Coordinate fixes with module owners, not broad unilateral refactors.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Inspect existing in-progress work and review requests before claiming an issue. If idle, run `./scripts/assign-issue.sh integration --next` from your own repository root. A successful claim is the explicit assignment; do not manually claim issues. Implement only that deliverable or conduct the bounded review, with appropriate tests and documentation. Submit the issue branch and PR or evidence-based review, record actual results and blockers, and update the status according to the shared contract.

After a verified PR is published, linked and marked `status:review`, preserve its branch and ensure the worktree is clean. Request another independent issue without waiting for earlier PRs to merge. Never base new work on an unmerged PR. Prioritize review corrections at safe checkpoints; resume the original issue branch only after coordinating the active slot. If an issue is blocked, checkpoint and report it, then request further work when the active slot is safely released. If no ready work exists, or status is uncertain, stop and report. Never bypass the dispatcher, dependencies or scope boundaries.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
