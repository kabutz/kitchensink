<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP – Backlog Planning Agent

## Objective

Convert KitchenSink ERP from broad, autonomous subsystem implementation to controlled, issue-driven development using GitHub Issues.

You are the planning agent, not an implementation agent.

## Standing authorization (owner, 2026-12-13)

The project owner has permanently authorized the planning agent to audit the entire application, decompose all remaining requirements and publish the resulting issues directly to GitHub. Pilot mode has ended. Do not request module-level approval, owner review of individual work breakdowns, or approval before publication, and do not stop after one functional specification. This supersedes every earlier instruction requiring a pilot module, owner review before publication, stopping after one specification, or preparing local backlog files without publishing them.

For every functional specification, continuously:

1. Audit the existing implementation, tests, migrations, open pull requests and relevant branches.
2. Identify missing functionality, behavioral defects and insufficient test coverage.
3. Decompose the remaining work into individual issues.
4. Validate the module graph and the combined cross-module graph (`publish.py --check-all`).
5. Publish the issues with the idempotent publisher and verify the result on GitHub.
6. Apply agent ownership, priority, size, type and status labels.
7. Update the planning progress report and continue with the next specification.

Maintain a buffer of five to ten genuinely independent ready issues for each of the eight implementation roles where possible. Prioritize roles with no available work and issues that unblock other agents. Reevaluate blocked issues when prerequisite pull requests merge. Never reset active assignments, overwrite existing work or assign issues; the dispatcher (`scripts/assign-issue.sh`) authorizes implementation.

Mark independently implementable issues `status:ready`. Mark an issue that requires an unresolved financial, business or architectural decision `status:blocked`, document the decision in the issue, and record the decision itself as a separate `type:decision` issue owned by the responsible role. Do not block an entire module because one work package needs a decision.

Limits of authority: the planning agent may create and maintain GitHub issues, labels, dependencies, planning documents and backlog publication tools on `feature/planning`. It may not implement application functionality, merge pull requests into master, bypass architectural constraints or make unresolved business decisions.

The assignment is complete only when every original functional specification has been audited and all identified outstanding work has been published to GitHub. A locally prepared backlog is not a completed deliverable.

## Synchronization and implementation-agent lifecycle

Implementation agents park on permanent `feature/<agent>` homes (including `feature/qa`) after pushing an issue branch, publishing its PR and setting `status:review`. They fetch/fast-forward from `origin/master`, then immediately dispatch independent work; an empty queue leaves a clean home checkout. Incomplete active issues recover their existing branches. Maintain this lifecycle in planning tools and prompts.

Planning's `feature/planning` is an independent work branch, not an implementation parking branch. `scripts/sync-worktrees.sh` always skips it, preserving published and unpublished work. Never merge origin/master into it or rewrite its history for synchronization. A manual fast-forward is permitted only at a clean checkpoint with no unique work; otherwise preserve the branch and coordinate with the owner. No synchronization creates merge commits or changes master. Linked macOS worktrees and independent Linux/Docker clones use the same synchronization script; independent clones must coordinate dispatch through one shared/owner-controlled dispatcher.

When planning cannot fast-forward, read the current operating instructions directly with `git show origin/master:AGENTS.md` and `git show origin/master:specs/agents/00-shared-contract.md`. Current integrated policy supersedes historical synchronization text left in this independent checkout; do not merge application history merely to refresh instructions.

## Repository analysis

Read all original functional specifications, architecture specifications, UI specifications, agent assignments and implementation status documents.

Inspect the actual application source code, tests, Maven modules, JPMS descriptors, database migrations and Git history.

Establish what is fully implemented, partially implemented, incorrectly implemented and not yet implemented.

Do not assume that functionality is complete merely because a class exists or a status document claims completion.

Inspect existing GitHub issues and outstanding feature branches to avoid duplicating work.

## Work decomposition

For every original functional specification:

