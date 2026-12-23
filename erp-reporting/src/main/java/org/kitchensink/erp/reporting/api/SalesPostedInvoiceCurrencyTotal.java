// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Full-period posted Sales document measures kept separate for one source currency.
 * @param currency ISO currency code captured by Receivables
 * @param postedInvoiceCount distinct POSTED Sales invoices by invoice date; adjustments and reversals are excluded
 * @param metrics complete invoice, credit, debit and reversal amounts, independent of the displayed group page
 */
public record SalesPostedInvoiceCurrencyTotal(String currency, long postedInvoiceCount,
        SalesPostedInvoiceMetrics metrics) {
    /** Validates the currency and measures.
     * @throws NullPointerException if currency or metrics are missing
     * @throws IllegalArgumentException if the currency is invalid
     */
    public SalesPostedInvoiceCurrencyTotal {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(metrics, "metrics");
        if (!currency.matches("[A-Z]{3}") || postedInvoiceCount < 0) {
            throw new IllegalArgumentException("Posted Sales invoice currency is invalid.");
        }
    }

    /** Preserves the original constructor when no distinct invoice count was supplied.
     * @param currency ISO currency code captured by Receivables
     * @param metrics complete posted Sales document amounts
     */
    public SalesPostedInvoiceCurrencyTotal(String currency, SalesPostedInvoiceMetrics metrics) {
        this(currency, 0, metrics);
    }

    /** Calculates invoice-only average net using the invoice-date count as its denominator.
     * @return the average rounded once to two decimals using {@link RoundingMode#HALF_UP}, or not applicable
     *         when no posted Sales invoices exist
     */
    public SalesReportRatio averagePostedInvoiceNet() {
        if (postedInvoiceCount == 0) {
            return SalesReportRatio.notApplicable();
        }
        BigDecimal average = metrics.postedInvoiceNetAmount()
                .divide(BigDecimal.valueOf(postedInvoiceCount), 2, RoundingMode.HALF_UP);
        return SalesReportRatio.calculated(average);
    }
}