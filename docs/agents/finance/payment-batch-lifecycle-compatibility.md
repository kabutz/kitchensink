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

## Follow-up: executable AP batch lifecycle proposal — KS-REC-085 / #492

**Decision:** Finance accepts a separate, additive executable-batch contract;
this proposal does not change the #370 compatibility decision above. **Status:**
PROPOSED — no new API, state, reservation, migration or workflow is available,
and the original implementation issue #144 remains blocked. The source/API
review below is against `origin/master` at
`3a77b5b2c754cdfad08219c9b207a9f0065ed41f`.

### Source authority and compatibility boundary

Keep `TreasuryService.createPaymentBatch(Actor, long, String, String,
List<Long>)`, `PaymentBatch`, and the applied `V13001`/`V13002` behavior exactly
as recorded above: it creates an immediate `SETTLED` reference to already-
posted `PayablePayment` IDs, can reuse those IDs in another reference batch,
and performs no AP, GL, cash or bank effect. Do not extend its status check,
lines, DTO, reservation semantics or meaning of `SETTLED` to implement the new
workflow. Give executable batches a distinct API, DTO and persistence
namespace; their references/results are not legacy `PaymentBatch` records.

The new source is an entity-owned `org.kitchensink.erp.payables.api.PaymentProposal`
in `DRAFT`, backed by posted, undisputed supplier invoices with positive open
balances. Its lines snapshot those balances; `PayablesService.executePaymentProposal`
rechecks them, creates the authoritative supplier payment(s), allocates them
to the invoices, and posts the existing `SUPPLIER-PAYMENT` Dr AP / Cr CASH
journal through Accounting. Treasury must not create AP payments, change AP
invoice balances, or write a second journal. An existing `PayablePayment` is
already posted, so it remains eligible only for the old reference-only path.

Payables currently stores invoice/payment currency codes but exposes no FX
rate or booked-functional-amount snapshot; Accounting's `JournalLineRequest`
is explicitly in functional currency. The new executable path therefore
rejects non-functional-currency proposals until an accepted FX source and
conversion contract exists. This proposal does not assert that a currency
label alone makes a foreign-currency Payables journal correct, and it does not
change the existing Payables API.

The integrated `PaymentProposal.supplierId` may be null and
`executePaymentProposal` groups its lines by supplier while returning only the
first payment ID. The first executable-batch contract therefore accepts a
proposal only when all its invoice lines resolve to exactly one supplier; a
mixed-supplier proposal rejects rather than hiding payment IDs. A later
multi-supplier contract must first expose every payment and journal result.
The Payables source lifecycle exposes `PaymentProposalStatus.REVERSED` as the
effective terminal state only after Payables commits reversal evidence. The
proposal row retains its V12002 `EXECUTED` status and original `payment_id`;
V12004's additive representation and public status derivation are specified
below. Reservation status remains separate from proposal approval/execution
state.

### State, amounts, reuse and authorization

The separate `org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus`
has these allowed transitions:

| Current state | Command | Next state | Rule |
| --- | --- | --- | --- |
| Absent | Create draft | `DRAFT` | Reserve the exact Payables proposal/invoice sources in the same transaction. |
| `DRAFT` | Approve | `APPROVED` | Freeze proposal IDs, line amounts, one currency and payment date; record actor/time. |
| `DRAFT` or `APPROVED` | Cancel | `CANCELLED` | Allowed only before execution; require a reason, release every active source reservation atomically and retain history. |
| `APPROVED` | Execute | `EXECUTED` | Payables executes every reserved proposal; store each resulting payment and journal ID. |
| `EXECUTED` | Full reversal | `REVERSED` | Payables reverses every source payment, appends exact allocation-reversal evidence and reopens invoice balances; preserve all original and reversal IDs. |
| `CANCELLED` or `REVERSED` | Any lifecycle write | — | Terminal; a new batch requires a new reference/source key and, after reversal, a new Payables proposal ID. |

