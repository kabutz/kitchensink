// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Credit-line request explicitly linked to one recorded Procurement supplier return.
 *
 * @param supplierReturnId Procurement supplier-return identifier
 * @param invoiceLineNumber posted supplier-invoice line to credit
 * @param quantity return quantity in the supplier-invoice unit
 */
public record PayableReturnCreditLineRequest(long supplierReturnId, int invoiceLineNumber, BigDecimal quantity) {
    /**
     * Validates the return, invoice-line and source-unit quantity identity.
     *
     * @throws IllegalArgumentException if the return or line identifier is invalid, or quantity is not positive
     *         with at most six fractional digits
     */
    public PayableReturnCreditLineRequest {
        if (supplierReturnId < 1 || invoiceLineNumber < 1 || quantity == null
                || quantity.signum() <= 0 || quantity.scale() > 6) {
            throw new IllegalArgumentException("Return credit requires a valid return, invoice line and quantity.");
        }
        quantity = quantity.setScale(6, RoundingMode.UNNECESSARY);
    }
}