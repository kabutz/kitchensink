<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fixed-asset posting decision — Finance proposal

AI-generated educational example. Not production software.

**Work package:** KS-19-007 / issue #29
**Status:** Finance proposal; not approved or available to consumers.
**Baseline audited:** `8dada80c9d0b5e0014827f9fc43a6dc02abe8700`

This record defines Finance's proposed posting semantics for a future
Assets/Workflow integration. It does not add a posting API, change the existing
`NOT_POSTED` behavior, authorize a Workflow registration, or make the current
Assets previews ledger evidence. Finance requests Operations, Integration and
Core review below before this proposal is accepted or copied into the shared
`docs/financial-postings.md`.

## Audited contracts and ownership

- `PayablesService.postInvoice` owns the supplier liability and tax posting.
  An `EXPENSE` invoice debits mapped `EXPENSE` for net, debits `INPUT_VAT` for
  tax and credits `ACCOUNTS_PAYABLE` for gross. The invoice exposes its
  `journalId`, currency, status and immutable `PayableInvoiceLine` snapshots,
  including line number, net/tax/gross and credited quantity. Payables owns
  invoice approval, posting and payment allocation.
- `AccountingService.postBalanced` owns new balanced journals, uses active
  entity account mappings, checks Accounting and Platform periods, and
  idempotently returns an identical entity/source-type/source-reference
  posting while rejecting changed content. `reverseJournal` creates a linked,
  exact-opposite journal; posted journals are not edited.
- `AssetService.registerAcquisition`, accepted depreciation/impairment
  previews, and `disposeAsset` currently remain register operations. The
  acquisition source is caller-provided text, the disposal proceeds are an
  estimate, and `AssetLedgerStatus` has no posted state or journal evidence.
  These records cannot alone authorize a journal.
- Procurement owns purchase receipts and Inventory owns physical quantities
  and cost layers. A Workflow posting must not manufacture a receipt, alter a
  Payables/Inventory table, create a second AP liability, or post cash merely
  because disposal proceeds are recorded.

**Atomic owner:** the future Workflow command owns the transaction that
coordinates Payables (when posting an approved invoice), Accounting, Assets
source-consumption/evidence and Platform audit. All calls must join the same
database transaction. Accounting remains the sole journal writer; Payables
remains the AP subledger owner; Operations remains the Assets register owner.
No effect is enabled until failure-injection acceptance proves that a failed
account mapping, closed period, or later step leaves no partial AP, asset,
journal, source-consumption or success-audit state.

## Proposed mappings

Extend `AccountRole` additively; do not use hard-coded account IDs or codes.
Each mapping is entity-scoped, active and validated to the indicated
`AccountType`. The balance-sheet roles must be separate accounts so cost,
contra balances and un-settled proceeds remain independently auditable.

| Proposed role | Account type | Meaning |
| --- | --- | --- |
| `FIXED_ASSET_COST` | `ASSET` | Gross capitalized cost |
| `ACCUMULATED_DEPRECIATION` | `ASSET` | Credit-balance contra-asset |
| `DEPRECIATION_EXPENSE` | `EXPENSE` | Accepted depreciation |
| `ACCUMULATED_IMPAIRMENT` | `ASSET` | Credit-balance contra-asset |
| `IMPAIRMENT_LOSS` | `EXPENSE` | Accepted impairment |
| `ASSET_DISPOSAL_CLEARING` | `ASSET` | Proceeds receivable/clearing, never cash |
| `ASSET_DISPOSAL_GAIN` | `REVENUE` | Gain on derecognition |
| `ASSET_DISPOSAL_LOSS` | `EXPENSE` | Loss on derecognition |

These are proposed additions, not current enum values. Accounting owns the
API and persistence change. The current `V05002` role check constraint is
explicit; a future additive Accounting migration (next available version
`V05004`) must extend it rather than editing an applied migration. Mapping
defaults, if supplied, must be seeded as configurable chart mappings, not
embedded in posting code. Core must approve how this lower-version migration
is ordered against databases that have already applied later module
migrations; do not enable out-of-order migrations or repair existing history
to conceal an upgrade failure.

## Eligible sources and amount rules

### Capitalization

The initial source contract is a same-entity Payables `EXPENSE` invoice line:

- The invoice must be `APPROVED` and `MATCHED` when Workflow posts it, or
  `POSTED` for a reclassification of an existing expense. It must not be
  disputed. A posted credit against the line makes it ineligible.
- The source identity is the Payables invoice ID and stable invoice line
  number, not supplier invoice text alone. The asset must be a same-entity
  Assets record whose `acquisitionReference` is the canonical source
  `AP-INVOICE:<invoiceId>:LINE:<lineNumber>`.
