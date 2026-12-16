// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialStatement;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Verifies independent entity ledgers remain isolated in dashboard statements. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class ReportingCrossEntityIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private ReportingService reporting;
    @Autowired private PlatformService platform;
    @Autowired private AccountingService accounting;

    @Test
    void reportsDistinctValuesFromEachIndependentlyPopulatedEntity() {
        LegalEntity usd = createEntity("USD");
        LegalEntity gbp = createEntity("GBP");
        Ledger usdLedger = createLedger(usd);
        Ledger gbpLedger = createLedger(gbp);
        post(usd, "USD-OPEN", line(usdLedger.cash(), "100.00", "0", "Opening cash"),
                line(usdLedger.equity(), "0", "100.00", "Opening equity"));
        post(usd, "USD-INCOME", line(usdLedger.cash(), "40.00", "0", "Cash income"),
                line(usdLedger.revenue(), "0", "40.00", "Income"));
        post(gbp, "GBP-OPEN", line(gbpLedger.cash(), "220.00", "0", "Opening cash"),
                line(gbpLedger.equity(), "0", "220.00", "Opening equity"));
        post(gbp, "GBP-INCOME", line(gbpLedger.cash(), "75.00", "0", "Cash income"),
                line(gbpLedger.revenue(), "0", "75.00", "Income"));

        FinancialDashboard usdDashboard = reporting.financialDashboard(ADMIN, usd.id(), DATE, DATE, DATE);
        FinancialDashboard gbpDashboard = reporting.financialDashboard(ADMIN, gbp.id(), DATE, DATE, DATE);

        assertEquals(usd, usdDashboard.entity());
        assertEquals(usd.id(), usdDashboard.profitAndLoss().entityId());
        assertEquals(usd.id(), usdDashboard.balanceSheet().entityId());
        assertEquals("USD", usdDashboard.profitAndLoss().currency());
        assertEquals("USD", usdDashboard.balanceSheet().currency());
        assertEquals(new BigDecimal("40.00"), usdDashboard.profitAndLoss().total());
        assertEquals(new BigDecimal("40.00"), statementRow(usdDashboard.profitAndLoss(), "4000").amount());
        assertEquals(new BigDecimal("140.00"), statementRow(usdDashboard.balanceSheet(), "1000").amount());
        assertEquals(new BigDecimal("40.00"),
                statementRow(usdDashboard.balanceSheet(), "CURRENT-RESULT").amount());
        assertEquals(0, usdDashboard.balanceSheet().total().compareTo(BigDecimal.ZERO));

        assertEquals(gbp, gbpDashboard.entity());
        assertEquals(gbp.id(), gbpDashboard.profitAndLoss().entityId());
        assertEquals(gbp.id(), gbpDashboard.balanceSheet().entityId());
        assertEquals("GBP", gbpDashboard.profitAndLoss().currency());
        assertEquals("GBP", gbpDashboard.balanceSheet().currency());
        assertEquals(new BigDecimal("75.00"), gbpDashboard.profitAndLoss().total());
        assertEquals(new BigDecimal("75.00"), statementRow(gbpDashboard.profitAndLoss(), "4000").amount());
        assertEquals(new BigDecimal("295.00"), statementRow(gbpDashboard.balanceSheet(), "1000").amount());
        assertEquals(new BigDecimal("75.00"),
                statementRow(gbpDashboard.balanceSheet(), "CURRENT-RESULT").amount());
        assertEquals(0, gbpDashboard.balanceSheet().total().compareTo(BigDecimal.ZERO));

        assertNotEquals(usdDashboard.profitAndLoss().total(), gbpDashboard.profitAndLoss().total());
        assertNotEquals(statementRow(usdDashboard.balanceSheet(), "1000").amount(),
                statementRow(gbpDashboard.balanceSheet(), "1000").amount());
        assertEquals(accounting.profitAndLoss(ADMIN, usd.id(), DATE, DATE), usdDashboard.profitAndLoss());
        assertEquals(accounting.balanceSheet(ADMIN, usd.id(), DATE), usdDashboard.balanceSheet());
        assertEquals(accounting.profitAndLoss(ADMIN, gbp.id(), DATE, DATE), gbpDashboard.profitAndLoss());
        assertEquals(accounting.balanceSheet(ADMIN, gbp.id(), DATE), gbpDashboard.balanceSheet());
    }

    private LegalEntity createEntity(String currency) {
        String code = "REPORT-CROSS-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Cross-entity test " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private Ledger createLedger(LegalEntity entity) {
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-CROSS-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                accounting.createAccount(ADMIN, entity.id(), "3000", "Equity", AccountType.EQUITY, null),
                accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE, null));
    }

    private void post(LegalEntity entity, String reference, JournalLineRequest... lines) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "CROSS-ENTITY", reference,
                DATE, reference, List.of(lines));
    }

    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    private static org.kitchensink.erp.accounting.api.StatementRow statementRow(FinancialStatement statement,
                                                                                 String code) {
        return statement.rows().stream().filter(row -> row.accountCode().equals(code)).findFirst().orElseThrow();
    }

    private record Ledger(long cash, long equity, long revenue) {}
}