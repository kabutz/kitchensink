// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Exact posted Sales document amounts, with linked reversal effects on their own dates.
 * @param postedInvoiceNetAmount positive posted invoice net in the invoice-date range
 * @param postedCreditNetAmount positive posted credit-note net in the credit-date range, subtracted from net sales
 * @param postedDebitNetAmount positive posted debit-note net in the debit-date range, added to net sales
 * @param reversalNetAmountEffect signed effect of linked posted reversals in the reversal-journal-date range
 * @param postedNetSales invoice net less credits plus debits plus reversal effects
 */
public record SalesPostedInvoiceMetrics(BigDecimal postedInvoiceNetAmount, BigDecimal postedCreditNetAmount,
        BigDecimal postedDebitNetAmount, BigDecimal reversalNetAmountEffect, BigDecimal postedNetSales) {
    /** Validates non-negative document components and the signed net formula.
     * @throws NullPointerException if a measure is missing
     * @throws IllegalArgumentException if a component is negative or the net formula is inconsistent
     */
    public SalesPostedInvoiceMetrics {
        Objects.requireNonNull(postedInvoiceNetAmount, "postedInvoiceNetAmount");
        Objects.requireNonNull(postedCreditNetAmount, "postedCreditNetAmount");
        Objects.requireNonNull(postedDebitNetAmount, "postedDebitNetAmount");
        Objects.requireNonNull(reversalNetAmountEffect, "reversalNetAmountEffect");
        Objects.requireNonNull(postedNetSales, "postedNetSales");
        BigDecimal expectedNetSales = postedInvoiceNetAmount.subtract(postedCreditNetAmount)
                .add(postedDebitNetAmount).add(reversalNetAmountEffect);
        if (postedInvoiceNetAmount.signum() < 0 || postedCreditNetAmount.signum() < 0
                || postedDebitNetAmount.signum() < 0 || postedNetSales.compareTo(expectedNetSales) != 0) {
            throw new IllegalArgumentException("Posted Sales invoice metrics do not reconcile.");
        }
    }
}