<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Issue-driven agent specifications (v2)

This pack replaces the eight previous role specifications and their shared contract. It does not replace the numbered functional specifications or the UI design assets. It assumes the planning agent is preparing a GitHub backlog, and the owner (or a single designated dispatcher) assigns each task explicitly.

## Migration (owner)

1. Pause the old agent sessions. Review and preserve existing uncommitted changes and commits on the legacy `feature/*` branches. Do not reset or discard them. Let the planning agent reconcile implemented/unmerged work with the new backlog. Integrate only reviewed, verified slices; do not run the old merge-all-feature-worktrees script indiscriminately.
2. Copy `specs/agents/` into the repository, replacing the eight named role files and `00-shared-contract.md`. If an obsolete `03-qa.md` also exists, retire or update it after checking references; the canonical name in this pack is `03-junie-qa.md`. Update any old agent README or startup prompts that refer to the former contract/filename.
3. Merge `AGENTS-issue-policy.md` into the existing root `AGENTS.md`, removing contradictory rules; do not blindly replace existing project-specific instructions. Update `.github/copilot-instructions.md` and other agent-specific instructions to reference the new contract. Commit and publish the reviewed instruction changes to master. Do not restart old open-ended prompts.
4. Install/authenticate `gh` if required (`gh auth login`, `gh auth status`); do not put tokens in the repo. Configure GitHub project statuses/labels and branch protection as appropriate. The pack does not create GitHub issues, labels or CI workflows.
5. Assign each agent one ready leaf issue. Keep existing worktree directories. Before starting a new issue, preserve the current branch and ensure the worktree is clean; the agent branches from the latest verified `origin/master`.
6. Review PRs individually in dependency order; use the integration and QA agents for explicitly assigned reviews. Only the owner merges to master. Assign new issues after handoff. Do not automatically sync/merge all old feature branches as part of the issue-driven workflow.

## Role files

| Role | File | Worktree | Port |
|---|---|---|---|
| Core | 01-core-commercial.md | kitchensink-core | 8080 |
| UI | 02-ui.md | kitchensink-ui | 8081 |
| QA | 03-junie-qa.md | kitchensink-junie-qa | 8082 |
| Finance | 04-finance.md | kitchensink-finance | 8083 |
| Logistics | 05-logistics.md | kitchensink-logistics | 8084 |
| Manufacturing | 06-manufacturing.md | kitchensink-manufacturing | 8085 |
| Operations | 07-operations.md | kitchensink-operations | 8086 |
| Integration | 08-integration.md | kitchensink-integration | 8087 |

## Startup prompt (substitute actual role filename and issue number)

> Read `AGENTS.md`, `specs/agents/00-shared-contract.md` and `specs/agents/04-finance.md`. I assign you GitHub issue #134. Verify the issue and its prerequisites, preserve any previous work, and implement only that issue in your dedicated worktree on a new issue branch from verified master (or resume its existing branch). Submit the PR with acceptance evidence and stop. Do not implement any other task or merge to master.

For review tasks, explicitly identify the issue and PR, and request a review only. Example numbers are illustrative, not live issue assignments.

## Measurement convention

The 1,000 production LOC ceiling is a planning target; actual diff additions and deletions are recorded separately by production/test/docs category. This includes changed runtime configuration and frontend code, not just Java. Tests and docs are not capped. Do not fragment atomic business operations merely to satisfy the number. Request approval for necessary exceptions.

## Scope and limitations

These are operating instructions, not a generated backlog or a live repository audit. Existing role ownership, technical/business requirements and full release criteria are preserved; their former execution lists are now reference maps only. The root policy is supplied as a mergeable snippet because the current root AGENTS.md was not provided. The planning agent's own instructions are separate and are not replaced here.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
