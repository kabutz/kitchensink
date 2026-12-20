<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Inventory WIP issue-line disposition and authorization — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-263 / issue #929.
- **Status:** The cross-module contract remains PROPOSED. The Inventory source-line gate is integrated; the production-disposition/WIP-return API and `V06004` are implemented in the issue #1050 candidate. Workflow has not wired its verifier/caller, and Manufacturing snapshots or finished receipt/post remain unavailable.
- **Integrated baseline when drafted:** `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`.
- **Review inputs:** Finance proposal blob `5553c6880e030c14bf50b2d67dd76658bb96ff49`; Manufacturing contract blob `ca38beb4658b6db02119d17fb48c28ccc15a5d30`.

## Integrated behavior and gap

- Inventory owns physical lines/FIFO cost; `InventoryMovementLine` snapshots base
  quantity, unit cost and `extendedCost` under `(entityId, movementId, lineNumber)`;
  the public movement read states costs are in functional currency, not a journal
  ([line](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryMovementLine.java#L7-L12),
  [read](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java)).
- Workflow's `issueComponents` is `READ_COMMITTED`/`REQUIRED`: it locks the entity,
  issues through Inventory, maps lines, then records Manufacturing `ProductionRunLine`
  evidence ([workflow](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/internal/ProductionRunWorkflowServiceImpl.java#L79-L145),
  [line](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/ProductionRunLine.java#L8-L28)).
  #377/#741 supply component issues and #839–#841 operation-cost inputs. Inventory's
  gated disposition commands now record source-line evidence, but Workflow does not
  yet wire a caller/verifier and no finished receipt/post is available. The run DTO is
  authoritative source-line evidence; memo text is not authorization.
- `receiveReturn` now locks and classifies its source line before retry lookup and
  accepts only `VERIFIED_UNLINKED` lines. Its cumulative quantity and cents remain
  ordinary-return-only; WIP-linked rows are distinguished in Inventory and do not
  advance that ordinary-return cap.
- `/inventory/returns` calls this public service directly, so enforcement must be inside
  Inventory ([controller](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/web/InventoryController.java#L415-L424)).
  Inventory depends only on foundation/platform/catalog; Workflow already depends on
  Inventory/Manufacturing ([JPMS](../../../erp-inventory/src/main/java/module-info.java#L4-L20),
  [DAG](../../../specs/00-architecture.md#L28-L53)). Workflow wires no WIP verifier or
  disposition command today ([configuration](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/config/WorkflowConfiguration.java#L135-L156)).

Finance's final two #361 corrections (exact blob `5553c688`, [append-only text](../finance/finished-receipt-cost-source-proposal.md#L581-L792))
supersedes its earlier exclusive-mode wording: one Inventory-owned quantity/cents
stream covers production and WIP returns. Manufacturing #774 remains **PROPOSED** and
adds no finished receipt/WIP post ([blob `ca38beb4`](../manufacturing/production-cost-source-contract.md#L254-L280)).
The independent completion gate [#742](https://github.com/kabutz/kitchensink/issues/742) remains `status:blocked`.

## Inventory implementation slice (issue #1050)

Inventory owns the shared stream/local link gate; Workflow persists the authorized
source event/association; Manufacturing accepted evidence; Accounting journals. No
duplicate counters. Issue #1050 implements only the Inventory side; it creates no
finished-goods movement or accounting journal.

Inventory exposes `InventoryWipSourceVerifier`; Workflow may implement and wire it
without an Inventory-to-Workflow dependency. Its link resolver and exact-event
authorizer return immutable classification/authorization evidence, not a Boolean. A
`LINKED` result binds a posted `ISSUE` line to canonical work-order/run/material-line/
event IDs. Caller IDs, source type/reference, memo or Boolean are never proof;
absent/error/indeterminate verification fails closed. No verifier is wired in the
canonical app yet.

The Inventory operations implemented by issue #1050 are:

- `establishWipSourceLink`: verify/persist a one-time link under the line lock; reject
  if any ordinary return has already committed.
- `recordWipProductionDisposition`: accept a verified event/base quantity and compute
  the source-cost increment inside Inventory, returning immutable
  `InventoryWipDispositionEvent` evidence.
- `receiveWipLinkedReturn`: accept a verified unused-material event and disposition.
  Restockable returns create stock/layer value; non-restockable returns create no stock
  value but retain source cents in a `SCRAPPED` disposition event. Ordinary returns are
  marked `wip_linked = FALSE`; WIP return rows are explicitly distinguished.
- `receiveReturn` remains for `VERIFIED_UNLINKED` lines only; WIP returns use the
  authorized WIP-specific operation.

Persist immutable entity/source-line and Workflow-event identity, sequence/kind, base
quantity, allocated source cents, cumulative quantity/cents, scrap/restock outcome,
movement ID (if any), actor and time. Source cost/currency comes from Inventory, never
the request. Bind retry to the full canonical event/line payload; exact replay returns
saved evidence, changed reuse conflicts. Stream key: `(entityId, issueMovementId, issueLineNumber)`;
multi-line events need a stable result identity per source line.

Persist positive non-WIP provenance for ordinary issues; Workflow establishes the WIP
link before its outer transaction commits. Legacy lines without provenance are
`UNKNOWN`, not unlinked. Only trusted positive classification allows ordinary returns;
never backfill from memo, reference or an absent Workflow row.

## Authorization, retry and lock order

1. The public Inventory service authorizes actor/entity and validates request shape
   before any source/event idempotency lookup. Workflow calls remain in the outer
   `REQUIRED` transaction ([coordinator](../../../erp-workflow/src/main/java/org/kitchensink/erp/workflow/internal/ProductionRunWorkflowServiceImpl.java#L79-L93),
   [spec](../../../specs/23-workflow.md#L7-L14)).
2. Lock the existing `inventory_movement_line` row by its full primary key
   `(entityId, issueMovementId, issueLineNumber)` with `FOR UPDATE`; it is the stable
   serialization row even before a disposition-state row exists. For multiple source
   lines, acquire these keys in ascending `(entityId, movementId, lineNumber)` order.
   Then lock/create the one shared disposition state; do not maintain separate
   production and return counters.
3. While holding the source-line lock, resolve the trusted link and authorize the
   exact Workflow event **before querying any saved ordinary-return or WIP-event
   result**. An unauthorized exact retry must not disclose a stored movement. A
   missing verifier, exception, stale/foreign link, mismatched event, or `UNKNOWN`
   classification fails closed before writes or retry-result lookup.
4. For ordinary `receiveReturn`, only `VERIFIED_UNLINKED` proceeds to its existing
   return-only retry and cumulative-return path. For WIP-linked lines, ordinary
   service calls and `/inventory/returns` reject before lookup, even for an apparent
   exact retry; `receiveWipLinkedReturn` verifies the Workflow event first, then reads
   its saved event result. Same event/hash returns the original result; changed
   payload rejects without stream advancement.

Link establishment and ordinary returns use the same source-line lock. If an ordinary
return commits first, `establishWipSourceLink` finds the prior `inventory_return` and
rejects; do not merge the return-only cents into WIP state. If the link commits first,
later ordinary returns classify as `LINKED` and reject before saved-result lookup.
Concurrent link/return attempts serialize: only one outcome commits. A Workflow event
inserted for a failed link rolls back with that transaction. Lock all affected source
lines before mutation; never acquire them in request order or acquire an entity lock
after a source-line lock.

Verifier, link, shared disposition event/state, physical return movement/layers,
Manufacturing snapshot, Workflow provenance, and any coupled journal must use the
agreed outer transaction, with no `REQUIRES_NEW`. Verifier failure must leave no
link, disposition advance, return row, movement, balance/layer change, WIP update,
journal, or audit. Inventory owns any additive V06 migration for its state/evidence;
Workflow and Manufacturing own their event records in their own version blocks. Core
must coordinate migration ordering and composition wiring. Do not add cross-module
table writes, foreign-table joins, or an Inventory-to-Workflow dependency.

## Shared cents and worked outcomes

For a WIP-linked line, let `Q` be original base quantity, `C` its rounded Inventory
`extendedCost` in functional currency, and `q` cumulative production plus WIP-return
quantity. Under the source-line lock, compute:

```text
A(q) = HALF_UP(C × q ÷ Q, 2)
eventCost = A(quantityAfter) − A(quantityBefore)
```

Persist ordered event quantity and `eventCost`; require `quantityAfter <= Q`, so total
allocated cents cannot exceed `C`. Restockable returns receive that increment as layer
value. Non-restockable returns advance the stream and retain the increment in the
accepted scrap evidence, while their physical movement value stays zero. Production
uses its increment as source evidence for good/scrap/remaining WIP; residual quantity
and cents remain in WIP. This selects no finished-good price, account or journal.

- `5 EA / EUR 50.00`: production `4 EA` then return `1 EA` allocates `40.00 + 10.00`;
  reverse order allocates `10.00 + 40.00`.
- `2 EA / EUR 0.01`: of two one-unit events, the first gets `0.01` and second `0.00`.
  If a non-restockable return is first, its `0.01` remains scrap source cost despite
  physical return value `0.00`; the later production event gets `0.00`.

Persist event order so retry never reallocates cents. Ordinary returns on positively
verified unlinked lines retain the existing returns-only cumulative-cent rule.

## Required future regression evidence and review questions

- Verify both event orders for `5 EA / EUR 50.00` and `2 EA / EUR 0.01`, including
  non-restockable scrap retaining its source cents, quantity/cost conservation,
  overdraw rejection, and exact versus changed retries after restart.
- Verify authorization precedes retry lookup for the public service and HTTP route;
  test `LINKED`, positive `VERIFIED_UNLINKED`, `UNKNOWN` legacy, absent/throwing
  verifier, foreign/stale/mismatched Workflow event, and ordinary-return preservation.
- Race link establishment against an ordinary return: prior return makes link fail;
  link first blocks ordinary service and HTTP returns before retry lookup. Test both
  winners concurrently, ascending multi-line locks, and rollback after verifier/link,
  disposition and physical effects; rejected operations leave no partial evidence.
- **Logistics/Inventory:** accept the single owner/stream, positive-unlinked marker,
  `FOR UPDATE` key/order, and separate source cost versus physical scrap value?
- **Manufacturing:** which accepted production/output event authorizes each disposition,
  and how are its good/scrap/remaining-WIP snapshots tied to `ProductionRunLine`?
- **Integration/Workflow:** who creates the persisted event/link and verifier, and how
  are source verification, outer transaction, retries and failure rollback wired?
- **Core:** what Inventory/Workflow/Manufacturing migration order and composition-root
  registration are required without a reverse module edge?
- **Finance:** confirm the shared cumulative formula and non-restockable source-cost
  treatment while keeping account selection and finished receipt pricing out of scope?
- **Planning:** split accepted work into Inventory state/API, Workflow link/verifier,
  and Manufacturing disposition evidence leaves; identify the dependency sequence
  and legacy-line policy. Keep #742's finished receipt gate separate and blocked until
  its own output/receipt evidence and required owner decisions are integrated.

The Inventory API, schema, and module tests in issue #1050 implement this slice; the
cross-module contract remains **PROPOSED**, not fully `AVAILABLE`. Workflow verifier/
caller wiring, Manufacturing disposition snapshots, finished receipt, account
selection, and journals remain out of scope. See the assigned issue and its pull
request for exact test evidence and remaining integration boundaries.