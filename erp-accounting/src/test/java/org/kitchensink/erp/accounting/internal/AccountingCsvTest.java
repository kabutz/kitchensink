// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.StatementRow;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies deterministic accounting CSV records and spreadsheet-safe text fields. */
class AccountingCsvTest {
    /** Keeps account row order, exact amounts and quoted formula-like text in the trial balance. */
    @Test
    void trialBalanceEscapesTextAndWritesExactOrderedTotals() {
        List<TrialBalanceRow> rows = List.of(
                new TrialBalanceRow(3, "1000", "Cash", AccountType.ASSET,
                        amount("12.34"), amount("0.00"), amount("12.34"), amount("0.00")),
                new TrialBalanceRow(4, "4000", " \t=HYPERLINK(\"https://example.invalid\")",
                        AccountType.REVENUE, amount("0.00"), amount("12.34"), amount("0.00"), amount("12.34")));

        String csv = AccountingCsv.trialBalance(7, "EUR", LocalDate.of(2030, 6, 15), rows);

        assertEquals("rowType,entityId,currency,asOf,accountId,accountCode,accountName,accountType,"
                        + "debitTotal,creditTotal,debitBalance,creditBalance\r\n"
                        + "ACCOUNT,7,\"EUR\",\"2030-06-15\",3,\"1000\",\"Cash\",\"ASSET\","
                        + "12.34,0.00,12.34,0.00\r\n"
                        + "ACCOUNT,7,\"EUR\",\"2030-06-15\",4,\"4000\",\"' \t=HYPERLINK(\"\""
                        + "https://example.invalid\"\")\",\"REVENUE\",0.00,12.34,0.00,12.34\r\n"
                        + "TOTAL,7,\"EUR\",\"2030-06-15\",,,\"Totals\",,12.34,12.34,12.34,12.34\r\n",
                csv);
    }

    /** Distinguishes the balance-sheet reconciliation residual from P&amp;L net income. */
    @Test
    void statementExportsQuoteTextAndNameTheReconciliationTotal() {
        FinancialStatement report = new FinancialStatement(7, "EUR", null, LocalDate.of(2030, 6, 30),
                List.of(new StatementRow(9, "6000", "Meals, \"travel\"", amount("-12.50"))), amount("0.00"));

        String balanceSheet = AccountingCsv.statement(report, true);
        String profitAndLoss = AccountingCsv.statement(report, false);

        assertEquals("rowType,entityId,currency,startsOn,endsOn,accountId,accountCode,accountName,amount\r\n"
                        + "ROW,7,\"EUR\",\"\",\"2030-06-30\",9,\"6000\",\"Meals, \"\"travel\"\"\",-12.50\r\n"
                        + "BALANCE_CHECK,7,\"EUR\",\"\",\"2030-06-30\",,,\"Balance check\",0.00\r\n",
                balanceSheet);
        assertTrue(profitAndLoss.endsWith(
                "NET_RESULT,7,\"EUR\",\"\",\"2030-06-30\",,,\"Net income\",0.00\r\n"));
    }

    private static BigDecimal amount(String value) {
        return new BigDecimal(value);
    }
}