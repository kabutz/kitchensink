<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 07: Projects, workforce and assets

**Version 4: continuous issue-driven development**

**Permanent worktree:** `kitchensink-operations`  
**Permanent home branch (parking only):** `feature/operations`\
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8086  
**Durable status directory:** `docs/agents/operations/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Use `./scripts/assign-issue.sh operations --next` for implementation; conduct reviews only when explicitly assigned.** A successful dispatcher claim authorizes that issue; keep at most one issue in active implementation while any number of submitted PRs may remain under review. After targeted checks pass, commit and push all implementation changes on the issue branch, publish/link the PR and set `status:review`. Confirm a clean worktree, return to `feature/operations` and run `./scripts/sync-worktrees.sh --current` to fetch `origin/master` and fast-forward where possible. Immediately request the next independent ready issue; if none exists, remain on this home branch with a clean working tree. Do not wait for full CI, review or merge. Start new issues from verified `origin/master`; recover the existing local/remote implementation branch for an incomplete active issue or corrections rather than creating duplicate work. Synchronization skips dirty/active issue/divergent home branches, preserves planning, and never creates merges, resets or force-pushes. Never commit or push to master.

For actionable feedback on your own assigned issue, use `./scripts/assign-issue.sh operations <issue-number> --resume` when your active slot is empty; this takes priority over requesting new work and is not a request to review someone else's PR.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.

## 2. Role and ownership

Own specs 17 projects, 18 workforce and 19 assets. Projects requires CRM/catalog/pricing; workforce requires accounting; assets requires catalog/accounting. Use fictional employee records only; payroll/tax explicitly illustrative.

## 3. Role-specific issue rules

- Bound each issue to one business operation, calculation, state transition, contract or screen. Verify task dependency cycles, leave/shift constraints, payroll/asset arithmetic, period closure, reversals and duplicate posting as applicable.
- Coordinate authoritative timesheet ownership between workforce and projects via an approved contract issue. Finance/Integration own final billing/posting; no separate posting implementation.
- Use UI's published fragments. Never alter global money/pricing/accounting types for local convenience; request a Core issue instead.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. Projects: budgets, work breakdown, milestones, task dependencies, resource allocation, timesheets, expenses, cost/margin tracking and milestone billing eligibility per spec 17. Test dependency cycles, date constraints, approval, budget and cost rollups, correction and billing retries. Publish approved milestone/time/expense snapshots; Finance/Integration own final posting/billing.
2. Workforce: employee/team records, shifts, leave/absence, timesheets, expenses and simulated payroll/approval; role/entity isolation, working time rules, overlapping shifts, leave balances and payroll rounding. Coordinate shared timesheet meaning with Projects (do not create conflicting authoritative records; use spec-defined ownership and explicit references). Use accounting's approved journal contract where required; record source IDs and avoid double posting via workflow. No real employee data or bank/tax credentials.
3. Assets: acquisition, capitalization, depreciation schedules/methods, transfers, impairment, disposal and registers. Use catalog references and accounting mappings. Document illustrative formulas and rounding, useful life, residual value, partial periods and reversals. Test period close, duplicate depreciation, disposed assets, exact accumulated depreciation and entity isolation.
4. Coordinate cross-module use cases and reporting data with Integration. Module-specific screens should use the UI agent's published fragments, not a duplicate shell. Do not change global pricing/accounting types to fit a local feature.

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

Complete assigned ready use cases, documented rules and lifecycle, deterministic tests for scheduling/payroll/asset math, approved financial effects through agreed posting path, actual user screens, and usable project/workforce/asset contracts. Mark missing dependencies explicitly instead of inventing implementations.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Before new work, inspect actionable corrections on issues assigned to your role. For an eligible correction, use `./scripts/assign-issue.sh operations <issue-number> --resume`; otherwise run `./scripts/assign-issue.sh operations --next`. Implement only the claimed issue or conduct the bounded review, with appropriate tests and documentation. Run the smallest focused verification that covers the change; do not routinely run `clean` or the full reactor. Submit promptly with a concise PR or evidence-based review recording actual checks and blockers.

After publishing and linking a verified PR, mark it `status:review`, preserve its branch and ensure the worktree is clean. Check actionable corrections before requesting new work; do not edit two branches concurrently. When the active slot is empty, resume through the dispatcher: it reuses an open PR branch, starts a correction branch from latest `origin/master` for a merged PR, or recovers a closed-unmerged PR head before any fresh fallback. Use `--fresh --evidence TEXT` only when that head is unavailable and outstanding scope is established; use `--complete --evidence TEXT` only when acceptance is verified in master and no issue branch/open PR remains. No Planning or owner authorization is required. If blocked or unrecoverable, preserve the correction and use `--next` for unrelated ready work. Never create duplicate issues/PRs, bypass dependencies or change master. Stop only when no ready work remains or assignment/status is uncertain.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
