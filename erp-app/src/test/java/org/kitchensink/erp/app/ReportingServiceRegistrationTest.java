// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.ReportingService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Reporting registration and behavior through the canonical named-module application. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_app_registration_test;DB_CLOSE_DELAY=-1",
        "spring.aop.proxy-target-class=false"
})
class ReportingServiceRegistrationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired
    ApplicationContext context;

    @Autowired
    ReportingService reporting;

    @Autowired
    PlatformService platform;

    @Autowired
    AccountingService accounting;

    /** The canonical application exposes the actual Reporting service from its named module. */
    @Test
    void reportingServiceLoadsFromNamedModule() {
        Module reportingModule = ReportingService.class.getModule();

        assertTrue(reportingModule.isNamed());
        assertEquals("org.kitchensink.erp.reporting", reportingModule.getName());
        assertNotNull(context.getBean(ReportingService.class));
        assertTrue(reportingModule.canRead(PlatformService.class.getModule()));
        assertTrue(reportingModule.canRead(AccountingService.class.getModule()));
        assertTrue(reportingModule.canRead(Actor.class.getModule()));
        assertFalse(reportingModule.canRead(KitchenSinkApplication.class.getModule()));
    }

    /** Source totals pass through unchanged and inaccessible entities remain denied without Workflow. */
    @Test
    void reportsSourceTotalsAndDeniesInaccessibleEntities() {
        LegalEntity entity = createEntity("EUR");
        Ledger ledger = createLedger(entity);
        post(entity, ledger, "INCOME", line(ledger.cash(), "300.00", "0", "Cash received"),
                line(ledger.revenue(), "0", "300.00", "Revenue"));
        post(entity, ledger, "EXPENSE", line(ledger.expense(), "50.00", "0", "Expense"),
                line(ledger.cash(), "0", "50.00", "Cash paid"));

        FinancialDashboard dashboard = reporting.financialDashboard(ADMIN, entity.id(), DATE, DATE, DATE);

        assertEquals(new BigDecimal("250.00"), dashboard.profitAndLoss().total());
        assertEquals(new BigDecimal("300.00"), statementAmount(dashboard, "4000"));
        assertEquals(new BigDecimal("-50.00"), statementAmount(dashboard, "6000"));
        assertEquals(0, dashboard.balanceSheet().total().compareTo(BigDecimal.ZERO));
        assertEquals(accounting.profitAndLoss(ADMIN, entity.id(), DATE, DATE), dashboard.profitAndLoss());
        assertEquals(accounting.balanceSheet(ADMIN, entity.id(), DATE), dashboard.balanceSheet());

        LegalEntity accessible = createEntity("GBP");
        LegalEntity denied = createEntity("USD");
        platform.setViewerEntityAccess(ADMIN, accessible.id(), true);
        platform.setViewerEntityAccess(ADMIN, denied.id(), false);

        assertEquals(accessible, reporting.financialDashboard(VIEWER, accessible.id(), DATE, DATE, DATE).entity());
        assertThrows(SecurityException.class,
                () -> reporting.financialDashboard(VIEWER, denied.id(), DATE, DATE, DATE));
    }

    /** Creates and resolves a unique test legal entity through the owning module. */
    private LegalEntity createEntity(String currency) {
        String code = "REPORT-APP-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Reporting app test " + code, currency);
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    /** Creates the posting period and accounts needed for source reports. */
    private Ledger createLedger(LegalEntity entity) {
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-REPORT-APP-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE, null),
                accounting.createAccount(ADMIN, entity.id(), "6000", "Expense", AccountType.EXPENSE, null));
    }

    /** Posts one source journal through the public Accounting API. */
    private void post(LegalEntity entity, Ledger ledger, String reference, JournalLineRequest... lines) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "REPORTING-APP-TEST", reference,
                DATE, reference, List.of(lines));
    }

    /** Finds the requested source row in a returned financial statement. */
    private static BigDecimal statementAmount(FinancialDashboard dashboard, String accountCode) {
        return dashboard.profitAndLoss().rows().stream()
                .filter(row -> row.accountCode().equals(accountCode))
                .findFirst().orElseThrow().amount();
    }

    /** Builds a line with exact decimal input and no cost-center dimension. */
    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    /** Account IDs used to post the scenario. */
    private record Ledger(long cash, long revenue, long expense) {
    }
}