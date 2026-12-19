<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Mandatory Agent Development Policy

## 1. Scope and authority

These instructions apply to all AI coding agents working on KitchenSink ERP, including Copilot, Codex, Grok and Junie.

Before beginning work, read `specs/agents/00-shared-contract.md`, the role specification assigned by the project owner, the relevant original functional and architectural specifications and applicable repository instructions. Determine your role from the explicit standing assignment and permanent worktree, not the current issue branch name.

GitHub Issues are the authoritative source of implementation assignments. The original functional specifications define business requirements, not permission to implement entire subsystems autonomously.

The project owner authorizes automatic assignment through `scripts/assign-issue.sh`. A successful dispatcher claim is explicit authorization for that individual issue. This policy supersedes conflicting older scheduling, assignment and branch rules. The planning agent and the Architect have the separate standing mandates in section 11.

## 2. Automatic issue-driven development

Each implementation role may have **at most one issue in active implementation (`status:in-progress`)** at a time. Any number of genuinely submitted issues in `status:review` may remain open while the agent works on a different, independent issue. A review does not block dispatch. A blocked issue is not active implementation once work is safely checkpointed and the status is recorded.

When a role is idle, inspect actionable review corrections before new work. If the role owns an outstanding correction and has no active issue, resume it with `./scripts/assign-issue.sh <role> <issue-number> --resume`; no Planning or owner authorization is required. Otherwise run the authorized dispatcher from the repository root in your own worktree:

```bash
./scripts/assign-issue.sh <role> --next
```

Replace `<role>` with `core`, `ui`, `qa`, `finance`, `logistics`, `manufacturing`, `operations` or `integration`. The owner may also dispatch a specific issue with `./scripts/assign-issue.sh <role> <number>`; a dry run is not an assignment. The dispatcher is the sole routine claim mechanism. Never independently change a ready issue to in-progress, or race another session to claim it. Use one live implementation session per role, and the same shared local Git repository for dispatch; the lock is not distributed.

`--resume` is the dispatcher-only transition for an actionable correction on an existing `status:review` issue. It requires the role-owned open leaf, an empty active slot, resolved native dependencies, a clean checkout and no conflicting claim. Before invoking it, the author verifies exact-head requested changes remain outstanding and no reviewer is actively working the same PR. The dispatcher resumes the existing branch/PR when recoverable; for a merged PR it creates a correction branch from freshly fetched `origin/master`, and for a closed-unmerged PR it first recovers the PR head before considering a fresh branch. A fresh fallback requires `--fresh --evidence TEXT` documenting the unavailable commit SHA and established outstanding scope. If acceptance is already satisfied in `origin/master` and no implementation branch/open PR remains, `--complete --evidence TEXT` records the integrated SHA and reconciles the issue as completed. The dispatcher never creates a duplicate issue or PR, rewrites history, force-pushes or changes master. An ambiguous, blocked or unrecoverable correction remains unclaimed and does not prevent `--next` for unrelated ready work.

For each successful assignment:

1. Read the issue, acceptance criteria, comments and cited specifications. Check prerequisites and pending PRs only as needed to verify integration, ownership and file conflicts; the Ready label alone is not proof.
2. Verify prerequisite functionality is integrated in master and the issue does not depend on or materially conflict with unmerged work.
3. For a new issue, create its branch from verified `origin/master`; for a review correction, use `--resume` to recover/update the existing PR branch, recover a closed PR head, or create a history-preserving correction branch from the latest `origin/master` when the prior PR was merged or its closed-unmerged commits are unavailable and scope is evidenced. Implement only the authorized scope, add relevant tests/docs and update the existing PR or publish one correction PR as applicable.
4. After committing and pushing all implementation changes on the issue branch, publish the PR, link it and transition to `status:review`. Confirm a clean worktree, return to `feature/<agent>` (QA: `feature/qa`), then run `./scripts/sync-worktrees.sh --current` to fetch `origin/master` and fast-forward the home branch where possible. Immediately request another independent ready issue; do not wait for outstanding PRs to merge. Never build the next issue on the unmerged PR branch. If no ready issue exists, remain on the home branch with a clean working tree.
5. Continue through the dispatcher until no independent ready work remains, a safety or permissions problem occurs, or the owner requests a pause.

