// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Inventory-owned quantity and FIFO-cost facts copied through the Manufacturing evidence port.
 *
 * @param lineNumber immutable Inventory movement line number
 * @param skuId Inventory SKU identifier
 * @param skuCode Inventory SKU-code snapshot
 * @param unitCode Catalog base-unit snapshot
 * @param fromBinId source bin identifier, when present
 * @param fromBinCode source-bin snapshot, when present
 * @param toBinId destination bin identifier, when present
 * @param toBinCode destination-bin snapshot, when present
 * @param batchCode allocated Inventory batch
 * @param serialCode allocated serial, when serial-controlled
 * @param quantity positive issued quantity in the base unit
 * @param unitCost Inventory FIFO unit-cost snapshot; Manufacturing does not calculate it
 * @param extendedCost Inventory FIFO extended-cost snapshot; Manufacturing does not calculate it
 */
public record ProductionIssueLineSnapshot(int lineNumber, long skuId, String skuCode, String unitCode,
                                          Long fromBinId, String fromBinCode, Long toBinId, String toBinCode,
                                          String batchCode, String serialCode, BigDecimal quantity,
                                          BigDecimal unitCost, BigDecimal extendedCost) {
    /** Validates and normalizes immutable values returned by Inventory. */
    public ProductionIssueLineSnapshot {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(batchCode, "batchCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCost, "unitCost");
        Objects.requireNonNull(extendedCost, "extendedCost");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        if (lineNumber < 1 || skuId < 1 || skuCode.isBlank() || skuCode.length() > 40
                || unitCode.length() > 12 || batchCode.isBlank() || batchCode.length() > 60
                || (serialCode != null && (serialCode.isBlank() || serialCode.length() > 60))
                || (fromBinId == null) != (fromBinCode == null) || (toBinId == null) != (toBinCode == null)
                || (fromBinId != null && (fromBinId < 1 || fromBinCode.isBlank() || fromBinCode.length() > 40))
                || (toBinId != null && (toBinId < 1 || toBinCode.isBlank() || toBinCode.length() > 40))
                || quantity.signum() <= 0 || unitCost.signum() < 0 || extendedCost.signum() < 0) {
            throw new IllegalArgumentException("Production issue line evidence is invalid");
        }
    }
}