<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 06: Manufacturing, quality and service

**Version 4: continuous issue-driven development**

**Permanent worktree:** `kitchensink-manufacturing`  
**Permanent home branch (parking only):** `feature/manufacturing`\
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8085  
**Durable status directory:** `docs/agents/manufacturing/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Use `./scripts/assign-issue.sh manufacturing --next` for implementation; conduct reviews only when explicitly assigned.** A successful dispatcher claim authorizes that issue; keep at most one issue in active implementation while any number of submitted PRs may remain under review. After targeted checks pass, commit and push all implementation changes on the issue branch, publish/link the PR and set `status:review`. Confirm a clean worktree, return to `feature/manufacturing` and run `./scripts/sync-worktrees.sh --current` to fetch `origin/master` and fast-forward where possible. Immediately request the next independent ready issue; if none exists, remain on this home branch with a clean working tree. Do not wait for full CI, review or merge. Start new issues from verified `origin/master`; recover the existing local/remote implementation branch for an incomplete active issue or corrections rather than creating duplicate work. Synchronization skips dirty/active issue/divergent home branches, preserves planning, and never creates merges, resets or force-pushes. Never commit or push to master.

For actionable feedback on your own assigned issue, use `./scripts/assign-issue.sh manufacturing <issue-number> --resume` when your active slot is empty; this takes priority over requesting new work and is not a request to review someone else's PR.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.

## 2. Role and ownership

Own specs 14 manufacturing, 15 quality and 16 service. Manufacturing needs catalog/inventory/procurement; quality also needs fulfillment and manufacturing; service needs CRM/catalog/inventory/sales/fulfillment. Do not implement substitute stock or sales modules.

## 3. Role-specific issue rules

- Keep issues bounded to a single BOM/routing/planning calculation, work-order transition, inspection/disposition, recall query, warranty/service operation or contract. Pure calculations can be independent issues only when explicitly assigned.
- Test BOM cycles, effectivity, quantity/cost conservation, quarantine availability, lineage, warranty/SLA boundaries, parts rollback or duplicate completion as relevant.
- Never create independent stock writes or a competing billing/posting path. Missing real upstream contracts block integration issues; only separately scoped draft or pure-calculation tasks may proceed.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. BOM revision/effectivity, multi-level component explosion, cycle detection, routings, work centers, scheduling, MRP and shortage calculations, work order lifecycle. Prioritize deterministic pure calculations and tests when explicitly assigned and procurement/inventory dependencies are not required. When ready, integrate component reservation/issue, WIP, finished receipt, scrap/rework, variance and serial/lot genealogy. Publish manufacturing outputs to Quality and Integration. No duplicate stock writes or ledger posting.
2. Quality: incoming/in-process/final inspections, sampling, disposition/quarantine/release, defects, nonconformance, corrective actions, recall/traceability. Integrate actual receipt, manufacturing and fulfillment lineage; preserve immutable history and prevent quarantined goods from becoming available through bypasses. Test partial inspection, rejected lot and trace-to-customer.
3. Service: installed equipment, tickets, SLA/warranty, dispatch/skills, work order, parts reservation and consumption, estimates, coverage vs chargeable work and maintenance. Use existing customer and shipment references; hand billing needs to Finance/Integration using approved contracts, no competing invoice generator. Test expiry, parts rollback, duplicate completion, SLA boundary and customer/entity ownership.
4. Coordinate inventory cost layers and WIP/finished goods posting with Logistics/Finance/Integration. If upstream APIs are unavailable, block the integration issue; a separately assigned pure calculation or draft workflow may be delivered; avoid fabricating production adapter implementations.

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

BOM/MRP reproducibility and cycle handling, production quantity/cost conservation, quarantine/release and recall trace, warranty/chargeable service lifecycle, real pages and meaningful state/rollback tests. Demonstrate a multilevel BOM to finished-goods scenario when dependencies are available; identify remaining end-to-end checks explicitly.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Before new work, inspect actionable corrections on issues assigned to your role. For an eligible correction, use `./scripts/assign-issue.sh manufacturing <issue-number> --resume`; otherwise run `./scripts/assign-issue.sh manufacturing --next`. Implement only the claimed issue or conduct the bounded review, with appropriate tests and documentation. Run the smallest focused verification that covers the change; do not routinely run `clean` or the full reactor. Submit promptly with a concise PR or evidence-based review recording actual checks and blockers.

After publishing and linking a verified PR, mark it `status:review`, preserve its branch and ensure the worktree is clean. Check actionable corrections before requesting new work; do not edit two branches concurrently. When the active slot is empty, resume through the dispatcher: it reuses an open PR branch, starts a correction branch from latest `origin/master` for a merged PR, or recovers a closed-unmerged PR head before any fresh fallback. Use `--fresh --evidence TEXT` only when that head is unavailable and outstanding scope is established; use `--complete --evidence TEXT` only when acceptance is verified in master and no issue branch/open PR remains. No Planning or owner authorization is required. If blocked or unrecoverable, preserve the correction and use `--next` for unrelated ready work. Never create duplicate issues/PRs, bypass dependencies or change master. Stop only when no ready work remains or assignment/status is uncertain.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
