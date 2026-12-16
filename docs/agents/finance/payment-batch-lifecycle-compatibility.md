<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Treasury payment-batch lifecycle compatibility — Finance decision

AI-generated educational example. Not production software.

- **Decision issue:** KS-REC-035 / #370
- **Related implementation:** KS-13-002 / #144
- **Inspected baseline:** `ae17f3bc71073b0769ed21d769a09f543dde41ff`
- **Audit reference:** `a2e13184e51acdba656fe682c559585e868d0d1e`; the Treasury API, service and V13001 schema are unchanged since that audit.
- **Finance decision:** Preserve the existing immediate-`SETTLED`, reference-only `createPaymentBatch` contract. Do not add a draft/approval/execution/cancellation lifecycle to that API in this decision.

## Audited behavior

The current public method is
`org.kitchensink.erp.treasury.api.TreasuryService.createPaymentBatch(Actor, long entityId, String reference, String sourceKey, List<Long> payablePaymentIds)`; it returns the new or existing batch ID. `PaymentBatch.status` is a `String`. Its API Javadoc calls the batch a reconciliation reference for already-posted AP payment IDs and explicitly says Treasury does not re-post GL.

`JdbcTreasuryService.createPaymentBatch` validates 1–50 non-null, distinct IDs, resolves every ID using the public `PayablesService.payment(actor, entityId, paymentId)` read, and records the batch as `SETTLED` immediately. It does not call `PayablesService.recordPayment`, `allocatePayment`, `AccountingService`, a Treasury transfer, or a bank API. It writes the reference header, its payment-ID links and one audit event in its transaction.

| Source | Current persisted contract | Consequence for this decision |
| --- | --- | --- |
| Treasury batch | V13001 permits only `SETTLED`; reference and source key are unique per entity. There are no approve, execute, cancel or status-history APIs/tables. | Creation is the only state transition: absent → `SETTLED`. The state is terminal; no cancellation or reopening is supported. Preserve existing rows and the applied V13001/V13002 migrations. |
| Batch lines | Primary key is `(entity_id, batch_id, payable_payment_id)`; the `(entity_id, payable_payment_id, batch_id)` index is non-unique. | Repeating an ID within one input batch is rejected; the same AP payment ID may be referenced by distinct batches. No cross-batch reservation exists. |
| AP payment | `PayablePayment` is already posted with a non-null journal ID. `UNALLOCATED`, `PARTIALLY_ALLOCATED` and `ALLOCATED` describe invoice-allocation state, not Treasury settlement state. | The API validates only that a same-entity payment exists; all three states are accepted and its status/journal are unchanged. The UI checkbox list shows only unallocated/partially allocated payments, but Admin can enter IDs directly, so this is not a service restriction. |
| Actors | Treasury `authorizeWrite` requires `Actor.Role.ADMIN`; `authorizeRead` allows any actor with access to the entity. The current actor roles are only `ADMIN` and `VIEWER`. The UI shows the create form only to Admin. | Admin creates; Admin and Viewer may read/search. There is no separate approver or executor actor because no approval/execution transition exists. |
| Currency and amounts | A batch stores only AP payment IDs, not amount, currency, date or bank-account details. | The reference set may contain existing same-entity payments in different currencies; Treasury does not sum or convert them. This is not an executable transfer instruction. |

Here `SETTLED` means only that Treasury recorded a reference batch for
already-posted Payables payments. It is not evidence that Treasury initiated a
bank transfer, that a statement line was matched, or that a second supplier
payment was made. Payables remains the sole owner of the AP payment and its
existing journal; Inventory, bank balances and GL are unchanged by batch
creation.

## Compatibility decision

1. **Keep the existing method and its observable behavior.** It continues to
   create a `SETTLED` reference record immediately. Do not reinterpret it as a
   draft, add a hidden approval stage, or change existing `SETTLED` records.
2. **Do not reserve payment IDs across batches.** Reuse in separate reference
   batches remains allowed to preserve the current schema/service behavior;
   duplicate IDs inside a single request remain invalid. Reuse creates another
   reference only: it cannot call Payables or Accounting and cannot duplicate
   an AP payment or GL posting. Consumers must not treat a reference batch as
   an exclusive bank-settlement claim.
