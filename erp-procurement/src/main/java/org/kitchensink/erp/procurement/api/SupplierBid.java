// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Supplier bid with quoted line prices and its captured validity date. */
public record SupplierBid(long id, long rfqId, long supplierId, String supplierName,
                          String currency, LocalDate validThrough, String status,
                          BigDecimal total, List<SupplierBidLine> lines) {
    /** Copies line records defensively. */
    public SupplierBid {
        lines = List.copyOf(lines);
    }
}
