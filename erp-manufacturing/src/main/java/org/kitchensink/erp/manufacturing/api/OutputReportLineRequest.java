// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** One requested good, scrap, or rework quantity and its explicit genealogy links.
 *
 * @param skuId finished Catalog SKU identity, checked against the frozen work order
 * @param unitCode captured Catalog base unit, checked against the frozen work order
 * @param quantity exact output quantity in the base unit
 * @param disposition output disposition
 * @param inputAllocations exact source run lines and quantities attributed to this output line
 * @param receipts posted Inventory receipt lines supplied by Workflow, if already available
 * @param operationCostShares explicit operation-cost shares assigned to this output line
 * @param producedIdentity caller-supplied produced lot, expiry and serial identities
 */
public record OutputReportLineRequest(long skuId, String unitCode, BigDecimal quantity,
                                      OutputDisposition disposition,
                                      List<OutputReportInputAllocationRequest> inputAllocations,
                                      List<OutputReportReceiptRequest> receipts,
                                      List<OutputOperationCostShareRequest> operationCostShares,
                                      OutputTrackingIdentityRequest producedIdentity) {
    private static final Comparator<OutputReportInputAllocationRequest> INPUT_ORDER = Comparator
            .comparingLong(OutputReportInputAllocationRequest::movementId)
            .thenComparingInt(OutputReportInputAllocationRequest::movementLineNumber)
            .thenComparingLong(OutputReportInputAllocationRequest::productionRunId)
            .thenComparingInt(OutputReportInputAllocationRequest::productionRunLineNumber);
    private static final Comparator<OutputReportReceiptRequest> RECEIPT_ORDER = Comparator
            .comparingLong(OutputReportReceiptRequest::movementId)
            .thenComparingInt(OutputReportReceiptRequest::movementLineNumber);
    private static final Comparator<OutputOperationCostShareRequest> COST_SHARE_ORDER = Comparator
            .comparingLong(OutputOperationCostShareRequest::allocationId);

    /** Validates and snapshots the request links in stable source-identity order. */
    public OutputReportLineRequest {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(disposition, "disposition");
        Objects.requireNonNull(inputAllocations, "inputAllocations");
        Objects.requireNonNull(receipts, "receipts");
        Objects.requireNonNull(operationCostShares, "operationCostShares");
        Objects.requireNonNull(producedIdentity, "producedIdentity");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        inputAllocations = List.copyOf(inputAllocations).stream().sorted(INPUT_ORDER).toList();
        receipts = List.copyOf(receipts).stream().sorted(RECEIPT_ORDER).toList();
        operationCostShares = List.copyOf(operationCostShares).stream().sorted(COST_SHARE_ORDER).toList();
        if (skuId < 1 || unitCode.length() > 12 || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Output-report line is invalid");
        }
        Set<String> inputIdentities = new HashSet<>();
        for (OutputReportInputAllocationRequest allocation : inputAllocations) {
            String identity = allocation.productionRunId() + ":" + allocation.productionRunLineNumber();
            if (!inputIdentities.add(identity)) {
                throw new IllegalArgumentException("An input run line can appear only once per output line");
            }
        }
        Set<String> receiptIdentities = new HashSet<>();
        for (OutputReportReceiptRequest receipt : receipts) {
            String identity = receipt.movementId() + ":" + receipt.movementLineNumber();
            if (!receiptIdentities.add(identity)) {
                throw new IllegalArgumentException("A receipt movement line can appear only once per output line");
            }
        }
        Set<Long> operationAllocationIds = new HashSet<>();
        for (OutputOperationCostShareRequest share : operationCostShares) {
            if (!operationAllocationIds.add(share.allocationId())) {
                throw new IllegalArgumentException("An operation allocation can appear only once per output line");
            }
        }
    }

    /** Preserves the original request shape for existing callers without accepted-output evidence. */
    public OutputReportLineRequest(long skuId, String unitCode, BigDecimal quantity, OutputDisposition disposition,
                                   List<OutputReportInputAllocationRequest> inputAllocations,
                                   List<OutputReportReceiptRequest> receipts) {
        this(skuId, unitCode, quantity, disposition, inputAllocations, receipts, List.of(),
                OutputTrackingIdentityRequest.empty());
    }
}