- The positive capitalized amount is exact cents, no greater than the
  source line's net amount less prior capitalizations. One asset consumes one
  allocation; a line may fund multiple assets only while the sum of persisted
  allocations remains within that eligible net amount. The asset's recorded
  cost must equal its allocation. Tax is not reclassified: AP retains its
  `INPUT_VAT` line and gross AP balance.
- Only an invoice denominated in the legal entity's functional currency is
  eligible for this first contract. Accounting journal lines have no currency
  field, and the current AP line DTO does not provide a booked functional
  amount plus an FX-rate snapshot. Foreign-currency capitalization is blocked
  until those public source semantics exist. Non-recoverable tax is also
  unsupported until the source API exposes its treatment; it must not be
  silently capitalized or discarded.
- PO invoices are excluded. Their current AP posting clears
  `RECEIPT_ACCRUAL`; it is not evidence that a physical fixed-asset receipt
  occurred. Procurement/Inventory must publish an approved fixed-asset
  receipt source before that path is considered.
- Cash purchases, manual text-only legacy references, employee/payroll
  claims, supplier statements, and unposted/draft AP documents are not
  eligible sources. No bank or payment integration is implied.

For an approved but unposted eligible expense invoice, Workflow first invokes
the public `PayablesService.postInvoice`; it then reclassifies only the
requested net line amount. Both journals and AP status must commit or roll
back together. For an already posted invoice, only the reclassification is
created: AP, tax, payment and invoice history are unchanged. This distinction
prevents the common error of crediting AP a second time.

If an unposted invoice's invoice date is in a closed period, reject without
posting it or creating an asset posting record. For an already-posted invoice,
the reclassification uses an explicit date in the current open period, on or
after the invoice date; it never backdates or silently changes the source
invoice. The operator must supply a reason for this current-period
reclassification. New invoice posting and its reclassification use the
invoice date and both platform/accounting period guards.

### Subsequent asset events

- Depreciation and impairment sources are the exact entity-owned, accepted
  Assets preview IDs. Use the preview's amount and effective date unchanged;
  do not recalculate or round again in Workflow.
- A disposal source must be a confirmed disposal event with stable evidence
  of the proceeds owed (or explicit zero proceeds), not merely the current
  `AssetDisposalPreview` estimate. The current Assets public API does not
  expose that evidence or a posted-journal lifecycle, so disposal posting is
  proposed but blocked pending an Operations source/evidence API.
- For each event, source consumption and Asset journal evidence are unique
  by entity, source event and affected asset/period. Exact retries return the
  same result and journal IDs. A changed asset, amount, date, currency, source,
  or cost center under the same identity rejects. A source already consumed
  by another asset cannot be capitalized again.

### Dimensions, dates and periods

All journal amounts use the legal entity's functional currency and exact
two-decimal values. Do not convert FX or round again. Each line snapshots the
active same-entity Accounting cost center effective for the asset on the
posting date; if Operations cannot resolve historical assignment through its
public API, fail closed. Use the same cost-center snapshot on both sides of
each event journal. An unassigned asset uses `null` on every line.

AP posting uses the AP invoice date. An already-posted invoice
reclassification uses the explicit current open posting date described
above. Depreciation uses the last day of the preview month; impairment uses
its accepted effective date; disposal uses the confirmed disposal date. Every
date is checked by Accounting and Platform in the same transaction. A closed
period or inactive/unmapped role rejects the entire coupled command; do not
shift dates, fall back to `EXPENSE`, or map an inactive account implicitly.

## Proposed public contracts and persistence

Proposed Workflow module contract (not implemented or available):

```java
package org.kitchensink.erp.workflow.api;

public interface FixedAssetPostingWorkflowService {
    FixedAssetPostingResult capitalizeApExpenseLine(
            Actor actor, long entityId, long assetId, long payableInvoiceId,
            int invoiceLineNumber, BigDecimal amount, LocalDate postingDate,
            String reason);

    FixedAssetPostingResult postDepreciation(
            Actor actor, long entityId, long assetId, long depreciationPreviewId);

    FixedAssetPostingResult postImpairment(
            Actor actor, long entityId, long assetId, long impairmentPreviewId);

    FixedAssetPostingResult postDisposal(
            Actor actor, long entityId, long assetId, long confirmedDisposalId);

    FixedAssetPostingResult reversePosting(
            Actor actor, long entityId, long postingId, LocalDate reversalDate,
            String reason);

    FixedAssetPostingResult posting(
            Actor actor, long entityId, long postingId);
}
```

`FixedAssetPostingResult` should expose the stable result ID, entity/asset,
event kind, source type/reference, posting date, functional currency, exact
amount, source journal ID(s), and resulting Accounting journal ID(s). Lists
must be immutable. All commands validate entity ownership and administrator
access. Stable source identities are derived from public document/event IDs,
not caller-invented free text:

