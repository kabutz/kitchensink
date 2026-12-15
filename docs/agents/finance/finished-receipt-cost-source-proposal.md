<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Finished receipt, scrap and WIP cost sources — Finance proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-018 / issue #361
- **Related work:** Manufacturing #336 / #154; cost depends on bounded production-source work in KS-REC-017 / KS-REC-019
- **Status:** PROPOSED — no production cost/WIP posting contract is available.
- **Integrated baseline:** `2bd7c5abe7b98c11091b98fe0edf8bdd6cea27fa` (work-package audit: `a2e13184e51acdba656fe682c559585e868d0d1e`)

## Decision scope and current evidence

This Finance proposal identifies candidate cost sources and balanced WIP
postings for review by Manufacturing, Logistics/Inventory and Integration.
It adds no application code, account roles, migration or journal
implementation, and does not change `docs/financial-postings.md`.

| Integrated contract | Evidence available | Boundary |
| --- | --- | --- |
| `org.kitchensink.erp.inventory.api.InventoryService.issue` / `movement` | A posted entity-owned `InventoryMovement` has a stable movement ID, source type/reference, date and immutable lines; each line snapshots base quantity, unit cost and FIFO `extendedCost`. The movement API documents costs in the entity's functional currency and no journal effect. | This is the current immutable per-event material consumption cost source. The `InventoryMovement` DTO has no currency field; Workflow can validate against the entity's currency via the existing `PlatformService.legalEntity(Actor, long)` query. Inventory does not say which work order consumed it, and the public `issue` Javadoc does not yet state the implementation's identical-retry/changed-payload rule. `sourceType=ISSUE` and a caller reference alone are not verified work-order evidence. |
| `org.kitchensink.erp.manufacturing.api.WorkOrderService` | Creates, reads, searches and cancels work-order drafts; `WorkOrderMaterial` is an immutable planned BOM snapshot. Current persisted states are `DRAFT` and `CANCELLED`. | No actual production run, component issue, finished receipt, scrap disposition, cost allocation or work-order-to-movement link exists. |
| `ProductionCostCalculator.calculate(ProductionCostRequest)` | Pure standard-versus-actual preview; `ProductionCostInput.actualCost` is caller supplied. | It has no entity, persisted source IDs or accepted production event, and explicitly performs no inventory mutation, WIP posting or journal. It cannot provide actual posting evidence. |
| Quality sampling | `SAMPLE_ACCEPTABLE` is a sample finding, not a physical-stock release. | A good-output quantity and scrap disposition must be accepted in a future persisted production event; a sample result alone is not that event. |
| `InventoryService.createReceipt` / `postReceipt` | Receives a caller-supplied unit-cost snapshot, then creates physical FIFO layers and a movement atomically. | It writes no Accounting journal and does not prove that the input cost came from WIP. A submitted receipt cost is not independent evidence of finished-goods valuation. |

The accepted #336 boundary also records that actual production, issue/receipt
linkage and genealogy are absent. Its proposed `WorkOrderProductionService`
is not an available API. The unmerged #373 branch and any other pending work
are not prerequisites or evidence for this proposal. Until producer-owned
source data is integrated, there is no eligible actual labor/overhead amount
and no complete cost basis for a finished receipt. Do not substitute zero,
standard/BOM cost, scheduled minutes, current valuation or a
`ProductionCostReport` preview.

## Proposed Finance source and allocation rules

1. **Material issued to a work order:** use the exact
   `InventoryMovementLine.extendedCost` returned by a successful FIFO
   `InventoryService.issue`, resolved again by `(entityId, movementId,
   lineNumber)`. Preserve its base-unit quantity, unit cost, SKU/batch
   snapshots and functional-currency amount; never revalue it from current
   FIFO balances or the BOM standard. Manufacturing must persist the
   relationship from its work-order/production-run ID to the returned
   movement and lines. Reject an unlinked, foreign-entity, non-issue or
   changed source.
2. **Labor and overhead:** use only persisted, entity-scoped actual cost
   allocations accepted by Manufacturing for the identified production run,
   each with a stable source ID, exact amount and currency. Manufacturing
   must define how actual time/rates support labor and how an accepted source
   supports overhead. Neither `OperationAllocation.requiredMinutes` nor
   caller-supplied `ProductionCostInput.actualCost` is such evidence. These
   source APIs and acceptance rules do not exist; without them, do not post a
   labor/overhead amount or finish the run financially.
