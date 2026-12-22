// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.reporting.api.ManufacturingYieldReport;

/** Renders aggregate Manufacturing yield values without exposing source-report details. */
public final class ManufacturingYieldCsv {
    private ManufacturingYieldCsv() {}

    /**
     * Writes report metadata and per-SKU/base-unit quantities and rates as formula-safe CSV.
     * @param report authorized aggregate-only Manufacturing yield report
     * @return UTF-8-ready CSV with quoted text cells and CRLF records
     */
    public static String render(ManufacturingYieldReport report) {
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,startsOn,endsOn,status,"
                + "skuId,skuCode,unitCode,goodQuantity,scrapQuantity,reworkQuantity,totalReportedQuantity,"
                + "reportedFirstPassGoodYieldPercent,reportedScrapRatePercent,reportedReworkRatePercent,"
                + "limitationNote\r\n");
        record(csv, "REPORT", Long.toString(report.entityId()), text(report.entityCode()), text(report.entityName()),
                text(report.startsOn().toString()), text(report.endsOn().toString()), report.status().name(),
                "", "", "", "", "",
                "", "", "", "", "", text(report.limitationNote()));
        for (var row : report.rows()) {
            record(csv, "SKU", Long.toString(report.entityId()), text(report.entityCode()), text(report.entityName()),
                    text(report.startsOn().toString()), text(report.endsOn().toString()), report.status().name(),
                    Long.toString(row.skuId()), text(row.skuCode()), text(row.unitCode()),
                    row.goodQuantity().toPlainString(), row.scrapQuantity().toPlainString(),
                    row.reworkQuantity().toPlainString(), row.totalReportedQuantity().toPlainString(),
                    row.reportedFirstPassGoodYieldPercent().toPlainString(),
                    row.reportedScrapRatePercent().toPlainString(), row.reportedReworkRatePercent().toPlainString(),
                    "");
        }
        return csv.toString();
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

    private static void record(StringBuilder csv, String... cells) {
        csv.append(String.join(",", cells)).append("\r\n");
    }
}