// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.internal;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogImage;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogLifecycleEvent;
import org.kitchensink.erp.catalog.api.CatalogPackaging;
import org.kitchensink.erp.catalog.api.CatalogPublication;
import org.kitchensink.erp.catalog.api.CatalogRelationship;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.RelationshipType;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies licensed Platform/Catalog history and entity-owned Catalog data across a file-H2 no-op upgrade. */
class CatalogFileDatabaseUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final String MIGRATION_LOCATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration";
    private static final byte[] IMAGE_CONTENT = {4, 8, 15, 16, 23, 42};

    @TempDir
    Path directory;

    /** The #306 licensed baseline is a no-op under current migrations and its exact records survive restart. */
    @Test
    void licensedBaselineRecordsSurviveCurrentModuleNoOpUpgradeAndRestart() throws Exception {
        Path database = directory.resolve("catalog-baseline");
        PersistedCatalogState sourceState;
        List<MigrationHistory> sourceHistory;
        List<String> sourceSchema;
        try (ConfigurableApplicationContext source = open(database, "--spring.flyway.target=03001")) {
            CatalogService catalog = source.getBean(CatalogService.class);
            PlatformService platform = source.getBean(PlatformService.class);
            sourceState = persistCatalogState(catalog, platform);
            Flyway flyway = source.getBean(Flyway.class);
            sourceHistory = migrationHistory(flyway);
            sourceSchema = schema(database);

            assertTrue(sourceHistory.stream().anyMatch(migration -> migration.script()
                    .equals("V01025__job_failure_reference.sql")));
            assertTrue(sourceHistory.stream().anyMatch(migration -> migration.script()
                    .equals("V03001__catalog_product_master.sql")));
            assertTrue(sourceHistory.stream().allMatch(MigrationHistory::successful));
            assertEquals(0, flyway.info().pending().length);
        }

        Flyway currentUpgrade = Flyway.configure()
                .dataSource(databaseUrl(database), "sa", "")
                .locations(MIGRATION_LOCATIONS.split(","))
                .validateOnMigrate(true)
                .outOfOrder(false)
                .load();
        currentUpgrade.validate();
        assertEquals(0, currentUpgrade.info().pending().length,
                "The current module should have no migrations pending over the licensed Catalog baseline");
        currentUpgrade.migrate();
        currentUpgrade.validate();
        assertEquals(0, currentUpgrade.info().pending().length);
        assertEquals(sourceHistory, migrationHistory(currentUpgrade),
                "The current-module upgrade changed source Flyway history");
        assertEquals(sourceSchema, schema(database), "The no-op upgrade changed schema DDL");

        try (ConfigurableApplicationContext target = open(database)) {
            CatalogService catalog = target.getBean(CatalogService.class);
            PlatformService platform = target.getBean(PlatformService.class);
            Flyway flyway = target.getBean(Flyway.class);
            assertEquals(sourceHistory, migrationHistory(flyway));
            assertEquals(sourceSchema, schema(database));
            assertPersistedCatalogState(catalog, platform, sourceState);

            int auditBeforeRetry = platform.audit(ADMIN).size();
            List<CatalogLifecycleEvent> replacementHistory = catalog.lifecycleHistory(VIEWER,
                    sourceState.entityId(), sourceState.replacementSku().id());
            catalog.changeLifecycle(ADMIN, sourceState.entityId(), sourceState.replacementSku().id(),
                    CatalogLifecycle.ACTIVE);
            assertThrows(IllegalArgumentException.class, () -> catalog.addRelationship(ADMIN,
                    sourceState.entityId(), sourceState.replacementSku().id(), sourceState.oldSku().id(),
                    RelationshipType.SUPERSEDES, null, "Replaces legacy pump."));
            assertThrows(IllegalArgumentException.class, () -> catalog.createVariant(ADMIN,
                    sourceState.entityId(), sourceState.replacementSku().productId(), "CAT-REPLACEMENT",
                    "Replacement pump", "EA", TrackingPolicy.SERIAL, new BigDecimal("110.000"),
                    new BigDecimal("75.000"), new BigDecimal("60.000"), new BigDecimal("4100.000"),
                    "CAT-REPLACEMENT-BC", Map.of("COLOR", "BLUE")));
            assertThrows(SecurityException.class, () -> catalog.changeLifecycle(VIEWER,
                    sourceState.entityId(), sourceState.replacementSku().id(), CatalogLifecycle.INACTIVE));
            assertThrows(SecurityException.class,
                    () -> catalog.sku(VIEWER, sourceState.deniedEntityId(), sourceState.oldSku().id()));
            assertThrows(IllegalArgumentException.class,
                    () -> catalog.sku(ADMIN, 1, sourceState.oldSku().id()));

            assertEquals(replacementHistory, catalog.lifecycleHistory(VIEWER,
                    sourceState.entityId(), sourceState.replacementSku().id()));
            assertEquals(sourceState.replacementRelationships(), catalog.relationships(VIEWER,
                    sourceState.entityId(), sourceState.replacementSku().id()));
            assertEquals(1, catalog.searchProductVariants(VIEWER, sourceState.entityId(),
                    sourceState.replacementSku().productId(), "CAT-REPLACEMENT", 0, 10).entries().size());
            assertEquals(auditBeforeRetry, platform.audit(ADMIN).size());
        }
    }

    /**
     * Creates representative entity-owned Catalog rows and captures their public API snapshots.
     * @param catalog Catalog service bound to the source file database
     * @param platform Platform service bound to the source file database
     * @return persisted state to compare after reopening the database
     */
    private PersistedCatalogState persistCatalogState(CatalogService catalog, PlatformService platform) {
        String entityCode = "CAT-UPGRADE";
        String deniedEntityCode = "CAT-PRIVATE";
        platform.createLegalEntity(ADMIN, entityCode, "Catalog upgrade entity", "EUR");
        platform.createLegalEntity(ADMIN, deniedEntityCode, "Private Catalog entity", "EUR");
        LegalEntity entity = platform.legalEntities(ADMIN).stream()
                .filter(candidate -> candidate.code().equals(entityCode))
                .findFirst()
                .orElseThrow();
        LegalEntity deniedEntity = platform.legalEntities(ADMIN).stream()
                .filter(candidate -> candidate.code().equals(deniedEntityCode))
                .findFirst()
                .orElseThrow();
        platform.setViewerEntityAccess(ADMIN, entity.id(), true);
        platform.setViewerEntityAccess(ADMIN, deniedEntity.id(), false);

        long familyId = catalog.createFamily(ADMIN, entity.id(), "UPGRADE-PUMPS", "Upgrade pumps");
        catalog.createCategory(ADMIN, entity.id(), "UPGRADE-COMPONENTS", "Upgrade components", null);
        catalog.createUnit(ADMIN, entity.id(), "EA", "Each", "COUNT", BigDecimal.ONE);
        long colorAttributeId = catalog.createAttributeDefinition(ADMIN, entity.id(), familyId,
                "COLOR", "Color", true, "RED,BLUE,BLACK");
        long productSkuId = catalog.createProduct(ADMIN, entity.id(), "CAT-OLD", "Legacy pump",
                "UPGRADE-PUMPS", "UPGRADE-COMPONENTS", "EA", TrackingPolicy.SERIAL,
                new BigDecimal("125.000"), new BigDecimal("80.000"), new BigDecimal("65.000"),
                new BigDecimal("4500.000"), "CAT-OLD-BC", Map.of("COLOR", "RED"));
        long productId = catalog.sku(ADMIN, entity.id(), productSkuId).productId();
        long replacementSkuId = catalog.createVariant(ADMIN, entity.id(), productId, "CAT-REPLACEMENT",
                "Replacement pump", "EA", TrackingPolicy.SERIAL, new BigDecimal("110.000"),
                new BigDecimal("75.000"), new BigDecimal("60.000"), new BigDecimal("4100.000"),
                "CAT-REPLACEMENT-BC", Map.of("COLOR", "BLUE"));
        long componentSkuId = catalog.createProduct(ADMIN, entity.id(), "CAT-SEAL", "Pump seal",
                "UPGRADE-PUMPS", "UPGRADE-COMPONENTS", "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                "CAT-SEAL-BC", Map.of("COLOR", "BLACK"));
        catalog.changeLifecycle(ADMIN, entity.id(), productSkuId, CatalogLifecycle.ACTIVE);
        catalog.changeLifecycle(ADMIN, entity.id(), replacementSkuId, CatalogLifecycle.ACTIVE);
        catalog.changeLifecycle(ADMIN, entity.id(), componentSkuId, CatalogLifecycle.ACTIVE);

        long publicationId = catalog.createPublication(ADMIN, entity.id(), "UPGRADE-B2B",
                "Upgrade B2B catalog", CatalogChannel.B2B);
        catalog.includeSku(ADMIN, entity.id(), publicationId, productSkuId);
        catalog.includeSku(ADMIN, entity.id(), publicationId, replacementSkuId);
        catalog.changePublicationStatus(ADMIN, entity.id(), publicationId, PublicationStatus.ACTIVE);
        long supersessionId = catalog.addRelationship(ADMIN, entity.id(), replacementSkuId,
                productSkuId, RelationshipType.SUPERSEDES, null, "Replaces legacy pump.");
        long bundleId = catalog.addRelationship(ADMIN, entity.id(), replacementSkuId, componentSkuId,
                RelationshipType.BUNDLE_COMPONENT, new BigDecimal("2.500000"), "Includes seals.");
        long packagingId = catalog.addPackaging(ADMIN, entity.id(), replacementSkuId, "CASE",
                "Case of 12.5", new BigDecimal("12.500000"), "CAT-CASE-BC",
                new BigDecimal("250.000"), new BigDecimal("180.000"), new BigDecimal("160.000"),
                new BigDecimal("5200.000"));
        catalog.saveImage(ADMIN, entity.id(), replacementSkuId, "catalog-upgrade.png", "image/png", IMAGE_CONTENT);
        catalog.changeLifecycle(ADMIN, entity.id(), productSkuId, CatalogLifecycle.INACTIVE);
        catalog.changeLifecycle(ADMIN, entity.id(), productSkuId, CatalogLifecycle.DISCONTINUED);

        CatalogSku oldSku = catalog.sku(VIEWER, entity.id(), productSkuId);
        CatalogSku replacementSku = catalog.sku(VIEWER, entity.id(), replacementSkuId);
        CatalogSku componentSku = catalog.sku(VIEWER, entity.id(), componentSkuId);
        return new PersistedCatalogState(entity.id(), deniedEntity.id(), familyId, colorAttributeId,
                oldSku, replacementSku, componentSku,
                catalog.lifecycleHistory(VIEWER, entity.id(), productSkuId),
                catalog.lifecycleHistory(VIEWER, entity.id(), replacementSkuId),
                catalog.lifecycleHistory(VIEWER, entity.id(), componentSkuId),
                catalog.relationships(VIEWER, entity.id(), productSkuId),
                catalog.relationships(VIEWER, entity.id(), replacementSkuId),
                catalog.relationships(VIEWER, entity.id(), componentSkuId),
                catalog.packaging(VIEWER, entity.id(), replacementSkuId),
                catalog.relationships(VIEWER, entity.id(), replacementSkuId).stream()
                        .filter(relationship -> relationship.id() == supersessionId).findFirst().orElseThrow(),
                catalog.relationships(VIEWER, entity.id(), replacementSkuId).stream()
                        .filter(relationship -> relationship.id() == bundleId).findFirst().orElseThrow(),
                catalog.publication(VIEWER, entity.id(), publicationId),
                catalog.searchPublicationSkus(VIEWER, entity.id(), publicationId, "", 0, 10).entries(),
                catalog.searchChannelSkus(VIEWER, entity.id(), CatalogChannel.B2B, "", 0, 10).entries(),
                catalog.skuAttributes(VIEWER, entity.id(), productSkuId),
                catalog.skuAttributes(VIEWER, entity.id(), replacementSkuId),
                catalog.skuAttributes(VIEWER, entity.id(), componentSkuId),
                catalog.image(VIEWER, entity.id(), replacementSkuId).filename(),
                catalog.image(VIEWER, entity.id(), replacementSkuId).mediaType(),
                platform.audit(ADMIN).size());
    }

    /**
     * Checks that all captured identities, values and histories survived the file database restart.
     * @param catalog Catalog service bound to the target file database
     * @param platform Platform service bound to the target file database
     * @param expected source database state
     */
    private void assertPersistedCatalogState(CatalogService catalog, PlatformService platform,
                                             PersistedCatalogState expected) {
        assertEquals(expected.entityId(), platform.legalEntity(VIEWER, expected.entityId()).id());
        var attributes = catalog.attributeDefinitions(VIEWER, expected.entityId(), expected.familyId());
        assertEquals(1, attributes.size());
        assertEquals(expected.colorAttributeId(), attributes.getFirst().id());
        assertEquals(expected.oldSku(), catalog.sku(VIEWER, expected.entityId(), expected.oldSku().id()));
        assertEquals(expected.replacementSku(),
                catalog.sku(VIEWER, expected.entityId(), expected.replacementSku().id()));
        assertEquals(expected.componentSku(),
                catalog.sku(VIEWER, expected.entityId(), expected.componentSku().id()));
        assertEquals(expected.oldHistory(), catalog.lifecycleHistory(VIEWER, expected.entityId(), expected.oldSku().id()));
        assertEquals(expected.replacementHistory(),
                catalog.lifecycleHistory(VIEWER, expected.entityId(), expected.replacementSku().id()));
        assertEquals(expected.componentHistory(),
                catalog.lifecycleHistory(VIEWER, expected.entityId(), expected.componentSku().id()));
        assertEquals(expected.oldRelationships(),
                catalog.relationships(VIEWER, expected.entityId(), expected.oldSku().id()));
        assertEquals(expected.replacementRelationships(),
                catalog.relationships(VIEWER, expected.entityId(), expected.replacementSku().id()));
        assertEquals(expected.componentRelationships(),
                catalog.relationships(VIEWER, expected.entityId(), expected.componentSku().id()));
        assertEquals(expected.supersession().sourceSkuId(), expected.replacementSku().id());
        assertEquals(expected.supersession().targetSkuId(), expected.oldSku().id());
        assertEquals(new BigDecimal("2.500000"), expected.bundle().componentQuantity());
        assertEquals(expected.componentSku().id(), expected.bundle().targetSkuId());
        assertEquals(expected.packaging(), catalog.packaging(VIEWER, expected.entityId(),
                expected.replacementSku().id()));
        assertEquals(new BigDecimal("12.500000"), expected.packaging().getFirst().unitsPerPackage());
        assertEquals(expected.publication(),
                catalog.publication(VIEWER, expected.entityId(), expected.publication().id()));
        assertEquals(expected.publicationSkus(), catalog.searchPublicationSkus(VIEWER, expected.entityId(),
                expected.publication().id(), "", 0, 10).entries());
        assertEquals(expected.channelSkus(), catalog.searchChannelSkus(VIEWER, expected.entityId(),
                CatalogChannel.B2B, "", 0, 10).entries());
        assertEquals(expected.oldAttributes(), catalog.skuAttributes(VIEWER, expected.entityId(), expected.oldSku().id()));
        assertEquals(expected.replacementAttributes(),
                catalog.skuAttributes(VIEWER, expected.entityId(), expected.replacementSku().id()));
        assertEquals(expected.componentAttributes(),
                catalog.skuAttributes(VIEWER, expected.entityId(), expected.componentSku().id()));
        CatalogImage image = catalog.image(VIEWER, expected.entityId(), expected.replacementSku().id());
        assertEquals(expected.imageFilename(), image.filename());
        assertEquals(expected.imageMediaType(), image.mediaType());
        assertArrayEquals(IMAGE_CONTENT, image.content());
        assertEquals(expected.auditCount(), platform.audit(ADMIN).size());
    }

    /**
     * Starts the real Platform and Catalog configurations against the isolated file database.
     * @param database test database file prefix
     * @param extraArguments additional Spring Boot properties, such as a Flyway target version
     * @return started application context
     */
    private ConfigurableApplicationContext open(Path database, String... extraArguments) {
        List<String> arguments = new ArrayList<>(List.of(
                "--spring.datasource.url=" + databaseUrl(database),
                "--spring.datasource.username=sa",
                "--spring.datasource.password=",
                "--spring.flyway.locations=" + MIGRATION_LOCATIONS,
                "--spring.flyway.validate-on-migrate=true",
                "--spring.flyway.out-of-order=false",
                "--spring.aop.proxy-target-class=false",
                "--logging.level.root=WARN"));
        arguments.addAll(Arrays.asList(extraArguments));
        return new SpringApplicationBuilder(CatalogTestApplication.class)
                .web(WebApplicationType.NONE)
                .run(arguments.toArray(String[]::new));
    }

    /**
     * Captures the applied versioned migrations, checksums and Flyway states in installed order.
     * @param flyway configured Flyway instance for the test database
     * @return immutable applied migration history
     */
    private static List<MigrationHistory> migrationHistory(Flyway flyway) {
        return Arrays.stream(flyway.info().applied())
                .filter(migration -> migration.getVersion() != null)
                .sorted(Comparator.comparing(MigrationInfo::getInstalledRank))
                .map(migration -> new MigrationHistory(migration.getInstalledRank(),
                        migration.getVersion().getVersion(), migration.getScript(), migration.getChecksum(),
                        migration.getState().name()))
                .toList();
    }

    /**
     * Returns the H2 schema DDL without row data for source/target no-op comparison.
     * @param database H2 database file prefix
     * @return sorted schema DDL
     * @throws Exception if H2 cannot execute `SCRIPT NODATA`
     */
    private static List<String> schema(Path database) throws Exception {
        List<String> statements = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(databaseUrl(database), "sa", "");
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SCRIPT NODATA")) {
            while (result.next()) {
                statements.add(result.getString(1).trim());
            }
        }
        return statements.stream().sorted().toList();
    }

    /**
     * Creates a file-based H2 URL for this test's disposable directory.
     * @param database H2 database file prefix
     * @return file-based H2 JDBC URL
     */
    private static String databaseUrl(Path database) {
        return "jdbc:h2:file:" + database.toAbsolutePath().normalize();
    }

    /** One applied versioned row in the source or target Flyway schema history. */
    private record MigrationHistory(Integer installedRank, String version, String script,
                                    Integer checksum, String state) {
        /** Returns whether Flyway recorded this migration as successful. */
        private boolean successful() {
            return "SUCCESS".equals(state);
        }
    }

    /** Entity-scoped catalog records captured in the licensed source database. */
    private record PersistedCatalogState(long entityId, long deniedEntityId, long familyId, long colorAttributeId,
                                         CatalogSku oldSku, CatalogSku replacementSku, CatalogSku componentSku,
                                         List<CatalogLifecycleEvent> oldHistory,
                                         List<CatalogLifecycleEvent> replacementHistory,
                                         List<CatalogLifecycleEvent> componentHistory,
                                         List<CatalogRelationship> oldRelationships,
                                         List<CatalogRelationship> replacementRelationships,
                                         List<CatalogRelationship> componentRelationships,
                                         List<CatalogPackaging> packaging,
                                         CatalogRelationship supersession, CatalogRelationship bundle,
                                         CatalogPublication publication, List<CatalogSku> publicationSkus,
                                         List<CatalogSku> channelSkus, Map<String, String> oldAttributes,
                                         Map<String, String> replacementAttributes,
                                         Map<String, String> componentAttributes, String imageFilename,
                                         String imageMediaType, int auditCount) {
    }
}