There is no cancel/reopen after execution, no partial batch execution or
reversal, and no persisted `EXECUTING` state: the synchronous transaction
either commits the complete transition or none of it. `EXECUTED` means Payables
created the payment and accounting effects; it is not proof of an external
bank transfer or a matched statement. Keep bank import/matching separate.
Reservations have no automatic timeout: an abandoned draft remains reserved
until an Admin cancels it through Workflow.

One batch contains 1–50 distinct proposal IDs, one entity, one payment date
and one currency. Every proposal and line must use the same currency as the
entity's functional currency; no mixed-currency totals, FX conversion, bank
account choice or real-bank call is implied. The immutable batch total is the
exact cent sum of its proposal totals. Duplicate invoice IDs across proposals,
mixed-supplier proposals, disputed, foreign-entity, non-functional-currency or
draft invoices, changed open balances, or a source currency mismatch reject.
Revalidate each proposal and invoice at approval and execution; do not trust a
stale source snapshot.

Reserve each proposal and each invoice line at draft creation with a durable,
entity-scoped Payables reservation. At most one active executable batch may
reserve a proposal or invoice. Direct `cancelPaymentProposal` and
`executePaymentProposal` reject a reserved proposal; direct
`allocatePayment` and execution of any other proposal that touches a reserved
invoice also reject. Only `executeReservedPaymentProposal` may consume those
sources with the exact reservation reference. This prevents a second AP
payment path from consuming the batch's source.
Other AP events that change an invoice are revalidated at batch
approval/execution; stale or disputed sources fail atomically and require
cancellation/recreation. Cancellation releases the reservation, leaving an
unexecuted proposal available to a new batch or the existing Payables path.
Execution consumes the proposal and closes its active reservation. Reversal
adds one immutable reversal record; the proposal row remains `EXECUTED` with
its original `payment_id`, while Payables exposes its effective status as
`REVERSED`. Only after Payables reopens the invoice may a new proposal ID
reserve that invoice.
None of these reservation rules apply to the existing reference-only batches,
which continue to permit payment-ID reuse.

Use the current role model: `ADMIN` only for create, approve, execute, cancel
and reverse; `ADMIN` and entity-authorized `VIEWER` may read/search. Approval
is an explicit recorded state transition, not an approval implied by draft
creation. The current actor contract has no separate approver/executor role;
this proposal adds no maker-checker restriction or new role. Record immutable
state history with actor, timestamp, from/to state and any required reason.

### Proposed public contract shapes

These are candidate contracts for owner review, not available APIs. UI and
external callers send lifecycle writes to Workflow; lower-module commands
remain source/state operations and never construct cross-module journals.

