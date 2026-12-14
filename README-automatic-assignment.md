<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — continuous issue assignment (v4)

## Install

Use the repository's current `AGENTS.md`, `scripts/assign-issue.sh` and `specs/agents/` files as the source of truth. Keep related IDE/agent instructions and generated prompts consistent with them. Make policy changes on an authorized branch and submit a PR; only the project owner merges to master. Preserve existing issue branches and worktrees. Do not use the former merge-all script for issue branches.

Use `chmod +x scripts/assign-issue.sh` if necessary. The dispatcher requires Git, authenticated GitHub CLI and jq. Run it from a KitchenSink worktree. Dry run: `./scripts/assign-issue.sh core --next --dry-run`. Actual claim: `./scripts/assign-issue.sh core --next`.

One in-progress issue per role; any number of genuine review issues do not block an independent claim. Agents check pending PRs only for dependency or file conflicts and address review corrections at safe checkpoints. The planner maintains readiness and coordinates label changes with dispatch. This is a local shared-Git-directory lock, not a distributed lock. Do not run competing claim mechanisms or multiple implementation sessions for the same role. A dispatcher does not launch agents or keep them running after a session ends.

Review-only assignments can submit evidence rather than PRs. Owner alone merges to master. The planning agent retains the standing mandate in AGENTS.md. Existing functional specs, tests and architectural constraints remain unchanged.
