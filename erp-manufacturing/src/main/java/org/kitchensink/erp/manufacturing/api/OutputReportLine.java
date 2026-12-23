// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Immutable finished-SKU quantity, disposition, input genealogy, and optional posted receipt links.
 *
 * @param lineNumber one-based position in the report
 * @param skuId finished Catalog SKU identity frozen from the work order
 * @param skuCode finished SKU snapshot frozen from the work order
 * @param unitCode finished base-unit snapshot frozen from the work order
 * @param quantity exact reported output quantity
 * @param disposition good, scrap, or rework
 * @param inputAllocations explicit links to issued production-run lines
 * @param receipts exact Inventory receipt snapshots supplied through Workflow
 * @param valueAvailability whether authoritative accepted-value evidence is complete for a good output line
 * @param acceptedValue exact accepted source value, absent when unavailable
 * @param trackingEvidence effective Catalog tracking policy and pre-receipt produced identity, absent for legacy rows
 * @param materialDispositionEvidence verified Inventory source-cost evidence for this line
 * @param operationCostShares exact operation-cost shares assigned to this line
 */
public record OutputReportLine(int lineNumber, long skuId, String skuCode, String unitCode, BigDecimal quantity,
                               OutputDisposition disposition, List<OutputReportInputAllocation> inputAllocations,
                               List<OutputReportReceiptLink> receipts, OutputValueAvailability valueAvailability,
                               Optional<AcceptedOutputValue> acceptedValue,
                               Optional<OutputTrackingEvidence> trackingEvidence,
                               List<OutputMaterialDispositionEvidence> materialDispositionEvidence,
                               List<OutputOperationCostShare> operationCostShares) {
    /** Creates a validated immutable output-line snapshot. */
    public OutputReportLine {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(disposition, "disposition");
        Objects.requireNonNull(inputAllocations, "inputAllocations");
        Objects.requireNonNull(receipts, "receipts");
        Objects.requireNonNull(valueAvailability, "valueAvailability");
        Objects.requireNonNull(acceptedValue, "acceptedValue");
        Objects.requireNonNull(trackingEvidence, "trackingEvidence");
        Objects.requireNonNull(materialDispositionEvidence, "materialDispositionEvidence");
        Objects.requireNonNull(operationCostShares, "operationCostShares");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        inputAllocations = List.copyOf(inputAllocations);
        receipts = List.copyOf(receipts);
        materialDispositionEvidence = List.copyOf(materialDispositionEvidence);
        operationCostShares = List.copyOf(operationCostShares);
        if (lineNumber < 1 || skuId < 1 || skuCode.isBlank() || skuCode.length() > 40 || unitCode.length() > 12
                || quantity.signum() <= 0
                || ((valueAvailability == OutputValueAvailability.AVAILABLE) != acceptedValue.isPresent())) {
            throw new IllegalArgumentException("Persisted output-report line is invalid");
        }
        Set<Long> workflowEventIds = new HashSet<>();
        for (OutputMaterialDispositionEvidence evidence : materialDispositionEvidence) {
            if (!workflowEventIds.add(evidence.workflowEventId())) {
                throw new IllegalArgumentException("A Workflow event can appear only once per output line");
            }
        }
        Set<Long> allocationIds = new HashSet<>();
        for (OutputOperationCostShare share : operationCostShares) {
            if (!allocationIds.add(share.allocationId())) {
                throw new IllegalArgumentException("An operation allocation can appear only once per output line");
            }
        }
    }

    /** Preserves the original immutable output-line shape for existing callers and stored rows. */
    public OutputReportLine(int lineNumber, long skuId, String skuCode, String unitCode, BigDecimal quantity,
                            OutputDisposition disposition, List<OutputReportInputAllocation> inputAllocations,
                            List<OutputReportReceiptLink> receipts) {
        this(lineNumber, skuId, skuCode, unitCode, quantity, disposition, inputAllocations, receipts,
                OutputValueAvailability.UNAVAILABLE, Optional.empty(), Optional.empty(), List.of(), List.of());
    }
}