| Owner | Fully qualified candidate command | Contract |
| --- | --- | --- |
| Treasury | `org.kitchensink.erp.treasury.api.TreasuryService.createExecutablePaymentBatchDraft(Actor actor, long entityId, String reference, String sourceKey, LocalDate paymentDate, List<Long> paymentProposalIds)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch` | Persist only after every proposal and invoice has the matching active Payables reservation derived from this batch source key; verify through public Payables APIs. Never change legacy `createPaymentBatch`. |
| Treasury | `org.kitchensink.erp.treasury.api.TreasuryService.approveExecutablePaymentBatch(Actor actor, long entityId, long batchId)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch`; `cancelExecutablePaymentBatch(Actor actor, long entityId, long batchId, String reason)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch` | Guard the state transition and append state history; Workflow coordinates reservation release on cancellation. |
| Treasury | `org.kitchensink.erp.treasury.api.TreasuryService.recordExecutablePaymentBatchExecution(Actor actor, long entityId, long batchId, List<org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine> results)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch`; `recordExecutablePaymentBatchReversal(Actor actor, long entityId, long batchId, String reversalReference, LocalDate reversalDate, String reason, List<org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine> results)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch` | Re-read and validate every proposal, reservation, payment and journal through public Payables/Accounting APIs; require exactly one result per source proposal and reconcile line IDs/amounts to the batch total. On reversal, reject if any payment has an active statement match. Persist only the complete verified result set; do not post or reverse journals. |
| Treasury | `org.kitchensink.erp.treasury.api.TreasuryService.executablePaymentBatch(Actor actor, long entityId, long batchId)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch`; `executablePaymentBatchBySourceKey(Actor actor, long entityId, String sourceKey)` → `Optional<org.kitchensink.erp.treasury.api.ExecutablePaymentBatch>`; `searchExecutablePaymentBatches(Actor actor, long entityId, String text, org.kitchensink.erp.treasury.api.ExecutablePaymentBatchStatus status, int page, int size)` → `org.kitchensink.erp.treasury.api.TreasuryPage<org.kitchensink.erp.treasury.api.ExecutablePaymentBatch>` | Entity-scoped detail/source-key/search returns the new type, separate from legacy reference batches. |
| Payables | `org.kitchensink.erp.payables.api.PayablesService.reservePaymentProposalForBatch(Actor actor, long entityId, long proposalId, String reservationReference)` → `org.kitchensink.erp.payables.api.PaymentProposalReservation`; `releasePaymentProposalReservation(Actor actor, long entityId, long proposalId, String reservationReference, String reason)` → `void`; `paymentProposalReservation(Actor actor, long entityId, long proposalId)` → `Optional<org.kitchensink.erp.payables.api.PaymentProposalReservation>` | Validate and lock the DRAFT proposal and posted invoice lines; reserve/release proposal and invoice capacity atomically. The reservation reference is opaque to Payables and has no Treasury foreign key. |
| Payables | `org.kitchensink.erp.payables.api.PayablesService.executeReservedPaymentProposal(Actor actor, long entityId, long proposalId, String reservationReference, LocalDate paymentDate)` → `org.kitchensink.erp.payables.api.PayablePayment` | Require the matching active reservation and one-supplier proposal; use the existing Payables payment/allocation/journal path and a deterministic Payables-owned payment reference/source key. |
| Payables | `org.kitchensink.erp.payables.api.PayablesService.reverseExecutedPaymentProposal(Actor actor, long entityId, long proposalId, long payablePaymentId, String reservationReference, LocalDate reversalDate, String reason)` → `org.kitchensink.erp.payables.api.PayablePaymentReversal`; `paymentProposalReversal(Actor actor, long entityId, long proposalId)` → `Optional<org.kitchensink.erp.payables.api.PayablePaymentReversal>` | Require the matching consumed reservation and original payment ID. Payables alone calls fully qualified `org.kitchensink.erp.accounting.api.AccountingService.reverseJournal`, appends allocation-reversal evidence, reopens invoice balances and records the linked reversal; original payment/allocation/journal rows are never deleted or edited. `allocatePayment` rejects a reversed payment. Keep `PayablePaymentStatus` as allocation state; expose reversal evidence separately. |
| Workflow | `org.kitchensink.erp.workflow.api.WorkflowService.createExecutablePaymentBatch(Actor actor, long entityId, String reference, String sourceKey, LocalDate paymentDate, List<Long> paymentProposalIds)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch`; `approveExecutablePaymentBatch(Actor actor, long entityId, long batchId)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch`; `cancelExecutablePaymentBatch(Actor actor, long entityId, long batchId, String reason)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch` | Coordinate Treasury lifecycle changes with Payables reservations through public APIs. |
| Workflow | `org.kitchensink.erp.workflow.api.WorkflowService.executeExecutablePaymentBatch(Actor actor, long entityId, long batchId)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch`; `reverseExecutablePaymentBatch(Actor actor, long entityId, long batchId, String reversalReference, LocalDate reversalDate, String reason)` → `org.kitchensink.erp.treasury.api.ExecutablePaymentBatch` | Sole cross-module execution/reversal commands; return the persisted batch with per-source results. |

