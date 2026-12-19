<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Assets ledger-posting evidence contract — Operations proposal

AI-generated educational example. Not production software.

**Work package:** KS-REC-209 / issue #764

**Status:** **PROPOSED**; not an available API or posting capability.

## Purpose and ownership

The accepted fixed-asset posting boundary in
[`../finance/fixed-asset-posting-decision.md`](../finance/fixed-asset-posting-decision.md)
requires Assets to retain immutable evidence after Workflow posts a journal.
The integrated Assets slice currently has no posted-journal evidence and maps
`Asset.ledgerStatus` to `NOT_POSTED`; `AssetService.postingSource` remains a
read-only, non-posting handoff. This proposal defines only the Assets evidence
contract. It does not expose a posting path, change the existing behavior, or
make Finance's proposed mappings or Workflow operations available.

Workflow owns the transaction coordinating source validation, Accounting's
journal, Assets evidence and Workflow's result. Accounting alone creates and
reverses journals. Assets validates a supplied posted journal through the
public `AccountingService.journal(actor, entityId, journalId)` API and writes
only its own evidence. It must not create, edit or reverse journals, query
Accounting or Workflow tables, or depend on Workflow.

## Proposed public API

Add the following to the exported `org.kitchensink.erp.assets.api` package;
all names and signatures remain proposals:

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

`recordLedgerPosting` accepts only forward event types. Assets derives amount
and currency from its entity-owned asset/source records and the effective date
from the source event or matching posted journal; the request cannot override
those facts. `eventAmount` is the allocated asset cost
for capitalization, the exact approved preview amount for depreciation or
impairment, and the confirmed carrying value for disposal. A disposal journal
is validated against the complete cost/contra/proceeds/gain-or-loss vector,
not by comparing its total debits with carrying value. For a reversal,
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

Before writing, Assets requires the entity-owned Accounting journal to be
`POSTED`, to match the entity, event source pair, functional currency and
effective date, and to balance. It validates the event-specific account-role
lines and exact amounts against Assets-owned facts; matching only the journal
total is insufficient. A missing, draft, cross-entity, wrong-source, wrong-
date, wrong-currency, unbalanced or amount-mismatched journal is rejected
without an evidence write. This validation does not make the Finance role
mappings or Workflow posting contract available.

For capitalization, Workflow first verifies the same-entity, eligible
Payables `EXPENSE` line and allocation capacity. Assets verifies the asset
identity, registered cost, source-key shape and the reclassification journal;
it does not read Payables or trust `acquisitionReference`. For depreciation,
impairment and disposal, use the existing public
`AssetService.postingSource(actor, entityId, assetId, eventType, eventId)`
and the corresponding persisted Assets records. Pending previews and
unconfirmed disposals cannot be recorded. A dependent journal cannot be
recorded without an active capitalization evidence entry.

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

Capitalization reversal is the only reversal proposed here. It reverses one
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
or disposal dependency remains. This includes an accepted source preview
still eligible for posting, a confirmed operational disposal, and posted
dependent evidence without its own accepted reversal or reconciliation.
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
this recorder does not create it or allow it to override the history-derived
capitalization state. The current Assets API does not yet expose `POSTED` or
`REVERSED`; adding those states and deriving `Asset.ledgerStatus` from the
evidence history is future implementation, not part of this proposal's
availability.

All queries and writes are entity-scoped and administrator-only, consistent
with the current Assets financial-data boundary. Validate the actor's access
to the requested entity on every call. Invalid IDs, cross-entity references,
source/journal mismatches and changed retries reject; ineligible lifecycle or
dependent-event transitions reject; unauthorized actors receive the existing
permission failure. A failed validation writes neither evidence nor an
Assets success-history event.

## Proposed `V19002` persistence shape

If the accepted API requires durable evidence, add an append-only
`V19002__asset_ledger_posting_evidence.sql` under
`META-INF/kitchensink/assets/db/migration/`; preserve applied `V19001`.
Create an Assets-owned evidence table with a generated evidence ID, composite
entity/asset ownership, event type and event key, Workflow posting ID,
Accounting journal ID and actual Accounting source pair, exact event amount,
functional currency, effective date, nullable original-evidence/reversed-
journal/reversal-reference/reason fields, recording actor and timestamp.
Use `DECIMAL(19,2)` for amounts and the existing entity/asset composite
foreign-key convention.

Enforce unique `(entity_id, event_source_type, event_source_reference)`,
`(entity_id, accounting_source_type, accounting_source_reference)` and
`(entity_id, accounting_journal_id)` keys, plus at most one reversal per
original evidence entry. Use a self-reference for the reversed Assets
evidence. Do not add foreign keys or reads to Accounting journal or Workflow
tables; journal and Workflow IDs are validated public references. Index
entity/asset/effective-date/evidence-ID history reads. The migration need not
alter `assets_asset`: `V19001` has no stored ledger-status column, so the
public status can be derived from append-only evidence. `V19002`, the DTOs,
the service methods, enum additions and tests are all future work; none is
created or registered by this issue.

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
- The evidence API, `V19002`, posted-status behavior and Workflow/Accounting
  posting path remain **PROPOSED**, not `AVAILABLE`. No application code,
  migration, registration, tests or UI changes are included here.
- After this PR is merged, Operations must request exact-blob reviews from
  Integration and Core via issue #764 and cite the reviewed document SHA. Keep
  this proposal `PROPOSED` until those decisions and the separately owned
  implementation gates are satisfied; the reviews do not make any API, edge,
  migration or posting behavior available.