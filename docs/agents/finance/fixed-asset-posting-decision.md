<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Fixed-asset posting decision — Finance proposal

AI-generated educational example. Not production software.

**Work package:** KS-19-007 / issue #29
**Status:** Finance proposal; not approved or available to consumers.
**Baseline audited:** `772bd1a4362bd20c0939d1e8b13c287d708f0564`
**Reversal correction checked against:** `79da33b94326902f81ed86ed0e7817e370f85fd3`

This record defines Finance's proposed posting semantics for a future
Assets/Workflow integration. It does not add a posting API, change the existing
`NOT_POSTED` behavior, authorize a Workflow registration, or make the current
Assets previews ledger evidence. Finance requests all affected owners to
record explicit decisions against the exact revised SHA on #29 before this
proposal is accepted or copied into the shared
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
  previews, and `AssetService.confirmDisposal` currently remain register
  operations. Confirmation persists an `AssetDisposalPreview`, records the
  caller-supplied proceeds estimate, and changes the asset to `DISPOSED`, but
  leaves its ledger status `NOT_POSTED`. The acquisition source is
  caller-provided text, and `AssetLedgerStatus` has no posted state or journal
  evidence. These records cannot alone authorize a journal.
- Procurement owns purchase receipts and Inventory owns physical quantities
  and cost layers. A Workflow posting must not manufacture a receipt, alter a
  Payables/Inventory table, create a second AP liability, or post cash merely
  because disposal proceeds are recorded.

**Atomic owner:** the future Workflow command owns the single transaction that
coordinates Payables, Accounting, Assets source allocation/evidence and
Platform audit. Before checking capacity or posting AP, it locks a
Workflow-owned invoice-posting gate keyed by `(entityId, invoiceId)`, then a
line-capacity record keyed by `(entityId, invoiceId, lineNumber)`, always in
that order. The invoice gate serializes first posting across different lines;
the line lock serializes different assets drawing from the same line. A
separate per-asset allocation identity handles exact replay. The first
successful command for an approved, matched but unposted invoice invokes
`PayablesService.postInvoice` once. Later allocations observe the `POSTED`
invoice and create only their net reclassification; they never post AP or tax
again. Every child call joins the same database transaction. Accounting
remains the sole journal writer; Payables remains the AP subledger owner;
Operations remains the Assets register owner. Failure injection must prove
that a failed mapping, closed period, over-allocation or later step leaves no
partial AP, asset, allocation, journal or success-audit state.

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
API and persistence change. The role check was introduced in `V05002`; the
current Accounting migration head is `V05004`, integrated by PR #663
(`f9a97d44e6f8300f61a395173ab787d8b743a9c5`). That migration widens `role` to
`VARCHAR(64)` and adds the payroll/reimbursement roles. A future append-only
`V05005` must preserve the existing column and role values while extending the
`ck_account_mapping_role` check with these eight proposed roles; never reuse
or edit `V05004`. Update `AccountRole` and
`JdbcAccountingService.validateRoleType` / `expectedType` for each proposed
`AccountType`. Mapping defaults, if supplied, must be configurable chart
mappings, not embedded in posting code.

The canonical application already enables `spring.flyway.out-of-order=true`
with migration and checksum validation. Accounting verification must retain
the existing migration coverage, test every proposed role's expected type and
reject wrong-type mappings, and extend `AccountingFileMigrationUpgradeTest`
with a file-H2 upgrade from the integrated `V05004` schema through `V05005`,
preserving the chart, seeded payroll/reimbursement accounts, any explicitly
configured mappings, journals and migration history. Core owns
registration and migration discovery; it must verify that a fresh install and
an upgrade from the prior integrated database (including one already at Demo
Data `V25001`) produce equivalent schemas with `V05005`, `V19002` and
`V23001`. This follows the existing migration policy; it neither requests a
Flyway setting change nor authorizes a migration or registration in this
decision issue. Never use `repair`, `baseline`, `clean`, or ignored validation
to bypass migration history.

## Eligible sources and amount rules

### Capitalization

The initial source contract is a same-entity Payables `EXPENSE` invoice line:

- The invoice must be same-entity `EXPENSE`, `APPROVED` and `MATCHED` when
  Workflow posts it, or already `POSTED` for reclassification. It must not be
  disputed; a posted credit against the source line makes it ineligible.
- Workflow resolves the invoice and stable line number through the public
  Payables API. `Asset.acquisitionReference` is caller-provided and not
  verified; it is descriptive only and never proves source eligibility or
  consumption. The authoritative source is `(entityId, invoiceId, lineNumber)`.
- The positive allocation is exact cents. Its maximum is the source line's
  net amount less all committed allocations for that line; recoverable tax is
  excluded. A line may fund distinct assets through distinct allocations,
  provided their aggregate never exceeds the eligible net. The allocation
  identity is `(entityId, invoiceId, lineNumber, assetId)`: that asset may
  consume this line once, and its recorded cost must equal its allocation.
  “Consumed” therefore means this per-asset allocation is committed, not that
  the entire source line is unavailable to every other asset. Tax is not
  reclassified: AP retains its `INPUT_VAT` line and gross AP balance.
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
the public `PayablesService.postInvoice` once while holding the invoice gate
and line-capacity lock, then reclassifies only the requested net allocation.
Both journals and AP status must commit or roll back together. Later
allocations against that invoice see `POSTED` and create only their
reclassification. If a separate Payables post wins before Workflow invokes
`postInvoice`, the allocation attempt rolls back without consuming capacity;
an exact retry after that post commits sees `POSTED` and reclassifies only.
For an invoice already posted, only the reclassification is created: AP, tax,
payment and invoice history are unchanged. This distinction prevents a
second AP or tax posting.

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
- `AssetService.confirmDisposal(...)` persists and returns an
  `AssetDisposalPreview` after checking the reviewed revision; its stable,
  entity-scoped `id` is the proposed `confirmedDisposalId`. It is sufficient
  to identify the operationally confirmed disposal and its date, reference,
  reason and explicitly recorded proceeds value, including `0.00`. It remains
  a non-posting estimate (`ledgerStatus` is `NOT_POSTED`): it does not prove a
  receivable, cash receipt or posted journal. Match the preview's entity and
  asset to the command. For positive proceeds, require a separately accepted
  and integrated entity-scoped public proceeds-evidence contract before
  debiting `ASSET_DISPOSAL_CLEARING`; that immutable evidence must have a
  stable evidence ID, link to the confirmed disposal, identify the
  counterparty/obligation, and establish the exact amount, functional currency
  and effective date/status of the amount owed. Until that producer evidence
  and the Assets journal-evidence API are available, positive-proceeds
  disposal posting remains blocked. A confirmed `0.00` proceeds value creates
  no clearing line; it does not imply a cash or receivable event.
- For depreciation, impairment and disposal, source consumption and Asset
  journal evidence are unique by entity, source event and affected
  asset/period. AP capitalization instead uses the line-capacity and
  per-asset identities above: different assets may receive separate
  allocations within the remaining net amount, while a specific allocation
  cannot be consumed twice. Exact retries return the same result and journal
  IDs; a changed asset, amount, date, currency, source or cost center under
  the same per-asset identity rejects.

### Dimensions, dates and periods

All journal amounts use the legal entity's functional currency and exact
two-decimal values. Do not convert FX or round again. Each line snapshots the
active same-entity Accounting cost center effective for the asset on the
posting date. Resolve it from the asset's registered assignment and the
public `AssetService.transfers` history, ordered by effective date and
persisted transfer ID; fail closed if that evidence cannot establish the
assignment. Use the same cost-center snapshot on both sides of each event
journal. An unassigned asset uses `null` on every line.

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

In this proposal, `reversePosting` is defined only for a capitalization
posting. It does not reverse the AP source journal; reversal semantics for
depreciation, impairment and disposal require separate owner decisions.

`FixedAssetPostingResult` should expose the stable result ID, entity/asset,
event kind, source type/reference, posting date, functional currency, exact
amount, source journal ID(s), and resulting Accounting journal ID(s). Lists
must be immutable. All commands validate entity ownership and administrator
access. Stable source identities are derived from public document/event IDs,
not caller-invented free text. The line-level key protects the aggregate
capacity; the per-asset key provides one idempotent allocation within that
capacity. For a reversal result, source type/reference report the linked
Accounting journal's source pair; Workflow's reversal idempotency identity is
separate and must not replace those values:

| Scope | Stable identity | Purpose |
| --- | --- | --- |
| Invoice posting gate | `(entityId, invoiceId)` | Serialize the one AP/tax posting across all invoice-line allocations. |
| AP line capacity | `(entityId, invoiceId, lineNumber)` | Serialize and bound the sum of all committed allocations; not an exclusive one-time source claim. |
| Per-asset allocation | `(entityId, invoiceId, lineNumber, assetId)` | Exact replay returns the saved allocation and journal; changed payload rejects. |

| Event | Accounting source type | Stable source reference |
| --- | --- | --- |
| AP expense-line capitalization | `FA-CAPITALIZATION` | `AP:<invoiceId>:LINE:<lineNumber>:ASSET:<assetId>` |
| Depreciation | `FA-DEPRECIATION` | `ASSET:<assetId>:PERIOD:<YYYY-MM>` |
| Impairment | `FA-IMPAIRMENT` | `ASSET:<assetId>:IMPAIRMENT:<previewId>` |
| Disposal | `FA-DISPOSAL` | `ASSET:<assetId>:DISPOSAL:<confirmedDisposalId>` |

The table defines Accounting source identities for forward asset journals
only. Reversal has two distinct identities: Workflow's durable idempotency
identity is `FA-POSTING-REVERSAL` with `POSTING:<postingId>`, scoped to the
legal entity; this pair is not an Accounting source type/reference. Workflow
must reverse only the stored asset reclassification journal by calling
`AccountingService.reverseJournal(actor, entityId, originalJournalId,
reference, reversalDate, reason)`. Accounting creates the linked journal with
the fixed source pair `REVERSAL` / `JOURNAL-<originalJournalId>`; `reference`
is a separate unique journal reference supplied to the method. Workflow must
persist and reuse the same reference, date and reason for an identical retry.
Accounting validates forward `sourceType` values against
`[A-Z0-9][A-Z0-9_-]{0,19}`; each proposed forward value above conforms to that
grammar and its 20-character limit.

Workflow owns durable line-capacity, per-asset allocation, and
source-to-journal evidence, including the AP source journal where applicable.
The line-capacity record is locked before checking or changing the aggregate;
allocation records are unique by the per-asset identity above. Accounting
remains the authoritative journal record. Operations must add an Assets-owned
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
| Finance / Accounting | Add the proposed eight roles in append-only `V05005`, update role-type validation and expose mappings without hard-coded account IDs; preserve `V05004` and its applied roles/migrations. |
| Operations / Assets | Accept source and dimension semantics; identify `AssetDisposalPreview.id` as the confirmed operational disposal identity; add entity-scoped posted-evidence/status APIs and immutable journal/source evidence, with an additive Assets migration (proposed `V19002`) if persistence is needed. |
| Integration / Workflow | Own the single transaction, serialized line capacity, per-asset idempotency, and result API; consume separately accepted proceeds evidence for positive disposal proceeds and coordinate its producing public contract before Workflow migration (proposed `V23001`) and registration are approved. |
| Core | Own module/app registration and verify the existing out-of-order, validated migration policy for `V05005`, `V19002`, and `V23001` on fresh and upgraded databases, including those already at `V25001`. |

No migration or registration is created by this decision issue. Preserve
applied migrations. Before any proposed lower-numbered migration is
implemented, compare a fresh schema with an upgrade from the prior integrated
database under the existing validated out-of-order policy.

## Worked acceptance examples 008–018

All examples use EUR, a single legal entity, exact cents and active mapped
accounts. Each numbered example is an independent fixture except 014, which
explicitly reverses 009; 012 and 013 assume no prior impairment. Examples
015–017 use an already-posted expense invoice line and exercise only its
capitalization allocations. These are balanced contract fixtures, not
statutory tax/accounting advice. AP's purchase tax is illustrative and remains
unchanged by asset capitalization.
“Source journal” is the immutable AP journal; a “reclass journal” changes
expense classification only.

| Example | Event and independently calculated expected result |
| --- | --- |
| 008 — New AP purchase | A matched/approved expense invoice line is net `1,200.00`, recoverable input tax `240.00`, gross `1,440.00`. AP posts Dr `EXPENSE 1,200.00`, Dr `INPUT_VAT 240.00`, Cr `ACCOUNTS_PAYABLE 1,440.00`. In the same Workflow transaction, capitalization posts Dr `FIXED_ASSET_COST 1,200.00`, Cr `EXPENSE 1,200.00`. Combined balances: Dr fixed asset `1,200.00`, Dr input VAT `240.00`, Cr AP `1,440.00`; no cash or second AP credit. |
| 009 — Previously expensed AP line | The same `1,200.00` net line is already posted. On an open reclassification date, post only Dr `FIXED_ASSET_COST 1,200.00`, Cr `EXPENSE 1,200.00`. AP remains Cr `1,440.00` before settlement; VAT stays Dr `240.00`; no new AP journal, payment or cash line is created. |
| 010 — Depreciation | An accepted preview is exactly `90.00`. Post Dr `DEPRECIATION_EXPENSE 90.00`, Cr `ACCUMULATED_DEPRECIATION 90.00`. Both sides equal `90.00`; the preview amount is not recalculated. |
| 011 — Impairment | An accepted impairment amount is `60.00`. Post Dr `IMPAIRMENT_LOSS 60.00`, Cr `ACCUMULATED_IMPAIRMENT 60.00`. Both sides equal `60.00`; future depreciation uses the Assets-approved carrying-value calculation. |
| 012 — Disposal gain | Cost `1,200.00`, accumulated depreciation `900.00`, accumulated impairment `0.00`, net book value `300.00`. The confirmed disposal preview records estimated proceeds `350.00`; separate accepted proceeds-due evidence establishes the receivable for `350.00`. Post Dr accumulated depreciation `900.00`, Dr `ASSET_DISPOSAL_CLEARING 350.00`, Cr `FIXED_ASSET_COST 1,200.00`, Cr `ASSET_DISPOSAL_GAIN 50.00`. Debit and credit each equal `1,250.00`. A later separately evidenced settlement posts Dr `CASH 350.00`, Cr `ASSET_DISPOSAL_CLEARING 350.00`. |
| 013 — Disposal loss | Cost `1,200.00`, accumulated depreciation `900.00`, accumulated impairment `0.00`, net book value `300.00`. The confirmed disposal preview records estimated proceeds `250.00`; separate accepted proceeds-due evidence establishes the receivable for `250.00`. Post Dr accumulated depreciation `900.00`, Dr `ASSET_DISPOSAL_CLEARING 250.00`, Dr `ASSET_DISPOSAL_LOSS 50.00`, Cr `FIXED_ASSET_COST 1,200.00`. Debit and credit each equal `1,200.00`. Cash settlement, if/when it occurs, remains a separate `250.00` cash/clearing event. |
| 014 — Reverse reclassification | Before any depreciation, impairment or disposal, call `AccountingService.reverseJournal` once for example 009's stored reclass journal (never its AP source journal) in a current open period. The linked reversal uses Accounting source pair `REVERSAL` / `JOURNAL-<originalReclassJournalId>` and a separate unique journal `reference`; Workflow's `FA-POSTING-REVERSAL` / `POSTING:<postingId>` identity is only its idempotency key. Post Dr `EXPENSE 1,200.00`, Cr `FIXED_ASSET_COST 1,200.00`; both sides equal `1,200.00`. An identical retry returns the saved result and linked journal; changed reversal data rejects. Do not create a compensating journal. AP, input tax, payment and cash remain unchanged. Preserve both journals and the original posting date; do not reopen a closed period. |
| 015 — Split AP-line allocation | An already-posted line has net `1,200.00`, input tax `240.00`, and gross AP `1,440.00`. Allocate `750.00` to Asset A and `450.00` to Asset B. The persisted line aggregate is exactly `1,200.00`; reclass journals debit `FIXED_ASSET_COST` and credit `EXPENSE` by `750.00` and `450.00` respectively. No second AP or tax posting occurs, and remaining line capacity is `0.00`. |
| 016 — Over-allocation | On a posted `1,200.00` net line with `750.00` already allocated, Asset B requests `450.01` while only `450.00` remains. Reject before creating a new allocation, asset evidence, journal or success audit. The committed `750.00` remains unchanged; AP and tax remain unchanged. A `450.00` request would reach, but not exceed, the line limit. |
| 017 — Concurrent allocations and retry | On a posted `1,200.00` line with `700.00` allocated to Asset A, concurrent requests allocate `300.00` to B and `201.00` to C. If B commits first, the aggregate is `1,000.00`, `200.00` remains and C rejects; if C commits first, the aggregate is `901.00`, `299.00` remains and B rejects. Both cannot commit (`1,201.00`); the rejected request writes no allocation, asset evidence, journal or success audit. An exact concurrent retry of A's same `700.00` allocation returns the saved result and journal without increasing the aggregate; changing that payload to `701.00` rejects. If a separate Payables post wins before Workflow, its allocation attempt rolls back; an exact retry after AP commits reclassifies only. |
| 018 — Disposal with zero proceeds | Cost `1,200.00`, accumulated depreciation `900.00`, accumulated impairment `0.00`, net book value `300.00`. The confirmed disposal preview explicitly records proceeds `0.00`; no proceeds-due evidence or clearing line is created. Post Dr accumulated depreciation `900.00`, Dr `ASSET_DISPOSAL_LOSS 300.00`, Cr `FIXED_ASSET_COST 1,200.00`. Debit and credit each equal `1,200.00`; no cash or receivable is implied. |

