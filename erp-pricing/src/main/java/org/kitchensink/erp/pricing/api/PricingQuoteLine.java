// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.util.List;

/** Immutable line-level price, promotion, tax and currency-conversion explanation. */
public record PricingQuoteLine(long skuId, String sku, String name, BigDecimal quantity,
                               BigDecimal baseUnitPrice, BigDecimal effectiveUnitPrice,
                               BigDecimal subtotal, BigDecimal promotionDiscount, BigDecimal couponDiscount,
                               BigDecimal discount, BigDecimal netAmount, BigDecimal taxAmount,
                               BigDecimal grossAmount, String taxCategory, boolean taxInclusive,
                               String promotionCode, String couponCode, BigDecimal targetNetAmount,
                               BigDecimal targetTaxAmount, BigDecimal targetGrossAmount, List<String> trace) {
    /** Defensively copies the calculation trace. */
    public PricingQuoteLine {
        trace = List.copyOf(trace);
    }
}
