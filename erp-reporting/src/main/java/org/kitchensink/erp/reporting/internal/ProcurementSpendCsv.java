// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Arrays;
import java.util.Objects;
import org.kitchensink.erp.reporting.api.ProcurementSpendCurrencyTotal;
import org.kitchensink.erp.reporting.api.ProcurementSpendReport;
import org.kitchensink.erp.procurement.api.PurchaseReceiptSummaryGroup;

/** Renders posted PO spend and separate Procurement context as formula-safe CSV. */
public final class ProcurementSpendCsv {
    private static final int COLUMN_COUNT = 27;
    /** Prevents construction of this stateless CSV renderer. */
    private ProcurementSpendCsv() {}

    /** Writes the selected PO detail page and whole-period/current Procurement context.
     * @param report authorized report snapshot
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String render(ProcurementSpendReport report) {
        Objects.requireNonNull(report, "report");
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,fromDate,toDate,timeZone,"
                + "generatedAt,page,pageSize,hasNext,currency,supplierId,supplierName,supplierReference,"
                + "purchaseOrderId,purchaseOrderReference,invoiceCount,invoiceNetAmount,creditCount,creditNetAmount,"
                + "netSpend,quantity,amount,status,details,limitationNote\r\n");
        String[] summary = base(report, "REPORT");
        summary[11] = text(report.entity().currency());
        summary[21] = report.functionalCurrencyNetSpend().toPlainString();
        summary[24] = report.receiptStatus().name();
        summary[25] = text("PO spend groups=" + report.postedPoGroupCount()
                + "; Payables source complete; current pipeline="
                + (report.currentOpenPipelineAvailable() ? "AVAILABLE" : "UNAVAILABLE")
                + (report.receiptEvidence() == null ? "; receipt evidence=UNAVAILABLE"
                : "; receipt count=" + report.receiptEvidence().receiptCount() + "; receipt lines="
                        + report.receiptEvidence().lineCount() + "; unavailable receipt lines="
                        + report.receiptEvidence().unavailableLineCount()));
        record(csv, summary);
        for (ProcurementSpendCurrencyTotal total : report.currencyTotals()) {
            String[] row = base(report, "CURRENCY_TOTAL");
            row[11] = text(total.currency());
            row[17] = Long.toString(total.postedInvoiceCount());
            row[18] = total.postedInvoiceNetAmount().toPlainString();
            row[19] = Long.toString(total.postedCreditCount());
            row[20] = total.postedCreditNetAmount().toPlainString();
            row[21] = total.netSpend().toPlainString();
            record(csv, row);
        }
        for (var group : report.postedPoGroups()) {
            String[] row = base(report, "POSTED_PO_SPEND");
            row[11] = text(group.currency());
            row[12] = Long.toString(group.supplierId());
            row[13] = text(group.supplierName());
            row[14] = text(group.supplierReference());
            row[15] = Long.toString(group.purchaseOrderId());
            row[16] = text(group.purchaseOrderReference());
            row[17] = Long.toString(group.postedInvoiceCount());
            row[18] = group.postedInvoiceNetAmount().toPlainString();
            row[19] = Long.toString(group.postedCreditCount());
            row[20] = group.postedCreditNetAmount().toPlainString();
            row[21] = group.postedNetSpend().toPlainString();
            row[22] = Long.toString(group.invoiceLineCount());
            row[25] = text("invoiceLinesWithReceiptAllocations=" + group.invoiceLinesWithReceiptAllocations()
                    + "; invoiceLinesWithoutReceiptAllocations=" + group.invoiceLinesWithoutReceiptAllocations()
                    + "; receiptAllocationCount=" + group.receiptAllocationCount()
                    + "; allocationsWithSourceAmount=" + group.receiptAllocationsWithSourceAmount()
                    + "; allocationsWithoutSourceAmount=" + group.receiptAllocationsWithoutSourceAmount());
            record(csv, row);
        }
        for (var line : report.currentOpenPipeline()) {
            String[] row = base(report, "CURRENT_OPEN_PIPELINE");
            row[11] = text(line.currency());
            row[22] = Long.toString(line.orderCount());
            row[23] = line.remainingNet().toPlainString();
            row[24] = "CURRENT_SNAPSHOT";
            record(csv, row);
        }
        if (report.receiptEvidence() != null) {
            for (PurchaseReceiptSummaryGroup group : report.receiptEvidence().groups()) {
                String[] row = base(report, "RECEIPT_SOURCE_EVIDENCE");
                row[11] = text(group.sourceCurrency());
                row[12] = Long.toString(group.supplierId());
                row[13] = text(group.supplierName());
                row[15] = Long.toString(group.purchaseOrderId());
                row[16] = text(group.purchaseOrderReference());
                row[22] = Long.toString(group.lineCount());
                row[23] = group.sourceExtension() == null ? "" : group.sourceExtension().toPlainString();
                row[24] = group.valuationStatus().name();
                row[25] = text("receiptCount=" + group.receiptCount() + "; returnEvidenceCount="
                        + group.supplierReturns().size());
                record(csv, row);
                for (PurchaseReceiptSummaryGroup.SupplierReturnEvidence returned : group.supplierReturns()) {
                    String[] returnRow = base(report, "SUPPLIER_RETURN_EVIDENCE");
                    returnRow[11] = text(group.sourceCurrency());
                    returnRow[12] = Long.toString(group.supplierId());
                    returnRow[13] = text(group.supplierName());
                    returnRow[15] = Long.toString(group.purchaseOrderId());
                    returnRow[16] = text(group.purchaseOrderReference());
                    returnRow[22] = returned.quantity().toPlainString();
                    returnRow[24] = text(returned.status());
                    returnRow[25] = text("returnId=" + returned.supplierReturnId() + "; returnReference="
                            + returned.returnReference() + "; receiptId=" + returned.receiptId() + "; receiptReference="
                            + returned.receiptReference() + "; receiptLine=" + returned.receiptLineNumber()
                            + "; returnedOn=" + returned.returnedOn() + "; financiallyPosted="
                            + returned.financiallyPosted() + "; reversalId=" + returned.reversalId()
                            + "; reversalReference=" + returned.reversalReference() + "; reversedOn="
                            + returned.reversedOn());
                    record(csv, returnRow);
                }
            }
        }
        return csv.toString();
    }

    private static String[] base(ProcurementSpendReport report, String recordType) {
        String[] cells = new String[COLUMN_COUNT];
        Arrays.fill(cells, "");
        cells[0] = text(recordType);
        cells[1] = Long.toString(report.entity().id());
        cells[2] = text(report.entity().code());
        cells[3] = text(report.entity().name());
        cells[4] = report.fromDate().toString();
        cells[5] = report.toDate().toString();
        cells[6] = text(report.timeZone().getId());
        cells[7] = report.generatedAt().toString();
        cells[8] = Integer.toString(report.page());
        cells[9] = Integer.toString(report.pageSize());
        cells[10] = Boolean.toString(report.hasNext());
        cells[26] = text(report.limitationNote());
        return cells;
    }

    private static String text(String value) {
        return ProjectMarginCsv.text(value);
    }

    private static void record(StringBuilder csv, String[] cells) {
        if (cells.length != COLUMN_COUNT) {
            throw new IllegalArgumentException("Procurement spend CSV record has an invalid number of columns.");
        }
        csv.append(String.join(",", cells)).append("\r\n");
    }
}