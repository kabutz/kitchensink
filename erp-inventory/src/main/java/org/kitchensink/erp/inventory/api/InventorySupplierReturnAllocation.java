// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable value and movement-line evidence for one original FIFO layer used by a supplier return. */
public record InventorySupplierReturnAllocation(long sourceLayerId, int movementLineNumber,
                                                String batchCode, String serialCode, BigDecimal quantity,
                                                BigDecimal unitCost, BigDecimal extendedCost) {
    /** Validates one durable source-layer allocation. */
    public InventorySupplierReturnAllocation {
        Objects.requireNonNull(batchCode, "batchCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(unitCost, "unitCost");
        Objects.requireNonNull(extendedCost, "extendedCost");
        if (sourceLayerId < 1 || movementLineNumber < 1 || batchCode.isBlank()
                || quantity.signum() <= 0 || quantity.scale() > 6
                || unitCost.signum() < 0 || unitCost.scale() > 6
                || extendedCost.signum() < 0 || extendedCost.scale() > 2) {
            throw new IllegalArgumentException("Supplier-return source-layer allocation is invalid.");
        }
    }
}