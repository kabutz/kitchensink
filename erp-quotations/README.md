<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Quotations

AI-generated educational example. Not production software.

`erp-quotations` owns entity-scoped customer quotes, immutable revisions,
alternative configurations, optional lines, approval history, accepted
snapshots and conversion-eligibility previews. It depends only on the public
contracts from foundation, Platform, CRM, Catalog, Pricing and Inventory.
The Inventory edge is reserved for later Workflow orchestration; this module
does not reserve stock or write another module's tables.

## Pricing and approval policy

Each revision snapshots Catalog identity and Pricing results for the selected
price book, CRM customer, destination country and quote creation date.
Shipping estimates are not included. Line amounts and revision summaries are
rounded by Pricing to cents HALF_UP. Required-line totals exclude optional
lines. Estimated cost is `sum(quantity × estimated unit cost)`, rounded once
to cents HALF_UP; discount percent is `discount / subtotal × 100`, and margin
percent is `(net - estimated cost) / net × 100`, each rounded to two decimal
places HALF_UP. Zero subtotal yields 0% discount; nonpositive net yields −100%
margin.

Pricing changes apply only to revisions created afterward. For example, a
revision priced at EUR 100.00 plus EUR 19.00 tax remains EUR 119.00 after a
10% promotion is activated; its next revision snapshots EUR 90.00 net, EUR
17.10 tax and EUR 107.10 gross. Acceptance stores the selected revision's
amounts, so closing the promotion changes a newly created quote back to EUR
119.00 without changing either historical revision or the accepted snapshot.
`QuotationRevisionAcceptanceReplayTest.pricingDriftIsCapturedOnlyByNewRevisionsAndNotAcceptance`
checks these public snapshots across committed service calls.

For two required units at EUR 25.00 each with 19% tax, subtotal is EUR 50.00,
tax EUR 9.50, and gross/required total EUR 59.50. At EUR 10.00 estimated cost
per unit, estimated cost is EUR 20.00 and margin is 60.00%. An accepted
optional line adds its gross amount to the acceptance total. Converting one
unit from a two-unit accepted line allocates half of its gross amount, rounded
to cents HALF_UP.

The default approval policy requires a documented reason only when discount
is strictly greater than 10% or estimated margin is strictly less than 15%.
The administrator can configure an entity-specific discount threshold and
margin floor. A revision snapshots CRM credit when submitted and refreshes the
snapshot at approval. Credit must be APPROVED at both approval and acceptance.
The valid-through date is inclusive; expiration requires an explicit business
date after that date.

## Lifecycle and integration boundary

Revisions transition DRAFT → SUBMITTED → APPROVED or REJECTED. An approved
revision can become EXPIRED or ACCEPTED. A next revision can be created only
after APPROVED, REJECTED or EXPIRED; the prior revision becomes SUPERSEDED
without changing its line or pricing snapshots. Acceptance is one-time per
quote, captures required lines and explicitly selected optional lines, and
returns success for an exact committed retry without adding acceptance,
history or audit effects. A retry that changes the revision, alternative or
optional-line selection is rejected. The detail page compares adjacent
persisted revisions by line number, showing previous and current SKU, quantity
and gross values without changing either snapshot.

The current DRAFT, SUBMITTED, APPROVED, REJECTED or EXPIRED revision can be
cancelled immediately with a required reason. An APPROVED revision remains
cancellable through its inclusive valid-through date; if that date has passed,
expiration must be recorded first. ACCEPTED and SUPERSEDED revisions cannot be
cancelled. Cancellation is a quote-level terminal state, and an exact reason
retry adds no history or audit effects. It never changes an accepted snapshot
or conversion-eligibility record.

Conversion previews require an accepted quote and can cover partial line
quantities. Quantities cannot cumulatively exceed accepted amounts. The
entity-scoped reference makes an exact retry idempotent and rejects a changed
payload. A preview has status `ELIGIBLE`: it is not an order, stock
reservation, invoice or ledger posting. Workflow prompt 23 is the integration
boundary for downstream Sales and fulfillment effects.

All commands require the local ADMIN persona; reads require access to the
selected entity. This local persona selector is educational, not
authentication. No external service or network call is made.

## Documentation and tests

Migration V08001 creates the original quotation tables; V08002 adds quote-level
cancellation records without modifying the applied baseline. Rule IDs QT-001
through QT-012 in `docs/business-rules.md` link behaviors to service, MVC and
packaged tests. Schema details and boundaries are recorded in
`docs/data-dictionary.md`, `docs/data-ownership.md`,
`docs/module-dependencies.md`, `docs/financial-postings.md` and the local
[demo guide](../docs/user-guide.md).
