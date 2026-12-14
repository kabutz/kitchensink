<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Prompt 11 — Receivables

Read `specs/00-architecture.md` (or the supplied master prompt), repository Copilot instructions, implementation status, data ownership and dependency map. Implement or extend Maven/JPMS module `erp-receivables`. This is a working slice of the AI-generated course baseline, not an architectural redesign. All master requirements apply. Direct allowed business dependencies: foundation, platform, crm, pricing, accounting, sales, fulfillment. Do not introduce reverse dependencies. Update app wiring and navigation only for implemented screens. Use migration version block V11001 through V11999; for platform continue from the walking skeleton without editing applied migrations.

## Functional requirements
Customer invoices, pro forma, partial shipment billing, milestone/manual invoice, credit notes, debit notes, aging, payment terms, cash allocation, partial payments, unapplied receipts, write-offs, dunning simulations, customer statements and credit exposure.

Implement each named workflow as a complete use case with command/query contract, state transitions, validation, persistence, screen or appropriate explicit job entry, status history, audit and failure handling. Model each significant document with line-level details, ownership, historical snapshots, references and lifecycle where applicable. Support list filtering, paging and searchable detail, user-visible errors, and meaningful seed fixtures. Distinguish drafts, approvals, irreversible effects and reversals. Where decisions are ambiguous choose a simple deterministic policy, document it and test it. Use explicit rules and straightforward services rather than generic pattern frameworks.

## Business invariants and mandatory tests
Invoice line quantities never exceed billable amounts; tax/FX snapshots; final invoice totals exactly reconcile; invoice/credit/payment posting balanced; immutable after posting; partial and overpayment; duplicate billing/payment references; credit cannot exceed authorized amount without explicit exception.

Create a feature-to-rule-to-test matrix. Decompose broad capabilities into independently usable operations and implement realistic variations (partial quantities, approvals, amendments, cancellations, reversals, historical reports and permissions where applicable). Translate every semicolon-separated condition into executable positive, negative and boundary cases; include normal paths, invalid transitions, duplicate requests, missing references, entity isolation, persistence reload, rollback and applicable concurrency. Check exact monetary/quantity outputs and persisted side effects, not only status codes. For every calculation document formulas, rounding points and worked numeric examples; for every lifecycle document allowed/forbidden transitions. Include at least one end-to-end realistic multi-step scenario, plus a failure/recovery scenario. Add tests for every public operation including search, pagination and permission failures. Existing behavior must remain unchanged.

## Operator experience and integrations
Invoice editor, posting preview, print layout, aging, collections queue, receipts allocation, credit note and statement screens.

Build full Thymeleaf pages/forms and local Bootstrap navigation for these use cases, with links to related modules via public APIs. No dead buttons, fake data in views, placeholders or outbound calls. Ensure every operation that changes stock/financial state uses the defined ownership and workflow boundaries; if an orchestration dependency is not yet implemented, expose a draft/preview or a clearly documented safe intermediate workflow and register the pending integration in status. Complete it in prompt 23 (workflow) at the latest. Preserve existing migrations and fixtures. Use concrete entities and transactional SQL where appropriate; don't share internal models across modules.

## Deliverables and completion gate
1. Implement module POM and named descriptor, public APIs, explicit configuration, domain/application/persistence/web layers as relevant, SQL migrations, templates and AI provenance notices. Verify dependency edges and runtime resource visibility.
2. Add Javadoc, package documentation, module README, rule IDs, data dictionary, worked examples, user instructions and actual scenario fixtures. Register cross-module contracts and posting/stock effects in central docs.
3. Add pure unit, database, MVC and integrated tests; run the focused reactor build, then root `./mvnw clean verify` and distribution smoke. Record actual test/coverage counts and unresolved issues. No disabled tests or speculative success claims.
4. Update implementation status with the exact requirements completed and remaining slices. Stop after this module; do not refactor earlier modules for elegance. If this scope exceeds one agent run, continue from the status checkpoint with the continuation prompt.
