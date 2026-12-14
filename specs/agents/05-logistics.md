<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 05: Inventory, procurement and fulfillment

**Version 3: automatic issue assignment**  
**Permanent worktree:** `kitchensink-logistics`  
**Legacy branch (checkpoint only):** `feature/logistics`  
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8084  
**Durable status directory:** `docs/agents/logistics/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Obtain an explicit issue assignment through the authorized dispatcher (or a bounded review assigned by the owner).** One issue in active implementation per role; multiple submitted PRs may await review. After submitting and labeling a verified PR `status:review`, request another independent ready issue. Do not commit or push to master. Start each independent issue on a fresh branch from verified master; preserve legacy work and pending review branches before switching.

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

Inspect existing in-progress work and review requests before claiming an issue. If idle, run `./scripts/assign-issue.sh logistics --next` from your own repository root. A successful claim is the explicit assignment; do not manually claim issues. Implement only that deliverable or conduct the bounded review, with appropriate tests and documentation. Submit the issue branch and PR or evidence-based review, record actual results and blockers, and update the status according to the shared contract.

After a verified PR is published, linked and marked `status:review`, preserve its branch and ensure the worktree is clean. Request another independent issue without waiting for earlier PRs to merge. Never base new work on an unmerged PR. Prioritize review corrections at safe checkpoints; resume the original issue branch only after coordinating the active slot. If an issue is blocked, checkpoint and report it, then request further work when the active slot is safely released. If no ready work exists, or status is uncertain, stop and report. Never bypass the dispatcher, dependencies or scope boundaries.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
