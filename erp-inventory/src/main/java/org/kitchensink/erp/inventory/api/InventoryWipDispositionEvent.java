// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Immutable Inventory evidence for a Workflow-authorized production allocation or WIP-linked return.
 * Quantities use the source SKU's base unit; costs use the owning entity's functional currency.
 *
 * @param entityId owning legal entity
 * @param issueMovementId posted Inventory issue movement
 * @param issueLineNumber one-based source line within that movement
 * @param workflowEventId stable Workflow event that authorized this result
 * @param sequence one-based committed order within the shared source-line stream
 * @param kind event type, either production allocation or unused-material return
 * @param quantity source base quantity consumed by this event
 * @param allocatedSourceCost cents assigned to this event from the original issue value
 * @param cumulativeQuantity total source quantity consumed by this and prior events
 * @param cumulativeSourceCost total source value allocated by this and prior events
 * @param outcome Inventory allocation/return outcome
 * @param movementId physical return movement identifier, null for production allocations
 * @param requestHash canonical hash authorized by Workflow
 * @param actorId administrator recorded for this Inventory event
 * @param recordedAt persisted event time
 */
public record InventoryWipDispositionEvent(long entityId, long issueMovementId, int issueLineNumber,
                                           long workflowEventId, int sequence,
                                           InventoryWipDispositionKind kind, BigDecimal quantity,
                                           BigDecimal allocatedSourceCost, BigDecimal cumulativeQuantity,
                                           BigDecimal cumulativeSourceCost, InventoryWipDispositionOutcome outcome,
                                           Long movementId, String requestHash, String actorId, Instant recordedAt) {
    /** Validates the immutable identity, amounts, and outcome shape of a stored event. */
    public InventoryWipDispositionEvent {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(allocatedSourceCost, "allocatedSourceCost");
        Objects.requireNonNull(cumulativeQuantity, "cumulativeQuantity");
        Objects.requireNonNull(cumulativeSourceCost, "cumulativeSourceCost");
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(requestHash, "requestHash");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(recordedAt, "recordedAt");
        if (entityId < 1 || issueMovementId < 1 || issueLineNumber < 1 || workflowEventId < 1 || sequence < 1
                || quantity.signum() <= 0 || quantity.scale() > 6
                || allocatedSourceCost.signum() < 0 || allocatedSourceCost.scale() > 2
                || cumulativeQuantity.compareTo(quantity) < 0 || cumulativeQuantity.scale() > 6
                || cumulativeSourceCost.compareTo(allocatedSourceCost) < 0 || cumulativeSourceCost.scale() > 2
                || requestHash.isBlank() || requestHash.length() > 128 || actorId.isBlank() || actorId.length() > 40) {
            throw new IllegalArgumentException("WIP disposition event evidence is invalid.");
        }
        if (kind == InventoryWipDispositionKind.PRODUCTION
                && (outcome != InventoryWipDispositionOutcome.ALLOCATED || movementId != null)) {
            throw new IllegalArgumentException("A production disposition has no physical return movement.");
        }
        if (kind == InventoryWipDispositionKind.RETURN
                && ((outcome != InventoryWipDispositionOutcome.RESTOCKED
                && outcome != InventoryWipDispositionOutcome.SCRAPPED) || movementId == null || movementId < 1)) {
            throw new IllegalArgumentException("A WIP return requires its physical movement and outcome.");
        }
    }
}