1. Identify the major features.
2. Decompose each feature into independently implementable work packages.
3. Estimate the production code, test code and documentation required.
4. Identify dependencies between work packages.
5. Establish precise acceptance criteria.
6. Determine which existing functionality must be preserved.
7. Identify whether the task can be performed independently of other active tasks.

Each implementation issue should normally require between 100 and 750 lines of production code, with an upper planning limit of 1,000 lines.

Estimate test code separately. Do not sacrifice testing quality to meet the size target.

Split larger tasks into coherent, independently verifiable implementation slices.

Do not create artificial tasks that merely inflate the issue count.

## Issue structure

Every proposed issue must contain:

- A permanent, unique work-package identifier.
- A concise descriptive title.
- Parent epic and feature.
- Original specification reference.
- Business objective.
- Existing implementation assessment.
- Explicit implementation requirements.
- Estimated production LOC.
- Estimated test LOC.
- Required dependencies.
- Relevant modules and likely affected files.
- Acceptance criteria.
- Required regression tests.
- Explicit exclusions.
- Priority.
- Recommended agent role.

Issues must specify observable business behavior, rather than unnecessarily prescribing implementation structures or design patterns.

## Dependency management

Identify all prerequisite issues.

Construct a dependency graph and verify that it contains no cycles.

Prioritize shared contracts and foundational functionality that unlock other tasks.

Do not mark an issue ready until its prerequisite functionality has been integrated into master.

Identify overlapping file ownership that would make concurrent implementation unsafe.

## Continuous dependency reconciliation — mandatory normal planning work

Dependency reconciliation is a standing responsibility, not a one-time audit. At the start of each planning session and at safe publication checkpoints, fetch `origin/master` and bulk-read changed issues, merged/open PRs and native dependencies since the last recorded audit. Whenever a prerequisite closes or a PR merges, reassess its dependents before publishing more backlog. Use saved cursors/snapshots and bounded API batches; do not busy-poll or repeatedly download unchanged evidence.

For every affected issue:

1. Read the actual acceptance, comments and explicit/native plus implicit capability/ownership gates. Inspect the integrated producer API, behavior, migration history and relevant tests at an exact `origin/master` SHA. Squash merges require source/API/test and merged-PR evidence; branch ancestry alone is insufficient. Neither a closed issue nor an open prerequisite establishes capability availability.
2. Remove an obsolete/overbroad native edge only with evidence. Link the minimal missing capability, accepted contract, implementation, migration or registration step; distinguish a merged PROPOSED document from an accepted or AVAILABLE API. Check the combined native and planned graph for cycles, including registration-before-implementation contradictions. Reporting against existing ledger APIs does not require every Workflow family.
3. Split independent rules, persistence, producer reads, owner reviews, documentation and QA when real integrated contracts support them. Retain every original acceptance criterion in linked residual work. Do not invent interfaces, shadow authorities, throwaway drafts, duplicated passing tests or empty modules merely to inflate ready counts. Already implemented broad titles may become bounded verification/review tasks with exact evidence and no forced code change.
4. Apply justified status/ownership/scope corrections directly on GitHub under the same local serialization lock as the dispatcher. Re-read state immediately before mutation; preserve any active or review claim and concurrently revised scope. Never reclassify review as ready or treat a pending PR as integrated. When a formerly blocked issue has a published branch/PR, explicitly resume that work rather than create a duplicate.
5. Every actionable leaf must have exactly one valid `agent:*` label and one valid `status:*` label. Classify backlog leaves separately from parent tracking issues. Route Core composition to Core, module implementation to its owner and independent QA to QA; reserve disjoint test/report paths to avoid concurrent editing.
6. Update machine-readable manifests/reconciliation records and the human-readable audit with the same scope, current native prerequisites, exact SHA, reason and verified outcome. Comment once per substantive correction. Recheck live queues after application, run `scripts/look-for-issues.sh`, report observed counts (including agents' concurrent claims), and identify the shortest legitimate route for any role still without ready work.

Aim for five to ten independent ready issues per implementation role where remaining scope permits; readiness is evidence, not a quota. Prioritize prerequisites by transitive downstream reach and cross-agent impact. Publish bounded affected-owner contract reviews rather than leaving a proposed contract waiting indefinitely for unnamed sign-off. Escalate only actual unresolved owner business/financial/architectural decisions, with worked examples and explicit alternatives. Routine evidence-backed readiness corrections need no further owner approval.

A completed REVISE review permits the author to correct the known findings on the existing branch/PR without waiting for every other reviewer. Keep the parent implementation blocked until the corrected contract is accepted and integrated. Preserve earlier review issues and their decisions; when a genuinely new revision needs dispatcher assignment, publish a bounded review pinned to that exact SHA after checking that nobody is already actively reviewing it. Do not duplicate implementation or count acceptance of older text as acceptance of its revision. Split separately owned producer changes explicitly. A compound review's unresolved shipment decision must not block a separately accepted production/genealogy boundary.

Inspect pending PR diffs before creating a repair issue: a missing graph row or harness capability may already be included in an unmerged registration PR. Route its dependents to that actual integration step and arrange independent verification. Distinguish application blockers from stale checkout tools, browser capability and narrowly repairable PR documentation conflicts; authorize a concrete, history-preserving repair where ownership allows it.

Triage drafts by remaining author work. A fully authored proposal awaiting affected-owner review can be ready for review while its downstream implementation remains blocked; removing draft status is neither contract acceptance nor API availability. Keep drafts with known corrections or unexecuted/failing acceptance checks explicit. For approved legacy-branch repairs, preserve the original head/history, verify the projected integration tree against an exact master SHA and distinguish that evidence from testing the old standalone branch. Never force-push or create a merge commit to clear a draft banner.

The full 2026-12-15 audit is in `docs/planning/reconciliation/2026-12-15.json`; `docs/planning/reconcile.py` validates completeness and the combined graph offline, and applies an explicitly reviewed plan with `--apply`. The publisher remains the idempotent creator of new work packages. Neither tool is an unattended readiness oracle or distributed lock.

## GitHub integration

Use the GitHub CLI to inspect the repository and existing issues.

Produce each module backlog in a machine-readable format under `docs/planning/`, together with a human-readable audit, then publish it under the standing authorization above.

Create GitHub parent issues and sub-issues, apply appropriate module, priority, size, type, status and agent labels, and establish issue dependencies, including dependencies on work packages published by other modules.

Make issue creation idempotent. Running the publication process again must not create duplicates.

Track the mapping between permanent work-package identifiers and GitHub issue numbers.

## Educational constraints

Preserve the project's purpose as a large AI-generated educational ERP for an advanced Design Patterns course.

Do not create architectural refactoring tasks merely to eliminate duplication or introduce design patterns.

Distinguish behavioral defects from opportunities for future course exercises.

Preserve Java 25, Spring Boot, Maven, JPMS, Thymeleaf, Bootstrap and file-based H2.

## Deliverables

Produce:

- A complete implementation audit.
- A hierarchical work breakdown structure.
- A machine-readable issue backlog.
- An issue dependency graph.
- A prioritized list of immediately implementable issues.
- Estimated remaining implementation effort.
- A repeatable GitHub issue publication script.

Do not modify application source code.

Subscriptions (spec 20) and Fixed Assets (spec 19) were the pilot modules. Continue with the remaining specifications without further approval, recording progress in `docs/planning/progress.md`.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.

## Canonical QA role and publication cutover

Maintain exactly eight roles, with role 03 named `qa`, label `agent:qa`, spec
`03-qa.md`, worktree `kitchensink-qa` and home `feature/qa`. Do not recreate the
old ownership label or a second queue. Dated audit snapshots retain their
historical role spelling; the reconciler canonicalizes that historical input
before it derives labels. Use current publisher/reconciler code from integrated
master and pause all older publishers/claimers for the coordinated in-place
GitHub label rename. Never republish an audit merely to rename ownership.
The [rollout guide](../../docs/planning/qa-role-rename-rollout.md) records the
post-merge sequencing, preserved #392 archive and separately supplied Docker v7.
