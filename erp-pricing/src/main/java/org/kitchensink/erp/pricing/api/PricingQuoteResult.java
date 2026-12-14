// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Non-posting quote snapshot with source-currency and converted totals. */
public record PricingQuoteResult(long priceBookId, String sourceCurrency, String targetCurrency,
                                 BigDecimal fxRate, LocalDate asOf, List<PricingQuoteLine> lines,
                                 BigDecimal subtotal, BigDecimal discount, BigDecimal merchandiseNet,
                                 BigDecimal merchandiseTax, BigDecimal merchandiseGross,
                                 BigDecimal shippingNet, BigDecimal shippingTax, BigDecimal shippingGross,
                                 BigDecimal total, BigDecimal targetSubtotal, BigDecimal targetDiscount,
                                 BigDecimal targetMerchandiseNet, BigDecimal targetMerchandiseTax,
                                 BigDecimal targetMerchandiseGross, BigDecimal targetShippingNet,
                                 BigDecimal targetShippingTax, BigDecimal targetShippingGross,
                                 BigDecimal targetTotal, List<String> trace) {
    /** Defensively copies lines and calculation trace. */
    public PricingQuoteResult {
        lines = List.copyOf(lines);
        trace = List.copyOf(trace);
    }
}
