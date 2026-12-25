// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;

/** Durable Workflow, Inventory, and journal evidence for one explicit WIP material return.
 *
 * @param entityId owning legal entity
 * @param workflowEventId immutable Workflow return event identifier
 * @param eventKind immutable Workflow event kind
 * @param sourceWorkflowEventId original source event retaining work-order and run provenance
 * @param workOrderId originating Manufacturing work order
 * @param productionRunId originating Manufacturing production run
 * @param materialLineNumber originating frozen work-order material line
 * @param request canonical persisted request values
 * @param inventoryDisposition authoritative Inventory quantity, cost, outcome, and movement evidence
 * @param journalId posted WIP journal, or {@code null} for a proven zero-cent return
 * @param recordedAt Workflow event persistence instant
 */
public record WipMaterialReturnResult(long entityId, long workflowEventId, String eventKind,
                                      long sourceWorkflowEventId, long workOrderId, long productionRunId,
                                      int materialLineNumber,
                                      WipMaterialReturnRequest request,
                                      InventoryWipDispositionEvent inventoryDisposition,
                                      Long journalId, Instant recordedAt) {
    /** The persisted event kind for this immutable return command. */
    public static final String EVENT_KIND = "WIP_MATERIAL_RETURN";
    /** Validates that all persisted owner evidence belongs to this exact return request. */
    public WipMaterialReturnResult {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(inventoryDisposition, "inventoryDisposition");
        Objects.requireNonNull(recordedAt, "recordedAt");
        if (entityId < 1 || workflowEventId < 1 || sourceWorkflowEventId < 1 || workOrderId < 1
                || !EVENT_KIND.equals(eventKind)
                || productionRunId < 1 || materialLineNumber < 1
                || inventoryDisposition.entityId() != entityId
                || inventoryDisposition.workflowEventId() != workflowEventId
                || inventoryDisposition.issueMovementId() != request.issueMovementId()
                || inventoryDisposition.issueLineNumber() != request.issueLineNumber()
                || inventoryDisposition.movementId() == null || inventoryDisposition.movementId() < 1
                || inventoryDisposition.kind() != InventoryWipDispositionKind.RETURN
                || inventoryDisposition.quantity().compareTo(request.baseQuantity()) != 0
                || (request.restockable()
                && inventoryDisposition.outcome() != InventoryWipDispositionOutcome.RESTOCKED)
                || (!request.restockable()
                && inventoryDisposition.outcome() != InventoryWipDispositionOutcome.SCRAPPED)
                || (inventoryDisposition.allocatedSourceCost().signum() == 0) != (journalId == null)
                || (journalId != null && journalId < 1)) {
            throw new IllegalArgumentException("WIP material return result does not match its persisted evidence.");
        }
    }

    /** Returns the Inventory-allocated WIP source cost, never a caller-provided amount. */
    public BigDecimal allocatedSourceCost() {
        return inventoryDisposition.allocatedSourceCost();
    }
}