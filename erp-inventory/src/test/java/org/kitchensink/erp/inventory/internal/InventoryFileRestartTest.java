// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryDocumentHistory;
import org.kitchensink.erp.inventory.api.InventoryDocumentType;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReservation;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.inventory.api.InventoryValuationSeries;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Proves current Inventory migrations and data survive a file-H2 close and reopen; see the hold upgrade test for V06001. */
class InventoryFileRestartTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 1);
    private static final String INVENTORY_MIGRATION = "V06001__inventory_stock_control.sql";
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration";

    /** INV-RESTART-01: reopening the fully migrated file database is a no-op and preserves data and retry behavior. */
    @Test
    void fileDatabaseReopenPreservesInventoryEvidenceWithoutNewMigrations(@TempDir Path temporaryDirectory) {
        Path database = temporaryDirectory.resolve("inventory-baseline");
        RestartEvidence sourceEvidence;
        InventoryValuationSeries sourceSeries;
        List<MigrationHistory> sourceHistory;
        long otherEntityId;

        try (ConfigurableApplicationContext source = start(database)) {
            InventoryService inventory = source.getBean(InventoryService.class);
            CatalogService catalog = source.getBean(CatalogService.class);
            PlatformService platform = source.getBean(PlatformService.class);
            JdbcTemplate jdbc = source.getBean(JdbcTemplate.class);
            Flyway flyway = source.getBean(Flyway.class);

            platform.createLegalEntity(ADMIN, "RESTART-INV", "Restart inventory entity", "USD");
            long entityId = platform.legalEntities(ADMIN).stream()
                    .filter(row -> row.code().equals("RESTART-INV")).findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(ADMIN, entityId, true);
            platform.createLegalEntity(ADMIN, "RESTART-OTHER", "Other restart entity", "EUR");
            otherEntityId = platform.legalEntities(ADMIN).stream()
                    .filter(row -> row.code().equals("RESTART-OTHER")).findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(ADMIN, otherEntityId, false);

            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
            catalog.createFamily(ADMIN, entityId, "RST-FAMILY", "Restart family");
            catalog.createCategory(ADMIN, entityId, "RST-CATEGORY", "Restart category", null);
            long skuId = catalog.createProduct(ADMIN, entityId, "RST-SKU", "Restart bulk SKU",
                    "RST-FAMILY", "RST-CATEGORY", "EA", TrackingPolicy.BULK,
                    null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
            long warehouseId = inventory.createWarehouse(ADMIN, entityId, "RST-WH", "Restart warehouse", null);
            long binId = inventory.createBin(ADMIN, entityId, warehouseId, "RST-BIN", "Restart bin");

            long receiptId = inventory.createReceipt(ADMIN, entityId, "RST-RCV", binId, DATE,
                    "Restart baseline receipt", List.of(new StockItemRequest(skuId, new BigDecimal("10"), "EA",
                            new BigDecimal("4.50"), null, null, List.of(), "Baseline stock")));
            long receiptMovementId = inventory.postReceipt(ADMIN, entityId, receiptId);
            long reservationId = inventory.reserve(ADMIN, entityId, "RST-RES", skuId,
                    new BigDecimal("2"), "EA", DATE.plusDays(1), null, null);
            InventoryMovement issue = inventory.issue(ADMIN, entityId, "RST-ISS", binId, DATE.plusDays(2),
                    "Restart baseline issue", issueLines(skuId, BigDecimal.ONE));

            sourceEvidence = evidence(inventory, entityId, skuId, warehouseId, binId,
                    receiptId, receiptMovementId, reservationId, issue.id());
            assertExpectedEvidence(sourceEvidence);
            sourceSeries = inventory.valuationByDay(ADMIN, entityId, DATE, DATE.plusDays(2));
            assertEquals(new BigDecimal("45.00"), sourceSeries.days().getFirst().value());
            assertEquals(new BigDecimal("40.50"), sourceSeries.days().getLast().value());
            sourceHistory = migrationHistory(jdbc);
            assertTrue(sourceHistory.stream().anyMatch(row -> INVENTORY_MIGRATION.equals(row.script())));
            assertTrue(sourceHistory.stream().allMatch(MigrationHistory::success));
            assertEquals(0, flyway.info().pending().length);
        }

        try (ConfigurableApplicationContext target = start(database)) {
            InventoryService inventory = target.getBean(InventoryService.class);
            PlatformService platform = target.getBean(PlatformService.class);
            JdbcTemplate jdbc = target.getBean(JdbcTemplate.class);
            Flyway flyway = target.getBean(Flyway.class);

            List<MigrationHistory> targetHistory = migrationHistory(jdbc);
            assertEquals(sourceHistory, targetHistory,
                    "Reopening current Inventory must not apply or rewrite any migration.");
            assertEquals(0, flyway.info().pending().length);

            RestartEvidence targetEvidence = evidence(inventory, sourceEvidence.entityId(), sourceEvidence.skuId(),
                    sourceEvidence.warehouseId(), sourceEvidence.binId(), sourceEvidence.receiptId(),
                    sourceEvidence.receiptMovementId(), sourceEvidence.reservationId(), sourceEvidence.issueMovementId());
            assertEquals(sourceEvidence, targetEvidence);
            assertExpectedEvidence(targetEvidence);
            assertEquals(sourceSeries, inventory.valuationByDay(ADMIN, sourceEvidence.entityId(),
                    DATE, DATE.plusDays(2)));

            assertEquals(sourceEvidence.receiptMovementId(),
                    inventory.postReceipt(ADMIN, sourceEvidence.entityId(), sourceEvidence.receiptId()));
            assertEquals(sourceEvidence.reservationId(), inventory.reserve(ADMIN, sourceEvidence.entityId(),
                    "RST-RES", sourceEvidence.skuId(), new BigDecimal("2"), "EA", DATE.plusDays(1), null, null));
            assertEquals(sourceEvidence.issueMovementId(), inventory.issue(ADMIN, sourceEvidence.entityId(),
                    "RST-ISS", sourceEvidence.binId(), DATE.plusDays(2), "Restart baseline issue",
                    issueLines(sourceEvidence.skuId(), BigDecimal.ONE)).id());
            assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, sourceEvidence.entityId(),
                    "RST-ISS", sourceEvidence.binId(), DATE.plusDays(2), "Changed retry",
                    issueLines(sourceEvidence.skuId(), new BigDecimal("2"))));
            assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, sourceEvidence.entityId(),
                    "RST-OVER", sourceEvidence.binId(), DATE.plusDays(3), "Insufficient stock",
                    issueLines(sourceEvidence.skuId(), new BigDecimal("100"))));
            assertTrue(inventory.searchMovements(ADMIN, sourceEvidence.entityId(), "RST-OVER", 0, 10)
                    .entries().isEmpty());
            assertThrows(SecurityException.class,
                    () -> inventory.postReceipt(VIEWER, sourceEvidence.entityId(), sourceEvidence.receiptId()));
            assertThrows(SecurityException.class,
                    () -> inventory.searchStock(VIEWER, otherEntityId, "", null, null, 0, 10));
            assertThrows(IllegalArgumentException.class,
                    () -> inventory.receipt(ADMIN, otherEntityId, sourceEvidence.receiptId()));
            assertEquals(sourceEvidence, evidence(inventory, sourceEvidence.entityId(), sourceEvidence.skuId(),
                    sourceEvidence.warehouseId(), sourceEvidence.binId(), sourceEvidence.receiptId(),
                    sourceEvidence.receiptMovementId(), sourceEvidence.reservationId(), sourceEvidence.issueMovementId()));
        }
    }

    /** INV-IDEM-03: material memo aggregates survive restart and reject changed attribution. */
    @Test
    void fileRestartPreservesMaterialLineIdentityForIssueRetries(@TempDir Path temporaryDirectory) {
        Path database = temporaryDirectory.resolve("inventory-material-retry");
        long entityId;
        long skuId;
        long warehouseId;
        long binId;
        InventoryMovement sourceMovement;
        InventoryBalance sourceBalance;
        BigDecimal sourceValue;
        List<StockItemRequest> originalLines;

        try (ConfigurableApplicationContext source = start(database)) {
            InventoryService inventory = source.getBean(InventoryService.class);
            CatalogService catalog = source.getBean(CatalogService.class);
            PlatformService platform = source.getBean(PlatformService.class);
            platform.createLegalEntity(ADMIN, "RESTART-MATERIAL", "Material replay entity", "USD");
            entityId = platform.legalEntities(ADMIN).stream()
                    .filter(row -> row.code().equals("RESTART-MATERIAL")).findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(ADMIN, entityId, true);
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
            catalog.createFamily(ADMIN, entityId, "MAT-FAMILY", "Material replay family");
            catalog.createCategory(ADMIN, entityId, "MAT-CATEGORY", "Material replay category", null);
            skuId = catalog.createProduct(ADMIN, entityId, "MAT-SKU", "Material replay SKU",
                    "MAT-FAMILY", "MAT-CATEGORY", "EA", TrackingPolicy.BULK,
                    null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
            warehouseId = inventory.createWarehouse(ADMIN, entityId, "MAT-WH", "Material replay warehouse", null);
            binId = inventory.createBin(ADMIN, entityId, warehouseId, "MAT-BIN", "Material replay bin");
            long receiptId = inventory.createReceipt(ADMIN, entityId, "MAT-RCV", binId, DATE,
                    "Material replay source", List.of(new StockItemRequest(skuId, new BigDecimal("12"), "EA",
                            new BigDecimal("4.50"), null, null, List.of(), "Opening material stock")));
            inventory.postReceipt(ADMIN, entityId, receiptId);
            originalLines = List.of(materialLine(skuId, "2", "Work-order material line 11"),
                    materialLine(skuId, "5", "Work-order material line 27"));
            sourceMovement = inventory.issue(ADMIN, entityId, "MAT-ISSUE", binId, DATE.plusDays(1),
                    "Production material issue", originalLines);
            assertEquals(2, sourceMovement.lines().size());
            assertEquals("Work-order material line 11", sourceMovement.lines().get(0).memo());
            assertEquals(new BigDecimal("2.000000"), sourceMovement.lines().get(0).quantity());
            assertEquals("Work-order material line 27", sourceMovement.lines().get(1).memo());
            assertEquals(new BigDecimal("5.000000"), sourceMovement.lines().get(1).quantity());
            assertEquals(new BigDecimal("31.50"), sourceMovement.lines().stream()
                    .map(line -> line.extendedCost()).reduce(BigDecimal.ZERO, BigDecimal::add));
            sourceBalance = inventory.searchStock(VIEWER, entityId, "MAT-SKU", warehouseId, binId, 0, 10)
                    .entries().getFirst();
            sourceValue = inventory.valuation(VIEWER, entityId, warehouseId).totalValue();
            assertEquals(new BigDecimal("5.000000"), sourceBalance.onHand());
            assertEquals(new BigDecimal("22.50"), sourceValue);
        }

        try (ConfigurableApplicationContext target = start(database)) {
            InventoryService inventory = target.getBean(InventoryService.class);
            List<StockItemRequest> reorderedAndSplit = List.of(
                    materialLine(skuId, "5", "Work-order material line 27"),
                    materialLine(skuId, "1", "Work-order material line 11"),
                    materialLine(skuId, "1", "Work-order material line 11"));
            assertEquals(sourceMovement, inventory.issue(ADMIN, entityId, "MAT-ISSUE", binId,
                    DATE.plusDays(1), "Production material issue", reorderedAndSplit));

            assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId, "MAT-ISSUE", binId,
                    DATE.plusDays(1), "Production material issue", List.of(
                            materialLine(skuId, "2", "Work-order material line 12"),
                            materialLine(skuId, "5", "Work-order material line 27"))));
            assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId, "MAT-ISSUE", binId,
                    DATE.plusDays(1), "Production material issue", List.of(
                            materialLine(skuId, "5", "Work-order material line 11"),
                            materialLine(skuId, "2", "Work-order material line 27"))));
            assertThrows(IllegalArgumentException.class, () -> inventory.issue(ADMIN, entityId, "MAT-ISSUE", binId,
                    DATE.plusDays(1), "Changed production description", originalLines));

            assertEquals(sourceMovement, inventory.movement(VIEWER, entityId, sourceMovement.id()));
            assertEquals(1, inventory.searchMovements(VIEWER, entityId, "MAT-ISSUE", 0, 10).entries().size());
            InventoryBalance afterBalance = inventory.searchStock(VIEWER, entityId, "MAT-SKU", warehouseId,
                    binId, 0, 10).entries().getFirst();
            assertEquals(sourceBalance, afterBalance);
            assertEquals(sourceValue, inventory.valuation(VIEWER, entityId, warehouseId).totalValue());
        }
    }

    private static ConfigurableApplicationContext start(Path database) {
        List<String> properties = new ArrayList<>(List.of(
                "spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                        + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.flyway.locations=" + MIGRATIONS,
                "spring.aop.proxy-target-class=false",
                "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                "spring.main.banner-mode=off"));
        return new SpringApplicationBuilder(InventoryTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties.toArray(String[]::new))
                .run();
    }

    private static RestartEvidence evidence(InventoryService inventory, long entityId, long skuId,
                                            long warehouseId, long binId, long receiptId,
                                            long receiptMovementId, long reservationId, long issueMovementId) {
        return new RestartEvidence(entityId, skuId, warehouseId, binId, receiptId, receiptMovementId,
                reservationId, issueMovementId, inventory.receipt(VIEWER, entityId, receiptId),
                inventory.reservation(VIEWER, entityId, reservationId),
                inventory.movement(VIEWER, entityId, receiptMovementId),
                inventory.movement(VIEWER, entityId, issueMovementId),
                inventory.searchStock(VIEWER, entityId, "RST-SKU", warehouseId, binId, 0, 10)
                        .entries().getFirst(),
                inventory.valuation(VIEWER, entityId, warehouseId),
                inventory.documentHistory(VIEWER, entityId, InventoryDocumentType.RECEIPT, receiptId));
    }

    private static void assertExpectedEvidence(RestartEvidence evidence) {
        assertEquals("POSTED", evidence.receipt().status());
        assertEquals("ACTIVE", evidence.reservation().status());
        assertEquals(new BigDecimal("9.000000"), evidence.balance().onHand());
        assertEquals(new BigDecimal("2.000000"), evidence.balance().reserved());
        assertEquals(new BigDecimal("7.000000"), evidence.balance().available());
        assertEquals(new BigDecimal("40.50"), evidence.valuation().totalValue());
        assertEquals(new BigDecimal("45.00"), evidence.receiptMovement().lines().getFirst().extendedCost());
        assertEquals(new BigDecimal("4.50"), evidence.issueMovement().lines().getFirst().extendedCost());
        assertEquals(List.of("DRAFT", "POSTED"), evidence.receiptHistory().stream()
                .map(InventoryDocumentHistory::toStatus).toList());
        assertEquals(ADMIN.id(), evidence.receiptHistory().getLast().changedBy());
    }

    private static List<StockItemRequest> issueLines(long skuId, BigDecimal quantity) {
        return List.of(new StockItemRequest(skuId, quantity, "EA", BigDecimal.ZERO,
                null, null, List.of(), "Restart issue line"));
    }

    /** Creates one bulk issue request with the stable material-line memo under test. */
    private static StockItemRequest materialLine(long skuId, String quantity, String memo) {
        return new StockItemRequest(skuId, new BigDecimal(quantity), "EA", BigDecimal.ZERO,
                null, null, List.of(), memo);
    }

    private static List<MigrationHistory> migrationHistory(JdbcTemplate jdbc) {
        return List.copyOf(jdbc.query("SELECT \"installed_rank\", \"version\", \"description\", \"type\", "
                        + "\"script\", \"checksum\", \"success\" FROM \"flyway_schema_history\" "
                        + "ORDER BY \"installed_rank\"",
                (rs, row) -> new MigrationHistory(rs.getInt("installed_rank"), rs.getString("version"),
                        rs.getString("description"), rs.getString("type"), rs.getString("script"),
                        rs.getObject("checksum", Integer.class), rs.getBoolean("success"))));
    }

    private record MigrationHistory(int installedRank, String version, String description,
                                    String type, String script, Integer checksum, boolean success) {}

    private record RestartEvidence(long entityId, long skuId, long warehouseId, long binId,
                                   long receiptId, long receiptMovementId, long reservationId, long issueMovementId,
                                   InventoryReceipt receipt, InventoryReservation reservation,
                                   InventoryMovement receiptMovement, InventoryMovement issueMovement,
                                   InventoryBalance balance, InventoryValuation valuation,
                                   List<InventoryDocumentHistory> receiptHistory) {
        private RestartEvidence {
            receiptHistory = List.copyOf(receiptHistory);
        }
    }
}