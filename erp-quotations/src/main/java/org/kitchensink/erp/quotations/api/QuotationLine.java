// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;

/** Historical line snapshot priced through the Pricing public contract. */
public record QuotationLine(int lineNumber, String alternativeCode, String alternativeName,
                            long skuId, String skuCode, String description, BigDecimal quantity,
                            String unitCode, boolean optional, int estimatedLeadDays,
                            BigDecimal estimatedUnitCost, BigDecimal subtotal, BigDecimal discount,
                            BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                            String taxCategory, boolean taxInclusive) {}