`org.kitchensink.erp.treasury.api.ExecutablePaymentBatch` has `long id`,
`long entityId`, normalized `String reference`/`sourceKey`,
`ExecutablePaymentBatchStatus status`, `LocalDate paymentDate`, functional
`String currency`, exact `BigDecimal totalAmount`, creator/approval/execution/
cancellation/reversal actor and time fields, `LocalDate reversalDate`,
`String reversalReference`/reason fields, `long version`, and immutable
`List<ExecutablePaymentBatchLine> lines`. Each
`org.kitchensink.erp.treasury.api.ExecutablePaymentBatchLine` has
`long paymentProposalId`, `long supplierId`, immutable `List<Long> invoiceIds`,
exact `BigDecimal amount`, `String currency`, and nullable
`Long payablePaymentId`, `Long paymentJournalId` and `Long reversalJournalId`
until those events commit. `ExecutablePaymentBatchStatus` is the enum above.
`org.kitchensink.erp.payables.api.PaymentProposalReservation` has `long id`,
`long entityId`, `long proposalId`, immutable `List<Long> invoiceIds`, opaque
`String reservationReference`, state (`RESERVED`, `RELEASED`, `CONSUMED`),
actor and timestamp fields. `org.kitchensink.erp.payables.api.PayablePaymentReversal`
links `proposalId`/`payablePaymentId` and `originalJournalId` to
`reversalJournalId`, `LocalDate reversalDate`, reference/reason, actor/time
and exact per-invoice allocation-reversal amounts. These types and signatures
are proposals only.

`org.kitchensink.erp.treasury.api.ExecutablePaymentBatchHistory` exposes the
entity/batch IDs, from/to states, actor, timestamp and transition reason;
`org.kitchensink.erp.treasury.api.TreasuryService.executablePaymentBatchHistory(Actor actor,
long entityId, long batchId)` returns `List<org.kitchensink.erp.treasury.api.ExecutablePaymentBatchHistory>` in stable order.

### Idempotency, transaction, cancellation and reversal

Normalize `reference` and `sourceKey` with the existing entity-scoped code
rules: trim, uppercase with `Locale.ROOT`, valid `[A-Z0-9][A-Z0-9_-]*`, at
most 40 and 60 characters respectively. They are unique in the new executable
batch namespace; legacy reference batches retain their existing key space and
behavior. Canonicalize proposal IDs as a sorted distinct set. An exact
`(entityId, sourceKey)` retry with the same reference, date and proposal set
returns the saved batch ID; any changed field or payload under that key
rejects. Repeating approval or cancellation in the already-committed state is
a no-op only for the same recorded decision/reason; changed decisions reject.
Execution of an already `EXECUTED` batch returns its stored result without
calling Payables again. Reversal uses a normalized entity-unique
`reversalReference` at batch scope (maximum 40 characters); exact
batch/date/reason retry returns the saved reversal, and a conflicting payload
rejects. Payables derives each
Accounting reversal reference as `PB-REV-<proposalId>` (at most 26 characters)
so a batch reversal of many proposals never truncates or reuses one AP journal
reference. Accounting continues to use `JOURNAL-<originalJournalId>` as the
reversal source reference; `PB-REV-<proposalId>` is the separate journal
reference argument. Never infer retry identity from equal amounts or from the
legacy batch's existing `sourceKey`.

Before reserving, Workflow looks up the new batch by normalized
`(entityId, sourceKey)`: an exact existing payload returns its current state,
including `CANCELLED`/`REVERSED`, without recreating reservations; a changed
payload rejects. For a new key, derive the opaque Payables reservation
reference as `TREASURY-PB-<normalizedSourceKey>` (12-character prefix plus at
most 60 characters = 72), reserve each proposal/invoice, then create the
Treasury draft only after it verifies the complete matching reservation set.
All steps share the outer transaction. The database unique keys and entity
serialization settle concurrent creates; an exact concurrent retry returns
the saved batch, while a changed payload rejects and leaves no orphan
reservation.

