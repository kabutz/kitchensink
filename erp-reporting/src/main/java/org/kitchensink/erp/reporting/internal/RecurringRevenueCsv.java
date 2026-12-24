// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Arrays;
import java.util.Objects;
import org.kitchensink.erp.reporting.api.RecurringRevenueReport;

/** Renders the complete recurring-revenue summary as formula-safe CSV. */
public final class RecurringRevenueCsv {
    private static final int COLUMN_COUNT = 35;
    private static final String HEADER = "recordType,entityId,entityCode,entityName,currency,mrrAsOfDate,"
            + "billingFromDate,billingThroughDate,billingAsOf,generatedAt,activeContractCount,mrr,arr,"
            + "averageMrrPerActiveContract,averageStatus,postedInvoiceCount,invoiceNetAmount,invoiceTaxAmount,"
            + "invoiceGrossAmount,noChargeCount,servicePeriodStart,servicePeriodEnd,postedCreditNoteCount,"
            + "creditNoteNetAmount,creditNoteTaxAmount,creditNoteGrossAmount,postedDebitNoteCount,"
            + "debitNoteNetAmount,debitNoteTaxAmount,debitNoteGrossAmount,netBillingsNetAmount,netBillingsTaxAmount,"
            + "netBillingsGrossAmount,adjustmentsWithReversedJournalCount,limitationNote\r\n";

    private RecurringRevenueCsv() {}

    /** Writes one aggregate row with all source dates and totals.
     * @param report authorized administrator report
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String render(RecurringRevenueReport report) {
        Objects.requireNonNull(report, "report");
        String[] cells = new String[COLUMN_COUNT];
        Arrays.fill(cells, "");
        var mrr = report.mrr();
        var billings = report.billings();
        cells[0] = text("RECURRING_REVENUE");
        cells[1] = Long.toString(report.entity().id());
        cells[2] = text(report.entity().code());
        cells[3] = text(report.entity().name());
        cells[4] = text(report.entity().currency());
        cells[5] = text(report.mrrAsOfDate().toString());
        cells[6] = text(report.billingFromDate().toString());
        cells[7] = text(report.billingThroughDate().toString());
        cells[8] = text(report.billingAsOf().toString());
        cells[9] = text(report.generatedAt().toString());
        cells[10] = Long.toString(mrr.activeContractCount());
        cells[11] = mrr.monthlyRecurringRevenue().toPlainString();
        cells[12] = mrr.annualRecurringRevenue().toPlainString();
        cells[13] = mrr.averagePerActiveContract() == null
                ? text(mrr.averageStatus().name()) : mrr.averagePerActiveContract().toPlainString();
        cells[14] = text(mrr.averageStatus().name());
        cells[15] = Long.toString(billings.postedInvoiceCount());
        cells[16] = billings.invoiceNetAmount().toPlainString();
        cells[17] = billings.invoiceTaxAmount().toPlainString();
        cells[18] = billings.invoiceGrossAmount().toPlainString();
        cells[19] = Long.toString(billings.noChargeCount());
        cells[20] = billings.servicePeriodStart() == null
                ? text("NOT_APPLICABLE") : text(billings.servicePeriodStart().toString());
        cells[21] = billings.servicePeriodEnd() == null
                ? text("NOT_APPLICABLE") : text(billings.servicePeriodEnd().toString());
        cells[22] = Long.toString(billings.postedCreditNoteCount());
        cells[23] = billings.creditNoteNetAmount().toPlainString();
        cells[24] = billings.creditNoteTaxAmount().toPlainString();
        cells[25] = billings.creditNoteGrossAmount().toPlainString();
        cells[26] = Long.toString(billings.postedDebitNoteCount());
        cells[27] = billings.debitNoteNetAmount().toPlainString();
        cells[28] = billings.debitNoteTaxAmount().toPlainString();
        cells[29] = billings.debitNoteGrossAmount().toPlainString();
        cells[30] = billings.netBillingsNetAmount().toPlainString();
        cells[31] = billings.netBillingsTaxAmount().toPlainString();
        cells[32] = billings.netBillingsGrossAmount().toPlainString();
        cells[33] = Long.toString(billings.adjustmentsWithReversedJournalCount());
        cells[34] = text(report.limitationNote());
        return HEADER + String.join(",", cells) + "\r\n";
    }

    private static String text(String value) {
        String literal = value == null ? "" : value;
        int first = 0;
        while (first < literal.length() && (Character.isWhitespace(literal.charAt(first))
                || Character.isISOControl(literal.charAt(first)) || literal.charAt(first) == '\uFEFF')) {
            first++;
        }
        if ((!literal.isEmpty() && Character.isISOControl(literal.charAt(0)))
                || (first < literal.length() && "=+-@".indexOf(literal.charAt(first)) >= 0)) {
            literal = "'" + literal;
        }
        return "\"" + literal.replace("\"", "\"\"") + "\"";
    }
}