For step 4, “request another independent issue” means after checking for an actionable correction on the role's own review issues. Resume such a correction through `--resume` before claiming new work; a blocked correction leaves the slot free for `--next`.

A correction eligible for `--resume` is available work even if no issue is labeled `status:ready`; report the role idle only when neither an eligible correction nor a ready issue remains.

If the dispatcher reports an existing in-progress issue, inspect and resume that issue rather than claiming another. If no eligible review correction or ready issue exists, report that the role is idle and end the session; do not busy-poll or invent work. If a correction is blocked, preserve it and do not occupy the active slot; use `--next` for unrelated ready work. Record exact blockers and use `status:blocked` when safe to release an active slot. If assignment/status updates fail or are uncertain, stop and reconcile them before claiming another issue.

For routine repository, issue, label, comment and pull-request metadata, use GitHub REST through `gh api` when a higher-level CLI command unnecessarily requires broader GraphQL OAuth scopes. Do not request broader credentials for operations supported by REST. Fetch current metadata first, preserve existing text and PATCH only the intended field, then GET-verify the result; record individual failures and continue independent operations.

Report discovered defects, requirements, ambiguity and scope changes via GitHub. Do not implement unsolicited changes. No application edits without a valid assignment. Reviewing another PR is a bounded task and does not authorize implementation changes; actionable feedback on your own assigned issue may be resumed through `--resume` under the checks above.

## 3. Issue size and complexity

Implementation issues should normally require between 100 and 750 lines of production code, with an upper planning limit of 1,000 lines.

Production code includes Java, SQL, HTML, CSS, JavaScript and application configuration.

- Estimate test code and documentation separately.
- Do not sacrifice readability, correctness, testing or documentation to satisfy the line-count target.
- Do not artificially inflate or compress source code.
- If the required scope exceeds the planning limit, request that the planning agent split the issue or obtain an explicit exception from the project owner.
- Report actual production and test code additions and deletions in the pull request.

## 4. Mandatory Git branch and worktree policy

Each implementation agent operates in its own permanent linked Git worktree (macOS) or independent checkout (Linux/Docker), with a permanent home branch `feature/<agent>`: `feature/core`, `feature/ui`, `feature/qa`, `feature/finance`, `feature/logistics`, `feature/manufacturing`, `feature/operations` or `feature/integration`. Home branches are parking branches, not implementation branches. Worktree directories are permanent; implementation branches are issue-specific. For each new independent issue, fetch and branch from the latest verified `origin/master` (or an owner-designated verified commit):

`issue/<number>-<short-description>`

For example, `issue/134-stock-reservation-expiry`. Resume the existing branch when returning to an issue. Do not reuse the previous issue branch or base a new issue on an outstanding PR. Preserve any existing unique home-branch commits until the owner reconciles them with the backlog; skip divergent/ahead homes without resetting or merging them. Planning uses its dedicated `feature/planning` branch for planning documents and tools; the Architect parks on `feature/architect` and works on `architecture/<short-slug>` branches; review-only checkouts need not create an implementation branch.

Before switching branches, committing, merging or pushing, verify the repository, role, worktree, current branch and target. Before dispatching or switching, preserve all previous work, ensure its PR or checkpoint is published when applicable, stop builds or processes that edit the checkout, and ensure the worktree is clean. Do not discard work to satisfy this condition.

- Commit regularly, stage only relevant paths, and explicitly push only the corresponding authorized remote branch. The dispatcher authorizes issue-only pushes and PR creation.
- Never commit or push directly to master, merge your own PR, force-push, rewrite published history, switch to another agent's branch or modify another agent's worktree.
- Never delete branches/worktrees or discard committed or uncommitted changes without explicit authorization. Do not commit credentials, databases, generated reports or local IDE settings.
- Synchronization uses `origin/master`, never local `master`, and fast-forwards only. It never creates merge commits. Automatic synchronization skips active issue branches; compatibility updates on existing issue branches need owner coordination when a fast-forward is impossible. Never merge unrelated feature or issue branches to obtain missing functionality.
- Run applicable tests before publishing changes. Keep the previous PR branch intact and available for review corrections.

Integration into master is exclusively the responsibility of the project owner.

## 5. Implementation requirements

