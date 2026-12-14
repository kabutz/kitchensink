// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Supplier concentration from open AP and open PO totals.
 * Herfindahl-Hirschman Index uses share fractions (0–1) squared and summed × 10000.
 */
public record SupplierConcentration(long entityId, LocalDate asOf, String functionalCurrency,
                                    BigDecimal totalOpenFunctional, BigDecimal herfindahlIndex,
                                    BigDecimal top3SharePercent, boolean missingFx,
                                    List<String> missingFxCurrencies, List<SupplierShare> shares) {
    /** Defensively copies share and FX lists. */
    public SupplierConcentration {
        missingFxCurrencies = List.copyOf(missingFxCurrencies);
        shares = List.copyOf(shares);
    }
}
