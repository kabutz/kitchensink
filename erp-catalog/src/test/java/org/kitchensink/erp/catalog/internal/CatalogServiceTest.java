// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.internal;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogUnit;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.RelationshipType;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises public catalog operations against Flyway, H2 and platform authorization/audit. */
@SpringBootTest(classes = CatalogTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:catalog_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration",
        "spring.aop.proxy-target-class=false"
})
class CatalogServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

    @Autowired CatalogService catalog;
    @Autowired PlatformService platform;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    /** CAT-003: checks dimensional conversion, including a six-decimal HALF_UP tie. */
    @Test
    void masterDataAndUnitConversion() {
        catalog.createFamily(ADMIN, 1, "mass-parts", "Mass parts");
        catalog.createFamily(ADMIN, 1, "mass-parts-2", "Mass parts two");
        long category = catalog.createCategory(ADMIN, 1, "spares", "Spare parts", null);
        long child = catalog.createCategory(ADMIN, 1, "seals", "Seals", category);
        long kg = catalog.createUnit(ADMIN, 1, "kg", "Kilogram", "mass", new BigDecimal("1"));
        catalog.createUnit(ADMIN, 1, "g", "Gram", "mass", new BigDecimal("0.001"));
        catalog.createUnit(ADMIN, 1, "SIX", "Six base units", "mass", new BigDecimal("6"));
        catalog.createUnit(ADMIN, 1, "HALF", "Two base units", "mass", new BigDecimal("2"));
        catalog.createUnit(ADMIN, 1, "EA-MASS", "Each", "count", BigDecimal.ONE);

        var firstFamilyPage = catalog.searchFamilies(VIEWER, 1, "mass", 0, 1);
        assertEquals("MASS-PARTS", firstFamilyPage.entries().getFirst().code());
        assertTrue(firstFamilyPage.hasNext());
        assertFalse(catalog.searchFamilies(VIEWER, 1, "%", 0, 20).hasNext());
        assertEquals(1, catalog.searchFamilies(VIEWER, 1, "mass", 1, 1).entries().size());
        assertTrue(catalog.searchUnits(VIEWER, 1, "", 0, 2).hasNext());
        assertEquals(kg, catalog.unit(VIEWER, 1, "KG").id());
        assertEquals(new BigDecimal("2500.000000"),
                catalog.convertQuantity(VIEWER, 1, new BigDecimal("2.5"), "KG", "G"));
        assertEquals(new BigDecimal("0.166667"),
                catalog.convertQuantity(VIEWER, 1, BigDecimal.ONE, "KG", "SIX"));
        assertEquals(new BigDecimal("0.000001"),
                catalog.convertQuantity(VIEWER, 1, new BigDecimal("0.000001"), "KG", "HALF"));
        assertEquals(new BigDecimal("1.000000"),
                catalog.convertQuantity(VIEWER, 1, BigDecimal.ONE, "KG", "KG").setScale(6));
        assertTrue(catalog.categories(VIEWER, 1).stream().anyMatch(item -> item.id() == child));
        assertThrows(IllegalArgumentException.class, () -> catalog.createFamily(ADMIN, 1, "mass-parts", "Duplicate"));
        assertThrows(IllegalArgumentException.class, () -> catalog.createCategory(ADMIN, 1, "BAD", "Bad parent", 999L));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "INVALID", "Invalid", "mass", BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.convertQuantity(VIEWER, 1, BigDecimal.ONE, "KG", "EA"));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchUnits(VIEWER, 1, "", -1, 20));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchFamilies(VIEWER, 1, "", 0, 101));
        assertThrows(SecurityException.class, () -> catalog.createUnit(VIEWER, 1, "DENIED", "Denied", "MASS", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchFamilies(VIEWER, 999, "", 0, 10));
    }

    /** CAT-016: resolves the product's base unit, not a variant's sales unit. */
    @Test
    void productBaseUnitLookupUsesProductAndEntityOwnership() {
        Fixture fixture = fixture("BASE-UNIT");
        catalog.createUnit(ADMIN, 1, "CASE", "Case of twelve", "COUNT", new BigDecimal("12"));
        long rootSkuId = product(fixture, "BASE-UNIT-ROOT", "Base unit root");
        long productId = catalog.sku(VIEWER, 1, rootSkuId).productId();
        long variantSkuId = catalog.createVariant(ADMIN, 1, productId, "BASE-UNIT-CASE", "Case variant", "CASE",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                "", Map.of("COLOR", "BLUE"));

        CatalogUnit baseUnit = catalog.productBaseUnit(VIEWER, 1, productId);

        assertEquals("EA", baseUnit.code());
        assertEquals("COUNT", baseUnit.dimension());
        assertEquals("CASE", catalog.sku(VIEWER, 1, variantSkuId).unitCode());
        assertEquals(new BigDecimal("24.000000"),
                catalog.convertQuantity(VIEWER, 1, new BigDecimal("2"), "CASE", baseUnit.code()));
        assertThrows(IllegalArgumentException.class, () -> catalog.productBaseUnit(ADMIN, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> catalog.productBaseUnit(ADMIN, 1, Long.MAX_VALUE));

        String otherEntityCode = "CAT-BASE-OTHER";
        platform.createLegalEntity(ADMIN, otherEntityCode, "Catalog base-unit other", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherEntityCode))
                .findFirst()
                .orElseThrow()
                .id();
        platform.setViewerEntityAccess(ADMIN, otherEntity, false);
        assertThrows(SecurityException.class, () -> catalog.productBaseUnit(VIEWER, otherEntity, productId));
    }

    /** Tests attribute constraints, unique variants, lifecycle history, packaging and cycle prevention. */
    @Test
    void productsVariantsRelationsAndLifecycle() {
        Fixture fixture = fixture("PRODUCT");
        long color = fixture.colorId();
        long root = catalog.createProduct(ADMIN, 1, "pump-100", "Pump 100", fixture.familyCode(),
                fixture.categoryCode(), "EA", TrackingPolicy.SERIAL, new BigDecimal("120"),
                new BigDecimal("80"), new BigDecimal("65"), new BigDecimal("4500"), "SKU-10001",
                Map.of("COLOR", "red"));
        long variant = catalog.createVariant(ADMIN, 1, catalog.sku(VIEWER, 1, root).productId(),
                "PUMP-100-BLUE", "Blue Pump", "EA", TrackingPolicy.SERIAL, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "SKU-10002", Map.of("COLOR", "BLUE"));

        assertEquals(color, catalog.attributeDefinitions(VIEWER, 1, fixture.familyId()).getFirst().id());
        assertEquals(Map.of("COLOR", "red"), catalog.skuAttributes(VIEWER, 1, root));
        assertEquals("Blue Pump", catalog.sku(VIEWER, 1, variant).name());
        assertEquals(1, catalog.packaging(VIEWER, 1, root).size());
        assertThrows(IllegalArgumentException.class, () -> catalog.createVariant(ADMIN, 1,
                catalog.sku(VIEWER, 1, root).productId(), "ANOTHER-SKU", "Duplicate variant",
                "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of("COLOR", "RED")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "NO-COLOR",
                "No color", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "BAD-COLOR",
                "Bad color", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "green")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "DUP-BARCODE",
                "Duplicate barcode", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "SKU-10001", Map.of("COLOR", "RED")));

        int auditBeforeActivation = platform.audit(ADMIN).size();
        catalog.changeLifecycle(ADMIN, 1, root, CatalogLifecycle.ACTIVE);
        int auditAfterActivation = platform.audit(ADMIN).size();
        catalog.changeLifecycle(ADMIN, 1, root, CatalogLifecycle.ACTIVE);
        assertEquals(auditAfterActivation, platform.audit(ADMIN).size());
        catalog.changeLifecycle(ADMIN, 1, variant, CatalogLifecycle.ACTIVE);
        var activationHistory = catalog.lifecycleHistory(VIEWER, 1, root);
        assertEquals(2, activationHistory.size());
        assertNull(activationHistory.getFirst().fromStatus());
        assertEquals("DRAFT", activationHistory.getFirst().toStatus());
        assertEquals("DRAFT", activationHistory.get(1).fromStatus());
        assertEquals("ACTIVE", activationHistory.get(1).toStatus());
        assertEquals("admin", activationHistory.get(1).actorId());
        assertEquals(auditBeforeActivation + 1, auditAfterActivation);
        var productVariants = catalog.searchProductVariants(VIEWER, 1,
                catalog.sku(VIEWER, 1, root).productId(), "pump", 0, 1);
        assertEquals(1, productVariants.entries().size());
        assertTrue(productVariants.hasNext());
        assertThrows(IllegalArgumentException.class, () -> catalog.searchProductVariants(VIEWER, 1,
                999, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> catalog.changeLifecycle(ADMIN, 1, root, CatalogLifecycle.DRAFT));
        long packageId = catalog.addPackaging(ADMIN, 1, root, "CASE", "Case of 12", new BigDecimal("12"),
                "PACK-1001", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        assertTrue(packageId > 0);
        assertEquals(new BigDecimal("12.000000"), catalog.packaging(VIEWER, 1, root).stream()
                .filter(item -> item.code().equals("CASE")).findFirst().orElseThrow().unitsPerPackage());
        assertThrows(IllegalArgumentException.class, () -> catalog.addPackaging(ADMIN, 1, root,
                "PALLET", "Pallet", BigDecimal.ZERO, "", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> catalog.addPackaging(ADMIN, 1, root,
                "CASE-2", "Duplicate barcode", BigDecimal.ONE, "PACK-1001",
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        long component = catalog.createProduct(ADMIN, 1, "SEAL-100", "Pump Seal", fixture.familyCode(),
                fixture.categoryCode(), "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "RED"));
        catalog.changeLifecycle(ADMIN, 1, component, CatalogLifecycle.ACTIVE);
        catalog.addRelationship(ADMIN, 1, root, component, RelationshipType.BUNDLE_COMPONENT,
                new BigDecimal("2.5"), "Replacement seal");
        catalog.addRelationship(ADMIN, 1, root, variant, RelationshipType.SPARE_COMPATIBLE, null, "");
        assertEquals(2, catalog.relationships(VIEWER, 1, root).size());
        assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN, 1, root,
                variant, RelationshipType.SPARE_COMPATIBLE, null, ""));
        assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN, 1, component,
                root, RelationshipType.BUNDLE_COMPONENT, BigDecimal.ONE, ""));
        int auditBeforeSupersession = platform.audit(ADMIN).size();
        long supersessionId = catalog.addRelationship(ADMIN, 1, root, component,
                RelationshipType.SUPERSEDES, null, "");
        int auditAfterSupersession = platform.audit(ADMIN).size();
        var supersessions = catalog.relationships(VIEWER, 1, root).stream()
                .filter(relationship -> relationship.type() == RelationshipType.SUPERSEDES)
                .toList();
        assertEquals(1, supersessions.size());
        assertEquals(supersessionId, supersessions.getFirst().id());
        assertEquals(root, supersessions.getFirst().sourceSkuId());
        assertEquals(component, supersessions.getFirst().targetSkuId());
        assertEquals(auditBeforeSupersession + 1, auditAfterSupersession);
        assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN, 1, root,
                component, RelationshipType.SUPERSEDES, null, ""));
        assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN, 1, component,
                root, RelationshipType.SUPERSEDES, null, ""));
        assertEquals(1, catalog.relationships(VIEWER, 1, root).stream()
                .filter(relationship -> relationship.type() == RelationshipType.SUPERSEDES)
                .count());
        assertEquals(auditAfterSupersession, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN, 1, root,
                component, RelationshipType.BUNDLE_COMPONENT, null, ""));
        assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN, 1, root,
                component, RelationshipType.ALTERNATE, BigDecimal.ONE, ""));

        catalog.changeLifecycle(ADMIN, 1, root, CatalogLifecycle.INACTIVE);
        catalog.changeLifecycle(ADMIN, 1, root, CatalogLifecycle.DISCONTINUED);
        var terminalHistory = catalog.lifecycleHistory(VIEWER, 1, root);
        assertEquals(List.of("DRAFT", "ACTIVE", "INACTIVE", "DISCONTINUED"), terminalHistory.stream()
                .map(event -> event.toStatus()).toList());
        assertEquals(List.of("DRAFT", "ACTIVE", "INACTIVE"), terminalHistory.stream().skip(1)
                .map(event -> event.fromStatus()).toList());
        assertNull(terminalHistory.getFirst().fromStatus());
        int auditAtTerminal = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> catalog.changeLifecycle(ADMIN, 1, root, CatalogLifecycle.ACTIVE));
        assertEquals(terminalHistory, catalog.lifecycleHistory(VIEWER, 1, root));
        assertEquals(auditAtTerminal, platform.audit(ADMIN).size());
    }

    /** Checks draft and active publication contents, channel eligibility and historical inactive references. */
    @Test
    void publicationLifecycleAndChannelEligibility() {
        Fixture fixture = fixture("PUB");
        long sku = product(fixture, "PUB-SKU", "Channel Pump");
        long draft = catalog.createPublication(ADMIN, 1, "B2B-SPRING", "Spring B2B", CatalogChannel.B2B);
        assertThrows(IllegalArgumentException.class, () -> catalog.includeSku(ADMIN, 1, draft, sku));
        catalog.changeLifecycle(ADMIN, 1, sku, CatalogLifecycle.ACTIVE);
        catalog.includeSku(ADMIN, 1, draft, sku);
        assertThrows(IllegalArgumentException.class, () -> catalog.includeSku(ADMIN, 1, draft, sku));
        assertEquals(sku, catalog.searchPublicationSkus(VIEWER, 1, draft, "pump", 0, 10)
                .entries().getFirst().id());
        catalog.excludeSku(ADMIN, 1, draft, sku);
        assertTrue(catalog.searchPublicationSkus(VIEWER, 1, draft, "", 0, 10).entries().isEmpty());
        catalog.includeSku(ADMIN, 1, draft, sku);
        assertEquals(draft, catalog.publication(VIEWER, 1, draft).id());
        assertEquals(1, catalog.searchPublications(VIEWER, 1, "spring", CatalogChannel.B2B,
                PublicationStatus.DRAFT, 0, 10).entries().getFirst().eligibleSkuCount());
        catalog.changePublicationStatus(ADMIN, 1, draft, PublicationStatus.ACTIVE);
        assertEquals(sku, catalog.searchChannelSkus(VIEWER, 1, CatalogChannel.B2B, "", 0, 10)
                .entries().getFirst().id());
        catalog.changeLifecycle(ADMIN, 1, sku, CatalogLifecycle.INACTIVE);
        assertTrue(catalog.searchChannelSkus(VIEWER, 1, CatalogChannel.B2B, "", 0, 10).entries().isEmpty());
        assertEquals(sku, catalog.searchPublicationSkus(VIEWER, 1, draft, "", 0, 10)
                .entries().getFirst().id());
        assertThrows(IllegalArgumentException.class, () -> catalog.excludeSku(ADMIN, 1, draft, sku));
        catalog.changePublicationStatus(ADMIN, 1, draft, PublicationStatus.CLOSED);
        assertThrows(IllegalArgumentException.class, () -> catalog.changePublicationStatus(ADMIN, 1, draft, PublicationStatus.ACTIVE));
        assertThrows(SecurityException.class, () -> catalog.publication(VIEWER, 2, draft));

        long empty = catalog.createPublication(ADMIN, 1, "EMPTY-CAT", "Empty", CatalogChannel.REPAIR);
        assertThrows(IllegalArgumentException.class, () -> catalog.changePublicationStatus(ADMIN, 1,
                empty, PublicationStatus.ACTIVE));
        catalog.changePublicationStatus(ADMIN, 1, empty, PublicationStatus.DRAFT);
        assertEquals(PublicationStatus.DRAFT, catalog.publication(VIEWER, 1, empty).status());
        var publicationPage = catalog.searchPublications(VIEWER, 1, "", null, null, 0, 1);
        assertEquals(1, publicationPage.entries().size());
        assertTrue(publicationPage.hasNext());
    }

    /** CAT-015: channel family/category facets filter eligible records before pagination. */
    @Test
    void channelSearchFacetsFilterBeforePaging() {
        Fixture first = fixture("FACET-A");
        Fixture second = fixture("FACET-B");
        long firstSku = product(first, "FACET-A-1", "Facet A product");
        long secondSku = product(second, "FACET-B-1", "Facet B product");
        catalog.changeLifecycle(ADMIN, 1, firstSku, CatalogLifecycle.ACTIVE);
        catalog.changeLifecycle(ADMIN, 1, secondSku, CatalogLifecycle.ACTIVE);
        long publication = catalog.createPublication(ADMIN, 1, "FACET-B2C", "Facet catalog", CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publication, firstSku);
        catalog.includeSku(ADMIN, 1, publication, secondSku);
        catalog.changePublicationStatus(ADMIN, 1, publication, PublicationStatus.ACTIVE);

        var familyPage = catalog.searchChannelSkus(VIEWER, 1, CatalogChannel.B2C, "",
                " f-facet-a ", "", 0, 1);
        assertEquals(firstSku, familyPage.entries().getFirst().id());
        assertFalse(familyPage.hasNext());
        assertEquals(secondSku, catalog.searchChannelSkus(VIEWER, 1, CatalogChannel.B2C, "",
                "", "c-facet-b", 0, 10).entries().getFirst().id());
        assertTrue(catalog.searchChannelSkus(VIEWER, 1, CatalogChannel.B2C, "",
                "F-FACET-A", "C-FACET-B", 0, 10).entries().isEmpty());
        assertTrue(catalog.searchChannelSkus(VIEWER, 1, CatalogChannel.B2C, "", "", "", 0, 1).hasNext());
        assertThrows(IllegalArgumentException.class, () -> catalog.searchChannelSkus(VIEWER, 1,
                CatalogChannel.B2C, "", ".", "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchChannelSkus(VIEWER, 1,
                CatalogChannel.B2C, "", "", "BAD!", 0, 10));
    }

    /** Verifies bounded local image persistence, replacement and defensive reads. */
    @Test
    void localImageValidationAndReplacement() {
        Fixture fixture = fixture("IMAGE");
        long sku = product(fixture, "IMG-SKU", "Image Pump");
        byte[] source = {1, 2, 3, 4};
        catalog.saveImage(ADMIN, 1, sku, "pump.png", "image/png", source);
        source[0] = 9;
        var image = catalog.image(VIEWER, 1, sku);
        assertEquals("pump.png", image.filename());
        assertArrayEquals(new byte[]{1, 2, 3, 4}, image.content());
        byte[] exposed = image.content();
        exposed[1] = 9;
        assertArrayEquals(new byte[]{1, 2, 3, 4}, catalog.image(VIEWER, 1, sku).content());
        catalog.saveImage(ADMIN, 1, sku, "pump.webp", "image/webp", new byte[]{5, 6});
        assertEquals("pump.webp", catalog.image(VIEWER, 1, sku).filename());
        assertThrows(IllegalArgumentException.class, () -> catalog.saveImage(ADMIN, 1, sku,
                "../pump.png", "image/png", new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> catalog.saveImage(ADMIN, 1, sku,
                "pump.svg", "image/svg+xml", new byte[]{1}));
        assertThrows(IllegalArgumentException.class, () -> catalog.saveImage(ADMIN, 1, sku,
                "empty.png", "image/png", new byte[0]));
        assertNull(catalog.image(VIEWER, 1, product(fixture, "NO-IMAGE", "No image")));
    }

    /** Verifies CSV dry run, quoted fields, validation report and atomic all-or-nothing imports. */
    @Test
    void csvDryRunImportAndAtomicValidation() {
        Fixture fixture = fixture("CSV");
        String header = "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes";
        String valid = header + "\nCSV-1,\"Pump, Mini\"," + fixture.familyCode() + ","
                + fixture.categoryCode() + ",EA,BULK,CSV-BAR-1,COLOR=RED\n";
        var dryRun = catalog.importCsv(ADMIN, 1, valid, true);
        assertTrue(dryRun.dryRun());
        assertEquals(0, dryRun.createdCount());
        assertEquals(0, catalog.searchSkus(VIEWER, 1, "CSV-1", null, null, null, null, 0, 10)
                .entries().size());
        var imported = catalog.importCsv(ADMIN, 1, valid, false);
        assertFalse(imported.dryRun());
        assertEquals(1, imported.createdCount());
        assertEquals("Pump, Mini", catalog.searchSkus(VIEWER, 1, "CSV-1", null, null, null, null, 0, 10)
                .entries().getFirst().name());

        String invalidBatch = header + "\nCSV-2,Valid," + fixture.familyCode() + ","
                + fixture.categoryCode() + ",EA,BULK,CSV-BAR-2,COLOR=BLUE\n"
                + "BAD SKU,Invalid," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,,COLOR=RED\n";
        var rejected = catalog.importCsv(ADMIN, 1, invalidBatch, false);
        assertEquals(0, rejected.createdCount());
        assertFalse(rejected.rows().get(1).valid());
        assertEquals(0, catalog.searchSkus(VIEWER, 1, "CSV-2", null, null, null, null, 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class, () -> catalog.importCsv(ADMIN, 1, "sku,name", true));
        assertThrows(IllegalArgumentException.class, () -> catalog.importCsv(ADMIN, 1,
                header + "\nCSV-3,\"unterminated," + fixture.familyCode(), true));
        assertThrows(SecurityException.class, () -> catalog.importCsv(VIEWER, 1, valid, true));
    }

    /** CAT-012: A later barcode constraint failure rolls back every earlier and partial row write. */
    @Test
    void csvLateDuplicateBarcodeRollsBackEveryRow() {
        Fixture fixture = fixture("CSV-ROLLBACK");
        String header = "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes";
        long existingSku = catalog.createProduct(ADMIN, 1, "CSV-ROLLBACK-EXISTING", "Existing barcode product",
                fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                "CSV-EXISTING-BARCODE", Map.of("COLOR", "RED"));
        int productCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_product "
                + "WHERE entity_id = ? AND family_id = ?", Integer.class, 1, fixture.familyId());
        int skuCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku s "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId());
        int packagingCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_packaging g "
                + "JOIN catalog_sku s ON s.entity_id = g.entity_id AND s.id = g.sku_id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId());
        int lifecycleCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku_lifecycle_history h "
                + "JOIN catalog_sku s ON s.entity_id = h.entity_id AND s.id = h.sku_id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId());
        int attributeCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku_attribute a "
                + "JOIN catalog_sku s ON s.entity_id = a.entity_id AND s.id = a.sku_id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId());
        int auditCount = platform.audit(ADMIN).size();
        String csv = header + "\n"
                + "CSV-ROLLBACK-FIRST,First import," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,CSV-FIRST-BARCODE,COLOR=RED\n"
                + "CSV-ROLLBACK-SECOND,Second import," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,CSV-EXISTING-BARCODE,COLOR=BLUE\n";

        assertThrows(IllegalArgumentException.class, () -> catalog.importCsv(ADMIN, 1, csv, false));

        assertEquals(productCount, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_product "
                + "WHERE entity_id = ? AND family_id = ?", Integer.class, 1, fixture.familyId()));
        assertEquals(skuCount, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku s "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId()));
        assertEquals(packagingCount, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_packaging g "
                + "JOIN catalog_sku s ON s.entity_id = g.entity_id AND s.id = g.sku_id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId()));
        assertEquals(lifecycleCount, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku_lifecycle_history h "
                + "JOIN catalog_sku s ON s.entity_id = h.entity_id AND s.id = h.sku_id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId()));
        assertEquals(attributeCount, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku_attribute a "
                + "JOIN catalog_sku s ON s.entity_id = a.entity_id AND s.id = a.sku_id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "WHERE p.entity_id = ? AND p.family_id = ?", Integer.class, 1, fixture.familyId()));
        assertEquals(auditCount, platform.audit(ADMIN).size());
        assertEquals("CSV-ROLLBACK-EXISTING", catalog.sku(VIEWER, 1, existingSku).sku());
        assertEquals("CSV-EXISTING-BARCODE",
                catalog.packaging(VIEWER, 1, existingSku).getFirst().barcode());
        assertTrue(catalog.searchSkus(VIEWER, 1, "CSV-ROLLBACK-FIRST", null, null, null, null, 0, 10)
                .entries().isEmpty());
        assertTrue(catalog.searchSkus(VIEWER, 1, "CSV-ROLLBACK-SECOND", null, null, null, null, 0, 10)
                .entries().isEmpty());

        String retryCsv = header + "\n"
                + "CSV-ROLLBACK-FIRST,First import," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,CSV-FIRST-BARCODE,COLOR=RED\n"
                + "CSV-ROLLBACK-SECOND,Second import," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,CSV-RECOVERED-BARCODE,COLOR=BLUE\n";
        var recovered = catalog.importCsv(ADMIN, 1, retryCsv, false);
        assertEquals(2, recovered.createdCount());
        assertEquals(auditCount + 3, platform.audit(ADMIN).size());
        assertEquals("CSV-ROLLBACK-FIRST", catalog.searchSkus(VIEWER, 1, "CSV-ROLLBACK-FIRST",
                null, null, null, null, 0, 10).entries().getFirst().sku());
        assertEquals("CSV-ROLLBACK-SECOND", catalog.searchSkus(VIEWER, 1, "CSV-ROLLBACK-SECOND",
                null, null, null, null, 0, 10).entries().getFirst().sku());
    }

    /** Exercises optional filters, ordered comparisons and every SKU lifecycle transition family. */
    @Test
    void skuSearchComparisonAndLifecycleBoundaries() {
        Fixture fixture = fixture("FILTERS");
        long first = product(fixture, "FILTER-1", "Filter Pump");
        long productId = catalog.sku(VIEWER, 1, first).productId();
        long variant = catalog.createVariant(ADMIN, 1, productId, "FILTER-2", "Filter Pump Blue", "EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                "", Map.of("COLOR", "BLUE"));
        var firstProductVariantPage = catalog.searchProductVariants(VIEWER, 1, productId, "filter", 0, 1);
        assertEquals(List.of(first), firstProductVariantPage.entries().stream().map(sku -> sku.id()).toList());
        assertTrue(firstProductVariantPage.hasNext());
        var lastProductVariantPage = catalog.searchProductVariants(VIEWER, 1, productId, "filter", 1, 1);
        assertEquals(List.of(variant), lastProductVariantPage.entries().stream().map(sku -> sku.id()).toList());
        assertFalse(lastProductVariantPage.hasNext());
        var emptyProductVariantPage = catalog.searchProductVariants(VIEWER, 1, productId, "filter", 2, 1);
        assertTrue(emptyProductVariantPage.entries().isEmpty());
        assertFalse(emptyProductVariantPage.hasNext());
        var firstVariantPage = catalog.searchProductVariants(VIEWER, 1, productId, "filter", 0, 1);
        assertEquals(List.of(first), firstVariantPage.entries().stream().map(sku -> sku.id()).toList());
        assertTrue(firstVariantPage.hasNext());
        var lastVariantPage = catalog.searchProductVariants(VIEWER, 1, productId, "filter", 1, 1);
        assertEquals(List.of(variant), lastVariantPage.entries().stream().map(sku -> sku.id()).toList());
        assertFalse(lastVariantPage.hasNext());
        var emptyVariantPage = catalog.searchProductVariants(VIEWER, 1, productId, "filter", 2, 1);
        assertTrue(emptyVariantPage.entries().isEmpty());
        assertFalse(emptyVariantPage.hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> catalog.searchProductVariants(VIEWER, 1, productId, "", -1, 1));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.searchProductVariants(VIEWER, 1, productId, "", 1001, 1));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.searchProductVariants(VIEWER, 1, productId, "", 0, 0));

        assertEquals(2, catalog.searchSkus(VIEWER, 1, "filter", null, null, null, null, 0, 10)
                .entries().size());
        assertEquals(2, catalog.searchSkus(VIEWER, 1, "filter", fixture.familyCode(), null,
                null, null, 0, 10).entries().size());
        assertEquals(2, catalog.searchSkus(VIEWER, 1, "filter", null, fixture.categoryCode(),
                null, null, 0, 10).entries().size());
        assertEquals(2, catalog.searchSkus(VIEWER, 1, "filter", fixture.familyCode(),
                fixture.categoryCode(), CatalogLifecycle.DRAFT, null, 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class, () -> catalog.searchSkus(VIEWER, 1, "",
                "bad code", null, null, null, 0, 10));

        long publication = catalog.createPublication(ADMIN, 1, "FILTER-CAT", "Filter Catalog",
                CatalogChannel.B2B);
        catalog.changeLifecycle(ADMIN, 1, first, CatalogLifecycle.ACTIVE);
        catalog.includeSku(ADMIN, 1, publication, first);
        assertEquals(1, catalog.searchSkus(VIEWER, 1, "", null, null, CatalogLifecycle.ACTIVE,
                publication, 0, 10).entries().size());
        assertThrows(IllegalArgumentException.class, () -> catalog.searchSkus(VIEWER, 1, "",
                null, null, null, 99999L, 0, 10));
        assertEquals(List.of(first, variant), catalog.compareSkus(VIEWER, 1, List.of(first, variant))
                .stream().map(item -> item.id()).toList());
        assertThrows(IllegalArgumentException.class, () -> catalog.compareSkus(VIEWER, 1, null));
        assertThrows(IllegalArgumentException.class, () -> catalog.compareSkus(VIEWER, 1, List.of(first)));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.compareSkus(VIEWER, 1, List.of(first, variant, first)));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.compareSkus(VIEWER, 1, List.of(first, variant, first, variant, first)));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.compareSkus(VIEWER, 1, java.util.Arrays.asList(first, null)));

        long draft = product(fixture, "TRANS-DRAFT", "Draft transition");
        assertThrows(IllegalArgumentException.class,
                () -> catalog.changeLifecycle(ADMIN, 1, draft, CatalogLifecycle.DISCONTINUED));
        catalog.changeLifecycle(ADMIN, 1, draft, CatalogLifecycle.INACTIVE);
        catalog.changeLifecycle(ADMIN, 1, draft, CatalogLifecycle.ACTIVE);
        catalog.changeLifecycle(ADMIN, 1, draft, CatalogLifecycle.DISCONTINUED);
        assertThrows(IllegalArgumentException.class,
                () -> catalog.changeLifecycle(ADMIN, 1, draft, CatalogLifecycle.ACTIVE));

        long active = product(fixture, "TRANS-ACTIVE", "Active transition");
        catalog.changeLifecycle(ADMIN, 1, active, CatalogLifecycle.ACTIVE);
        catalog.changeLifecycle(ADMIN, 1, active, CatalogLifecycle.DISCONTINUED);
        assertThrows(IllegalArgumentException.class,
                () -> catalog.changeLifecycle(ADMIN, 1, active, CatalogLifecycle.DRAFT));
        assertThrows(IllegalArgumentException.class, () -> catalog.changeLifecycle(ADMIN, 1, active, null));
    }

    /** Covers validation boundaries for attributes, dimensions, units and exact conversions. */
    @Test
    void catalogValidationBoundaries() {
        Fixture fixture = fixture("VALIDATION");
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createAttributeDefinition(ADMIN, 1, fixture.familyId(), "SIZE", "Size", false, "S,s"));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createAttributeDefinition(ADMIN, 1, fixture.familyId(), "SIZE", "Size", false, "S,,M"));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createAttributeDefinition(ADMIN, 1, fixture.familyId(), "SIZE", " ", false, ""));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.attributeDefinitions(VIEWER, 1, 99999));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createCategory(ADMIN, 1, "BAD-CHILD", "Bad parent", -1L));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createCategory(ADMIN, 1, "BAD-NAME", " ", null));

        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "BAD CODE", "Bad", "COUNT", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "BAD-DIM", "Bad", "bad dimension", BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "BAD-FACTOR", "Bad", "COUNT", null));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "BAD-FACTOR", "Bad", "COUNT", new BigDecimal("-1")));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "BAD-FACTOR", "Bad", "COUNT", new BigDecimal("1.000000001")));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.createUnit(ADMIN, 1, "BAD-FACTOR", "Bad", "COUNT",
                        new BigDecimal("123456789012.12345678")));
        assertThrows(IllegalArgumentException.class, () -> catalog.convertQuantity(VIEWER, 1,
                null, "EA", "EA"));
        assertThrows(IllegalArgumentException.class, () -> catalog.unit(VIEWER, 1, "MISSING"));

        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "BAD-DIMENSION",
                "Bad dimension", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                new BigDecimal("-1"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "RED")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "BAD-SCALE",
                "Bad scale", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                new BigDecimal("1.0001"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "RED")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "BAD-PRECISION",
                "Bad precision", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                new BigDecimal("1234567890"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "RED")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "BAD-TRACKING",
                "Bad tracking", fixture.familyCode(), fixture.categoryCode(), "EA", null,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "RED")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "NO-ATTRIBUTES",
                "No attributes", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", null));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "UNKNOWN-ATTRIBUTE",
                "Unknown attribute", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("UNKNOWN", "x")));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "NULL-ATTRIBUTE",
                "Null attribute", fixture.familyCode(), fixture.categoryCode(), "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "",
                java.util.Collections.singletonMap("COLOR", null)));
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, 1, "INVALID-UNIT",
                "Invalid unit", fixture.familyCode(), fixture.categoryCode(), "NO-UNIT", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of("COLOR", "RED")));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchFamilies(VIEWER, 1, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.searchFamilies(VIEWER, 1, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchUnits(VIEWER, 1, "", 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchUnits(VIEWER, 1, "", 0, 0));
    }

    /** Exercises CSV quoting, malformed rows, row-level diagnostics and NUL rejection. */
    @Test
    void csvParsingAndValidationBoundaries() {
        Fixture fixture = fixture("CSV-BOUNDARY");
        String header = "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes";
        String quoted = header + "\r\nCSV-Q,\"Pump \"\"Deluxe\"\"\","
                + fixture.familyCode() + "," + fixture.categoryCode() + ",EA,BULK,,COLOR=RED\r\n\r\n";
        var parsed = catalog.importCsv(ADMIN, 1, quoted, false);
        assertEquals(1, parsed.createdCount());
        assertEquals("Pump \"Deluxe\"", catalog.searchSkus(VIEWER, 1, "CSV-Q", null,
                null, null, null, 0, 10).entries().getFirst().name());

        String rows = header + "\n"
                + "CSV-Q,Duplicate existing," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,,COLOR=RED\n"
                + "CSV-ROW,Wrong width\n"
                + "CSV-ROW,Duplicate one," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,,COLOR=RED\n"
                + "CSV-ROW,Duplicate two," + fixture.familyCode() + "," + fixture.categoryCode()
                + ",EA,BULK,,COLOR=RED\n"
                + "CSV-INVALID,Invalid references,UNKNOWN,UNKNOWN,NOPE,UNKNOWN,bad,NOT-AN-ATTRIBUTE\n";
        var result = catalog.importCsv(ADMIN, 1, rows, false);
        assertEquals(0, result.createdCount());
        assertFalse(result.rows().get(1).valid());
        assertTrue(result.rows().get(1).issues().contains("Expected eight CSV columns."));
        assertTrue(result.rows().get(3).issues().contains("Duplicate SKU in CSV."));
        assertFalse(catalog.searchSkus(VIEWER, 1, "CSV-ROW", null, null, null, null, 0, 10)
                .entries().size() > 0);

        String malformedAttributes = header + "\nCSV-A,Invalid attributes," + fixture.familyCode() + ","
                + fixture.categoryCode() + ",EA,BULK,,COLOR=RED;COLOR=BLUE\n";
        assertFalse(catalog.importCsv(ADMIN, 1, malformedAttributes, true).rows().getFirst().valid());
        assertThrows(IllegalArgumentException.class,
                () -> catalog.importCsv(ADMIN, 1, header, false));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.importCsv(ADMIN, 1, "", true));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.importCsv(ADMIN, 1, header + "\nCSV-NUL,Na\u0000me,"
                        + fixture.familyCode() + "," + fixture.categoryCode() + ",EA,BULK,,COLOR=RED", true));
        assertFalse(catalog.importCsv(ADMIN, 1, header + "\nCSV-ATTR,Invalid," + fixture.familyCode()
                + "," + fixture.categoryCode() + ",EA,BULK,,COLOR=RED;", true).rows().getFirst().valid());
        assertThrows(IllegalArgumentException.class,
                () -> catalog.importCsv(ADMIN, 1, header + "\nCSV-QUOTE,\"unfinished,"
                        + fixture.familyCode(), true));
    }

    /** Covers relationship graph cycles and all supported local-image input boundaries. */
    @Test
    void relationshipGraphAndImageBoundaries() {
        Fixture fixture = fixture("GRAPH-IMAGE");
        long first = product(fixture, "GRAPH-1", "Graph one");
        long second = product(fixture, "GRAPH-2", "Graph two");
        long third = product(fixture, "GRAPH-3", "Graph three");
        long fourth = product(fixture, "GRAPH-4", "Graph four");
        catalog.addRelationship(ADMIN, 1, first, second, RelationshipType.BUNDLE_COMPONENT,
                BigDecimal.ONE, "");
        catalog.addRelationship(ADMIN, 1, first, third, RelationshipType.BUNDLE_COMPONENT,
                BigDecimal.ONE, "");
        catalog.addRelationship(ADMIN, 1, second, fourth, RelationshipType.BUNDLE_COMPONENT,
                BigDecimal.ONE, "");
        catalog.addRelationship(ADMIN, 1, third, fourth, RelationshipType.BUNDLE_COMPONENT,
                BigDecimal.ONE, "");
        assertThrows(IllegalArgumentException.class,
                () -> catalog.addRelationship(ADMIN, 1, fourth, first, RelationshipType.BUNDLE_COMPONENT,
                        BigDecimal.ONE, ""));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.addRelationship(ADMIN, 1, first, first, RelationshipType.ALTERNATE, null, ""));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.addRelationship(ADMIN, 1, first, fourth, null, null, ""));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.addRelationship(ADMIN, 1, first, fourth, RelationshipType.BUNDLE_COMPONENT,
                        BigDecimal.ZERO, ""));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.addRelationship(ADMIN, 1, first, fourth, RelationshipType.ALTERNATE,
                        BigDecimal.ONE, ""));
        assertEquals(2, catalog.relationships(VIEWER, 1, first).size());

        assertThrows(IllegalArgumentException.class,
                () -> catalog.saveImage(ADMIN, 1, first, "bad\\path.png", "image/png", new byte[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.saveImage(ADMIN, 1, first, "!leading.png", "image/png", new byte[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.saveImage(ADMIN, 1, first, "null.png", null, new byte[]{1}));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.saveImage(ADMIN, 1, first, "null.png", "image/png", null));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.saveImage(ADMIN, 1, first, "large.png", "image/png", new byte[1_048_577]));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.compareSkus(VIEWER, 1, List.of(first, second, third, fourth, first)));
    }

    /** Verifies lifecycle history, supersession edges and audit writes roll back together. */
    @Test
    void lifecycleAndSupersessionRollbackTogether() {
        Fixture fixture = fixture("RELATION-ROLLBACK");
        long source = product(fixture, "ROLLBACK-SOURCE", "Rollback source");
        long target = product(fixture, "ROLLBACK-TARGET", "Rollback target");
        var lifecycleBefore = catalog.lifecycleHistory(VIEWER, 1, source);
        var relationshipsBefore = catalog.relationships(VIEWER, 1, source);
        int auditBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalStateException.class, () -> new TransactionTemplate(transactions).execute(status -> {
            catalog.changeLifecycle(ADMIN, 1, source, CatalogLifecycle.ACTIVE);
            catalog.addRelationship(ADMIN, 1, source, target, RelationshipType.SUPERSEDES, null, "");
            throw new IllegalStateException("rollback lifecycle and relationship");
        }));

        assertEquals(CatalogLifecycle.DRAFT, catalog.sku(VIEWER, 1, source).lifecycle());
        assertEquals(lifecycleBefore, catalog.lifecycleHistory(VIEWER, 1, source));
        assertEquals(relationshipsBefore, catalog.relationships(VIEWER, 1, source));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
    }

    /** Confirms transaction rollback, viewer read-only access and same-entity foreign references. */
    @Test
    void authorizationEntityScopeAndTransactionRollback() {
        Fixture fixture = fixture("SCOPE");
        long familyCount = jdbc.queryForObject("SELECT COUNT(*) FROM catalog_family WHERE entity_id = 1",
                Integer.class);
        assertThrows(RuntimeException.class, () -> new TransactionTemplate(transactions).execute(status -> {
            catalog.createFamily(ADMIN, 1, "ROLLBACK-FAMILY", "Rolled back");
            throw new IllegalStateException("rollback test");
        }));
        assertEquals(familyCount, jdbc.queryForObject("SELECT COUNT(*) FROM catalog_family WHERE entity_id = 1",
                Integer.class).longValue());
        platform.createLegalEntity(ADMIN, "CAT-OTHER", "Catalog Other", "EUR");
        long secondEntity = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals("CAT-OTHER"))
                .findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, secondEntity, false);
        assertThrows(IllegalArgumentException.class, () -> catalog.createProduct(ADMIN, secondEntity,
                "WRONG-FAMILY", "Wrong entity", fixture.familyCode(), fixture.categoryCode(), "EA",
                TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                "", Map.of("COLOR", "RED")));
        String csvHeader = "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes";
        String crossEntityCsv = csvHeader + "\nCSV-CROSS-ENTITY,Wrong entity," + fixture.familyCode() + ","
                + fixture.categoryCode() + ",EA,BULK,,COLOR=RED\n";
        catalog.createUnit(ADMIN, secondEntity, "EA", "Each", "COUNT", BigDecimal.ONE);
        var rejectedImport = catalog.importCsv(ADMIN, secondEntity, crossEntityCsv, false);
        assertEquals(0, rejectedImport.createdCount());
        assertFalse(rejectedImport.rows().getFirst().valid());
        assertTrue(rejectedImport.rows().getFirst().issues()
                .contains("Product family not found in this entity."));
        assertTrue(rejectedImport.rows().getFirst().issues()
                .contains("Unknown or invalid product category."));
        assertTrue(catalog.searchSkus(ADMIN, secondEntity, "CSV-CROSS-ENTITY", null, null, null, null, 0, 10)
                .entries().isEmpty());
        assertThrows(SecurityException.class, () -> catalog.createFamily(VIEWER, 1, "NO-WRITE", "Denied"));
        assertThrows(SecurityException.class, () -> catalog.searchUnits(VIEWER, secondEntity, "", 0, 10));
        assertThrows(IllegalArgumentException.class, () -> catalog.searchUnits(VIEWER, 999, "", 0, 10));
        assertTrue(catalog.searchSkus(VIEWER, 1, "NO-SUCH-SKU", null, null, null, null, 0, 10)
                .entries().isEmpty());
    }

    private Fixture fixture(String suffix) {
        String familyCode = "F-" + suffix;
        String categoryCode = "C-" + suffix;
        long family = catalog.createFamily(ADMIN, 1, familyCode, "Family " + suffix);
        catalog.createCategory(ADMIN, 1, categoryCode, "Category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long color = catalog.createAttributeDefinition(ADMIN, 1, family, "COLOR", "Color", true, "RED,BLUE");
        return new Fixture(family, color, familyCode, categoryCode);
    }

    private long product(Fixture fixture, String sku, String name) {
        return catalog.createProduct(ADMIN, 1, sku, name, fixture.familyCode(), fixture.categoryCode(),
                "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of("COLOR", "RED"));
    }

    private record Fixture(long familyId, long colorId, String familyCode, String categoryCode) {}
}
