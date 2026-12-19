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
