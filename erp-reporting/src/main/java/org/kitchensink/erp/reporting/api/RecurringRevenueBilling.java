// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Posted Subscription invoice, no-charge, credit, and debit totals in the entity's functional currency. */
public record RecurringRevenueBilling(String currency, long postedInvoiceCount,
        BigDecimal invoiceNetAmount, BigDecimal invoiceTaxAmount, BigDecimal invoiceGrossAmount,
        long noChargeCount, LocalDate servicePeriodStart, LocalDate servicePeriodEnd,
        long postedCreditNoteCount, BigDecimal creditNoteNetAmount,
        BigDecimal creditNoteTaxAmount, BigDecimal creditNoteGrossAmount, long postedDebitNoteCount,
        BigDecimal debitNoteNetAmount, BigDecimal debitNoteTaxAmount, BigDecimal debitNoteGrossAmount,
        BigDecimal netBillingsNetAmount, BigDecimal netBillingsTaxAmount, BigDecimal netBillingsGrossAmount,
        long adjustmentsWithReversedJournalCount) {
    /** Validates count and amount values while allowing credit-only net totals to be negative. */
    public RecurringRevenueBilling {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(invoiceNetAmount, "invoiceNetAmount");
        Objects.requireNonNull(invoiceTaxAmount, "invoiceTaxAmount");
        Objects.requireNonNull(invoiceGrossAmount, "invoiceGrossAmount");
        Objects.requireNonNull(creditNoteNetAmount, "creditNoteNetAmount");
        Objects.requireNonNull(creditNoteTaxAmount, "creditNoteTaxAmount");
        Objects.requireNonNull(creditNoteGrossAmount, "creditNoteGrossAmount");
        Objects.requireNonNull(debitNoteNetAmount, "debitNoteNetAmount");
        Objects.requireNonNull(debitNoteTaxAmount, "debitNoteTaxAmount");
        Objects.requireNonNull(debitNoteGrossAmount, "debitNoteGrossAmount");
        Objects.requireNonNull(netBillingsNetAmount, "netBillingsNetAmount");
        Objects.requireNonNull(netBillingsTaxAmount, "netBillingsTaxAmount");
        Objects.requireNonNull(netBillingsGrossAmount, "netBillingsGrossAmount");
        if (postedInvoiceCount < 0 || noChargeCount < 0 || postedCreditNoteCount < 0
                || postedDebitNoteCount < 0 || adjustmentsWithReversedJournalCount < 0
                || adjustmentsWithReversedJournalCount > postedCreditNoteCount + postedDebitNoteCount
                || (servicePeriodStart == null) != (servicePeriodEnd == null)
                || servicePeriodStart != null && servicePeriodEnd.isBefore(servicePeriodStart)) {
            throw new IllegalArgumentException("Recurring billing counts must be non-negative and consistent.");
        }
    }
}