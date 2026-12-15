// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;

/** Comparable required-line commercial summary for one quote configuration. */
public record QuotationAlternative(String code, String name, BigDecimal subtotal, BigDecimal discount,
                                   BigDecimal discountPercent, BigDecimal netAmount, BigDecimal taxAmount,
                                   BigDecimal requiredTotal, BigDecimal estimatedCost, BigDecimal marginPercent) {}
