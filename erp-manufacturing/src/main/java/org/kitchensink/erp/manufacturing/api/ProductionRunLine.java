// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable planned-material link and exact Inventory line facts persisted for a production run.
 *
 * @param lineNumber one-based sequence in the run
 * @param materialLineNumber consumed line in the frozen work-order BOM snapshot
 * @param movementId verified Inventory issue movement
 * @param movementLineNumber verified Inventory movement line
 * @param skuId verified component Catalog identifier
 * @param skuCode Inventory SKU-code snapshot
 * @param unitCode verified component base unit
 * @param fromBinId Inventory source-bin identifier
 * @param fromBinCode Inventory source-bin snapshot
 * @param batchCode Inventory batch snapshot
 * @param serialCode Inventory serial snapshot, when present
 * @param quantity exact Inventory-issued base quantity
 * @param unitCost exact Inventory FIFO unit-cost evidence; not a Manufacturing calculation
 * @param extendedCost exact Inventory FIFO extended-cost evidence; not a Manufacturing calculation
 */
public record ProductionRunLine(int lineNumber, int materialLineNumber, long movementId, int movementLineNumber,
                                long skuId, String skuCode, String unitCode, long fromBinId, String fromBinCode,
                                String batchCode, String serialCode, BigDecimal quantity, BigDecimal unitCost,
                                BigDecimal extendedCost) {
    /** Validates and normalizes one immutable run-line snapshot. */
    public ProductionRunLine {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(fromBinCode, "fromBinCode");
        Objects.requireNonNull(batchCode, "batchCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCost, "unitCost");
        Objects.requireNonNull(extendedCost, "extendedCost");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        if (lineNumber < 1 || materialLineNumber < 1 || movementId < 1 || movementLineNumber < 1
                || skuId < 1 || fromBinId < 1 || skuCode.isBlank() || skuCode.length() > 40
                || unitCode.length() > 12 || fromBinCode.isBlank() || fromBinCode.length() > 40
                || batchCode.isBlank() || batchCode.length() > 60
                || (serialCode != null && (serialCode.isBlank() || serialCode.length() > 60))
                || quantity.signum() <= 0 || unitCost.signum() < 0 || extendedCost.signum() < 0) {
            throw new IllegalArgumentException("Production run line is invalid");
        }
    }
}