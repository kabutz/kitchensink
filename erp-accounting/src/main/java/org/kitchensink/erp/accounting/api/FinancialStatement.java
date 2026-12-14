// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Read-only functional-currency statement with deterministic account ordering. */
public record FinancialStatement(long entityId, String currency, LocalDate startsOn,
                                 LocalDate endsOn, List<StatementRow> rows, BigDecimal total) {
    /** Creates a defensive copy of the report rows. */
    public FinancialStatement {
        rows = List.copyOf(rows);
    }
}
