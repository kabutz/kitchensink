<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Assets ledger-posting evidence contract — Operations

AI-generated educational example. Not production software.

**Work package:** KS-REC-209 / issue #764

**Status:** **PARTIALLY IMPLEMENTED** by issues #780, #790, #916 and #1060; capitalization, approved depreciation/impairment evidence, exact capitalization reversal, disposal evidence and disposal-aware general-ledger reconciliation are available. Coordinated Workflow posting, Receivables verification and an Assets disposal-reversal operation remain unavailable.

## Purpose and ownership

The accepted fixed-asset posting boundary in
[`../finance/fixed-asset-posting-decision.md`](../finance/fixed-asset-posting-decision.md)
requires Assets to retain immutable evidence after Workflow posts a journal.
Issue #780 implements the Assets evidence API and `V19002` persistence for
capitalization and its exact Accounting reversal. Issue #790 extends evidence
to approved depreciation and impairment previews with `V19003` persistence.
Issue #916 adds confirmed-disposal evidence, immutable disposal facts, status
derivation and validation with `V19004`; issue #1060 adds inclusive-cutoff
reconciliation of posted disposal facts against mapped fixed-asset controls.
`AssetService.postingSource` remains a read-only handoff for approved previews
and confirmed disposal facts. Assets still exposes no journal-creation path or
Workflow coordinator, and the accepted Workflow/Receivables posting flow
remains unavailable.

Workflow owns the transaction coordinating source validation, Accounting's
journal, Assets evidence and Workflow's result. Accounting alone creates and
reverses journals. Assets validates a supplied posted journal through the
public `AccountingService.journal(actor, entityId, journalId)` API and writes
only its own evidence. It must not create, edit or reverse journals, query
Accounting or Workflow tables, or depend on Workflow.

## Public API and capability availability

The following types and methods are in the exported
`org.kitchensink.erp.assets.api` package. `recordLedgerPosting` accepts
`CAPITALIZATION`, `DEPRECIATION`, `IMPAIRMENT` and the confirmed `DISPOSAL`
event. The separate capitalization-reversal method is available; disposal
reversal remains unavailable.

```java
public enum AssetLedgerPostingEventType {
    CAPITALIZATION, DEPRECIATION, IMPAIRMENT, DISPOSAL, CAPITALIZATION_REVERSAL
}

public record AssetLedgerPostingRequest(
        AssetLedgerPostingEventType eventType,
        String eventSourceType,
        String eventSourceReference,
        long workflowPostingId,
        long journalId,
        Long proceedsReceivableId) {
    public AssetLedgerPostingRequest(AssetLedgerPostingEventType eventType, String eventSourceType,
                                    String eventSourceReference, long workflowPostingId, long journalId) {
        this(eventType, eventSourceType, eventSourceReference, workflowPostingId, journalId, null);
    }
}

public record AssetLedgerPosting(
        long id, long entityId, long assetId, AssetLedgerPostingEventType eventType,
        String eventSourceType, String eventSourceReference, long workflowPostingId,
        long journalId, String accountingSourceType, String accountingSourceReference,
        BigDecimal eventAmount, String currency, LocalDate effectiveOn,
        Long reversesEvidenceId, Long reversedJournalId,
        String reversalReference, String reversalReason,
        String recordedBy, Instant recordedAt, AssetDisposalLedgerFacts disposalFacts) {}

public record AssetDisposalLedgerFacts(
        BigDecimal costAmount,
        BigDecimal accumulatedDepreciation,
        BigDecimal accumulatedImpairment,
        BigDecimal proceeds,
        BigDecimal gain,
        BigDecimal loss,
        Long proceedsReceivableId) {}

public enum AssetLedgerStatus {
    NOT_POSTED, PREVIEW_ONLY, POSTED, REVERSED, DISPOSAL_POSTED
}

AssetLedgerPosting recordLedgerPosting(
        Actor actor, long entityId, long assetId, AssetLedgerPostingRequest request);

AssetLedgerPosting recordCapitalizationReversal(
        Actor actor, long entityId, long assetId, long originalEvidenceId,
        long reversalJournalId, String reversalReference, LocalDate reversalDate, String reason);

Optional<AssetLedgerPosting> ledgerPosting(
        Actor actor, long entityId, long assetId, AssetLedgerPostingEventType eventType,
        String eventSourceType, String eventSourceReference);

List<AssetLedgerPosting> ledgerPostings(Actor actor, long entityId, long assetId);

AssetLedgerReconciliation ledgerReconciliation(Actor actor, long entityId, LocalDate asOf);
```