| Event | Accounting source type | Stable source reference |
| --- | --- | --- |
| AP expense-line capitalization | `FIXED-ASSET-CAPITALIZATION` | `AP:<invoiceId>:LINE:<lineNumber>:ASSET:<assetId>` |
| Depreciation | `FIXED-ASSET-DEPRECIATION` | `ASSET:<assetId>:PERIOD:<YYYY-MM>` |
| Impairment | `FIXED-ASSET-IMPAIRMENT` | `ASSET:<assetId>:IMPAIRMENT:<previewId>` |
| Disposal | `FIXED-ASSET-DISPOSAL` | `ASSET:<assetId>:DISPOSAL:<confirmedDisposalId>` |
| Full posting reversal | `FIXED-ASSET-POSTING-REVERSAL` | `POSTING:<postingId>` |

Workflow owns durable source-consumption and source-to-journal evidence,
including the AP source journal where applicable. Accounting remains the
authoritative journal record. Operations must add an Assets-owned
`AssetLedgerPosting` evidence query/write contract so the asset's status is
not falsely left `NOT_POSTED` after a successful journal. That command must
validate the supplied entity-owned Accounting journal and event against
Assets state; it must not create journals. Proposed lifecycle states are
`NOT_POSTED` until capitalization succeeds, then `POSTED` for capitalization
evidence; later depreciation, impairment and disposal remain separate
immutable evidence entries. Register-only close remains distinct from
Accounting close.

Required ownership and release work:

| Owner | Required decision or implementation before availability |
| --- | --- |
| Finance / Accounting | Review the eight roles, account types and `V05004` constraint update; expose the mapping roles without hard-coded account IDs. |
| Operations / Assets | Accept source and dimension semantics; add entity-scoped posted-evidence/status APIs and immutable journal/source evidence, with an additive Assets migration (proposed `V19002`) if persistence is needed. |
| Integration / Workflow | Own the single transaction, stable source consumption, supported disposal evidence, result API and Workflow migration (proposed `V23001`) after registration is approved. |
| Core | Approve module graph/registration and deterministic migration discovery/upgrade for `V05004`, `V19002`, and `V23001`, including databases already at `V25001`. |

No migration or registration is created by this decision issue. Preserve applied
migrations; coordinate a populated-database upgrade from audited master
before implementing any proposed lower-numbered migration.

## Worked acceptance examples 008–013

All examples use EUR, a single legal entity, exact cents and active mapped
accounts. Each numbered example is an independent fixture except 014, which
explicitly reverses 009; 012 and 013 assume no prior impairment. These are
balanced contract fixtures, not statutory tax/accounting advice. AP's
purchase tax is illustrative and remains unchanged by asset capitalization.
“Source journal” is the immutable AP journal; a “reclass journal” changes
expense classification only.

| Example | Event and independently calculated expected result |
| --- | --- |
| 008 — New AP purchase | A matched/approved expense invoice line is net `1,200.00`, recoverable input tax `240.00`, gross `1,440.00`. AP posts Dr `EXPENSE 1,200.00`, Dr `INPUT_VAT 240.00`, Cr `ACCOUNTS_PAYABLE 1,440.00`. In the same Workflow transaction, capitalization posts Dr `FIXED_ASSET_COST 1,200.00`, Cr `EXPENSE 1,200.00`. Combined balances: Dr fixed asset `1,200.00`, Dr input VAT `240.00`, Cr AP `1,440.00`; no cash or second AP credit. |
| 009 — Previously expensed AP line | The same `1,200.00` net line is already posted. On an open reclassification date, post only Dr `FIXED_ASSET_COST 1,200.00`, Cr `EXPENSE 1,200.00`. AP remains Cr `1,440.00` before settlement; VAT stays Dr `240.00`; no new AP journal, payment or cash line is created. |
| 010 — Depreciation | An accepted preview is exactly `90.00`. Post Dr `DEPRECIATION_EXPENSE 90.00`, Cr `ACCUMULATED_DEPRECIATION 90.00`. Both sides equal `90.00`; the preview amount is not recalculated. |
| 011 — Impairment | An accepted impairment amount is `60.00`. Post Dr `IMPAIRMENT_LOSS 60.00`, Cr `ACCUMULATED_IMPAIRMENT 60.00`. Both sides equal `60.00`; future depreciation uses the Assets-approved carrying-value calculation. |
| 012 — Disposal gain | Cost `1,200.00`, accumulated depreciation `900.00`, accumulated impairment `0.00`, net book value `300.00`, confirmed proceeds receivable `350.00`. Post Dr accumulated depreciation `900.00`, Dr `ASSET_DISPOSAL_CLEARING 350.00`, Cr `FIXED_ASSET_COST 1,200.00`, Cr `ASSET_DISPOSAL_GAIN 50.00`. Debit and credit each equal `1,250.00`. A later separately evidenced settlement posts Dr `CASH 350.00`, Cr `ASSET_DISPOSAL_CLEARING 350.00`. |
| 013 — Disposal loss | Cost `1,200.00`, accumulated depreciation `900.00`, accumulated impairment `0.00`, net book value `300.00`, confirmed proceeds receivable `250.00`. Post Dr accumulated depreciation `900.00`, Dr `ASSET_DISPOSAL_CLEARING 250.00`, Dr `ASSET_DISPOSAL_LOSS 50.00`, Cr `FIXED_ASSET_COST 1,200.00`. Debit and credit each equal `1,200.00`. Cash settlement, if/when it occurs, remains a separate `250.00` cash/clearing event. |
| 014 — Reverse reclassification | Before any depreciation, impairment or disposal, reverse example 009 in a current open period by linking the exact reversal to its original reclass journal. Post Dr `EXPENSE 1,200.00`, Cr `FIXED_ASSET_COST 1,200.00`; both sides equal `1,200.00`. AP, input tax, payment and cash remain unchanged. Preserve both journals and the original posting date; do not reopen a closed period. |

