// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.reporting.api.InventoryAgingReport;

/** Renders the authorized Risk inventory assessment without changing its source values. */
public final class InventoryAgingCsv {
    private InventoryAgingCsv() {}

    /**
     * Writes assessment totals, filter values and SKU lines as formula-safe CSV.
     * @param report authorized entity-scoped inventory aging assessment
     * @return UTF-8-ready CSV with quoted text cells and CRLF records
     */
    public static String render(InventoryAgingReport report) {
        var entity = report.entity();
        var assessment = report.assessment();
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,asOf,ageThresholdDays,"
                + "currency,totalValuation,obsoleteValue,skuId,skuCode,productName,quantity,value,"
                + "lastMovementDate,daysSinceMovement,obsolete,limitationNote\r\n");
        record(csv, "ASSESSMENT", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                text(assessment.asOf().toString()), Integer.toString(assessment.daysSinceReceipt()),
                text(entity.currency()), assessment.totalValuation().toPlainString(),
                assessment.obsoleteValue().toPlainString(), "", "", "", "", "", "", "",
                text(assessment.limitationNote()));
        for (var line : assessment.lines()) {
            record(csv, "SKU", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                    text(assessment.asOf().toString()), Integer.toString(assessment.daysSinceReceipt()),
                    text(entity.currency()), "", "", Long.toString(line.skuId()), text(line.skuCode()),
                    text(line.productName()), line.quantity().toPlainString(), line.value().toPlainString(),
                    text(line.lastMovementDate() == null ? "" : line.lastMovementDate().toString()),
                    text(line.daysSinceMovement() == null ? "Unknown" : line.daysSinceMovement().toString()),
                    Boolean.toString(line.obsolete()), "");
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