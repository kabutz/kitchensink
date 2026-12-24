<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Customer-refund bank matching — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-476 / issue #1469.
- **Status:** The implementation and API remain PROPOSED; the owner-approved policy choices below are settled. This document adds no API, schema, posting path, or test behavior.
- **Integrated source baseline inspected:** `origin/master` at `09260c6d7ec54413431774d5255c2939c52d1d57`.
- **Scope:** Make an already-posted allocated customer refund available as a Treasury reconciliation target. Do not change `MatchTargetType` or implement the proposal in this issue.

## Owner-approved policy choices

| Decision | Alternatives | Owner-approved decision (2026-12-23) |
| --- | --- | --- |
| Business owner of the open item | Receivables owns the allocated refund evidence; or Treasury creates a second refund item. | Approved: keep the immutable refund in Receivables and let Treasury refer to it by ID. Treasury owns the bank match, not a duplicate cash-refund source. |
| Match target name | Add an explicit `RECEIVABLE_REFUND` target; or use a generic Treasury cash-outflow target. | Approved: use the explicit `RECEIVABLE_REFUND` target, consistent with `RECEIVABLE_PAYMENT` and explicit about source ownership. |
| Bank-account identity | Match by entity, currency, date, amount and reference; or persist the originating bank account on the refund. | Approved: match by entity, currency, date, amount and reference with explicit user confirmation. Refund evidence has no bank-account ID, so a suggestion does not prove which account paid it. |
| Reversed source journals | Permit reconciliation evidence independently of later Accounting reversals; or reject a refund whose credit or refund journal is reversed. | Approved: fail closed unless both linked journals remain posted and unreversed, with serialization against a reversal/match race. |

## Integrated evidence and current gap

