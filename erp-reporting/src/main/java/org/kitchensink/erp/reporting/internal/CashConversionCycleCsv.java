// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.util.Objects;
import org.kitchensink.erp.reporting.api.CashConversionCycleReport;
import org.kitchensink.erp.reporting.api.CashConversionMetric;
import org.kitchensink.erp.reporting.api.CashConversionStatus;

/** Renders cash-conversion inputs, results, and unavailable reasons as formula-safe CSV. */
public final class CashConversionCycleCsv {
    private static final String HEADER = "recordType,entityId,entityCode,entityName,currency,startsOn,endsOn,"
            + "periodDays,measure,status,openingBalance,closingBalance,averageBalance,periodFlow,days,formula,"
            + "unavailableReason,limitationNote\r\n";

    private CashConversionCycleCsv() {}

    /** Writes one row for each component and the CCC, retaining the selected dates and source inputs.
     * @param report administrator-authorized report
     * @return CRLF-delimited CSV with formula-safe text cells
     * @throws NullPointerException if {@code report} is null
     */
    public static String render(CashConversionCycleReport report) {
        Objects.requireNonNull(report, "report");
        return HEADER
                + metricRow(report, "DSO", report.dso(), "average gross AR / gross credit sales × N")
                + metricRow(report, "DIO", report.dio(), "average mapped inventory ledger / COGS × N")
                + metricRow(report, "DPO", report.dpo(), "average gross AP / gross credit purchases × N")
                + row(report, "CCC", report.cycle().status(), null, null, null, null,
                        report.cycle().days(), "DSO + DIO - DPO", report.cycle().unavailableReason());
    }

    private static String metricRow(CashConversionCycleReport report, String name, CashConversionMetric metric,
                                    String formula) {
        return row(report, name, metric.status(), metric.openingBalance(), metric.closingBalance(),
                metric.averageBalance(), metric.periodFlow(), metric.daysOutstanding(), formula,
                metric.unavailableReason());
    }

    private static String row(CashConversionCycleReport report, String name, CashConversionStatus status,
                              BigDecimal openingBalance, BigDecimal closingBalance, BigDecimal averageBalance,
                              BigDecimal periodFlow, BigDecimal days, String formula, String unavailableReason) {
        String[] cells = {
                text("CASH_CONVERSION"), Long.toString(report.entity().id()), text(report.entity().code()),
                text(report.entity().name()), text(report.entity().currency()), text(report.startsOn().toString()),
                text(report.endsOn().toString()), Long.toString(report.periodDays()), text(name), text(status.name()),
                number(openingBalance), number(closingBalance), number(averageBalance), number(periodFlow),
                number(days), text(formula), text(unavailableReason), text(report.limitationNote())
        };
        return String.join(",", cells) + "\r\n";
    }

    private static String number(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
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