Preserve all original technical requirements, including:

- Java 25.
- Spring Boot.
- Maven multi-module architecture.
- Java Platform Module System (JPMS).
- File-based H2 database.
- Existing persistence and database migration conventions.
- Thymeleaf and Bootstrap.
- Comprehensive unit, integration and regression tests.
- Javadoc and supporting documentation.
- AI-generated educational provenance.
- Existing module and file ownership boundaries.

Use the project's existing dependencies, conventions and published contracts.

Do not introduce unnecessary frameworks, dependencies or architectural abstractions.

Do not invent substitute implementations for missing upstream functionality.

If a dependency is unavailable, report the issue as blocked rather than implementing a competing solution.

## 6. Educational purpose

KitchenSink ERP is an entirely AI-generated educational application for an advanced Java Design Patterns and AI-assisted refactoring course.

It is not production software.

Implement correct, understandable and maintainable functionality, but do not prematurely apply sophisticated design patterns or eliminate natural duplication.

- Do not deliberately introduce defects.
- Do not deliberately introduce artificial code smells.
- Do not perform unrelated refactoring.
- Do not introduce Gang of Four design patterns merely because they might improve the current implementation.
- Preserve legitimate opportunities for subsequent course exercises.
- Distinguish behavioral defects from potential design improvements.
- Keep instructor-only design observations separate from student-facing materials.

The objective is a substantial, functioning and thoroughly tested application that students can subsequently improve.

## 7. Testing and verification

Every implementation issue must include appropriate behavioral regression tests.

- Test observable behavior rather than internal implementation structure.
- Preserve all existing valid tests.
- Test relevant boundary conditions and exceptional paths.
- Use deterministic test data and controlled time sources.
- Verify transaction consistency, concurrency and idempotency where relevant.
- Run the smallest focused tests or module verification that reasonably covers the change. Do not run `clean` or the full reactor routinely.
- Full-reactor verification is owned by Integration and CI, not a prerequisite for every implementation PR. Run it when a change affects shared foundation types, Maven/JPMS configuration, application infrastructure, cross-module contracts, migrations, startup or distribution, or when Integration/CI requires it. Coordinate resource-intensive builds.
- Preserve all existing coverage requirements and release gates.
- Never disable, delete or weaken tests to obtain a successful build.
- Never change expected results merely to accommodate an incorrect implementation.
- Report actual test results, including failures and skipped checks.
- Distinguish pre-existing failures from failures introduced by the assigned issue.

Compilation alone does not establish that an issue has been completed.

## 8. Pull request, review and continuation policy

Before submitting an implementation pull request, verify the issue's acceptance criteria, review the diff, commit and push only the issue branch, and create or update a PR targeting master. Link the issue; use `Closes #<number>` only when the PR resolves it, otherwise use a non-closing reference. Keep the PR concise: summarize the change, acceptance evidence, tests actually run and results, plus outstanding checks or limitations. After committing and pushing all issue changes, publish and link the verified PR, set `status:review`, confirm the worktree is clean, return to the permanent `feature/<agent>` home branch and run `./scripts/sync-worktrees.sh --current`. Immediately request the next independent ready issue through the dispatcher; do not wait for full CI, review or merge. If none is ready, stay on the clean home branch. Do not mark unfinished work ready to evade the active slot.

In this handoff, “immediately request” means after checking for actionable corrections; resume an eligible correction through `--resume` before using `--next`, even when the ready queue is empty.

Never approve or merge your own PR. Do not close an implementation issue merely because a PR was submitted; closure normally follows verified merge into master. The only dispatcher exception is `--complete --evidence TEXT` when acceptance is already satisfied in integrated `origin/master` and no implementation branch/open PR remains; record the exact verified SHA and evidence. A completed review-only task may be resolved through the owner/reviewer process without an unnecessary PR.