3. **Good output, scrap and remaining WIP:** consume a persisted accepted
   production event with a stable run ID, entity, work-order ID, base-unit
   good/scrap quantities and explicit source-cost allocations to good output,
   scrap loss and unreported WIP. Rework remains WIP until an accepted
   disposition. Do not infer the cost split from quantities alone. Enforce
   `good + scrap + unreported = planned output` for the event's stated
   quantity basis and reconcile each input source's allocated quantity and
   amount to its original movement/cost evidence.
4. **Cents and conservation:** retain Inventory's exact extended costs and
   accepted labor/overhead money values in the entity functional currency.
   Movement quantities and unit costs support six decimal places; extended
   line values are rounded to cents. Persist each split amount in cents and
   conserve the original source amount exactly. For a partially consumed
   movement line, propose cumulative allocation:
   `A(q) = HALF_UP(extendedCost × q ÷ sourceLineQuantity, 2)` and
   `allocationCost = A(cumulativeQuantityAfter) - A(cumulativeQuantityBefore)`.
   This matches the integrated Inventory return calculation; Manufacturing
   and Logistics must accept its use for production allocations and define a
   stable allocation order. Do not re-round a posted source or let Workflow
   invent the split.

At every run checkpoint, require the exact balance
`WIP closing = opening WIP + eligible material issues + accepted labor + accepted overhead - finished-good cost - accepted scrap cost - accepted restockable material returns`.
Only a linked Inventory return against the original issue line may reduce WIP;
an unlinked adjustment is not a return source. The source run must state the
good, scrap and remaining-WIP cost amounts so this equation reconciles exactly;
an unexplained difference rejects posting. Do not capitalize unreported costs
into good output; keep them in WIP. A rejected or incomplete cost/evidence set
is a failed posting, not a zero-value receipt.

For an unused, restockable component, the future producer may call
`InventoryService.receiveReturn` against the exact issue `movementId` and
`lineNumber`; reconcile its returned movement and original-issue link, then
credit WIP for the exact returned source cost. A non-restockable return is a
physical scrap disposition whose Inventory return movement has zero returned
stock value; that zero does **not** make the material's production cost zero.
An accepted scrap allocation must instead release the original source cost
from WIP to the approved scrap-expense role. The current return API still
needs the Manufacturing-owned work-order link and same-transaction Accounting
orchestration before either path can post.

## Worked partial-production and scrap example

The IDs below are **illustrative future fixture values**, not records that
exist in the current database. The labor and overhead sources are hypothetical
examples of the missing accepted APIs, not claims that current Manufacturing
accepts or persists them.

| Source | Entity-scoped identity and accepted snapshot | Amount |
| --- | --- | ---: |
| Work order | `entityId=7`, `workOrderId=420`, `WO-42`; planned output `5 EA`; currency EUR. | — |
| Material issue | `InventoryMovement.id=7101`, `sourceType=ISSUE`, `sourceReference=MFG-420-I01`, line `1`, component `COMP-1`, quantity `5 EA`, FIFO `unitCost=EUR 10.00`, `extendedCost=EUR 50.00`. | EUR 50.00 |
| Production run | Candidate accepted `productionRunId=8101`, linked to work order 420; output `3 EA good`, `1 EA scrap`, `1 EA unreported`. The run allocates `4 EA / EUR 40.00` from movement 7101 line 1 to this report; `1 EA / EUR 10.00` remains WIP. | EUR 40.00 material allocated |
| Labor source | Hypothetical accepted `laborAllocationId=9101`, linked to production run 8101, with source evidence and amount. | EUR 24.00 |
| Overhead source | Hypothetical accepted `overheadAllocationId=9201`, linked to production run 8101, with source evidence and amount. | EUR 8.00 |

For this fixture the accepted run explicitly assigns EUR 72.00 of report cost
to the four reported units: EUR 40.00 material + EUR 24.00 labor + EUR 8.00
overhead. It explicitly allocates EUR 54.00 to the three good units and EUR
18.00 to the one scrapped unit (EUR 18.00 per reported unit in this example).
The remaining EUR 10.00 of the original material issue stays in WIP for the
unreported planned unit. This equal per-unit split is fixture data, not a
general rule inferred by Workflow.

