// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.treasury.api.BankReconciliation;
import org.kitchensink.erp.treasury.api.StatementLineStatus;
import org.kitchensink.erp.treasury.api.TreasuryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks signed credit cash balances in the bank reconciliation report. */
@SpringBootTest(classes = TreasuryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:treasury_qa_cash_reconciliation;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration"
})
@Transactional
@Rollback
class TreasuryQaCashBookBalanceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private TreasuryService treasury;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;

    /** A credit balance in mapped CASH is a negative book balance, not zero. */
    @Test
    void reconciliationReportsCashOverdraftAsNegativeBookBalance() {
        platform.createFiscalPeriod(ADMIN, 1, "QA-FY30", LocalDate.of(2030, 1, 1),
                LocalDate.of(2030, 12, 31));
        long bankId = treasury.createBankAccount(ADMIN, 1, "QA-OVERDRAFT", "QA Overdraft", "EUR",
                "SIM00QAOVERDRAFT000000001");
        long cashId = accounting.requireMappedAccount(ADMIN, 1, AccountRole.CASH).id();
        long expenseId = accounting.requireMappedAccount(ADMIN, 1, AccountRole.EXPENSE).id();
        accounting.postBalanced(ADMIN, 1, "QA-OVERDRAFT-JOURNAL", "QA-OVERDRAFT",
                "QA-OVERDRAFT-JOURNAL", DATE, "Cash account overdraft",
                List.of(new JournalLineRequest(expenseId, new BigDecimal("50.00"), new BigDecimal("0.00"),
                                null, "Expense funded by overdraft"),
                        new JournalLineRequest(cashId, new BigDecimal("0.00"), new BigDecimal("50.00"),
                                null, "Overdraft cash credit")));

        TrialBalanceRow cash = accounting.trialBalance(ADMIN, 1, DATE).stream()
                .filter(row -> row.accountId() == cashId)
                .findFirst().orElseThrow();
        assertEquals(0, cash.debitBalance().compareTo(new BigDecimal("0.00")));
        assertEquals(0, cash.creditBalance().compareTo(new BigDecimal("50.00")));

        String statementCsv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2030-06-15,2030-06-15,10.00,EUR,Customer,QA-IN,QA-OVERDRAFT-IN
                2030-06-15,2030-06-15,-10.00,EUR,Bank,QA-OUT,QA-OVERDRAFT-OUT
                """;
        treasury.importStatement(ADMIN, 1, bankId, "QA-OVERDRAFT-STATEMENT", DATE,
                new BigDecimal("50.00"), new BigDecimal("50.00"), statementCsv,
                "QA-OVERDRAFT-STATEMENT-KEY");

        BankReconciliation report = treasury.reconcileReport(VIEWER, 1, bankId, DATE);

        assertEquals(new BigDecimal("50.00"), report.statementBalance());
        assertEquals(new BigDecimal("-50.00"), report.bookBalance());
        assertEquals(new BigDecimal("100.00"), report.difference());
        assertEquals(2, report.unmatchedStatementLines().size());
        assertTrue(report.unmatchedStatementLines().stream()
                .allMatch(line -> line.status() == StatementLineStatus.UNMATCHED));
    }
}