Payables derives stable payment reference `PB-PAY-<proposalId>` (at most 26
characters for a positive `long`) and payment source key
`PB-PROPOSAL-<proposalId>` (at most 31); these fit existing 40/60-character
limits. A repeated reservation for the same proposal, invoice set and batch
token returns the saved reservation, while reuse of an active proposal or
invoice under another token rejects. Payables owns both generated values and
fails closed on a collision. An execution of a completed proposal is never
treated as a second payment.

`WorkflowService` is the single outer transaction owner with
`@Transactional(propagation = Propagation.REQUIRED)`. It locks the batch,
proposal reservations and invoice IDs in deterministic order, calls the
Payables producer commands, then records the complete Treasury result and
Platform audit. Treasury and Payables participants join the same transaction;
there are no foreign-table writes, direct Treasury-to-Accounting calls,
`REQUIRES_NEW`, external bank calls or second AP/journal authority. If a
source, reservation, journal, Treasury result or audit write fails—even after
an AP journal was created—the transaction rolls back every participant. The
batch remains `APPROVED` with its reservations on execution failure, and
`EXECUTED` on reversal failure. Corrected source/date terms require cancelling
the unexecuted batch and creating a new one; do not silently substitute dates
or amounts.

Serialize create/approve/cancel/execute/reverse on the entity gate, then lock
the batch and sorted proposal/invoice identities. Each status transition uses
the expected status/version and must update exactly one row. On zero affected
rows, reread and return only an identical already-committed result; otherwise
reject as a conflict. The database's active-reservation uniqueness remains
the final guard against two batches consuming the same unpaid invoice.

Cancellation is allowed from `DRAFT` or `APPROVED` only. It releases every
proposal/invoice reservation and records `CANCELLED` atomically; an exact
repeat does not add another event. Executed batches cannot be cancelled. Full
reversal is allowed only while none of the generated PayablePayment IDs is
matched to an imported Treasury statement line. If any payment is already
matched, reject reversal; a bank return/compensating movement requires a
separate accepted contract. Otherwise Payables reverses each payment journal
and appends exact allocation-reversal evidence while reopening invoice
balances; it never edits or deletes the original journal/payment/allocation
rows. Workflow marks the batch `REVERSED` only
after all results succeed in the same transaction. A reversed proposal is
never reusable; a new proposal may be made from the reopened invoice balance.
Both payment and reversal dates must pass Accounting's open-period checks;
never substitute dates, backdate or reopen a closed period.

### Worked example and migration ownership

For one EUR-functional entity, let DRAFT proposal `P-501` snapshot one
undisputed posted invoice for EUR 100.00 and single-supplier proposal `P-502`
snapshot another for EUR 152.00. An executable batch containing both has an
immutable EUR 252.00 total. Create reserves both proposal and invoice sources;
approval records an Admin decision. Execution calls Payables twice, producing
the two authoritative AP payment IDs, allocations and `SUPPLIER-PAYMENT`
journals, then stores those exact results and marks the batch `EXECUTED`.
There is no Treasury journal, FX conversion, bank transfer or second cash
credit. A replay returns the same two IDs and does not post again. Cancelling
before execution instead releases both reservations and leaves both proposals
available. A mixed EUR/GBP batch or one proposal containing invoices from two
suppliers rejects.

### Required regression evidence for future implementation

These are requirements for the producer/orchestration issues, not tests run
by this documentation decision:

- Preserve the legacy `createPaymentBatch` path and observable behavior:
  immediate `SETTLED`, exact idempotency, same payment reused across distinct
  reference batches, and Viewer cannot create either kind of batch.
- Reject draft/unposted, disputed, cross-entity, changed-balance,
  non-functional-currency and mixed-supplier proposals; preserve exact invoice
  amounts and verify functional-currency totals.
- Race two batches for the same proposal or invoice: one active reservation
  wins; direct proposal cancellation/execution and invoice allocation cannot
  bypass it. Cancellation releases all source reservations, and the same
  source key cannot resurrect a terminal batch.
