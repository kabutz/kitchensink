// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Reserved stock held against specific FIFO batches until release or issue. */
public record InventoryReservation(long id, long entityId, String reference, long skuId,
                                   String sku, String productName, BigDecimal quantity,
                                   String unitCode, LocalDate reservedOn, String status,
                                   List<InventoryReservationAllocation> allocations) {
    /** Defensively copies reservation allocations. */
    public InventoryReservation {
        allocations = List.copyOf(allocations);
    }
}
