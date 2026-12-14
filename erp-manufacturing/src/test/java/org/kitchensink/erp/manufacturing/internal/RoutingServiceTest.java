// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.CapacityPlan;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevision;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingScheduleRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.RoutingWorkOrderRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterCapacity;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderSchedule;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Exercises persisted routes and work centers against Flyway, H2 and public Catalog/Platform APIs. */
@SpringBootTest(classes = ManufacturingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:manufacturing_routing_service_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration",
        "spring.aop.proxy-target-class=false"
})
class RoutingServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate FROM = LocalDate.of(2026, 1, 1);
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired RoutingService routings;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** MFG-ROUTE-01: immutable persistence, effective endpoints, retry and audit. */
    @Test
    void persistsWorkCentersAndSelectsInclusiveEffectiveRouteRevisions() {
        Fixture fixture = fixture();
        long skuId = product(fixture, "FG");
        WorkCenter firstCenter = center(fixture, "CELL-A", "Assembly line A");
        WorkCenter secondCenter = center(fixture, "CELL-B", "Assembly line B");
        RoutingRevisionRequest firstRequest = route("route-a-" + fixture.suffix(), skuId, "A", FROM,
                LocalDate.of(2026, 1, 10), new RoutingOperation(1, firstCenter.id(), BigDecimal.ZERO,
                        BigDecimal.ONE));
        long auditsBeforeRoute = auditCount();

        RoutingRevision created = routings.createRoutingRevision(ADMIN, 1, firstRequest);
        RoutingRevision replay = routings.createRoutingRevision(ADMIN, 1, firstRequest);
        RoutingRevisionRequest nextRequest = route("route-b-" + fixture.suffix(), skuId, "B",
                LocalDate.of(2026, 1, 11), null, new RoutingOperation(1, secondCenter.id(),
                        new BigDecimal("2"), new BigDecimal("3")));
        RoutingRevision next = routings.createRoutingRevision(ADMIN, 1, nextRequest);

        assertEquals(created, replay);
        assertEquals(created, routings.routingRevision(ADMIN, 1, created.id()));
        assertEquals("EA", created.outputUnitCode());
        assertEquals("A", routings.effectiveRouting(ADMIN, 1, skuId, FROM).revisionCode());
        assertEquals("A", routings.effectiveRouting(ADMIN, 1, skuId, LocalDate.of(2026, 1, 10)).revisionCode());
        assertEquals("B", routings.effectiveRouting(ADMIN, 1, skuId, LocalDate.of(2026, 1, 11)).revisionCode());
        assertEquals(next, routings.searchRoutingRevisions(ADMIN, 1, skuId, "B", 0, 10).entries().getFirst());
        assertEquals(2, routings.searchWorkCenters(ADMIN, 1, "MFG-ROUTE-" + fixture.suffix(), 0, 10)
                .entries().size());
        assertTrue(routings.searchWorkCenters(ADMIN, 1, "A%", 0, 10).entries().isEmpty());
        assertEquals(auditsBeforeRoute + 2, auditCount());
    }

    /** MFG-ROUTE-02: duplicate request/code and inclusive effectivity conflicts do not write. */
    @Test
    void rejectsChangedRetryDuplicateCodeAndInclusiveOverlap() {
        Fixture fixture = fixture();
        long skuId = product(fixture, "FG");
        WorkCenter workCenter = center(fixture, "CELL", "Cell");
        RoutingRevisionRequest request = route("route-" + fixture.suffix(), skuId, "A", FROM,
                LocalDate.of(2026, 1, 10), new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO,
                        BigDecimal.ONE));
        RoutingRevision created = routings.createRoutingRevision(ADMIN, 1, request);
        long revisionsBefore = revisionCount(skuId);
        long auditsBefore = auditCount();

        assertThrows(IllegalArgumentException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                route("route-" + fixture.suffix(), skuId, "A", FROM, LocalDate.of(2026, 1, 10),
                        new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, new BigDecimal("2")))));
        assertThrows(IllegalArgumentException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                route("duplicate-" + fixture.suffix(), skuId, "A", LocalDate.of(2026, 1, 11), null,
                        new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                route("overlap-" + fixture.suffix(), skuId, "B", LocalDate.of(2026, 1, 10), null,
                        new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        assertThrows(SecurityException.class,
                () -> routings.createWorkCenter(VIEWER, 1, new WorkCenterRequest("VIEWER", "Forbidden")));
        assertEquals(1, revisionCount(skuId));
        assertEquals(revisionsBefore, revisionCount(skuId));
        assertEquals(auditsBefore, auditCount());
        assertEquals(created, routings.routingRevision(ADMIN, 1, created.id()));
    }

    /** MFG-ROUTE-03: Catalog/work-center validation, bounded literal search and entity isolation. */
    @Test
    void validatesCatalogReferencesWorkCenterOwnershipAndSearchBounds() {
        Fixture fixture = fixture();
        long skuId = product(fixture, "FG");
        WorkCenter workCenter = center(fixture, "CELL", "Assembly cell");
        center(fixture, "CELL-2", "Assembly cell 2");
        long draftSkuId = catalog.createProduct(ADMIN, 1, "MFG-" + fixture.suffix() + "-DRAFT", "Draft SKU",
                fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());

        assertThrows(IllegalArgumentException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                route("draft-" + fixture.suffix(), draftSkuId, "A", FROM, null,
                        new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                route("missing-center-" + fixture.suffix(), skuId, "A", FROM, null,
                        new RoutingOperation(1, Long.MAX_VALUE, BigDecimal.ZERO, BigDecimal.ONE))));
        RoutingRevision revision = routings.createRoutingRevision(ADMIN, 1,
                route("valid-" + fixture.suffix(), skuId, "A", FROM, LocalDate.of(2026, 1, 10),
                        new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE)));
        routings.createRoutingRevision(ADMIN, 1, route("valid-next-" + fixture.suffix(), skuId, "B",
                LocalDate.of(2026, 1, 11), null,
                new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE)));

        String centerFilter = "MFG-ROUTE-" + fixture.suffix();
        assertTrue(routings.searchWorkCenters(ADMIN, 1, centerFilter, 0, 1).hasNext());
        assertFalse(routings.searchWorkCenters(ADMIN, 1, centerFilter, 1, 1).hasNext());
        assertTrue(routings.searchRoutingRevisions(ADMIN, 1, skuId, null, 0, 1).hasNext());
        assertThrows(IllegalArgumentException.class, () -> routings.searchWorkCenters(ADMIN, 1, null, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> routings.searchWorkCenters(ADMIN, 1, null, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> routings.searchWorkCenters(ADMIN, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> routings.searchRoutingRevisions(ADMIN, 1, 0L, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> routings.searchRoutingRevisions(ADMIN, 1, null, null, 0, 101));

        platform.createLegalEntity(ADMIN, "MFG-ROUTE-OTHER-" + fixture.suffix(), "Routing Other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("MFG-ROUTE-OTHER-" + fixture.suffix()))
                .findFirst().orElseThrow().id();
        assertNotEquals(1, otherEntity);
        WorkCenter foreignCenter = routings.createWorkCenter(ADMIN, otherEntity,
                new WorkCenterRequest("FOREIGN", "Foreign center"));
        assertThrows(IllegalArgumentException.class, () -> routings.workCenter(ADMIN, otherEntity, workCenter.id()));
        assertThrows(IllegalArgumentException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                route("foreign-center-" + fixture.suffix(), skuId, "B", FROM, null,
                        new RoutingOperation(1, foreignCenter.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> routings.routingRevision(ADMIN, otherEntity, revision.id()));
    }

    /** MFG-SCHED-01: a persisted route feeds a deterministic preview without reserving or writing. */
    @Test
    void previewsScheduleFromPersistedRouteAndCallerCapacityWithoutMutation() {
        Fixture fixture = fixture();
        long skuId = product(fixture, "FG");
        WorkCenter first = center(fixture, "CELL-A", "First operation");
        WorkCenter second = center(fixture, "CELL-B", "Second operation");
        LocalDate asOf = LocalDate.of(2026, 4, 9);
        LocalDate dueDate = asOf.plusDays(1);
        routings.createRoutingRevision(ADMIN, 1, route("schedule-" + fixture.suffix(), skuId, "A", asOf, null,
                new RoutingOperation(1, first.id(), new BigDecimal("5"), new BigDecimal("10")),
                new RoutingOperation(2, second.id(), new BigDecimal("2"), new BigDecimal("3"))));
        long revisionsBefore = revisionCount(skuId);
        long auditsBefore = auditCount();
        RoutingScheduleRequest request = new RoutingScheduleRequest(asOf, List.of(
                new RoutingWorkOrderRequest("WO-1", skuId, new BigDecimal("2"), asOf, dueDate),
                new RoutingWorkOrderRequest("WO-2", skuId, BigDecimal.ONE, asOf, dueDate)), List.of(
                new WorkCenterCapacity(first.id(), asOf, new BigDecimal("25"), BigDecimal.ZERO),
                new WorkCenterCapacity(second.id(), dueDate, new BigDecimal("8"), BigDecimal.ZERO)));

        CapacityPlan plan = routings.previewSchedule(ADMIN, 1, request);

        assertEquals(List.of("WO-1", "WO-2"), plan.workOrders().stream()
                .map(schedule -> schedule.workOrderReference()).toList());
        assertTrue(plan.workOrders().getFirst().scheduled());
        assertEquals(2, plan.workOrders().getFirst().operations().size());
        assertEquals(new BigDecimal("25"), plan.workOrders().getFirst().operations().getFirst().requiredMinutes());
        assertFalse(plan.workOrders().get(1).scheduled());
        assertTrue(plan.workOrders().get(1).operations().isEmpty());
        assertEquals(revisionsBefore, revisionCount(skuId));
        assertEquals(auditsBefore, auditCount());

        long noRouteSku = product(fixture, "NO-ROUTE");
        assertThrows(IllegalArgumentException.class, () -> routings.previewSchedule(ADMIN, 1,
                new RoutingScheduleRequest(asOf, List.of(
                        new RoutingWorkOrderRequest("WO-3", noRouteSku, BigDecimal.ONE, asOf, dueDate)), List.of())));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingWorkOrderRequest("bad", skuId, BigDecimal.ONE, asOf.plusDays(2), dueDate));
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingScheduleRequest(asOf, List.of(
                        new RoutingWorkOrderRequest("WO-4", skuId, BigDecimal.ONE, asOf.minusDays(1), dueDate)),
                        List.of()));
    }

    /** MFG-SCHED-RELEASE-02: persisted-route scheduling excludes capacity before a supplied release date. */
    @Test
    void previewScheduleHonorsExplicitReleaseDate() {
        Fixture fixture = fixture();
        long skuId = product(fixture, "RELEASE-FG");
        WorkCenter workCenter = center(fixture, "RELEASE-CELL", "Release-date cell");
        LocalDate asOf = LocalDate.of(2026, 4, 1);
        LocalDate releaseOn = asOf.plusDays(2);
        routings.createRoutingRevision(ADMIN, 1, route("release-schedule-" + fixture.suffix(), skuId, "A", asOf,
                null, new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, new BigDecimal("5"))));
        RoutingScheduleRequest request = new RoutingScheduleRequest(asOf, List.of(
                new RoutingWorkOrderRequest("WO-RELEASE-SERVICE", skuId, new BigDecimal("2"), asOf,
                        releaseOn, releaseOn)), List.of(
                new WorkCenterCapacity(workCenter.id(), asOf, new BigDecimal("5"), BigDecimal.ZERO),
                new WorkCenterCapacity(workCenter.id(), releaseOn, new BigDecimal("5"), BigDecimal.ZERO)));

        WorkOrderSchedule schedule = routings.previewSchedule(ADMIN, 1, request).workOrders().getFirst();

        assertFalse(schedule.scheduled());
        assertTrue(schedule.operations().isEmpty());
        assertEquals(new BigDecimal("5"), schedule.conflicts().getFirst().availableMinutes());
        assertEquals(new BigDecimal("5"), schedule.conflicts().getFirst().shortageMinutes());
    }

    /** MFG-ROUTE-ROLLBACK-01: a later operation failure removes the header, prior rows and audit event. */
    @Test
    void rollsBackRoutingHeaderAndEarlierOperationsWhenALaterOperationFails() {
        Fixture fixture = fixture();
        long skuId = product(fixture, "FG");
        WorkCenter workCenter = center(fixture, "CELL", "Cell");
        long revisionCountBefore = revisionCount(skuId);
        long operationCountBefore = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_routing_operation",
                Long.class);
        long auditsBefore = auditCount();
        String constraint = "ck_test_route_insert_failure_" + fixture.suffix();
        jdbc.execute("ALTER TABLE manufacturing_routing_operation ADD CONSTRAINT " + constraint
                + " CHECK (work_center_id <> " + workCenter.id() + " OR sequence < 2)");

        try {
            assertThrows(DataIntegrityViolationException.class, () -> routings.createRoutingRevision(ADMIN, 1,
                    route("rollback-" + fixture.suffix(), skuId, "A", FROM, null,
                            new RoutingOperation(1, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE),
                            new RoutingOperation(2, workCenter.id(), BigDecimal.ZERO, BigDecimal.ONE))));
        } finally {
            jdbc.execute("ALTER TABLE manufacturing_routing_operation DROP CONSTRAINT " + constraint);
        }

        assertEquals(revisionCountBefore, revisionCount(skuId));
        assertEquals(operationCountBefore, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_routing_operation",
                Long.class));
        assertEquals(auditsBefore, auditCount());
    }

    private Fixture fixture() {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-ROUTE-FAM-" + suffix;
        String categoryCode = "MFG-ROUTE-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, familyCode, "Routing Family " + suffix);
        catalog.createCategory(ADMIN, 1, categoryCode, "Routing Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        return new Fixture(suffix, familyCode, categoryCode);
    }

    private long product(Fixture fixture, String type) {
        String sku = "MFG-ROUTE-" + fixture.suffix() + "-" + type;
        long skuId = catalog.createProduct(ADMIN, 1, sku, sku, fixture.familyCode(), fixture.categoryCode(),
                "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private WorkCenter center(Fixture fixture, String code, String name) {
        return routings.createWorkCenter(ADMIN, 1,
                new WorkCenterRequest("MFG-ROUTE-" + fixture.suffix() + "-" + code, name));
    }

    private RoutingRevisionRequest route(String requestKey, long skuId, String revisionCode,
                                         LocalDate effectiveFrom, LocalDate effectiveThrough,
                                         RoutingOperation... operations) {
        return new RoutingRevisionRequest(requestKey, skuId, revisionCode, effectiveFrom, effectiveThrough,
                List.of(operations));
    }

    private long revisionCount(long skuId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_routing_revision"
                + " WHERE entity_id = 1 AND sku_id = ?", Long.class, skuId);
    }

    private long auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
    }

    private record Fixture(int suffix, String familyCode, String categoryCode) {}
}