- Verify exact create/approve/execute/cancel/reversal retries return stored
  state/results without duplicate AP payments, allocations, journals or
  history; changed reference, dates, proposals, reason or source payload
  rejects.
- Execute a multi-proposal batch and assert one Payables payment/allocation/
  journal per proposal, exact batch totals, no Treasury journal or bank call,
  and matching source/result IDs. Inject failure after an earlier Payables
  journal but before later AP/Treasury/audit writes and assert all effects
  roll back.
- Exercise closed-period and backdated payment/reversal dates; assert no
  automatic date substitution, partial batch or changed source marker.
- Reverse a full unmatched batch and assert exact linked Accounting
  reversals, append-only Payables allocation-reversal evidence, reopened
  invoice balances, effective `REVERSED` proposal states, retained original
  proposal `payment_id` links and preserved Treasury history. Reject reversal
  after a payment has an active statement match; inject a reversal failure and
  assert the entire batch stays `EXECUTED` with no reversal evidence.
- Verify `V13003` and `V12004` on fresh and upgrade databases: preserve every
  legacy `V13001`/`V13002` row, enforce active-reservation uniqueness, and
  append terminal history atomically with removing active reservations.
- Verify entity scoping, Admin-only writes, Viewer reads, JPMS/Maven module
  boundaries, and migration discovery when Core/Integration register their
  approved modules. Use fixed dates and no real bank integrations.

| Owner | Append-only migration / persistence slice |
| --- | --- |
| Treasury | `V13003__treasury_executable_payment_batches.sql`: new executable batch, immutable proposal/result lines and state-history tables with entity-scoped source keys and checks. Enforce unique `(entity_id, reference)`, `(entity_id, source_key)` and `(entity_id, reversal_reference)` in this new namespace. Do not alter `V13001`/`V13002`, legacy rows or the legacy batch table. |
| Payables | `V12004__payables_payment_proposal_reservations_and_reversals.sql`: a current proposal-reservation header unique by `(entity_id, proposal_id)`, current invoice-reservation rows unique by `(entity_id, invoice_id)`, append-only reserve/release/consume history, and one-to-one payment-reversal evidence linked to the retained original payment ID. See the V12004 correction below for the effective `REVERSED` status and exact link constraints. Remove active header/lines only in the same transaction that appends their terminal event; preserve `V12001`–`V12003`. Reservation records use an opaque batch reference and no Treasury FK. |
| Workflow / Core | No batch-specific Workflow-owned result table is required in this first contract; Treasury persists batch results and Payables persists source/reversal evidence. Core owns module registration, JPMS/Maven composition and the reserved Workflow migration-discovery block through #207, currently gated on #305/#372. This proposal adds no Workflow DDL; if Integration later requires independent durable orchestration state, propose and approve its migration separately. |

Planning should publish these dependent implementation slices before releasing
#144: (1) Finance/Payables producer reservation, guarded execution and
reversal (`V12004`); (2) Finance/Treasury executable batch lifecycle, history
and result persistence (`V13003`), without changing the reference API; (3)
Core completion of #207 after its existing prerequisites; and (4)
Integration/Workflow orchestration and transaction/fault-injection tests after
the public producer contracts and Core registration are available. These are
planning handoffs, not issue assignments or authorization to implement the
whole Treasury prompt. Integration must accept the transaction/result shape;
Core must accept the JPMS/reactor/Flyway boundary. Until decisions are recorded
against the exact revision and these slices are published, #144 remains
blocked and no executable API is `AVAILABLE`.

### Review evidence for PR #517 head `05e0bd3e3fde3d21e2cd8a89b233ee3145ac427e`