Future regression evidence must assert: 008 has one AP credit and fully
reconciles after both journals; 009 leaves AP/tax/payment balances unchanged
and replays the same reclassification; 010/011 post the accepted snapshot
amount once; 012/013 reconcile cost and contra balances, compute the exact
gain/loss only with separate accepted proceeds-due evidence, and never debit
`CASH` before a separate settlement source; 014 reverses only 009's exact
reclass journal through one linked Accounting reversal, leaves AP/tax/payment
unchanged, and cannot create a second financial effect on retry; 015 reconciles
multiple assets against one line without a second AP/tax effect; 016 rejects
the one-cent overage without partial effects; and 017 preserves the aggregate
limit and exact-retry identity under either serialized order; 018 records
zero proceeds without a clearing, receivable or cash line. Every case also
rejects cross-entity IDs and rolls back all writes on a closed period or
missing/inactive mapping. These are acceptance requirements for the future
Workflow/Assets implementation, not tests claimed as already run.

For disposal, `NBV = cost - accumulated depreciation - accumulated
impairment`; `gain = max(proceeds - NBV, 0)` and
`loss = max(NBV - proceeds, 0)`. Disposal derecognizes cost and all contra
balances. The `AssetDisposalPreview` amount alone cannot establish positive
proceeds owed or debit `ASSET_DISPOSAL_CLEARING`; use the separately accepted
proceeds-due evidence. An explicitly confirmed zero amount produces no
clearing line. Settlement alone cannot derecognize the asset.

## Reversal, conflict and failure policy

- Exact retries of a completed per-asset allocation identity return the
  persisted result; changed payloads reject. Concurrent requests for
  different assets serialize on the Workflow-owned line-capacity identity
  before any AP posting or reclassification, so the aggregate cannot exceed
  eligible net.
- An unconsumed source may be canceled/rejected by its owning module. A
  committed allocation is immutable except through an accepted Workflow
  adjustment/reversal. A posted AP credit against a line with allocations is
  unsupported until the AP credit and any affected allocations can be
  adjusted atomically; current AP credit posting has no fixed-asset-aware
  reversal contract, so fail closed rather than create a partial journal.
- For a capitalization reversal, call `AccountingService.reverseJournal` only
  for that posting's stored asset reclassification journal. Never reverse its
  Payables/AP source journal, and never add a compensating journal: the linked
  reversal is the sole financial effect. Keep the original source and journal;
  never delete or edit a posted journal. Reverse capitalization only when
  dependent depreciation, impairment and disposal events have first been
  reversed under their separately accepted contracts or otherwise reconciled;
  do not leave an asset with an unsupported carrying value. A closed original
  period is not reopened implicitly: use an authorized reversal date in an
  open period, preserving the original posting date and reason.
- Workflow serializes one durable reversal per entity/posting using
  `FA-POSTING-REVERSAL` / `POSTING:<postingId>` as an idempotency identity only;
  it must not pass those values as Accounting source fields. Accounting's
  linked reversal records source type `REVERSAL` and source reference
  `JOURNAL-<originalJournalId>`; the unique journal `reference` is a separate
  argument to `reverseJournal`. An identical retry returns the saved Workflow
  result and same linked journal; changed reversal date, reason or reference
  rejects without another financial effect. Account deactivation does not
  authorize remapping a historical journal; exact reversals use Accounting's
  linked reversal behavior, while new correction postings require currently
  active mappings.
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
| Finance | **PENDING decision** on this reversal correction; its REVISE decision on PR #409 SHA `c90e4ac5dda8b4a87b49e9a8fc4b84c29465c8ec` is not acceptance of this revision. |
| Operations / Assets | **PENDING decision** on this exact revision; prior disposal-source review activity does not accept the reversal correction. |
| Integration / Workflow | **PENDING decision** on this reversal correction; its REVISE decision on PR #409 SHA `c90e4ac5dda8b4a87b49e9a8fc4b84c29465c8ec` is not acceptance of this revision. |
| Core | **PENDING decision** on this reversal correction; its REVISE decision on PR #409 SHA `c90e4ac5dda8b4a87b49e9a8fc4b84c29465c8ec` is not acceptance of this revision. |

Until Finance, Operations, Integration and Core explicitly accept this exact
revision on #29 and the decision is merged, all APIs, role additions,
migrations and posting flows above remain **PROPOSED**. The revised accepted
semantics, not closure of #348–#350 or this proposal alone, gate #29/#30/#31;
consumers must also wait for their required producer APIs to be integrated.
No unimplemented contract is `AVAILABLE` to consumers.

## Append-only correction: Assets reversal evidence and zero-disposal regression (#395)

This correction responds to Operations/Assets review #564 of PR #540 head
`af93f1ff2d3f412103eaef8778a9ec96d60795d1` (merged as
`40ffb25583b4ae94ec5e81c75f7c14282320753d`, proposal blob
`6e0a4dad9ffca282a4a92832f5bab406e22ce7fe`). It supplements that merged
proposal without rewriting its review history or making any contract
available. Operations' REVISE decision applies to the earlier exact revision;
all affected owners must decide on this correction's exact SHA.

### Assets-owned capitalization-reversal evidence and status

The integrated `AssetLedgerStatus` has only `NOT_POSTED` and `PREVIEW_ONLY`;
the current Assets service has no posted-journal evidence or reversal-status
operation. `confirmDisposal` remains an operational, non-posting action. The
proposed Assets contract must therefore add immutable evidence for a successful
capitalization reversal rather than changing or deleting the original
capitalization evidence.

Each reversal evidence event must identify the same-entity asset, the original
Assets capitalization-evidence ID and Workflow posting/allocation ID, the
original Accounting reclassification-journal ID, and the linked Accounting
reversal-journal ID. It also retains the effective reversal date, stable
reference, reason, actor and creation time. These are references to
owner-verified public records, not copied or directly modified Accounting
rows; do not add cross-module table access or foreign keys. Before recording,
Assets verifies that the original evidence belongs to the asset and entity and
that Accounting's reversal journal is the exact linked reversal of that
reclassification journal, not the Payables/AP source journal. Preserve
Accounting's `REVERSAL` / `JOURNAL-<originalJournalId>` source pair and separate
journal reference. Reversal remains the one linked Accounting reversal: do
not reverse AP and do not create a compensating journal.

The evidence is unique to the original capitalization posting. An exact retry
returns its saved evidence without another financial effect; a changed retry,
cross-entity or mismatched journal link, or second reversal rejects before
writing. Both the original and reversal evidence remain queryable. The
Assets-owned current ledger status is derived from that append-only history:
`NOT_POSTED` before any capitalization; `POSTED` while any capitalization
evidence remains active; and `REVERSED` only after capitalization evidence
has existed and none remains active. Reversing one allocation does not mark
the asset `REVERSED` while another capitalization allocation remains posted.
`PREVIEW_ONLY` remains an estimate state, not journal evidence. A later
accepted capitalization may produce `POSTED` again, but never rewrites the
prior reversal history.

### Dependent-event guard and atomicity

Assets must enforce the dependent-event guard inside its evidence write
contract, not only in a Workflow caller. Serialize reversal evidence and all
dependent asset-evidence writes on the same entity/asset ledger lock. Before
accepting a capitalization reversal, the guard must establish that no active
dependent depreciation, impairment or disposal event remains. This includes
accepted source previews that are still eligible for posting, a confirmed
`AssetDisposalPreview`, and posted dependent journal evidence without its own
accepted reversal or reconciliation evidence. A dependency stops blocking
only through an owner-approved immutable cancellation, reversal or
reconciliation record; an estimate's `NOT_POSTED` value alone is not proof
that the dependency was cleared. Missing or ambiguous evidence fails closed.