Reconciliation is administrator-only and entity-scoped, with an inclusive
cutoff for both Assets evidence and Accounting balances. A posted disposal
subtracts its saved cost, accumulated depreciation and accumulated impairment
from the respective fixed-asset control totals; proceeds, gain and loss do not
enter those balances. A confirmed disposal without recorded posted evidence
does not reduce the register. If Accounting has reversed a disposal journal,
the disposal remains reflected in cutoffs before the reversal date and its
register amounts are restored on the inclusive reversal date.

For capitalization, Assets derives the amount and currency from the
entity-owned asset and the effective date from the matching posted journal.
For depreciation and impairment, it derives the exact amount, effective date
and currency from the corresponding approved Assets preview. The request cannot
override these facts. For disposal, Assets reads the confirmed source and
derives net book value only from active capitalization and still-posted
depreciation/impairment evidence; the request cannot override its cost, contra,
proceeds, gain/loss, date or currency. It validates the complete mapped
cost/contra/proceeds/gain-or-loss journal vector, not total debits against
carrying value. For a reversal,
`workflowPostingId` identifies the original Workflow posting being reversed;
the row retains both the original evidence ID and original journal ID as well
as the new Accounting reversal journal ID. Reversal source keys are derived
from that original Workflow posting ID, not supplied as free text.

## Event identities and journal validation

For forward events, `eventSourceType` and `eventSourceReference` are the
stable Accounting source pair from the Finance decision. The same pair is
persisted as the event key and must exactly match the returned `JournalEntry`.
A capitalization evidence row links to the fixed-asset reclassification
journal, never the Payables AP source journal. For a reversal, the event key
is the Workflow identity in the table; `accountingSourceType` and
`accountingSourceReference` instead retain the linked Accounting journal's
actual `REVERSAL` / `JOURNAL-<originalJournalId>` source pair.

| Event | Stable event source key | Assets-owned event facts |
| --- | --- | --- |
| Capitalization | `FA-CAPITALIZATION` / `AP:<invoiceId>:LINE:<lineNumber>:ASSET:<assetId>` | The AP line allocation is verified by Workflow; its exact amount must equal this asset's registered cost. `acquisitionReference` is descriptive text and is not source proof. |
| Depreciation | `FA-DEPRECIATION` / `ASSET:<assetId>:PERIOD:<YYYY-MM>` | Use the approved depreciation preview's exact amount and month-end date; do not recalculate or round. |
| Impairment | `FA-IMPAIRMENT` / `ASSET:<assetId>:IMPAIRMENT:<previewId>` | Use the approved impairment preview's exact amount and effective date. |
| Disposal | `FA-DISPOSAL` / `ASSET:<assetId>:DISPOSAL:<confirmedDisposalId>` | Use the confirmed disposal source and its exact carrying value, proceeds and estimated gain/loss. Positive proceeds require separately accepted and integrated proceeds-due evidence; a zero value creates no clearing, receivable or cash line. |
| Capitalization reversal | `FA-POSTING-REVERSAL` / `POSTING:<originalWorkflowPostingId>` (Workflow identity) | Links one original capitalization evidence and its reclassification journal to the exact linked Accounting reversal journal. The actual Accounting source pair is stored separately. |

Before writing capitalization evidence, Assets requires the entity-owned
Accounting journal to be `POSTED`, to match the entity and exact source pair,
to use the asset's functional currency, and to balance. The journal's date is
stored as the evidence effective date. Assets requires exactly two lines:
debit the mapped `FIXED_ASSET_COST` account and credit the mapped `EXPENSE`
account for the asset's exact registered cost. Missing, draft, cross-entity,
wrong-source, wrong-currency, unbalanced, extra-line or amount-mismatched
journals are rejected without an evidence write. Assets does not verify the AP
invoice or allocation; Workflow must do so before invoking this API.

For depreciation and impairment, Assets requires a matching `APPROVED_PREVIEW`
and active capitalization evidence for the same asset. The posted journal must
match the exact source key, entity currency, effective date and preview amount,
and must have exactly two lines: debit mapped `DEPRECIATION_EXPENSE` and credit
mapped `ACCUMULATED_DEPRECIATION`, or debit mapped `IMPAIRMENT_LOSS` and credit
mapped `ACCUMULATED_IMPAIRMENT`, respectively. Missing, pending, cross-asset,
wrong-source, wrong-currency, wrong-date, wrong-amount, wrong-role, unbalanced
or extra-line journals are rejected without evidence/history. Evidence is
immutable and does not change the preview or `Asset.ledgerStatus`.

