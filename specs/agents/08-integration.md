<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 08: Integration, reporting, demo data and release

**Version 4: continuous issue-driven development**

**Permanent worktree:** `kitchensink-integration`  
**Permanent home branch (parking only):** `feature/integration`\
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8087  
**Durable status directory:** `docs/agents/integration/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Use `./scripts/assign-issue.sh integration --next` for implementation; conduct reviews only when explicitly assigned.** A successful dispatcher claim authorizes that issue; keep at most one issue in active implementation while any number of submitted PRs may remain under review. After targeted checks pass, commit and push all implementation changes on the issue branch, publish/link the PR and set `status:review`. Confirm a clean worktree, return to `feature/integration` and run `./scripts/sync-worktrees.sh --current` to fetch `origin/master` and fast-forward where possible. Immediately request the next independent ready issue; if none exists, remain on this home branch with a clean working tree. Do not wait for full CI, review or merge. Start new issues from verified `origin/master`; recover the existing local/remote implementation branch for an incomplete active issue or corrections rather than creating duplicate work. Synchronization skips dirty/active issue/divergent home branches, preserves planning, and never creates merges, resets or force-pushes. Never commit or push to master.

For actionable feedback on your own assigned issue, use `./scripts/assign-issue.sh integration <issue-number> --resume` when your active slot is empty; this takes priority over requesting new work and is not a request to review someone else's PR.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.

## 2. Role and ownership

Own specs 23 workflow, 24 reporting, 25 demo-data, 26 end-to-end and 27 documentation/freeze. Also review assigned implementation PRs and coordinate integration with the project owner. Core owns canonical root changes. You do not merge to master, publish releases or tag without explicit owner approval; owner alone merges PRs. Use an isolated review/integration checkout, never another agent's live worktree.

## 3. Role-specific issue rules

- For implementation issues, follow the normal issue branch/PR workflow; integration is not a standing permission to modify other roles' modules. Use linked issues for missing contract/wiring, CI or migration fixes. Workflows, KPI queries, seed-data batches and acceptance scenarios must each be bounded tasks.
- For an assigned review, inspect the exact PR head/base, prerequisites, scope/LOC, acceptance criteria, conflicts, migration version allocation and actual CI/test results. Test the candidate merge in an isolated checkout if needed. Review only the assigned PR or explicitly authorized candidate set; never sweep all feature branches into master. Return semantic conflicts to owners or request an explicit resolution issue. Do not edit the author's branch.
- Integration and CI own full-reactor verification. Before recommending a candidate for integration, run full Maven verification against the exact candidate revision being considered and verify compatibility with current master. Coordinate resource-intensive runs; implementation agents need only proportionate targeted checks before PR submission.
- **Slow-test budget (owner direction, 2026-12-20).** Integration's own implementation issues follow the same proportionality rule as every other role. Run `./scripts/test-module.sh` or focused `-pl <module> -am -Dtest=...` runs while developing, and the full reactor `./mvnw -B verify` only once, immediately before publishing, and only when the change touches shared Maven/JPMS configuration, application wiring, startup or distribution, cross-module contracts or an applied migration. Do not add `-Pslow` to routine runs: tests tagged slow (demo data Small and larger, `DistributionIT` extras) run nightly through `docs/ci/nightly-verify.yml`. Run the slow profile only for a change to the slow-tagged tests or the code they exercise, and then only the affected slow test classes, not the whole reactor. Never repeat a passing full run because of documentation, README or test-fixture edits; re-run only the focused tests those edits touch. Record exactly what was and was not run in the PR. Review-only assignments run no builds unless the review question itself needs a reproduction. Release issues keep the full release gate unchanged.
- Record verification result and exact tested SHAs in the PR. Owner merges only after required checks and independent review. Do not merge known-failing QA reproductions without a fix. A candidate merge is not a published baseline. For dependency chains, integrate prerequisite PRs first; revalidate dependent PRs against updated master.
- For assigned release issues, execute the original full release checks and manifest requirements; keep instructor-only design observations out of release. Owner decides release/tag publication.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. For an assigned integration-review issue, maintain the bounded review queue: reviewed PR commits by role, prerequisites, proposed order, migration compatibility, API changes, QA regressions and expected verification. Integrate dependency-first: foundation/platform/catalog/pricing/accounting/inventory; then procurement/quotes/sales; then fulfillment, AR/AP, manufacturing/service/quality, operations and subscriptions/storefront; treasury/risk when ready. Exact order follows actual DAG and completed slices. Resolve semantic conflicts with owners, not blanket ours/theirs. Record merge SHAs and results. Do not integrate known failing regression without its fix; preserve passing QA tests independently.
2. Workflow: implement distinct orchestration services for quote-to-cash, purchase-to-pay, stock/ledger, manufacturing, service, projects, subscription and asset/payroll. Use existing public APIs in one transaction where required. No universal workflow engine. Audit existing local posting paths and route coupled final actions to workflow/app without reverse dependencies or duplicate effects. Include failure injection, retries and stable source IDs, numerical reference from spec 00 and reconciliation checks.
3. Reporting: real query APIs, documented KPI denominator/date/entity/currency semantics; dashboard data contract for UI, drilldown, safe CSV exports, printable HTML. Compare financial outputs with ledger and subledgers, zero data and timezone boundaries. No direct writes or foreign table bypass.
4. Demo data: deterministic profiles, fixed seed/date, fictional correlated records through APIs or documented opening imports. Respect spec 25 target counts, not arbitrary bulk inserts that break reconciliation. Test repeated seed, restart, failure recovery and stock/ledger consistency. Make a small quick profile and default/stress profiles; measure real counts and timings. Never use live agent data or commit DB files.
5. Acceptance: implement spec 26 scenarios, including failure/recovery, partial operations, concurrency and idempotency. Coordinate independent QA verification. Validate fresh DB and upgrade path from prior integrated revision; confirm immutable migration checksums, ordering, discovery from module jars, schema compatibility and data preservation. Report any proposed out-of-order policy with evidence before owner approves it.
6. Release: for an assigned release issue, run the full release gate on its exact candidate: `./mvnw clean verify`, Javadoc/doclint, coverage, distribution build, named-module launch and restart with a real file DB, local assets, routes and representative workflows. Record actual commands/results and limitations. Generate or update a baseline manifest only when in issue scope. Keep QA design observations outside student distribution. No release publication or tag without owner authorization; issue branch push/PR follows the shared contract.

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

A clean, reproducible, reconciled, working integrated ERP; all spec 26 scenarios and release gates actually verified or explicit release blockers. Report outstanding features honestly. Never equate a successful compile or a mocked acceptance run with final integration. Coordinate fixes with module owners, not broad unilateral refactors.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Before new work, inspect actionable corrections on issues assigned to your role. For an eligible correction, use `./scripts/assign-issue.sh integration <issue-number> --resume`; otherwise run `./scripts/assign-issue.sh integration --next`. Implement only the claimed issue or conduct the bounded review, with appropriate tests and documentation. Run proportionate targeted verification for ordinary work. For a candidate being considered for integration or an assigned release issue, run the full-reactor checks specified above against that exact candidate. Submit promptly with a concise PR or evidence-based review recording actual checks and blockers.

After publishing and linking a verified PR, mark it `status:review`, preserve its branch and ensure the worktree is clean. Check actionable corrections before requesting new work; do not edit two branches concurrently. When the active slot is empty, resume through the dispatcher: it reuses an open PR branch, starts a correction branch from latest `origin/master` for a merged PR, or recovers a closed-unmerged PR head before any fresh fallback. Use `--fresh --evidence TEXT` only when that head is unavailable and outstanding scope is established; use `--complete --evidence TEXT` only when acceptance is verified in master and no issue branch/open PR remains. No Planning or owner authorization is required. If blocked or unrecoverable, preserve the correction and use `--next` for unrelated ready work. Never create duplicate issues/PRs, bypass dependencies or change master. Stop only when no ready work remains or assignment/status is uncertain.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
