// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.reporting.api.FinancialDashboard;

/** Renders the public financial dashboard statements without changing their source values. */
public final class FinancialDashboardCsv {
    private FinancialDashboardCsv() {}

    /**
     * Writes source statement rows and their exact net-result and balance-check totals.
     * @param dashboard authorized entity-scoped statements from Reporting
     * @return UTF-8-ready RFC-style CSV with formula-safe text cells and CRLF records
     */
    public static String render(FinancialDashboard dashboard) {
        StringBuilder csv = new StringBuilder("statement,entityId,entityCode,entityName,startsOn,endsOn,asOf,"
                + "currency,accountId,accountCode,accountName,amount\r\n");
        var entity = dashboard.entity();
        FinancialStatement profitAndLoss = dashboard.profitAndLoss();
        String startsOn = text(dashboard.startsOn().toString());
        String endsOn = text(dashboard.endsOn().toString());
        String asOf = text(dashboard.asOf().toString());
        for (var row : profitAndLoss.rows()) {
            record(csv, "PROFIT_AND_LOSS", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                    startsOn, endsOn, asOf, text(profitAndLoss.currency()), Long.toString(row.accountId()),
                    text(row.accountCode()), text(row.accountName()), row.amount().toPlainString());
        }
        record(csv, "NET_RESULT", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                startsOn, endsOn, asOf, text(profitAndLoss.currency()), "", "", text("Net result"),
                profitAndLoss.total().toPlainString());

        FinancialStatement balanceSheet = dashboard.balanceSheet();
        String balanceStartsOn = text(balanceSheet.startsOn() == null ? "" : balanceSheet.startsOn().toString());
        String balanceEndsOn = text(balanceSheet.endsOn().toString());
        for (var row : balanceSheet.rows()) {
            record(csv, "BALANCE_SHEET", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                    balanceStartsOn, balanceEndsOn, asOf, text(balanceSheet.currency()),
                    Long.toString(row.accountId()), text(row.accountCode()), text(row.accountName()),
                    row.amount().toPlainString());
        }
        record(csv, "BALANCE_CHECK", Long.toString(entity.id()), text(entity.code()), text(entity.name()),
                balanceStartsOn, balanceEndsOn, asOf, text(balanceSheet.currency()), "", "",
                text("Balance check (expected zero)"), balanceSheet.total().toPlainString());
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