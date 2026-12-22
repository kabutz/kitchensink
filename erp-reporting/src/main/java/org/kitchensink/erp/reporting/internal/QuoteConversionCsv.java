// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Arrays;
import java.util.Objects;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderPage;
import org.kitchensink.erp.reporting.api.QuoteConversionOrderRow;
import org.kitchensink.erp.reporting.api.QuoteConversionReport;
import org.kitchensink.erp.reporting.api.QuoteConversionRow;

/** Renders one bounded quote-conversion report or order-detail page as formula-safe CSV. */
public final class QuoteConversionCsv {
    private static final int REPORT_COLUMNS = 26;
    private static final int ORDER_COLUMNS = 20;

    /** Prevents construction of this stateless CSV renderer. */
    private QuoteConversionCsv() {}

    /** Writes whole-cohort counts and the displayed accepted-quote page without combining currencies.
     * @param report authorized quote-conversion report page
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String render(QuoteConversionReport report) {
        Objects.requireNonNull(report, "report");
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,acceptedFrom,acceptedThrough,"
                + "asOf,generatedAt,page,size,hasNext,acceptedQuotes,maturedQuotes,convertedQuotes,immatureQuotes,"
                + "conversionRatePercent,status,quoteId,quoteReference,revision,acceptedAt,maturityAt,currency,"
                + "acceptedTotal,matured,hasOrderWithin30Days\r\n");
        String[] summary = reportRow(report, "REPORT");
        summary[11] = Long.toString(report.acceptedQuoteCount());
        summary[12] = Long.toString(report.maturedQuoteCount());
        summary[13] = Long.toString(report.convertedQuoteCount());
        summary[14] = Long.toString(report.immatureQuoteCount());
        summary[15] = report.conversionRatePercent() == null ? ""
                : report.conversionRatePercent().toPlainString();
        summary[16] = report.status().name();
        record(csv, summary, REPORT_COLUMNS);
        for (QuoteConversionRow quote : report.rows()) {
            String[] row = reportRow(report, "QUOTE");
            row[17] = Long.toString(quote.quoteId());
            row[18] = text(quote.reference());
            row[19] = Integer.toString(quote.revisionNumber());
            row[20] = quote.acceptedAt().toString();
            row[21] = quote.maturityAt().toString();
            row[22] = text(quote.currency());
            row[23] = quote.acceptedTotal().toPlainString();
            row[24] = Boolean.toString(quote.matured());
            row[25] = Boolean.toString(quote.hasOrderWithin30Days());
            record(csv, row, REPORT_COLUMNS);
        }
        return csv.toString();
    }

    /** Writes one quote's bounded linked-order page, preserving each order's own currency and amount.
     * @param page authorized quote-order detail page
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String renderOrders(QuoteConversionOrderPage page) {
        Objects.requireNonNull(page, "page");
        StringBuilder csv = new StringBuilder("recordType,entityId,quoteId,quoteReference,acceptedRevision,acceptedAt,"
                + "asOf,generatedAt,page,size,totalOrders,hasNext,orderId,orderReference,createdAt,orderDate,"
                + "status,conversionId,currency,grossAmount\r\n");
        String[] summary = orderRow(page, "QUOTE_ORDERS");
        record(csv, summary, ORDER_COLUMNS);
        for (QuoteConversionOrderRow order : page.orders()) {
            String[] row = orderRow(page, "ORDER");
            row[12] = Long.toString(order.orderId());
            row[13] = text(order.reference());
            row[14] = order.createdAt().toString();
            row[15] = order.orderDate().toString();
            row[16] = text(order.currentStatus());
            row[17] = order.conversionId() == null ? "" : Long.toString(order.conversionId());
            row[18] = text(order.currency());
            row[19] = order.grossAmount().toPlainString();
            record(csv, row, ORDER_COLUMNS);
        }
        return csv.toString();
    }

    private static String[] reportRow(QuoteConversionReport report, String type) {
        String[] row = empty(REPORT_COLUMNS);
        row[0] = text(type);
        row[1] = Long.toString(report.entity().id());
        row[2] = text(report.entity().code());
        row[3] = text(report.entity().name());
        row[4] = report.acceptedFrom().toString();
        row[5] = report.acceptedThrough().toString();
        row[6] = report.asOf().toString();
        row[7] = report.generatedAt().toString();
        row[8] = Integer.toString(report.page());
        row[9] = Integer.toString(report.size());
        row[10] = Boolean.toString(report.hasNext());
        return row;
    }

    private static String[] orderRow(QuoteConversionOrderPage page, String type) {
        String[] row = empty(ORDER_COLUMNS);
        row[0] = text(type);
        row[1] = Long.toString(page.entityId());
        row[2] = Long.toString(page.quoteId());
        row[3] = text(page.quoteReference());
        row[4] = Integer.toString(page.acceptedRevision());
        row[5] = page.acceptedAt().toString();
        row[6] = page.asOf().toString();
        row[7] = page.generatedAt().toString();
        row[8] = Integer.toString(page.page());
        row[9] = Integer.toString(page.size());
        row[10] = Long.toString(page.totalOrders());
        row[11] = Boolean.toString(page.hasNext());
        return row;
    }

    private static String[] empty(int columns) {
        String[] row = new String[columns];
        Arrays.fill(row, "");
        return row;
    }

    private static String text(String value) {
        return ProjectMarginCsv.text(value);
    }

    private static void record(StringBuilder csv, String[] cells, int expectedColumns) {
        if (cells.length != expectedColumns) {
            throw new IllegalArgumentException("Quote-conversion CSV record has an invalid number of columns.");
        }
        csv.append(String.join(",", cells)).append("\r\n");
    }
}