The single Workflow transaction still coordinates the linked Accounting
reversal, Assets reversal evidence/status, Workflow result and audit event.
Any failure rolls them all back, leaving the original capitalization posted
and no reversal evidence. The Assets contract must verify the reversal link
through the public Accounting boundary and must not create journals. These
semantics require explicit Operations/Assets, Finance/Accounting,
Integration/Workflow and Core acceptance before any producer or consumer is
implemented or exposed.

### Confirmed-zero disposal regression requirement

The current Assets tests cover successful positive-proceeds disposals and a
zero-proceeds request rejected for a draft asset, but do not successfully
confirm a zero-proceeds disposal. Future regression coverage must exercise the
public `reviewDisposal` and `confirmDisposal` path with exact proceeds
`0.00`, then verify the persisted `AssetDisposalPreview` records `0.00`, the
operational asset is `DISPOSED`, and its ledger status remains `NOT_POSTED`.
Verify an exact retry returns the saved preview and that no Accounting
journal, clearing/receivable evidence or cash event is created. This is a
required future test, not a test run or evidence of an available posting API.

### Exact-revision decisions and remaining gates

| Owner | Decision on this append-only correction |
| --- | --- |
| Finance / Accounting | **ACCEPT as a proposed boundary** — #29 comment [7817478652](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7817478652). |
| Operations / Assets | **ACCEPT as a proposed boundary** — #29 comment [7807631395](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7807631395), review issue #608. |
| Integration / Workflow | **ACCEPT as a proposed boundary** — #29 comment [7804748421](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7804748421), review issue #607. |
| Core | **ACCEPT as a proposed boundary** — #29 comment [7802169141](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7802169141), review issue #606. |

The positive-proceeds evidence producer is assigned to Receivables by the
owner decision in #29 comment
[7815977929](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7815977929),
with its documentation proposal tracked separately in #643. This identifies
ownership but does not accept the broader fixed-asset posting proposal or make
the proposed producer available. Until the applicable exact-revision decisions
and required producer APIs are integrated, #29 and dependent posting/Workflow
work remain blocked. No application API, migration, registration, posting
behavior or test result is claimed here.

## Append-only reconciliation: PR #604 decisions and positive-proceeds owner (#29)

This entry reconciles the approval table for the append-only correction above
against exact owner decisions on parent issue #29. PR #604's proposal head was
`030af79cbdac0af39333c8c075d39eb1973bda2f`, merged as
`b71322079dde7085363e64a3d82b33aa30f12357`; its document blob
`313736cac35e5909ff09270ebdb2aab7e1d74ab3` is unchanged at the current base
`origin/master` `08701e2f3057ea1afd3fc553d44ab37de289b9c3`.

| Owner | Decision on the PR #604 correction only |
| --- | --- |
| Finance / Accounting | **ACCEPT as a proposed boundary** — #29 comment [7817478652](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7817478652). |
| Core | **ACCEPT as a proposed boundary** — #29 comment [7802169141](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7802169141), review issue #606. |
| Integration / Workflow | **ACCEPT as a proposed boundary** — #29 comment [7804748421](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7804748421), review issue #607. |
| Operations / Assets | **ACCEPT as a proposed boundary** — #29 comment [7807631395](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7807631395), review issue #608. |

These decisions accept only the correction's Assets-owned immutable
capitalization-reversal evidence and derived status, dependent-event guard,
and future confirmed-zero disposal regression requirement. This table
supersedes the pending-decision rows immediately above for that correction
only. It does not alter historical decisions on the broader proposal, accept
the full posting map, add any API, mapping, migration or Workflow registration,
or make a proposed contract available. The broader posting decision remains
**PROPOSED** and #29 remains blocked pending its own exact-revision acceptance
and required producer availability.

### Positive-proceeds evidence ownership

The owner decision on #29 comment [7815977929](https://github.com/kabutz/kitchensink/issues/29#issuecomment-7815977929)
assigns positive fixed-asset disposal proceeds to **Receivables-owned evidence**,
not an Assets-owned “proceeds due” record and not a deferred path. The earlier
positive-proceeds evidence requirement in this proposal therefore means a
future accepted Receivables source contract linked to the operational
`AssetDisposalPreview.id`; the preview's proceeds remain a non-posting estimate
and cannot assert a receivable, cash receipt or journal.

Issue #643, **Specify Receivables-owned asset-disposal proceeds evidence**, is
the separate documentation proposal for that producer. PR #657 merged the
proposal into master, but #643 remains open in review for exact-revision
acceptance; its proposed API is not implemented or available to consumers.
Until the proposal is accepted and its producer is implemented and integrated,
positive-proceeds disposal posting remains blocked; #263 remains blocked on
#643. The explicit `0.00` disposal in example 018 is unchanged: it needs no
proceeds evidence and creates no clearing, receivable or cash effect.

Do not substitute a current Receivables `SALES` or `MANUAL` invoice for this
evidence: those posting paths credit revenue (and may post output VAT), rather
than establishing disposal proceeds against the proposed asset-disposal
clearing role. Any later cash settlement remains a separate source event.

The #604 correction's scoped approvals and the #643 ownership decision do not
approve the broader account-role mappings, posting contracts or transaction
map. No positive-proceeds source API, Assets journal-evidence API, account-role
mapping, migration, or Workflow registration is available. This
documentation-only reconciliation did not run application tests or builds.

## Append-only proposal: Receivables-owned asset-disposal proceeds (#643)

This section is the documentation-only proposal requested by #643. It
specializes the future Receivables producer boundary identified above; it does
not accept the broader fixed-asset posting map or make any API, mapping,
migration or posting path available. All contracts and examples below remain
**PROPOSED** until exact-revision owner review and implementation are complete.

### Ownership, source and identity

Receivables owns the durable customer obligation, its invoice and tax
snapshots, open balance, payment allocations, status history and the link to
its Accounting journal. Accounting owns the journal and ledger posting. Assets
remains the authority for the confirmed operational disposal:
`AssetService.confirmDisposal(...)` returns the entity-scoped
`AssetDisposalPreview.id`. Workflow must verify that exact confirmed disposal
and an approved buyer-obligation source through public APIs, then orchestrate
the Receivables and Assets effects in one transaction. Receivables must not
query Assets or Workflow tables; Assets must not create or assert AR. The
existing module graph already permits Workflow to call both modules without
adding a reverse dependency.

Use a dedicated Receivables operation and additive invoice source type
`ASSET_DISPOSAL`, not `createManualInvoice` or the current generic revenue
posting path. The current `SALES` and `MANUAL` source types post Dr `AR` / Cr
`REVENUE` / Cr `OUTPUT_VAT`, so reusing either would misclassify proceeds.
The disposal operation posts Dr `AR` for the gross amount owed, Cr
`ASSET_DISPOSAL_CLEARING` for net proceeds, and Cr `OUTPUT_VAT` for any
explicitly resolved tax. `ASSET_DISPOSAL_CLEARING` is already proposed in this
decision; this contract adds no account role.

The immutable evidence identity is its Receivables invoice ID and is linked to
exactly one `(entityId, confirmedDisposalId)`. Store the accepted buyer
obligation reference, CRM customer ID and name/reference snapshots, net
proceeds, currency, effective date, tax category/rate/amount, gross amount,
invoice due date, status, source journal ID and creation time. The obligation
reference must identify the approved sale/contract evidence; the disposal
preview's estimated proceeds alone is not proof that a buyer owes that amount.
The invoice reference and source key are unique within the entity. An exact
retry for `(entityId, sourceKey)` returns the same invoice ID; a changed
customer, disposal, obligation reference, amount, currency, date or tax input
rejects without a second invoice or journal. A second source key cannot create
a second receivable for the same confirmed disposal.

### Candidate public contract (PROPOSED, not implemented)

The candidate API remains in `org.kitchensink.erp.receivables.api` and uses
Receivables-owned IDs and snapshots. Workflow supplies the exact disposal ID
only after public Assets verification; Receivables independently validates the
entity, customer, actor, and its local source identity/idempotency payload.
Workflow remains responsible for validating the disposal and buyer-obligation
source through their owning public APIs.

```java
public interface ReceivablesService {
    long createAssetDisposalReceivable(
            Actor actor, long entityId, String reference, String sourceKey,
            long confirmedDisposalId, String buyerObligationReference,
            long crmAccountId, BigDecimal netProceeds, String currency,
            LocalDate effectiveDate, String taxCategoryCode);

    void postAssetDisposalReceivable(Actor actor, long entityId, long invoiceId);

    void cancelDraftAssetDisposalReceivable(
            Actor actor, long entityId, long invoiceId, String reason);

    AssetDisposalReceivable assetDisposalReceivable(
            Actor actor, long entityId, long invoiceId);

    AssetDisposalReceivable assetDisposalReceivableForDisposal(
            Actor actor, long entityId, long confirmedDisposalId);
}
```

