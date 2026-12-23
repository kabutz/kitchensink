// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.util.Objects;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.ProductionIssueLineSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionIssueSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionKind;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionSnapshot;

/**
 * Stateless Manufacturing evidence port that reads Inventory's own movement record through its public API, so
 * Manufacturing verifies issue claims without an Inventory module edge.
 */
public class InventoryProductionIssueEvidence implements ProductionIssueEvidence {
    private final InventoryService inventory;

    /**
     * Creates the port.
     *
     * @param inventory authoritative owner of issue movements
     */
    public InventoryProductionIssueEvidence(InventoryService inventory) {
        this.inventory = Objects.requireNonNull(inventory);
    }

    /** {@inheritDoc} Returns empty when Inventory has no such movement for the entity. */
    @Override
    public Optional<ProductionIssueSnapshot> issueMovement(Actor actor, long entityId, long movementId) {
        InventoryMovement movement;
        try {
            movement = inventory.movement(actor, entityId, movementId);
        } catch (IllegalArgumentException notFound) {
            return Optional.empty();
        }
        if (movement.entityId() != entityId) {
            return Optional.empty();
        }
        return Optional.of(new ProductionIssueSnapshot(movement.id(), movement.entityId(), movement.reference(),
                movement.sourceType(), movement.sourceReference(), movement.movementDate(), movement.status(),
                movement.description(), movement.lines().stream().map(InventoryProductionIssueEvidence::line)
                .toList()));
    }

    /** {@inheritDoc} Returns empty when Inventory has no event with the exact entity, source, and Workflow identity. */
    @Override
    public Optional<ProductionWipDispositionSnapshot> wipDispositionEvent(Actor actor, long entityId,
                                                                          long workflowEventId,
                                                                          long issueMovementId,
                                                                          int issueLineNumber) {
        InventoryWipDispositionEvent event;
        try {
            event = inventory.wipDispositionEvent(actor, entityId, workflowEventId, issueMovementId,
                    issueLineNumber);
        } catch (IllegalArgumentException notFound) {
            return Optional.empty();
        }
        return Optional.of(new ProductionWipDispositionSnapshot(event.entityId(), event.issueMovementId(),
                event.issueLineNumber(), event.workflowEventId(), event.sequence(),
                ProductionWipDispositionKind.valueOf(event.kind().name()), event.quantity(),
                event.allocatedSourceCost(), ProductionWipDispositionOutcome.valueOf(event.outcome().name()),
                event.movementId(), event.requestHash()));
    }

    private static ProductionIssueLineSnapshot line(InventoryMovementLine line) {
        return new ProductionIssueLineSnapshot(line.lineNumber(), line.skuId(), line.sku(), line.unitCode(),
                line.fromBinId(), line.fromBinCode(), line.toBinId(), line.toBinCode(), line.batchCode(),
                line.serialCode(), line.quantity(), line.unitCost(), line.extendedCost());
    }
}
