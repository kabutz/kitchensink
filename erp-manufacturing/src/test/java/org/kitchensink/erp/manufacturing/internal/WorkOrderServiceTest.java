// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderHistoryEntry;
import org.kitchensink.erp.manufacturing.api.WorkOrderMaterial;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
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

/** Exercises persisted, draft-only work orders with actual Catalog, BOM, Platform, Flyway and transaction APIs. */
@SpringBootTest(classes = ManufacturingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:manufacturing_work_order_service_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration",
        "spring.aop.proxy-target-class=false"
})
@Import(WorkOrderServiceTest.FixedClockConfiguration.class)
class WorkOrderServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate EFFECTIVE_FROM = LocalDate.of(2026, 1, 1);
    private static final LocalDate REQUIRED_ON = LocalDate.of(2026, 4, 5);
    private static final Instant NOW = Instant.parse("2026-03-15T10:15:30Z");
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired WorkOrderService workOrders;
    @Autowired BomRevisionService bomRevisions;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** MFG-WO-PERSIST-01: snapshots a multilevel BOM and makes request retries deterministic. */
    @Test
    void persistsMultilevelBomLineageAndReturnsExactCreationRetry() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long subassembly = product(fixture, "SUB");
        long raw = product(fixture, "RAW");
        var subRevision = bomRevisions.createRevision(ADMIN, 1, bom("sub-" + fixture.suffix(), subassembly,
                component(raw, 1, "3", "0")));
        var finishedRevision = bomRevisions.createRevision(ADMIN, 1, bom("fg-" + fixture.suffix(), finished,
                component(subassembly, 1, "2", "0"), component(raw, 2, "1", "0.1")));
        WorkOrderDraftRequest request = request(fixture, finished, "4");
        long auditsBefore = auditCount();

        WorkOrder created = workOrders.createDraft(ADMIN, 1, request);
        WorkOrder replay = workOrders.createDraft(ADMIN, 1, request);

        assertEquals(created, replay);
        assertEquals(created, workOrders.workOrder(ADMIN, 1, created.id()));
        assertEquals("DRAFT", created.state().name());
        assertEquals(finished, created.skuId());
        assertEquals("EA", created.unitCode());
        assertEquals(NOW, created.createdAt());
        assertEquals(1, created.history().size());
        assertEquals("admin", created.history().getFirst().actorId());
        assertEquals(NOW, created.history().getFirst().occurredAt());
        assertEquals(3, created.materials().size());

        WorkOrderMaterial subassemblyLine = created.materials().getFirst();
        assertEquals(subassembly, subassemblyLine.component().skuId());
        assertDecimal("8", subassemblyLine.component().requiredQuantity());
        assertEquals(List.of(finished, subassembly), subassemblyLine.component().skuPath());
        assertEquals(List.of(finishedRevision.id()), subassemblyLine.component().revisionPath());
        assertEquals(List.of(1), subassemblyLine.component().linePath());

        WorkOrderMaterial nestedRaw = created.materials().get(1);
        assertEquals(raw, nestedRaw.component().skuId());
        assertDecimal("24", nestedRaw.component().requiredQuantity());
        assertEquals(List.of(finished, subassembly, raw), nestedRaw.component().skuPath());
        assertEquals(List.of(finishedRevision.id(), subRevision.id()), nestedRaw.component().revisionPath());
        assertEquals(List.of(1, 1), nestedRaw.component().linePath());

        WorkOrderMaterial directRaw = created.materials().get(2);
        assertEquals(raw, directRaw.component().skuId());
        assertDecimal("4.444444444444", directRaw.component().requiredQuantity());
        assertEquals(List.of(finished, raw), directRaw.component().skuPath());
        assertEquals(List.of(finishedRevision.id()), directRaw.component().revisionPath());
        assertEquals(List.of(2), directRaw.component().linePath());
        assertEquals(auditsBefore + 1, auditCount());
        assertEquals(7, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order_material_path"
                + " WHERE work_order_id = ?", Integer.class, created.id()));
    }

    /** MFG-WO-PERSIST-02: cancellation is admin-only, append-only, idempotent and has no stock side effects. */
    @Test
    void cancelsDraftOnceAndSearchesByLiteralTextAndPersistedState() {
        Fixture fixture = fixture();
        long finished = simpleBom(fixture);
        WorkOrder created = workOrders.createDraft(ADMIN, 1, request(fixture, finished, "2"));
        long auditsBeforeCancel = auditCount();

        WorkOrder cancelled = workOrders.cancelDraft(ADMIN, 1, created.id(), "  Demand withdrawn  ");
        WorkOrder retried = workOrders.cancelDraft(ADMIN, 1, created.id(), "Demand withdrawn");

        assertEquals(cancelled, retried);
        assertEquals(WorkOrderState.CANCELLED, cancelled.state());
        assertEquals(2, cancelled.history().size());
        WorkOrderHistoryEntry event = cancelled.history().getLast();
        assertEquals(WorkOrderState.DRAFT, event.fromState());
        assertEquals(WorkOrderState.CANCELLED, event.toState());
        assertEquals("Demand withdrawn", event.reason());
        assertEquals(NOW, event.occurredAt());
        assertEquals(auditsBeforeCancel + 1, auditCount());
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.cancelDraft(ADMIN, 1, created.id(), "Different reason"));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.cancelDraft(ADMIN, 1, created.id(), "\n"));
        assertThrows(SecurityException.class, () -> workOrders.cancelDraft(VIEWER, 1, created.id(), "No access"));
        assertThrows(SecurityException.class,
                () -> workOrders.createDraft(VIEWER, 1, request(fixture, finished, "2")));

        String otherEntityCode = "MFG-WO-OTHER-" + fixture.suffix();
        platform.createLegalEntity(ADMIN, otherEntityCode, "Manufacturing Work Order Other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertEquals(WorkOrderState.CANCELLED, workOrders.searchWorkOrders(ADMIN, 1, fixture.reference(),
                "cancelled", 0, 10).entries().getFirst().state());
        assertTrue(workOrders.searchWorkOrders(ADMIN, 1, "%", null, 0, 10).entries().isEmpty());
        assertTrue(workOrders.searchWorkOrders(ADMIN, otherEntity, fixture.reference(), null, 0, 10)
                .entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.workOrder(ADMIN, otherEntity, created.id()));
        assertThrows(SecurityException.class,
                () -> workOrders.searchWorkOrders(VIEWER, otherEntity, null, null, 0, 10));
        assertTrue(workOrders.searchWorkOrders(ADMIN, 1, null, "RELEASED", 0, 10).entries().isEmpty());
        assertTrue(workOrders.searchWorkOrders(ADMIN, 1, null, "IN_PROGRESS", 0, 10).entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, null, "COMPLETED", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, null, null, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, "x".repeat(101), null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.createDraft(ADMIN, 1, new WorkOrderDraftRequest(
                        "retry-" + fixture.suffix(), fixture.reference(), finished,
                        new BigDecimal("3"), REQUIRED_ON)));
    }

    /** MFG-WO-PERSIST-02: search pages over-fetch one row, and reads accept an authorized viewer. */
    @Test
    void pagesSearchResultsAndRejectsMissingOrdersAndInvalidBounds() {
        Fixture fixture = fixture();
        long finished = simpleBom(fixture);
        String pageReference = "WO-PAGE-" + fixture.suffix();
        WorkOrder first = workOrders.createDraft(ADMIN, 1,
                new WorkOrderDraftRequest("first-page-" + fixture.suffix(), pageReference + "-A",
                        finished, BigDecimal.ONE, REQUIRED_ON));
        WorkOrder second = workOrders.createDraft(ADMIN, 1,
                new WorkOrderDraftRequest("second-" + fixture.suffix(), pageReference + "-B",
                        finished, BigDecimal.ONE, REQUIRED_ON));

        assertNotEquals(first.id(), second.id());
        assertEquals(first, workOrders.workOrder(VIEWER, 1, first.id()));
        var firstPage = workOrders.searchWorkOrders(ADMIN, 1, pageReference, " ", 0, 1);
        assertEquals(1, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        var lastPage = workOrders.searchWorkOrders(ADMIN, 1, pageReference, " draft ", 1, 1);
        assertEquals(second.reference(), lastPage.entries().getFirst().reference());
        assertFalse(lastPage.hasNext());
        assertTrue(workOrders.searchWorkOrders(ADMIN, 1, null, null, 0, 10).entries().size() >= 2);
        assertThrows(IllegalArgumentException.class, () -> workOrders.workOrder(ADMIN, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> workOrders.workOrder(ADMIN, 1, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.cancelDraft(ADMIN, 1, 0, "Not valid"));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.cancelDraft(ADMIN, 1, Long.MAX_VALUE, "Not found"));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.cancelDraft(ADMIN, 1, first.id(), "x".repeat(241)));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, null, "UNKNOWN", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, null, null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, null, null, 1001, 10));
        assertThrows(IllegalArgumentException.class,
                () -> workOrders.searchWorkOrders(ADMIN, 1, null, null, 0, 0));
    }

    /** MFG-WO-PERSIST-03: a later lineage-path failure rolls back headers, details, events and audit atomically. */
    @Test
    void rollsBackDraftHeaderAndEarlierLineageWhenAPathInsertFails() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long subassembly = product(fixture, "SUB");
        long raw = product(fixture, "RAW");
        bomRevisions.createRevision(ADMIN, 1, bom("sub-" + fixture.suffix(), subassembly,
                component(raw, 1, "3", "0")));
        bomRevisions.createRevision(ADMIN, 1, bom("fg-" + fixture.suffix(), finished,
                component(subassembly, 1, "2", "0"), component(raw, 2, "1", "0")));
        long headersBefore = count("manufacturing_work_order");
        long materialsBefore = count("manufacturing_work_order_material");
        long pathsBefore = count("manufacturing_work_order_material_path");
        long eventsBefore = count("manufacturing_work_order_event");
        long auditsBefore = auditCount();
        String constraint = "ck_test_work_order_path_failure_" + fixture.suffix();
        jdbc.execute("ALTER TABLE manufacturing_work_order_material_path ADD CONSTRAINT " + constraint
                + " CHECK (sku_id <> " + raw + ")");

        try {
            assertThrows(DataIntegrityViolationException.class,
                    () -> workOrders.createDraft(ADMIN, 1, request(fixture, finished, "4")));
        } finally {
            jdbc.execute("ALTER TABLE manufacturing_work_order_material_path DROP CONSTRAINT " + constraint);
        }

        assertEquals(headersBefore, count("manufacturing_work_order"));
        assertEquals(materialsBefore, count("manufacturing_work_order_material"));
        assertEquals(pathsBefore, count("manufacturing_work_order_material_path"));
        assertEquals(eventsBefore, count("manufacturing_work_order_event"));
        assertEquals(auditsBefore, auditCount());
    }

    /** MFG-WO-PERSIST-04: inactive finished goods and malformed public requests cannot create drafts. */
    @Test
    void rejectsInactiveSkusChangedRetriesAndInvalidDraftValuesWithoutMutation() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long component = product(fixture, "COMP");
        bomRevisions.createRevision(ADMIN, 1, bom("fg-" + fixture.suffix(), finished,
                component(component, 1, "1", "0")));
        WorkOrderDraftRequest request = request(fixture, finished, "1");
        long inactive = catalog.createProduct(ADMIN, 1, "MFG-WO-" + fixture.suffix() + "-INACTIVE", "Inactive",
                fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        assertEquals(CatalogLifecycle.DRAFT, catalog.sku(ADMIN, 1, inactive).lifecycle());

        workOrders.createDraft(ADMIN, 1, request);
        long auditBefore = auditCount();
        long orderCountBefore = count("manufacturing_work_order");
        assertThrows(IllegalArgumentException.class, () -> workOrders.createDraft(ADMIN, 1,
                new WorkOrderDraftRequest(request.requestKey(), request.reference(), finished,
                        new BigDecimal("2"), request.requiredOn())));
        assertThrows(IllegalArgumentException.class, () -> workOrders.createDraft(ADMIN, 1,
                new WorkOrderDraftRequest("different-key-" + fixture.suffix(), request.reference(), finished,
                        BigDecimal.ONE, request.requiredOn())));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("bad key", "WO-1", finished, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", finished, BigDecimal.ZERO, REQUIRED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> new WorkOrderDraftRequest("request", "WO-1", 0, BigDecimal.ONE, REQUIRED_ON));
        assertThrows(IllegalArgumentException.class, () -> workOrders.createDraft(ADMIN, 1,
                new WorkOrderDraftRequest("inactive-" + fixture.suffix(), "WO-INACTIVE-" + fixture.suffix(),
                        inactive, BigDecimal.ONE, REQUIRED_ON)));

        assertEquals(orderCountBefore, count("manufacturing_work_order"));
        assertEquals(auditBefore, auditCount());
    }

    /** MFG-WO-PERSIST-04: output multiplication beyond persistent precision is rejected before any write. */
    @Test
    void rejectsExplodedQuantitiesBeyondExactStorageBounds() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long component = product(fixture, "COMP");
        BigDecimal largeQuantity = new BigDecimal("9".repeat(120));
        bomRevisions.createRevision(ADMIN, 1, new BomRevisionRequest("large-bom-" + fixture.suffix(), finished,
                "A", EFFECTIVE_FROM, null,
                List.of(new BomComponent(1, component, "EA", largeQuantity, BigDecimal.ZERO))));
        long ordersBefore = count("manufacturing_work_order");
        long auditsBefore = auditCount();

        assertThrows(IllegalArgumentException.class, () -> workOrders.createDraft(ADMIN, 1,
                new WorkOrderDraftRequest("large-order-" + fixture.suffix(), "WO-LARGE-" + fixture.suffix(),
                        finished, largeQuantity, REQUIRED_ON)));

        assertEquals(ordersBefore, count("manufacturing_work_order"));
        assertEquals(auditsBefore, auditCount());
    }

    private Fixture fixture() {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-WO-FAM-" + suffix;
        String categoryCode = "MFG-WO-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, familyCode, "Manufacturing Work Order Family " + suffix);
        catalog.createCategory(ADMIN, 1, categoryCode, "Manufacturing Work Order Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        return new Fixture(suffix, familyCode, categoryCode);
    }

    private long simpleBom(Fixture fixture) {
        long finished = product(fixture, "FG");
        long component = product(fixture, "COMP");
        bomRevisions.createRevision(ADMIN, 1, bom("fg-" + fixture.suffix(), finished,
                component(component, 1, "1", "0")));
        return finished;
    }

    private long product(Fixture fixture, String type) {
        String sku = "MFG-WO-" + fixture.suffix() + "-" + type;
        long skuId = catalog.createProduct(ADMIN, 1, sku, sku, fixture.familyCode(), fixture.categoryCode(),
                "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private BomRevisionRequest bom(String key, long parentSkuId, BomComponent... components) {
        return new BomRevisionRequest(key, parentSkuId, "A", EFFECTIVE_FROM, null, List.of(components));
    }

    private BomComponent component(long skuId, int line, String quantity, String scrap) {
        return new BomComponent(line, skuId, "EA", new BigDecimal(quantity), new BigDecimal(scrap));
    }

    private WorkOrderDraftRequest request(Fixture fixture, long finishedSkuId, String quantity) {
        return new WorkOrderDraftRequest("request-" + fixture.suffix(), fixture.reference(), finishedSkuId,
                new BigDecimal(quantity), REQUIRED_ON);
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    private long auditCount() {
        return count("organization_audit");
    }

    private void assertDecimal(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private record Fixture(int suffix, String familyCode, String categoryCode) {
        private String reference() {
            return "WO-MFG-" + suffix;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfiguration {
        /** Provides a stable UTC instant for persistence and cancellation event assertions. */
        @Bean
        @Primary
        @Qualifier("manufacturingClock")
        Clock manufacturingTestClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}