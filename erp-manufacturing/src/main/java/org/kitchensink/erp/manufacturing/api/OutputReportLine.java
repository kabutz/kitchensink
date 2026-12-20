// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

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
 */
public record OutputReportLine(int lineNumber, long skuId, String skuCode, String unitCode, BigDecimal quantity,
                               OutputDisposition disposition, List<OutputReportInputAllocation> inputAllocations,
                               List<OutputReportReceiptLink> receipts) {
    /** Creates a validated immutable output-line snapshot. */
    public OutputReportLine {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(disposition, "disposition");
        Objects.requireNonNull(inputAllocations, "inputAllocations");
        Objects.requireNonNull(receipts, "receipts");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        inputAllocations = List.copyOf(inputAllocations);
        receipts = List.copyOf(receipts);
        if (lineNumber < 1 || skuId < 1 || skuCode.isBlank() || skuCode.length() > 40 || unitCode.length() > 12
                || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Persisted output-report line is invalid");
        }
    }
}