3. **Do not invent approval, execution or cancellation.** The current allowed
   transitions remain absent → `SETTLED` and exact retry → the same
   `SETTLED` batch. No other transition is available. A mistaken reference
   batch cannot be edited or cancelled under the current API; a new reference
   would not erase the old one.
4. **Preserve source-key replay.** Within an entity, an exact retry with the
   same reference and same set of payment IDs returns the original batch ID;
   list order is immaterial because the payload hash sorts IDs. Reusing the
   key with a changed reference or payment-ID set rejects. A different key
   creates a different reference batch, even when it contains a payment ID
   already referenced elsewhere.
5. **Keep actor segregation unchanged.** Admin-only create and entity-scoped
   Admin/Viewer read remain authoritative in the service, not merely the UI.
   The same Admin may create a reference record; there is no implied second
   actor, approval, payment release or bank authorization.

`treasury_payment_batch` has a per-entity source-key uniqueness constraint;
V13002 stores the request hash and can reconstruct it for legacy rows whose
hash is null. A retry of such a row backfills that hash after verifying the
same canonical payload. `reference` is trimmed and limited to 40 characters;
`sourceKey` is trimmed and limited to 60. Do not rewrite either migration.
Missing/foreign AP payment IDs fail through the public Payables read and the
Treasury transaction does not commit a partial batch.

### Worked reference-only example

Suppose same-entity AP payment `410` is already posted for EUR 480.00 and
payment `411` is already posted for GBP 250.00. An Admin creates reference
batch `TR-REF-01` with IDs `[410, 411]`; Treasury records one `SETTLED` batch
and one audit event, with no new AP payment, journal, bank movement or FX
calculation. Replaying the same source key/reference with `[411, 410]` returns
the same batch ID. Reusing the IDs with a new reference and source key creates
a second reference batch under the compatibility decision, but still does not
make another payment or journal. A Viewer can read either batch but cannot
create one. The example's two currencies are permitted because the API stores
no batch total or currency; it is not an executable payment instruction.

## Boundary with #144

This Finance decision resolves only compatibility for the existing
reference-only API. It does **not** implement or authorize a lifecycle for
approval, bank execution, cancellation, reservation, or payment status changes.
The remaining lifecycle acceptance in #144 is not satisfied by this decision;
Planning should keep that work blocked until it either re-scopes #144 to the
current reference-only contract or publishes a separate, owner-approved
lifecycle contract. Any future executable batch must explicitly define its
states, reservation/reuse policy, cancellation/reversal rules, actor roles,
currency grouping and effects before implementation, and must preserve old
`SETTLED` reference rows. No new method, state, reservation, migration or
workflow is proposed here.

This leaves #143 statement-import recovery unrelated. Open PR #291 changes the
statement preview/API and Treasury tests, not this decision's file; it is not
a prerequisite. No unmerged PR was used as source evidence.

## Verification evidence

**Tested source SHA:** `ae17f3bc71073b0769ed21d769a09f543dde41ff`.

| Command or source | Result |
| --- | --- |
| `./mvnw -B -pl erp-treasury -am test` | **PASS** — 15 reactor modules; Treasury ran 23 tests, 0 failures/errors/skips. |
| `TreasuryServiceTest.paymentBatchValidatesIdsAndSearches` | Covers null/empty/over-50/duplicate/missing IDs, exact source-key retry (including ID-order permutation), changed-payload rejection, Viewer read-after-create and search paging. It does not explicitly test cross-batch reuse or Viewer create denial. |
| `V13001__treasury.sql`, `V13002__treasury_transaction_payload_hashes.sql`, `TreasuryService.createPaymentBatch`, `JdbcTreasuryService.createPaymentBatch` | Confirm a single persisted `SETTLED` state, no cross-batch unique reservation, same-entity Payables read, and no AP/GL posting call. |

No application or test files were changed; the tested Treasury source is the
same audited behavior. The cross-batch-reuse and batch-specific Viewer-create
assertions are coverage gaps for any future implementation change, not changes
made by this decision.