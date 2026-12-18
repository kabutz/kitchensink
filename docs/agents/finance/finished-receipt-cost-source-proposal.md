<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Finished receipt, scrap and WIP cost sources — Finance proposal

AI-generated educational example. Not production software.

- **Work package:** KS-REC-018 / issue #361
- **Correction:** issue #490, a follow-up to merged PR #425; this is a new revision, not a rewrite of the merged commit.
- **Related work:** Manufacturing #336 / #154; cost depends on bounded production-source work in KS-REC-017 / KS-REC-019
- **Status:** PROPOSED — no production cost/WIP posting contract is available.
- **Original integrated baseline:** `2bd7c5abe7b98c11091b98fe0edf8bdd6cea27fa` (work-package audit: `a2e13184e51acdba656fe682c559585e868d0d1e`)
- **Current integrated source checked for this correction:** `79da33b94326902f81ed86ed0e7817e370f85fd3`

## Decision scope and current evidence

This Finance proposal identifies candidate cost sources and balanced WIP
postings for review by Manufacturing, Logistics/Inventory and Integration.
It adds no application code, account roles, migration or journal
implementation, and does not change `docs/financial-postings.md`.

| Integrated contract | Evidence available | Boundary |
| --- | --- | --- |
| `org.kitchensink.erp.inventory.api.InventoryService.issue` / `movement` | A posted entity-owned `InventoryMovement` has a stable movement ID, source type/reference, date and immutable lines; each line snapshots base quantity, unit cost and FIFO `extendedCost`. The movement API documents costs in the entity's functional currency and no journal effect. | This is the current immutable per-event material consumption cost source. The `InventoryMovement` DTO has no currency field; Workflow can validate against the entity's currency via the existing `PlatformService.legalEntity(Actor, long)` query. Inventory does not say which work order consumed it, and the public `issue` Javadoc does not yet state the implementation's identical-retry/changed-payload rule. `sourceType=ISSUE` and a caller reference alone are not verified work-order evidence. |
| `InventoryService.openTraceSnapshot` / snapshot-token `traceBatch` (integrated #373) | `InventoryTraceSnapshot` binds an entity, recorded-time cutoff and movement high-water mark. Each immutable `InventoryTraceEntry` carries the exact movement line, cost, functional currency, business date, return disposition and original issue-line link; `InventoryTracePage` exposes exact total and completeness. | This is bounded physical movement/genealogy evidence only. It does not identify a work order/production run, prove accepted labor/overhead, or supply an accepted production-cost allocation. It is not production-cost authority. |
| `org.kitchensink.erp.manufacturing.api.WorkOrderService` | Creates, reads, searches and cancels work-order drafts; `WorkOrderMaterial` is an immutable planned BOM snapshot. Current persisted states are `DRAFT` and `CANCELLED`. | No Manufacturing-owned production run, work-order-linked component issue or finished receipt, accepted scrap disposition, cost allocation or work-order-to-movement link exists. |
| `ProductionCostCalculator.calculate(ProductionCostRequest)` | Pure standard-versus-actual preview; `ProductionCostInput.actualCost` is caller supplied. | It has no entity, persisted source IDs or accepted production event, and explicitly performs no inventory mutation, WIP posting or journal. It cannot provide actual posting evidence. |
| Quality sampling | `SAMPLE_ACCEPTABLE` is a sample finding, not a physical-stock release. | A good-output quantity and scrap disposition must be accepted in a future persisted production event; a sample result alone is not that event. |
| `InventoryService.createReceipt` / `postReceipt` | Receives a caller-supplied unit-cost snapshot, then creates physical FIFO layers and a movement atomically. | It writes no Accounting journal and does not prove that the input cost came from WIP. A submitted receipt cost is not independent evidence of finished-goods valuation. |

The accepted #336 boundary also records that actual production and
work-order/production-run linkage to physical issue/receipt genealogy are
absent. Its proposed `WorkOrderProductionService` is not an available API.
At the original audit baseline above, #373 had not
yet been integrated; current master now includes its bounded trace snapshot
and exact-identity movement query. That query does not add a work-order or
production-run link, accepted labor/overhead evidence, or an approved cost
allocation. Until producer-owned source data is integrated, there is no
eligible actual labor/overhead amount and no complete cost basis for a
finished receipt. Do not substitute zero, standard/BOM cost, scheduled
minutes, current valuation or a `ProductionCostReport` preview.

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
   conserve the original source amount exactly. Within one exclusive source
   line disposition mode, use cumulative allocation:
   `A(q) = HALF_UP(extendedCost × q ÷ sourceLineQuantity, 2)` and
   `allocationCost = A(cumulativeQuantityAfter) - A(cumulativeQuantityBefore)`.
   This is the proposed Manufacturing allocation formula and matches
   Inventory's existing return-only cumulative formula when returns are the
   only disposition. The two existing counters are independent: production
   allocation does not reduce Inventory's `returnedBefore`, and an Inventory
   return does not reduce Manufacturing's cumulative allocation. They must
   not both consume the same source line.
5. **Scoped mixed-lifecycle restriction:** this revision proposes a
   fail-closed alternative to a shared cross-type cent stream: a WIP-linked
   source line is exclusively `PRODUCTION` or `RETURN`, subject to explicit
   owner acceptance. Workflow owns a persisted first-disposition mode guard
   keyed by `(entityId, movementId, lineNumber)`. The first committed
   production allocation or WIP-linked return claims that mode in the same
   transaction as its child writes. Both operations acquire the same source-
   line lock before mutation; acquire multiple line locks in ascending
   identity order. After a mode is set, allow additional partial events of
   that mode under its existing cumulative formula, but reject the opposite
   mode before stock, WIP, journal or audit effects, even if quantity remains.
   `RETURN` includes both restockable and non-restockable returns. Every
   WIP-linked return must pass through Workflow to enforce this guard;
   standalone Inventory returns against lines with no WIP link retain the
   existing Inventory behavior. Manufacturing still owns production-run and
   allocation snapshots, Inventory owns physical returns and cost layers,
   Workflow owns the cross-module guard/transaction, and Accounting alone
   writes journals. The guard and child effects commit or roll back together.
   No owner has accepted this restriction or made its guard an available API.
   Relaxing the restriction requires a separately reviewed shared cent stream;
   do not combine independent counters, re-round a posted source or let
   Workflow invent a split.

At every run checkpoint, require the exact balance
`WIP closing = opening WIP + eligible material issues + accepted labor + accepted overhead - finished-good cost - accepted scrap cost - accepted restockable material returns`.
Only a linked Inventory return against the original issue line may reduce WIP;
an unlinked adjustment is not a return source. The source run must state the
good, scrap and remaining-WIP cost amounts so this equation reconciles exactly;
an unexplained difference rejects posting. Do not capitalize unreported costs
into good output; keep them in WIP. A rejected or incomplete cost/evidence set
is a failed posting, not a zero-value receipt.

For each issued source line, reconcile its original `extendedCost` exactly to
production-allocated cents, restockable-return value, accepted scrap
disposition cost and any residual source/WIP cents. The mode guard makes the
production and return terms mutually exclusive; the selected mode's
cumulative formula and the accepted production-run output/scrap split must
account for every cent.

For an unused, restockable component, the future Workflow command may call
`InventoryService.receiveReturn` against the exact issue `movementId` and
`lineNumber` only after claiming `RETURN` mode; reconcile its returned movement
and original-issue link, then credit WIP for the exact returned source cost.
A non-restockable return is also in `RETURN` mode and remains a physical scrap
disposition whose Inventory return movement has zero returned stock value;
that zero does **not** make the material's production cost zero. Inventory's
return-only cumulative quantity includes earlier returns whether restockable
or not. The source-cost increment for a non-restockable return is released
from WIP to the approved scrap-expense role, not added to returned Inventory
value. A line already claimed by `PRODUCTION` mode cannot be returned, and a
line claimed by `RETURN` mode cannot be allocated to a production run. The
current return API still needs the Manufacturing-owned work-order link and
same-transaction Workflow/Accounting orchestration before either WIP-linked
path can post.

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

## Mixed source-line boundary example 019

An issued WIP-linked movement line contains `2 EA` with `extendedCost=EUR
0.01`. `A(1)=EUR 0.01` under HALF_UP rounding. If a one-unit production
allocation commits first, it claims `PRODUCTION`, receives EUR 0.01 and leaves
`1 EA / EUR 0.00` unallocated in WIP; a restockable return of the remaining
unit rejects before creating an Inventory movement. If a one-unit restockable
return commits first, it claims `RETURN` and receives EUR 0.01 under
Inventory's return-only formula; the remaining `1 EA / EUR 0.00` stays in WIP,
and a production allocation rejects. Thus either serialized order assigns
exactly the original EUR 0.01, never EUR 0.02. This proposed restriction
forbids mixed use; relaxing it would require a separately reviewed shared
cross-type cent stream and integrated producer contracts.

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
- each WIP-linked issue line's Workflow-owned first-disposition mode and
  source-line key; the Workflow guard, not a second Manufacturing counter,
  serializes that mode against WIP-linked Inventory returns;
- each returned Inventory issue/return movement ID and line number, SKU,
  batch, exact quantity and `extendedCost`, plus the exact source cost
  allocated to good output, scrap, and remaining WIP; partial production
  allocations also retain their committed sequence and cumulative quantity
  before/after;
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

| Effect | Candidate `sourceType` (≤20) | Candidate `sourceReference` (≤80) | Deterministic journal `reference` (≤20) |
| --- | --- | --- | --- |
| WIP material addition | `MFG-WIP-MATERIAL` | `MOVEMENT:<movementId>` | `WM` + uppercase base-36 `movementId` |
| Accepted labor addition | `MFG-WIP-LABOR` | `LABOR-ALLOCATION:<allocationId>` | `WL` + uppercase base-36 `allocationId` |
| Accepted overhead addition | `MFG-WIP-OVERHEAD` | `OVERHEAD-ALLOCATION:<allocationId>` | `WH` + uppercase base-36 `allocationId` |
| Restockable material return | `MFG-WIP-MAT-RETURN` | `RETURN-MOVEMENT:<movementId>` | `WR` + uppercase base-36 `movementId` |
| Good receipt and scrap release | `MFG-WIP-OUTPUT` | `PRODUCTION-RUN:<productionRunId>` | `WP` + uppercase base-36 `productionRunId` |

Accounting validates `sourceType` and journal `reference` with
`[A-Z0-9][A-Z0-9_-]{0,19}`; it separately limits `sourceReference` to 80
characters. The five proposed types above are 13–18 characters; `MFG` denotes
Manufacturing. The longest listed `sourceReference` at `Long.MAX_VALUE` is
`OVERHEAD-ALLOCATION:9223372036854775807` (39 characters), so source identity
is not truncated to fit the distinct journal-reference limit. References use
reserved two-character WIP prefixes for positive generated IDs and
`Long.toString(id, 36).toUpperCase(Locale.ROOT)`;
for `Long.MAX_VALUE` (`9223372036854775807`), base 36 is
`1Y2P0IJ32E8E7` (13 characters). Thus `WM1Y2P0IJ32E8E7` and reversal
`WX1Y2P0IJ32E8E7` are each 15 characters. A movement line number, including
`Integer.MAX_VALUE` (`2147483647`), remains a separate typed link field; it is
not packed into or truncated from the event-level source or journal
`reference`. `WX` + uppercase base-36 original `journalId` is the proposed
deterministic `AccountingService.reverseJournal` reference; Accounting
continues to own the reversal source type and linkage. A conflicting
same-entity journal reference fails closed; it must never be truncated,
reused for another event or varied on retry.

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

`JournalLineRequest` contains account, debit/credit, cost-center and memo
fields, not an Inventory movement ID or line number. Therefore Workflow owns a
durable immutable source/result linkage written in the same transaction as
the journals: for every movement source line it records the entity, event
`sourceType`/`sourceReference`, movement ID and line number, exact allocated
quantity/amount and currency, and the resulting Accounting journal ID and
actual journal line number(s). The link also associates each finished-receipt
movement line with its WIP output/scrap journal lines. Manufacturing remains
the owner of the production-run source/allocation snapshot; Accounting
remains the journal authority. Do not rely on memo text or implied request
line ordering as movement provenance, and do not add a movement field to
Accounting's public DTO as part of this proposal. Workflow can read the
persisted `JournalEntry` through `AccountingService.journal(...)` in the same
transaction and link its actual `JournalLine.lineNumber` values.

For every WIP-linked source line, that Workflow transaction also owns the
`PRODUCTION`/`RETURN` mode guard described above. All production allocations
and WIP-linked returns must pass through the same guard before invoking their
owner's public command; a direct Inventory return cannot bypass it.

Posted effects are immutable. Inventory has no generic finished-receipt
reversal; do not substitute `adjust` or rewrite cost layers. Corrections
require owner-approved compensating physical movements and linked Accounting
reversals in an open period, preserving the original source IDs and journal.
The exact receipt/scrap compensation and return-to-WIP rules remain an
Operations/Logistics decision.

## Review record

| Owner | Decision |
| --- | --- |
| Finance | **REVIEW REQUESTED on this exact revision.** The previous Finance decision on PR #498 head `0c1592b5c7a2c928881870fcf3bf1ba732096db5` does not accept the new mixed-lifecycle restriction. |
| Manufacturing | **REVIEW REQUESTED on this exact revision (#459).** Confirm production-run ownership, actual labor/overhead evidence, output/scrap acceptance, and the proposed `PRODUCTION`-only mode and remaining-WIP semantics. |
| Logistics / Inventory | **REVIEW REQUESTED on this exact revision (#460, #515).** Confirm the `RETURN`-only mode, preservation of return-only cumulative cents, and rejection of WIP-linked returns after production mode is claimed. |
| Integration / Workflow | **REVIEW REQUESTED on this exact revision (#461, #512).** Confirm the shared first-disposition guard, routing of WIP-linked returns through Workflow, transaction ownership, retries, rollback and lock ordering. |

The prior owner reviews on PR #425 head
`9c17e99214adcf9abd51002dc65b639fc09d45bf` and PR #498 head
`0c1592b5c7a2c928881870fcf3bf1ba732096db5` apply only to those revisions;
this correction requires explicit accept/revise decisions against its exact
PR head. Until those owners accept the corrected revision and the
producer/Accounting APIs are separately implemented and integrated, all
proposed roles, identities, examples and posting behavior remain
**PROPOSED**. #154 and #377 remain blocked on the actual issue/receipt, cost
and genealogy producer contracts; #336's proposal, the #373 trace snapshot
and the preview calculator are not substitutes. No application tests or
posting implementation are claimed by this decision record.

## Future implementation verification

The eventual producer/Workflow tests should prove that:

- Multiple partial allocations from one Inventory movement line use the
  accepted cumulative-cent rule and never exceed its quantity or value;
  same-mode concurrent events serialize and persist their committed order.
  Maximum positive IDs produce bounded journal and reversal references, and
  event `sourceReference` values remain within 80 characters.
- For a `2 EA / EUR 0.01` WIP-linked source line, verify both first-use orders:
  a production allocation claims `PRODUCTION` and a later restockable return
  rejects, or a return claims `RETURN` and a later production allocation
  rejects. Concurrent opposite-mode attempts yield exactly one committed mode;
  the source never assigns more than EUR 0.01. Exact same-mode retries return
  the saved result without advancing quantity/cents or duplicating stock,
  WIP, journal or audit effects; changed payloads reject. An injected failure
  after claiming a mode rolls back that claim and every child effect, allowing
  a later valid first use to select a mode.
- In `RETURN` mode, verify that non-restockable return quantities advance the
  existing return-only cumulative sequence while their Inventory movement
  value remains zero; the corresponding source cost is included once in the
  accepted scrap disposition. Restockable return value plus accepted scrap
  cost plus residual WIP equals the original source-line value.
- Every Inventory movement line is connected to its actual Accounting
  journal line number(s) by the Workflow-owned result linkage; reconcile the
  stored amounts to both movement cost and journal totals without relying on
  memo text.
- Accepted good, scrap and rework dispositions reconcile source quantities
  and costs to finished Inventory value plus scrap expense plus remaining WIP;
  a sample-only Quality result or caller-supplied cost preview cannot post.
- Cross-entity IDs, missing issue-to-work-order links, unsupported or
  mismatched currency, absent labor/overhead evidence and closed periods
  reject without stock, journal, WIP or audit effects.
- A finished Inventory receipt's unit/extended cost equals its Accounting
  inventory debit, and injected failure between physical and ledger effects
  rolls the complete transaction back.

These are proposed regression expectations, not tests run; no WIP-posting
behavior is available at the current integrated source cited above.

## Append-only correction: shared WIP source-line disposition (#490)

This section is an append-only correction to the merged proposal; it does not
rewrite PR #543 or make any API available. It supersedes the earlier claims
that a Workflow-owned guard alone protects every WIP-linked return and that a
direct Inventory return cannot bypass that guard. The current public
`InventoryService.receiveReturn` is callable directly, including through
`POST /inventory/returns`, so checking only in a Workflow caller is not an
enforceable source-line boundary.

### Proposed enforcement boundary — owner acceptance required

Inventory owns the physical issue line, its cost, and the public return
operation. The mixed-use restriction therefore requires one durable,
Inventory-enforced disposition state keyed by
`(entityId, issueMovementId, issueLineNumber)`. It records the source-line
disposition mode (`PRODUCTION` or `RETURN`), committed quantity and source
cost cents, and stable event identities/results. There must not be separate,
independently spendable production and return counters. The selected mode's
cumulative formula remains
`A(q) = HALF_UP(extendedCost × q ÷ sourceLineQuantity, 2)`; each event receives
`A(cumulativeQuantityAfter) - A(cumulativeQuantityBefore)`, and total
disposition cannot exceed either the issued quantity or original extended
cost.

Workflow must establish an explicit, trusted WIP link for the exact Inventory
source line as part of the same transaction that creates the source event.
Inventory must not infer that link from a caller-controlled movement
reference, `sourceType`, or other display text. A WIP-linked return initiated
through the public `receiveReturn` API without the authorized Workflow
transaction must fail before inserting a return, movement, stock layer, or
audit event. The API path used by Workflow must call the same Inventory-owned
disposition gate; it cannot use a second guard or a private table write.
Ordinary returns for source lines with no WIP link retain the existing
Inventory return-only behavior.

The first successful WIP disposition claims the line's mode while holding the
same entity-scoped source-line lock used for its quantity and cents update.
Every production allocation must claim/update this state through an
owner-approved public Inventory contract, and every WIP-linked return must
reach it inside `InventoryService` itself. Exact retries return their saved
result without advancing the state; a changed retry or opposite mode fails
closed. Multiple same-mode events serialize in a persisted order, including
non-restockable returns: those returns advance `RETURN` quantity and source
cost cents even though their physical return movement has zero stock value.
Acquire multiple source-line locks in ascending identity order. The Inventory
state update, physical effects, Manufacturing snapshot, Workflow journal and
provenance linkage, and audit event must commit or roll back together.

Manufacturing continues to own accepted production-run and allocation
snapshots; Inventory owns the source-line disposition gate and physical
returns; Workflow owns the cross-module transaction and trusted WIP linkage;
Accounting alone writes journals. The precise public API and how Inventory
records the trusted WIP link require explicit Inventory, Manufacturing and
Integration acceptance before implementation. If that shared boundary cannot
be accepted and implemented, WIP-linked production allocation and return
remain unavailable; do not expose either as posted or final. No application
change or API availability is claimed by this documentation correction.

### Required boundary examples and verification

For a WIP-linked `2 EA / EUR 0.01` issue line, a first one-unit production
allocation claims `PRODUCTION` and assigns EUR 0.01; both a direct call to
`InventoryService.receiveReturn` and the `/inventory/returns` path must reject
a later return before any physical or audit effect. If a Workflow-authorized
one-unit return claims `RETURN` first, a production allocation must reject.
Concurrent opposite-mode requests must produce exactly one committed mode
and at most EUR 0.01 of total source disposition. Preserve the existing
return-only rounding sequence for multiple restockable and non-restockable
returns, and conserve original source cents across production, return/scrap,
and residual WIP.

Future tests must exercise the public Inventory service and HTTP entry point,
both first-use orders, concurrent opposite-mode requests, same-mode exact and
changed retries, and rollback after a claimed disposition. Verify rejection
leaves no return row, movement, stock/layer change, journal, WIP update, or
audit event. Also verify a source line without a WIP link retains ordinary
return behavior. These are acceptance criteria for future implementation,
not tests run here.

The prior Logistics (#556) and Manufacturing (#567) **REVISE** decisions apply
to PR #543 head `ae12372d326a85d8ab2b1e9d3211c752fba280a0`; they do not accept
this proposed Inventory enforcement boundary. Finance, Logistics/Inventory,
Manufacturing, and Integration/Workflow must record decisions against this
correction's exact revision. Until then, the shared disposition design and
all WIP producer behavior remain **PROPOSED**, and #361/#377 remain gated.

## Append-only correction: Workflow authorization before Inventory retries (#361)

This section responds to the exact-revision reviews of PR #585 head
`4a59de9b652adc82c95a4a51081fc52876c802fb` (merged as
`da322b95a298a3b22bebc2bc5fd9f1908d1220ab`; proposal blob
`60e204895f6673a3e7f28bfec62cd473f2ff00c3`). Logistics (#596), Manufacturing
(#597), and Integration (#598) **REVISE** decisions apply to that earlier
revision only. The current integrated proposal blob at `c12edfa` is the same;
this append-only correction does not rewrite the prior review history or make
an API available.

### Proposed authorization and API boundary — exact owner acceptance required

At integrated source `c12edfa`, `InventoryService.receiveReturn` is public and
the `/inventory/returns` controller calls it directly. The implementation
looks up an existing `(entityId, reference)` return and returns its movement
before it loads the issue line. A Workflow-only check after that public call
cannot enforce the mixed-use restriction or protect an exact retry.

Workflow owns the authoritative, persisted WIP source event and its link to
the exact Inventory line. Inventory owns the physical issue line, public
return operation, and one shared durable disposition state. To avoid an
Inventory-to-Workflow JPMS edge or foreign-table query, this contract proposes
a narrow public `InventoryWipSourceVerifier` interface in Inventory's API;
Workflow implements it, and the application composition root supplies that
implementation when WIP workflows are enabled. The verifier resolves and
authorizes from Workflow-owned persisted source events in the same transaction.
It returns a canonical link only when the entity, issue movement ID, line
number, stable Workflow event ID, disposition operation, and command payload
match an eligible persisted event. Caller-supplied `sourceType`, movement
reference, memo, or other display text is never proof of a WIP link or
authorization. A missing verifier makes WIP operations unavailable; a link
that cannot be resolved or authorized fails closed. Existing returns for
verified, unlinked source lines retain their return-only behavior.

The candidate verifier operations are `resolveWipSourceLink` (exact entity,
issue movement, and line to a canonical link or no-link result) and
`authorizeWipDisposition` (exact source key, stable Workflow event ID, mode,
and canonical request hash to an authorized link or rejection). The candidate
Inventory commands are `recordWipProductionDisposition` and
`receiveWipLinkedReturn`; both carry the stable Workflow event identity and
exact source-line identity, and both call the same Inventory-owned
disposition gate. Workflow must persist the source event and invoke the
selected Inventory command in the same cross-module transaction.
Manufacturing supplies accepted run/allocation snapshots; it does not write
Inventory state. The verifier is a read/authorize boundary, not a second
counter or a private table-write path. The current public `receiveReturn`
remains the ordinary return-only command and cannot be used for a WIP-linked
line.

For `receiveReturn`, Inventory must resolve the actual source line and ask the
verifier whether that exact line is WIP-linked **before querying the saved
return by reference**. If linked, the ordinary public service call and HTTP
route reject before returning even an exact previously saved WIP-return
movement. A verified unlinked line then follows the existing ordinary
return-only retry and mutation path. The WIP-specific return command first
validates the Workflow event through the verifier, then uses the same source
line lock, mode/quantity/cents state, and saved-result lookup as a production
allocation. An exact authorized retry returns its saved result without
advancing disposition; an unknown event, changed payload, wrong source line,
or opposite mode rejects before any new physical, WIP, journal, or audit
effect. The idempotency key and payload hash must bind the stable Workflow
event, entity, source line, mode, quantity, and all operation-specific values.

The Inventory disposition row remains keyed by
`(entityId, issueMovementId, issueLineNumber)`, with only one `PRODUCTION` or
`RETURN` mode, cumulative quantity/cents, and stable event results. The
existing `A(q) = HALF_UP(extendedCost × q ÷ sourceLineQuantity, 2)` formula,
same-mode serialized order, non-restockable return quantity, and source-cost
conservation remain unchanged. The authorization check, Inventory state,
physical effects, Manufacturing snapshot, Workflow journal/provenance, and
Accounting-owned journal must commit or roll back together. The public HTTP
return route must never expose or synthesize the Workflow authorization.

### Exact source examples and required regressions

In the existing partial-production example, the illustrative source key is
`entityId=7`, `InventoryMovement.id=7101`, line `1`, for `5 EA / EUR 50.00`;
the accepted `productionRunId=8101` allocates `4 EA / EUR 40.00` and leaves
`1 EA / EUR 10.00` in WIP. A Workflow event for that run must resolve to this
exact source key before the Inventory production command can claim
`PRODUCTION`; a supplied run ID or movement reference alone is insufficient.
These IDs remain illustrative fixtures, not integrated records.

For a separate illustrative WIP-linked line `entityId=7`,
`issueMovementId=7102`, line `1`, `2 EA / EUR 0.01`, either a verified
production allocation or verified return claims its mode and allocates
`A(1)=EUR 0.01`; the opposite mode has only `1 EA / EUR 0.00` remaining and
rejects. If `RETURN` wins, an exact retry through the verified WIP-return
command returns the saved result, while the same request replayed through
public `receiveReturn` or `/inventory/returns` rejects before the saved-result
lookup. If `PRODUCTION` wins, direct service and HTTP returns reject before
any return row or movement is created. These examples do not assert any
currently available API or posting behavior.

Future tests must exercise the public Inventory service and HTTP entry point;
both first-use orders and concurrent opposite modes; the verifier's valid,
missing, foreign, stale, and mismatched-event cases; authorized exact retries,
unauthorized exact replays, and changed retries; restockable and
non-restockable returns; and rollback after a disposition claim. Rejections
must leave no return row, movement, stock/layer change, WIP update, journal, or
audit event. Also preserve ordinary return behavior for verified unlinked
source lines, including its existing cumulative-cent and retry tests. These
are proposed acceptance criteria, not tests run. Finance, Logistics/Inventory,
Manufacturing, Integration/Workflow, and Core (for composition/JPMS wiring)
must record decisions against this correction's exact revision. Until those
decisions and the required producer/runtime integrations are complete, the
WIP disposition contract remains **PROPOSED**, not `AVAILABLE`, and #361/#377
remain gated.

## Append-only correction: Inventory disposition authority and fail-closed classification (#361)

This precedence clarification responds to the exact-revision **REVISE** decisions
on proposal blob `56597bd64259efad47b7632e920e33d9928ff9ed` from Logistics / Inventory
(#638), Manufacturing (#639) and Integration / Workflow (#640), reviewed against
`origin/master` `855dfe3e98f243794d7256a1f988b8f1bd055e26`. The current base
`08701e2f3057ea1afd3fc553d44ab37de289b9c3` still contains the same proposal
blob. It preserves the prior proposal and review history; it does not make an
API, producer or posting path available.

### Authoritative ownership precedence

For every WIP-linked issue line, Inventory is the **sole durable authority** for
the disposition mode (`PRODUCTION` or `RETURN`), cumulative disposed quantity,
cumulative source-cost cents, and its idempotency records mapping authorized
event IDs to committed disposition results, keyed by
`(entityId, issueMovementId, issueLineNumber)`. Inventory acquires and enforces
the source-line lock and applies the one selected mode's cumulative allocation
formula to both production allocations and WIP-linked returns. There is no
second, independently spendable mode, quantity counter, or cents counter in
Workflow or Manufacturing.

This explicitly supersedes every earlier statement in this proposal that
Workflow owns the first-disposition guard or mode state, including the scoped
mixed-lifecycle restriction, the `ProductionRun` snapshot bullet describing a
Workflow-owned mode, and the statement that the Workflow transaction owns the
mode guard. Those passages remain as history; this section is the current
ownership rule. The later correction's Inventory-owned state is authoritative.

Workflow owns the persisted, trusted source event and its exact link to the
Inventory issue line, authorizes that event, and orchestrates the cross-module
transaction. Workflow does not own or independently update Inventory's mode,
quantity or cents state. Manufacturing owns accepted production-run inputs,
outputs and cost-source snapshots; its immutable snapshot may record the mode
and result returned by Inventory for provenance, but it does not maintain a
second counter or decide whether the source line can be spent. Accounting alone
creates journals. Workflow's source-to-journal provenance links do not replace
Inventory's disposition record.

The candidate `InventoryWipSourceVerifier` remains a proposed one-way boundary:
Inventory defines the API contract and Workflow supplies the persisted-event
verifier through application composition. Inventory must not depend on
Workflow or query Workflow-owned tables. The verifier semantics must distinguish
a canonical, authorized WIP link; a **positively verified unlinked** source
line; and an unresolved or failed classification. An empty, missing, stale,
foreign-entity or indeterminate result is not proof that a line is unlinked.
Exact method signatures and result types remain subject to owner acceptance.

### Fail-closed return ordering

In the future Inventory implementation, `receiveReturn` must perform actor and
entity authorization, validate the request, resolve the exact source line and
obtain its trusted WIP classification **before querying the saved return by
reference**. This ordering applies inside the public Inventory service, so the
direct API and `/inventory/returns` route receive the same enforcement; the
HTTP route cannot supply or synthesize Workflow authorization.

- If the verifier is not wired, throws, is unavailable, or cannot positively
  classify the exact entity/movement/line, reject before the retry lookup. Do
  not fall back to ordinary return behavior, including for an apparent exact
  retry.
- Only a positive verified-unlinked result may continue through the existing
  ordinary return-only idempotency and mutation path. This preserves current
  ordinary-return behavior when its source is affirmatively classified as not
  WIP-linked.
- If the line is WIP-linked, the ordinary `receiveReturn` operation and its
  HTTP route reject before the saved-result lookup, even when a matching
  WIP-return result already exists. The caller must use the proposed
  WIP-specific Inventory command with a persisted, authorized Workflow event.
- That command verifies the exact event, entity, source line, disposition and
  canonical payload before consulting its saved result, then enters the same
  Inventory-owned mode/quantity/cents gate used by production allocation.
  An authorized exact retry returns the saved result without advancing state;
  an unknown, mismatched or changed event/request and an opposite mode reject.

Missing or failed classification must leave no return row, movement, stock
layer/balance change, disposition update, WIP update, journal or audit event.
Authorization, Inventory disposition state and physical effects, Manufacturing
snapshot, Workflow provenance/journal orchestration and Accounting journal
must participate in the agreed atomic transaction. These are proposed future
requirements, not current service behavior.

The existing `5 EA / EUR 50.00` partial-production/scrap example and separate
`2 EA / EUR 0.01` rounding example remain illustrative and numerically
unchanged. A mode claim and every cumulative quantity/cents update in those
examples belong to Inventory; Workflow authorizes the persisted event and
Manufacturing records the accepted run and returned Inventory result.

The exact producer/API schemas, Core's Spring/JPMS wiring, accepted labor and
overhead evidence, WIP/scrap account mappings, and Operations/Logistics
compensation and return-to-WIP semantics remain unresolved. No zero-cost,
preview-as-actual or alternate journal path is authorized. Until the affected
owners accept this clarified boundary and the required producer/runtime work is
integrated, the proposal remains **PROPOSED**, no WIP operation may be presented
as posted or final, and #361/#377 remain gated. This documentation-only review
correction did not run application tests.

## Append-only correction: mixed production/return stream and WIP-link race (#361)

This correction responds to Manufacturing review #670 and Integration review
#671 of proposal blob `0dafa174c4a00b8cff38548921fa028119214dc6`, verified at
`origin/master` `c538e8f`. It resolves Finance's proposed source-line cost
boundary and WIP-link ordering without changing the prior review history or
making any API available. It supersedes earlier statements in this proposal
that a WIP-linked source line must be exclusively `PRODUCTION` or `RETURN`,
that the opposite disposition is rejected while quantity remains, and the
exclusive-mode result in example 019. Inventory remains the sole authority for
the source-line disposition state; Workflow remains the owner of the persisted
WIP event and cross-module transaction.

### Mixed WIP-linked source-line dispositions

Finance proposes that a WIP-linked issue line may fund both accepted production
allocations and returns of unused material. One Inventory-owned cumulative
quantity and source-cost stream must govern all production allocations and
WIP-linked returns for `(entityId, issueMovementId, issueLineNumber)`; there is
no exclusive mode bit and no independently spendable production or return
counter. The sum of committed production and WIP-return quantities cannot
exceed the original issue-line quantity.

Under the same Inventory source-line lock, each new event uses the total
quantity committed by both event types before it:
`A(q) = HALF_UP(extendedCost × q ÷ sourceLineQuantity, 2)` and
`eventCost = A(cumulativeQuantityAfter) - A(cumulativeQuantityBefore)`. Persist
the committed event order, quantity and allocated cents with its stable event
identity. An exact retry returns its saved result without advancing the stream;
a changed retry rejects. A concurrent production allocation and WIP-linked
return serialize through this same state, so neither the quantity nor allocated
cents can be spent twice.

Both restockable and non-restockable WIP-linked returns advance the shared
quantity and source-cost stream. A restockable return receives its calculated
increment as physical Inventory value and credits WIP by that amount. A
non-restockable return still has zero physical return value, but its source-cost
increment is included once in the accepted scrap disposition; zero physical
value does not erase the source cost. Production allocations use their
calculated increment in the accepted good-output, scrap and remaining-WIP
allocation. Any unreported quantity and its residual cents remain in WIP.
Ordinary returns for issue lines that have no WIP link retain Inventory's
existing return-only cumulative calculation and behavior.

The mixed-use rounding example is deterministic. For `5 EA / EUR 50.00`, a
production allocation of `4 EA` receives `EUR 40.00`; a later restockable return
of the unused `1 EA` receives `EUR 10.00`, and total disposition is exactly
`EUR 50.00`. If the return commits first, it receives `EUR 10.00` and the later
four-unit production allocation receives `EUR 40.00`. For `2 EA / EUR 0.01`,
whichever one-unit event commits first receives `EUR 0.01` because
`A(1)=EUR 0.01`; the other one-unit event receives `EUR 0.00` because
`A(2)-A(1)=EUR 0.00`. Reversing event order changes which event receives the
cent, not the total. The zero-cent increment is the exact result of allocating
the source's rounded cents once, not a zero-cost substitute for missing cost
evidence. Persisted order is therefore part of the immutable source allocation
evidence.

### WIP-link establishment and ordinary-return serialization

Workflow owns and persists the WIP source event; Inventory owns the source-line
lock, its WIP-link/disposition gate, and physical returns. Workflow must
establish the exact WIP link through an Inventory-owned operation that acquires
the same source-line lock used by ordinary `receiveReturn` and by the shared
disposition stream. The Workflow event, Inventory link state and any first
disposition must participate in the same transaction. Inventory validates the
link through the proposed `InventoryWipSourceVerifier`; caller-controlled
references, source types and memo text are never proof of a WIP link.

Before accepting a WIP link for an existing issue line, Inventory checks under
that lock whether any ordinary return has already committed against the line.
If one exists, reject the link and roll back the Workflow event; do not import
or independently combine the ordinary return-only cents into the WIP stream.
This makes late linkage safe without requiring that every future WIP link be
created with the original issue. If Workflow obtains the lock first, it records
the link atomically and later ordinary returns are classified as WIP-linked
and rejected by the ordinary public `receiveReturn` path. Only an authorized
WIP-specific return command may then return unused quantity through the shared
stream. If an ordinary return obtains the lock and commits first, subsequent
WIP-link establishment rejects. A concurrent race must never commit both an
ordinary return and a WIP link for the same source line.

The ordinary `receiveReturn` service and `/inventory/returns` route must
classify the source line under the shared lock before looking up a saved return
by reference, including on an exact retry. A WIP-linked source cannot bypass
the gate through the ordinary service or HTTP route. Preserve the existing
proposed verifier-before-retry rule, entity isolation, deterministic order for
multiple line locks, and atomic rollback of the Workflow event, Inventory link
and physical effect, Manufacturing snapshot, WIP update, Accounting journal,
provenance and audit.

### Required correction regressions and remaining approvals

Future regression evidence must cover both `5 EA / EUR 50.00` mixed-use orders
and both one-unit orders for `2 EA / EUR 0.01`; prove total allocated quantity
and cents never exceed the issue source, exact retries do not advance either,
and the persisted order determines the cent assignment. Concurrent production
and authorized WIP-return requests must serialize through the same stream.
Also test a committed ordinary return followed by a rejected WIP-link attempt,
and a deterministic race between ordinary service/HTTP returns and WIP-link
establishment: if the return commits first, the link fails; if the link commits
first, ordinary return rejects before its saved-result lookup. Assert that
rejected link, return or allocation leaves no partial movement, stock layer,
WIP state, journal or audit event, and that ordinary return behavior remains
unchanged for positively verified unlinked lines.

Finance proposes allowing mixed production and unused-material returns with
this single source-cost stream. Manufacturing must accept the production/run
allocation genealogy and partial-return semantics; Logistics/Inventory must
accept the shared Inventory-owned state and lock; Integration/Workflow must
accept link establishment, event authorization and transaction ordering; Core
must accept any required composition wiring. Until these owners accept this
exact correction and the required producer/runtime work is integrated, all
signatures and behavior remain **PROPOSED**, not `AVAILABLE`, and #361/#377
remain gated. These are future acceptance tests; no application tests or
posting implementation are claimed here.