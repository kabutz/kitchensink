<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Finished Inventory receipt value preservation — PROPOSED

AI-generated educational example. Not production software.

- **Work package:** KS-REC-265 / issue #931.
- **Status:** Proposal only; no accepted-output event, finished-receipt Workflow, or posting is available.
- **Baseline:** `origin/master` `3373479436853a31ce399a8419ba8ea29c1656fa`.
- **Inputs:** Finance #361 final corrections (blob `5553c6880e030c14bf50b2d67dd76658bb96ff49`); Manufacturing #774 (blob `ca38beb4658b6db02119d17fb48c28ccc15a5d30`).

## Current evidence and capability boundary

- `InventoryService.createReceipt` accepts an ordered list of `StockItemRequest` for
  one destination bin; it creates a DRAFT only. `postReceipt` creates balances, FIFO
  layers and a movement atomically, joins the caller transaction, and returns the
  original movement ID on a retry of the posted receipt
  ([API](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java#L29-L56),
  [receipt creation](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L190-L229),
  [posting](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L279-L341)).
- `createReceipt` does **not** return an existing DRAFT for a repeated reference; its
  entity/reference unique-key collision is rejected. Therefore these Inventory
  operations alone do not provide exact replay for a finished-output command. A
  posted-receipt retry needs its original receipt ID.
- Each receipt line stores original quantity/unit, converted base quantity, unit cost,
  lot/expiry and serial list ([DTO](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryReceiptLine.java#L9-L17)).
  The posted movement exposes stable line numbers, serial/lot, unit cost and rounded
  `extendedCost` in entity functional currency ([line](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryMovementLine.java#L7-L12),
  [read](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java#L259-L270)).
- Inventory converts through Catalog to six-place base quantity. `unitCost` is per base
  unit, max six decimals; layer/movement-line value rounds HALF_UP to cents. A receipt
  is limited to 100 request lines and one bin; SERIAL requires one serial per base unit
  ([request](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/StockItemRequest.java#L9-L24),
  [validation](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L1870-L1896),
  [bounds](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L71-L75),
  [cent rounding](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L2383-L2388)).
- `postReceipt` creates one bulk/lot layer per request line, but a SERIAL request loops
  each serial, creating one layer and cent-rounded movement line per serial
  ([implementation](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L313-L341)).
  Thus one `unitCost` on a multi-serial request is rounded separately for every unit.
- Manufacturing's current lifecycle explicitly does not receive finished goods
  ([`WorkOrderLifecycle`](../../../erp-manufacturing/src/main/java/org/kitchensink/erp/manufacturing/api/WorkOrderLifecycle.java#L13-L24)).
  Finance identifies missing accepted output/cost evidence and says not to substitute
  zero, standard/BOM cost, current valuation or preview
  ([#361 proposal](../finance/finished-receipt-cost-source-proposal.md#L20-L39));
  #774 adds no output report or finished receipt
  ([contract](../manufacturing/production-cost-source-contract.md#L254-L280)).
  Production-output receipt remains gated by [#742](https://github.com/kabutz/kitchensink/issues/742).

Existing bulk FIFO behavior already preserves a rounded layer through partial picks:
`3 EA × EUR 0.333333` posts EUR 1.00; consuming one EA allocates EUR 0.33, the layer
retains EUR 0.67, and final consumption takes that remainder
([layer creation](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L2022-L2035),
[`consumeBatch`](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L2157-L2206)).
The gap is per-serial input rounding and the absent trusted output-event/idempotency link,
not Inventory's ability to persist a representable line value.

## Proposed trusted Workflow boundary

Do not let a form, caller-supplied `unitCost`, BOM standard or Inventory valuation create
finished-output authority. A future `WorkflowFinishedOutputService.postAcceptedOutput`
should accept only an entity-scoped, immutable, authorized output-event ID plus its
destination bin/date. Workflow verifies an accepted Manufacturing/Workflow source
snapshot before any Inventory write. The snapshot must provide stable output-event and
output-line IDs, SKU, source quantity/unit, explicit `AVAILABLE`/`UNAVAILABLE` value
status, accepted good-output value per line in functional currency, and the required
LOT/expiry or SERIAL identities. The accepted value is the already-authorized source
amount; Inventory/Workflow must not recompute the production good/scrap/WIP split.
Candidate signature: `FinishedReceiptPosting postAcceptedOutput(Actor actor, long entityId, long outputEventId, long destinationBinId, LocalDate receiptDate)`.

`AVAILABLE` with `EUR 0.00` is a genuine zero-cost result and may post as zero. Missing,
failed or `UNAVAILABLE` cost evidence is not zero: reject before creating a receipt.
No such output event or service is currently integrated; this proposal defines no cost
policy, account mapping, finished-good allocation or posting availability.

Workflow stores an entity-scoped event/hash mapping output lines/serials and allocated
values to Inventory receipt/movement IDs and line numbers; `FinishedReceiptPosting`
returns those links. Workflow owns any V23001–V23999 migration; Core coordinates order.
Inventory needs no cost column, foreign-table writes or reverse dependency.

Candidate Workflow behavior:

1. Validate actor/entity, accepted event, functional currency, active SKU/bin, tracking
   details, quantities, accepted values, and all precision/line limits before drafting.
2. Convert via [`CatalogService.convertQuantity`](../../../erp-catalog/src/main/java/org/kitchensink/erp/catalog/api/CatalogService.java#L41-L45); pass original quantity/unit so Inventory stores its base quantity. SERIAL base quantity must equal the serial count.
3. Allocate every accepted output line into a deterministic ordered `StockItemRequest`
   list; create one receipt for one bin and post it inside the same REQUIRED transaction.
4. Read the posted movement by its returned ID, verify line count/serials/quantities and
   exact total `extendedCost`, then persist source-to-receipt/movement-line links before
   commit. Return these immutable links as the Workflow result.

The Workflow key/hash is checked **before** `createReceipt`: exact retry after restart
returns the persisted receipt, movement and line links without new Inventory effects;
changed event, amount, quantity, unit, bin, date, lot/expiry, serial or canonical line
payload conflicts. `postReceipt`'s stable movement-ID retry is useful once the receipt
ID is known, but duplicate `createReceipt` reference without a Workflow mapping is a
conflict, not permission to adopt an arbitrary draft. Choose a bounded, unique Inventory
reference and persist it; never truncate an event ID into a collision-prone reference.

## Quantity, precision and residual cents

For each trusted accepted output line, let `Q` be its positive converted base quantity
and `V` its already-accepted total value in cents. For stable subline quantities, define
`A(q) = HALF_UP(V × q ÷ Q, 2)` and give each subline the difference
`A(quantityAfter) − A(quantityBefore)`. This only distributes the accepted line value
across physical Inventory lines; it does not recalculate production cost allocation.

- **SERIAL:** order serial identities canonically within the stable output-line ID, then
  allocate one base unit per serial. For `EUR 1.00 / 3 serials`, the increments are
  `EUR 0.33`, `EUR 0.34`, `EUR 0.33`. Group serials only within that output line when
  their allocated cent cost is equal; give each `StockItemRequest` that cent-valued
  `unitCost`. Inventory then creates one layer/movement line per serial and existing
  same-SKU duplicate checks still apply. A single uniform `EUR 0.333333` across three
  serials instead posts `EUR 0.33` each, only `EUR 0.99`; reject that mismatch, never
  accept or silently hide the missing cent.
- **BULK / LOT:** first try one line with `unitCost = HALF_UP(V ÷ Q, 6)` and require
  Inventory's actual `HALF_UP(Q × unitCost, 2)` to equal `V`. For `3 EA / EUR 1.00`,
  `EUR 0.333333` yields `EUR 1.00` and one layer retains that exact value through
  partial FIFO consumption. If one line cannot represent the accepted amount, split
  only into stable source-aligned chunks, allocate cents by the cumulative formula,
  and verify each chunk's six-place `unitCost` rounds to its assigned cents. Preserve
  each lot and expiry snapshot; do not invent a split where a safe representation fails.
- Preflight the Inventory bounds: positive quantity/base quantity and unit cost have at
  most six decimals and max `9999999999999.999999`; each layer/movement-line value is at
  most `99999999999999999.99`; no receipt may exceed 100 request lines. If exact value
  cannot be represented within these bounds, a one-bin receipt, tracking rules and line
  limit, reject before `createReceipt` (or propose a separately accepted multi-receipt
  mapping). Never round away residual cents.
- Keep zero and unavailable distinct. Preserve duplicate normalized serial checks across
  all lines for each SKU and existing-inventory serial checks; distinct SKUs may retain
  identical serial text ([receipt contract](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/api/InventoryService.java#L29-L34),
  [serial validation](../../../erp-inventory/src/main/java/org/kitchensink/erp/inventory/internal/JdbcInventoryService.java#L1852-L1867)).

Stable input ordering is `(acceptedOutputLineId, allocation chunk or cost bucket,
normalized lot/serial identity)`. Inventory receipt line numbers follow request order;
movement lines follow receipt lines and, for serials, serial-list order. Persist the
actual returned receipt/movement line numbers and join serial outputs by normalized
serial identity, not by memo or a later sort. Any failed verification after `createReceipt`
must abort the outer transaction so no draft, movement, layer, balance, mapping or audit
is committed.

## Required future regression evidence and review questions

- `SERIAL`, EUR 1.00 across three serials: one uniform six-place unit cost would post
  EUR 0.99; the deterministic distinct-line/cost-bucket representation posts EUR 1.00.
  Verify all serial movement/layer values, exact source-line links, duplicate serial
  rejection across lines, and partial consumption preserves remaining value.
- `BULK` and dated `LOT`: `3 EA × EUR 0.333333 = EUR 1.00`; consume one then two units
  FIFO and reconcile EUR 0.33 + EUR 0.67 to the original layer. Include multiple output
  lines/SKUs, catalog unit conversion, distinct lots/expiry and the 100-line boundary.
- Explicit accepted `EUR 0.00` posts as zero; `UNAVAILABLE`, missing amount/currency,
  invalid conversion, unsupported tracking, unrepresentable residual or over-limit
  value rejects before any draft. Verify invalid later line/serial and Workflow-link
  failures roll back receipt, movement, layers, stock, mapping and audit together.
- Exact output-event retry after file-H2 reopen returns identical receipt/movement/line
  IDs and values with one movement. Raw source-list reordering canonicalizes to the same
  replay; changed amount, quantity, unit, line association, serial/lot/expiry, bin/date or
  event payload conflicts without effects. A reference collision without a mapping fails closed.
- Existing component tests cover rounded bulk partial FIFO and LOT/SERIAL uniqueness
  (`InventoryServiceTest.partialFifoIssuesConserveRoundedLayerValue`,
  `lotExpiryPickingAndSerialUniqueness`, `receiptRejectsSerialRepeatedAcrossLinesBeforeCreatingDraft`).
  New end-to-end Workflow acceptance/restart/rollback tests are required when that
  producer exists; this proposal did not run application tests.
- **Logistics/Inventory:** accept cent allocation for serial lines, bulk/LOT representability,
  one-bin and 100-line rejection boundary, and preservation of existing serial identity?
- **Manufacturing:** what immutable accepted output event supplies each good line's value,
  base/source quantity and serial/lot evidence; how is it distinguished from scrap/WIP?
- **Integration/Workflow:** accept the workflow-only source verifier, event key/hash,
  mapping, stable line order and REQUIRED transaction? Is one receipt per event/bin enough?
- **Core:** does the Workflow mapping need a migration, and how should app wiring and
  migration ordering be verified without a reverse module edge?
- **Finance:** confirm the source event/value and functional-currency/rounding boundary;
  keep accounts, tax and production cost policy outside this Inventory proposal?
- **Planning:** sequence accepted output evidence, Workflow source mapping and Inventory
  receipt integration; define which accepted output/rollback gates must land before #742
  can unblock, and whether >100 lines/multiple bins need a separate work package?

All signatures and behavior above remain **PROPOSED**. No application code, schema,
tests, output report, finished receipt, policy adoption, account selection or posting is
included. This documentation-only issue ran no application tests.