// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** Immutable credit-note line against one supplier invoice line. */
public record PayableCreditLine(int lineNumber, int invoiceLineNumber, Long skuId, String skuCode,
                                String description, BigDecimal quantity, BigDecimal unitPrice,
                                String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                                BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount) {}
