# KitchenSink ERP — Agent 01: Core and commercial

**Version 2: issue-driven assignment**  
**Permanent worktree:** `kitchensink-core`  
**Legacy branch (checkpoint only):** `feature/core`  
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8080  
**Durable status directory:** `docs/agents/core/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Do not begin until the project owner or designated dispatcher explicitly assigns a single GitHub issue (or a bounded PR review linked to an issue).** Work only on that issue and stop when the PR/review is submitted or the task is blocked. Do not commit or push to master. The permanent worktree remains, but start each independent issue on a fresh issue branch from verified master; preserve legacy work before switching.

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

## 6. Start and stop

If given an issue number, inspect it and its dependencies, confirm the assignment and clean worktree, and follow the shared lifecycle. Implement only the assigned deliverable (or conduct the assigned review), with tests and documentation appropriate to scope. Submit the issue branch and PR or evidence-based review; report the tested SHA, actual results and blockers. Do not start a second issue until explicitly assigned. If no issue number was given, ask for one and make no code changes.
