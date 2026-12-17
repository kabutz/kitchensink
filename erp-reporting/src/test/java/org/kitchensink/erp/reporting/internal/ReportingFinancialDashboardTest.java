// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Verifies the reporting contract against the owning modules and H2 ledger. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class ReportingFinancialDashboardTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private ReportingService reporting;
    @Autowired private PlatformService platform;
    @Autowired private AccountingService accounting;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ReportingTestSupportConfiguration.SnapshotGate snapshotGate;

    @Test
    void preservesZeroActivityEntityCurrencyDatesAndSourceRows() {
        LegalEntity entity = createEntity("USD");
        createLedger(entity);

        FinancialDashboard dashboard = reporting.financialDashboard(ADMIN, entity.id(), START, START, START);

        assertEquals(entity, dashboard.entity());
        assertEquals(START, dashboard.startsOn());
        assertEquals(START, dashboard.endsOn());
        assertEquals(START, dashboard.asOf());
        assertEquals(entity.id(), dashboard.profitAndLoss().entityId());
        assertEquals("USD", dashboard.profitAndLoss().currency());
        assertEquals(START, dashboard.profitAndLoss().startsOn());
        assertEquals(START, dashboard.profitAndLoss().endsOn());
        assertEquals(0, dashboard.profitAndLoss().total().compareTo(BigDecimal.ZERO));
        assertEquals(Set.of("4000", "6000"), rowCodes(dashboard.profitAndLoss()));
        assertTrue(dashboard.profitAndLoss().rows().stream()
                .allMatch(row -> row.amount().compareTo(BigDecimal.ZERO) == 0));

        assertEquals(entity.id(), dashboard.balanceSheet().entityId());
        assertEquals("USD", dashboard.balanceSheet().currency());
        assertNull(dashboard.balanceSheet().startsOn());
        assertEquals(START, dashboard.balanceSheet().endsOn());
        assertEquals(0, dashboard.balanceSheet().total().compareTo(BigDecimal.ZERO));
        assertEquals(Set.of("1000", "3000", "CURRENT-RESULT"), rowCodes(dashboard.balanceSheet()));
        assertTrue(dashboard.balanceSheet().rows().stream()
                .allMatch(row -> row.amount().compareTo(BigDecimal.ZERO) == 0));
    }

    @Test
    void preservesSelectedPeriodAndCumulativeBalanceSheetSemantics() {
        LegalEntity entity = createEntity("GBP");
        Ledger ledger = createLedger(entity);
        LocalDate prior = LocalDate.of(2030, 1, 15);
        LocalDate after = START.plusDays(1);

        post(entity, ledger, "BEFORE", prior,
                line(ledger.cash(), "40.00", "0", "Opening cash"),
                line(ledger.revenue(), "0", "40.00", "Prior income"));
        post(entity, ledger, "SALE", START,
                line(ledger.cash(), "300.00", "0", "Selected-period cash"),
                line(ledger.revenue(), "0", "300.00", "Selected-period income"));
        post(entity, ledger, "EXPENSE", START,
                line(ledger.expense(), "50.00", "0", "Selected-period expense"),
                line(ledger.cash(), "0", "50.00", "Expense payment"));
        post(entity, ledger, "ASOF", START,
                line(ledger.cash(), "100.00", "0", "As-of asset"),
                line(ledger.equity(), "0", "100.00", "As-of equity"));
        post(entity, ledger, "AFTER", after,
                line(ledger.cash(), "100.00", "0", "Later asset"),
                line(ledger.equity(), "0", "100.00", "Later equity"));

        FinancialDashboard dashboard = reporting.financialDashboard(ADMIN, entity.id(), START, START, START);

        assertEquals("GBP", dashboard.entity().currency());
        assertEquals("GBP", dashboard.profitAndLoss().currency());
        assertEquals("GBP", dashboard.balanceSheet().currency());
        assertEquals(new BigDecimal("250.00"), dashboard.profitAndLoss().total());
        assertEquals(new BigDecimal("300.00"), statementRow(dashboard.profitAndLoss(), "4000").amount());
        assertEquals(new BigDecimal("-50.00"), statementRow(dashboard.profitAndLoss(), "6000").amount());
        assertEquals(new BigDecimal("390.00"), statementRow(dashboard.balanceSheet(), "1000").amount());
        assertEquals(new BigDecimal("290.00"), statementRow(dashboard.balanceSheet(), "CURRENT-RESULT").amount());
        assertEquals(0, dashboard.balanceSheet().total().compareTo(BigDecimal.ZERO));
        assertEquals(accounting.profitAndLoss(ADMIN, entity.id(), START, START), dashboard.profitAndLoss());
        assertEquals(accounting.balanceSheet(ADMIN, entity.id(), START), dashboard.balanceSheet());
    }

    @Test
    void rejectsInvalidDatesWithoutWritingOrAuditing() {
        LegalEntity entity = createEntity("EUR");
        long auditsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);

        assertThrows(IllegalArgumentException.class,
                () -> reporting.financialDashboard(ADMIN, entity.id(), null, START, START));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.financialDashboard(ADMIN, entity.id(), START, null, START));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.financialDashboard(ADMIN, entity.id(), START, START, null));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.financialDashboard(ADMIN, entity.id(), START.plusDays(1), START, START));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.financialDashboard(ADMIN, entity.id(), START, START.plusDays(1), START));

        assertEquals(auditsBefore, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class));
    }

    @Test
    void enforcesViewerEntityAccessBeforeReturningStatements() {
        LegalEntity allowed = createEntity("EUR");
        LegalEntity denied = createEntity("USD");
        platform.setViewerEntityAccess(ADMIN, allowed.id(), true);
        platform.setViewerEntityAccess(ADMIN, denied.id(), false);

        assertEquals(allowed, reporting.financialDashboard(VIEWER, allowed.id(), START, START, START).entity());
        assertThrows(SecurityException.class,
                () -> reporting.financialDashboard(VIEWER, denied.id(), START, START, START));
    }

    @Test
    void keepsBothStatementsOnOneReadOnlyRepeatableReadSnapshot() throws Exception {
        LegalEntity entity = createEntity("EUR");
        Ledger ledger = createLedger(entity);
        snapshotGate.arm();

        try (var executor = Executors.newSingleThreadExecutor()) {
            var posting = executor.submit(() -> {
                try {
                    if (!snapshotGate.awaitReportRead()) {
                        throw new IllegalStateException("Reporting did not complete its first statement in time.");
                    }
                    accounting.postBalanced(ADMIN, entity.id(), "SNAPSHOT-POST", "REPORTING-TEST", "SNAPSHOT-POST",
                            START, "Concurrent income", List.of(line(ledger.cash(), "100.00", "0", "Cash"),
                                    line(ledger.revenue(), "0", "100.00", "Income")));
                } finally {
                    snapshotGate.releaseAfterPosting();
                }
            });

            TransactionTemplate ambientTransaction = new TransactionTemplate(transactionManager);
            ambientTransaction.setIsolationLevel(Connection.TRANSACTION_READ_COMMITTED);
            FinancialDashboard dashboard = ambientTransaction.execute(status ->
                    reporting.financialDashboard(ADMIN, entity.id(), START, START, START));
            posting.get(10, TimeUnit.SECONDS);
            assertTrue(snapshotGate.readOnly());
            assertEquals(snapshotGate.repeatableReadIsolation(), snapshotGate.isolation());
            assertEquals(0, dashboard.profitAndLoss().total().compareTo(BigDecimal.ZERO));
            assertEquals(0, statementRow(dashboard.balanceSheet(), "CURRENT-RESULT").amount()
                    .compareTo(BigDecimal.ZERO));
        }
    }

    private LegalEntity createEntity(String currency) {
        String code = "REPORT-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Reporting test " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private Ledger createLedger(LegalEntity entity) {
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-REPORT-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                accounting.createAccount(ADMIN, entity.id(), "3000", "Equity", AccountType.EQUITY, null),
                accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE, null),
                accounting.createAccount(ADMIN, entity.id(), "6000", "Expense", AccountType.EXPENSE, null));
    }

    private void post(LegalEntity entity, Ledger ledger, String reference, LocalDate date,
                      JournalLineRequest... lines) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "REPORTING-TEST", reference,
                date, reference, List.of(lines));
    }

    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    private static Set<String> rowCodes(FinancialStatement statement) {
        return statement.rows().stream().map(row -> row.accountCode()).collect(java.util.stream.Collectors.toSet());
    }

    private static org.kitchensink.erp.accounting.api.StatementRow statementRow(FinancialStatement statement,
                                                                                 String code) {
        return statement.rows().stream().filter(row -> row.accountCode().equals(code)).findFirst().orElseThrow();
    }

    private record Ledger(long cash, long equity, long revenue, long expense) {}
}