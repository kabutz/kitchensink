// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Illustrative cash forecast built from bank openings plus open AR/AP due amounts.
 * Labelled educational; not a production cash-management model.
 */
public record CashForecast(long entityId, LocalDate from, LocalDate to, String currency,
                           BigDecimal openingBalance, BigDecimal projectedArInflows,
                           BigDecimal projectedApOutflows, BigDecimal projectedClosing,
                           String disclaimer, List<CashForecastLine> lines) {
    /** Defensively copies forecast lines. */
    public CashForecast {
        lines = List.copyOf(lines);
    }
}