| Event | Debit | Credit | WIP after event |
| --- | ---: | ---: | ---: |
| FIFO material issue 7101 | `WORK_IN_PROGRESS` EUR 50.00 | `INVENTORY` EUR 50.00 | EUR 50.00 |
| Accepted labor allocation 9101 | `WORK_IN_PROGRESS` EUR 24.00 | Source-approved labor cost account EUR 24.00 | EUR 74.00 |
| Accepted overhead allocation 9201 | `WORK_IN_PROGRESS` EUR 8.00 | Source-approved overhead cost account EUR 8.00 | EUR 82.00 |
| Production run 8101: three good, one scrap | `INVENTORY` EUR 54.00; proposed scrap expense EUR 18.00 | `WORK_IN_PROGRESS` EUR 72.00 | EUR 10.00 |

The completion journal balances at EUR 72.00 on each side; the preceding
source journals also balance. Physical Inventory receives `3 EA` at
`EUR 18.00` each (extended cost EUR 54.00) and returns its movement ID; it
does not write another journal. The final WIP EUR 10.00 is exactly the
unreported material unit. If any source ID, accepted amount, output quantity
or split is missing, the example cannot be posted.

## Proposed producer contract supplement

As a Finance requirement on the **proposed, unavailable**
`org.kitchensink.erp.manufacturing.api.WorkOrderProductionService` from #336,
the candidate command is
`recordProductionRun(Actor, long entityId, long workOrderId, ProductionRunRequest) -> ProductionRun`.
It requires an administrator for writes and same-entity authorization for
reads; propose `productionRun(Actor, long entityId, long productionRunId) ->
ProductionRun` as the immutable committed-snapshot query.
Manufacturing creates the run ID and obtains Inventory movement IDs by calling
the public Inventory APIs; callers do not assert movement IDs, cost, or
accepted labor/overhead values as proof. A persisted `ProductionRun` snapshot
and entity-scoped read must preserve:

- the request key, work-order ID, production-run ID, accepted output event
  date, planned/good/scrap/unreported quantities and their Catalog base units;
- each returned Inventory issue/return movement ID and line number, SKU,
  batch, exact quantity and `extendedCost`, plus the exact source cost
  allocated to good output, scrap, and remaining WIP;
- each accepted labor/overhead evidence ID, owner, currency, exact amount and
  production-run allocation; and
- the finished receipt movement ID/lines and costs, persisted only after the
  receipt succeeds in the same transaction.

Manufacturing must reject conflicting request-key retries and source values
that are missing, foreign, unaccepted, over-allocated or inconsistent. The
read contract returns immutable committed snapshots, not a recalculated
`ProductionCostReport`. Exact method signatures, status/history fields,
source-event schemas and the mechanism that marks a run accepted remain
subject to Manufacturing, Logistics and Integration review; nothing here
marks that candidate API `AVAILABLE`.

## Accounting and Workflow boundary

Current `AccountRole` includes `INVENTORY`, `COGS` and generic `EXPENSE`, but
no WIP or production-scrap role. Candidate roles are `WORK_IN_PROGRESS`
(`ASSET`) and `PRODUCTION_SCRAP_EXPENSE` (`EXPENSE`); Accounting/Finance must
decide whether raw/finished goods share `INVENTORY` and which source accounts
credit accepted labor/overhead. No account IDs or roles are approved here.
Any role addition belongs to Accounting with an append-only migration; this
issue creates none.

Candidate Accounting source identities use the exact entity-scoped producer
IDs, not a work-order display string:

| Effect | Candidate `sourceType` | Candidate `sourceReference` |
| --- | --- | --- |
| WIP material addition | `MANUFACTURING-WIP-MATERIAL` | `MOVEMENT:<movementId>` (journal details retain each `lineNumber`) |
| Accepted labor addition | `MANUFACTURING-WIP-LABOR` | `LABOR-ALLOCATION:<allocationId>` |
| Accepted overhead addition | `MANUFACTURING-WIP-OVERHEAD` | `OVERHEAD-ALLOCATION:<allocationId>` |
| Restockable material return | `MANUFACTURING-WIP-MATERIAL-RETURN` | `RETURN-MOVEMENT:<movementId>` |
| Good receipt and scrap release | `MANUFACTURING-WIP-OUTPUT` | `PRODUCTION-RUN:<productionRunId>` |