| Owner | Decision on that exact revision |
| --- | --- |
| Finance | **ACCEPT** the separate additive executable lifecycle and compatibility boundary above; this does not accept or implement #144. |
| Integration | **ACCEPT** the Workflow orchestration, transaction, rollback, and per-proposal result shape only; this does not accept the proposal as a whole or make APIs available. |
| Core | **REVISE** the proposal as a whole (#570): V12004 did not specify how `REVERSED` relates to V12002's status/payment constraints. |

These decisions apply only to PR #517's exact head. Finance and Integration
acceptances do not carry over to a revised document, and Core's requested
correction is not acceptance of the revision below.

At PR #517 review time, open PR #291 was inspected: its statement-import/API/
test changes did not implement this payment-batch lifecycle, but overlapped
eventual Treasury API files. Open PR #289 changed supplier-invoice/credit
retry behavior in Payables, not payment-proposal execution; it overlapped
eventual Payables API files. Neither was an integrated dependency or source
for that proposal revision.
Planning must inspect those heads before marking overlapping producer issues
ready. No application files or tests were changed/run for the PR #517
documentation decision.

### V12004 reversal-state correction for Core re-review

Core's #570 REVISE identified that V12002 stores proposal status with an
unnamed `CHECK` limited to `DRAFT`, `EXECUTED`, and `CANCELLED`; the named
`payables_proposal_payment_ck` requires `payment_id` for `EXECUTED` and NULL
otherwise. V12001–V12003 are applied and immutable. V12004 must not try to
drop the unnamed status constraint by a generated catalog name or alter any
applied migration.

Instead, V12004 adds the one-to-one
`payables_payment_proposal_reversal` evidence row for a fully reversed
proposal. It retains the original `payment_id` on
`payables_payment_proposal`; it never clears or replaces that link with a
reversal identifier. The reversal row stores the exact
`original_payment_id`, `reversal_journal_id`, reversal date/reference/reason,
actor/time, and a canonical hash of the original payment ID, normalized
reversal reference, date, and reason for exact-retry comparison. The original
journal ID remains on the linked immutable `payables_payment` row and is read
through Payables; do not duplicate or mutate it. Keep the reversal journal ID
as an Accounting-owned identifier; do not add a foreign key into Accounting's
tables.

V12004 adds a unique key on
`payables_payment_proposal(entity_id, id, payment_id)` so the reversal row can
have a composite foreign key from `(entity_id, proposal_id,
original_payment_id)` to that exact proposal/payment link, plus a same-entity
foreign key from `(entity_id, original_payment_id)` to
`payables_payment(entity_id, id)`. The reversal row is unique by
`(entity_id, proposal_id)` and by `(entity_id, reversal_reference)`, making a
proposal's full reversal single-use while keeping retries bound to its saved
evidence. The non-null original-payment link and V12002 check ensure a
reversal row cannot be attached to a draft or cancelled proposal.

The persisted proposal header therefore remains `status='EXECUTED'` with its
original non-null `payment_id` after reversal; V12002's checks remain valid
and unchanged. Payables' public `PaymentProposalStatus.REVERSED` is the
effective lifecycle status derived when the one-to-one reversal row exists.
Detail/search reads and every lifecycle command must use that effective state:
an exact retry returns the saved reversal, changed payloads reject, and a
reversed proposal cannot be executed, cancelled, or reserved again. In the
same Workflow transaction, Payables records the reversal evidence and
append-only allocation reversals, Accounting reverses the original journal,
and the invoice balances reopen. A failure rolls back the evidence and every
coupled effect, leaving the proposal effectively `EXECUTED`.

Future V12004 tests must cover fresh and upgrade databases, the unchanged
V12002 constraints, same-entity composite payment linkage, rejection of
missing/foreign/mismatched payment IDs, effective `REVERSED` reads while the
stored header remains `EXECUTED`, exact and conflicting reversal retries, and
rollback with no partial evidence or allocation changes. These are proposed
acceptance criteria, not implementation or test results. Finance/Payables,
Core, and Integration must record accept/revise decisions against this
correction's exact SHA on #492; prior PR #517 decisions do not accept it.