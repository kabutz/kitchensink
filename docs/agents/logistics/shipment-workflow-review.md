<!-- SPDX-License-Identifier: AGPL-3.0-or-later -->
# Logistics review of proposed shipment COGS workflow

AI-generated educational example. Not production software.

Review base: 4f726b4 plus Logistics serial validation f6b4b27. This is owner-mediated
feedback on docs/agents/integration/workflow-shipment-posting-contract.md, not an
accepted cross-owner contract or implemented accounting flow.

## Physical evidence supported by Logistics

The existing `org.kitchensink.erp.fulfillment.api.FulfillmentService` APIs support
`confirmShipment(Actor,long,long)` and `shipmentStockEffects(Actor,long,long)`.
Confirmation joins a caller REQUIRED transaction through proxied Sales/Inventory
services. Effects expose exact immutable movement/line identity, owning entity,
Sales line, base quantity, signed stock-value change and functional currency.
Use entity + Inventory movement + line as financial source identity; negate the
captured issue value without reconstructing it from quantity and rounded unit cost.
A zero-valued physical issue is valid. Inventory never posts a journal. No new
Logistics schema or dependency edge is needed merely to read this evidence.

## Two conditions the orchestration contract must distinguish

1. **New confirmation:** initial PACKED, no issue yet. A Workflow transaction can
   roll back its confirmation, stock, Sales quantity and journal/run writes together.
2. **Existing physical confirmation:** CONFIRMED/IN_TRANSIT/EXCEPTION/DELIVERED can
   already have an issue from an earlier standalone transaction. Current confirmation
   intentionally returns without issuing again. A new Workflow transaction cannot
   roll back those earlier committed stock effects if Accounting fails. Decide
   whether to reject this entry state without an existing run, or support an
   explicitly labeled accounting-recovery path preserving the physical issue.
   Do not advertise new-confirmation rollback semantics for historical adoption.

Completed Workflow retries should read their original run and journal links without
requiring the shipment still to be CONFIRMED. Return/exception/delivery state changes
must not create another shipment issue or another COGS source. Finance owns source
naming/journal granularity and fiscal-period decisions; Workflow owns durable links.

## Business date remains an explicit open decision

Inventory's current whole-reservation consumption uses `reservation.reservedOn()`
for the issue date. Example: reserve on January 1, confirm January 3: immutable
issue effect date is January 1, not confirmation time. Workflow must preserve and
validate the actual date (including period rejection), not silently relabel it.
A dated consumption API plus a Core-owned Sales adapter contract is needed before
claiming shipment-date posting; partial consume/release and reservation ownership
also remain pending. No lower module may call Accounting to hide this gap.

## UI and verification handoff

The existing confirmation form remains explicitly physical-only/pending accounting.
Once Core registers and Integration verifies the Workflow service/route, Logistics
can change its owned action to that route without adding a reverse module edge.
Do not point the form at an absent route or describe confirmation as financially
posted. Integration should add real public-API tests for new-confirmation rollback,
historical-confirmation policy, exact retry after delivery/return, zero-value issue,
closed period/missing account mapping and source/quantity/value reconciliation.
Full spec 00 receipt-to-cash/return journal E2E is still not performed by Logistics.
