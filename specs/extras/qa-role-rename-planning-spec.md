<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink — rename the QA agent from `junie-qa` to `qa`

**Owner:** Planning (migration coordination, GitHub/backlog reconciliation). **Implementation:** Integration (repository-wide tooling and documentation). **Priority:** P0. This is an authorized mechanical cross-role migration; it is not a new business feature or a change to QA's responsibilities.

## Objective and canonical identifiers

The agent role must no longer depend on which AI tool implements it. Rename the existing role, not create a ninth implementation agent. Keep its ownership, responsibilities, port, tests and existing assignments.

| Identifier | Old | New |
|---|---|---|
| Role/dispatcher argument | `junie-qa` | `qa` |
| GitHub ownership label | `agent:junie-qa` | `agent:qa` |
| Permanent parking branch | `feature/junie-qa` | `feature/qa` |
| Mac worktree directory | `kitchensink-junie-qa` | `kitchensink-qa` |
| Role specification | `specs/agents/03-junie-qa.md` | `specs/agents/03-qa.md` |
| Docker Compose service / role env | `junie-qa` | `qa` |
| Container checkout | `/workspace/kitchensink-junie-qa` | `/workspace/kitchensink-qa` |
| tmux session | `ks-junie-qa` | `ks-qa` |
| Human-readable role | Junie QA | QA |

Do not rename the Unix user `junie`, the Junie CLI/product, Docker project `kitchensink-junie`, existing QA work package IDs (including `KS-QA-*`), manufacturing Quality module, business identifiers, issue numbers, historical commits, or existing `issue/*` branches and their PRs. Keep existing role responsibilities and the QA independence rules.

## 1. Audit and coordinate the rollout

Fetch current `origin/master`. Inspect the actual repository, all tracked files, GitHub labels/issues/PRs, native dependencies, worktrees, remote refs, agent specifications and planning metadata. Identify every live dependency on the old role spelling (including case, underscore or display-name variants). Search using `git grep` and filename inspection, but do not blanket-replace historical records or unrelated Junie names.

Record the currently assigned QA issue/PR sets and statuses, active branch/checkpoint, pending reviews and old home-branch history. In particular inspect issue #392 and unpublished commit `49e844b` if still relevant. Verify that every outstanding QA change is recoverable; archive unique history without asserting that archived work was integrated. Do not lose or duplicate work.

Planning owns coordination and publishes a high-priority implementation issue for Integration, authorizing mechanical edits across all role specifications and infrastructure. Follow the normal PR workflow; owner alone merges. Plan a short cutover with QA stopped on both machines and other agents/planner paused from claiming or publishing affected issue labels until the new mapping is live. Checkpoint other agents rather than discarding work or unnecessarily restarting their containers.

## 2. Make repository code and documentation consistent

Update the root `AGENTS.md`, shared contract, role specifications, planning instructions, README and developer docs, relevant `.github`/IDE/agent instructions, role lists/enums/JSON schemas and all scripts/tests. Rename the role specification using Git, retaining its contents except necessary identifier updates.

Inspect at least `scripts/assign-issue.sh`, `scripts/look-for-issues.sh`, `scripts/sync-worktrees.sh`, `scripts/launch-junie-agents.sh` and any other launch, setup, status, home-branch, checkpoint, validation, publish and planning scripts that actually exist. Update `docs/planning` and issue-publishing/mapping code, including role keys, so that future issues use `agent:qa` and no automation recreates `agent:junie-qa`. Update script help, role-to-spec/branch/worktree maps, defaults, fixtures and tests. Retain the existing eight implementation roles. Preserve the normal home-branch lifecycle, targeted test policy, no Copilot automation, no direct pushes to master and dispatcher safety rules.

If a brief backwards-compatibility transition is necessary, canonicalize the old alias to `qa` before looking up locks, labels, branches or issue ownership; never create two assignment queues. Prefer explicit rejection with migration guidance after cutover. Historical text and intentional migration identifiers may remain, but enumerate and justify them.

