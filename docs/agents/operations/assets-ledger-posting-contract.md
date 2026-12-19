<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Assets ledger-posting evidence contract — Operations

AI-generated educational example. Not production software.

**Work package:** KS-REC-209 / issue #764

**Status:** **PARTIALLY IMPLEMENTED** by issues #780 and #790; capitalization, approved depreciation/impairment evidence and exact capitalization reversal are available. Disposal evidence and coordinated Workflow posting remain unavailable.

## Purpose and ownership

The accepted fixed-asset posting boundary in
[`../finance/fixed-asset-posting-decision.md`](../finance/fixed-asset-posting-decision.md)
requires Assets to retain immutable evidence after Workflow posts a journal.
Issue #780 implements the Assets evidence API and `V19002` persistence for
capitalization and its exact Accounting reversal. Issue #790 extends evidence
to approved depreciation and impairment previews with `V19003` persistence.
`Asset.ledgerStatus` remains derived only from capitalization evidence;
`AssetService.postingSource` remains a read-only handoff for approved preview
and confirmed disposal facts. Assets still exposes no journal-creation path or
Workflow coordinator, and disposal evidence remains unavailable.

Workflow owns the transaction coordinating source validation, Accounting's
journal, Assets evidence and Workflow's result. Accounting alone creates and
reverses journals. Assets validates a supplied posted journal through the
public `AccountingService.journal(actor, entityId, journalId)` API and writes
only its own evidence. It must not create, edit or reverse journals, query
Accounting or Workflow tables, or depend on Workflow.

## Public API and capability availability

The following types and methods are in the exported
`org.kitchensink.erp.assets.api` package. `recordLedgerPosting` accepts
`CAPITALIZATION`, `DEPRECIATION` and `IMPAIRMENT`; `DISPOSAL` remains rejected.
The separate capitalization-reversal method is available.

```java
public enum AssetLedgerPostingEventType {
    CAPITALIZATION, DEPRECIATION, IMPAIRMENT, DISPOSAL, CAPITALIZATION_REVERSAL
}

public record AssetLedgerPostingRequest(
        AssetLedgerPostingEventType eventType,
        String eventSourceType,
        String eventSourceReference,
        long workflowPostingId,
        long journalId) {}

public record AssetLedgerPosting(
        long id, long entityId, long assetId, AssetLedgerPostingEventType eventType,
        String eventSourceType, String eventSourceReference, long workflowPostingId,
        long journalId, String accountingSourceType, String accountingSourceReference,
        BigDecimal eventAmount, String currency, LocalDate effectiveOn,
        Long reversesEvidenceId, Long reversedJournalId,
        String reversalReference, String reversalReason,
        String recordedBy, Instant recordedAt) {}

AssetLedgerPosting recordLedgerPosting(
        Actor actor, long entityId, long assetId, AssetLedgerPostingRequest request);

AssetLedgerPosting recordCapitalizationReversal(
        Actor actor, long entityId, long assetId, long originalEvidenceId,
        long reversalJournalId, String reversalReference, LocalDate reversalDate, String reason);

Optional<AssetLedgerPosting> ledgerPosting(
        Actor actor, long entityId, long assetId, AssetLedgerPostingEventType eventType,
        String eventSourceType, String eventSourceReference);

List<AssetLedgerPosting> ledgerPostings(Actor actor, long entityId, long assetId);
```

For capitalization, Assets derives the amount and currency from the
entity-owned asset and the effective date from the matching posted journal.
For depreciation and impairment, it derives the exact amount, effective date
and currency from the corresponding approved Assets preview. The request cannot
override these facts. Disposal amounts described below remain future contract
scope; a disposal journal, if separately accepted, must be validated against
the complete cost/contra/proceeds/gain-or-loss vector, not by comparing its
total debits with carrying value. For a reversal,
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
recorded. Disposal source facts remain read-only and unrecordable. A dependent
journal cannot be recorded without an active capitalization evidence entry.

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
- A Workflow consumer needs the direct
  `org.kitchensink.erp.workflow -> org.kitchensink.erp.assets` edge. The
  architecture DAG permits it, but it is absent from the current Workflow
  module descriptor and registered dependency table. Core/Integration must
  coordinate and verify that edge in a separate authorized change; this
  proposal does not add it.
- Assets never depends on Workflow and reads no Accounting/Workflow tables.
  No table-level foreign keys cross those module boundaries.
- The capitalization evidence DTOs, service methods, reversal guard,
  `V19002`, derived `Asset.ledgerStatus` and behavioral tests are implemented by
  issue #780. Issue #790 adds approved depreciation/impairment evidence and
  `V19003`; it does not make a Workflow posting path, Workflow-to-Assets edge,
  disposal evidence or general-ledger reconciliation available.
- Assets uses the already integrated direct Assets-to-Accounting public API
  edge. No cross-module table reads/foreign keys or Workflow dependency were
  added. Migration upgrade ordering remains a Core/Integration responsibility.