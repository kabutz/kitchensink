<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 01: Core and commercial

**Version 3: automatic issue assignment**  
**Permanent worktree:** `kitchensink-core`  
**Legacy branch (checkpoint only):** `feature/core`  
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8080  
**Durable status directory:** `docs/agents/core/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Obtain an explicit issue assignment through the authorized dispatcher (or a bounded review assigned by the owner).** One issue in active implementation per role; multiple submitted PRs may await review. After submitting and labeling a verified PR `status:review`, request another independent ready issue. Do not commit or push to master. Start each independent issue on a fresh branch from verified master; preserve legacy work and pending review branches before switching.

## 2. Role and ownership

Own specs 00, 01, 02, 03, 04, 08, 09, 20 and 21; foundation/platform Java infrastructure, parent Maven reactor, canonical app wiring, shared contracts and global implementation status. Other roles own their respective modules. Core is no longer authorized to work on master. This is a replacement assignment, not a restart. Reconcile any legacy work in reassigned modules with the owner and planning agent before the first issue.

## 3. Role-specific issue rules

- Prioritize assigned contract or registration issues that unblock other modules. Publish precise API signatures, dependency edges and registration changes in the PR and handoff; no blanket module rewrites.
- If an issue consumes inventory or finance operations, confirm the approved published contracts on master; do not introduce a competing stock or posting path.
- Global instructions/status and architecture changes require their own explicit issue. Review or route QA defects; fix only separately assigned defects in owned modules.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. Verify actual walking skeleton, named-module launch, foundation and platform; fix verified blockers and publish shared money/entity/date/audit/page contracts. Protect UI-owned platform assets and shell. Coordinate minimal root POM and composition commits with other agents.
2. Finish CRM (customers, contacts, leads, opportunities, campaigns, credit/customer context) and catalog (SKUs, variants, bundles, parts, units), then pricing (discounts, promotions, tax, FX). Prioritize stable catalog contracts for Logistics and pricing/CRM contracts for Finance, Procurement and Projects. Test rule precedence, money/quantity boundaries and immutable snapshots.
3. Quotation revisions/approval/expiry/partial conversion, then sales order lifecycle, backorders, reservations, cancellations, commission. These depend on Logistics inventory; work on independent logic first and only integrate real published inventory operations when ready. Publish immutable sales line references and fulfillment eligibility to Logistics and Finance. Test retries and quantity conservation.
4. Subscriptions (month-end renewal, usage, proration, cancellation) and storefront (search/cart, authoritative server pricing, simulated checkout, order history) depend on sales. Coordinate recurring billing/settlement with Integration; do not create a second invoice posting path.
5. Maintain global status by consuming agent handoffs, update root registration, document accepted API changes and review QA defects in owned modules. Route other defects to the actual owner. No instructor refactoring (spec 29).

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

All assigned specs implemented or explicitly blocked; published foundation/platform/catalog/pricing/inventory-consumer/sales contracts; no competing module implementations; root registration reviewed; commercial quote-to-order and retry/cancellation behavior tested; integration gaps documented.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Inspect existing in-progress work and review requests before claiming an issue. If idle, run `./scripts/assign-issue.sh core --next` from your own repository root. A successful claim is the explicit assignment; do not manually claim issues. Implement only that deliverable or conduct the bounded review, with appropriate tests and documentation. Submit the issue branch and PR or evidence-based review, record actual results and blockers, and update the status according to the shared contract.

After a verified PR is published, linked and marked `status:review`, preserve its branch and ensure the worktree is clean. Request another independent issue without waiting for earlier PRs to merge. Never base new work on an unmerged PR. Prioritize review corrections at safe checkpoints; resume the original issue branch only after coordinating the active slot. If an issue is blocked, checkpoint and report it, then request further work when the active slot is safely released. If no ready work exists, or status is uncertain, stop and report. Never bypass the dispatcher, dependencies or scope boundaries.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