## 3. Migrate GitHub ownership without replacing issues

After the repository change is merged, coordinate the label cutover while old claimers/publishers are stopped. If `agent:qa` does not exist, rename the existing `agent:junie-qa` label in place (for example via `gh label edit agent:junie-qa --name agent:qa --repo kabutz/kitchensink`). This retains its association with issues and PRs. If both labels already exist, reconcile the union of affected issues/PRs, preserve their status/priority/type/dependencies, remove duplicate ownership and retire the old label only after verifying the migration. Account for open and closed items and API pagination. No issue recreation, blanket relabeling to ready, or status resets. Preserve native dependency links and issue/PR identities. Update planning mapping and publish state consistently; ensure no stale planner process reintroduces the old label.

## 4. Migrate home branches and Mac worktree safely

Stop the old QA session. Inspect local and remote `feature/junie-qa`, any active issue branch, dirty files and unpublished commits. Archive/recover valuable work and verify the archive exists remotely before retiring any reference. If history has not been reconciled, ask the owner before destructive actions. Create the canonical `feature/qa` parking branch from the latest integrated `origin/master` once the legacy history is safely preserved. Do not blindly rename a divergent branch into the new parking branch or force-push. Preserve `feature/planning` and all other agents' refs. Check PR bases/heads before deleting any old remote home branch; keep it temporarily if needed and document why. The owner performs or authorizes any remote retirement. No direct update to master.

Move the existing linked Mac worktree using `git worktree move` where supported, rather than deleting it or cloning over unpublished work; reconcile its local home branch and upstream tracking. Verify `git worktree list`, clean checkout, branch identity and `origin/master` ancestry. Do not modify an active issue branch merely to park the agent. Update local launch/IDE instructions to use `kitchensink-qa` and `feature/qa`.

## 5. Coordinate Docker v7 (supplied separately)

The host package is being updated separately: canonical service/role `qa`, spec `03-qa.md`, session `ks-qa`, checkout `/workspace/kitchensink-qa`, and `./farm.sh run qa`. Keep the old physical workspace and Maven volume identifiers as intentional migration compatibility keys; do not delete, recreate or share them between old and new QA services. The one-time `./farm.sh rename-qa` saves the file-based JetBrains login before retiring only the old container. Preserve the latest tmux-first reattachment behavior, account selection, encrypted credentials, Playwright support and all seven other agent services. Do not copy secrets into Git or Docker images. The owner installs and runs the supplied host migration; do not overwrite or invent a parallel Docker package in the repository. Coordinate any repo-owned Docker copies or deployment documentation with v7.

## 6. Verify before declaring completion

- Exactly eight implementation roles; only `qa` is dispatchable for QA. The role points to `03-qa.md` and the canonical parking branch.
- GitHub item IDs assigned to QA before the migration equal those assigned afterwards, subject only to separately documented legitimate changes. No old or duplicate ownership labels on actionable issues; statuses/dependencies unchanged by the rename.
- `scripts/look-for-issues.sh` shows one `qa` row, and `scripts/assign-issue.sh qa --next --dry-run` (or its documented non-mutating equivalent) uses the correct queue without claiming work.
- Validate Mac launcher dry-run, worktree synchronization and role-to-spec lookup. Run targeted script tests for invalid roles, duplicate claims, old-name rejection/alias behavior and no mutation of other agents or master.
- Audit remaining old strings in active files and GitHub labels/refs. Report intentional compatibility keys, historical text and any old branches still retained for recovery, rather than deleting evidence.
- Report the exact cutover steps performed, PR/issue IDs, before/after counts, archive refs, verification commands/results, and any owner action still required. Once the owner has merged and approved the coordinated cutover, update GitHub labels/planning records directly and allow QA to resume normal continuous issue processing. Do not stop at an advisory report.
