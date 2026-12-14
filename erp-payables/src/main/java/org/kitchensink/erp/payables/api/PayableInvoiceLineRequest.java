// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/**
 * Supplier invoice line against one PO line.
 * Tax is exclusive; {@code taxCategoryCode} resolves a Pricing tax rule as of the invoice date.
 * Optional receipt identifiers document preferred three-way match sources.
 */
public record PayableInvoiceLineRequest(int purchaseOrderLineNumber, BigDecimal quantity,
                                        BigDecimal unitPrice, String taxCategoryCode,
                                        Long receiptId, Integer receiptLineNumber) {}
