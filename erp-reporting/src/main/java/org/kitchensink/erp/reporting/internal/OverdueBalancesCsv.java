// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.util.Objects;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.risk.api.OverdueBalance;

/** Renders the authorized Risk overdue buckets and separate ledger totals as formula-safe CSV. */
public final class OverdueBalancesCsv {
    /** Prevents construction of the stateless CSV renderer. */
    private OverdueBalancesCsv() {}

    /** Writes the unchanged AR/AP bucket rows and their separate totals as CRLF-delimited CSV.
     * @param report authorized entity-scoped overdue report
     * @return UTF-8-ready CSV with quoted text cells and formula protection
     */
    public static String render(OverdueBalancesReport report) {
        Objects.requireNonNull(report, "report");
        var entity = report.entity();
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,asOf,"
                + "entityFunctionalCurrencyContext,ledger,bucketCode,bucketLabel,producerAmount,documentCount,"
                + "producerTotal,ledgerDocumentCount,limitationNote\r\n");
        record(csv, "REPORT", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                text(report.asOf().toString()), text(entity.currency()), "", "", "", "", "", "", "",
                text(report.limitationNote()));
        for (OverdueBalance balance : report.balances()) {
            record(csv, "BUCKET", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                    text(report.asOf().toString()), text(entity.currency()), text(balance.ledger()),
                    text(balance.bucketCode()), text(report.bucketLabel(balance)), balance.amount().toPlainString(),
                    Integer.toString(balance.documentCount()), "", "", text(report.limitationNote()));
        }
        recordTotal(csv, report, "AR", report.receivablesTotal(), report.receivablesDocumentCount());
        recordTotal(csv, report, "AP", report.payablesTotal(), report.payablesDocumentCount());
        return csv.toString();
    }

    private static void recordTotal(StringBuilder csv, OverdueBalancesReport report, String ledger,
                                    BigDecimal amount, long documentCount) {
        var entity = report.entity();
        record(csv, "TOTAL", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                text(report.asOf().toString()), text(entity.currency()), text(ledger), "", "", "", "",
                amount.toPlainString(), Long.toString(documentCount), text(report.limitationNote()));
    }

    static String text(String value) {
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