// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * Supplier invoice line against one PO line.
 * Tax is exclusive; {@code taxCategoryCode} resolves a Pricing tax rule as of the invoice date.
 * Optional receipt identifiers document a preferred source and allocate one receipt when a line
 * has no explicit allocation list. Explicit allocations allow one invoice line to span receipts.
 */
public record PayableInvoiceLineRequest(int purchaseOrderLineNumber, BigDecimal quantity,
                                        BigDecimal unitPrice, String taxCategoryCode,
                                        Long receiptId, Integer receiptLineNumber,
                                        List<PayableInvoiceReceiptAllocationRequest> receiptAllocations) {
    /** Copies allocation requests and keeps older six-argument construction source-compatible. */
    public PayableInvoiceLineRequest {
        receiptAllocations = List.copyOf(receiptAllocations == null ? List.of() : receiptAllocations);
    }

    /** Creates a line using the original optional single-receipt reference. */
    public PayableInvoiceLineRequest(int purchaseOrderLineNumber, BigDecimal quantity,
                                     BigDecimal unitPrice, String taxCategoryCode,
                                     Long receiptId, Integer receiptLineNumber) {
        this(purchaseOrderLineNumber, quantity, unitPrice, taxCategoryCode,
                receiptId, receiptLineNumber, List.of());
    }
}