Use `org.kitchensink.erp.accounting.api.AccountingService.postBalanced(Actor,
long entityId, String reference, String sourceType, String sourceReference,
LocalDate date, String description, List<JournalLineRequest> lines)` as the
sole journal writer. Accounting keys a balanced posting by `(entityId,
sourceType, sourceReference)`; an identical retry must return the original
journal and a changed payload must reject. One material-issue journal uses the movement ID
as its source key and includes all lines of that atomic movement; the
Manufacturing allocation identity remains `(entityId, movementId,
lineNumber)`. Inventory's generated movement ID and line number are the
authoritative material evidence; its caller reference alone must not be
treated as proof of a work-order link. Manufacturing owns the
persisted source-to-run and output-cost allocations. Accounting alone writes
journals through its public posting API; Inventory commands remain physical
stock operations and no second journal writer is introduced.

The final cross-module operation must run the related Inventory issue/receipt,
Manufacturing run and allocation writes, Accounting posting, source-state
update and Platform audit in one transaction. A failure at any step rolls
back all coupled effects. Use the actual Inventory issue date and accepted
production event date, require both Accounting and Platform periods to be
open in that transaction by invoking
`PlatformService.requireOpenFiscalPeriodForPosting(Actor, long, LocalDate)`;
`AccountingService.postBalanced` also checks the accounting close. Reject
closed periods without date substitution or backdating. The phrase “WorkOrderProductionService owns the outer
production transaction” in the proposed #336 contract must be reconciled with
specs 00/23 assigning cross-module orchestration to Workflow. Finance proposes
Workflow as the owner of the financial/stock transaction and Manufacturing as
the owner of production data; Manufacturing commands must join that
transaction. Integration and Manufacturing must accept this boundary before
any producer contract is marked available.

Posted effects are immutable. Inventory has no generic finished-receipt
reversal; do not substitute `adjust` or rewrite cost layers. Corrections
require owner-approved compensating physical movements and linked Accounting
reversals in an open period, preserving the original source IDs and journal.
The exact receipt/scrap compensation and return-to-WIP rules remain an
Operations/Logistics decision.

## Review record

| Owner | Decision |
| --- | --- |
| Finance | Proposed cost provenance, WIP equation, source-key boundaries and balanced example; not yet accepted across owners. |
| Manufacturing | **REVIEW REQUESTED.** Confirm production-run ownership, actual labor/overhead evidence, output/scrap acceptance, cost allocation and remaining-WIP semantics. |
| Logistics / Inventory | **REVIEW REQUESTED.** Confirm FIFO movement/line identity, partial-line cents allocation, functional-currency snapshot and physical receipt-cost agreement. |
| Integration / Workflow | **REVIEW REQUESTED.** Reconcile transaction ownership with #336, and confirm stable retries, rollback, period guard and one journal per source event. |

Until these owners accept this exact revision and the producer/Accounting APIs
are separately implemented and integrated, all proposed roles, identities,
examples and posting behavior remain **PROPOSED**. #154 remains blocked on
the actual issue/receipt, cost and genealogy producer contracts; #336's
proposal and the preview calculator are not substitutes. No application tests
or posting implementation are claimed by this decision record.

## Future implementation verification

The eventual producer/Workflow tests should prove that:

- Multiple partial allocations from one Inventory movement line use the
  accepted cumulative-cent rule and never exceed its quantity or value;
  exact retries return one journal, while changed payloads reject.
- Accepted good, scrap and rework dispositions reconcile source quantities
  and costs to finished Inventory value plus scrap expense plus remaining WIP;
  a sample-only Quality result or caller-supplied cost preview cannot post.
- Cross-entity IDs, missing issue-to-work-order links, unsupported or
  mismatched currency, absent labor/overhead evidence and closed periods
  reject without stock, journal, WIP or audit effects.
- A finished Inventory receipt's unit/extended cost equals its Accounting
  inventory debit, and injected failure between physical and ledger effects
  rolls the complete transaction back.

These are proposed regression expectations, not tests run or behavior
available at the audited baseline.