Review corrections: monitor outstanding PRs at safe checkpoints and before requesting more work. If another issue is in progress, do not edit both branches concurrently; finish it or safely checkpoint it and release its active slot first. When the slot is empty, resume an actionable correction with `./scripts/assign-issue.sh <role> <issue-number> --resume`; Planning or owner authorization is not required. The dispatcher verifies issue ownership/status, native dependencies, a clean checkout, branch/worktree safety and linked PR history. It reuses an open PR's recoverable branch, starts merged-PR corrections from freshly fetched `origin/master`, and attempts recovery of a closed-unmerged PR head before any fresh fallback. `--fresh --evidence TEXT` is required only when that head is unavailable and outstanding scope is established; `--complete --evidence TEXT` is allowed only when acceptance is already satisfied in master and no implementation branch/open PR remains. It preserves previous history, creates no duplicate issue/open PR, and never changes master. A blocked or unrecoverable correction does not prevent unrelated ready work. Do not close or abandon existing PRs merely to free capacity.

## 9. Independent quality assurance

Quality assurance must remain independent of application implementation.

QA agents may investigate dispatched issues, review assigned pull requests, add independent regression tests and verify defect corrections. A review-only task records findings and tested SHAs in GitHub and does not require a separate implementation PR. Keep known-failing reproductions on isolated branches or draft PRs with non-closing references; coordinate their fixes before integration.

- Record confirmed defects with reproducible evidence.
- Reference the exact implementation commit being tested.
- Distinguish confirmed defects from suspected defects and specification ambiguities.
- Create failing regression tests where appropriate.
- Keep known-failing reproductions separate from passing regression additions.
- Do not integrate known-failing tests into master without their corresponding corrections.
- Do not silently correct business logic while acting as an independent QA agent.
- Verify reported fixes independently before declaring them resolved.
- Record potential design pattern exercises separately from behavioral defects.

## 10. Integration and master branch protection

Master represents the stable, verified application baseline.

The integration agent may review pull requests, investigate integration problems, verify compatibility and prepare explicitly assigned integration changes.

Only the project owner may approve integration into master.

Pay particular attention to:

- Maven reactor configuration.
- JPMS module boundaries.
- Spring application wiring.
- Database migration ordering and compatibility.
- Shared public APIs.
- Cross-module transactional consistency.
- Thymeleaf fragments and shared UI resources.
- Complete regression verification.

Do not merge all feature branches indiscriminately.

Do not bypass required verification or branch protection rules.

## 11. Agent coordination and planning mandate

GitHub Issues and pull requests are the primary communication and progress-tracking mechanisms. Record progress, dependencies, blockers, contract proposals, scope changes, test evidence, review findings, defects and integration readiness there. Do not assume another agent has access to your conversation or local uncommitted changes.

The planning agent has a permanent owner-authorized assignment to maintain the backlog in `kitchensink-planning` on `feature/planning`. It may analyze committed code and branches, publish approved planning work packages, classify issues, maintain dependency relationships, split oversized tasks and update readiness. It may edit planning documentation and tools and publish its own planning branch; it must not implement application code or merge master. The one-active-implementation-issue rule does not apply to this standing planning assignment.

Planning keeps five to ten independent ready issues per implementation role where possible. Do not mark an issue ready until actual prerequisites are integrated and foreseeable overlapping work is resolved. Preserve current in-progress and review claims. Pending PRs are not integrated dependencies. Planning should inspect pending PRs before marking overlapping work ready. The dispatcher safely handles an author's review-correction transition; Planning does not grant permission for that routine lifecycle change. Coordinate other dispatch-sensitive mutations and do not overwrite active claims.

The Architect has a permanent owner-authorized assignment to turn the owner's new overall requirements into approved specifications, following `specs/agents/00-architect.md`. It works in `kitchensink-architect` and may edit `specs/requirements/`, the functional and architectural specifications and `docs/decisions/`, and publish PRs for its `architecture/*` branches. The owner accepts a requirement by merging its PR; the Architect then opens one handoff issue, and Planning decomposes it into work packages. The Architect must not implement application code, create implementation issues, change readiness or merge master. It does not use the dispatcher, and the one-active-implementation-issue rule does not apply to it.

Implementation agents claim work only through `scripts/assign-issue.sh`; the planner does not need to manually distribute every issue. QA and Integration may receive bounded review assignments through owner-approved coordination. The owner alone merges into master.

## 12. Instruction precedence

This policy supersedes older instructions permitting direct development on master, unrestricted subsystem implementation, automatic continuation through module queues without a dispatcher claim, independent manual claims, uncontrolled scope expansion, indiscriminate merging, or automatic approval/merging of an agent's own work. It also supersedes older instructions requiring a manual assignment for every task, stopping permanently after a submitted PR, or waiting for previous issues to close before obtaining independent work.