| Owner | Integrated public evidence | Reconciliation boundary |
| --- | --- | --- |
| Receivables | [`ReceivableAllocatedPaymentRefund`](../../../erp-receivables/src/main/java/org/kitchensink/erp/receivables/api/ReceivableAllocatedPaymentRefund.java) exposes immutable `id`, `entityId`, `reference`, payment/allocation/credit identities, `amount`, `currency`, `refundDate`, and both journal IDs. `ReceivablesService.allocatedPaymentRefund(actor, entityId, refundReference)` reads by entity-scoped reference; `refundAllocatedPayment` is retry-idempotent for the same reference and rejects changed requests. Migration `V11007` stores allocated-refund identity and links it to the entity-scoped `receivables_payment_refund` row that supplies the amount. | Treasury has no entity-scoped refund lookup by numeric ID or bounded refund search for suggestions. Its candidate path must use the public Receivables API, not read Receivables tables. |
| Treasury | `MatchTarget` carries a target type, ID and positive amount. `suggestMatches` considers AR payments on inflows and AP payments, charges and transfer-outs on outflows. `matchLines` limits a match to the open target and unmatched statement-line remainder; active match links determine the amount already used. `reconcileReport` lists unmatched lines and open book items separately from the statement/book balance difference. | `MatchTargetType` has no refund type. The persisted `treasury_match_link.target_type` allow-list in applied `V13001` also omits one. Refunds are not included in suggestions or unmatched book items. `unmatch` needs a match-group ID, but `matchLines` returns `void`, `StatementLine` exposes no ID, and there is no public group lookup. |
| Workflow | The merged checkout-refund flow (#1465) returns and persists `refundId`, `refundReference`, `refundDate`, `currency`, and `refundAmount` in `CheckoutRefundResult`. | The refund identity already exists across the Workflow/Receivables boundary. Treasury matching happens when statement evidence is available; Workflow should not post a second refund or automatically match a future bank line. |
| QA | The merged acceptance test is [`QaCommercialReturnsReconciliationIT`](../../../erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/QaCommercialReturnsReconciliationIT.java), added by PR #1464. | Its customer-return case checks the refund and journals but currently leaves the bank outflow unmatched. A QA-owned follow-up should update this test after the source and Treasury contracts are integrated. |

## Proposed matching contract

Treat the Receivables refund ID as the Treasury target ID. A candidate is one committed allocated-refund event, not the original payment, the cumulative `refundedAmount`, a credit note standing alone, or a Treasury-created copy. Treasury retains the match group/link as reconciliation evidence and does not change Receivables balances, post journals, or execute a refund.

- Use the refund's positive `amount` and `currency`; `MatchTarget.amount` remains a positive magnitude even when it matches a negative statement line. Match only an outflow, and never match more than either the refund's unmatched amount or the statement line's unmatched absolute remainder.
- Calculate the refund's open target amount as its original amount less the amounts in active Treasury match links for the same entity, target type, and refund ID. Keep each partial refund as its own target; do not combine separate refund IDs or expose the whole payment amount again.
- Require the statement line, bank account and refund to belong to the same legal entity. Require the refund currency to equal the statement/bank-account currency exactly; do not convert currencies or infer a functional-currency amount. A foreign-currency refund without an equal-currency statement remains unmatched in this slice.
- For suggestions, use the existing Treasury pattern: compare the remaining amount and reference, with the current ±3-day date window; a matching reference may still surface a candidate outside that window. Suggestions are hints only and require the existing explicit user match action. Manual `matchLines` and `matchManyToOne` validation must enforce the same entity, currency and sign boundaries, not only suggestion filtering.
- Unmatching a Treasury group releases its linked amount for matching again and changes no Receivables or Accounting record. It is not a refund reversal. A repeated refund request remains the same idempotent source event, not a second candidate.

The refund API does not associate an allocated refund with a Treasury bank-account ID. As with current AR payment suggestions, entity/currency/date/reference and amount are therefore candidate evidence, not proof of the specific originating account. If the owner requires that proof, capture and persist the selected account as part of the refund's source contract before Treasury enforces account-specific matches.

## Current unmatched-outflow behavior and worked example

In `QaCommercialReturnsReconciliationIT.customerReturnReconcilesCostCreditRefundAndBankAfterRollbackAndRestart`, the test refunds **EUR 84.00** for one returned unit. The credit-note journal debits revenue EUR 70.00 and output VAT EUR 14.00 against EUR 84.00 of receivables; the separate cash-refund journal debits receivables EUR 84.00 and credits cash EUR 84.00. The imported statement starts at EUR 252.00, records a `-84.00` line with reference `KS367-C-CASH-REFUND`, and closes at EUR 168.00. The line remains `UNMATCHED` both before and after the persistent-H2 restart.

Today the same test's `assertReconciled` sees statement balance EUR 168.00, book balance EUR 168.00, difference EUR 0.00, and no unmatched book items; the refund statement line is nevertheless still unmatched. This is expected from the current `BankReconciliation` shape: balance difference and unmatched-line lists are distinct evidence. With the proposed target, the line could be matched to the refund ID for EUR 84.00, become `MATCHED`, and remain at the same EUR 168.00 closing balance and zero difference. A regression must verify both the new match state and the unchanged financial balances.

## Partial refunds and reversals

Each separately committed allocated refund should contribute only its own event ID and amount. If a refund is partly matched, only its residual is available; if one refund settles across multiple statement lines, Treasury's existing many-to-one behavior may consume that target only when the line remainders sum to the full open target. Exact retries must not create another target. A later partial refund of the same payment is a different target and cannot reuse the first refund's ID or amount.

Treasury `unmatch` deactivates the match group and makes the amount available again. It must not restore a payment allocation, alter the credit note, or reverse either journal. The refund record exposes its credit and cash-refund journal IDs, but it does not expose a coordinated refund-reversal state; Accounting can reverse an individual journal without creating a Receivables refund reversal. The owner-approved policy is to reject a new match unless both linked journals remain posted and unreversed, with serialization against a reversal/match race. This keeps matching separate from refund reversal; if the check and serialization cannot be made safely, fail closed. Do not treat unmatching as a substitute for that policy.

## Migration implications

- `erp-treasury` needs an append-only migration to expand `treasury_match_link.target_type`'s `CHECK` allow-list in applied `V13001__treasury.sql`. `target_type` is `VARCHAR(24)` and the proposed `RECEIVABLE_REFUND` value fits; the existing `(entity_id, target_type, target_id, id)` index already supports active-link lookups. Do not edit the applied migration. At this baseline `V13003` is the latest integrated Treasury migration; use the next version (currently `V13004` if it remains unallocated) after coordinating migration ordering.
- `erp-receivables` already persists allocated refund identity, currency, date, linked payment/allocation/credit and refund journal in `V11007__receivables_allocated_payment_refunds.sql`; the linked refund evidence supplies the amount. Do not change that applied migration or create a second refund table. A new entity-scoped read-by-ID and bounded search API are needed for validation/suggestions; append a Receivables index migration only if the chosen query needs one.
- The existing Workflow result already persists the refund ID and display/matching context. No new Workflow refund table or posting migration is indicated by this proposal. If a future UI requires the bank account to be part of source identity, that is a separate Receivables/Workflow contract and migration decision.

## Smallest future implementation slices

| Slice | Owner / dependency | Bounded outcome |
| --- | --- | --- |
| Refund reads | Finance / Receivables; first | Provide entity-checked lookup by refund ID and a bounded query usable by Treasury's date/reference/amount suggestions. Preserve exact retry behavior, source identity and returned currency/amount; add only a necessary new index. |
| Match target | Finance / Treasury; after refund reads with approved policy | Add the agreed target enum/API behavior; include refunds in outflow suggestions and unmatched book items; validate entity, currency, sign, open amount, partial matches, and unmatch/retry behavior. Add a public, entity-scoped `activeMatchGroupIdsForStatementLine` lookup so callers can obtain IDs required by `unmatch`; prefer this additive lookup over changing existing `void` match method signatures, leaving current callers unchanged. Append the target-type check-constraint migration; do not duplicate refund state. |
| Workflow/UI handoff | Integration / Workflow and affected UI owner; coordinate with Treasury | Reuse the already-persisted `CheckoutRefundResult` refund ID/reference. If the operator flow needs context, expose that existing identity for bank-reconciliation navigation only; do not auto-match, add a second refund transaction, or couple refund posting to a later statement import. The existing result may make a Workflow code change unnecessary. |
| Acceptance update | QA; after source and Treasury slices | Extend `QaCommercialReturnsReconciliationIT` to assert the `-84.00` line suggests the EUR 84.00 refund, match it, and verify persisted `MATCHED` state after restart with unchanged journals, trial balance, statement/book balances, and zero difference. Use only public Treasury APIs: obtain the group ID through the entity-scoped lookup, call `unmatch`, and verify the line/open item is released; never query `treasury_match_link` or other private tables. Cover wrong entity/currency/sign, overmatching, partial refunds, repeated reference, and the owner-approved journal-reversal policy. |

These are proposed implementation slices, not authorization to implement them. No application tests were run for this documentation-only correction; the cited integrated source baseline for the original proposal was `09260c6d7ec54413431774d5255c2939c52d1d57`.