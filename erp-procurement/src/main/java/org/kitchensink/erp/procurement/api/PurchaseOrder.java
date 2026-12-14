// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Purchase order with supplier, lifecycle, total and line history snapshots. */
public record PurchaseOrder(long id, long entityId, String reference, long supplierId,
                            String supplierName, String currency, LocalDate orderDate, String status,
                            BigDecimal total, List<PurchaseOrderLine> lines) {
    /** Copies line records defensively. */
    public PurchaseOrder {
        lines = List.copyOf(lines);
    }
}