For capitalization, Workflow first verifies the same-entity, eligible
Payables `EXPENSE` line and allocation capacity. Assets verifies the asset
identity, registered cost, source-key shape and the reclassification journal;
it does not read Payables or trust `acquisitionReference`. For depreciation
and impairment, use the existing public
`AssetService.postingSource(actor, entityId, assetId, eventType, eventId)`
and the corresponding persisted Assets records. Pending previews cannot be
recorded. For disposal, the confirmed source is read-only and recordable only
after a matching posted Accounting journal exists; Assets does not verify a
Receivables owner record. A dependent journal cannot be recorded without
active capitalization evidence.

The exact EUR fixtures in the Finance decision apply:

- **008 — New AP purchase:** The AP source journal is Dr `EXPENSE` 1,200.00,
  Dr `INPUT_VAT` 240.00, Cr `ACCOUNTS_PAYABLE` 1,440.00. Assets records only
  the reclassification journal Dr `FIXED_ASSET_COST` 1,200.00, Cr `EXPENSE`
  1,200.00, keyed to the AP invoice line and asset. It does not record the AP
  source journal as fixed-asset evidence.
- **009 — Previously expensed AP line:** Record only the 1,200.00 cost
  reclassification; AP, tax, payment and cash remain unchanged.
- **010 — Depreciation:** Record Dr `DEPRECIATION_EXPENSE` 90.00, Cr
  `ACCUMULATED_DEPRECIATION` 90.00, using the approved 90.00 preview.
- **011 — Impairment:** Record Dr `IMPAIRMENT_LOSS` 60.00, Cr
  `ACCUMULATED_IMPAIRMENT` 60.00, using the accepted 60.00 preview.
- **012 — Disposal gain:** For cost 1,200.00, accumulated depreciation
  900.00, carrying value 300.00 and separately evidenced proceeds 350.00,
  validate Dr accumulated depreciation 900.00 and clearing 350.00, Cr fixed
  asset cost 1,200.00 and disposal gain 50.00 (debits and credits 1,250.00).
- **013 — Disposal loss:** For the same cost and accumulated depreciation,
  carrying value 300.00 and separately evidenced proceeds 250.00, validate Dr
  accumulated depreciation 900.00, clearing 250.00 and disposal loss 50.00,
  Cr fixed asset cost 1,200.00 (debits and credits 1,200.00).

The examples are illustrative contract fixtures, not statutory accounting
advice. Disposal posting remains blocked until its separately owned positive-
proceeds evidence producer and required Accounting mappings are accepted and
integrated.

## Idempotency, reversal and status lifecycle

The entity plus event source pair is the unique forward-event key. An exact
retry returns the saved evidence only when the asset, event, Workflow posting
ID, journal, source facts and reversal-independent payload all match; any
changed or conflicting retry rejects without a second row. Concurrent writes
for one entity/asset serialize on the Assets-owned asset row before checking
event eligibility, reversal dependencies or inserting evidence. Assets keeps
the first recording actor and timestamp on replay. The Workflow call, journal
and evidence write must share its single transaction; Assets must not commit
an independent or `REQUIRES_NEW` transaction.

Capitalization reversal is the only reversal available here. It reverses one
entire Assets capitalization allocation's reclassification journal, never the
Payables/AP source journal, and never creates a compensating journal. The
reversal event key is Workflow's durable identity
`FA-POSTING-REVERSAL` / `POSTING:<originalWorkflowPostingId>`; it is not the
Accounting source key. The linked Accounting journal must be the exact posted
reversal of the original reclassification journal, with source pair
`REVERSAL` / `JOURNAL-<originalJournalId>`. Persist its separate journal
reference, effective date, reason, actor and creation time. Exact retries
return the same reversal evidence; a changed retry or second reversal
rejects. Keep both original and reversal evidence queryable.

Before accepting a capitalization reversal, serialize it with dependent
asset-evidence writes and fail closed if any active depreciation, impairment
or disposal dependency remains. Because no immutable cancellation exists,
every persisted depreciation or impairment preview (pending or approved) blocks
reversal, as does a confirmed operational disposal. Future posted dependent
evidence must also have its own accepted reversal or reconciliation.
Missing or ambiguous evidence blocks reversal. Only an owner-approved
immutable cancellation, reversal or reconciliation record clears a dependency;
an estimate's `NOT_POSTED` value alone does not. Other event reversal APIs
remain out of scope and require separate owner decisions.

