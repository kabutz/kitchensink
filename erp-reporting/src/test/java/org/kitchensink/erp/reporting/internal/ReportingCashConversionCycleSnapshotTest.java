// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.PayablesPage;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.ReceivableGrossCreditSalesAggregate;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Proves ledger cutoffs and public source reads share one read-only repeatable-read snapshot. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_cash_conversion_snapshot;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.aop.proxy-target-class=false"
})
class ReportingCashConversionCycleSnapshotTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START = LocalDate.of(2032, 4, 1);
    private static final LocalDate END = LocalDate.of(2032, 4, 30);

    @Autowired private ReportingService reporting;
    @Autowired private PlatformService platform;
    @Autowired private AccountingService accounting;
    @Autowired private ReceivablesService receivables;
    @Autowired private PayablesService payables;
    @Autowired private PlatformTransactionManager transactionManager;
    @Autowired private ReportingTestSupportConfiguration.SnapshotGate snapshotGate;

    /** A concurrent opening-date posting is not visible to the second cutoff or producer reads. */
    @Test
    void keepsOpeningAndClosingBalancesOnOneReadOnlyRepeatableReadSnapshot() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalPeriod(ADMIN, entity.id(), "CCC-SNAPSHOT-FY-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        long receivablesAccount = accounting.createAccount(ADMIN, entity.id(), "1100", "Receivables",
                AccountType.ASSET, null);
        long equityAccount = accounting.createAccount(ADMIN, entity.id(), "3000", "Equity", AccountType.EQUITY, null);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.ACCOUNTS_RECEIVABLE, receivablesAccount);
        when(receivables.aggregatePostedGrossCreditSales(ADMIN, entity.id(), START, END)).thenAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertEquals(Connection.TRANSACTION_REPEATABLE_READ,
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
            return new ReceivableGrossCreditSalesAggregate(entity.id(), START, END, "EUR",
                    1, new BigDecimal("100.00"), 0, BigDecimal.ZERO);
        });
        when(payables.searchPostedPurchaseOrderSpend(ADMIN, entity.id(), START, END, 0, 100))
                .thenAnswer(invocation -> {
                    assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
                    assertEquals(Connection.TRANSACTION_REPEATABLE_READ,
                            TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
                    return new PayablesPage<>(List.of(), 0, false);
                });
        snapshotGate.arm();

        try (var executor = Executors.newSingleThreadExecutor()) {
            var posting = executor.submit(() -> {
                try {
                    if (!snapshotGate.awaitReportRead()) {
                        throw new IllegalStateException("Reporting did not complete its first balance read in time.");
                    }
                    accounting.postBalanced(ADMIN, entity.id(), "CCC-SNAPSHOT-POST", "REPORTING-TEST",
                            "CCC-SNAPSHOT-POST", START.minusDays(1), "Concurrent receivable", List.of(
                                    line(receivablesAccount, "25.00", "0.00"),
                                    line(equityAccount, "0.00", "25.00")));
                } finally {
                    snapshotGate.releaseAfterPosting();
                }
            });
            TransactionTemplate ambientTransaction = new TransactionTemplate(transactionManager);
            ambientTransaction.setIsolationLevel(Connection.TRANSACTION_READ_COMMITTED);
            var report = ambientTransaction.execute(status ->
                    reporting.cashConversionCycle(ADMIN, entity.id(), START, END));
            posting.get(10, TimeUnit.SECONDS);

            assertTrue(snapshotGate.readOnly());
            assertEquals(snapshotGate.repeatableReadIsolation(), snapshotGate.isolation());
            assertEquals(0, report.dso().openingBalance().compareTo(BigDecimal.ZERO));
            assertEquals(0, report.dso().closingBalance().compareTo(BigDecimal.ZERO));
            assertEquals(0, report.dso().daysOutstanding().compareTo(BigDecimal.ZERO));
        }
    }

    private LegalEntity createEntity() {
        String code = "CCC-SNAPSHOT";
        platform.createLegalEntity(ADMIN, code, "Cash conversion snapshot", "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private static JournalLineRequest line(long accountId, String debit, String credit) {
        return new JournalLineRequest(accountId, new BigDecimal(debit), new BigDecimal(credit), null,
                "Cash-conversion snapshot test");
    }
}