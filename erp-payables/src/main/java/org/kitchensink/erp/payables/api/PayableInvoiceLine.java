// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.util.List;

/** Immutable supplier invoice line with PO snapshots, receipt allocations and match flags. */
public record PayableInvoiceLine(int lineNumber, int purchaseOrderLineNumber, Long receiptId,
                                 Integer receiptLineNumber, Long skuId, String skuCode,
                                 String description, String unitCode, BigDecimal quantity,
                                 BigDecimal invoiceUnitPrice, BigDecimal poUnitPrice,
                                 String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                                 BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                                 PayableMatchStatus matchStatus, String matchReason,
                                 BigDecimal quantityVariance, BigDecimal priceVarianceAmount,
                                 BigDecimal matchedQuantity, BigDecimal creditedQuantity,
                                 List<PayableInvoiceReceiptAllocation> receiptAllocations) {
    /** Copies receipt allocation snapshots and retains the original constructor for callers. */
    public PayableInvoiceLine {
        receiptAllocations = List.copyOf(receiptAllocations == null ? List.of() : receiptAllocations);
    }

    /** Creates a line without receipt-allocation snapshots. */
    public PayableInvoiceLine(int lineNumber, int purchaseOrderLineNumber, Long receiptId,
                              Integer receiptLineNumber, Long skuId, String skuCode,
                              String description, String unitCode, BigDecimal quantity,
                              BigDecimal invoiceUnitPrice, BigDecimal poUnitPrice,
                              String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                              BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                              PayableMatchStatus matchStatus, String matchReason,
                              BigDecimal quantityVariance, BigDecimal priceVarianceAmount,
                              BigDecimal matchedQuantity, BigDecimal creditedQuantity) {
        this(lineNumber, purchaseOrderLineNumber, receiptId, receiptLineNumber, skuId, skuCode,
                description, unitCode, quantity, invoiceUnitPrice, poUnitPrice, taxCategory, taxRate,
                taxInclusive, netAmount, taxAmount, grossAmount, matchStatus, matchReason,
                quantityVariance, priceVarianceAmount, matchedQuantity, creditedQuantity, List.of());
    }
}
