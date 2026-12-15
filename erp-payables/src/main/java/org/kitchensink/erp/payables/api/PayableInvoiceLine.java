// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** Immutable supplier invoice line with PO snapshots and match flags. */
public record PayableInvoiceLine(int lineNumber, int purchaseOrderLineNumber, Long receiptId,
                                 Integer receiptLineNumber, Long skuId, String skuCode,
                                 String description, String unitCode, BigDecimal quantity,
                                 BigDecimal invoiceUnitPrice, BigDecimal poUnitPrice,
                                 String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                                 BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                 PayableMatchStatus matchStatus, String matchReason,
                                 BigDecimal quantityVariance, BigDecimal priceVarianceAmount,
                                 BigDecimal matchedQuantity, BigDecimal creditedQuantity) {}
