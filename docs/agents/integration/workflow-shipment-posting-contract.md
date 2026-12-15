<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Proposed Workflow contract: shipment stock-cost posting

AI-generated educational example. Not production software.

**Status: PROPOSED — not accepted or registered.** This is a reviewable first
Workflow slice, not evidence that shipment COGS posting currently exists. The
proposal is based on the public contracts in this checkout and requires Core,
Logistics, and Finance review before implementation or consumer changes.

## Existing public behavior

- `FulfillmentService.confirmShipment(Actor, long, long)` issues the active
  reservations and updates Sales shipment quantities atomically. Fulfillment
  owns the physical movements; this operation does not post a journal.
- `FulfillmentService.shipmentStockEffects(Actor, long, long)` exposes the
  persisted movement ID and line, `SHIPMENT_ISSUE` type, signed
  `stockValueChange`, functional currency, and physical movement date. The
  effect's documented posting identity is entity + Inventory movement + line.
- `AccountingService.postBalanced(...)` posts a balanced source event
  idempotently and rejects a conflicting retry. Account selection is through
  `AccountRole.COGS` and `AccountRole.INVENTORY`, not hard-coded account IDs.
- `ReceivablesService.postInvoice(...)` owns AR, revenue, and output-tax posting
  and records invoiced Sales quantities. Workflow must not create another
  invoice journal for that event.

These are API declarations and documentation, not a verified cross-module
rollback test. The complete quote-to-cash scenario, return posting, and
integrated financial reconciliation remain open.

## Proposed contract

**Proposed public interface:**
`org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService`

```java
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;

public interface ShipmentPostingWorkflowService {
    ShipmentCostPostingRun confirmShipmentAndPostCogs(
            Actor actor, long entityId, long shipmentId);

    ShipmentCostPostingRun shipmentCostPostingRun(
            Actor actor, long entityId, long runId);
}
```

Proposed DTO declarations:

```java
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.util.List;

public record ShipmentCostPostingRun(long runId, long entityId, long shipmentId,
                                     List<MovementLineCostPosting> postings) {}

public record MovementLineCostPosting(long inventoryMovementId, int movementLineNumber,
                                      MovementCostPostingStatus status, Long journalId,
                                      String currency, BigDecimal cogsAmount) {}

public enum MovementCostPostingStatus {
    POSTED,
    NO_VALUE
}
```

The first record must defensively copy its list; a returned run always
represents a completed posting, while a failed command throws and creates no
successful run. `cogsAmount` is a nonnegative `BigDecimal` in the supplied ISO
currency. `POSTED` rows have a positive amount and journal ID; `NO_VALUE` rows
have zero amount and no journal ID. Every row links one immutable Inventory
movement line to its posting outcome.
The command has no caller-supplied retry key: the entity and shipment identify
the stable request, and each movement ID plus movement-line number identifies
one financial source. A future search API should be added only with its
page/filter contract and tests.

### Command behavior

1. Validate actor access and entity ownership, then call
   `FulfillmentService.confirmShipment` for the specified packed shipment.
2. Read `shipmentStockEffects`; validate each effect's entity, currency,
   movement date, `SHIPMENT_ISSUE` type, movement ID, and line number. Each
   issue must have a non-positive `stockValueChange`; positive or inconsistent
   issue values are errors. A zero value is permitted because the current
   Inventory implementation accepts nonnegative costs and can produce a zero
   extended-value movement.
3. For each nonzero movement line, use the negated signed extended value
   without re-rounding. Post one journal using the movement date, entity
   functional currency, `COGS` debit and `INVENTORY` credit. The journal's
   source type is `FULFILLMENT_SHIPMENT_COGS`; its source reference is the
   stable pair of Inventory movement ID and line number within the entity
   (formatted as `<movementId>:<lineNumber>`). The human-readable journal
   reference is deterministic from shipment, movement, and line IDs. For a
   zero-value line, return a `NO_VALUE` result and do not create a zero journal.
4. Persist the workflow run and its movement-to-journal links. The returned list
   is stable-ordered by movement ID and line number. The same completed retry
   returns the same run and journal IDs; any conflicting source payload fails
   closed. Each nonzero source line maps to exactly one journal; zero-value
   lines remain visible in the run without creating a financial effect.
5. On missing role mapping, closed-period rejection, unexpected Inventory
   evidence, or journal failure, roll back shipment confirmation, Sales shipped
   quantities, Inventory movements, journals, and successful-run records as
   one transaction. Failure history must be recorded only after that coupled
   transaction rolls back; its persistence boundary and redacted error fields
   need owner review. Do not use `REQUIRES_NEW` for the coupled effects.

Amounts remain in the Inventory effect's functional currency; no FX
conversion or additional rounding occurs. Draft, packed, canceled, or
entity-mismatched shipments cannot report a successful posting. Reversals and
returns are deliberately outside this first contract: a later reviewed
workflow must post a linked COGS/inventory reversal for resalable returns and
handle damaged/scrapped goods according to their actual stock-value effects.

## Proposed module and transaction boundary

- Maven artifact `org.kitchensink.erp:erp-workflow`, JPMS module
  `org.kitchensink.erp.workflow`; first-slice direct business edges are
  proposed as Foundation, Platform, Fulfillment, and Accounting. However,
  `specs/00-architecture.md` currently lists a broader direct Workflow edge
  set, including modules not yet registered in this checkout. This subset is
  not an approved replacement: Core must decide whether to register the
  reviewed slice additively or wait for the full edge set, and update the graph
  without silently diverging from the architecture spec.
- Public API exports only `org.kitchensink.erp.workflow.api`; implementation,
  persistence, configuration, and web packages remain internal to the module.
- The command's coupled operation must run under one transaction manager and
  one database transaction. Calls into Fulfillment and Accounting must join
  the caller transaction. A real failure-injection acceptance test must prove
  that an Accounting rejection leaves no shipment issue, Sales shipped
  quantity, journal, or completed workflow run.
- Reserve migration `V23001` for the first Workflow schema migration under
  `META-INF/kitchensink/workflow/db/migration/`; do not create or apply it until
  Core confirms global Flyway ordering and module registration.

## UI, wiring, and acceptance requests

- **Core:** review the API and direct dependency set; register the minimal
  Workflow POM/module in the root reactor and app POM/descriptor/composition;
  update the canonical module graph and named-module proof. Core owns those
  root files.
- **Logistics:** the current Fulfillment controller exposes
  `POST /fulfillment/shipments/{id}/confirm` directly. Keep Fulfillment
  independent of Workflow, but route the final operator action through the
  Workflow endpoint and update the existing link/form so a direct UI shipment
  issue cannot omit COGS posting.
- **Finance:** confirm the source type/reference convention, exact movement
  aggregation, role mappings, period behavior, and whether a single journal
  per Inventory movement is the approved granularity.
- **Acceptance:** on the named-module distribution, assert every physical
  movement line has one stable workflow result, each nonzero line has a
  balanced COGS/Inventory journal, and zero-value lines create no journal;
  verify exact amount/date and entity/currency; repeated retry stability;
  rejection on closed period or
  missing mapping; rollback after injected posting failure; and reconciliation
  against Inventory valuation and Accounting balances. Do not query another
  module's tables.

No contract has been accepted, no owner has approved the required UI route
change, and no Workflow source, migration, or registration is included in this
proposal.