<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 04: Finance and risk

**Version 3: automatic issue assignment**  
**Permanent worktree:** `kitchensink-finance`  
**Legacy branch (checkpoint only):** `feature/finance`  
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8083  
**Durable status directory:** `docs/agents/finance/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Obtain an explicit issue assignment through the authorized dispatcher (or a bounded review assigned by the owner).** One issue in active implementation per role; multiple submitted PRs may await review. After submitting and labeling a verified PR `status:review`, request another independent ready issue. Do not commit or push to master. Start each independent issue on a fresh branch from verified master; preserve legacy work and pending review branches before switching.

## 2. Role and ownership

Own specs 05 accounting, 11 receivables, 12 payables, 13 treasury and 22 risk. Accounting depends on foundation/platform; AR on CRM/pricing/sales/fulfillment; AP on CRM/pricing/procurement; treasury on AR/AP; risk on the prerequisites in spec 00. Core owns shared types and Integration owns coupled orchestration.

## 3. Role-specific issue rules

- Each issue addresses a bounded business rule, posting contract, state transition, calculation, report or workflow slice. Do not create another ledger/posting path or claim incomplete accounting flows are final.
- Use independently calculated expected values, balanced debit/credit totals, entity/period isolation, idempotent source IDs, currency/rounding and rollback tests appropriate to the issue.
- Coordinate source references and financial mappings via linked contract issues. No real bank connections or credentials. Verify the spec 00 reference case in the relevant assigned accounting/integration issue.

## 4. Functional coverage and dependency map (reference only)

The following preserves the original role's technical priorities and business obligations. It is a reference for evaluating an assigned issue, identifying prerequisites and advising the planning agent. **The numbered items are not an execution list or permission to implement additional work.** Apply only the clauses relevant to the assigned issue; missing prerequisite work must be raised to the dispatcher. Full subsystem completion is assessed across merged issues, never claimed from one issue.

1. Verify and finish accounting first: chart, balanced posting contract with stable source reference, periods/close, journals, reversal, reports, dimensions, consolidation and intercompany. Publish posting and query APIs, account mappings and transactional semantics to Logistics, Operations and Integration early. No hardcoded account IDs. Test atomic close/post race, duplicate source, immutable entries, entity segregation and balance invariants.
2. Receivables: invoice/credit note, tax and historical snapshots, partial invoices, payments/allocation/refunds, aging and collections. Build standalone valid logic only under a separate assigned issue not requiring Sales/Fulfillment contracts; integrate only approved shipped quantities and references. AP: supplier invoices, three-way match, partial receipts, tolerances/variance, approvals, payment schedules. Procurement owns receipt quantity/stock, Finance owns subledger/ledger. Coordinate exact cost/receipt references.
3. Treasury: simulated bank imports, reconciliation, cash forecast, FX settlement, transfer and bank statement matching. Test duplicate statement/transaction, partial matching, reopening and exact currency totals. Never connect a real bank.
4. Risk: document reproducible scoring, credit exposure without double counting orders and invoices, supplier concentration, overdue balances, FX sensitivity, obsolete inventory and mitigation. Use real public read APIs; no fake exposure metrics. Implement risk last where prerequisites are unavailable.
5. With Integration agree posting ownership for receipt accrual, inventory/COGS, AR/revenue/VAT, AP/input VAT/variance, settlement, returns, FX and reversals. Expose stable posting reference and result types; no lower module calls workflow. Maintain module-specific worked examples and send changes to global financial-postings document owner.

## 5. Eventual subsystem acceptance (not a single issue's definition of done)

Exact numerical reference case from spec 00 (10 units at EUR 40, shipment of 3 at EUR 70, 20% illustrative VAT), balanced ledger, AR/AP and receipt accrual reconcile, payment/credit/retry cases, closed periods and transaction rollback. Include financial reports with real values and usable Thymeleaf pages. Missing upstream operations stay clearly draft/blocked; do not mark a financially incomplete end-to-end flow complete.

For this session, completion is measured only against the assigned issue's acceptance criteria, the shared contract and any relevant portion of the above requirements. No unrequested fixes or refactorings; keep the educational baseline intact.

## 6. Automatic assignment and continuation

Inspect existing in-progress work and review requests before claiming an issue. If idle, run `./scripts/assign-issue.sh finance --next` from your own repository root. A successful claim is the explicit assignment; do not manually claim issues. Implement only that deliverable or conduct the bounded review, with appropriate tests and documentation. Submit the issue branch and PR or evidence-based review, record actual results and blockers, and update the status according to the shared contract.

After a verified PR is published, linked and marked `status:review`, preserve its branch and ensure the worktree is clean. Request another independent issue without waiting for earlier PRs to merge. Never base new work on an unmerged PR. Prioritize review corrections at safe checkpoints; resume the original issue branch only after coordinating the active slot. If an issue is blocked, checkpoint and report it, then request further work when the active slot is safely released. If no ready work exists, or status is uncertain, stop and report. Never bypass the dispatcher, dependencies or scope boundaries.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
