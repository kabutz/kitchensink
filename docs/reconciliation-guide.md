<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Financial and stock reconciliation guide

AI-generated educational example. Not production software.

## Purpose and current evidence

Use this guide to reconcile the mandatory reference case from `specs/00-architecture.md` across Accounting, Inventory, Receivables and Payables. It defines expected balances and investigation steps; it does not claim that cross-module posting is implemented. The current packaged source has no single test for this full reference case. See `docs/acceptance-matrix.md` (`E2E-01`, `E2E-02`, and `E2E-09`) for current coverage and blockers.

All values below use one fictional EUR legal entity, no FX, 20% illustrative VAT, perpetual FIFO inventory, zero opening stock, and zero opening cash/receivable/payable. These are educational fixture values, not statutory guidance.

## Evidence snapshot — 2026-12-15

The source revision inspected is `4216931d776200d76ff63e32888d42990061a43c`. This documentation update ran no application tests; GitHub reports no check-runs or commit statuses for this source SHA. Pinned source links below identify current tests; they are not claims that those tests passed at this revision.

- [`procurementReceiptPersistsAcrossRestart`](https://github.com/kabutz/kitchensink/blob/4216931d776200d76ff63e32888d42990061a43c/erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java#L2764) exercises receipt and persistence; [`salesOrderPersistsAcrossRestart`](https://github.com/kabutz/kitchensink/blob/4216931d776200d76ff63e32888d42990061a43c/erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java#L3290) exercises a separate sales order; [`accountingJournalPostsAndPersistsAcrossRestart`](https://github.com/kabutz/kitchensink/blob/4216931d776200d76ff63e32888d42990061a43c/erp-acceptance-tests/src/test/java/org/kitchensink/erp/acceptance/DistributionIT.java#L3090) exercises a basic balanced journal. None reconciles the full reference sequence or its return.
- The recorded Java 25 root verification at `367b80c8ed5c0364bbb3985cf71852d9214c6e18` passed 24 reactor projects, 13/13 packaged tests and 61/61 app tests ([QA run record](qa-progress.md#L306)). This historical result predates the 21 `DistributionIT` methods currently present at `4216931d`; the cited note does not state a skip count.
- The earlier Java 25 acceptance-reactor run at `61070317c9973f67dfd44f8e6d69145b41ab7adc` failed the Accounting inactive-account reversal test (19/20 Accounting tests passed) before reaching the packaged module. Finance later fixed it at `efcab894f217bad39ddce577cf30a2545729f506`; the targeted test passed 1/1 and focused Accounting reactor passed 24 tests with 0 failures/errors/skips at tested source `e61a34dfb7c98ec43986397cac3313c0c63e1b5d` ([QA finding `QA-0002`](qa-findings.md#qa-0002--accounting-reversal-is-blocked-after-account-deactivation)). This is historical failure evidence, not a current failure claim.
- Related blocked leaves remain [#237](https://github.com/kabutz/kitchensink/issues/237) for FX/intercompany/close and failure-recovery acceptance, [#367 / KS-REC-031](https://github.com/kabutz/kitchensink/issues/367) for financially reconciled commercial and physical-to-journal failure journeys, [#236](https://github.com/kabutz/kitchensink/issues/236) for scoped non-posting Storefront/Projects/Subscriptions/Assets acceptance, and [#381 / KS-REC-032](https://github.com/kabutz/kitchensink/issues/381) for integrated checkout, renewal and asset effects. These issue states are blockers, not evidence of completed behavior.

## Expected reference checkpoints

| Event | Quantity / stock value | Inventory and receipt accrual | AP / AR | Revenue / COGS / gross profit | Cash |
| --- | --- | --- | --- | --- | --- |
| Receive 10 units at EUR 40 | 10 units; EUR 400 FIFO layer | Dr inventory 400 / Cr receipt accrual 400 | — | — | 0 |
| Supplier invoice for all 10 | 10 units; EUR 400 | Dr receipt accrual 400; Dr input VAT 80; Cr AP 480. Accrual becomes 0. | AP 480 | — | 0 |
| Pay supplier EUR 480 | 10 units; EUR 400 | Inventory unchanged; accrual 0 | AP 0 | — | -480 |
| Ship 3 units at EUR 70 | 7 units; EUR 280 | Dr COGS 120 / Cr inventory 120 | — | Revenue not yet invoiced; COGS 120 | -480 |
| Invoice 3 units | 7 units; EUR 280 | Inventory unchanged | AR 252 | Dr AR 252 / Cr revenue 210 / Cr output VAT 42; gross profit EUR 90 | -480 |
| Allocate customer receipt EUR 100 | 7 units; EUR 280 | — | AR 152 | Unchanged | -380 |
| Allocate final EUR 152 | 7 units; EUR 280 | — | AR 0 | Unchanged | -228 |

Before return, control expectations are inventory quantity 7 and value EUR 280, receipt accrual EUR 0, AP EUR 0, AR EUR 0, revenue EUR 210, COGS EUR 120, gross profit EUR 90, input VAT EUR 80, output VAT EUR 42, and net cash EUR -228. All journal batches balance; each posted effect has one stable source reference.

### Resalable one-unit return

After the preceding sale and full receipt allocation, return one resalable unit at its original cost and selling price:

- Restore one unit and EUR 40 to inventory; reverse EUR 40 COGS. Expected stock becomes 8 units / EUR 320, net COGS EUR 80.
- Credit the original gross selling amount EUR 84: debit sales returns EUR 70 and output VAT EUR 14, credit the customer balance/refund payable EUR 84. Net revenue is EUR 140 and gross profit EUR 60.
- Apply/refund the EUR 84 exactly once. With the reference cash movements above, net cash becomes EUR -312 and customer AR/refund payable returns to zero.
- Preserve the original invoice and shipment; the return is a linked reversal/credit, not an edit to the source records. Reject duplicate return, credit, or refund requests without changing quantities, journals, tax, or cash.

## Invariant checks

At each checkpoint, reconcile using entity-scoped public queries:

1. Inventory on-hand quantity equals the sum of eligible FIFO-layer quantities; inventory carrying value equals their remaining values. Receipts, issues, returns, and reversals must agree with physical movements and signed source effects.
2. Inventory control-account balance equals inventory valuation. Receipt accrual equals received-but-not-invoiced value, less matched invoice value; AP equals open supplier invoices less allocated payments/credits.
3. AR equals open customer invoices less allocated receipts/credits. Cash book equals the corresponding Accounting cash-account balance; a statement reconciliation must use the documented debit-minus-credit sign convention.
4. Sales revenue, sales returns, COGS, VAT, AP, AR, and cash reconcile to their originating documents and entity/currency. Posted journal debits equal credits. No source event has duplicate journals or stock movements after a retry.
5. A repeated request with the same stable source key returns the original effect; a conflicting payload fails. A failed operation spanning stock and ledger leaves both sides unchanged, or follows an explicitly approved compensating workflow.

## Investigation sequence

1. Fix the legal entity, functional currency, business-date range and cutoff before comparing numbers. Keep `LocalDate` business dates separate from UTC event timestamps; include/exclude boundary dates consistently.
2. Start from document/source IDs. Follow the public read contracts from receipt/order/shipment/invoice/payment/return to physical movement, subledger allocation, and journal. Record each expected and observed ID/state; do not inspect foreign tables or bypass service ownership.
3. Recompute quantities and FIFO values from the Inventory owner's reported movement/layer results, then compare the inventory control account. Check partial allocations and returns against original line snapshots and prior allocations.
4. Recompute AR/AP outstanding from source documents and allocations, then compare subledger totals with their mapped ledger control accounts. Check VAT and variance accounts separately; do not net unrelated entities or currencies.
5. For a mismatch, identify the earliest checkpoint that diverges, confirm the idempotency key and posting date, and inspect transaction/rollback evidence before retrying. Do not edit applied migrations, repair Flyway history, reset a persistent developer database, or issue manual SQL writes to force agreement.

## Verification record

No application tests were run for this documentation issue. GitHub has no check-runs or commit statuses for current source `4216931d`, which contains 21 packaged test methods; the prior full-root result at `367b80c` covers only the older 13-test suite. The reference case remains an integration release blocker until its full HTTP journey, persisted balances, duplicate retries, return/refund, and reconciliation assertions pass on the registered distribution. See `docs/acceptance-matrix.md` for the scenario links, historical outcomes, unrun checks and blocked leaves.
