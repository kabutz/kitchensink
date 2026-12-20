// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.util.Objects;
import org.kitchensink.erp.reporting.api.ProjectMarginCurrencyTotal;
import org.kitchensink.erp.reporting.api.ProjectMarginReport;
import org.kitchensink.erp.reporting.api.ProjectMarginRow;

/** Renders the authorized current project page and per-currency estimates as formula-safe CSV. */
public final class ProjectMarginCsv {
    /** Prevents construction of the stateless CSV renderer. */
    private ProjectMarginCsv() {}

    /** Writes the same project rows and page totals used by the report view.
     * @param report authorized selected-entity project page
     * @return CRLF-delimited CSV with formula-safe text cells
     */
    public static String render(ProjectMarginReport report) {
        Objects.requireNonNull(report, "report");
        var entity = report.entity();
        String status = report.statusFilter() == null ? "ALL" : report.statusFilter().name();
        String limitationNote = "Management estimates in project currency only; no FX conversion. "
                + "Estimated margin is not accounting profit and does not post a journal.";
        StringBuilder csv = new StringBuilder("recordType,entityId,entityCode,entityName,statusFilter,page,pageSize,"
                + "hasNext,projectReference,projectName,customerName,projectStatus,currency,budgetAmount,"
                + "approvedCostAmount,budgetVariance,remainingBudget,acceptedMilestoneAmount,estimatedMargin,"
                + "limitationNote\r\n");
        record(csv, "REPORT", Long.toString(entity.id()), text(entity.code()), text(entity.name()), text(status),
                Integer.toString(report.page()), Integer.toString(report.pageSize()),
                Boolean.toString(report.hasNext()), "", "", "", "", "", "", "", "", "", "", "",
                text(limitationNote));
        for (ProjectMarginRow row : report.rows()) {
            var project = row.project();
            var summary = row.costSummary();
            record(csv, "PROJECT", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                    text(status), Integer.toString(report.page()), Integer.toString(report.pageSize()),
                    Boolean.toString(report.hasNext()), text(project.reference()), text(project.name()),
                    text(project.customerName()), text(project.status().name()), text(summary.currency()),
                    summary.budgetAmount().toPlainString(), summary.approvedCostAmount().toPlainString(),
                    summary.budgetVariance().toPlainString(), summary.remainingBudget().toPlainString(),
                    summary.acceptedMilestoneAmount().toPlainString(), summary.estimatedMargin().toPlainString(),
                    text(limitationNote));
        }
        for (ProjectMarginCurrencyTotal total : report.currencyTotals()) {
            record(csv, "CURRENCY_TOTAL", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                    text(status), Integer.toString(report.page()), Integer.toString(report.pageSize()),
                    Boolean.toString(report.hasNext()), "", "", "", "", text(total.currency()),
                    total.budgetAmount().toPlainString(), total.approvedCostAmount().toPlainString(),
                    total.budgetVariance().toPlainString(), total.remainingBudget().toPlainString(),
                    total.acceptedMilestoneAmount().toPlainString(), total.estimatedMargin().toPlainString(),
                    text(limitationNote));
        }
        return csv.toString();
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