| `AssetLedgerStatus` | Derived state |
| --- | --- |
| `NOT_POSTED` | No capitalization evidence has ever been recorded. Estimates and previews are not journal evidence. |
| `POSTED` | At least one capitalization evidence entry remains active. Reversing one allocation does not change this while another remains active. |
| `REVERSED` | Capitalization evidence exists, but none remains active after its linked reversal evidence. A later accepted capitalization returns the derived state to `POSTED` without rewriting history. |

`PREVIEW_ONLY` remains an estimate-only state, never evidence of a journal;
aggregate `AssetRegisterSummary` and `AssetCostCenterSummary` use it because
their carrying values are estimates. This aggregate estimate state does not
override the history-derived capitalization state on an individual `Asset`.

All queries and writes are entity-scoped and administrator-only, consistent
with the current Assets financial-data boundary. Validate the actor's access
to the requested entity on every call. Invalid IDs, cross-entity references,
source/journal mismatches and changed retries reject; ineligible lifecycle or
dependent-event transitions reject; unauthorized actors receive the existing
permission failure. A failed validation writes neither evidence nor an
Assets success-history event.

## Ledger evidence persistence

The append-only
`V19002__asset_ledger_posting_evidence.sql` under
`META-INF/kitchensink/assets/db/migration/` preserves applied `V19001` and
creates an Assets-owned evidence table with a generated evidence ID, composite
entity/asset ownership, event type and event key, Workflow posting ID,
Accounting journal ID and actual Accounting source pair, exact event amount,
functional currency, effective date, nullable original-evidence/reversed-
journal/reversal-reference/reason fields, recording actor and timestamp.
Use `DECIMAL(19,2)` for amounts and the existing entity/asset composite
foreign-key convention, including a same-asset self-reference for reversals.

Enforce unique `(entity_id, event_source_type, event_source_reference)`,
`(entity_id, accounting_source_type, accounting_source_reference)` and
`(entity_id, journal_id)` keys, plus at most one reversal per
original evidence entry. Use a self-reference for the reversed Assets
evidence. Do not add foreign keys or reads to Accounting journal or Workflow
tables; journal and Workflow IDs are validated public references. Index
entity/asset/effective-date/evidence-ID history reads. `assets_asset` is not
altered: `V19001` has no stored ledger-status column, so the public per-asset
status is derived from append-only evidence.

The append-only `V19003__assets_depreciation_impairment_evidence.sql` migration
extends the event-type check to `DEPRECIATION` and `IMPAIRMENT` and updates the
reversal-field check so these forward events, like capitalization, require all
reversal fields to remain null. Existing capitalization/reversal evidence and
the unique source/journal constraints are preserved; disposal remains excluded.

## Module boundaries and availability gates

- Assets already has the direct `org.kitchensink.erp.assets ->
  org.kitchensink.erp.accounting` JPMS/Maven edge needed to validate
  `AccountingService.journal(...)` through its public API.
- Workflow already has direct Maven and JPMS edges to Assets and Receivables,
  listed in the registered dependency table. Assets' direct business-module
  dependencies are foundation, platform, catalog and accounting; it has no
  edge to Workflow or Receivables. This proposal adds no module edge.
- Assets never depends on Workflow and reads no Accounting/Workflow tables.
  No table-level foreign keys cross those module boundaries.
- The capitalization evidence DTOs, service methods, reversal guard,
  `V19002`, derived `Asset.ledgerStatus` and behavioral tests are implemented by
  issue #780. Issue #790 adds approved depreciation/impairment evidence and
  `V19003`; it does not add Workflow disposal posting, disposal evidence or
  general-ledger reconciliation.
- Assets uses the already integrated direct Assets-to-Accounting public API
  edge. No cross-module table reads or foreign keys were added, and Assets has
  no Workflow dependency. Migration upgrade ordering remains a Core/Integration
  responsibility.

## Accepted Assets disposal evidence slice (#791; implemented by #916)

