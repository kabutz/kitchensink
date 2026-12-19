<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Production labor and overhead source contract — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-216 / issue #774. Gates #742 (finished receipt and cost conservation).
- **Status:** **PROPOSED, docs only.** No application code, migration, registration, account role or posting is added. Every type, method and table below is a proposal. Nothing is `AVAILABLE`.
- **Baseline:** `origin/master` `e7af4324`. Append-only: this file extends, and does not edit, `quality-recall-contract.md` (issue #720 section 6 "The missing finished-receipt cost source", and #732) or the accepted Finance proposal (`docs/agents/finance/finished-receipt-cost-source-proposal.md`, blob `5553c688`).

## 1. Owner decision recorded here

The owner (Heinz, 2026-12-19) decided the four inputs that section 6 of the #720 correction left open. This contract fills that table; it does not change Finance's rules.

| Section 6 gap | Decision | Owner module |
| --- | --- | --- |
| Labor rate | One hourly rate per work center, in the entity functional currency, effective-dated. | Manufacturing master data |
| Overhead absorption | One percentage of direct labor cost per work center, effective-dated, applied once at confirmation. | Manufacturing master data |
| Actual operation time | One `actualMinutes` per operation per production run, entered at confirmation with actor and timestamp. | Manufacturing |
| Acceptance event | Confirmation of each operation by an authorized user. A run cannot complete until every operation is confirmed. Confirmed time and cost are locked; only a reversal changes them. | Manufacturing |

Formula, evaluated once at confirmation:

```
labor    = round2( actualMinutes / 60 x hourlyRate )
overhead = round2( labor x overheadPercent / 100 )
```

Rounding rule: `BigDecimal` arithmetic with no intermediate rounding. `actualMinutes x hourlyRate` is divided by 60 and rounded **once** to 2 decimals with `RoundingMode.HALF_UP`. `overhead` is computed from the **already rounded** labor amount and rounded once the same way. Overhead is therefore reproducible from the stored labor cents. This matches the Finance rule that money is persisted in exact cents.

Never substitutes: planned `OperationAllocation.requiredMinutes`, routing `setupMinutes`/`runMinutesPerUnit`, BOM/standard cost, zero, or any caller-supplied cost. `ProductionCostInput.actualCost` is not read.

## 2. Master data (PROPOSED)

All types in `org.kitchensink.erp.manufacturing.api`; no new module edge. The existing `manufacturing_work_center` (V14002) is unchanged.

```java
public record WorkCenterRateRequest(String requestKey, long workCenterId, LocalDate effectiveFrom,
                                    BigDecimal hourlyRate, BigDecimal overheadPercent) {}
public record WorkCenterRate(long id, long entityId, long workCenterId, LocalDate effectiveFrom,
                             String currency, BigDecimal hourlyRate, BigDecimal overheadPercent,
                             Instant recordedAt, String recordedBy) {}

public interface WorkCenterRateService {
    WorkCenterRate createRate(Actor actor, long entityId, WorkCenterRateRequest request);   // ADMIN
    WorkCenterRate rateInForce(Actor actor, long entityId, long workCenterId, LocalDate on); // read
    WorkCenterRatePage searchRates(Actor actor, long entityId, Long workCenterId, int page, int size);
}
```

- `hourlyRate` is non-negative with at most 4 decimals and below 1,000,000. `overheadPercent` is 0 to 1000 inclusive with at most 4 decimals. A zero rate is a legitimate explicit master-data value (a work center with no cost); a **missing** rate is not (section 4). `currency` is not supplied by the caller: it is the entity's functional currency (`legal_entity.currency`: `EUR`, `GBP` or `USD`) read through `PlatformService` and stored on the row.
- Rows are append-only. A correction is a new row with a later `effectiveFrom`; there is no update or delete. `effectiveFrom` is unique per `(entity, work center)`. The rate in force on date `d` is the row with the greatest `effectiveFrom <= d`. A date before the first row has no rate.
- **Migration shape (proposed, next unused Manufacturing number):** `V14006__manufacturing_work_center_rates.sql` with an SPDX header, table `manufacturing_work_center_rate(id, entity_id, work_center_id, effective_from, currency, hourly_rate DECIMAL(19,4), overhead_percent DECIMAL(9,4), request_key, request_fingerprint, recorded_at, recorded_by)`, composite FK `(work_center_id, entity_id)` to `manufacturing_work_center(id, entity_id)`, `UNIQUE (entity_id, work_center_id, effective_from)`, `UNIQUE (entity_id, request_key)` and non-negative checks. It is additive. The number is a proposal: Core confirms the next free number and Flyway location when the leaf is assigned.
- **Idempotency:** key `(entityId, requestKey)`. An exact retry returns the stored row with no new audit. A changed payload under the same key, or a second row for the same `(center, effectiveFrom)` with a different key, throws `IllegalArgumentException`.
- **Authorization and audit:** writes require `ADMIN` and entity access; reads require entity access; a foreign work center is reported as not found. One Platform audit record per new row, in the same transaction.

## 3. Confirmation command and evidence (PROPOSED)

Routing operations are the unit of confirmation. The run's operation list is **frozen at work-order release** from the effective routing revision, so a later routing revision cannot add or remove operations of a started run. (Whether the freeze is a new `manufacturing_work_order_operation` table or copies the routing revision ID onto the order is a Manufacturing detail for the implementing leaf; either way it is immutable and entity-scoped.) A work order with no routing has no operations to confirm. Completion rules for that case remain for #742's split; this contract does not allow a zero-cost completion for it.

```java
public record OperationConfirmationRequest(String requestKey, int operationSequence,
                                           BigDecimal actualMinutes, LocalDate confirmedOn) {}

public record OperationConfirmation(long id, long entityId, long workOrderId, long productionRunId,
        int operationSequence, long workCenterId, BigDecimal actualMinutes, LocalDate confirmedOn,
        String currency, BigDecimal hourlyRateApplied, BigDecimal overheadPercentApplied,
        long laborAllocationId, BigDecimal laborAmount,
        long overheadAllocationId, BigDecimal overheadAmount,
        Instant confirmedAt, String confirmedBy, Optional<OperationReversal> reversal) {}

public interface OperationConfirmationService {
    OperationConfirmation confirmOperation(Actor actor, long entityId, long productionRunId,
                                           OperationConfirmationRequest request);
    OperationConfirmation reverseConfirmation(Actor actor, long entityId, long confirmationId,
                                              String requestKey, String reason);
    OperationConfirmation confirmation(Actor actor, long entityId, long confirmationId);
    List<ProductionCostAllocation> costAllocations(Actor actor, long entityId, long productionRunId);
}

/** The Workflow-consumed read. One row per labor or overhead allocation. */
public record ProductionCostAllocation(long allocationId, long entityId, long productionRunId,
        long workOrderId, long confirmationId, CostKind kind, String currency, BigDecimal amount,
        boolean reversed) {}                                  // CostKind: LABOR, OVERHEAD
```

**Confirmation rules** (all inside one transaction):

1. The run must exist in the entity and its work order must be `IN_PROGRESS`. `confirmedOn` must not be before the run's issue date and not in the future relative to the controlled clock.
2. `operationSequence` must be an operation frozen for that work order, not already actively confirmed for that run.
3. `actualMinutes` is required, at least 0, at most 3 decimals and at most 1,000,000. **Zero is accepted** when explicitly entered; it yields a legitimate `0.00` labor and overhead and still counts as the acceptance event. An absent value is rejected, never defaulted.
4. The rate row in force on `confirmedOn` for the operation's work center must exist, or the command fails with `IllegalArgumentException` and writes nothing. There is no zero or standard fallback.
5. Labor and overhead are computed per section 1, and the applied rate, percentage and currency are **copied onto the confirmation row**. A later rate row never alters a confirmed run.
6. Two allocation rows (`LABOR`, `OVERHEAD`) are created with immutable, entity-unique, positive identifiers. The identifiers are generated by Manufacturing, never supplied by a caller. A confirmation always creates both rows, including `0.00` amounts, so a run never has an operation with only half of its evidence.
7. Confirmed `actualMinutes`, `confirmedOn`, rate and amounts are immutable. There is no edit. The only change path is `reverseConfirmation`.

**Idempotency.** Key `(entityId, requestKey)`. An exact retry (same run, sequence, minutes, date, actor-independent) returns the stored confirmation with no new allocation or audit. The same key with any changed field, or the same `(run, sequence)` confirmed again under a new key while active, throws `IllegalArgumentException`. The retry is by content, not by actor, so a second authorized administrator replaying the exact request gets the original record.

**Reversal.** `reverseConfirmation` marks the confirmation reversed with actor, instant and reason (1–200 characters), and marks both allocations `reversed = true`. It never deletes or edits the original rows, so the original amounts remain readable. A reversed confirmation re-opens that operation: the run must be confirmed again with a **new** request key and new allocation identifiers before completion. A reversal is refused once the work order is `COMPLETED` or the allocations have been consumed by a finished receipt (#742). Reversing after that point is a Finance/Workflow compensation outside this contract. A retry with the same key and reason returns the stored reversal; a changed reason is rejected.

**Completion gate.** Manufacturing's `COMPLETE` transition (owned by #742's Manufacturing leaf) must reject unless every frozen operation has exactly one non-reversed confirmation for the run. A run with an unconfirmed operation is not completable. Completion, output receipt and the good/scrap/WIP split are not specified here.

**Read for Workflow.** `costAllocations` returns the non-reversed and reversed rows for the run, entity-scoped, ordered by `allocationId`. Workflow consumes only rows with `reversed = false` and verifies `entityId`, `productionRunId`, `currency` equal to the entity functional currency, and `amount >= 0`. These ids and amounts are **evidence to re-read**, not caller input, matching the Finance rule that callers do not assert accepted values. Workflow never supplies an amount to Manufacturing.

## 4. Deterministic EUR examples

Entity currency `EUR`. Work center `WC-ASM`. Rate rows: `2026-01-01` hourly `48.0000`, overhead `25.0000`; `2026-07-01` hourly `54.0000`, overhead `30.0000`.

| # | Case | Inputs | Result |
| --- | --- | --- | --- |
| 1 | Ordinary | Run A, op 10, `actualMinutes = 90`, `confirmedOn = 2026-06-30` | rate row 2026-01-01. labor = 90/60 x 48 = **72.00**; overhead = 72.00 x 25% = **18.00** |
| 2 | Rate change | Run B, op 10, `actualMinutes = 90`, `confirmedOn = 2026-07-01` | rate row 2026-07-01. labor = 1.5 x 54 = **81.00**; overhead = 81.00 x 30% = **24.30**. Run A is unchanged at 72.00 / 18.00 and still shows hourlyRateApplied 48.0000 |
| 3 | Rounding | Run C, op 20, `actualMinutes = 7`, `confirmedOn = 2026-06-30` | 7 x 48 / 60 = 5.60 exactly, overhead 1.40. With `actualMinutes = 10.5`: 10.5 x 48 / 60 = 8.40, overhead 2.10. With rate 47.9999 and 7 min: 7 x 47.9999 / 60 = 5.5999883... → labor **5.60**; overhead = 5.60 x 25% = **1.40** (overhead is from the rounded labor) |
| 3b | Half-up | rate 50.0000, 1 minute | 50/60 = 0.8333... → **0.83**. Rate 1.5000, 1 minute: 1.5/60 = 0.025 → **0.03** (`HALF_UP`, tie rounds up) |
| 4 | Zero minutes | Run D, op 30, `actualMinutes = 0` | labor **0.00**, overhead **0.00**; both allocation rows exist; the operation counts as confirmed |
| 5 | Unconfirmed op blocks completion | Run E has ops 10, 20, 30; ops 10 and 30 confirmed | `COMPLETE` is rejected: operation 20 has no active confirmation. Nothing is written |
| 6 | Missing rate | Run F, op on a center whose first rate row is `2026-08-01`, `confirmedOn = 2026-07-15` | rejected, nothing written. No zero fallback |
| 7 | Reversal | Run A op 10 reversed with reason `Wrong minutes entered` | confirmation shows reversal; both allocations `reversed = true`; Workflow no longer sees them. Op 10 must be re-confirmed (e.g. 80 min, new key → labor 64.00, overhead 16.00 at the 48/25 row) before completion, with **new** allocation ids |
| 8 | Retry | Run A op 10 repeated with the same key and fields | same record, same ids, no audit |
| 9 | Conflicting retry | same key, `actualMinutes = 91` | `IllegalArgumentException`, no change |

Total conserved for run A after case 7 re-confirmation: active labor 64.00 + overhead 16.00 = 80.00 EUR; the reversed 72.00 + 18.00 are retained as history and excluded from `costAllocations(...).reversed == false`.

## 5. Relation to the Finance proposal and accounting identities

- Finance rule 2 required "persisted, entity-scoped actual cost allocations accepted by Manufacturing for the identified production run, each with a stable source ID, exact amount and currency." Section 3 supplies that: acceptance is the operation confirmation, the stable ID is `allocationId`, and amount/currency are stored on the row.
- Source identities map **without change** to Finance's candidate table: `LABOR` → `MFG-WIP-LABOR` / `LABOR-ALLOCATION:<allocationId>` / journal reference `WL` + base-36 `allocationId`; `OVERHEAD` → `MFG-WIP-OVERHEAD` / `OVERHEAD-ALLOCATION:<allocationId>` / `WH` + base-36 `allocationId`. A reversed allocation that was already journaled is compensated by Accounting `reverseJournal` (`WX` + base-36 journal id), as in the Finance proposal. This contract never posts. Allocation ids use positive `long`, so the 13-character base-36 maximum in the Finance table is not exceeded.
- Labor and overhead are separate allocations so Accounting can credit different source accounts. Which accounts, and the `WORK_IN_PROGRESS` role, are Accounting/Finance decisions that this contract does **not** make. No account ID or role is claimed.
- Conservation: cost carried into WIP by confirmation is exactly `sum(labor) + sum(overhead)` of non-reversed rows. Allocation to good output, scrap and remaining WIP stays Finance's rule 3/4 and #742.

## 6. Module edges and ownership

- **Manufacturing owns:** the rate and confirmation master data, tables, V14006 (proposed), the confirmation, reversal and read services above, allocation-id generation, the frozen operation list and the completion gate. It reads Platform (entity access, functional currency, audit) and Catalog as today.
- **No new edge.** Manufacturing does not depend on Workflow, Inventory or Accounting. Workflow already depends (or, under #720 section 2, will depend) on Manufacturing and calls `costAllocations`; the Manufacturing→Inventory edge stays **none**.
- **Workflow owns** orchestration of the finished receipt and journal posting (not specified here). **Accounting owns** account roles, journal validation and reversal linkage. **Core owns** next-free migration numbering, Flyway location, Maven/JPMS registration, `docs/module-dependencies.md` and the root application wiring; this contract changes none of them.
- **Permissions:** the repository has only `Actor.Role.ADMIN` and `VIEWER`. "Authorized manufacturing user" therefore means `ADMIN` with entity access for now. A finer Manufacturing-operator role is a Core/Platform decision recorded as an **open item**, not assumed here. `VIEWER` may read.
- **Entity scoping:** every table row carries `entity_id`; every lookup is keyed `(entityId, id)`; a foreign work center, run, confirmation or allocation is reported as not found.
- **Audit and transactions:** each new rate, confirmation and reversal writes one Platform audit record in the caller's transaction (`PROPAGATION_REQUIRED`); replays write none. Concurrent confirmations of one `(run, sequence)` are serialized by a unique constraint and the work-order row lock used by production-run commands, and the loser sees the replay or conflict result.

## 7. Suggested split of the implementation (for Planning)

| Leaf | Scope | Estimate (production / tests) |
| --- | --- | --- |
| A | `V14006`, rate types, `WorkCenterRateService`, audit, idempotency, Javadoc | ~350–450 / ~350 |
| B | Frozen operation list at release, `confirmOperation`, `costAllocations`, rounding, allocation ids | ~450–600 / ~450 |
| C | `reverseConfirmation`, completion gate input, concurrency | ~250–350 / ~300 |

B depends on A. #742 depends on A–C plus the Finance/Accounting role decisions. Planning decides the final split.

## 8. Required future tests

Examples 1–9 as exact assertions; rate change with H2 reload; half-up boundaries; rate absent; zero minutes; concurrent same-key and same-`(run, sequence)` confirmations; foreign entity; viewer denied; rollback leaves no allocation or audit when a later insert fails; reversal then re-confirmation with new ids; reversal refused after completion; a later rate row never changes a confirmed record; no caller-supplied cost parameter exists.

## 9. Review request and open items

After merge, Planning requests exact-blob reviews from **Finance** (consistency with `5553c688` and the `WL`/`WH` identities), **Integration** (Workflow read and orchestration) and **Core** (migration number, registration, roles). Record each ACCEPT/REVISE on #774 and #742.

Open items, not decided here: a Manufacturing-operator role below `ADMIN`; handling of work orders without a routing; compensation after completion; how a reversed allocation already journaled is compensated by Workflow/Accounting.

## 10. Correction after exact-blob review `eb1a5c50` (PROPOSED, append-only)

Finance (#776), Integration (#777) and Core (#778) returned REVISE on blob `eb1a5c50`. Sections 1 to 9 above are left as merged; where this section conflicts with them, **this section supersedes them**, and the superseded points are listed in 10.7. Everything remains **PROPOSED**; nothing is `AVAILABLE`; no code, migration or registration is added; no account role or posting is claimed; #742 stays blocked.

### 10.1 What a confirmation attaches to (supersedes sections 3 and 6 wording on "run")

**Decision: a confirmation attaches to the frozen work-order operation**, not to a component-issue run and not to an output-report run. Reasons: the operation is what the owner decision says a user accepts; component-issue runs are Manufacturing's evidence of consumption and may be several per order or none yet; output reports belong to Workflow and may not exist when work is confirmed. Finance rule 3 (allocation to a specific output report's good/scrap/WIP) is met at **consumption**, not at confirmation (10.2).

Superseding signatures:

```java
public record OperationConfirmationRequest(String requestKey, int operationSequence,
                                           BigDecimal actualMinutes, LocalDate confirmedOn) {}   // unchanged

OperationConfirmation confirmOperation(Actor actor, long entityId, long workOrderId,
                                       OperationConfirmationRequest request);
List<ProductionCostAllocation> costAllocations(Actor actor, long entityId, long workOrderId);

public record ProductionCostAllocation(long allocationId, long entityId, long workOrderId,
        long confirmationId, int operationSequence, CostKind kind, String currency, BigDecimal amount,
        boolean reversed, Optional<String> workflowReference, Optional<Instant> postedAt) {}
```

`OperationConfirmation` drops `productionRunId`. Rules 1 to 7 of section 3 otherwise hold, with "run" read as "work order" (the work order must be `IN_PROGRESS`; `confirmedOn` is not before the order's release date and not in the future for the controlled clock).

**Completion gate (replaces the gate paragraph of section 3).** A work order, however many component-issue runs or output reports it has, may `COMPLETE` only if **all** hold:

1. every frozen operation has exactly one active (non-reversed) confirmation;
2. every active allocation has been consumed through the mark of 10.2 (no confirmed cost is left unallocated);
3. at least one output report has consumed allocations, or the order's total active labor plus overhead is `0.00`.

A partial run with no output yet is allowed to carry confirmations. Its allocations stay **unconsumed** (WIP is not posted by this contract), the order cannot complete, and Workflow cannot post cost without an output report to attach it to. Nothing is lost: unconsumed allocations are simply waiting.

### 10.2 Consumption mark and reversal guard (blocking items 2)

Manufacturing owns an idempotent consumption mark that Workflow calls **inside its single `REQUIRED` transaction**, beside the Inventory receipt and Accounting journal calls:

```java
List<ProductionCostAllocation> markAllocationsPosted(Actor actor, long entityId, long workOrderId,
        List<Long> allocationIds, String workflowReference);     // ADMIN + entity access
```

- `workflowReference` is a 1 to 100 character, non-blank identifier of the Workflow posting (for example the output-report reference). It names the **specific output report**, so Finance rule 3 holds: each allocation is consumed by exactly one report's posting, which Workflow splits into good, scrap and WIP.
- Procedure: take the lock chain in the order of 10.6, then for each id re-validate in the entity: it belongs to that `workOrderId`, is not reversed, and is unmarked or already marked with the **same** reference. Persist the reference, actor and instant; return the authoritative stored amounts. Workflow posts those returned amounts, never amounts it supplied.
- Idempotent exact retry (same ids, same reference): returns the stored rows with no change and no audit. A different reference for an already marked allocation, a reversed, foreign or unknown id, an empty or duplicated id list: `IllegalArgumentException`, nothing marked (atomic).
- Partial consumption is legal: Workflow may consume the confirmed allocations of operations 10 and 20 in report 1 and operation 30 in report 2. Each allocation is consumed at most once, which makes double counting impossible; completion (10.1 item 2) makes leaving any unallocated impossible.
- `reverseConfirmation` **rejects** when either allocation of that confirmation is marked (`IllegalStateException`). Reads (`costAllocations`, `confirmation`) expose the mark through `workflowReference` and `postedAt`. Compensation after posting stays an open item (section 9); this contract defines no un-mark.
- No new module edge: Workflow already depends on Manufacturing (section 6). Manufacturing still never depends on Workflow, Inventory or Accounting.

### 10.3 Uniqueness with retained reversals (items 3)

A plain `UNIQUE (entity_id, work_order_id, operation_sequence)` would forbid re-confirmation after a reversal. Replace it. Chosen mechanism: **an active marker in the key**. Table `manufacturing_operation_confirmation` carries `active_marker TINYINT NULL` with the check `active_marker IS NULL OR active_marker = 1` and:

```
UNIQUE (entity_id, work_order_id, operation_sequence, active_marker)
```

An active confirmation stores `active_marker = 1`; a reversal sets it to `NULL` in the same transaction. H2 has no partial index, but a unique constraint treats NULLs as distinct (the default `NULLS DISTINCT`), so any number of reversed rows coexist with at most one active row. The leaf must include a test that proves this on the project's H2 version, including after an H2 reload; if it fails, the fallback is a separate `manufacturing_operation_confirmation_reversal` table with the confirmation row deleted from the active unique key. Keys: `UNIQUE (entity_id, request_key)` on confirmations; `UNIQUE (entity_id, reversal_request_key)` (nullable) for reversals. Allocation rows live in `manufacturing_operation_cost_allocation(id, entity_id, confirmation_id, kind, currency, amount DECIMAL(19,2), reversed, workflow_reference, posted_at, posted_by)` with `UNIQUE (confirmation_id, kind)`; a re-confirmation creates a **new** confirmation row and therefore new allocation ids.

### 10.4 Operation freeze migration (items 4)

V14003 has no routing link, so the freeze needs a schema addition. It is **in leaf B's scope and estimate**: an additive `V14007__manufacturing_work_order_operations.sql` (proposed number; Core confirms) creating `manufacturing_work_order_operation(id, entity_id, work_order_id, operation_sequence, work_center_id, operation_name, routing_revision_id)` with composite FKs to the work order and work center and `UNIQUE (entity_id, work_order_id, operation_sequence)`. Rows are copied from the effective routing at release and never updated or deleted. Work orders released before this migration have no frozen operations and follow the existing "no routing" open item; no backfill is performed. Leaf B estimate rises to about **550 to 700 production / 500 tests** lines; Planning may split the freeze from the confirmation if that exceeds the 750-line target.

### 10.5 Multi-run example (item 1) and rounding (item 5)

Work order WO-1 for 100 units, operations 10 and 20 at `WC-ASM` (48.0000 hourly, 25% overhead from 2026-01-01). Two component-issue runs (R1, R2) and two output reports (OR-1 good 60, OR-2 good 40) exist.

| Step | Action | Result |
| --- | --- | --- |
| 1 | Confirm op 10, 90 min (`C1`) | labor 72.00 (id 1), overhead 18.00 (id 2) |
| 2 | Confirm op 20, 30 min (`C2`) | labor 24.00 (id 3), overhead 6.00 (id 4) |
| 3 | Try to complete (R1 and R2 exist, no output yet) | rejected: allocations 1 to 4 unconsumed. Nothing written |
| 4 | Workflow posts OR-1: `markAllocationsPosted(WO-1, [1,2], "OR-1")` | amounts 72.00 + 18.00 = 90.00 returned and posted for OR-1 |
| 5 | Workflow posts OR-2: `markAllocationsPosted(WO-1, [3,4], "OR-2")` | 24.00 + 6.00 = 30.00 posted for OR-2 |
| 6 | Retry step 4 | same rows, no change. Mark of `[1,2]` with `"OR-2"` throws, nothing marked |
| 7 | Complete | allowed: both operations confirmed, all four allocations consumed, output exists |

Total cost 120.00 = 90.00 + 30.00 posted once each: not double counted (each id is marked once) and not unallocated (the gate in step 3 held until 4 and 5 happened). Example 5 of section 4 now reads: *a work order with several runs and operations 10, 20, 30, where 10 and 30 are confirmed, is rejected because operation 20 has no active confirmation, whichever runs exist; no run-level completion exists.*

Reversal cases: reversing `C1` before step 4 is accepted (allocations 1 and 2 reversed, `active_marker` cleared, op 10 re-confirmed with new ids 5 and 6). Reversing `C1` after step 4 is rejected because allocation 1 is marked. **Reversing a confirmation whose output is not yet received** (no output report exists) is accepted whenever its allocations are unmarked; that is the normal correction path.

**Rounding, stated exactly (item 5):** `labor = actualMinutes.multiply(hourlyRate).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)`; `overhead = labor.multiply(overheadPercent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)`. Multiply first, then one division with a scale of 2, never a pre-divided intermediate. The boundary tests of example 3b (`50/60 → 0.83`, `1.5/60 → 0.03`) are kept.

### 10.6 Lock order and idempotency summary

Lock order everywhere in this contract: **`legal_entity` row, then the work-order row, never the reverse.** `confirmOperation`, `reverseConfirmation` and `markAllocationsPosted` all lock in that order, so Workflow's transaction (which already locks the entity) cannot deadlock with Manufacturing. Concurrent confirmations of one operation are serialized by the work-order lock and the active-marker constraint; the loser sees the replay or conflict result. Every method keeps the exact-retry versus conflicting-retry rules of section 3.

### 10.7 Superseded points and added tests

Superseded: `confirmOperation` and `costAllocations` keyed by `productionRunId`; the `productionRunId` fields of `OperationConfirmation` and `ProductionCostAllocation`; the section 3 completion gate; the section 3 reversal refusal wording ("consumed by a finished receipt" is now exactly "any allocation is marked"); the unspecified uniqueness in section 6; example 5; the leaf B scope and estimate in section 7.

Added to section 8: mark idempotent retry and different-reference rejection; reversal rejected after mark; reversal accepted before output; re-confirmation after reversal under the active-marker key (and after H2 reload); partial consumption across two reports; completion rejected with unconsumed allocations; lock-order test with a concurrent Workflow-style mark and reversal; freeze migration copies routing at release and later routing revisions do not change it.

After merge, Planning publishes new exact-blob reviews for Finance, Integration and Core.

## 11. Second correction after exact-blob review `216ecb45` (PROPOSED, append-only)

Finance (#787), Integration (#788) and Core (#789) returned REVISE on blob `216ecb45` with one blocking finding and two non-blocking notes. Sections 1 to 10 stay as merged; this section supersedes them where stated. Everything remains **PROPOSED**; no code, migration, registration, account role or posting is added; nothing is `AVAILABLE`; #742 stays blocked.

### 11.1 Completion gate item 3 (blocking), restated

Section 10.1 item 3 ("at least one output report has consumed allocations, **or** total active labor plus overhead is `0.00`") is **replaced** by:

> 3. the work order has **at least one frozen operation**, and at least one output report has consumed allocations through the mark of 10.2.

The `0.00` branch is **deleted**. Consequences:

- **A work order with no frozen operations cannot complete under this contract.** Items 1 and 2 are vacuously true for it, but item 3 fails, so `COMPLETE` is rejected with nothing written. This retains the section 3 sentence ("this contract does not allow a zero-cost completion for it"); how a no-routing order completes is decided by #742 and is not decided here. The same applies to orders released before the freeze migration (10.4).
- **An output report is always required.** An order whose operations are all confirmed with `actualMinutes = 0` still creates both allocation rows at `0.00` (section 3 rule 6). Workflow consumes those rows through `markAllocationsPosted` like any others (a `0.00` amount is posted or skipped by Workflow and Accounting, which this contract does not specify), and that consumption satisfies item 3. Zero cost therefore no longer bypasses the output report.

### 11.2 Lock ownership and ordering (non-blocking, folded in)

- The `legal_entity` lock belongs to the **caller**. When Workflow calls `confirmOperation`, `reverseConfirmation` or `markAllocationsPosted` it already holds `legal_entity`. Manufacturing has no `legal_entity` access and **never takes a `legal_entity` lock itself**, in particular never after the work-order row. Standalone callers outside Workflow lock only the work-order row, as `JdbcWorkOrderProductionService` does today. This replaces the wording of 10.6 where it could be read as Manufacturing acquiring the entity lock.
- `markAllocationsPosted` normalizes `allocationIds` to ascending order (a sorted, distinct set; a duplicate id is rejected per 10.2) and validates and marks them in that order **inside** the work-order lock, so the atomic reject names the same first offending id on every run.

### 11.3 Superseded points and added tests

Superseded: section 10.1 gate item 3 (above) and the 10.6 sentence on who takes the entity lock. Retained: the section 3 no-routing sentence.

Added to section 8: no-routing work order, no output report, `COMPLETE` rejected with nothing written; a work order with no frozen operations and an output report is still rejected; all operations confirmed with zero minutes and no output report is rejected, and passes once the zero allocations are consumed; the lock-order test covers both a Workflow caller (entity lock then work order) and a standalone caller (work order only), and shows Manufacturing never acquires `legal_entity`; a `markAllocationsPosted` call with unsorted ids behaves identically to the sorted call and reports the lowest offending id.

After merge, Planning publishes new exact-blob reviews for Finance, Integration and Core.
