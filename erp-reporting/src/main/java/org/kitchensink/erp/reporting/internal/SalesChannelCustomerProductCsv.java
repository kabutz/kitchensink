// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Arrays;
import java.util.Objects;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReport;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeGroup;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceGroup;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceMetrics;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceStatus;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnGroup;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnStatus;
import org.kitchensink.erp.reporting.api.SalesReportRatio;
import org.kitchensink.erp.reporting.api.SalesReportRatioStatus;

/** Renders the selected aggregate Sales report page as formula-safe CSV. */
public final class SalesChannelCustomerProductCsv {
    private static final int COLUMN_COUNT = 45;
    private static final String HEADER = "recordType,entityId,entityCode,entityName,startsOn,endsOn,timeZone,"
            + "generatedAt,orderIntakeStatus,postedInvoiceStatus,receivedReturnStatus,currency,submittedOrderCount,"
            + "unclassifiedSubmittedOrderCount,submittedOrderNetAmount,averageSubmittedOrderNet,amendmentEventCount,"
            + "amendmentNetAmountDelta,customerCancellationEventCount,customerCancellationNetAmountDelta,"
            + "orderCancellationEventCount,orderCancellationNetAmountDelta,postedInvoiceCount,averagePostedInvoiceNet,"
            + "postedInvoiceNetAmount,postedCreditNetAmount,postedDebitNetAmount,reversalNetAmountEffect,postedNetSales,"
            + "dimension,dimensionId,reference,name,dimensionSharePercent,receivedReturnCount,unitCode,receivedQuantity,"
            + "limitationNote,cohortSnapshotWatermark,adjustmentSnapshotWatermark,receivablesSourceGeneratedAt,"
            + "fulfillmentSourceAsOf,fulfillmentReturnHighWatermark,fulfillmentHistoryHighWatermark,"
            + "submittedLineCount\r\n";

    private SalesChannelCustomerProductCsv() {}

