<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — continuous issue assignment (v7)

## Install

Use the repository's current `AGENTS.md`, `scripts/assign-issue.sh` and `specs/agents/` files as the source of truth. Keep related IDE/agent instructions and generated prompts consistent with them. Make policy changes on an authorized branch and submit a PR; only the project owner merges to master. Preserve existing issue branches and worktrees.

Use `chmod +x scripts/assign-issue.sh` if necessary. The dispatcher requires Git, authenticated GitHub CLI and jq. Run it from a KitchenSink worktree. New-work dry run: `./scripts/assign-issue.sh core --next --dry-run`. Correction dry run: `./scripts/assign-issue.sh core 123 --resume --dry-run`. Actual new claim: `./scripts/assign-issue.sh core --next`; actual correction resume: `./scripts/assign-issue.sh core 123 --resume` after confirming outstanding actionable feedback on the exact PR head. If a closed unmerged PR’s commits cannot be recovered, `--resume --fresh --evidence TEXT` records the missing head and verified scope before creating a correction branch from current `origin/master`; use `--complete --evidence TEXT` only when acceptance is already satisfied in master and no implementation branch/open PR remains.

One in-progress issue per role; any number of genuine review issues do not block an independent claim. Before new work, an agent checks for actionable feedback on its own issues and confirms no reviewer is actively working the same PR. With an empty slot, it resumes an eligible correction using `./scripts/assign-issue.sh <role> <issue-number> --resume`; no Planning or owner authorization is required. The dispatcher reuses an open PR branch, creates a correction branch from `origin/master` for merged work, or recovers a closed-unmerged PR head. Missing closed-PR commits require explicit `--fresh --evidence TEXT`; satisfied acceptance in master can be reconciled with `--complete --evidence TEXT`. No issue or duplicate PR is created; all prior history is preserved. A blocked or ambiguous correction does not prevent `--next` for unrelated ready work. Planning maintains readiness and coordinates other dispatch-sensitive changes but does not gate routine correction resumption. This is a local shared-Git-directory lock, not a distributed lock. Do not run competing claim mechanisms or multiple implementation sessions for the same role. A dispatcher does not launch agents or keep them running after a session ends.

Review-only assignments can submit evidence rather than PRs. Owner alone merges to master. The planning agent retains the standing mandate in AGENTS.md. Existing functional specs, tests and architectural constraints remain unchanged.

## Home branches and issue recovery

Every implementation role has a permanent `feature/<agent>` home branch, including `feature/qa`. These are parking branches, not implementation branches. After committing/pushing all issue changes, publishing/linking the PR and setting `status:review`, verify a clean checkout, return to the home branch, and run `./scripts/sync-worktrees.sh --current`. Inspect actionable corrections first and resume them on their existing branches; then claim the next independent ready issue. If none exists, remain on the clean home branch; outstanding PRs do not block dispatch.

For incomplete active issues or eligible review corrections, inspect assignment comments, linked PR history, exact PR heads and local/remote refs. Reuse an open PR's recoverable branch; start a merged-PR correction from freshly fetched `origin/master`; and recover closed-unmerged work from its PR head before considering an evidenced fresh fallback. Use `--resume` only for confirmed outstanding actionable feedback, not merely a pending review. A title/slug change or restarted session never authorizes a duplicate issue or PR. New issues always branch from freshly fetched `origin/master`, even if the home could not fast-forward. Preserve unique home commits and prior PR history.

## Safe synchronization

`scripts/sync-worktrees.sh` is the single synchronization implementation. `scripts/fast-forward.sh` forwards to it for compatibility. It fetches `origin/master` and fast-forwards only clean, recognized implementation homes and the Architect's `feature/architect` home. It never switches branches, creates commits, merges into master, pushes or hard-resets. It reports and skips dirty checkouts, all issue branches, detached/unrecognized branches and divergent/ahead homes. Planning's independent `feature/planning` branch and unpublished work are always preserved.

A preserved home can contain an obsolete script. Fetch first and compare the
local script's blob with `origin/master:scripts/sync-worktrees.sh` before using
these commands. If they differ, use the external temporary-file procedure in
[AGENTS.md section 13](AGENTS.md#automatic-synchronization-with-master) to execute
the integrated implementation from your own checkout. Never execute the legacy
script to obtain its replacement; preserve unique home commits.

```sh
# Discover registered linked worktrees (macOS or Linux):
./scripts/sync-worktrees.sh
# One independent Docker checkout, or the agent's own parking checkout:
./scripts/sync-worktrees.sh --current
# Owner-controlled synchronization of independent clones:
./scripts/sync-worktrees.sh /workspace/kitchensink-core /workspace/kitchensink-qa
# Isolated Git scenario tests, no network or other agents' worktrees:
python3 -B -m unittest discover -s scripts -p 'test_sync_worktrees.py'
```

Skipped worktrees are reported with successful exit status; invalid paths, failed fetches or failed fast-forwards exit nonzero. No sibling directory names are assumed. Older macOS Git without NUL-delimited discovery reports/skips exceptional paths that cannot be represented safely; pass such a checkout explicitly or use `--current`. Paths containing spaces are supported in discovery on both old and new Git. Planning can manually fast-forward at a clean checkpoint only if no unique work would be lost; otherwise preserve it for owner coordination, without merge commits or rewriting history.

The macOS Junie launcher uses linked worktrees and the same lifecycle prompt. Linux/Docker agents use the role specifications directly. Synchronization works per clone, but assignment locking is local: independent clones must send claims through one owner-controlled/shared dispatcher checkout. Never rely on isolated container locks to prevent duplicate assignments.

## Canonical QA role and Docker v7

QA is role `qa`, ownership label `agent:qa`, spec `specs/agents/03-qa.md`,
Mac worktree `kitchensink-qa` and parking branch `feature/qa`. Its port remains
8082, with the same independent verification duties. Existing issue branches,
PRs and `KS-QA-*` work packages keep their identities.

The separately supplied Docker v7 host package uses service/role `qa`, tmux
`ks-qa`, checkout `/workspace/kitchensink-qa` and `./farm.sh run qa`. The owner reports that v7 deployment has already been updated separately.
Run or confirm its one-time `./farm.sh rename-qa`; it preserves
the file-based JetBrains login before retiring only the former QA container.
Keep its legacy physical workspace/Maven volume identifiers as compatibility
keys; do not delete, recreate or share them between old and new QA services.
Keep the Unix user and CLI product `junie`, Docker project `kitchensink-junie`,
tmux-first reattachment, account selection, encrypted credentials, Playwright
and the other seven services unchanged. There is no repository-owned Docker
package to deploy. See [the coordinated rollout](docs/planning/qa-role-rename-rollout.md)
for the required post-merge label and host cutover; do not start a second queue.
