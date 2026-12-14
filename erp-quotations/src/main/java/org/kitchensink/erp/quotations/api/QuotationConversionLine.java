// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;

/** Quote-backed eligible quantity recorded for later order orchestration. */
public record QuotationConversionLine(int lineNumber, String skuCode, BigDecimal quantity,
                                     String unitCode, BigDecimal unitPrice, BigDecimal grossAmount) {}
