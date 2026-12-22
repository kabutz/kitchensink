// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Durable Workflow mapping of one original Inventory source layer to a supplier-return movement line.
 * @param sequenceNumber one-based allocation order
 * @param sourceLayerId verified original receipt FIFO layer
 * @param movementLineNumber corresponding Inventory return movement line
 * @param batchCode original Inventory batch snapshot
 * @param serialCode returned serial identity, or {@code null} for non-serialized stock
 * @param quantity returned quantity in the SKU base unit
 * @param unitCost original FIFO unit cost
 * @param extendedCost exact original-layer value removed by this allocation
 */
public record SupplierReturnPostingAllocation(int sequenceNumber, long sourceLayerId, int movementLineNumber,
                                              String batchCode, String serialCode, BigDecimal quantity,
                                              BigDecimal unitCost, BigDecimal extendedCost) {
    /** Validates one durable source-layer allocation.
     * @throws NullPointerException if a required snapshot is missing
     * @throws IllegalArgumentException if the layer identity or value is invalid
     */
    public SupplierReturnPostingAllocation {
        Objects.requireNonNull(batchCode, "batchCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCost, "unitCost");
        Objects.requireNonNull(extendedCost, "extendedCost");
        if (sequenceNumber < 1 || sourceLayerId < 1 || movementLineNumber < 1 || batchCode.isBlank()
                || quantity.signum() <= 0 || quantity.scale() > 6 || unitCost.signum() < 0 || unitCost.scale() > 6
                || extendedCost.signum() < 0 || extendedCost.scale() > 2) {
            throw new IllegalArgumentException("Supplier-return posting allocation is invalid.");
        }
    }
}