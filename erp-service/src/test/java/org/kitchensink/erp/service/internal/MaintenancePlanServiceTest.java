// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import jakarta.servlet.http.HttpSession;
import java.sql.Date;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.MaintenancePlan;
import org.kitchensink.erp.service.api.MaintenancePlanCommandRequest;
import org.kitchensink.erp.service.api.MaintenancePlanCompletionRequest;
import org.kitchensink.erp.service.api.MaintenancePlanCreateRequest;
import org.kitchensink.erp.service.api.MaintenancePlanPage;
import org.kitchensink.erp.service.api.MaintenancePlanService;
import org.kitchensink.erp.service.api.MaintenancePlanState;
import org.kitchensink.erp.service.api.MaintenanceScheduleStatus;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies persisted preventive-maintenance plans, audit rollback and module-owned pages. */
@SpringBootTest(classes = MaintenancePlanServiceTest.TestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:service_maintenance_plan_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/service/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class MaintenancePlanServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 17;
    private static final Instant NOW = Instant.parse("2026-03-15T10:15:30Z");
    private static final AtomicLong NEXT_ASSET_ID = new AtomicLong(1000);

    @Autowired MaintenancePlanService plans;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    @BeforeEach
    void resetFixtures() {
        jdbc.update("DELETE FROM service_maintenance_plan_event");
        jdbc.update("DELETE FROM service_maintenance_plan");
        jdbc.update("DELETE FROM service_installed_asset_event");
        jdbc.update("DELETE FROM service_installed_asset_exclusion");
        jdbc.update("DELETE FROM service_installed_asset");
        reset(platform);
        when(platform.legalEntity(any(Actor.class), anyLong())).thenAnswer(invocation -> {
            long entityId = invocation.getArgument(1);
            return new LegalEntity(entityId, "ENTITY-" + entityId, "Entity " + entityId, "EUR");
        });
        when(platform.localActor("admin")).thenReturn(ADMIN);
        when(platform.localActor("viewer")).thenReturn(VIEWER);
    }

    /** SRV-PM-PERSIST-01: create snapshots a registered asset and exact retries append no duplicate event. */
    @Test
    void createsPlanFromRegisteredAssetAndReturnsExactRetry() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-CREATE");
        MaintenancePlanCreateRequest request = request("pm-create-1", "PM-ANNUAL", assetId,
                LocalDate.of(2026, 4, 1), 365, "MAINT-AGREEMENT-1");

        MaintenancePlan created = plans.createPlan(ADMIN, ENTITY_ID, request);
        MaintenancePlan retry = plans.createPlan(ADMIN, ENTITY_ID, request);

        assertEquals(created, retry);
        assertEquals(MaintenancePlanState.ACTIVE, created.state());
        assertEquals(assetId, created.installedAssetId());
        assertEquals("SERIAL-PM-CREATE", created.assetSerialCode());
        assertEquals(LocalDate.of(2026, 4, 1), created.firstDueOn());
        assertEquals(created.firstDueOn(), created.nextDueOn());
        assertEquals(1, created.history().size());
        assertEquals(1, count("service_maintenance_plan"));
        assertEquals(1, count("service_maintenance_plan_event"));
        verify(platform, times(1)).recordAuditEvent(ADMIN,
                "Created preventive maintenance plan PM-ANNUAL for installed asset " + assetId);
    }

    /** SRV-PM-PERSIST-02: idempotency keys and plan references reject changed or duplicate content. */
    @Test
    void rejectsChangedRetryDuplicateReferenceAndViewerMutation() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-UNIQUE");
        long otherAssetId = createAsset(ENTITY_ID, "SERIAL-PM-OTHER");
        MaintenancePlanCreateRequest original = request("pm-unique-1", "PM-UNIQUE", assetId,
                LocalDate.of(2026, 4, 1), 30, "SOURCE-1");
        plans.createPlan(ADMIN, ENTITY_ID, original);

        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-unique-1", "PM-UNIQUE", assetId, LocalDate.of(2026, 5, 1), 30, "SOURCE-1")));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-unique-1", "PM-CHANGED-REFERENCE", assetId,
                        LocalDate.of(2026, 4, 1), 30, "SOURCE-1")));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-unique-1", "PM-UNIQUE", otherAssetId,
                        LocalDate.of(2026, 4, 1), 30, "SOURCE-1")));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-unique-1", "PM-UNIQUE", assetId,
                        LocalDate.of(2026, 4, 1), 31, "SOURCE-1")));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-unique-1", "PM-UNIQUE", assetId,
                        LocalDate.of(2026, 4, 1), 30, "CHANGED-SOURCE")));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-unique-2", "PM-UNIQUE", assetId, LocalDate.of(2026, 4, 1), 30, "SOURCE-1")));
        assertThrows(SecurityException.class, () -> plans.createPlan(VIEWER, ENTITY_ID,
                request("pm-viewer", "PM-VIEWER", assetId, LocalDate.of(2026, 4, 1), 30, "SOURCE-1")));
        assertEquals(1, count("service_maintenance_plan"));
        assertEquals(1, count("service_maintenance_plan_event"));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-missing-asset", "PM-MISSING-ASSET", Long.MAX_VALUE,
                        LocalDate.of(2026, 4, 1), 30, "SOURCE-1")));
    }

    /** SRV-PM-PERSIST-08: completion and cancellation command keys cannot be reused across event types. */
    @Test
    void rejectsCommandKeysReusedAcrossCompletionAndCancellation() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-COMMAND-KEY");
        MaintenancePlan plan = plans.createPlan(ADMIN, ENTITY_ID, request("pm-key-create", "PM-COMMAND-KEY",
                assetId, LocalDate.of(2026, 3, 10), 30, "SOURCE"));
        MaintenancePlanCompletionRequest completed = new MaintenancePlanCompletionRequest(
                "shared-command-key", LocalDate.of(2026, 3, 15), "JOB-15");
        plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(), completed);

        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("shared-command-key", LocalDate.of(2026, 3, 14), "JOB-15")));
        assertThrows(IllegalArgumentException.class, () -> plans.cancelPlan(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCommandRequest("shared-command-key", "Wrong event type")));

        MaintenancePlan cancelled = plans.cancelPlan(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCommandRequest("cancel-command-key", "Planned maintenance ended"));
        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("cancel-command-key", LocalDate.of(2026, 3, 15), "JOB-15")));
        assertEquals(3, cancelled.history().size());
    }

    /** SRV-PM-PERSIST-09: viewer reads, escaped literal search, state filter and pagination bounds are enforced. */
    @Test
    void searchesLiteralReferencesForViewersAndRejectsUnsupportedBounds() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-SEARCH");
        MaintenancePlan created = plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-search-literal", "PM-50%_A!", assetId, LocalDate.of(2026, 4, 1), 30, "SOURCE"));

        long foundId = plans.searchPlans(VIEWER, ENTITY_ID, null, MaintenancePlanState.ACTIVE, 0, 10)
                .entries().getFirst().id();
        assertEquals(created.id(), plans.plan(VIEWER, ENTITY_ID, foundId).id());
        assertEquals(1, plans.searchPlans(VIEWER, ENTITY_ID, "50%_", null, 0, 10).entries().size());
        assertEquals(0, plans.searchPlans(VIEWER, ENTITY_ID, "50XX", null, 0, 10).entries().size());
        assertEquals(0, plans.searchPlans(VIEWER, ENTITY_ID, null, MaintenancePlanState.CANCELLED, 0, 10)
                .entries().size());
        assertThrows(IllegalArgumentException.class, () -> plans.searchPlans(VIEWER, 0, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> plans.searchPlans(VIEWER, ENTITY_ID, "x".repeat(101),
                null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> plans.searchPlans(VIEWER, ENTITY_ID, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> plans.searchPlans(VIEWER, ENTITY_ID, "", null, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> plans.searchPlans(VIEWER, ENTITY_ID, "", null, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> plans.searchPlans(VIEWER, ENTITY_ID, "", null, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> plans.plan(VIEWER, ENTITY_ID, 0));
        assertThrows(IllegalArgumentException.class, () -> plans.plan(VIEWER, ENTITY_ID, Long.MAX_VALUE));
    }

    /** SRV-PM-PERSIST-10: persisted schedule reads reject more active plans than the public preview bound. */
    @Test
    void rejectsSchedulePreviewAboveActivePlanLimit() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-BULK");
        for (int index = 0; index <= 500; index++) {
            jdbc.update("INSERT INTO service_maintenance_plan (entity_id, request_key, plan_reference, asset_id,"
                            + " asset_serial_code, sku_id, sku_code, sku_name, interval_days, first_due_on,"
                            + " next_due_on, state, evidence_reference, created_by, created_at)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)",
                    ENTITY_ID, "pm-bulk-request-" + index, "PM-BULK-" + index, assetId,
                    "SERIAL-PM-BULK", 3300L, "SKU-3300", "Fictional Equipment", 365,
                    Date.valueOf(LocalDate.of(2026, 4, 1)), Date.valueOf(LocalDate.of(2026, 4, 1)),
                    "BULK-SOURCE", "fixture", NOW.toString());
        }

        assertThrows(IllegalArgumentException.class, () -> plans.previewSchedule(ADMIN, ENTITY_ID,
                LocalDate.of(2026, 3, 15), LocalDate.of(2026, 4, 30)));
    }

    /** SRV-PM-PERSIST-03: completion advances from the asserted date and a repeated command stays idempotent. */
    @Test
    void recordsCompletionAdvancesNextDueAndRejectsChangedOrNonMonotonicCompletion() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-COMPLETE");
        MaintenancePlan plan = plans.createPlan(ADMIN, ENTITY_ID, request("pm-complete-create", "PM-COMPLETE",
                assetId, LocalDate.of(2026, 3, 10), 30, "SOURCE-CREATE"));
        MaintenancePlanCompletionRequest completion = new MaintenancePlanCompletionRequest(
                "pm-complete-1", LocalDate.of(2026, 3, 15), "JOB-RECORD-15");

        MaintenancePlan completed = plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(), completion);
        MaintenancePlan retry = plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(), completion);

        assertEquals(completed, retry);
        assertEquals(LocalDate.of(2026, 3, 15), completed.lastCompletedOn().orElseThrow());
        assertEquals(LocalDate.of(2026, 4, 14), completed.nextDueOn());
        assertEquals(2, completed.history().size());
        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("pm-complete-1", LocalDate.of(2026, 3, 15), "CHANGED")));
        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("pm-complete-2", LocalDate.of(2026, 3, 15), "DUPLICATE-DATE")));
        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("pm-complete-future", LocalDate.of(2026, 3, 16), "FUTURE")));
        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("pm-complete-older", LocalDate.of(2026, 3, 14), "OLDER")));
        assertEquals(2, count("service_maintenance_plan_event"));
    }

    /** SRV-PM-PERSIST-04: cancellation is terminal, idempotent and removes the plan from schedule previews. */
    @Test
    void cancelsPlanAndExcludesItFromSchedulePreview() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-CANCEL");
        MaintenancePlan plan = plans.createPlan(ADMIN, ENTITY_ID, request("pm-cancel-create", "PM-CANCEL",
                assetId, LocalDate.of(2026, 3, 15), 7, "SOURCE-CREATE"));
        MaintenancePlanCommandRequest cancel = new MaintenancePlanCommandRequest("pm-cancel-1", "Agreement ended");

        MaintenancePlan cancelled = plans.cancelPlan(ADMIN, ENTITY_ID, plan.id(), cancel);

        assertEquals(MaintenancePlanState.CANCELLED, cancelled.state());
        assertEquals(cancelled, plans.cancelPlan(ADMIN, ENTITY_ID, plan.id(), cancel));
        assertThrows(IllegalArgumentException.class, () -> plans.cancelPlan(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCommandRequest("pm-cancel-1", "Changed reason")));
        assertEquals(List.of(), plans.previewSchedule(ADMIN, ENTITY_ID, LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 3, 31)).occurrences());
        assertThrows(IllegalArgumentException.class, () -> plans.cancelPlan(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCommandRequest("pm-cancel-2", "Different command")));
        assertThrows(IllegalArgumentException.class, () -> plans.recordCompletion(ADMIN, ENTITY_ID, plan.id(),
                new MaintenancePlanCompletionRequest("pm-cancelled-completion", LocalDate.of(2026, 3, 16), "JOB")));
        assertEquals(2, cancelled.history().size());
    }

    /** SRV-PM-PERSIST-05: schedule preview and bounded search use entity-owned current plan snapshots. */
    @Test
    void searchesWithPaginationAndPreviewsPersistedRecurrencesInStableOrder() {
        long firstAsset = createAsset(ENTITY_ID, "SERIAL-PM-FIRST");
        long secondAsset = createAsset(ENTITY_ID, "SERIAL-PM-SECOND");
        plans.createPlan(ADMIN, ENTITY_ID, request("pm-search-a", "PM-A", firstAsset,
                LocalDate.of(2026, 3, 15), 10, "SOURCE-A"));
        plans.createPlan(ADMIN, ENTITY_ID, request("pm-search-b", "PM-B", secondAsset,
                LocalDate.of(2026, 3, 16), 10, "SOURCE-B"));

        MaintenancePlanPage firstPage = plans.searchPlans(ADMIN, ENTITY_ID, "PM-", null, 0, 1);
        MaintenancePlanPage secondPage = plans.searchPlans(ADMIN, ENTITY_ID, "PM-", null, 1, 1);
        var preview = plans.previewSchedule(ADMIN, ENTITY_ID, LocalDate.of(2026, 3, 15),
                LocalDate.of(2026, 3, 26));

        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(1, secondPage.entries().size());
        assertFalse(secondPage.hasNext());
        assertEquals(List.of(MaintenanceScheduleStatus.DUE, MaintenanceScheduleStatus.UPCOMING,
                        MaintenanceScheduleStatus.UPCOMING, MaintenanceScheduleStatus.UPCOMING),
                preview.occurrences().stream().map(occurrence -> occurrence.status()).toList());
        assertEquals(List.of("PM-A", "PM-B", "PM-A", "PM-B"),
                preview.occurrences().stream().map(occurrence -> occurrence.planReference()).toList());
    }

    /** SRV-PM-PERSIST-06: cross-entity reads/assets and failed shared audit do not leak committed plan data. */
    @Test
    void isolatesEntityReadsAndRollsBackPlanWhenSharedAuditFails() {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-ISOLATION");
        MaintenancePlan plan = plans.createPlan(ADMIN, ENTITY_ID, request("pm-isolation", "PM-ISOLATION",
                assetId, LocalDate.of(2026, 4, 1), 90, "SOURCE"));
        assertThrows(IllegalArgumentException.class, () -> plans.plan(ADMIN, ENTITY_ID + 1, plan.id()));
        assertThrows(IllegalArgumentException.class, () -> plans.createPlan(ADMIN, ENTITY_ID + 1,
                request("pm-foreign-asset", "PM-FOREIGN", assetId, LocalDate.of(2026, 4, 1), 90, "SOURCE")));

        jdbc.update("DELETE FROM service_maintenance_plan_event");
        jdbc.update("DELETE FROM service_maintenance_plan");
        doThrow(new IllegalStateException("audit unavailable")).when(platform)
                .recordAuditEvent(eq(ADMIN), anyString());

        assertThrows(IllegalStateException.class, () -> plans.createPlan(ADMIN, ENTITY_ID,
                request("pm-audit-failure", "PM-ROLLBACK", assetId, LocalDate.of(2026, 4, 1), 90, "SOURCE")));

        assertEquals(0, count("service_maintenance_plan"));
        assertEquals(0, count("service_maintenance_plan_event"));
    }

    /** SRV-PM-PERSIST-07: same-key concurrent creation is serialized by the shared entity lock. */
    @Test
    void concurrentCreateRetriesReturnOnePlanAndOneCreationEvent() throws Exception {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-CONCURRENT");
        MaintenancePlanCreateRequest request = request("pm-concurrent", "PM-CONCURRENT", assetId,
                LocalDate.of(2026, 4, 1), 365, "SOURCE-CONCURRENT");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier start = new CyclicBarrier(2);
            Callable<MaintenancePlan> create = () -> {
                start.await();
                return plans.createPlan(ADMIN, ENTITY_ID, request);
            };
            Future<MaintenancePlan> first = executor.submit(create);
            Future<MaintenancePlan> second = executor.submit(create);

            assertEquals(first.get(), second.get());
            assertEquals(1, count("service_maintenance_plan"));
            assertEquals(1, count("service_maintenance_plan_event"));
        } finally {
            executor.shutdownNow();
        }
    }

    /** SRV-PM-UI-01: registered assets lead to usable plan pages and form submissions. */
    @Test
    void rendersPlanPagesAndCreatesPlanFromSelectedAsset() throws Exception {
        long assetId = createAsset(ENTITY_ID, "SERIAL-PM-UI");
        HttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", ENTITY_ID);

        mvc.perform(get("/service/maintenance").session((MockHttpSession) session).param("assetId", Long.toString(assetId)))
                .andExpect(status().isOk())
                .andExpect(view().name("service/maintenance"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("SERIAL-PM-UI")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Create a plan for this installed asset")));

        mvc.perform(post("/service/maintenance").session((MockHttpSession) session)
                        .param("requestKey", "pm-ui-create").param("planReference", "PM-UI")
                        .param("assetId", Long.toString(assetId)).param("firstDueOn", "2026-04-01")
                        .param("intervalDays", "30").param("evidenceReference", "UI-SCHEDULE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/service/maintenance/*"));

        assertEquals(1, count("service_maintenance_plan"));
        MaintenancePlan plan = plans.searchPlans(ADMIN, ENTITY_ID, "PM-UI", null, 0, 10).entries().getFirst();
        mvc.perform(get("/service/maintenance/{id}", plan.id()).session((MockHttpSession) session))
                .andExpect(status().isOk())
                .andExpect(view().name("service/maintenance-plan-detail"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Immutable plan history")));
    }

    private long createAsset(long entityId, String serial) {
        long id = NEXT_ASSET_ID.incrementAndGet();
        long skuId = 300 + id;
        jdbc.update("INSERT INTO service_installed_asset (entity_id, id, request_key, customer_account_id,"
                        + " customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code,"
                        + " source_sales_order_id, source_sales_order_reference, source_shipment_id,"
                        + " source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive,"
                        + " warranty_evidence_reference, registered_by, registered_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, id, "asset-request-" + id, 22L, "CUST-22", "Fictional Customer", skuId,
                "SKU-" + skuId, "Fictional Equipment", serial, 44L, "SO-44", 55L, "SHIP-55",
                Date.valueOf(LocalDate.of(2025, 1, 1)), Date.valueOf(LocalDate.of(2030, 1, 1)),
                "WARRANTY-DOC-1", "fixture", NOW.toString());
        jdbc.update("INSERT INTO service_installed_asset_event"
                        + " (entity_id, asset_id, event_number, event_type, detail, actor_id, occurred_at)"
                        + " VALUES (?, ?, 1, 'REGISTERED', 'Fixture asset registration', 'fixture', ?)",
                entityId, id, NOW.toString());
        return id;
    }

    private MaintenancePlanCreateRequest request(String requestKey, String reference, long assetId,
                                                 LocalDate firstDueOn, int intervalDays, String evidence) {
        return new MaintenancePlanCreateRequest(requestKey, reference, assetId, firstDueOn, intervalDays, evidence);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    @SpringBootConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import({org.kitchensink.erp.service.config.ServiceConfiguration.class,
            org.kitchensink.erp.service.web.MaintenancePlanController.class, ServiceTestShellContextAdvice.class,
            TestBeans.class})
    static class TestApplication {}

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean PlatformService testPlatformService() { return org.mockito.Mockito.mock(PlatformService.class); }
        @Bean CatalogService testCatalogService() { return org.mockito.Mockito.mock(CatalogService.class); }
        @Bean CrmService testCrmService() { return org.mockito.Mockito.mock(CrmService.class); }
        @Bean SalesService testSalesService() { return org.mockito.Mockito.mock(SalesService.class); }
        @Bean FulfillmentService testFulfillmentService() { return org.mockito.Mockito.mock(FulfillmentService.class); }
        @Bean InventoryService testInventoryService() { return org.mockito.Mockito.mock(InventoryService.class); }

        @Bean
        @Primary
        @Qualifier("serviceClock")
        Clock fixedServiceClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}