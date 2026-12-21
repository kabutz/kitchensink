// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/**
 * Immutable matched quantity and receipt-accrual amount allocated from one source receipt line.
 *
 * @param procurementReceiptId entity-scoped Procurement receipt identifier
 * @param receiptLineNumber immutable line number in that receipt
 * @param matchedBaseQuantity matched base-unit quantity, to six decimals
 * @param functionalCurrencySourceAmount matched receipt-time amount; null until a successful match
 */
public record PayableInvoiceReceiptAllocation(long procurementReceiptId, int receiptLineNumber,
                                              BigDecimal matchedBaseQuantity,
                                              BigDecimal functionalCurrencySourceAmount) {
    /** Validates the persisted source identity, quantity and any matched source amount. */
    public PayableInvoiceReceiptAllocation {
        if (procurementReceiptId < 1 || receiptLineNumber < 1 || matchedBaseQuantity == null
                || matchedBaseQuantity.signum() <= 0 || matchedBaseQuantity.scale() > 6
                || (functionalCurrencySourceAmount != null
                && (functionalCurrencySourceAmount.signum() < 0 || functionalCurrencySourceAmount.scale() > 2))) {
            throw new IllegalArgumentException("Persisted receipt allocation is invalid.");
        }
        matchedBaseQuantity = matchedBaseQuantity.setScale(6, java.math.RoundingMode.UNNECESSARY);
        if (functionalCurrencySourceAmount != null) {
            functionalCurrencySourceAmount = functionalCurrencySourceAmount.setScale(2,
                    java.math.RoundingMode.UNNECESSARY);
        }
    }
}