This addendum extends the evidence boundary above without changing earlier
review history. It is consistent with the fixed-asset disposal examples and
latest Workflow-input correction in the Finance decision, the accepted
Receivables producer proposal in #643 (document blob
`5bf9a4dcda586c0bfb0708147c9d8e1b633deae8`), and the Assets evidence
contract baseline blob `97a98fba536dbcd7aa160bb2de4ff6764dbfbd24`, as
extended by #780 and #790. The examples below are contract fixtures, not
statutory accounting advice. The Assets API, state, persistence and validation
surface in this section are implemented by #916. The coordinated Workflow and
Receivables posting behavior remains **PROPOSED** and unavailable.

### Confirmed disposal source and evidence API

The disposal source remains the confirmed, entity-owned event returned by
`AssetService.postingSource(actor, entityId, assetId,
AssetPostingSourceType.DISPOSAL, confirmedDisposalId)`. Its stable event key is
`FA-DISPOSAL` / `ASSET:<assetId>:DISPOSAL:<confirmedDisposalId>`. It must have
`CONFIRMED_NOT_POSTED` status and match the requested entity, asset and event
ID. The confirmed disposal date, currency, proceeds, carrying value and
estimated gain/loss are read from this source, not supplied again by Workflow.
`acquisitionReference` remains descriptive and is not source proof.

Implemented Assets API surface:

```java
public record AssetLedgerPostingRequest(
        AssetLedgerPostingEventType eventType,
        String eventSourceType,
        String eventSourceReference,
        long workflowPostingId,
        long journalId,
        Long proceedsReceivableId) {}

AssetLedgerPosting recordLedgerPosting(
        Actor actor, long entityId, long assetId, AssetLedgerPostingRequest request);

public record AssetDisposalLedgerFacts(
        BigDecimal costAmount,
        BigDecimal accumulatedDepreciation,
        BigDecimal accumulatedImpairment,
        BigDecimal proceeds,
        BigDecimal gain,
        BigDecimal loss,
        Long proceedsReceivableId) {}
```

For `DISPOSAL`, require `eventType == DISPOSAL` and the exact `FA-DISPOSAL`
event source pair above. `proceedsReceivableId` is an opaque positive
Receivables identifier supplied for positive proceeds; the Assets API validates
its shape and uniqueness but does not verify an owner record. The intended
Workflow caller verifies the `AssetDisposalReceivable.invoiceId` first; that
coordinator remains proposed. The ID is null for exactly zero proceeds and for
all other event types. The existing five-argument request constructor remains a
compatibility overload. Append nullable `disposalFacts` to
`AssetLedgerPosting` as its final component, with a compatibility constructor
for the existing component list; it is null for other event types and contains
the immutable `AssetDisposalLedgerFacts` for a disposal. The
`ledgerPostings` query returns the same snapshot. `eventAmount` for a disposal
is the exact net book value derecognized. The existing `journalId`, actual
Accounting source pair and effective date retain their existing meanings.

Assets must reject an unconfirmed, pending, foreign-entity, cross-asset or
otherwise mismatched disposal source; malformed event keys; nonpositive
Workflow/journal IDs; and disposal posting without active capitalization
evidence for the same asset. A matching prior evidence row is returned only
for an exact replay; a changed or conflicting retry rejects. The Accounting
journal must be `POSTED`, entity-owned, in the entity's functional currency,
dated on the confirmed disposal date, balanced, and keyed by the exact stable
source pair. Assets validates it through `AccountingService.journal` and
mapped accounts through the existing Accounting public API. It does not
create, edit or reverse the journal.

### Receivables proof belongs to Workflow

Assets must not call Receivables or read its tables. The allowed dependency
DAG has no Assets-to-Receivables edge, and adding one would reverse module
ownership. Workflow alone verifies positive-proceeds evidence using the
public `ReceivablesService.assetDisposalReceivableForDisposal(actor, entityId,
confirmedDisposalId)` query. It requires the returned record's `entityId` and
`confirmedDisposalId` to match, `netProceeds` to equal the confirmed Assets
source's exact proceeds (not its gross amount), `currency` to equal the source
currency, `effectiveDate` to equal the confirmed disposal date, and `journalId`
to be present. The status must be `POSTED`, `PARTIALLY_SETTLED` or `SETTLED`;
`DRAFT`, `CANCELLED` and the reserved, unavailable `REVERSED` state are not
proof of a posted obligation. Settlement can change `openBalance` but does not
change the immutable net-proceeds evidence, so Workflow does not compare the
open balance with net proceeds on an exact retry. The verified invoice ID is
passed as the opaque `proceedsReceivableId` and stored in Assets evidence;
Assets validates its required/null shape but does not independently attest to
the Receivables record.

The proposed Workflow entry points follow the latest #29 input correction:

```java
public record AssetDisposalProceedsRequest(
        long crmAccountId,
        String buyerObligationReference,
        String taxCategoryCode) {}

FixedAssetPostingResult postDisposal(
        Actor actor, long entityId, long assetId, long confirmedDisposalId);

FixedAssetPostingResult postDisposal(
        Actor actor, long entityId, long assetId, long confirmedDisposalId,
        AssetDisposalProceedsRequest proceedsRequest);
```

The request-free operation is only for confirmed `0.00` proceeds; the
request-bearing operation is required for positive proceeds and rejected for
zero proceeds. Workflow first verifies the confirmed source through
`AssetService.postingSource`, then derives the Receivables reference and
source key from `(entityId, confirmedDisposalId)`; callers cannot supply or
change either key. In the proposed Workflow implementation, only a fully
verified public-API record may be passed to Assets. The current Assets API
does not identify its caller or verify that an arbitrary positive ID belongs
to a Receivables record. For positive
proceeds, Workflow creates and posts the
Receivables invoice through its public API in the same transaction, then
verifies the resulting disposal receivable as above before recording Assets
evidence. Its source amount is tax-exclusive net proceeds: a tax amount and
gross AR belong only to the Receivables journal, never to the Assets disposal
journal. For zero proceeds Workflow creates no receivable and adds no AR, tax,
clearing or cash effect.

### Exact Assets journal vector

Assets derives the disposal vector from its own immutable records: registered
asset cost; accumulated depreciation from posted depreciation evidence; and
accumulated impairment from posted impairment evidence, all in functional
currency. It requires active capitalization evidence and uses only posted
contra evidence, never pending or approved-but-unposted previews. Define:

```text
NBV = cost - accumulatedDepreciation - accumulatedImpairment
gain = max(proceeds - NBV, 0)
loss = max(NBV - proceeds, 0)
```

The source carrying value must equal this `NBV`, and its estimated gain/loss
must equal `proceeds - NBV`; otherwise fail closed before writing evidence.
Reject negative balances, contra totals exceeding cost, or a journal that
does not match every nonzero mapped role exactly. Use active same-entity
mappings and the asset's effective cost center on the disposal date. The
posted journal contains exactly these lines, omitting zero-valued lines:

```text
Dr ACCUMULATED_DEPRECIATION  accumulatedDepreciation   (when positive)
Dr ACCUMULATED_IMPAIRMENT    accumulatedImpairment     (when positive)
Dr ASSET_DISPOSAL_CLEARING   proceeds                   (only when proceeds > 0)
Dr ASSET_DISPOSAL_LOSS       loss                       (when positive)
Cr FIXED_ASSET_COST          cost
Cr ASSET_DISPOSAL_GAIN       gain                       (when positive)
```

There are no AR, output-tax or cash lines in this journal. A positive
Receivables invoice separately posts Dr AR for gross, Cr
`ASSET_DISPOSAL_CLEARING` for net proceeds, and Cr `OUTPUT_VAT` for its
explicitly resolved tax. The clearing debit in the Assets journal offsets
that net-proceeds credit; settlement later posts only Dr cash / Cr AR and
does not change disposal gain/loss or clearing.

| Finance example | Receivables effect | Assets disposal journal |
| --- | --- | --- |
| 012 — gain, zero tax | Dr AR 350.00 / Cr clearing 350.00 | Dr accumulated depreciation 900.00; Dr clearing 350.00; Cr fixed-asset cost 1,200.00; Cr disposal gain 50.00. Each side is 1,250.00. |
| 012T — gain, 20% tax | Dr AR 420.00 / Cr clearing 350.00 / Cr output VAT 70.00 | Same asset vector as 012; tax and gross AR do not change proceeds or gain. |
| 013 — loss, zero tax | Dr AR 250.00 / Cr clearing 250.00 | Dr accumulated depreciation 900.00; Dr clearing 250.00; Dr disposal loss 50.00; Cr fixed-asset cost 1,200.00. Each side is 1,200.00. |
| 018 — zero proceeds | No receivable, AR, tax, clearing or cash entry | Dr accumulated depreciation 900.00; Dr disposal loss 300.00; Cr fixed-asset cost 1,200.00. Each side is 1,200.00. |

The disposal `eventAmount` is `NBV`, so a zero-NBV disposal has a valid
`eventAmount` of `0.00`. These boundary fixtures cover both allowed proceeds
cases; the zero proceeds case creates no Receivables record, while positive
proceeds still require Workflow's proposed Receivables verification:

| Zero-NBV fixture | Source amounts | Assets disposal journal |
| --- | --- | --- |
| Zero proceeds | Cost 1,200.00; accumulated depreciation 1,200.00; accumulated impairment 0.00; NBV 0.00; proceeds 0.00; gain/loss 0.00. | Dr accumulated depreciation 1,200.00; Cr fixed-asset cost 1,200.00. Each side is 1,200.00; no receivable, clearing, tax or cash entry. |
| Positive proceeds | Cost 1,200.00; accumulated depreciation 1,200.00; accumulated impairment 0.00; NBV 0.00; proceeds 350.00; gain 350.00; loss 0.00. | Dr accumulated depreciation 1,200.00; Dr disposal clearing 350.00; Cr fixed-asset cost 1,200.00; Cr disposal gain 350.00. Each side is 1,550.00; the separate Receivables effect is outside this Assets journal. |

These fixtures have accumulated impairment `0.00`; when impairment exists its
exact posted total is an additional debit to `ACCUMULATED_IMPAIRMENT` and is
included in `NBV` before calculating gain or loss. Example 012T's VAT exists
only in Receivables. Example 018 creates no `proceedsReceivableId` and no
clearing line. The zero-tax Receivables effects in 012 and 013 require an
explicit effective zero-rate/exempt tax rule, not an implicit tax default.

### Lifecycle, reversal and retry semantics

Operational confirmation already sets `AssetStatus.DISPOSED`; that status
does not prove a posted journal. Until disposal evidence is recorded,
`AssetLedgerStatus` remains its capitalization-derived value. The Assets
implementation adds `AssetLedgerStatus.DISPOSAL_POSTED`, derived only after a
disposal evidence row is recorded; it does not overload `POSTED`, which denotes
active capitalization evidence. For a disposed asset, `DISPOSAL_POSTED` takes
precedence over the capitalization-derived states; operational status remains
`DISPOSED` before and after ledger posting. The disposal state has no exit in
this slice: disposal reversal is explicitly unavailable. Neither
`recordCapitalizationReversal` nor a generic `REVERSAL` journal may reverse a
disposal. A future reversal requires a separately accepted, atomic
Assets/Receivables/Workflow/Accounting contract, including any settled-receipt
refund path; absent that contract, fail closed and retain the original evidence.

The entity plus stable disposal event key is unique. An exact retry returns
the original result only when entity, asset, event ID, source pair, Workflow
posting ID, journal ID, date, currency, all vector snapshots and
`proceedsReceivableId` match. A changed retry, second journal for the same
disposal, reused receivable ID, or conflicting zero/positive-proceeds payload
rejects without another journal, receivable, evidence row or success audit.
Workflow derives its Receivables identity from entity and disposal; Assets
retains the existing unique event-source, Accounting-source and journal
constraints. Serialize the entity's coupled work in one `REQUIRED`
transaction and the approved entity-lock order (entity, Assets source,
Receivables, Accounting). Any validation, mapping, period or posting failure
rolls back every write; do not use `REQUIRES_NEW`.

Every read and write remains administrator-only and entity-scoped. Recheck
the actor's access on each public call; reject foreign-entity IDs, missing or
inactive mappings, closed periods, mismatched source/journal data, invalid
receivable evidence and changed retries before an evidence/history write.
Unauthorized calls retain the existing permission failure. Failures create
neither disposal evidence nor an Assets success-history event.

### Additive persistence and module boundaries

Issue #916 implements the accepted Assets slice in the append-only
`V19004__assets_disposal_ledger_evidence.sql` under
`erp-assets/src/main/resources/META-INF/kitchensink/assets/db/migration/`;
`V19002` and `V19003` remain unchanged. The migration extends the event-type
check to include `DISPOSAL`, keeps every disposal reversal field null, and adds
nullable `DECIMAL(19,2)` snapshots for cost, accumulated depreciation,
accumulated impairment, proceeds, gain and loss, plus a nullable positive
`BIGINT` `proceeds_receivable_id`; `event_amount` stores `NBV`. Because
`V19002` defines `event_amount` with an inline `CHECK (event_amount > 0)`,
`V19004` locates and drops that inherited positive-only check by expression
before adding the disposal-specific check below:

```sql
ALTER TABLE assets_ledger_posting_evidence
    ADD CONSTRAINT ck_assets_ledger_event_amount CHECK (
        (event_type = 'DISPOSAL' AND event_amount >= 0)
        OR (event_type <> 'DISPOSAL' AND event_amount > 0)
    );
```

