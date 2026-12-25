// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;

/** Durable immutable result of a Workflow-owned terminal production close.
 *
 * @param entityId owning legal entity
 * @param workOrderId completed Manufacturing work order
 * @param requestKey canonical entity-local retry key
 * @param completedAt persisted Manufacturing completion time
 * @param productionRunCount verified production runs
 * @param outputReportCount verified immutable output reports
 * @param returnCount verified WIP material returns
 * @param sourceMaterialCost original Inventory material cost
 * @param productionMaterialCost source cost allocated to output reports, including pending rework
 * @param returnMaterialCost source cost returned or assigned to return scrap
 * @param residualMaterialCost cost of material still physically in WIP
 * @param goodOutputCost value released for good output
 * @param scrapOutputCost value released for scrap output
 * @param pendingReworkCost material and operation value retained for rework
 * @param residualOperationCost operation cost retained outside reported output lines
 * @param finalWorkInProgressCost reconciled ending WIP value, including residual material and pending rework
 * @param completedWorkOrder immutable Manufacturing state returned by the completion operation
 */
public record ProductionCompletionResult(long entityId, long workOrderId, String requestKey, Instant completedAt,
                                         int productionRunCount, int outputReportCount, int returnCount,
                                         BigDecimal sourceMaterialCost, BigDecimal productionMaterialCost,
                                         BigDecimal returnMaterialCost,
                                         BigDecimal residualMaterialCost, BigDecimal goodOutputCost,
                                         BigDecimal scrapOutputCost, BigDecimal pendingReworkCost,
                                         BigDecimal residualOperationCost, BigDecimal finalWorkInProgressCost,
                                         WorkOrder completedWorkOrder) {
    /** Validates persisted identities and both material and final-WIP conservation equations. */
    public ProductionCompletionResult {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(completedAt, "completedAt");
        Objects.requireNonNull(sourceMaterialCost, "sourceMaterialCost");
        Objects.requireNonNull(productionMaterialCost, "productionMaterialCost");
        Objects.requireNonNull(returnMaterialCost, "returnMaterialCost");
        Objects.requireNonNull(residualMaterialCost, "residualMaterialCost");
        Objects.requireNonNull(goodOutputCost, "goodOutputCost");
        Objects.requireNonNull(scrapOutputCost, "scrapOutputCost");
        Objects.requireNonNull(pendingReworkCost, "pendingReworkCost");
        Objects.requireNonNull(residualOperationCost, "residualOperationCost");
        Objects.requireNonNull(finalWorkInProgressCost, "finalWorkInProgressCost");
        Objects.requireNonNull(completedWorkOrder, "completedWorkOrder");
        if (entityId < 1 || workOrderId < 1 || !requestKey.matches("[A-Z0-9][A-Z0-9_-]{0,19}")
                || productionRunCount < 1 || outputReportCount < 1 || returnCount < 0
                || completedWorkOrder.entityId() != entityId || completedWorkOrder.id() != workOrderId
                || completedWorkOrder.state() != WorkOrderState.COMPLETED
                || !isMoney(sourceMaterialCost) || !isMoney(productionMaterialCost)
                || !isMoney(returnMaterialCost)
                || !isMoney(residualMaterialCost) || !isMoney(goodOutputCost) || !isMoney(scrapOutputCost)
                || !isMoney(pendingReworkCost) || !isMoney(residualOperationCost)
                || !isMoney(finalWorkInProgressCost)
                || sourceMaterialCost.compareTo(productionMaterialCost.add(returnMaterialCost)
                        .add(residualMaterialCost)) != 0
                || finalWorkInProgressCost.compareTo(residualMaterialCost.add(pendingReworkCost)
                        .add(residualOperationCost)) != 0) {
            throw new IllegalArgumentException("Production completion result violates its identity or WIP totals.");
        }
    }

    private static boolean isMoney(BigDecimal value) {
        return value.signum() >= 0 && value.scale() <= 2;
    }
}