// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.demodata.api.DemoDataService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Normal-build page flow on the test-only TINY size: permissions, size choices, load and completed manifest. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:demo-tiny-page;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=1000",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,classpath:META-INF/kitchensink/storefront/db/migration,"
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
                + "classpath:META-INF/kitchensink/demodata/db/migration",
        "spring.aop.proxy-target-class=false", "kitchensink.demo.allow-tiny=true"})
@AutoConfigureMockMvc
class DemoDataTinyPageTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    @Autowired MockMvc mvc;
    @Autowired DemoDataService demo;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformService platform;
    @Autowired SubscriptionService subscriptions;
    @Autowired SubscriptionBillingWorkflowService billing;
    @Autowired ReceivablesService receivables;
    @Autowired AccountingService accounting;
    @Autowired @Qualifier("subscriptionClock") Clock subscriptionClock;

    /** Exercises date/profile validation, persisted progress, default date and the completed summary. */
    @Test
    void pageLoadsTinyAndShowsManifest() throws Exception {
        mvc.perform(get("/demo-data")).andExpect(status().isForbidden());
        String empty = mvc.perform(get("/demo-data").sessionAttr("persona", "admin")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        LocalDate defaultEndDate = demo.defaultEndDate();
        assertTrue(empty.contains("Small (default)") && empty.contains("Load fictional demo data"));
        assertTrue(empty.contains("value=\"" + defaultEndDate + "\" max=\"" + defaultEndDate + "\""), empty);
        assertTrue(empty.contains("value=\"SMALL\" selected"), empty);
        assertFalse(empty.contains("TINY"));
        assertEquals("NOT_STARTED", demo.progress(ADMIN).state());

        var futureDate = mvc.perform(post("/demo-data").sessionAttr("persona", "admin").param("profile", "TINY")
                        .param("endDate", defaultEndDate.plusDays(1).toString()))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertEquals("The end date cannot be in the future.", futureDate.getFlashMap().get("error"));
        mvc.perform(post("/demo-data").sessionAttr("persona", "admin").param("profile", "TINY")
                        .param("endDate", "not-a-date"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/demo-data").sessionAttr("persona", "admin").param("profile", "NOT_A_SIZE")
                        .param("endDate", defaultEndDate.toString()))
                .andExpect(status().isBadRequest());
        assertTrue(demo.current(ADMIN).isEmpty());
        assertEquals("NOT_STARTED", demo.progress(ADMIN).state());

        Instant startedAt = Instant.parse(defaultEndDate + "T10:00:00Z");
        jdbc.update("INSERT INTO demo_load(id, seed_version, profile, end_date, state, started_at, updated_at) "
                        + "VALUES(1, 'loader-engine-v10', 'TINY', ?, 'IN_PROGRESS', ?, ?)",
                defaultEndDate, Timestamp.from(startedAt), Timestamp.from(startedAt));
        jdbc.update("INSERT INTO demo_load_part(part_key, ordinal, title, status, items) "
                + "VALUES('progress-complete', 0, 'Master data', 'COMPLETE', 5)");
        jdbc.update("INSERT INTO demo_load_part(part_key, ordinal, title, status) "
                + "VALUES('progress-current', 1, 'Purchasing examples', 'RUNNING')");
        var progress = demo.progress(ADMIN);
        assertEquals("IN_PROGRESS", progress.state());
        assertEquals("Purchasing examples", progress.currentPart());
        assertEquals(1, progress.partsCompleted());
        assertEquals(2, progress.partCount());
        assertEquals(0.5, progress.fraction(), 0.0001);
        String loading = mvc.perform(get("/demo-data").sessionAttr("persona", "admin")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString().replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ");
        assertTrue(loading.contains("1 of 2 parts complete; next: Purchasing examples"), loading);
        assertTrue(loading.contains("Elapsed time:"), loading);
        jdbc.update("DELETE FROM demo_load_part");
        jdbc.update("DELETE FROM demo_load");

        mvc.perform(post("/demo-data").sessionAttr("persona", "admin").param("profile", "TINY"))
                .andExpect(status().is3xxRedirection());
        var run = demo.current(ADMIN).orElseThrow();
        assertEquals(defaultEndDate, run.endDate());
        assertEquals(69, run.skus());
        assertEquals(20, run.purchaseOrders());
        assertEquals(55, run.salesOrders());
        assertEquals(43, run.receivableInvoices());
        assertEquals(43, run.receivablePayments());
        assertEquals(7, run.payableInvoices());
        assertEquals(3, run.payablePayments());
        assertEquals(3, run.fixedAssets());
        assertEquals(4, run.serviceTickets());
        assertEquals(0, run.subscriptionInvoices());
        assertEquals(3, run.subscriptions());
        assertEquals(0, run.subscriptionPayments());
        SubscriptionHistoryAssertions.assertHistory(ADMIN, run, platform, subscriptions, billing, receivables, accounting,
                run.endDate().equals(LocalDate.now(subscriptionClock)));
        Instant completedAt = startedAt.plusMillis(123_456);
        jdbc.update("UPDATE demo_load SET started_at = ?, updated_at = ? WHERE id = 1",
                Timestamp.from(startedAt), Timestamp.from(completedAt));
        assertEquals(Duration.ofMillis(123_456), demo.progress(ADMIN).elapsed());
        String doneHtml = mvc.perform(get("/demo-data").sessionAttr("persona", "admin"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String done = doneHtml.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ");
        assertTrue(done.contains("Time taken 2 min 3.456 s"), done);
        assertTrue(done.contains(defaultEndDate.toString()) && done.contains("69 SKUs"), done);
        assertTrue(done.contains("on-hand plus dispatched in-transit value reconciles to Inventory")
                && done.contains("Shipment cost of sales is posted through Workflow; restockable returns reverse "
                        + "the source cost"), done);
        for (String story : java.util.List.of("A supplier whose deliveries are getting later",
                "A failed inspection and its consequences",
                "A product that repeatedly runs out", "A customer who returns goods unusually often",
                "A project running over budget")) {
            assertTrue(done.contains(story), story);
        }
        for (String title : java.util.List.of("A supplier whose deliveries are getting later",
                "A failed inspection and its consequences",
                "A product that repeatedly runs out", "Manufacturing open service ticket",
                "Wholesale service work in progress", "Retail service repair waiting for parts",
                "Manufacturing completed service ticket")) {
            var scenario = run.scenarios().stream().filter(row -> row.title().equals(title)).findFirst().orElseThrow();
            assertTrue(doneHtml.contains("href=\"" + scenario.path() + "\""), scenario.path());
            assertTrue(done.contains(scenario.expected()), scenario.expected());
        }
        var failedInspection = run.scenarios().stream()
                .filter(scenario -> scenario.title().equals("A failed inspection and its consequences"))
                .findFirst().orElseThrow();
        mvc.perform(get(failedInspection.path()).sessionAttr("persona", "admin")
                        .sessionAttr("entityId", failedInspection.entityId()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Quality held")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        failedInspection.path().substring(failedInspection.path().lastIndexOf('=') + 1))));
        var overBudget = run.scenarios().stream()
                .filter(scenario -> scenario.title().equals("A project running over budget")).findFirst().orElseThrow();
        assertTrue(doneHtml.contains("href=\"" + overBudget.path() + "\""), overBudget.path());
        assertTrue(done.contains(overBudget.expected()), overBudget.expected());
        String frequentReturner = run.scenarios().stream()
                .filter(scenario -> scenario.title().equals("A customer who returns goods unusually often"))
                .findFirst().orElseThrow().expected();
        assertTrue(done.contains(frequentReturner), done);
        assertTrue(done.contains("38 guided scenarios") && done.contains("Reserved sink demand"), done);
        assertTrue(done.contains("events carry their actual loading time"), done);
        assertFalse(done.contains("A large customer who has stopped paying"), done);
        assertTrue(done.contains("Stage 2 posts receipt-matched supplier invoices")
                && done.contains("simulated Treasury")
                && done.contains("Shipment cost of sales is posted through Workflow"), done);
        assertTrue(done.contains("3 fixed assets"), done);
        assertTrue(done.contains("4 Service tickets"), done);
        assertTrue(done.contains("3 subscriptions"), done);
        assertTrue(done.contains(run.subscriptionInvoices() + " posted subscription invoices"), done);
        assertTrue(done.contains(run.subscriptionPayments() + " allocated Subscription payments"), done);
        assertTrue(done.contains("55 Sales orders") && done.contains("43 posted customer invoices")
                && done.contains("43 allocated customer payments")
                && done.contains("7 Sales return authorizations")
                && done.contains("7 Fulfillment return receipts")
                && done.contains("5 posted return dispositions")
                && done.contains("5 posted credit notes")
                && done.contains("5 allocated-payment refunds")
                && done.contains("7 posted PO-matched supplier invoices")
                && done.contains("3 supplier payments"), done);
    }
}
