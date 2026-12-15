// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Supplier AP statement for an inclusive date range. */
public record SupplierStatement(long supplierId, String supplierReference, String supplierName,
                                String currency, LocalDate from, LocalDate to,
                                BigDecimal openingBalance, BigDecimal closingBalance,
                                List<SupplierStatementLine> lines) {
    /** Defensively copies statement lines. */
    public SupplierStatement {
        lines = List.copyOf(lines);
    }
}
