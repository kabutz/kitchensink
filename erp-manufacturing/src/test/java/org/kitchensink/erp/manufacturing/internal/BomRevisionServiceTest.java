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
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomExplosion;
import org.kitchensink.erp.manufacturing.api.BomRevision;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Exercises persisted BOM operations against Flyway, H2 and the public Catalog/Platform APIs. */
@SpringBootTest(classes = ManufacturingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:manufacturing_bom_service_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/manufacturing/db/migration",
        "spring.aop.proxy-target-class=false"
})
class BomRevisionServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate EFFECTIVE_FROM = LocalDate.of(2026, 1, 1);
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired BomRevisionService bomRevisions;
    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;

    /** MFG-BOM-INT-001: persistence, replay, immutability, audit and entity ownership. */
    @Test
    void persistsIdempotentRevisionsAndEnforcesOwnershipAndEffectiveDates() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long component = product(fixture, "COMP");
        BomRevisionRequest request = request("request-" + fixture.suffix(), finished, "A", null,
                component(component, 1, "2", "0.01"));
        long auditCount = auditCount();

        BomRevision created = bomRevisions.createRevision(ADMIN, 1, request);
        BomRevision replayed = bomRevisions.createRevision(ADMIN, 1, request);

        assertEquals(created, replayed);
        assertEquals(created, bomRevisions.revision(ADMIN, 1, created.id()));
        assertEquals(List.of(created), bomRevisions.searchRevisions(ADMIN, 1, finished, "A", 0, 10).entries());
        assertEquals(auditCount + 1, auditCount());
        assertThrows(IllegalArgumentException.class, () -> bomRevisions.createRevision(ADMIN, 1,
                request("request-" + fixture.suffix(), finished, "A", null,
                        component(component, 1, "3", "0.01"))));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.revision(ADMIN, 2, created.id()));

        long storedRevisions = revisionCount(1, finished);
        long storedAudit = auditCount();
        assertThrows(IllegalArgumentException.class, () -> bomRevisions.createRevision(ADMIN, 1,
                request("overlap-" + fixture.suffix(), finished, "B", EFFECTIVE_FROM.plusDays(10),
                        component(component, 1, "1", "0"))));
        assertEquals(storedRevisions, revisionCount(1, finished));
        assertEquals(storedAudit, auditCount());

        platform.createLegalEntity(ADMIN, "MFG-OTHER", "Manufacturing Other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals("MFG-OTHER"))
                .findFirst().orElseThrow().id();
        assertNotEquals(1, otherEntity);
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.revision(ADMIN, otherEntity, created.id()));
        assertThrows(SecurityException.class, () -> bomRevisions.createRevision(VIEWER, 1,
                request("viewer-" + fixture.suffix(), finished, "C", null,
                        component(component, 1, "1", "0"))));
    }

    /** MFG-BOM-INT-002: persisted, multilevel gross requirements and recursive cycle handling. */
    @Test
    void explodesPersistedMultilevelBomAndRejectsCycles() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long subassembly = product(fixture, "SUB");
        long raw = product(fixture, "RAW");
        bomRevisions.createRevision(ADMIN, 1, request("sub-" + fixture.suffix(), subassembly, "A", null,
                component(raw, 1, "3", "0")));
        bomRevisions.createRevision(ADMIN, 1, request("fg-" + fixture.suffix(), finished, "A", null,
                component(subassembly, 1, "2", "0"), component(raw, 2, "1", "0.1")));

        BomExplosion explosion = bomRevisions.explode(ADMIN, 1, finished, new BigDecimal("4"), EFFECTIVE_FROM);

        assertEquals(new BigDecimal("4"), explosion.rootQuantity());
        assertEquals(3, explosion.components().size());
        assertEquals(2, explosion.totals().size());
        assertEquals(subassembly, explosion.totals().get(0).skuId());
        assertEquals(new BigDecimal("8"), explosion.totals().get(0).requiredQuantity());
        assertEquals(raw, explosion.totals().get(1).skuId());
        assertEquals(new BigDecimal("28.444444444444"), explosion.totals().get(1).requiredQuantity());

        bomRevisions.createRevision(ADMIN, 1, request("cycle-" + fixture.suffix(), raw, "A", null,
                component(finished, 1, "1", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.explode(ADMIN, 1, finished, BigDecimal.ONE, EFFECTIVE_FROM));
    }

    /** MFG-BOM-PERSIST-03: Catalog validation, bounded literal search and inclusive effectivity. */
    @Test
    void validatesCatalogReferencesUnitsSearchBoundsAndEffectiveDates() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long component = product(fixture, "COMP");
        long otherParent = product(fixture, "OTHER");
        bomRevisions.createRevision(ADMIN, 1, request("search-a-" + fixture.suffix(), finished, "A", null,
                component(component, 1, "1", "0")));
        bomRevisions.createRevision(ADMIN, 1, request("search-b-" + fixture.suffix(), otherParent, "B", null,
                component(finished, 1, "1", "0")));

        assertTrue(bomRevisions.searchRevisions(ADMIN, 1, null, null, 0, 1).hasNext());
        assertFalse(bomRevisions.searchRevisions(ADMIN, 1, null, null, 1, 1).hasNext());
        assertTrue(bomRevisions.searchRevisions(ADMIN, 1, finished, "A%", 0, 10).entries().isEmpty());
        assertTrue(bomRevisions.searchRevisions(ADMIN, 1, null, " ", 0, 10).entries().size() >= 2);
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.searchRevisions(ADMIN, 1, null, null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.searchRevisions(ADMIN, 1, null, null, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.searchRevisions(ADMIN, 1, 0L, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.searchRevisions(ADMIN, 1, null, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> bomRevisions.revision(ADMIN, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.explode(ADMIN, 1, finished, BigDecimal.ONE, EFFECTIVE_FROM.minusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> bomRevisions.explode(ADMIN, 1, finished, BigDecimal.ZERO, EFFECTIVE_FROM));

        long draft = catalog.createProduct(ADMIN, 1, "MFG-" + fixture.suffix() + "-DRAFT", "Draft",
                fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        assertThrows(IllegalArgumentException.class, () -> bomRevisions.createRevision(ADMIN, 1,
                request("draft-" + fixture.suffix(), finished, "C", null, component(draft, 1, "1", "0"))));
        long kilogramSku = product(fixture, "KG", "KG");
        assertThrows(IllegalArgumentException.class, () -> bomRevisions.createRevision(ADMIN, 1,
                request("unit-" + fixture.suffix(), finished, "C", null,
                        component(kilogramSku, 1, "1", "0"))));
        assertThrows(IllegalArgumentException.class, () -> bomRevisions.createRevision(ADMIN, 1,
                request("missing-" + fixture.suffix(), finished, "C", null,
                        component(Long.MAX_VALUE, 1, "1", "0"))));
    }

    /** MFG-BOM-PERSIST-04: component failure after header/line writes rolls the entire command back. */
    @Test
    void rollsBackRevisionHeaderAndEarlierLinesWhenAComponentInsertFails() {
        Fixture fixture = fixture();
        long finished = product(fixture, "FG");
        long firstComponent = product(fixture, "COMP1");
        long secondComponent = product(fixture, "COMP2");
        long beforeRevisionCount = revisionCount(1, finished);
        long beforeComponentCount = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_bom_component",
                Long.class);
        long beforeAuditCount = auditCount();
        String constraint = "ck_test_bom_insert_failure_" + fixture.suffix();
        jdbc.execute("ALTER TABLE manufacturing_bom_component ADD CONSTRAINT " + constraint
                + " CHECK (line_number < 2)");

        try {
            assertThrows(DataIntegrityViolationException.class, () -> bomRevisions.createRevision(ADMIN, 1,
                    request("rollback-" + fixture.suffix(), finished, "A", null,
                            component(firstComponent, 1, "1", "0"),
                            component(secondComponent, 2, "1", "0"))));
        } finally {
            jdbc.execute("ALTER TABLE manufacturing_bom_component DROP CONSTRAINT " + constraint);
        }

        assertEquals(beforeRevisionCount, revisionCount(1, finished));
        assertEquals(beforeComponentCount, jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_bom_component",
                Long.class));
        assertEquals(beforeAuditCount, auditCount());
    }

    private Fixture fixture() {
        int suffix = NEXT_FIXTURE.incrementAndGet();
        String familyCode = "MFG-FAM-" + suffix;
        String categoryCode = "MFG-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, familyCode, "Manufacturing Family " + suffix);
        catalog.createCategory(ADMIN, 1, categoryCode, "Manufacturing Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'KG'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "KG", "Kilogram", "WEIGHT", BigDecimal.ONE);
        }
        return new Fixture(suffix, familyCode, categoryCode);
    }

    private long product(Fixture fixture, String type) {
        return product(fixture, type, "EA");
    }

    private long product(Fixture fixture, String type, String unitCode) {
        String sku = "MFG-" + fixture.suffix() + "-" + type;
        long skuId = catalog.createProduct(ADMIN, 1, sku, sku, fixture.familyCode(), fixture.categoryCode(),
                unitCode, TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private BomRevisionRequest request(String requestKey, long parentSkuId, String revisionCode,
                                       LocalDate effectiveThrough, BomComponent... components) {
        return new BomRevisionRequest(requestKey, parentSkuId, revisionCode, EFFECTIVE_FROM,
                effectiveThrough, List.of(components));
    }

    private BomComponent component(long skuId, int line, String quantity, String scrap) {
        return new BomComponent(line, skuId, "EA", new BigDecimal(quantity), new BigDecimal(scrap));
    }

    private long auditCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Long.class);
    }

    private long revisionCount(long entityId, long parentSkuId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_bom_revision"
                + " WHERE entity_id = ? AND parent_sku_id = ?", Long.class, entityId, parentSkuId);
    }

    private record Fixture(int suffix, String familyCode, String categoryCode) {}
}
