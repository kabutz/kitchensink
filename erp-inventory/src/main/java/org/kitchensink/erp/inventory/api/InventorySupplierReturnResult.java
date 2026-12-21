// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable physical Inventory evidence for a supplier return and its original FIFO source layers. */
public record InventorySupplierReturnResult(long entityId, long supplierReturnId, long inventoryReceiptId,
                                            int receiptLineNumber, long movementId, BigDecimal quantity,
                                            BigDecimal extendedCost, LocalDate returnedOn,
                                            List<InventorySupplierReturnAllocation> allocations) {
    /** Validates and snapshots one persisted supplier-return result. */
    public InventorySupplierReturnResult {
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(extendedCost, "extendedCost");
        Objects.requireNonNull(returnedOn, "returnedOn");
        Objects.requireNonNull(allocations, "allocations");
        allocations = List.copyOf(allocations);
        if (entityId < 1 || supplierReturnId < 1 || inventoryReceiptId < 1 || receiptLineNumber < 1
                || movementId < 1 || quantity.signum() <= 0 || quantity.scale() > 6
                || extendedCost.signum() < 0 || extendedCost.scale() > 2 || allocations.isEmpty()) {
            throw new IllegalArgumentException("Inventory supplier-return result is invalid.");
        }
    }
}