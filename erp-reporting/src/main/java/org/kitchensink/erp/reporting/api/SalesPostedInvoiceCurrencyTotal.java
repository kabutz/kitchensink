// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.util.Objects;

/** Full-period posted Sales document measures kept separate for one source currency.
 * @param currency ISO currency code captured by Receivables
 * @param metrics complete invoice, credit, debit and reversal amounts, independent of the displayed group page
 */
public record SalesPostedInvoiceCurrencyTotal(String currency, SalesPostedInvoiceMetrics metrics) {
    /** Validates the currency and measures.
     * @throws NullPointerException if currency or metrics are missing
     * @throws IllegalArgumentException if the currency is invalid
     */
    public SalesPostedInvoiceCurrencyTotal {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(metrics, "metrics");
        if (!currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Posted Sales invoice currency is invalid.");
        }
    }
}