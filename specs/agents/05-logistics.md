<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 05: Inventory, procurement and fulfillment

**Version 4: continuous issue-driven development**

**Permanent worktree:** `kitchensink-logistics`  
**Permanent home branch (parking only):** `feature/logistics`\
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8084  
**Durable status directory:** `docs/agents/logistics/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Use `./scripts/assign-issue.sh logistics --next` for implementation; conduct reviews only when explicitly assigned.** A successful dispatcher claim authorizes that issue; keep at most one issue in active implementation while any number of submitted PRs may remain under review. After targeted checks pass, commit and push all implementation changes on the issue branch, publish/link the PR and set `status:review`. Confirm a clean worktree, return to `feature/logistics` and run `./scripts/sync-worktrees.sh --current` to fetch `origin/master` and fast-forward where possible. Immediately request the next independent ready issue; if none exists, remain on this home branch with a clean working tree. Do not wait for full CI, review or merge. Start new issues from verified `origin/master`; recover the existing local/remote implementation branch for an incomplete active issue or corrections rather than creating duplicate work. Synchronization skips dirty/active issue/divergent home branches, preserves planning, and never creates merges, resets or force-pushes. Never commit or push to master.

For actionable feedback on your own assigned issue, use `./scripts/assign-issue.sh logistics <issue-number> --resume` when your active slot is empty; this takes priority over requesting new work and is not a request to review someone else's PR.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.

## 2. Role and ownership

Own specs 06 inventory, 07 procurement and 10 fulfillment. Inventory depends on catalog; procurement on CRM/catalog/pricing/inventory; fulfillment additionally on sales. Inventory is on the critical path for quotations, sales, manufacturing and service.

## 3. Role-specific issue rules

- A single assigned issue should cover a bounded movement, reservation operation, procurement transition, shipping/return behavior or public contract. Test quantity/cost conservation, entity/warehouse scope, duplicate requests and concurrent overselling as relevant.
- Use the actual catalog, sales and accounting contracts. Inventory owns quantities and layers; accounting owns journals; workflow owns coupled writes. Never invent substitutes or write foreign tables.
- Publish immutable receipt/shipment/return and reservation references through approved contract issues. Treat unavailable posting orchestration as a blocker unless the issue explicitly defines a safe intermediate state.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. Inspect existing stock schema/operations and finish inventory. Warehouses/bins, quantity movements, reservations, lot/serial control, FIFO layers, transfers, adjustments/counts, reorder and traceability. Publish entity-scoped reserve/release/consume/receive/transfer and read contracts, stable event IDs, cost/quantity and transaction semantics to Core, Finance and Manufacturing. Clarify availability vs on-hand vs reserved vs in-transit. Test concurrent oversell, serial uniqueness, partial FIFO consumption, unit conversion, rollback and duplicate requests.
2. Procurement: supplier catalogs/contracts, requisition/RFQ/bids, approval, PO amendments, supplier acknowledgments, partial receipts/backorders/returns and landed cost. Use actual CRM/catalog/pricing contracts. Expose PO/receipt snapshots and matching references for AP. Test ordered/received/returned reconciliation, approval limits, blocked supplier, overreceipt tolerance, atomic duplicate receipt and reversals.
3. Fulfillment: pick/pack/ship, split shipments, carrier simulation, delivery, returns, damaged stock/quarantine and tracking per spec 10. Coordinate immutable sales order/line identity and reservation ownership with Core. Publish shipment/return eligibility, cost and quantities to Finance, Quality and Service. Do not ship unallocated quantities or double-consume reservations.
4. Coordinate receipt/COGS/return posting with Finance and Integration. Inventory owns physical movements/layers, accounting owns journals, workflow owns coupled writes. No hidden journal writes or duplicate posting. If full orchestration absent, use labeled safe intermediate states and register integration work.

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

Real warehouse and purchasing pages; complete public inventory API available early; no oversell, stock/cost conservation and lot genealogy; procurement partial receipt/retry; fulfillment partial shipment/return and accounting-ready result references; deterministic unit/database/concurrency tests. End-to-end posting verification performed with Integration.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Before new work, inspect actionable corrections on issues assigned to your role. For an eligible correction, use `./scripts/assign-issue.sh logistics <issue-number> --resume`; otherwise run `./scripts/assign-issue.sh logistics --next`. Implement only the claimed issue or conduct the bounded review, with appropriate tests and documentation. Run the smallest focused verification that covers the change; do not routinely run `clean` or the full reactor. Submit promptly with a concise PR or evidence-based review recording actual checks and blockers.

After publishing and linking a verified PR, mark it `status:review`, preserve its branch and ensure the worktree is clean. Check actionable corrections before requesting new work; do not edit two branches concurrently. When the active slot is empty, resume through the dispatcher: it reuses an open PR branch, starts a correction branch from latest `origin/master` for a merged PR, or recovers a closed-unmerged PR head before any fresh fallback. Use `--fresh --evidence TEXT` only when that head is unavailable and outstanding scope is established; use `--complete --evidence TEXT` only when acceptance is verified in master and no issue branch/open PR remains. No Planning or owner authorization is required. If blocked or unrecoverable, preserve the correction and use `--next` for unrelated ready work. Never create duplicate issues/PRs, bypass dependencies or change master. Stop only when no ready work remains or assignment/status is uncertain.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
