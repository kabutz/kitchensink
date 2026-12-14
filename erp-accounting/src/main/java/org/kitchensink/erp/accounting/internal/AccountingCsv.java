// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;

/**
 * Renders existing ledger report results as deterministic CSV, without querying or posting data.
 * Text is quoted, embedded quotes doubled, and formula-like text prefixed with an apostrophe.
 * Trusted numeric amounts retain their exact source precision and signs; records end in CRLF.
 */
public final class AccountingCsv {
    /** Prevents construction of this stateless report renderer. */
    private AccountingCsv() {}

    /**
     * Renders posted trial-balance rows and four exact column totals in the source row order.
     * @param entityId selected legal entity
     * @param currency entity functional currency
     * @param asOf inclusive posting-date cutoff
     * @param rows authorized Accounting report rows
     * @return CSV with one ACCOUNT record per row and a distinct TOTAL record
     */
    public static String trialBalance(long entityId, String currency, LocalDate asOf,
                                      List<TrialBalanceRow> rows) {
        StringBuilder csv = new StringBuilder("rowType,entityId,currency,asOf,accountId,accountCode,"
                + "accountName,accountType,debitTotal,creditTotal,debitBalance,creditBalance\r\n");
        BigDecimal debit = new BigDecimal("0.00");
        BigDecimal credit = new BigDecimal("0.00");
        BigDecimal debitBalance = new BigDecimal("0.00");
        BigDecimal creditBalance = new BigDecimal("0.00");
        for (TrialBalanceRow row : rows) {
            record(csv, "ACCOUNT", Long.toString(entityId), text(currency), text(asOf.toString()),
                    Long.toString(row.accountId()), text(row.accountCode()), text(row.accountName()),
                    text(row.type().name()), row.debitTotal().toPlainString(), row.creditTotal().toPlainString(),
                    row.debitBalance().toPlainString(), row.creditBalance().toPlainString());
            debit = debit.add(row.debitTotal());
            credit = credit.add(row.creditTotal());
            debitBalance = debitBalance.add(row.debitBalance());
            creditBalance = creditBalance.add(row.creditBalance());
        }
        record(csv, "TOTAL", Long.toString(entityId), text(currency), text(asOf.toString()),
                "", "", text("Totals"), "", debit.toPlainString(), credit.toPlainString(),
                debitBalance.toPlainString(), creditBalance.toPlainString());
        return csv.toString();
    }

    /**
     * Renders a P&amp;L or balance sheet without reinterpreting its signed amounts or total.
     * @param report authorized Accounting statement
     * @param balanceSheet whether the total is a balance-check residual rather than net income
     * @return source rows followed by a NET_RESULT or BALANCE_CHECK record
     */
    public static String statement(FinancialStatement report, boolean balanceSheet) {
        StringBuilder csv = new StringBuilder("rowType,entityId,currency,startsOn,endsOn,accountId,"
                + "accountCode,accountName,amount\r\n");
        String start = text(report.startsOn() == null ? "" : report.startsOn().toString());
        String end = text(report.endsOn().toString());
        for (var row : report.rows()) {
            record(csv, "ROW", Long.toString(report.entityId()), text(report.currency()), start, end,
                    Long.toString(row.accountId()), text(row.accountCode()), text(row.accountName()),
                    row.amount().toPlainString());
        }
        record(csv, balanceSheet ? "BALANCE_CHECK" : "NET_RESULT", Long.toString(report.entityId()),
                text(report.currency()), start, end, "", "", text(balanceSheet ? "Balance check" : "Net income"),
                report.total().toPlainString());
        return csv.toString();
    }

    /**
     * Quotes literal text while preventing spreadsheet formula interpretation, including after
     * leading whitespace/control characters or a byte-order mark. Numeric fields bypass this method.
     * @param value source text, with null represented as an empty cell
     * @return an escaped quoted cell
     */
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

    /**
     * Appends already escaped text cells and trusted numeric/record-type cells.
     * @param csv destination report
     * @param cells encoded cells in the declared header order
     */
    private static void record(StringBuilder csv, String... cells) {
        csv.append(String.join(",", cells)).append("\r\n");
    }
}
