// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Price and ordered, received, returned and cancelled quantity snapshots. */
public record PurchaseOrderLine(int lineNumber, long skuId, String skuCode, String description,
                                BigDecimal orderedQuantity, BigDecimal receivedQuantity,
                                BigDecimal returnedQuantity, BigDecimal cancelledQuantity,
                                String unitCode, BigDecimal unitPrice, BigDecimal landedCostEstimate) {
    /** Returns the still-open order quantity. */
    public BigDecimal outstandingQuantity() {
        return orderedQuantity.subtract(receivedQuantity).subtract(cancelledQuantity).max(BigDecimal.ZERO);
    }
}
