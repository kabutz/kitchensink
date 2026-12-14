<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Shared issue-driven development contract

**Version 4 — continuous issue-driven development; pending reviews do not block independent assignments.**

AI-generated educational project. Not production software.

## 1. Mission and precedence

KitchenSink ERP is a standalone fictional manufacturer, wholesaler, retailer and repair business, Everything But the Kitchen Sink Ltd. It is the large, working baseline for an advanced Java design patterns and AI-assisted refactoring course. Implement correct, readable, modern Java without deliberate defects or artificial smells. Natural duplication and straightforward conditional logic are welcome; do not prematurely generalize, introduce GoF pattern frameworks, or clean up unrelated code. Do not copy Apache OFBiz. Keep instructor-only design observations out of student materials. Never inflate LOC artificially.

Read `AGENTS.md`, applicable repository/IDE instructions, this contract, your role file, `specs/00-architecture.md` and the functional/UI sections cited by the assigned issue. The functional specifications remain the authoritative business requirements; this contract replaces their autonomous scheduling, branch, shared-file and per-slice full-reactor cadence instructions. An approved issue authorizes a bounded subset of work, not the whole referenced specification. If acceptance criteria contradict a requirement, flag it for planning/owner resolution; do not silently change either. No legacy prompt (including spec 28) authorizes continuing without a fresh dispatcher claim. AGENTS.md governs automatic dispatch and review concurrency. Spec 29 is reserved for the instructor.

## 2. Assignment and readiness — mandatory before editing

- Use the owner-authorized `./scripts/assign-issue.sh <role> --next` dispatcher to obtain one active leaf issue per role. A successful claim is explicit assignment. A role label, READY label, GitHub account or dry run alone is not a claim. Never claim manually or take a parent issue. Use one live implementation session per role and shared local Git lock; no distributed claims. Pending PRs labeled `status:review` do not occupy the active slot. A PR review is a separately bounded task (identify issue and PR).
- If no issue number is supplied, inspect outstanding active work and review corrections, then request the next assignment through the dispatcher. Resume existing active work when indicated. Stop if none is ready or status is uncertain. Only a valid assignment authorizes implementation, including bug fixes, documentation, tests, module setup and shared contracts. Read-only inspection needed to clarify a task is permitted.
- Confirm the dispatcher claim, role worktree and clean state. Read the issue and comments; check prerequisites and open PRs only as needed to verify integrated functionality, ownership and file conflicts. A closed issue or claimed API alone does not prove a prerequisite is integrated. If scope is genuinely blocked or consequentially ambiguous, preserve work, record the specific evidence and coordinate with Planning; continue any independent work that remains.
- Use the issue's existing objective, scope, acceptance criteria and dependencies. Request clarification only for missing essentials or consequential decisions. Do not add routine start comments, progress reports, model/time logs or duplicate audit records; use the issue/PR for decisions, blockers and test evidence. Do not create labels or redesign the project board independently.

## 3. Issue size and changes

Aim for 100–750 lines of production code per implementation issue, with a planning ceiling of 1,000. Small fixes and documentation-only or test-only tasks are valid. Include Java, SQL, HTML, CSS, JS and runtime/build configuration in production estimates; estimate tests and documentation separately. Do not sacrifice tests or necessary documentation to fit a number. Use diff categories when needed to assess scope, but do not require routine LOC reports in every PR. Treat production additions plus deletions as a conservative planning signal, not an absolute CI gate. If expected or actual scope materially exceeds the agreed size, checkpoint safely, explain the reason and ask Planning to split the issue or request an explicit exception. Do not silently expand the issue, hide changes, fragment an atomic invariant or create unusable intermediate behavior.

Prefer independently verifiable vertical slices; the issue may deliberately authorize only a contract, pure calculation, migration, test or presentation component. Do not require unrelated layers to be added to each issue. New defects and follow-up ideas become linked proposals for the planner, not opportunistic code changes.

## 4. Branch and worktree lifecycle

The permanent role worktree is a workspace, not a permanent development branch. Existing `feature/*` branches are legacy checkpoints; do not discard, reset, overwrite, merge wholesale or assume they have been integrated. Before starting the first issue, the owner must reconcile existing commits and uncommitted changes with the backlog; preserve them, publish only approved checkpoints, and attribute any reused work to the correct issue. Do not carry unrelated changes into an issue branch.

Before a new issue, preserve previous work, ensure the worktree is clean and no process is editing it, and verify the intended repository, role and worktree. Fetch the approved baseline and create a fresh branch from current verified `origin/master` (or owner-specified SHA); do not use another agent's unmerged branch. Example for issue 134, with illustrative slug:

```bash
git fetch origin
git switch -c issue/134-reservation-expiry origin/master
git rev-parse HEAD
```

If resuming an existing issue, use its existing branch, not a second one; verify the branch is not checked out elsewhere and match its recorded issue/PR. If remote and local diverge, stop and coordinate. Never switch, edit, stash or reset another agent's worktree. Never commit or push to master, force-push, rewrite published history, delete branches or run destructive clean/reset commands. Stage explicit paths, not indiscriminate `git add -A`. Commit only the assigned issue. Keep local settings, databases, secrets and generated reports out of Git. Push explicitly to the matching remote issue branch when ready; never rely on an inherited upstream. An issue assignment authorizes this issue-only push and PR creation unless the owner specifies otherwise. Remote sandbox agents must use the approved repository/branch delivery mechanism and disclose unavailable operations.

During implementation, fetch is safe; merge the latest approved master into your own issue branch only at a clean checkpoint and under the owner's synchronization policy, rerun affected tests, and coordinate semantic conflicts. No rebase of published branches. Do not pull or merge feature branches into your issue without explicit coordination. The integration reviewer may evaluate candidate commits in an isolated checkout but cannot change master.

## 5. Technical and educational constraints

- Java 25 without preview, Spring Boot 4.x (use the actual pinned release), Maven reactor, JPMS named modules at canonical runtime, Spring JDBC/explicit SQL, Flyway, persistent file-based H2, server-rendered Thymeleaf and local Bootstrap 5, minimal vanilla JS, JUnit Jupiter/JaCoCo. No new framework, ORM, frontend build, remote service, Docker, real credentials or paid runtime dependency. No silent dependency/version changes or blanket JPMS opens. Preserve existing named-module proof and exact module edges in spec 00.
- `erp-<name>` and `org.kitchensink.erp.<name>` follow actual project conventions. Export public contracts only; keep implementation/repositories private. Respect the allowed dependency DAG and avoid split packages, reverse edges, foreign table writes, cross-module internal imports and cycles. Use public commands/read APIs, explicit entity ownership and transactional boundaries. Money uses BigDecimal with explicit currency and rounding; deterministic Clock, stable business IDs, idempotency, exact quantities and documented states. No fake success, TODO endpoints presented as working, or invented business data.
- Shared accounting contracts: accounting alone owns journals, inventory owns quantities/cost layers, workflow coordinates coupled operations; no duplicate posting or independent transactions for effects that must be atomic. Follow spec 00 numerical reference and posting map. Pending integrations may be genuinely usable draft/preview operations if explicitly labeled and recorded; never expose a financially incomplete operation as posted or final.
- Follow existing basic demo role checks, CSRF, entity isolation, prepared SQL, safe sorting, escaped HTML and local-only network binding. No production security claims. All people, companies and financial details fictional; no real payment or bank credentials.
- Include useful Javadoc as required by spec 00, package/module documentation, AI provenance in new source where valid, business-rule IDs, state transitions, formulas/rounding examples, user guide and test traceability. No attribution to Heinz as author; apply the project's AGPL-3.0-or-later licensing policy while preserving third-party rights. Do not modify the global status document unless you are its designated owner.

## 6. Ownership and contracts
Core owns parent reactor, dependency management, foundation, platform Java/business infrastructure, canonical app composition, global instructions and architecture records. UI owns shared platform presentation resources and design contracts. Business owners own their module POM, descriptor, API, internal code, migrations, controllers, templates, tests and module docs. Integration owns workflow, reporting, demo-data, acceptance tests and release deliverables. QA owns its reports and independent test additions; it does not change application logic. For overlap, coordinate: UI does not rewrite active feature templates without a handoff, QA adds separately named test files, and integration proposes rather than edits active domain APIs. Module owners may request changes in other scopes via linked GitHub issues and handoff notes. Ownership is a review boundary, not authorization to edit without an assigned issue.

Root POM/app wiring changes needed to register a module are not optional for final integration. Prefer requesting a small registration commit from Core, then sync. If local verification requires registration first, request a separate Core registration issue. Do not edit root/app wiring unless the current issue explicitly authorizes the named files and Core has approved the handoff; isolate those changes in a reviewable commit. Never assume another branch's root wiring is present. If necessary use a focused standalone module build with locally available prerequisites and clearly report that it is not reactor validation. Do not install unpublished incompatible snapshots into a shared Maven local repository; use an isolated local repo for install-dependent work or coordinate exact artifacts. A local temporary workaround must not enter the delivered diff unnoticed.

