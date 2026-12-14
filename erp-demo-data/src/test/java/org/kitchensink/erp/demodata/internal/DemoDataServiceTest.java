// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.kitchensink.erp.demodata.api.*;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** DEMO-01/02/03: real fresh seed, concurrent retry, rollback recovery and operator routes. */
@SpringBootTest(properties = {
 "spring.datasource.url=jdbc:h2:mem:demo-data-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
 "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
 "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/crm/db/migration,classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/procurement/db/migration,classpath:META-INF/kitchensink/quotations/db/migration,classpath:META-INF/kitchensink/sales/db/migration,classpath:META-INF/kitchensink/projects/db/migration,classpath:META-INF/kitchensink/workforce/db/migration,classpath:META-INF/kitchensink/demodata/db/migration",
 "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class DemoDataServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2026, 1, 1);
    @Autowired DemoDataService demo;
    @Autowired PlatformService platform;
    @Autowired InventoryService inventory;
    @Autowired QuotationService quotations;
    @Autowired SalesService sales;
    @Autowired ProjectsService projects;
    @Autowired WorkforceService workforce;
    @Autowired org.kitchensink.erp.catalog.api.CatalogService catalog;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired MockMvc mvc;

    /** Exercises the same public APIs an operator invokes; no full seed loads into unrelated unit tests. */
    @Test
    void seedRollbackRecoveryConcurrentRetryAndRealPages() throws Exception {
        assertTrue(demo.current(ADMIN).isEmpty());
        assertThrows(SecurityException.class, () -> demo.seed(VIEWER, DemoProfile.SMALL, DATE));
        assertThrows(SecurityException.class, () -> demo.current(new Actor("viewer", Actor.Role.ADMIN)));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, null, DATE));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, null));
        mvc.perform(get("/demo-data")).andExpect(status().isForbidden());
        mvc.perform(get("/demo-data").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Load fictional demo data")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Standard master data")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Large stress data (5× Standard)")));
        int before = platform.legalEntities(ADMIN).size();
        // Force failure after all downstream commands succeeded; outer rollback must undo everything.
        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).execute(s -> {
            demo.seed(ADMIN, DemoProfile.SMALL, DATE);
            throw new IllegalStateException("Injected failure after seed");
        }));
        assertEquals(before, platform.legalEntities(ADMIN).size());
        assertTrue(demo.current(ADMIN).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        DemoRun run;
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            Callable<DemoRun> load = () -> {
                ready.countDown(); assertTrue(start.await(5, TimeUnit.SECONDS));
                return demo.seed(ADMIN, DemoProfile.SMALL, DATE);
            };
            var first = pool.submit(load); var second = pool.submit(load);
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            run = first.get(180, TimeUnit.SECONDS);
            assertEquals(run, second.get(180, TimeUnit.SECONDS));
        }
        assertEquals(1200, run.skus()); assertEquals(800, run.customers()); assertEquals(60, run.suppliers());
        assertEquals(26, run.scenarios().size()); assertEquals(64, run.fingerprint().length());
        assertEquals(before + 3, platform.legalEntities(ADMIN).size());
        assertEquals(1200, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku", Integer.class));
        assertEquals(860, jdbc.queryForObject("SELECT COUNT(*) FROM crm_account", Integer.class));
        assertEquals(66, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        assertEquals(30, jdbc.queryForObject("SELECT COUNT(*) FROM projects_project", Integer.class));
        assertEquals(60, jdbc.queryForObject("SELECT COUNT(*) FROM projects_task", Integer.class));
        assertEquals(3, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_team", Integer.class));
        assertEquals(30, jdbc.queryForObject("SELECT COUNT(*) FROM workforce_employee", Integer.class));
        long entity = run.scenarios().getFirst().entityId();
        var balance = inventory.searchStock(ADMIN, entity, "DEMO-SKU-00001", null, null, 0, 10).entries().getFirst();
        assertEquals(new BigDecimal("20.000000"), balance.onHand());
        assertEquals(new BigDecimal("5.000000"), balance.reserved());
        assertEquals(new BigDecimal("15.000000"), balance.available());
        assertEquals(new BigDecimal("7490.00"), inventory.valuation(ADMIN, entity, null).totalValue());
        assertEquals(100, catalog.searchChannelSkus(ADMIN, entity,
                org.kitchensink.erp.catalog.api.CatalogChannel.B2C, "", 0, 100).entries().size());
        var quotes = quotations.searchQuotes(ADMIN, entity, "DEMO-QUOTE-001", null, 0, 10);
        assertEquals(1, quotes.total());
        var quote = quotes.entries().getFirst();
        var revision = quotations.revision(ADMIN, entity, quote.id(), quote.currentRevision());
        assertEquals(QuotationStatus.DRAFT, revision.status());
        assertEquals(new BigDecimal("60.00"), revision.requiredTotal());
        var quoteLine = quotations.lines(ADMIN, entity, quote.id(), quote.currentRevision()).getFirst();
        assertEquals(0, new BigDecimal("2").compareTo(quoteLine.quantity()));
        assertEquals(new BigDecimal("50.00"), quoteLine.subtotal());
        assertEquals(new BigDecimal("10.00"), quoteLine.taxAmount());
        var submittedQuotes = quotations.searchQuotes(ADMIN, entity, "DEMO-QUOTE-REVIEW-001", null, 0, 10);
        assertEquals(1, submittedQuotes.total());
        var submittedQuote = submittedQuotes.entries().getFirst();
        assertEquals(QuotationStatus.SUBMITTED, quotations.revision(ADMIN, entity, submittedQuote.id(),
                submittedQuote.currentRevision()).status());
        assertEquals(1, quotations.history(ADMIN, entity, submittedQuote.id()).stream()
                .filter(event -> event.status() == QuotationStatus.SUBMITTED).count());
        var draftOrders = sales.searchOrders(ADMIN, entity, "DEMO-SO-001", null, 0, 10);
        assertEquals(1, draftOrders.total());
        var draftOrder = draftOrders.entries().getFirst();
        assertEquals(SalesOrderStatus.DRAFT, draftOrder.status());
        assertEquals(new BigDecimal("30.00"), draftOrder.grossAmount());
        assertEquals(0, draftOrder.lines().getFirst().reservedQuantity().compareTo(BigDecimal.ZERO));
        assertTrue(sales.reservations(ADMIN, entity, draftOrder.id()).isEmpty());
        var heldOrders = sales.searchOrders(ADMIN, entity, "DEMO-SO-CREDIT-001", null, 0, 10);
        assertEquals(1, heldOrders.total());
        var heldOrder = heldOrders.entries().getFirst();
        assertEquals(SalesOrderStatus.ON_HOLD, heldOrder.status());
        assertEquals("UNASSESSED", heldOrder.creditStatus());
        assertEquals(1, sales.holdQueue(ADMIN, entity, "DEMO-SO-CREDIT-001", 0, 10).total());
        assertTrue(sales.reservations(ADMIN, entity, heldOrder.id()).isEmpty());
        assertTrue(sales.history(ADMIN, entity, heldOrder.id()).stream()
                .anyMatch(event -> "ON_HOLD".equals(event.toStatus())));
        var projectPage = projects.searchProjects(ADMIN, entity, "DEMO-PROJECT-001", null, 0, 10);
        assertEquals(1, projectPage.entries().size());
        var project = projectPage.entries().getFirst();
        assertEquals("ACTIVE", project.status().name());
        assertEquals(new BigDecimal("1500.00"), project.budgetAmount());
        assertEquals(DATE, project.startsOn());
        assertEquals(DATE.plusDays(60), project.endsOn());
        var plannedTasks = projects.searchTasks(ADMIN, entity, project.id(), "DEMO-PROJECT-TASK", 0, 10);
        assertEquals(2, plannedTasks.entries().size());
        assertEquals(new BigDecimal("8.00"), plannedTasks.entries().getFirst().plannedHours());
        assertTrue(projects.billingPreviews(ADMIN, entity, project.id(), 0, 10).entries().isEmpty());
        assertTrue(projects.searchCostSnapshots(ADMIN, entity, project.id(), 0, 10).entries().isEmpty());
        var employees = workforce.employees(ADMIN, entity);
        assertEquals(10, employees.size());
        assertEquals("DEMO-EMP-00001", employees.getFirst().reference());
        assertEquals("EUR", employees.getFirst().currency());
        assertEquals(new BigDecimal("18.0000"), employees.getFirst().hourlyRate());
        assertTrue(employees.stream().allMatch(employee -> employee.active() && employee.annualLeaveDays() == 25));
        assertEquals(3, platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .mapToLong(e -> sales.searchOrders(ADMIN, e.id(), "DEMO-SO-001", null, 0, 10).total()).sum());
        assertEquals(3, platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .mapToLong(e -> sales.searchOrders(ADMIN, e.id(), "DEMO-SO-CREDIT-001", null, 0, 10).total()).sum());
        mvc.perform(get("/sales/orders/" + draftOrder.id()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-SO-001")));
        mvc.perform(get("/sales/orders/" + heldOrder.id()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-SO-CREDIT-001")));
        mvc.perform(get("/projects/" + project.id()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-PROJECT-001")));
        mvc.perform(get("/workforce").sessionAttr("persona", "admin").sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(
                        org.hamcrest.Matchers.containsString("DEMO-EMP-00001")));
        assertEquals(66, jdbc.queryForObject("SELECT COUNT(*) FROM inventory_movement", Integer.class));
        assertEquals(3, platform.legalEntities(ADMIN).stream().filter(e -> e.code().startsWith("DEMO-"))
                .mapToLong(e -> quotations.searchQuotes(ADMIN, e.id(), "DEMO-QUOTE-001", null, 0, 10).total()).sum());
        mvc.perform(get("/quotations/" + quote.id()).sessionAttr("persona", "admin").sessionAttr("entityId", entity))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("DEMO-QUOTE-001")));
        assertEquals(run, demo.seed(ADMIN, DemoProfile.SMALL, DATE));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.STANDARD, DATE));
        assertThrows(IllegalArgumentException.class, () -> demo.seed(ADMIN, DemoProfile.SMALL, DATE.plusDays(1)));
        mvc.perform(get("/demo-data").sessionAttr("persona", "admin"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Reserved sink demand")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Customer quotation draft")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Customer quotation awaiting review")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Customer sales-order draft")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Sales order awaiting credit review")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Customer showroom planning project")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Fictional employee directory")));
        mvc.perform(post("/demo-data").sessionAttr("persona", "admin")
                .param("profile", "SMALL").param("referenceDate", "2026-01-01"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/demo-data"));
        assertEquals(run, demo.current(ADMIN).orElseThrow());
    }
}
