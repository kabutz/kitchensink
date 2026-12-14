// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Non-posting consolidation snapshot in group currency. */
public record ConsolidationWorksheet(long id, long ownerEntityId, String groupCurrency,
                                     LocalDate asOf, List<ConsolidationRow> rows,
                                     BigDecimal totalDebits, BigDecimal totalCredits) {
    /** Creates a defensive copy of worksheet rows. */
    public ConsolidationWorksheet {
        rows = List.copyOf(rows);
    }
}
