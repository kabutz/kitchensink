// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.MrpDemand;
import org.kitchensink.erp.manufacturing.api.MrpPlanRequest;
import org.kitchensink.erp.manufacturing.api.MrpPlanRun;
import org.kitchensink.erp.manufacturing.api.MrpPlanRunRequest;
import org.kitchensink.erp.manufacturing.api.MrpPlanService;
import org.kitchensink.erp.manufacturing.api.MrpPlannedOrderState;
import org.kitchensink.erp.manufacturing.api.MrpPolicy;
import org.kitchensink.erp.manufacturing.api.MrpSourcingMethod;
import org.kitchensink.erp.manufacturing.api.MrpSupply;
import org.kitchensink.erp.manufacturing.api.MrpSupplyType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Exercises persisted MRP runs, retry safety and non-posting suggestions against actual module APIs. */
@SpringBootTest(classes = ManufacturingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:manufacturing_mrp_plan_service_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration",
        "spring.aop.proxy-target-class=false"
})
@Import(MrpPlanServiceTest.FixedClockConfiguration.class)
class MrpPlanServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate AS_OF = LocalDate.of(2026, 4, 1);
    private static final Instant NOW = Instant.parse("2026-03-15T10:15:30Z");
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired MrpPlanService mrpPlans;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** KS-14-003: saves exact netting output and replays numeric-equivalent request snapshots. */
    @Test
    void persistsDatedBalancesAndPlannedOrdersAndReturnsExactRetry() {
        Fixture fixture = fixture();
        long skuId = product(fixture);
        LocalDate asOf = planningDate(fixture);
        MrpPlanRunRequest request = new MrpPlanRunRequest("mrp-run-" + fixture.suffix(),
                planningRequest(skuId, fixture.suffix(), asOf, "10.00", "EA"));
        long auditsBefore = auditCount();

        MrpPlanRun created = mrpPlans.createPlan(ADMIN, 1, request);
        MrpPlanRun replay = mrpPlans.createPlan(ADMIN, 1,
                new MrpPlanRunRequest(request.requestKey(), differentDecimalScales(request.planRequest())));

        assertEquals(created, replay);
        assertEquals(created, mrpPlans.plan(ADMIN, 1, created.id()));
        assertEquals(created, mrpPlans.plan(VIEWER, 1, created.id()));
        assertEquals(List.of(created), mrpPlans.searchPlans(VIEWER, 1, asOf, asOf.plusDays(29), 0, 5).entries());
        assertEquals(request.planRequest(), created.requestSnapshot());
        assertEquals(asOf, created.plan().asOf());
        assertEquals(asOf.plusDays(29), created.plan().through());
        assertEquals(1, created.plan().skuPlans().size());
        var skuPlan = created.plan().skuPlans().getFirst();
        decimal("3", skuPlan.openingAvailable());
        decimal("7", skuPlan.confirmedHorizonSupply());
        decimal("12", skuPlan.grossDemand());
        decimal("2", skuPlan.projectedEnding());
        assertEquals(1, created.plannedOrders().size());
        var order = created.plannedOrders().getFirst();
        assertEquals(MrpPlannedOrderState.PLANNED, order.state());
        decimal("4", order.suggestion().quantity());
        decimal("2", order.suggestion().shortageBeforeOrder());
        assertEquals(asOf.plusDays(4), order.suggestion().needOn());
        assertEquals(asOf.plusDays(2), order.suggestion().releaseOn());
        assertFalse(order.suggestion().expedite());
        assertEquals(List.of("SO-" + fixture.suffix() + "/1"), order.suggestion().sourceReferences());
        assertEquals(NOW, created.createdAt());
        assertEquals("admin", created.history().getFirst().actorId());
        assertEquals(auditsBefore + 1, auditCount());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_mrp_plan"
                + " WHERE entity_id = 1 AND request_key = ?", Integer.class, request.requestKey()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_mrp_planned_order"
                + " WHERE plan_run_id = ?", Integer.class, created.id()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_mrp_order_source"
                + " WHERE plan_run_id = ?", Integer.class, created.id()));
    }

    /** KS-14-003: changed retries and invalid entity/base-unit snapshots do not write partial runs. */
    @Test
    void rejectsChangedRetryAndInvalidSkuSnapshotsWithoutWrites() {
        Fixture fixture = fixture();
        long skuId = product(fixture);
        LocalDate asOf = planningDate(fixture);
        MrpPlanRequest valid = planningRequest(skuId, fixture.suffix(), asOf, "10.00", "EA");
        String requestKey = "mrp-invalid-" + fixture.suffix();
        mrpPlans.createPlan(ADMIN, 1, new MrpPlanRunRequest(requestKey, valid));
        long runsBefore = count("manufacturing_mrp_plan");
        long auditsBefore = auditCount();

        MrpPlanRequest changed = planningRequest(skuId, fixture.suffix(), asOf, "11.00", "EA");
        assertThrows(IllegalArgumentException.class,
                () -> mrpPlans.createPlan(ADMIN, 1, new MrpPlanRunRequest(requestKey, changed)));
        assertThrows(IllegalArgumentException.class, () -> mrpPlans.createPlan(ADMIN, 1,
                new MrpPlanRunRequest("mrp-wrong-unit-" + fixture.suffix(),
                        planningRequest(skuId, fixture.suffix(), asOf, "10.00", "KG"))));
        assertThrows(IllegalArgumentException.class, () -> mrpPlans.createPlan(ADMIN, 1,
                new MrpPlanRunRequest("mrp-unknown-sku-" + fixture.suffix(),
                        planningRequest(9_999_999, fixture.suffix(), asOf, "10.00", "EA"))));
        assertThrows(SecurityException.class, () -> mrpPlans.createPlan(VIEWER, 1,
                new MrpPlanRunRequest("mrp-viewer-" + fixture.suffix(), valid)));

        assertEquals(runsBefore, count("manufacturing_mrp_plan"));
        assertEquals(auditsBefore, auditCount());
    }

    /** KS-14-003: search is date-inclusive, paged, and isolated by legal entity. */
    @Test
    void searchesInclusiveDateRangesAndKeepsRunsEntityScoped() {
        Fixture fixture = fixture();
        long skuId = product(fixture);
        LocalDate base = planningDate(fixture);
        MrpPlanRun first = createRun(fixture, skuId, base, "first");
        MrpPlanRun second = createRun(fixture, skuId, base.plusDays(1), "second");
        MrpPlanRun third = createRun(fixture, skuId, base.plusDays(2), "third");

        var firstPage = mrpPlans.searchPlans(ADMIN, 1, base, base.plusDays(2), 0, 2);
        var secondPage = mrpPlans.searchPlans(ADMIN, 1, base, base.plusDays(2), 1, 2);
        var dateRange = mrpPlans.searchPlans(ADMIN, 1, base.plusDays(1), base.plusDays(2), 0, 10);
        assertEquals(List.of(third, second), firstPage.entries());
        assertTrue(firstPage.hasNext());
        assertEquals(List.of(first), secondPage.entries());
        assertFalse(secondPage.hasNext());
        assertEquals(List.of(third, second), dateRange.entries());
        assertThrows(IllegalArgumentException.class,
                () -> mrpPlans.searchPlans(ADMIN, 1, base, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> mrpPlans.searchPlans(ADMIN, 1, base, base.plusDays(2), 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> mrpPlans.searchPlans(ADMIN, 1, base, base.plusDays(2), 1001, 10));
        assertFalse(mrpPlans.searchPlans(ADMIN, 1, base, base.plusDays(2), 1000, 10).hasNext());

        String otherCode = "MFG-MRP-OTHER-" + fixture.suffix();
        platform.createLegalEntity(ADMIN, otherCode, "MRP Other Entity " + fixture.suffix(), "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertTrue(mrpPlans.searchPlans(ADMIN, otherEntity, base, base.plusDays(2), 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class, () -> mrpPlans.plan(ADMIN, otherEntity, first.id()));
        assertThrows(SecurityException.class,
                () -> mrpPlans.searchPlans(VIEWER, otherEntity, base, base.plusDays(2), 0, 10));
        assertThrows(SecurityException.class, () -> mrpPlans.plan(VIEWER, otherEntity, first.id()));
    }

    /** KS-14-003: database failure after header and balance writes rolls back the complete run. */
    @Test
    void rollsBackHeaderBalancesAndAuditWhenOrderInsertFails() {
        Fixture fixture = fixture();
        long skuId = product(fixture);
        String constraint = "ck_test_mrp_order_failure_" + fixture.suffix();
        jdbc.execute("ALTER TABLE manufacturing_mrp_planned_order ADD CONSTRAINT " + constraint
                + " CHECK (sku_id <> " + skuId + ")");
        long runsBefore = count("manufacturing_mrp_plan");
        long demandsBefore = count("manufacturing_mrp_plan_demand");
        long suppliesBefore = count("manufacturing_mrp_plan_supply");
        long policiesBefore = count("manufacturing_mrp_plan_policy");
        long balancesBefore = count("manufacturing_mrp_plan_sku");
        long ordersBefore = count("manufacturing_mrp_planned_order");
        long sourcesBefore = count("manufacturing_mrp_order_source");
        long eventsBefore = count("manufacturing_mrp_plan_event");
        long auditsBefore = auditCount();
        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> createRun(fixture, skuId, planningDate(fixture), "rollback"));
        } finally {
            jdbc.execute("ALTER TABLE manufacturing_mrp_planned_order DROP CONSTRAINT " + constraint);
        }
        assertEquals(runsBefore, count("manufacturing_mrp_plan"));
        assertEquals(demandsBefore, count("manufacturing_mrp_plan_demand"));
        assertEquals(suppliesBefore, count("manufacturing_mrp_plan_supply"));
        assertEquals(policiesBefore, count("manufacturing_mrp_plan_policy"));
        assertEquals(balancesBefore, count("manufacturing_mrp_plan_sku"));
        assertEquals(ordersBefore, count("manufacturing_mrp_planned_order"));
        assertEquals(sourcesBefore, count("manufacturing_mrp_order_source"));
        assertEquals(eventsBefore, count("manufacturing_mrp_plan_event"));
        assertEquals(auditsBefore, auditCount());
        MrpPlanRun recovered = createRun(fixture, skuId, planningDate(fixture), "rollback");
        assertEquals(1, recovered.plannedOrders().size());
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_mrp_plan"
                + " WHERE entity_id = 1 AND request_key = ?", Integer.class,
                "mrp-rollback-" + fixture.suffix()));
    }

    /** KS-14-003: concurrent exact request-key retries return one persisted run and order. */
    @Test
    void concurrentExactRetriesCreateOnlyOneRunAndOrder() throws Exception {
        Fixture fixture = fixture();
        long skuId = product(fixture);
        LocalDate asOf = planningDate(fixture);
        MrpPlanRunRequest request = new MrpPlanRunRequest("mrp-concurrent-" + fixture.suffix(),
                planningRequest(skuId, fixture.suffix(), asOf, "10.00", "EA"));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MrpPlanRun> first = executor.submit(() -> createTogether(ready, start, request));
            Future<MrpPlanRun> second = executor.submit(() -> createTogether(ready, start, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            MrpPlanRun firstRun = first.get(10, TimeUnit.SECONDS);
            MrpPlanRun secondRun = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstRun, secondRun);
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_mrp_plan"
                    + " WHERE entity_id = 1 AND request_key = ?", Integer.class, request.requestKey()));
            assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_mrp_planned_order"
                    + " WHERE plan_run_id = ?", Integer.class, firstRun.id()));
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    private MrpPlanRun createTogether(CountDownLatch ready, CountDownLatch start, MrpPlanRunRequest request)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent MRP test did not start");
        }
        return mrpPlans.createPlan(ADMIN, 1, request);
    }

    private MrpPlanRun createRun(Fixture fixture, long skuId, LocalDate asOf, String suffix) {
        return mrpPlans.createPlan(ADMIN, 1, new MrpPlanRunRequest("mrp-" + suffix + "-" + fixture.suffix(),
                planningRequest(skuId, fixture.suffix(), asOf, "10.00", "EA")));
    }

    private MrpPlanRequest planningRequest(long skuId, int suffix, LocalDate asOf, String firstDemand, String unit) {
        return new MrpPlanRequest(asOf, asOf.plusDays(29),
                List.of(new MrpDemand(skuId, unit, new BigDecimal(firstDemand), asOf.plusDays(4),
                                "SO-" + suffix + "/1"),
                        new MrpDemand(skuId, unit, new BigDecimal("2.00"), asOf.plusDays(11),
                                "SO-" + suffix + "/2")),
                List.of(new MrpSupply(skuId, unit, new BigDecimal("3.00"), asOf,
                                MrpSupplyType.ON_HAND, "BIN-" + suffix),
                        new MrpSupply(skuId, unit, new BigDecimal("5.00"), asOf.plusDays(4),
                                MrpSupplyType.CONFIRMED_PURCHASE, "PO-" + suffix),
                        new MrpSupply(skuId, unit, new BigDecimal("2.00"), asOf.plusDays(10),
                                MrpSupplyType.FIRM_WORK_ORDER, "WO-" + suffix)),
                List.of(new MrpPolicy(skuId, unit, MrpSourcingMethod.BUY, 2, BigDecimal.ZERO,
                        new BigDecimal("2.00"), new BigDecimal("4.00"))));
    }

    private LocalDate planningDate(Fixture fixture) {
        return AS_OF.plusDays(1000L + fixture.suffix() * 40L);
    }

    private MrpPlanRequest differentDecimalScales(MrpPlanRequest request) {
        List<MrpDemand> demands = request.demands().stream().map(demand -> new MrpDemand(demand.skuId(),
                demand.unitCode(), lowerScale(demand.quantity()), demand.requiredOn(), demand.sourceReference())).toList();
        List<MrpSupply> supplies = request.supplies().stream().map(supply -> new MrpSupply(supply.skuId(),
                supply.unitCode(), lowerScale(supply.quantity()), supply.availableOn(), supply.type(),
                supply.sourceReference())).toList();
        List<MrpPolicy> policies = request.policies().stream().map(policy -> new MrpPolicy(policy.skuId(),
                policy.unitCode(), policy.sourcingMethod(), policy.leadTimeDays(), lowerScale(policy.safetyStock()),
                lowerScale(policy.minimumOrderQuantity()), lowerScale(policy.orderMultiple()))).toList();
        return new MrpPlanRequest(request.asOf(), request.through(), demands, supplies, policies);
    }

    private BigDecimal lowerScale(BigDecimal value) {
        return value.setScale(Math.max(0, value.scale() - 1));
    }

    private Fixture fixture() {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-MRP-FAM-" + suffix;
        String categoryCode = "MFG-MRP-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, familyCode, "Manufacturing MRP Family " + suffix);
        catalog.createCategory(ADMIN, 1, categoryCode, "Manufacturing MRP Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        return new Fixture(suffix, familyCode, categoryCode);
    }

    private long product(Fixture fixture) {
        long skuId = catalog.createProduct(ADMIN, 1, "MFG-MRP-" + fixture.suffix(),
                "Manufacturing MRP SKU " + fixture.suffix(), fixture.familyCode(), fixture.categoryCode(), "EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private long auditCount() {
        return count("organization_audit");
    }

    private void decimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private record Fixture(int suffix, String familyCode, String categoryCode) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        /** Provides a stable UTC instant for plan creation and history assertions. */
        @Bean
        @Primary
        @Qualifier("manufacturingClock")
        Clock manufacturingTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}