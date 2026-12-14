// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Customer AR statement for an inclusive date range. */
public record CustomerStatement(long accountId, String accountReference, String accountName,
                                String currency, LocalDate from, LocalDate to,
                                BigDecimal openingBalance, BigDecimal closingBalance,
                                List<CustomerStatementLine> lines) {
    /** Defensively copies statement lines. */
    public CustomerStatement {
        lines = List.copyOf(lines);
    }
}
