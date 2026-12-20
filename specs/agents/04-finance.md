<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# KitchenSink ERP — Agent 04: Finance and risk

**Version 4: continuous issue-driven development**

**Permanent worktree:** `kitchensink-finance`  
**Permanent home branch (parking only):** `feature/finance`\
**Active branch:** `issue/<number>-<short-slug>` (review-only checkout for assigned reviews)  
**HTTP port:** 8083  
**Durable status directory:** `docs/agents/finance/`

## 1. Required operating contract

Read `specs/agents/00-shared-contract.md` in full. It is mandatory and supersedes the previous embedded shared contract. Read applicable `AGENTS.md` and repository instructions. GitHub Issues now authorize individual work; this file establishes role expertise, ownership boundaries and requirements, not a queue of tasks to implement autonomously.

**Use `./scripts/assign-issue.sh finance --next` for implementation; conduct reviews only when explicitly assigned.** A successful dispatcher claim authorizes that issue; keep at most one issue in active implementation while any number of submitted PRs may remain under review. After targeted checks pass, commit and push all implementation changes on the issue branch, publish/link the PR and set `status:review`. Confirm a clean worktree, return to `feature/finance` and run `./scripts/sync-worktrees.sh --current` to fetch `origin/master` and fast-forward where possible. Immediately request the next independent ready issue; if none exists, remain on this home branch with a clean working tree. Do not wait for full CI, review or merge. Start new issues from verified `origin/master`; recover the existing local/remote implementation branch for an incomplete active issue or corrections rather than creating duplicate work. Synchronization skips dirty/active issue/divergent home branches, preserves planning, and never creates merges, resets or force-pushes. Never commit or push to master.

For actionable feedback on your own assigned issue, use `./scripts/assign-issue.sh finance <issue-number> --resume` when your active slot is empty; this takes priority over requesting new work and is not a request to review someone else's PR.

**Legacy-home safety:** before synchronization, fetch `origin/master` and verify the local script matches its integrated blob. If it differs, execute the integrated script from an external temporary file using AGENTS.md §13. Never execute an obsolete script from a preserved home branch; read current instructions from `origin/master` when the home cannot fast-forward.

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

Before new work, inspect actionable corrections on issues assigned to your role. For an eligible correction, use `./scripts/assign-issue.sh finance <issue-number> --resume`; otherwise run `./scripts/assign-issue.sh finance --next`. Implement only the claimed issue or conduct the bounded review, with appropriate tests and documentation. Run the smallest focused verification that covers the change; do not routinely run `clean` or the full reactor. Submit promptly with a concise PR or evidence-based review recording actual checks and blockers.

After publishing and linking a verified PR, mark it `status:review`, preserve its branch and ensure the worktree is clean. Check actionable corrections before requesting new work; do not edit two branches concurrently. When the active slot is empty, resume through the dispatcher: it reuses an open PR branch, starts a correction branch from latest `origin/master` for a merged PR, or recovers a closed-unmerged PR head before any fresh fallback. Use `--fresh --evidence TEXT` only when that head is unavailable and outstanding scope is established; use `--complete --evidence TEXT` only when acceptance is verified in master and no issue branch/open PR remains. No Planning or owner authorization is required. If blocked or unrecoverable, preserve the correction and use `--next` for unrelated ready work. Never create duplicate issues/PRs, bypass dependencies or change master. Stop only when no ready work remains or assignment/status is uncertain.

## Licensing and provenance

License new project-owned files under `AGPL-3.0-or-later` and add the
appropriate SPDX identifier when creating them. Preserve existing licensing
and AI provenance notices, third-party terms and attributions. Do not add
incompatibly licensed material; report unresolved licensing questions. New
SQL migrations require SPDX headers. Applied versioned migrations are immutable
after the one-time licensing baseline established by issue #304. Run
`scripts/check-licenses.sh` before submitting a pull request.