    /** Writes full-period totals and the selected page of aggregate groups from one immutable report result.
     * @param report authorized administrator report
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String render(SalesChannelCustomerProductReport report) {
        Objects.requireNonNull(report, "report");
        var orderIntake = report.orderIntake();
        var postedInvoices = report.postedInvoiceSales();
        var receivedReturns = report.receivedReturns();
        StringBuilder csv = new StringBuilder(HEADER);
        String[] summary = base(report, "REPORT");
        summary[12] = Long.toString(orderIntake.submittedOrderCount());
        summary[13] = Long.toString(orderIntake.unclassifiedSubmittedOrderCount());
        summary[44] = Long.toString(orderIntake.currencyTotals().stream()
                .mapToLong(total -> total.metrics().submittedLineCount()).sum());
        if (postedInvoices.status() == SalesPostedInvoiceStatus.UNAVAILABLE) {
            summary[37] = text(limitation(report));
        } else {
            summary[22] = Long.toString(postedInvoices.currencyTotals().stream()
                    .mapToLong(SalesPostedInvoiceCurrencyTotal::postedInvoiceCount).sum());
        }
        if (receivedReturns.status() != SalesReceivedReturnStatus.UNAVAILABLE) {
            summary[34] = Long.toString(receivedReturns.receivedReturnCount());
        } else {
            summary[37] = text(limitation(report));
        }
        row(csv, summary);

        for (SalesOrderIntakeCurrencyTotal total : orderIntake.currencyTotals()) {
            String[] cells = base(report, "ORDER_INTAKE_CURRENCY");
            cells[11] = text(total.currency());
            cells[12] = Long.toString(total.metrics().submittedOrderCount());
            cells[13] = Long.toString(total.unclassifiedSubmittedOrderCount());
            cells[14] = total.metrics().submittedOrderNetAmount().toPlainString();
            cells[15] = ratio(total.averageSubmittedOrderNet());
            cells[16] = Long.toString(total.metrics().amendmentEventCount());
            cells[17] = total.metrics().amendmentNetAmountDelta().toPlainString();
            cells[18] = Long.toString(total.metrics().customerCancellationEventCount());
            cells[19] = total.metrics().customerCancellationNetAmountDelta().toPlainString();
            cells[20] = Long.toString(total.metrics().orderCancellationEventCount());
            cells[21] = total.metrics().orderCancellationNetAmountDelta().toPlainString();
            cells[44] = Long.toString(total.metrics().submittedLineCount());
            row(csv, cells);
        }
        for (SalesOrderIntakeGroup group : orderIntake.groups()) {
            String[] cells = base(report, "ORDER_INTAKE_GROUP");
            cells[11] = text(group.currency());
            cells[12] = Long.toString(group.metrics().submittedOrderCount());
            cells[14] = group.metrics().submittedOrderNetAmount().toPlainString();
            cells[16] = Long.toString(group.metrics().amendmentEventCount());
            cells[17] = group.metrics().amendmentNetAmountDelta().toPlainString();
            cells[18] = Long.toString(group.metrics().customerCancellationEventCount());
            cells[19] = group.metrics().customerCancellationNetAmountDelta().toPlainString();
            cells[20] = Long.toString(group.metrics().orderCancellationEventCount());
            cells[21] = group.metrics().orderCancellationNetAmountDelta().toPlainString();
            cells[29] = text(group.dimension().name());
            cells[30] = text(group.dimensionId());
            cells[31] = text(group.reference());
            cells[32] = text(group.name());
            cells[33] = ratio(group.dimensionSharePercent());
            cells[44] = Long.toString(group.metrics().submittedLineCount());
            row(csv, cells);
        }
        for (SalesPostedInvoiceCurrencyTotal total : postedInvoices.currencyTotals()) {
            String[] cells = base(report, "POSTED_INVOICE_CURRENCY");
            cells[11] = text(total.currency());
            cells[22] = Long.toString(total.postedInvoiceCount());
            cells[23] = ratio(total.averagePostedInvoiceNet());
            setPostedAmounts(cells, total.metrics());
            row(csv, cells);
        }
        for (SalesPostedInvoiceGroup group : postedInvoices.groups()) {
            String[] cells = base(report, "POSTED_INVOICE_GROUP");
            cells[11] = text(group.currency());
            setPostedAmounts(cells, group.metrics());
            cells[29] = text(group.dimension().name());
            cells[30] = text(group.dimensionId());
            cells[31] = text(group.reference());
            cells[32] = text(group.name());
            cells[33] = ratio(group.dimensionSharePercent());
            row(csv, cells);
        }
        for (SalesReceivedReturnGroup group : receivedReturns.groups()) {
            String[] cells = base(report, "RECEIVED_RETURN_GROUP");
            cells[29] = text(group.dimension().name());
            cells[30] = text(group.dimensionId());
            cells[31] = text(group.reference());
            cells[32] = text(group.name());
            cells[34] = Long.toString(group.receivedReturnCount());
            cells[35] = text(group.unitCode());
            cells[36] = group.receivedQuantity().toPlainString();
            row(csv, cells);
        }
        return csv.toString();
    }

    private static String[] base(SalesChannelCustomerProductReport report, String recordType) {
        String[] cells = new String[COLUMN_COUNT];
        Arrays.fill(cells, "");
        cells[0] = text(recordType);
        cells[1] = Long.toString(report.entityId());
        cells[2] = text(report.entityCode());
        cells[3] = text(report.entityName());
        cells[4] = text(report.startsOn().toString());
        cells[5] = text(report.endsOn().toString());
        cells[6] = text(report.timeZone().getId());
        cells[7] = text(report.generatedAt().toString());
        cells[8] = text(report.orderIntake().status().name());
        cells[9] = text(report.postedInvoiceSales().status().name());
        cells[10] = text(report.receivedReturns().status().name());
        cells[38] = Long.toString(report.orderIntake().cohortSnapshotWatermark());
        cells[39] = Long.toString(report.orderIntake().adjustmentSnapshotWatermark());
        cells[40] = report.postedInvoiceSales().sourceGeneratedAt() == null ? text("UNAVAILABLE")
                : text(report.postedInvoiceSales().sourceGeneratedAt().toString());
        cells[41] = report.receivedReturns().sourceAsOf() == null ? text("UNAVAILABLE")
                : text(report.receivedReturns().sourceAsOf().toString());
        cells[42] = report.receivedReturns().status() == SalesReceivedReturnStatus.UNAVAILABLE
                ? text("UNAVAILABLE") : Long.toString(report.receivedReturns().returnHighWatermark());
        cells[43] = report.receivedReturns().status() == SalesReceivedReturnStatus.UNAVAILABLE
                ? text("UNAVAILABLE") : Long.toString(report.receivedReturns().historyHighWatermark());
        return cells;
    }

    private static void setPostedAmounts(String[] cells, SalesPostedInvoiceMetrics metrics) {
        cells[24] = metrics.postedInvoiceNetAmount().toPlainString();
        cells[25] = metrics.postedCreditNetAmount().toPlainString();
        cells[26] = metrics.postedDebitNetAmount().toPlainString();
        cells[27] = metrics.reversalNetAmountEffect().toPlainString();
        cells[28] = metrics.postedNetSales().toPlainString();
    }

    private static String ratio(SalesReportRatio ratio) {
        return ratio.status() == SalesReportRatioStatus.CALCULATED ? ratio.value().toPlainString()
                : ratio.status().name();
    }

    private static String limitation(SalesChannelCustomerProductReport report) {
        StringBuilder note = new StringBuilder();
        if (report.postedInvoiceSales().status() == SalesPostedInvoiceStatus.UNAVAILABLE) {
            note.append("Posted Sales: ").append(report.postedInvoiceSales().limitationNote());
        }
        if (report.receivedReturns().status() == SalesReceivedReturnStatus.UNAVAILABLE) {
            if (!note.isEmpty()) note.append("; ");
            note.append("Physical returns: ").append(report.receivedReturns().limitationNote());
        }
        return note.toString();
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

    private static void row(StringBuilder csv, String[] cells) {
        if (cells.length != COLUMN_COUNT) {
            throw new IllegalArgumentException("Sales report CSV record has an invalid number of columns.");
        }
        csv.append(String.join(",", cells)).append("\r\n");
    }
}