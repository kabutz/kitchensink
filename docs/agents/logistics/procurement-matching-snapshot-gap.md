<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Procurement receipt matching snapshot — implementation status

AI-generated educational example. Not production software.

The Procurement-only matching-evidence slice is implemented by issue #1069 in
`V07003__receipt_matching_price_snapshots.sql`; the broader Workflow/Finance
matching and posting bridge remains deferred. `ProcurementService.receipt`
continues to return operational receipt data, while the administrator-only
`receiptMatchingSnapshot(Actor,long,long)` API returns immutable PO price,
currency and source-extension evidence. `purchaseOrder(Actor,long,long)` still
returns the current PO line price, which may change after a partial-receipt
amendment; consumers must use the receipt snapshot instead of a current PO join.

Example: receive 4 of 10 EA at EUR 10/EA, then amend the remaining commitment to
EUR 12/EA and receive 6. The immutable source extensions are EUR 40 and EUR 72;
the first snapshot remains EUR 40 after the amendment. Amendment history is not
used to reconstruct receipt-time evidence.

`V07003` adds immutable source currency, PO unit price, per-line extension and
`AVAILABLE`/`HELD`/`UNAVAILABLE` status to receipt lines. The public snapshot
contains entity/receipt/PO/supplier identity, source key/reference/date, and
ordered receipt/PO-line, SKU, quantity/unit, price, extension, status, lot and
supplier-serial evidence. Extension is quantity × PO unit price rounded to
cents HALF_UP in the source currency. Same-functional-currency lines are
`AVAILABLE`; foreign-currency lines are `HELD` without conversion. Existing
receipts stay `UNAVAILABLE` with null amounts; no current PO, catalog, approval
FX or landed-cost value is used to backfill them.

This is purchasing evidence only, not Inventory physical cost, an AP amount, or
an accounting posting result. The slice adds no FX, tax or landed-cost snapshot
and no Workflow/Inventory/Accounting/Payables change.

New receipt records capture price evidence atomically with receipt lines and PO
received quantities under the existing entity transaction lock. Source-key
replay is resolved before current PO/Catalog reads; exact retries return the
stored receipt, and changed payloads fail without effects. The migration test
upgrades a file-backed V07002 database, restarts the context and verifies the
legacy receipt remains `UNAVAILABLE`.

Acceptance evidence: separate 4-at-EUR-10 and 6-at-EUR-12 snapshots, exact and
changed replay after amendment, `HELD` foreign-currency evidence, admin/entity
isolation, all-or-nothing receipt rollback, and legacy upgrade/restart coverage.
Finance/Workflow still own matching/posting and reversal decisions; this issue
does not authorize physical or financial effects.
