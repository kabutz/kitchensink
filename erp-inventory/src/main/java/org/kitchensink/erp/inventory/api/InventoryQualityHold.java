// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * Immutable snapshot of an Inventory-owned quality hold on one bin/SKU/batch balance.
 * Quantities are base units. Holds never change on-hand stock or FIFO cost; they only
 * reduce availability until released.
 *
 * @param batchCode stored lot code for LOT stock, the serial for SERIAL stock, {@code @BULK} for BULK stock
 * @param status {@code HELD}, {@code PARTIAL} (some quantity released) or {@code RELEASED}
 * @param sourceReference opaque originating inspection reference (not a foreign key)
 */
public record InventoryQualityHold(long id, long entityId, String holdReference, long skuId, String sku,
                                   long binId, String binCode, String batchCode, String unitCode,
                                   BigDecimal originalQuantity, BigDecimal releasedQuantity,
                                   BigDecimal remainingQuantity, String status, String sourceReference,
                                   String reason, List<InventoryQualityHoldEvent> events) {
    /** Defensively copies the event history. */
    public InventoryQualityHold {
        events = List.copyOf(events);
    }
}
