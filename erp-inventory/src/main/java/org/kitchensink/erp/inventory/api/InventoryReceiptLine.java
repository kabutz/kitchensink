// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Stored receipt quantity, unit, cost and tracking snapshots. */
public record InventoryReceiptLine(int lineNumber, long skuId, String sku, String productName,
                                   String unitCode, BigDecimal quantity, BigDecimal baseQuantity,
                                   BigDecimal unitCost, String lotCode, LocalDate expiresOn,
                                   List<String> serialNumbers, String memo) {
    /** Defensively copies serial identifiers. */
    public InventoryReceiptLine {
        serialNumbers = List.copyOf(serialNumbers);
    }
}
