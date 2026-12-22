// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Posted purchase-order invoice and credit net amounts grouped by one currency.
 * @param currency ISO currency code from the posted Payables documents
 * @param postedInvoiceCount count of eligible invoices in the selected interval
 * @param postedInvoiceNetAmount net amount of those invoices
 * @param postedCreditCount count of eligible credits in the selected interval
 * @param postedCreditNetAmount net amount of those credits
 */
public record ProcurementSpendCurrencyTotal(String currency, long postedInvoiceCount,
                                            BigDecimal postedInvoiceNetAmount, long postedCreditCount,
                                            BigDecimal postedCreditNetAmount) {
    /** Validates one currency total without rounding its source amounts.
     * @throws NullPointerException if a currency or amount is missing
     * @throws IllegalArgumentException if counts, currency, or source amounts are invalid
     */
    public ProcurementSpendCurrencyTotal {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(postedInvoiceNetAmount, "postedInvoiceNetAmount");
        Objects.requireNonNull(postedCreditNetAmount, "postedCreditNetAmount");
        if (!currency.matches("[A-Z]{3}") || postedInvoiceCount < 0 || postedCreditCount < 0
                || postedInvoiceNetAmount.signum() < 0 || postedCreditNetAmount.signum() < 0) {
            throw new IllegalArgumentException("Procurement spend currency totals are invalid.");
        }
    }

    /** Returns signed invoice net less credit net; a credit-only period remains negative.
     * @return the net document-date spend in {@link #currency()}
     */
    public BigDecimal netSpend() {
        return postedInvoiceNetAmount.subtract(postedCreditNetAmount);
    }
}