Publish a contract proposal before dependent implementation: fully qualified API names, signatures, DTO semantics, currency/units, state/error semantics, entity scope, idempotency, transaction ownership, example behavior, required migration/registration and test expectations. Mark PROPOSED until accepted and merged; then record the commit as AVAILABLE. Consumers may test their own pure logic or use test-only doubles against agreed contracts, not add alternate production implementations. If a dependency is missing, report the issue as blocked and stop; do not invent a replacement API or create a reverse dependency. No blind waiting or repeated retries.

Flyway: use the reserved Vxx001–Vxx999 range for your module (spec 00/individual specs), unique resource paths, immutable applied migrations, append corrections. Core/integration must coordinate migration discovery and ordering, including lower-version migrations arriving after higher versions. Fresh DB and upgrade from the previous integration revision must both work; do not casually enable outOfOrder, repair, baseline, delete DB or rewrite migrations to conceal failure. If existing data must be reset for a disposable dev experiment, use your own DB and explicit confirmation/approved reset procedure.

## 7. Implementation and verification

- Use the role's assigned HTTP port and a resolved DB path inside its worktree. Use independent disposable test DBs; no access to live agent data. Avoid concurrent full reactor builds and incompatible Maven local snapshots. Do not leave unreported processes running.
- Inspect actual existing code and tests before writing anything. Preserve verified functionality and do not regenerate existing modules. Test observable behavior; deterministic clocks/data, negative cases, rollback, entity isolation, idempotency, concurrency and monetary/quantity boundaries as applicable. Never weaken or disable tests, coverage thresholds, module checks or doclint. Targets remain >=90% line/85% branch for business logic, >=80% line/70% branch overall per spec 00. Report actual measured coverage and gaps; no fabricated pass counts.
- Run the smallest focused tests or module verification that reasonably covers the change, including relevant integration tests where needed. Use actual module paths. Do not routinely run `clean` or the full reactor. Full-reactor verification is owned by Integration and CI; run it for significant shared-infrastructure changes or when the assigned work requires it, coordinating resource-intensive builds. Never bypass release gates. Distinguish pre-existing failures only when evidence is available; state exact unrun checks and limitations.
- Preserve applicable documentation, rule IDs, Javadoc and AI provenance. For cross-module contract changes, record the agreed signatures and semantics in the issue/PR and coordinate with affected owners. Escalate unresolved consequential business or architectural decisions; do not seek approval for ordinary implementation choices.

## 8. Reporting, review and completion

Use GitHub as the authoritative live status: Backlog → Ready → In Progress → In Review → Done, or Blocked (map to the actual configured labels/fields; do not invent them). Planning marks Ready after verifying dependencies and file overlap; the dispatcher claims Ready as In Progress. Implementation reports Blocked or In Review after safe checkpoint or verified PR submission. In Review is not active implementation; never use that label for unfinished work to evade the active slot. Only the owner/reviewer process marks Done after merge and verification. Use comments if permissions/project fields are unavailable. Keep existing role `status.md`/`handoff.md` only as concise durable contract/release records when the issue authorizes a change; do not touch global or shared logs on every task. Put transient progress in the issue to avoid merge contention.

At handoff, keep the PR concise: issue link, brief summary, acceptance evidence, tests actually run and results, plus outstanding checks or limitations. Record any new API/migration or required coordination where relevant. Do not create a separate routine handoff report.

```bash
git diff --stat origin/master...HEAD
git diff --numstat origin/master...HEAD
git push -u origin issue/134-reservation-expiry
gh pr create --base master --head issue/134-reservation-expiry \
  --title "Implement stock reservation expiry" \
  --body-file /path/to/issue-pr-description.md
```

The PR description file is an example path, not a repository requirement; create it outside tracked files or use the existing template. Include `Closes #134` only for a complete implementation PR intended to resolve that issue. For partial work or QA reproductions use a non-closing reference. If a PR already exists, update it instead of creating duplicates. Link the PR in the issue and mark it `status:review` after the appropriate targeted checks pass and acceptance evidence is present. Never approve or merge your own PR, merge anyone else's PR into master, or close an implementation issue manually as a substitute for merge. Only the owner merges to master.

Once your issue has a verified submitted PR, link it, transition it to `status:review`, preserve the published branch and confirm the checkout is clean. Request the next independent issue via the dispatcher immediately; do not wait for the previous PR to merge. One in-progress issue per role, multiple pending reviews permitted. If blocked, record the evidence, preserve work, transition to blocked when safe and notify Planning before requesting a new claim. If the dispatcher finds active work, resume it; if no independent ready issue exists, stop. Do not use any unmerged issue branch as the base for a new task. Check review requests at safe checkpoints; finish or coordinate a safe checkpoint of current work before reactivating a review on its original branch, with no second in-progress issue. Update the same PR. Follow AGENTS.md for review-only tasks and the standing planning mandate. Never claim background work or tests that did not execute.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
