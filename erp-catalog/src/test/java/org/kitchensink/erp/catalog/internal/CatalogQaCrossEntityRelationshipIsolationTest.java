// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.RelationshipType;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks entity isolation for SKU reads, comparison and relationships. */
@SpringBootTest(classes = CatalogTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:catalog_qa_relationship_entity_isolation;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration",
        "spring.aop.proxy-target-class=false"
})
class CatalogQaCrossEntityRelationshipIsolationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;

    /** CAT-001/CAT-008/CAT-013: foreign SKUs cannot be read or related in another entity. */
    @Test
    void crossEntitySkuReferencesAreRejectedWithoutRelationshipOrAuditWrites() {
        long sourceEntity = createEntity("QA-CATALOG-SOURCE");
        long foreignEntity = createEntity("QA-CATALOG-FOREIGN");
        long sourceSku = createSku(sourceEntity, "QA-SOURCE");
        long foreignSku = createSku(foreignEntity, "QA-FOREIGN");
        assertEquals(foreignSku, catalog.sku(ADMIN, foreignEntity, foreignSku).id());
        int auditCountBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class,
                () -> catalog.sku(ADMIN, sourceEntity, foreignSku));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.compareSkus(ADMIN, sourceEntity, List.of(sourceSku, foreignSku)));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.addRelationship(ADMIN, sourceEntity, sourceSku, foreignSku,
                        RelationshipType.BUNDLE_COMPONENT, BigDecimal.ONE, ""));

        assertTrue(catalog.relationships(ADMIN, sourceEntity, sourceSku).isEmpty());
        assertTrue(catalog.relationships(ADMIN, foreignEntity, foreignSku).isEmpty());
        assertEquals(auditCountBefore, platform.audit(ADMIN).size());
    }

    private long createEntity(String code) {
        platform.createLegalEntity(ADMIN, code, code + " entity", "EUR");
        return platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    private long createSku(long entityId, String prefix) {
        String familyCode = prefix + "-FAMILY";
        String categoryCode = prefix + "-CATEGORY";
        catalog.createFamily(ADMIN, entityId, familyCode, familyCode);
        catalog.createCategory(ADMIN, entityId, categoryCode, categoryCode, null);
        catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        return catalog.createProduct(ADMIN, entityId, prefix + "-SKU", prefix + " SKU",
                familyCode, categoryCode, "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
    }
}