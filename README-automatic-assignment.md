<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — automatic assignment update (v3)

## Install

Pause implementation sessions at safe checkpoints. Preserve all unmerged work. Copy `AGENTS.md`, `scripts/assign-issue.sh` and the nine files under `specs/agents/` into the repository root, preserving their relative paths and replacing the corresponding older files. The dispatcher belongs in `scripts/`, not the root. If the old root-level dispatcher is tracked, review its contents and remove it with `git rm assign-issue.sh` after confirming the replacement is installed; preserve any local changes before removing it. Retain any unrelated local instructions. Update `.github/copilot-instructions.md`, `.junie/AGENTS.md` (if present), nested instructions and startup prompts to reference the updated policy; do not retain conflicting manual-assignment or stop-after-PR instructions. Commit these policy changes to master and distribute at safe checkpoints before resuming agents. Do not use the former merge-all script for issue branches.

Use `chmod +x scripts/assign-issue.sh` if necessary. The dispatcher requires Git, authenticated GitHub CLI and jq. Run it from a KitchenSink worktree. Dry run: `./scripts/assign-issue.sh core --next --dry-run`. Actual claim: `./scripts/assign-issue.sh core --next`.

One in-progress issue per role; any number of genuine review issues do not block an independent claim. Agents must still check pending PRs for dependency or file conflicts, and prioritize review corrections at safe checkpoints. The planner maintains readiness and must coordinate label changes with dispatch. This is a local shared-Git-directory lock, not a distributed lock. Do not run competing claim mechanisms or multiple implementation sessions for the same role. A dispatcher does not launch agents or keep them running after a session ends.

Review-only assignments can submit evidence rather than PRs. Owner alone merges to master. The planning agent retains the standing mandate in AGENTS.md. Existing functional specs, tests and architectural constraints remain unchanged.
