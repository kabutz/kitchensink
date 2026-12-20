<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Issue-driven agent specifications (v7)

This pack defines the eight implementation roles and their shared contract. It does not replace the numbered functional specifications or UI design assets. Planning maintains the ready backlog; each agent obtains its next issue through the shared dispatcher.

## Migration (owner)

1. Pause the old agent sessions. Review and preserve existing uncommitted changes and commits on existing `feature/*` home branches. Do not reset or discard them. Let the planning agent reconcile implemented/unmerged work with the new backlog. Integrate only reviewed, verified slices.
2. Copy `specs/agents/` into the repository, replacing the eight named role files and `00-shared-contract.md`. The canonical QA role file is `03-qa.md`; preserve and reconcile legacy role files through the coordinated rename in [the rollout guide](../../docs/planning/qa-role-rename-rollout.md). Update any old agent README or startup prompts that refer to the former contract/filename.
3. Keep root, IDE and agent-specific instructions consistent with the shared contract. Submit policy changes through a PR; only the project owner merges to master. Do not restart old open-ended prompts.
4. Install/authenticate `gh` if required (`gh auth login`, `gh auth status`); do not put tokens in the repo. Configure GitHub project statuses/labels and branch protection as appropriate. The pack does not create GitHub issues, labels or CI workflows.
5. Implementation agents obtain one active leaf issue at a time using `./scripts/assign-issue.sh <role> --next`. Before new work, inspect actionable feedback on their own issues; with an empty slot, resume an eligible correction using `./scripts/assign-issue.sh <role> <issue-number> --resume`. No Planning or owner authorization is required. The dispatcher updates an existing open PR branch, starts merged-PR corrections from current `origin/master`, and attempts recovery of closed-unmerged PR heads. A fresh fallback requires `--fresh --evidence TEXT` after the missing head and established scope are recorded; acceptance already satisfied in master may be reconciled with `--complete --evidence TEXT`. It preserves history and never creates duplicate PRs/issues or changes master. A blocked correction does not prevent unrelated ready work.
6. Commit/push the issue branch and submit the PR after appropriate targeted verification, set `status:review`, then return to permanent home `feature/<agent>` (`feature/qa` for QA). Run `./scripts/sync-worktrees.sh --current` to fetch/fast-forward from `origin/master`, inspect for actionable corrections, and only then request independent work. If no eligible correction or ready issue exists, remain on the clean home branch. Homes are parking branches, not implementation branches; do not wait for full CI, owner approval or merge before requesting another independent ready issue. Integration and CI own full-reactor verification. Only the owner merges to master.

## Role files

| Role | File | Worktree | Port |
|---|---|---|---|
| Core | 01-core-commercial.md | kitchensink-core | 8080 |
| UI | 02-ui.md | kitchensink-ui | 8081 |
| QA | 03-qa.md | kitchensink-qa | 8082 |
| Finance | 04-finance.md | kitchensink-finance | 8083 |
| Logistics | 05-logistics.md | kitchensink-logistics | 8084 |
| Manufacturing | 06-manufacturing.md | kitchensink-manufacturing | 8085 |
| Operations | 07-operations.md | kitchensink-operations | 8086 |
| Integration | 08-integration.md | kitchensink-integration | 8087 |

## Standing roles

These two roles have no `agent:*` label, queue or port, and are excluded from the dispatcher and launcher.

| Role | File | Worktree | Purpose |
|---|---|---|---|
| Planning | 09-planning.md | kitchensink-planning | Decomposes accepted requirements into ready issues |
| Architect | 00-architect.md | kitchensink-architect | Turns new owner requirements into approved specifications |

Give new overall requirements to the Architect. Create its worktree once, from the main checkout:

```bash
git fetch origin
git worktree add --no-track -b feature/architect ../kitchensink-architect origin/master
```

Then start an agent session in that worktree with:

> You are the KitchenSink ERP Architect. Read `AGENTS.md`, `specs/agents/00-shared-contract.md` and `specs/agents/00-architect.md`, then help me with this requirement: <requirement>

## Startup prompt (substitute actual role filename and issue number)

> Read `AGENTS.md`, `specs/agents/00-shared-contract.md` and `specs/agents/04-finance.md`. Before new work, inspect actionable corrections on your own issues; with an empty active slot, use `./scripts/assign-issue.sh finance <issue-number> --resume` for an eligible correction, otherwise use `./scripts/assign-issue.sh finance --next`. No Planning or owner authorization is required for a safe resume. Verify prerequisites and scope, preserve prior work, and implement only the dispatched issue in your dedicated worktree on a new issue branch from freshly fetched `origin/master` (or use dispatcher-guided open-PR reuse, merged-PR correction branching, or closed-PR-head recovery). Run focused tests, update the existing PR or publish one correction PR with acceptance and test evidence, and return the issue to `status:review`. Use an evidence-gated fresh fallback only when closed-PR commits are unavailable and scope is established; reconcile as complete only when master already satisfies acceptance and no branch/open PR remains. Then park on `feature/finance`, run `./scripts/sync-worktrees.sh --current` and check for actionable corrections before requesting new work. A blocked correction does not prevent unrelated ready work. Do not push to master.

For review tasks, explicitly identify the issue and PR, and request a review only. Example numbers are illustrative, not live issue assignments.

Synchronization never creates merge commits or changes master. It skips dirty/active issue/divergent homes and planning's independent/unpublished work. See [synchronization usage](../../README-automatic-assignment.md#safe-synchronization) for linked worktrees and independent Docker clones. Independent clones must coordinate claims through one shared/owner-controlled dispatcher; local locks are not distributed.

## Measurement convention

The 1,000 production LOC ceiling is a planning target; estimate production, tests and docs separately. This includes runtime configuration and frontend code, not just Java. Do not fragment atomic business operations merely to satisfy the number. Escalate a genuinely oversized scope for planning or an explicit exception.

## Scope and limitations

These are operating instructions, not a generated backlog or a live repository audit. Existing role ownership, technical/business requirements and full release criteria are preserved; their former execution lists are now reference maps only. Planning and the Architect are standing roles outside the dispatcher; their instructions are maintained separately in `09-planning.md` and `00-architect.md`.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.
