// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Gross posted customer invoice and credit-note totals for one entity and inclusive document-date range.
 *
 * @param entityId owning legal entity
 * @param fromDate inclusive first invoice or credit-note document date
 * @param toDate inclusive last invoice or credit-note document date
 * @param currency entity functional currency
 * @param postedInvoiceCount number of included posted non-disposal customer invoices
 * @param postedInvoiceGrossAmount gross amount of those invoices
 * @param postedCreditNoteCount number of included posted credit notes linked to non-disposal invoices
 * @param postedCreditNoteGrossAmount gross amount of those credit notes
 */
public record ReceivableGrossCreditSalesAggregate(long entityId, LocalDate fromDate, LocalDate toDate,
                                                  String currency, long postedInvoiceCount,
                                                  BigDecimal postedInvoiceGrossAmount,
                                                  long postedCreditNoteCount,
                                                  BigDecimal postedCreditNoteGrossAmount) {
    /**
     * Gross posted customer invoice amount less gross posted credit notes; credit-only periods can be negative.
     *
     * @return the net gross credit-sales flow for the supplied document-date range
     */
    public BigDecimal grossCreditSalesAmount() {
        return postedInvoiceGrossAmount.subtract(postedCreditNoteGrossAmount);
    }
}