`AssetDisposalReceivable` is a proposed immutable view over that Receivables
invoice, with the invoice ID serving as the stable evidence ID. Its status is
`DRAFT`, `POSTED`, `PARTIALLY_SETTLED`, `SETTLED`, `CANCELLED` or `REVERSED`;
settlement status is derived from the posted invoice's open balance and
append-only allocation history. `POSTED` evidence freezes its buyer, disposal,
obligation, amount, currency, tax and effective-date snapshots. A draft can be
cancelled with a reason and remains queryable; it has no journal or open
balance. The existing Receivables `allocatePayment` operation can target the
posted invoice ID, so ordinary same-entity payment receipts, allocations,
statements, aging and collections continue to use their existing public APIs.

### Tax, amount and period rules

`netProceeds` means the same tax-exclusive consideration recorded by the
confirmed disposal and used to calculate its gain or loss. The customer owes
`grossAmount = netProceeds + taxAmount`; tax must not be included in the
clearing credit or in the disposal gain/loss formula. Resolve the supplied
entity tax category using the existing dated Pricing tax-rule boundary and
persist its category, rate and amount as immutable snapshots. A missing,
ambiguous or unsupported tax rule is an error, not an implicit zero-tax
decision. A zero-tax case requires an explicit effective zero-rate/exempt
rule. This proposal uses tax-exclusive rates; a tax-inclusive disposal quote
must be rejected until a separate accepted contract defines how it maps to
the confirmed net proceeds. There is no implied tax-law classification or
automatic FX conversion.

The invoice currency must equal the entity's functional currency and the
evidence must use exact currency cents. `effectiveDate` is the confirmed
disposal/obligation date, and the Pricing rule is selected for that date. The
Receivables due date is snapshotted from entity payment terms at posting. The
effective date's Accounting and Platform periods must both be open; closed
periods reject without partial evidence or journal, and the service must not
silently shift the invoice date. Any later authorized correction uses an
explicit date in an open period and preserves the original event and journal.
The posting must use the active same-entity `AR`, `OUTPUT_VAT` when applicable,
and proposed `ASSET_DISPOSAL_CLEARING` mappings.

### Worked ledger and settlement examples

The following deterministic examples extend #29 examples 012/013. They use
one entity, EUR, explicit zero-rate tax rules unless stated otherwise, and no
prior impairment. They are proposal fixtures, not statutory tax/accounting
advice or evidence that these postings are available.

| Case | Receivables evidence and settlement | Asset disposal journal and reconciliation |
| --- | --- | --- |
| 012 — gain, unpaid | Confirmed disposal `D-012`; approved buyer obligation `SALE-012`; net proceeds `350.00`, tax `0.00`, gross AR `350.00`. Post Dr `AR 350.00`, Cr `ASSET_DISPOSAL_CLEARING 350.00`. | Cost `1,200.00`, accumulated depreciation `900.00`, NBV `300.00`: Dr accumulated depreciation `900.00`, Dr clearing `350.00`, Cr fixed-asset cost `1,200.00`, Cr disposal gain `50.00`. Each journal balances; clearing nets to `0.00`. A later `350.00` customer payment posts Dr `CASH` / Cr `AR`; it does not change the asset journal or clearing. |
| 012T — taxable proceeds | For the same `350.00` net proceeds and an explicit tax-exclusive `20.00%` rule, tax is `70.00`, gross AR is `420.00`. Post Dr `AR 420.00`, Cr clearing `350.00`, Cr `OUTPUT_VAT 70.00`. | The disposal journal remains the 012 journal with `350.00` proceeds and `50.00` gain. Clearing nets to zero; the tax is not gain and is not included in the clearing amount. |
| 013 — loss, partial receipt | Confirmed disposal `D-013`; approved buyer obligation `SALE-013`; net/gross `250.00`, tax `0.00`. Post Dr `AR 250.00`, Cr clearing `250.00`. A `200.00` receipt allocated to the invoice leaves `50.00` open; a later `50.00` receipt closes it. | Cost `1,200.00`, accumulated depreciation `900.00`, NBV `300.00`: Dr accumulated depreciation `900.00`, Dr clearing `250.00`, Dr disposal loss `50.00`, Cr fixed-asset cost `1,200.00`. Clearing nets to zero. A `300.00` payment against this `250.00` invoice may allocate only `250.00`; the remaining `50.00` stays unapplied and cannot alter the disposal proceeds. |
| 018 — zero proceeds | Confirmed proceeds `0.00` create no disposal receivable, buyer AR, tax line or clearing line. No customer receipt is implied. | Retain example 018 unchanged: Dr accumulated depreciation `900.00`, Dr disposal loss `300.00`, Cr fixed-asset cost `1,200.00`; no clearing, receivable or cash effect. |

### Cancellation, credit and reversal boundaries

- An exact create retry returns its saved invoice/evidence ID without another
  invoice, tax snapshot, journal or audit effect. A conflicting retry, foreign
  entity/customer/disposal ID, duplicate disposal claim, currency mismatch,
  missing obligation reference, invalid amount or unavailable account/period
  rejects before writes. A draft cancellation records its reason and history;
  it never posts a journal and does not erase the idempotency record.
- Partial settlement is supported through existing invoice allocations; the
  residual remains open. Over-allocation is rejected. An excess receipt stays
  unapplied. Settlement posts Dr `CASH` / Cr `AR` only and never credits
  clearing again or changes the asset's gain/loss.
- A posted evidence record cannot be cancelled or edited. A credit note that
  changes consideration must debit clearing (and debit `OUTPUT_VAT` for the
  credited tax) and credit AR; it cannot use the ordinary revenue-credit
  path. Because this would reopen clearing against the posted disposal journal,
  Workflow must coordinate the credit with an accepted reversal/adjustment of
  that exact Assets disposal journal in one transaction. Until such disposal
  correction behavior is separately accepted and integrated, reject posted
  credits/reversals that would leave the clearing account or customer balance
  inconsistent. If any amount has already been settled, reversing the exact
  payment allocation and any resulting cash refund also requires its accepted
  public Receivables refund path; do not synthesize cash or erase allocations.
- Illustrative full reversal of the unpaid 012 case in a later open period:
  the Receivables credit posts Dr clearing `350.00`, Cr AR `350.00`; the
  linked Accounting reversal of the asset disposal journal posts Dr fixed-asset
  cost `1,200.00`, Dr disposal gain `50.00`, Cr accumulated depreciation
  `900.00`, Cr clearing `350.00`. Both reversal journals balance and offset
  their respective originals; clearing again nets to zero, AR is zero, and no
  cash is created. This is a required future Workflow/Assets correction
  scenario, not an available disposal-reversal API. Use Accounting's linked
  reversal contract, preserve original records and dates, and never backdate
  into a closed period.

### Persistence, module edges and remaining gates

Implementation requires an additive Receivables migration in its reserved
`V11001`–`V11999` block for the source identity, immutable buyer/disposal/tax
snapshots, entity-scoped idempotency/uniqueness and lifecycle history. Any
foreign keys are Receivables-local only; do not add a foreign key or query to
an Assets or Workflow table. Receivables keeps its existing Pricing and
Accounting dependencies; Workflow uses their public APIs and owns cross-module
transaction orchestration. No applied migration is edited. This proposal does
not add application code, a migration, account mapping, Core registration or
an API, and it does not unblock #263 or authorize the broader #29 posting map.

After this proposal's PR merges, request exact-revision decisions on the
Receivables producer boundary from Operations/Assets, Integration/Workflow and
Core. Until those owners accept the contract, the required tax/obligation
evidence and linked disposal correction semantics are resolved, and the
producer plus required Workflow integration are implemented and integrated,
all signatures above remain **PROPOSED** and positive-proceeds disposal
posting remains blocked.

## Append-only correction for Core and Integration REVISE decisions

This addendum responds to the exact-revision Core and Integration decisions on
the preceding proposal. It is appended without changing or removing the
earlier record. It supersedes any earlier statement in this file that proposes
Workflow `V23001` for fixed-asset persistence, or that implies existing direct
Payables/Receivables credit paths are already guarded by Workflow. Finance and
Operations decisions on an earlier document blob do not carry forward to this
revision.

### Workflow migration and verification correction

Workflow `V23001__shipment_cost_posting.sql` is already integrated and
immutable. The fixed-asset Workflow-owned invoice-posting gate, line-capacity
and allocation records, and source-to-journal posting evidence require a new,
append-only Workflow migration `V23002` in
`erp-workflow/src/main/resources/META-INF/kitchensink/workflow/db/migration/`.
Do not edit, reuse, or claim `V23001` for this work. `V23002` and its schema
remain proposed; this decision does not create or apply a migration.