Apply the same rules in `AGENTS.md`, `.github/copilot-instructions.md`, `.junie/AGENTS.md` if present, nested instructions, role specifications, dispatcher-generated prompts and agent startup prompts. Original business requirements, architecture, educational purpose, testing standards and release gates remain in force.

**One active implementation issue per role. One branch and PR per issue. Independent new work may proceed while earlier PRs are under review. Only the owner merges master.**

13. ## Automatic synchronization with master

Agents are responsible for their own checkout lifecycle. Use `scripts/sync-worktrees.sh` as the single synchronization implementation; `scripts/fast-forward.sh` delegates to it for compatibility.

A preserved home branch can still contain an obsolete synchronization script. Fetch `origin/master` first and read its current operating instructions. Never execute a home-branch synchronization script unless its blob matches `origin/master:scripts/sync-worktrees.sh`. When it differs, run the integrated implementation from a temporary file outside the checkout, while remaining in your own home worktree:

```bash
git fetch origin refs/heads/master:refs/remotes/origin/master &&
(
    set -e
    sync_script=$(mktemp)
    trap 'rm -f -- "$sync_script"' EXIT
    git show origin/master:scripts/sync-worktrees.sh > "$sync_script"
    bash "$sync_script" --current
)
```

This executes the single canonical implementation without changing tracked files or unique home commits. Do not repair another checkout or run a legacy script to obtain the newer script.

After an issue is committed, pushed, submitted as a PR and changed to `status:review`:

1. Verify the repository, role, branch and clean working tree; stop processes that edit the checkout.
2. Switch to the permanent `feature/<agent>` home branch. Preserve the issue branch for corrections. If a home branch is missing, create it from `origin/master` only after fetching; never recreate or overwrite an existing home branch.
3. Run `./scripts/sync-worktrees.sh --current`: fetch `origin/master` and fast-forward the home branch where possible. Ahead/divergent homes are preserved and reported; never reset them to make synchronization succeed.
4. Check pending review corrections, then immediately run the dispatcher for another independent issue. Do not wait for outstanding PRs to merge. If no ready issue exists, remain parked on the home branch with a clean working tree.

An eligible correction is available work even if no issue is labeled `status:ready`; resume it before reporting the role idle. A blocked or unrecoverable correction leaves the active slot free for `--next`.

For each new issue, fetch origin and create `issue/<number>-<description>` directly from the latest verified `origin/master`, regardless of the home branch tip. For active work or a review correction, inspect assignment comments, linked PR state, local/remote refs and recorded PR heads. Reuse an open PR branch, recover a closed-unmerged PR head, or create a history-preserving correction branch from latest master for merged/unrecoverable work as authorized by `--resume`; never create a second issue or duplicate open PR. An existing in-progress assignment takes precedence over a new claim. If ownership or recovery is uncertain, preserve everything and do not transition the issue; use `--next` for unrelated ready work when a correction remains blocked.

Synchronization never merges agent work into master, creates merge commits, force-pushes, hard-resets or switches branches. It skips dirty worktrees, active issue branches, detached/unrecognized branches and divergent/ahead homes. `origin/master` is the authoritative integrated branch. Planning's independent `feature/planning` branch and unpublished work are always excluded; synchronize planning only by a safe fast-forward at a clean checkpoint, otherwise preserve it for owner coordination without a merge or history rewrite. The Architect's `feature/architect` home synchronizes like an implementation home; its `architecture/*` working branches are skipped.

With no arguments, synchronization discovers registered linked worktrees rather than assuming sibling names. Independent Linux/Docker clones use `--current` or explicit checkout paths. Dispatch remains serialized through the shared Git-directory lock: independent clones must use one owner-controlled dispatcher or a shared dispatcher checkout; clone-local locks do not prevent competing claims across containers.

Do not automatically update submitted PRs because master advanced. Automatic synchronization leaves all issue branches untouched; if compatibility/review requires updating an existing issue, coordinate with the owner, preserve published history and rerun appropriate tests. No merge commit or forced rewrite is authorized by synchronization.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
