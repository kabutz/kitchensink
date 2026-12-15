// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Illustrative P&amp;L sensitivity of open FX AR/AP to a percent shock. */
public record FxSensitivity(long entityId, LocalDate asOf, String functionalCurrency,
                            BigDecimal shockPercent, BigDecimal openForeignArFunctional,
                            BigDecimal openForeignApFunctional, BigDecimal pnlSensitivity,
                            boolean missingFx, List<String> missingFxCurrencies,
                            String note) {
    /** Defensively copies missing FX currencies. */
    public FxSensitivity {
        missingFxCurrencies = List.copyOf(missingFxCurrencies);
    }
}