Core's registration and upgrade verification must retain the canonical
validated, out-of-order Flyway policy and Workflow migration location. Extend
the registration coverage to discover and apply both `V23001` and `V23002`,
verify a fresh database and an upgrade from a populated database already at
Demo Data `V25001`, preserve the pre-existing migration history and checksums,
and compare the resulting Workflow schemas. Include the relevant proposed
`V05005` Accounting and `V19002` Assets migrations in the integrated migration
set; do not use `repair`, rewrite an applied migration, or suppress validation.
These are acceptance requirements, not completed verification results.

### Transaction, isolation, and lock order

Every fixed-asset allocation command must execute in one database transaction
at `READ_COMMITTED`, with child Payables, Accounting, and Assets calls joining
that transaction (no independent `REQUIRES_NEW`). Use persisted, entity-scoped
Workflow rows as database serialization points, not JVM locks: create/find
the unique invoice gate `(entityId, invoiceId)` and lock it with
`SELECT ... FOR UPDATE`; then create/find and lock the unique line-capacity
row `(entityId, invoiceId, lineNumber)` the same way. Only after both locks
are held may Workflow re-read the invoice and line through Payables' public
contract and sum committed allocations. The locked capacity row serializes
all Workflow writers for that aggregate; its unique key and the per-asset
unique identity protect concurrent creation and exact replay. Do not rely on
an aggregate query, a process-local lock, or predicate/gap-lock behavior to
prevent over-allocation.

The required lock order for this command is:

1. Workflow invoice-posting gate `(entityId, invoiceId)`.
2. Workflow AP-line capacity `(entityId, invoiceId, lineNumber)`.
3. Payables' entity and invoice rows, in that order.
4. Accounting journal/source locks and posting.
5. Assets source/evidence lock and evidence write.

Keep this order for every path that needs more than one of these locks; do not
call back to an earlier owner after acquiring a later lock. The direct
`PayablesService.postInvoice` path does not acquire Workflow's gate or line
lock. It does lock the Payables entity then invoice row and posts Accounting
in its transaction. Therefore Workflow must re-read invoice status after its
gate and line locks. If it sees `POSTED`, it reuses the invoice's existing
journal evidence and performs only the eligible net reclassification. If it
sees `APPROVED`, it may call `postInvoice` once. If a concurrent direct post
wins the Payables row lock after that read, the current Payables command
rejects the now-`POSTED` invoice; Workflow must let that failure roll back the
entire transaction, including any capacity or allocation state. A later
transaction re-reads the committed `POSTED` invoice and can proceed without
posting AP or tax again. Do not describe the current `postInvoice` command as
idempotent for `POSTED`: it currently accepts only `APPROVED` invoices.

The line lock, source re-read, Payables call, Accounting post, Assets evidence
write, and allocation/result persistence must remain within that same
`READ_COMMITTED` transaction. A rollback, failed mapping/period check, failed
source re-read, or lock-order conflict must leave no consumed capacity,
partial journal/evidence, or success result. Add deterministic concurrency
coverage for competing allocations and a direct `postInvoice` race, including
rollback and bounded deadlock detection; a direct post that wins may cause the
Workflow attempt to roll back and be retried, but can never consume allocation
capacity on its own.

### Credit-path enforcement boundary

The previous “fail closed” language does not mean that Workflow can intercept
or prevent a direct Payables or Receivables credit: neither owner currently
calls Workflow, and Workflow's gate/line tables are not those modules' guards.
Until an owner-approved guard contract is implemented, the proposed safe
boundary is detection by Workflow before each subsequent allocation,
capitalization reversal, or disposal-credit/reversal operation. Re-read the
source through its owning public API; if a posted credit changes or makes
uncertain the eligible AP-line amount or the linked disposal receivable and
clearing evidence, reject the Workflow operation without changing allocation,
asset evidence, or journals. If the owner API cannot establish that state,
block rather than assume the source is unchanged. This check does not undo or
retroactively prevent a separately posted credit.

Payables and Finance own reconciliation of an AP credit that affects an
allocated line; Receivables owns reconciliation of a disposal-receivable
credit, with Finance and Workflow coordinating any required clearing/journal
correction. Operations owns any resulting Assets evidence correction. Do not
silently reduce prior allocations, rewrite posted records, synthesize a
compensating journal, or claim a global pre-credit guard. A stronger
pre-posting guard is a separate owner-approved contract and prerequisite.

### Required Workflow wiring

The following is the proposed wiring for any later implementation; this
decision does not change module code or make the service available:

- Add `erp-assets` as a direct dependency of `erp-workflow/pom.xml` and
  `requires org.kitchensink.erp.assets` in
  `erp-workflow/src/main/java/module-info.java`. The Payables Maven dependency
  and `requires org.kitchensink.erp.payables` are already present at the
  current baseline; retain them. Keep Accounting, Platform, Payables, and
  Assets as public-contract dependencies. Do not add a reverse Workflow edge
  to `erp-assets` or `erp-payables`.
- Add a public `FixedAssetPostingWorkflowService` contract under
  `org.kitchensink.erp.workflow.api`, its implementation under
  `org.kitchensink.erp.workflow.internal`, and a bean in the existing
  `WorkflowConfiguration` using `PlatformService`, `PayablesService`,
  `AccountingService`, `AssetService`, and transaction-aware JDBC access as
  required. Preserve the existing
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
  registration for `WorkflowConfiguration`.
- The root aggregator already includes `erp-workflow`; `erp-app/pom.xml`
  already depends on it and `erp-app/src/main/java/module-info.java` already
  requires `org.kitchensink.erp.workflow`. Keep that composition. The
  canonical `application.properties` already lists the Workflow Flyway
  location with validation and out-of-order discovery enabled. Boot discovers
  `WorkflowConfiguration` from the existing auto-configuration registration;
  do not introduce a duplicate app-side import.
- Extend the Workflow Surefire JPMS test reads for the new Assets and Payables
  API use as required (`--add-reads=org.kitchensink.erp.workflow=org.kitchensink.erp.assets`
  and `--add-reads=org.kitchensink.erp.workflow=org.kitchensink.erp.payables`),
  retaining existing test reads. Extend
  `WorkflowServiceRegistrationTest` to assert the new bean and module reads,
  discover `V23002`, and verify fresh and populated-upgrade schema/history
  equivalence. Workflow tests must also cover the specified credit detection,
  lock order, concurrent direct-post race, rollback, and deadlock behavior.

### Exact-revision decisions requested

Core and Integration are asked to record **ACCEPT** or **REVISE** for this
addendum against the exact document blob in the correction PR and on issue
#29; cite that blob SHA in each decision. Finance and Operations are also
asked to confirm their decisions against that same blob because earlier
acceptances applied only to the earlier revision. Until the affected owners
accept the exact revision and the separate producer/API prerequisites are
resolved, the complete proposal remains **PROPOSED**, all proposed contracts
remain unavailable, and positive-proceeds disposal posting remains blocked.

### Round-three correction — Workflow migration selection and cross-path rules

This append-only correction supersedes every earlier fixed Workflow migration
number and fixed Workflow migration set in this decision, including the
`V23002` assignment above. It preserves the proposed financial boundaries and
does not authorize implementation.

#### Workflow migration selection and verification

Workflow migrations `V23001__shipment_cost_posting.sql` and
`V23002__subscription_billing_result.sql` are already integrated and
immutable. The fixed-asset proposal must not modify, reuse, or describe either
as a future migration. Planning has earmarked `V23003` for Workforce
appointment work, and `V23004` may be used by #378; neither a currently
unapplied version nor a version visible in a local checkout is proof that it is
available.

If the accepted design retains Workflow-owned persisted invoice gates,
line-capacity rows, allocations, or posting results, the implementation must
select the next unused Workflow version at implementation time, after Core and
Workflow/Integration verify the integrated migration tree and reserved work
packages. Record the selected version with that implementation and obtain the
appropriate owner review; this proposal assigns no fixed version. If the
accepted design needs no new Workflow migration, document the durable
serialization and evidence mechanism instead and obtain Core and
Workflow/Integration acceptance. Process-local locks are not a substitute for
the proposed persisted concurrency boundary.

