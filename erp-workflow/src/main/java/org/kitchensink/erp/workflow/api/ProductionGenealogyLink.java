// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;

/** One verified allocation edge from an actual Inventory issue line to a finished-output receipt line.
 *
 * @param entityId owning legal entity
 * @param workOrderId Manufacturing work order owning the report
 * @param workOrderState work-order state captured while materializing this snapshot
 * @param productionRunId actual Manufacturing component-issue run
 * @param productionRunSequenceNumber stable sequence within the work order
 * @param productionRunLineNumber actual input line in the run
 * @param outputReportId immutable Manufacturing output report
 * @param outputLineNumber good output line in the report
 * @param inputMovementId actual Inventory issue movement
 * @param inputMovementLineNumber exact input movement line
 * @param inputIdentity source SKU and exact physical tracking identity
 * @param inputQuantity report-line-level allocated source quantity in the Inventory base unit; when one output
 *                      report line maps to multiple receipt lines, this allocation is associated with each receipt
 *                      line and the snapshot is INCOMPLETE because a per-receipt allocation is not captured
 * @param inputUnitCode source Inventory base unit
 * @param outputMovementId actual Inventory finished-receipt movement
 * @param outputMovementLineNumber exact output movement line
 * @param outputIdentity finished SKU and exact physical tracking identity
 * @param outputQuantity received output quantity in the Inventory base unit
 * @param outputUnitCode output Inventory base unit
 * @param productionRunRecordedAt immutable Manufacturing run recording time
 * @param reportRecordedAt immutable Manufacturing report recording time
 */
public record ProductionGenealogyLink(long entityId, long workOrderId, WorkOrderState workOrderState,
                                      long productionRunId, int productionRunSequenceNumber,
                                      int productionRunLineNumber, long outputReportId, int outputLineNumber,
                                      long inputMovementId, int inputMovementLineNumber,
                                      ProductionLotIdentity inputIdentity, BigDecimal inputQuantity,
                                      String inputUnitCode, long outputMovementId, int outputMovementLineNumber,
                                      ProductionLotIdentity outputIdentity, BigDecimal outputQuantity,
                                      String outputUnitCode, Instant productionRunRecordedAt, Instant reportRecordedAt) {
    /** Validates and snapshots one persisted cross-owner genealogy edge. */
    public ProductionGenealogyLink {
        Objects.requireNonNull(workOrderState, "workOrderState");
        Objects.requireNonNull(inputIdentity, "inputIdentity");
        Objects.requireNonNull(inputQuantity, "inputQuantity");
        Objects.requireNonNull(inputUnitCode, "inputUnitCode");
        Objects.requireNonNull(outputIdentity, "outputIdentity");
        Objects.requireNonNull(outputQuantity, "outputQuantity");
        Objects.requireNonNull(outputUnitCode, "outputUnitCode");
        Objects.requireNonNull(productionRunRecordedAt, "productionRunRecordedAt");
        Objects.requireNonNull(reportRecordedAt, "reportRecordedAt");
        if (entityId < 1 || workOrderId < 1 || productionRunId < 1 || productionRunSequenceNumber < 1
                || productionRunLineNumber < 1 || outputReportId < 1 || outputLineNumber < 1
                || inputMovementId < 1 || inputMovementLineNumber < 1 || outputMovementId < 1
                || outputMovementLineNumber < 1 || inputIdentity.skuId() < 1 || outputIdentity.skuId() < 1
                || inputQuantity.signum() <= 0 || outputQuantity.signum() <= 0
                || inputUnitCode.isBlank() || outputUnitCode.isBlank()
                || productionRunRecordedAt.isAfter(reportRecordedAt)) {
            throw new IllegalArgumentException("Persisted production genealogy link is invalid.");
        }
    }
}