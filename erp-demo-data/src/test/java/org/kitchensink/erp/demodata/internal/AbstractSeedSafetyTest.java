// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceTicketService;

import static org.junit.jupiter.api.Assertions.*;

/** File-H2 replay, failure recovery, size/date conflict, concurrency and restart regressions; sizes set by subclasses. */
abstract class AbstractSeedSafetyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    private static final String FLYWAY_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/risk/db/migration,classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration,"
            + "classpath:META-INF/kitchensink/quality/db/migration,"
            + "classpath:META-INF/kitchensink/demodata/db/migration";

    @TempDir
    Path temporary;

    /** @return the size under test */
    abstract DemoProfile profile();

    /** @return a different size, used to provoke a conflict */
    abstract DemoProfile conflicting();

    /** @return SKU count the size creates */
    abstract int skus();

    /** @return CRM account count (customers plus suppliers) the size creates */
    abstract int accounts();

    /** A failure in the completion audit leaves the load FAILED, never complete, and a retry completes it. */
    @Test
    void failedCompletionAuditIsNotCompleteAndRetryFinishesWithoutDuplicates() throws Exception {
        Path database = database("audit-failure");
        try (var context = application(database).run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            PlatformService platform = context.getBean(PlatformService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            int entityCount = platform.legalEntities(ADMIN).size();
            jdbc.execute("ALTER TABLE organization_audit ADD CONSTRAINT ck_test_seed_audit_failure "
                    + "CHECK (description NOT LIKE 'Completed fictional demo load%')");

            assertThrows(DataIntegrityViolationException.class,
                    () -> demo.seed(ADMIN, profile(), DATE));

            assertTrue(demo.current(ADMIN).isEmpty());
            assertEquals(0, count(jdbc, "demo_seed_run"));
            assertEquals("FAILED", demo.progress(ADMIN).state());
            assertEquals(demo.progress(ADMIN).partCount(), demo.progress(ADMIN).partsCompleted());
            assertEquals(entityCount + 3, platform.legalEntities(ADMIN).size());

            jdbc.execute("ALTER TABLE organization_audit DROP CONSTRAINT ck_test_seed_audit_failure");
            DemoRun run = demo.seed(ADMIN, profile(), DATE);
            assertEquals(profile(), run.profile());
            assertEquals(skus(), run.skus());
            assertEquals(profile().targets().fixedAssets(), run.fixedAssets());
            assertEquals(profile().targets().subscriptions(), run.subscriptions());
            assertEquals(run.subscriptionInvoices(), run.subscriptionPayments());
            assertEquals(run.subscriptions(), count(jdbc, "subscription_contract"));
            assertEquals(run.subscriptionInvoices(), count(jdbc, "workflow_subscription_billing"));
            assertEquals(run.receivablePayments() + run.subscriptionPayments(), count(jdbc, "receivables_payment"));
            assertEquals(profile().targets().serviceTickets(), run.serviceTickets());
            assertEquals(run.serviceTickets(), count(jdbc, "service_ticket"));
            assertEquals(profile().testOnly() ? 38 : 39, run.scenarios().size());
            assertEquals(entityCount + 3, platform.legalEntities(ADMIN).size());
            assertEquals(skus(), count(jdbc, "catalog_sku"));
            assertEquals(profile().testOnly() ? 38 : 39, count(jdbc, "demo_seed_scenario"));
            assertEquals("COMPLETE", demo.progress(ADMIN).state());
            FiscalOpeningAssertions.assertOpeningData(ADMIN, run, platform,
                    context.getBean(AccountingService.class));
            PurchaseHistoryAssertions.assertHistory(ADMIN, run, platform, context.getBean(CatalogService.class),
                    context.getBean(InventoryService.class), context.getBean(ProcurementService.class),
                    context.getBean(org.kitchensink.erp.fulfillment.api.FulfillmentService.class),
                    context.getBean(ReceivablesService.class), context.getBean(PayablesService.class),
                    context.getBean(org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService.class),
                    context.getBean(AccountingService.class));
            FixedAssetHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(AssetService.class),
                    context.getBean(AccountingService.class));
            SubscriptionHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(org.kitchensink.erp.subscriptions.api.SubscriptionService.class),
                    context.getBean(org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService.class),
                    context.getBean(ReceivablesService.class), context.getBean(AccountingService.class), false);
            assertSalesHistory(run, platform, context.getBean(SalesService.class),
                    context.getBean(ReceivablesService.class), context.getBean(AccountingService.class),
                    context.getBean(CrmService.class), jdbc);
            ProjectHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(org.kitchensink.erp.projects.api.ProjectsService.class),
                    context.getBean(org.kitchensink.erp.workforce.api.WorkforceService.class));
            ServiceTicketHistoryAssertions.assertHistory(ADMIN, run, platform,
                    context.getBean(InstalledAssetService.class), context.getBean(ServiceTicketService.class));
        }
    }

    /** Exact Small replay survives conflicts, application-context shutdown, and restart. */
    @Test
    void smallSeedReplayRejectsChangedProfileAndDateAcrossRestart() throws Exception {
        Path database = database("small-restart");
        DemoRun run;
        try (var initial = application(database).run()) {
            DemoDataService demo = initial.getBean(DemoDataService.class);
            JdbcTemplate jdbc = initial.getBean(JdbcTemplate.class);
            PlatformService platform = initial.getBean(PlatformService.class);
            AccountingService accounting = initial.getBean(AccountingService.class);
            run = demo.seed(ADMIN, profile(), DATE);
            assertEquals(run, demo.seed(ADMIN, profile(), DATE));
            assertEquals(run.subscriptionPayments(), count(jdbc, "receivables_payment")
                    - run.receivablePayments());
            assertEquals(profile().targets().fixedAssets(), run.fixedAssets());
            assertEquals(profile().targets().subscriptions(), run.subscriptions());
            assertEquals(profile().testOnly() ? 0 : run.subscriptionInvoices(), run.subscriptionPayments());
            assertEquals(run.subscriptions(), count(jdbc, "subscription_contract"));
            assertEquals(run.subscriptionInvoices(), count(jdbc, "workflow_subscription_billing"));
            FiscalOpeningAssertions.assertOpeningData(ADMIN, run, platform, accounting);
            FixedAssetHistoryAssertions.assertHistory(ADMIN, run, platform,
                    initial.getBean(AssetService.class), accounting);
            assertSalesHistory(run, platform, initial.getBean(SalesService.class),
                    initial.getBean(ReceivablesService.class), accounting, initial.getBean(CrmService.class), jdbc);
            ProjectHistoryAssertions.assertHistory(ADMIN, run, platform,
                    initial.getBean(org.kitchensink.erp.projects.api.ProjectsService.class),
                    initial.getBean(org.kitchensink.erp.workforce.api.WorkforceService.class));
            assertEquals(skus(), count(jdbc, "catalog_sku"));
            assertEquals(profile().testOnly() ? 38 : 39, count(jdbc, "demo_seed_scenario"));

            assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, conflicting(), DATE));
            assertThrows(IllegalArgumentException.class,
                    () -> demo.seed(ADMIN, profile(), DATE.plusDays(1)));
            assertEquals(run, demo.current(ADMIN).orElseThrow());
            assertEquals(skus(), count(jdbc, "catalog_sku"));
            assertEquals(profile().testOnly() ? 38 : 39, count(jdbc, "demo_seed_scenario"));
        }

        try (var restarted = application(database).run()) {
            DemoDataService demo = restarted.getBean(DemoDataService.class);
            JdbcTemplate jdbc = restarted.getBean(JdbcTemplate.class);
            assertEquals(run, demo.current(ADMIN).orElseThrow());
            assertEquals(run, demo.seed(ADMIN, profile(), DATE));
            FiscalOpeningAssertions.assertOpeningData(ADMIN, run, restarted.getBean(PlatformService.class),
                    restarted.getBean(AccountingService.class));
            FixedAssetHistoryAssertions.assertHistory(ADMIN, run, restarted.getBean(PlatformService.class),
                    restarted.getBean(AssetService.class),
                    restarted.getBean(AccountingService.class));
            assertSalesHistory(run, restarted.getBean(PlatformService.class), restarted.getBean(SalesService.class),
                    restarted.getBean(ReceivablesService.class), restarted.getBean(AccountingService.class),
                    restarted.getBean(CrmService.class), jdbc);
            ProjectHistoryAssertions.assertHistory(ADMIN, run, restarted.getBean(PlatformService.class),
                    restarted.getBean(org.kitchensink.erp.projects.api.ProjectsService.class),
                    restarted.getBean(org.kitchensink.erp.workforce.api.WorkforceService.class));
            assertEquals(skus(), count(jdbc, "catalog_sku"));
            assertEquals(profile().testOnly() ? 38 : 39, count(jdbc, "demo_seed_scenario"));
        }
    }

    /** Two simultaneous Small requests against one file database return one manifest and one recipe. */
    @Test
    void concurrentSmallSeedRequestsReturnSameFileDatabaseManifest() throws Exception {
        Path database = database("small-concurrent");
        try (var context = application(database).run()) {
            DemoDataService demo = context.getBean(DemoDataService.class);
            JdbcTemplate jdbc = context.getBean(JdbcTemplate.class);
            PlatformService platform = context.getBean(PlatformService.class);
            int entityCount = platform.legalEntities(ADMIN).size();
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            Callable<DemoRun> seed = () -> {
                ready.countDown();
                assertTrue(start.await(10, TimeUnit.SECONDS));
                return demo.seed(ADMIN, profile(), DATE);
            };
            try (var pool = Executors.newFixedThreadPool(2)) {
                var first = pool.submit(seed);
                var second = pool.submit(seed);
                assertTrue(ready.await(10, TimeUnit.SECONDS));
                start.countDown();
                DemoRun run = first.get(300, TimeUnit.SECONDS);
                assertEquals(run, second.get(300, TimeUnit.SECONDS));
                assertEquals(profile(), run.profile());
                assertEquals(profile().targets().fixedAssets(), run.fixedAssets());
                assertEquals(run.subscriptionInvoices(), run.subscriptionPayments());
                assertEquals(entityCount + 3, platform.legalEntities(ADMIN).size());
                assertEquals(run.receivablePayments() + run.subscriptionPayments(),
                        count(jdbc, "receivables_payment"));
                FiscalOpeningAssertions.assertOpeningData(ADMIN, run, platform,
                        context.getBean(AccountingService.class));
                FixedAssetHistoryAssertions.assertHistory(ADMIN, run, platform,
                        context.getBean(AssetService.class),
                        context.getBean(AccountingService.class));
                assertSalesHistory(run, platform, context.getBean(SalesService.class),
                        context.getBean(ReceivablesService.class), context.getBean(AccountingService.class),
                        context.getBean(CrmService.class), jdbc);
                ProjectHistoryAssertions.assertHistory(ADMIN, run, platform,
                        context.getBean(org.kitchensink.erp.projects.api.ProjectsService.class),
                        context.getBean(org.kitchensink.erp.workforce.api.WorkforceService.class));
                assertEquals(skus(), count(jdbc, "catalog_sku"));
                assertEquals(accounts(), count(jdbc, "crm_account"));
                assertEquals(run.movements(), count(jdbc, "inventory_movement"));
                assertEquals(21, count(jdbc, "quotation_quote"));
                assertEquals(run.salesOrders(), count(jdbc, "sales_order"));
                assertEquals(profile().testOnly() ? 38 : 39, count(jdbc, "demo_seed_scenario"));
                assertEquals(1, count(jdbc, "demo_seed_run"));
            }
        }
    }

    private Path database(String name) throws Exception {
        Path file = temporary.resolve(name).resolve("kitchensink");
        Files.createDirectories(file.getParent());
        return file;
    }

    private static SpringApplicationBuilder application(Path database) {
        String url = "jdbc:h2:file:" + database.toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000";
        return new SpringApplicationBuilder(DemoDataTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + url,
                        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                        "spring.flyway.locations=" + FLYWAY_LOCATIONS,
                        "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true");
    }

    private static int count(JdbcTemplate jdbc, String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
    }

    private void assertSalesHistory(DemoRun run, PlatformService platform, SalesService sales,
                                    ReceivablesService receivables, AccountingService accounting,
                                    CrmService crm, JdbcTemplate jdbc) {
        DemoDataTestAssertions.assertB2bSalesOrderDates(ADMIN, run, platform, sales);
        var counts = DemoDataTestAssertions.salesOrderCountsByCompany(ADMIN, platform, sales);
        assertEquals(DemoDataTestAssertions.expectedSalesOrderCounts(run.profile()), counts);
        int total = counts.values().stream().flatMap(map -> map.values().stream()).mapToInt(Integer::intValue).sum();
        assertEquals(run.salesOrders(), total);
        var invoices = DemoDataTestAssertions.countsByCompany(jdbc, "receivables_invoice");
        var payments = DemoDataTestAssertions.countsByCompany(jdbc, "receivables_payment");
        assertEquals(DemoDataTestAssertions.expectedReceivableInvoiceCounts(ADMIN, run, platform, receivables),
                invoices);
        assertEquals(run.receivableInvoices() + run.subscriptionInvoices(),
                invoices.values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(run.receivablePayments() + run.subscriptionPayments(),
                payments.values().stream().mapToInt(Integer::intValue).sum());
        DemoDataTestAssertions.assertReceivableAging(ADMIN, run, platform, receivables, accounting);
        DemoDataTestAssertions.assertMonthlyB2bRevenue(ADMIN, run, platform, receivables);
        if (!run.profile().testOnly()) {
            DemoDataTestAssertions.assertWholesaleLatePayer(ADMIN, platform, crm, receivables, run.endDate());
        }
    }
}