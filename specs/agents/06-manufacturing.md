<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 06: Manufacturing, quality and service

**Version 3: automatic issue assignment**  
**Permanent worktree:** `kitchensink-manufacturing`  
**Legacy branch (checkpoint only):** `feature/manufacturing`  
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8085  
**Durable status directory:** `docs/agents/manufacturing/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Obtain an explicit issue assignment through the authorized dispatcher (or a bounded review assigned by the owner).** One issue in active implementation per role; multiple submitted PRs may await review. After submitting and labeling a verified PR `status:review`, request another independent ready issue. Do not commit or push to master. Start each independent issue on a fresh branch from verified master; preserve legacy work and pending review branches before switching.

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

Inspect existing in-progress work and review requests before claiming an issue. If idle, run `./scripts/assign-issue.sh manufacturing --next` from your own repository root. A successful claim is the explicit assignment; do not manually claim issues. Implement only that deliverable or conduct the bounded review, with appropriate tests and documentation. Submit the issue branch and PR or evidence-based review, record actual results and blockers, and update the status according to the shared contract.

After a verified PR is published, linked and marked `status:review`, preserve its branch and ensure the worktree is clean. Request another independent issue without waiting for earlier PRs to merge. Never base new work on an unmerged PR. Prioritize review corrections at safe checkpoints; resume the original issue branch only after coordinating the active slot. If an issue is blocked, checkpoint and report it, then request further work when the active slot is safely released. If no ready work exists, or status is uncertain, stop and report. Never bypass the dispatcher, dependencies or scope boundaries.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