Core's eventual migration-registration verification must preserve the
canonical validated, out-of-order Workflow Flyway location and all existing
migration checksums. Extend `WorkflowServiceRegistrationTest` to verify the
actual accepted migration set rather than hard-coding a future Workflow
version, and compare fresh-database schema with an upgrade from the supported
populated baseline, including an installation already containing Demo Data
`V25001`. Include Accounting `V05005` and Assets `V19002` only if their
separately accepted persistence changes are part of that implementation; add
the selected Workflow migration only if required. Preserve migration history;
do not use `repair`, edit an applied migration, or suppress validation. These
are proposed acceptance tests, not completed verification.

#### Direct Payables posting, transaction, and lock order

The following remains the proposed cross-path rule and clarifies the earlier
transaction section. Each Workflow allocation command runs in one shared
`READ_COMMITTED` transaction. Its persisted, entity-scoped invoice gate
`(entityId, invoiceId)` and AP-line capacity row
`(entityId, invoiceId, lineNumber)` are created or found and locked with
`SELECT ... FOR UPDATE` before Workflow re-reads the Payables invoice and line
through the public API and sums committed allocations. No child call may use
an independent `REQUIRES_NEW` transaction.

The required lock order is:

1. Workflow invoice-posting gate `(entityId, invoiceId)`.
2. Workflow AP-line capacity `(entityId, invoiceId, lineNumber)`.
3. Payables entity row, then Payables invoice row.
4. Accounting journal/source locks and posting.
5. Assets source/evidence lock and evidence write.

Every multi-owner path must retain that order and must not call back to an
earlier owner after acquiring a later lock. The direct
`PayablesService.postInvoice` path does not acquire Workflow's gate or line
capacity lock. It locks the Payables entity and invoice rows and only accepts
an `APPROVED`, matched invoice; it is not idempotent for `POSTED`. Workflow
must re-read status after taking its own locks. For an already `POSTED`
invoice it reuses the existing Payables journal evidence and performs only the
eligible net reclassification. For an `APPROVED` invoice it may call
`postInvoice` once. If a concurrent direct post wins the Payables row lock
after Workflow's read, the ensuing `postInvoice` rejection must roll back the
entire Workflow transaction, including capacity, allocation, journal, Assets
evidence, and success-result writes. A later fresh transaction re-reads the
committed `POSTED` invoice and can continue without posting AP or tax again.
The contract must not claim the direct route consumes Workflow capacity or
that `postInvoice` itself transparently retries.

Deterministic implementation coverage must exercise competing allocations and
the direct-post race, proving rollback, no consumed capacity, successful
retry from committed state, and bounded deadlock handling. Mapping, period,
source-read, or lock-order failures must likewise leave no partial posting or
success result. These are future verification requirements, not tests run by
this documentation correction.

#### Credit-path boundary and owner reconciliation

Workflow's invoice gate and line-capacity rows do not prevent a direct
Payables or Receivables credit, and neither owner currently calls Workflow.
Until an owner-approved pre-posting guard exists, Workflow can only detect a
posted credit before a subsequent allocation, capitalization reversal, or
disposal-credit/reversal operation. It must re-read the source through its
owning public API and reject the Workflow operation without changing prior
allocations, journals, or Assets evidence if the credit changes or makes the
eligible source amount uncertain. If the owner API cannot establish the
source state, block rather than assume it is unchanged. This does not undo or
prevent a separately posted credit.

Payables and Finance own reconciliation of an AP credit affecting an
allocated line; Receivables owns reconciliation of a disposal-receivable
credit, with Finance and Workflow coordinating any required clearing/journal
correction. Operations owns any resulting Assets evidence correction. Do not
silently reduce prior allocations, rewrite posted records, synthesize a
compensating journal, or claim a global pre-credit guard. Any stronger guard
is a separate owner-approved prerequisite.

#### Workflow module, application, and test wiring

Any later Workflow implementation must retain these wiring boundaries:

- Add `erp-assets` as a direct Maven dependency of `erp-workflow` and add
  `requires org.kitchensink.erp.assets` to its JPMS descriptor. Retain the
  already-present `erp-payables` dependency and
  `requires org.kitchensink.erp.payables`, along with the required Accounting,
  Platform, and public-contract dependencies. Assets and Payables must not
  gain a reverse dependency on Workflow.
- Add the proposed `FixedAssetPostingWorkflowService` contract in
  `org.kitchensink.erp.workflow.api`, its implementation in
  `org.kitchensink.erp.workflow.internal`, and a bean in the existing
  `WorkflowConfiguration` using `PlatformService`, `PayablesService`,
  `AccountingService`, `AssetService`, and transaction-aware `JdbcTemplate`
  access as required. Preserve the existing
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
  registration for `WorkflowConfiguration`.
- Keep the existing root aggregator, `erp-app` Maven dependency, app JPMS
  `requires org.kitchensink.erp.workflow`, and canonical Flyway location. Do
  not add a duplicate app-side import. Extend Workflow's test JPMS reads for
  `org.kitchensink.erp.assets` and `org.kitchensink.erp.payables` where the new
  API use requires them, retaining existing reads. Extend app
  `WorkflowServiceRegistrationTest` to verify the new bean, module readability,
  and the accepted migration-discovery/fresh-versus-upgrade behavior.
- Workflow tests must cover the accepted credit-detection boundary, lock
  order, concurrent direct-post race, rollback, and deadlock behavior. These
  wiring and test requirements are proposed; no service, API, migration, or
  posting behavior is available from this document.

#### Exact-revision review and remaining gates

Core, Integration, and Operations must record **ACCEPT** or **REVISE** for
the exact corrected document blob and cite its SHA on #29. Previous decisions
on `c9e95314`, `fd1cdd86`, and `e99ce786` do not transfer to this revision;
Finance's earlier acceptance also applied only to its reviewed blob. The
Accounting role migration, Assets evidence migration, and Workflow persistence
remain proposed and require their owners' implementation reviews. The
Receivables-owned positive-proceeds evidence producer remains a separate
prerequisite. Until the required exact-revision decisions and producer/API
gates are satisfied, this complete posting proposal remains **PROPOSED**;
none of its contracts or behavior is available, and positive-proceeds posting
remains blocked.

## Append-only Receivables producer correction (Core/Integration REVISE)

This correction responds to the exact-revision Core and Integration reviews
of the Receivables producer proposal. It is appended without changing earlier
decision text and supersedes any earlier statement that Workflow verifies a
buyer-obligation source through an unspecified public API, that the current
module graph already permits Workflow to call Assets, or that a generic
Workflow check is the only proposed guard on Receivables credits. The review
decisions on blob `43f3096e48ae56b9f253f105eb1fafc9dd490904` remain **REVISE**;
this correction and every contract below remain **PROPOSED**.

### Buyer-obligation evidence is an audited administrator assertion

This proposal chooses an actor-attributed administrator assertion rather
than naming an unverified Sales order, contract, or other buyer-obligation
API. An authorized administrator's call to the proposed
`ReceivablesService.createAssetDisposalReceivable(...)` asserts that the
identified customer of this entity owes gross consideration equal to the
specified net proceeds plus the explicitly resolved tax amount in the stated
currency for this confirmed disposal on the stated effective date. This
assertion binds the exact customer, net amount, currency, date, and disposal
ID. The required `buyerObligationReference` is the administrator-entered
reference to the supporting document or communication; it is not a typed Sales
source ID or a claim that Workflow can independently verify that source.

Receivables must persist the asserting actor and timestamp in its own
append-only audit/history together with the entity, CRM customer identity,
confirmed disposal ID, exact net and gross amounts, currency, effective date,
tax category/rate/amount, reference, and invoice status. A missing actor,
required reference, or required assertion field rejects before any receivable
or journal write.
Workflow verifies only the operational disposal through Assets' public API;
it must not claim to verify an independent buyer-obligation source. Any later
Sales- or contract-owned verification is a separate owner-approved proposal.
The disposal estimate alone remains insufficient evidence of what the buyer
owes.

### Verify the confirmed disposal using the asset key

The proposed `FixedAssetPostingWorkflowService.postDisposal(actor, entityId,
assetId, confirmedDisposalId)` already carries both the asset and confirmed
disposal IDs. Before creating or posting a receivable, Workflow must call
`AssetService.disposalPreview(actor, entityId, assetId)` and reject a missing
result or any mismatch in `preview.entityId()`, `preview.assetId()`, or
`preview.id()`. It must also require `preview.disposedOn()` to match the
effective date, `preview.proceeds()` to equal the asserted net proceeds, and
the invoice currency to equal the legal entity's functional currency. Any
mismatch fails before Receivables or Accounting writes.

`AssetService.disposalPreview` is keyed by entity and asset, and its
`AssetDisposalPreview` is operational, non-posting evidence; there is no
current Assets read keyed by disposal ID. Receivables must not query Assets
tables. If a future design instead needs a read by disposal ID, that is a
separate proposed Assets API requiring Operations' acceptance.