Future regression evidence must assert: 008 has one AP credit and fully
reconciles after both journals; 009 leaves AP/tax/payment balances unchanged
and replays the same reclassification; 010/011 post the accepted snapshot
amount once; 012/013 reconcile cost and contra balances, compute the exact
gain/loss, and never debit `CASH` before a separate settlement source; 014 is
the exact linked opposite of 009 and cannot reverse twice. Every case also
rejects cross-entity IDs and rolls back all writes on a closed period or
missing/inactive mapping. These are acceptance requirements for the future
Workflow/Assets implementation, not tests claimed as already run.

For disposal, `NBV = cost - accumulated depreciation - accumulated
impairment`; `gain = max(proceeds - NBV, 0)` and
`loss = max(NBV - proceeds, 0)`. Disposal derecognizes cost and all contra
balances. Proceeds are recognized only from confirmed disposal evidence.
An estimate alone cannot debit `ASSET_DISPOSAL_CLEARING`; settlement alone
cannot derecognize the asset.

## Reversal, conflict and failure policy

- Exact retries of a completed Workflow identity return the persisted result;
  changed payloads reject. Concurrent requests serialize/claim the source
  identity before posting so a source line or preview cannot create duplicate
  journal effects.
- An unconsumed source may be canceled/rejected by its owning module. A
  consumed AP line cannot be credited or reclassified to another asset until
  an accepted Workflow adjustment/reversal is completed atomically with the
  AP credit. Current AP credit posting does not expose a fixed-asset-aware
  reversal contract; treat such credits as unsupported rather than allowing a
  partial journal.
- Reverse only through an explicit linked Accounting reversal or a balanced
  compensating journal, with the original source/journal retained. Never
  delete or edit a posted journal. Reverse capitalization only when dependent
  depreciation, impairment and disposal events have first been reversed or
  otherwise reconciled; do not leave an asset with an unsupported carrying
  value. A closed original period is not reopened implicitly: use an authorized
  reversal date in an open period, preserving the original posting date and
  reason. Allow at most one full reversal per posting; the entity-scoped
  reversal identity is `FIXED-ASSET-POSTING-REVERSAL` plus
  `POSTING:<postingId>`. Exact retries return its saved result, while a changed
  reversal date or reason rejects. Account deactivation does not authorize
  remapping a historical journal; exact reversals use Accounting's linked
  reversal behavior, while new correction postings require currently active
  mappings.
- Cross-entity source, asset, preview, cost center, or journal references
  reject before writes. A role mapping from another entity is never used.
- Unsupported legacy assets with free-text acquisition references remain
  `NOT_POSTED`; do not infer source IDs from descriptions or backfill journals.
  Require an audited source reconciliation and explicit migration/contract
  before consuming them.
- On any failure after a child action starts, the whole transaction rolls
  back AP status/journal, Asset evidence/status, source allocation, Accounting
  journal(s), and success audit. Failure diagnostics must not expose supplier
  personal data or secrets.

## Approval record

| Owner | State |
| --- | --- |
| Finance | **ACCEPTED** for the Finance-owned source, posting and accounting semantics in this proposal; this does not make unimplemented APIs, mappings or posting flows available. |
| Operations / Assets | Awaiting acceptance of source eligibility, evidence API, amount and dimension rules. |
| Integration / Workflow | Awaiting acceptance of transaction ownership, source identity, disposal evidence and result contract. |
| Core | Awaiting acceptance of account-role/migration changes and Workflow registration/order. |

Until each owner accepts and the decision is merged, all APIs, role additions,
migrations and posting flows above remain **PROPOSED**. No downstream issue may
claim a fixed-asset posting contract is `AVAILABLE` based on this document.