The check permits zero NBV only for `DISPOSAL`; all other event types retain
the strictly positive amount rule. The schema requires disposal snapshots and
requires them to be null for other event types, enforces nonnegative exact
amounts, `NBV = cost - accumulated depreciation - accumulated impairment`,
mutually exclusive gain/loss with the formulas above, and a receivable ID iff
proceeds are positive. It preserves the existing unique event-source,
Accounting-source, journal and reversal constraints and adds entity-scoped
uniqueness for a non-null receivable ID. The Receivables ID is an opaque public
reference with no cross-module foreign key; entity/asset ownership and history
indexes remain in place.

Assets uses only its existing Accounting public edge; it adds no edge to
Receivables or Workflow and reads no foreign tables. Workflow must verify both
owner records through `AssetService` and `ReceivablesService` public APIs. The
existing project/module graph includes these direct Maven/JPMS edges:
`org.kitchensink.erp.workflow -> org.kitchensink.erp.assets` and
`org.kitchensink.erp.workflow -> org.kitchensink.erp.receivables`; no new edge
is needed. This corrects the module boundaries stated above. The Assets
implementation does not add a Workflow coordinator, Receivables integration,
UI registration or changes to the applied migrations preceding `V19004`.

The Assets signatures, `DISPOSAL_POSTED`, `V19004`, evidence snapshots and
exact validation surface are implemented by issue #916; issue #1060 adds
disposal-aware general-ledger reconciliation without changing persistence.
The coordinated Workflow posting and Receivables verification above remain
**PROPOSED**; this Assets implementation does not complete issue #263's
end-to-end Workflow path or add UI registration, account roles or mappings.

### V19004 check correction and verification (#891)

The source is [`V19003__assets_depreciation_impairment_evidence.sql`](../../../erp-assets/src/main/resources/META-INF/kitchensink/assets/db/migration/V19003__assets_depreciation_impairment_evidence.sql#L34-L44).
It defines separate `ck_assets_ledger_event_type` and
`ck_assets_ledger_reversal_fields` checks; extending only the event-type check
would still reject a disposal row. Because `V19003` is applied and immutable,
the append-only `V19004` replaces both checks with these equivalent
expressions. It drops and recreates
`ck_assets_ledger_event_type` with:

```sql
CHECK (event_type IN
    ('CAPITALIZATION', 'DEPRECIATION', 'IMPAIRMENT', 'DISPOSAL', 'CAPITALIZATION_REVERSAL'))
```

and `ck_assets_ledger_reversal_fields` with:

```sql
CHECK (
    (event_type IN ('CAPITALIZATION', 'DEPRECIATION', 'IMPAIRMENT', 'DISPOSAL')
        AND reverses_evidence_id IS NULL AND reversed_journal_id IS NULL
        AND reversal_reference IS NULL AND reversal_reason IS NULL)
    OR (event_type = 'CAPITALIZATION_REVERSAL' AND reverses_evidence_id IS NOT NULL
        AND reversed_journal_id IS NOT NULL AND reversal_reference IS NOT NULL
        AND reversal_reason IS NOT NULL)
)
```

Thus `DISPOSAL` is accepted only as a forward event with all four reversal
fields null; only `CAPITALIZATION_REVERSAL` may carry them, and it still
requires every field. `AssetsDisposalLedgerMigrationTest` accepts disposal
with null reversal fields and rejects it when any individual field is
populated; it also rejects a capitalization reversal missing each required
field independently.

The replacement `ck_assets_ledger_event_amount` check accepts a disposal with
`event_amount = 0.00` and rejects a negative disposal amount. For every
non-disposal event type (`CAPITALIZATION`, `DEPRECIATION`, `IMPAIRMENT` and
`CAPITALIZATION_REVERSAL`), the migration test rejects zero and negative
amounts; positive forward events and a complete capitalization reversal are
accepted. Both zero-NBV fixtures exercise `NBV = event_amount = 0.00` with zero
and positive proceeds.

`AssetsDisposalLedgerMigrationTest` verifies `V19004` on a fresh install and
an upgrade from `V19003` with higher version `20001` already installed. It
asserts normal `OUT_OF_ORDER` application, compares event-type, reversal-field
and event-amount check constraints across both paths, and runs acceptance and
rejection cases against each schema. `V19003` remains unchanged.