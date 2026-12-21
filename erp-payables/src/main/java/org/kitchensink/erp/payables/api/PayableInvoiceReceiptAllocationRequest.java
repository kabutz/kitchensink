// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Identifies the receipt-line base quantity allocated to one supplier-invoice line.
 *
 * @param procurementReceiptId entity-scoped Procurement receipt identifier
 * @param receiptLineNumber immutable line number in that receipt
 * @param matchedBaseQuantity positive matched quantity in the product's base unit, to six decimals
 */
public record PayableInvoiceReceiptAllocationRequest(long procurementReceiptId, int receiptLineNumber,
                                                     BigDecimal matchedBaseQuantity) {
    /** Validates receipt identity and a positive base quantity at the supported precision. */
    public PayableInvoiceReceiptAllocationRequest {
        if (procurementReceiptId < 1 || receiptLineNumber < 1 || matchedBaseQuantity == null
                || matchedBaseQuantity.signum() <= 0 || matchedBaseQuantity.scale() > 6) {
            throw new IllegalArgumentException(
                    "Receipt allocation requires a valid receipt line and positive base quantity.");
        }
        matchedBaseQuantity = matchedBaseQuantity.setScale(6, RoundingMode.UNNECESSARY);
    }
}