### Fail closed on ordinary disposal credit notes

The current Receivables source types are `SALES`, `MANUAL`, `SUBSCRIPTION`,
and `SERVICE`. `ASSET_DISPOSAL` is an additive proposed source type and must
not use any existing general revenue-credit path. Receivables itself must
reject an `ASSET_DISPOSAL` invoice in both `createCreditNote(...)` and
`postCreditNote(...)` until a separate disposal-credit/reversal operation is
accepted and integrated. The guard belongs in Receivables and does not rely
on Workflow calling back before a credit. `postCreditNote(...)` must repeat
the source-type check against the persisted invoice even if a draft was
created before the guard existed or through a controlled legacy fixture.

Required future Receivables regressions cover each entry point independently:
creating a credit draft for a posted disposal invoice rejects without a credit
row, history/audit event, journal, or balance change; posting a pre-existing
or controlled-fixture draft against a disposal invoice also rejects without
changing credit status/history, invoice balance, or journals. Normal credit
behavior for other source types remains unchanged. The full reversal of
example 012 described above is a future, separately accepted disposal-credit
and linked-Assets-reversal path; it is not an exception through
`createCreditNote` or `postCreditNote`, and no such API is available.

### Disposal transaction and lock order

The future positive-proceeds `postDisposal` operation must use one shared
`REQUIRED` transaction from entity validation through the Receivables and
Accounting effects; child service calls must join it, with no `REQUIRES_NEW`
transaction. Its required lock/order sequence is:

1. The owning `legal_entity` row/guard.
2. Assets' public verification of the confirmed disposal and its evidence.
3. Receivables creation and posting of the disposal invoice; these operations
   re-enter the same entity lock before their invoice/source rows.
4. Accounting's source/journal locks and balanced disposal posting.

Acquire any entity lock through an owner-approved public boundary; Workflow
must not read or lock another module's tables directly. Retain the order and
do not call back to an earlier owner after acquiring a later owner's lock. A
verification, mapping, period, credit, or posting failure rolls back every
write in this transaction. Exact retries are resolved in a fresh transaction
from the saved entity-scoped evidence; they do not create a second invoice or
journal.

### Examples, wiring, and remaining gates

The deterministic EUR examples 012, 012T, 013, and 018 above remain
unchanged. `SALE-012` and `SALE-013` are administrator-entered supporting
references, not evidence that a Sales API was queried. The explicit zero-rate
rule in 012/013 produces no VAT amount or VAT line while retaining the stated
AR and clearing effects; 012T's explicit 20% rule produces EUR 70.00 tax on
EUR 350.00 net proceeds. Example 018's EUR 0.00 proceeds have no receivable,
AR, tax, clearing, or cash effect. An exact retry of 012 returns the same
evidence ID with no additional invoice, journal, tax snapshot, history, or
audit effect; a conflicting retry changes none of them. The single full
reversal of unpaid 012 remains the later-open-period example already shown:
Receivables reverses EUR 350.00 from clearing against AR, and Accounting
reverses the disposal journal for EUR 1,200.00 cost, EUR 900.00 accumulated
depreciation, and EUR 50.00 gain. Both journals balance, clearing nets to
zero, AR returns to zero, and no cash is created. That reversal remains
proposed and unavailable.

The current `erp-workflow` Maven/JPMS and `docs/module-dependencies.md` graph
does not contain a direct Assets edge; the earlier contrary statement is
superseded. A future Workflow implementation that calls `AssetService` must
add the direct Maven dependency and `requires org.kitchensink.erp.assets`,
without a reverse Assets or Receivables dependency on Workflow. Receivables
continues to own its records and local migration; neither Workflow nor Assets
may read Receivables tables.

After this correction is merged, request exact-blob decisions from
Operations/Assets, Integration/Workflow, and Core; prior decisions do not
transfer to the corrected revision. All candidate producer signatures,
credit guards, wiring, migrations, and posting behavior remain **PROPOSED**
and unavailable. This documentation does not add application code, tests,
migrations, account roles, or mappings, and positive-proceeds posting and #263
remain blocked pending the required acceptance and integrated producers.

## Append-only second-round correction: Workflow inputs, Assets lookup, and lock boundary

This append responds to Core #760 and Integration #761 **REVISE** decisions on
blob `3b2ea79a` of the #643 Receivables-owned asset-disposal proceeds proposal.
It closes the remaining findings without changing earlier decision text and
supersedes the earlier candidate Workflow input, choice of disposal lookup,
and any interpretation that implementation must wait for a public Platform
lock operation. The revised contract and all related behavior remain
**PROPOSED** and unavailable.

### Explicit positive-proceeds request and deterministic source identity

The earlier proposed
`FixedAssetPostingWorkflowService.postDisposal(actor, entityId, assetId,
confirmedDisposalId)` has no inputs for the customer, buyer-obligation
reference, tax category, or Receivables source identity. Keep that request-free
operation for confirmed zero-proceeds disposals and add a request-bearing
overload for positive proceeds:

```java
public record AssetDisposalProceedsRequest(
        long crmAccountId,
        String buyerObligationReference,
        String taxCategoryCode) {}

FixedAssetPostingResult postDisposal(
        Actor actor, long entityId, long assetId, long confirmedDisposalId,
        AssetDisposalProceedsRequest proceedsRequest);
```

The authorized administrator calling Workflow remains the asserting actor;
the request does not accept a replacement actor, Receivables `reference`, or
`sourceKey`. For a confirmed disposal with zero proceeds, use the request-free
operation; supplying a proceeds request is rejected before any write. For
positive confirmed proceeds, the request-bearing overload is required; the
request-free operation rejects before any write. The request supplies exactly
the CRM customer, administrator-entered `buyerObligationReference`, and
`taxCategoryCode`; Workflow obtains the amount, effective date, and currency
from the confirmed Assets source.

Workflow derives the Receivables invoice `reference` and `sourceKey`
deterministically from `(entityId, confirmedDisposalId)` and supplies those
derived values to the proposed Receivables producer. A retry with the same
entity, disposal, and request replays the saved evidence; a retry for that
identity with a changed `crmAccountId`, `buyerObligationReference`, or
`taxCategoryCode` rejects before any write. Existing rejection rules for
changes to amount, currency, date, and other persisted payload remain in
force. Receivables continues to persist the asserting actor and timestamp in
its own audit/history. No caller-supplied reference or source key can redirect
an exact retry or create a second receivable for the disposal.

### Verify the confirmed disposal through `postingSource`

Use the existing public Assets contract
`AssetService.postingSource(actor, entityId, assetId,
AssetPostingSourceType.DISPOSAL, confirmedDisposalId)` for Workflow's
operational verification. It validates the event ID against the selected
entity and asset and requires the asset to be disposed; the returned
`AssetPostingSource` contains the confirmed event identity, effective date,
proceeds, currency, carrying value, estimated gain/loss, confirmation status,
and stable Accounting source identity. Workflow requires the returned entity,
asset, event ID, and status to match the requested disposal, uses its effective
date, proceeds, and currency for the Receivables evidence, and requires a
positive-proceeds request exactly when those confirmed proceeds are positive.
These checks must complete before creating or posting any Receivables evidence.

This supersedes the earlier selection of
`AssetService.disposalPreview(actor, entityId, assetId)` for this Workflow
check and the statement that Assets has no read keyed by disposal ID.
`disposalPreview` remains an existing entity/asset-keyed estimate query, but
`postingSource` is the selected confirmed-event lookup. Workflow and
Receivables must continue to use public APIs and must not query Assets tables.

### Shared entity lock is the approved boundary

Platform has no public entity-lock API. Do not wait for one or propose a new
Platform operation: the owner-approved boundary is the shared-connection
`SELECT id FROM legal_entity WHERE id = ? FOR UPDATE` entity-row lock, used by
every integrated Workflow coordinator and Inventory. Workflow acquires this
lock in the same `REQUIRED` transaction, after actor/entity authorization and
before Assets event verification or other module reads/writes. This specific
cross-module serialization boundary does not authorize direct reads or writes
of Assets, Receivables, or Accounting tables; their evidence and effects
remain behind their public service contracts. Retain the existing lock order
and rollback requirements stated above.

After this append is merged, request exact-blob decisions from Core and
Integration; decisions on `3b2ea79a` do not transfer. The request record,
Workflow overload, deterministic Receivables identities, selected Assets
lookup, lock boundary, and posting behavior remain **PROPOSED**; no code,
migration, or registration is added, and #263 remains blocked.
