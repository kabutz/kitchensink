// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryQualityHold;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Upgrades a file-H2 database from the licensed V06001 baseline to the quality-hold schema (#376). */
class InventoryQualityHoldUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 7, 1);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration";

    /** INV-HOLD-UPGRADE-01: existing balances gain zero held quantity; holds survive a file reopen. */
    @Test
    void baselineBalancesUpgradeAndHoldsSurviveRestart(@TempDir Path directory) {
        Path database = directory.resolve("inventory-hold");
        long entityId;
        long skuId;
        long binId;
        try (ConfigurableApplicationContext baseline = start(database, "06001")) {
            PlatformService platform = baseline.getBean(PlatformService.class);
            CatalogService catalog = baseline.getBean(CatalogService.class);
            InventoryService inventory = baseline.getBean(InventoryService.class);
            JdbcTemplate jdbc = baseline.getBean(JdbcTemplate.class);
            platform.createLegalEntity(ADMIN, "HOLD-UP", "Hold upgrade entity", "USD");
            entityId = platform.legalEntities(ADMIN).stream()
                    .filter(row -> row.code().equals("HOLD-UP")).findFirst().orElseThrow().id();
            platform.setViewerEntityAccess(ADMIN, entityId, true);
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
            catalog.createFamily(ADMIN, entityId, "UP-FAMILY", "Upgrade family");
            catalog.createCategory(ADMIN, entityId, "UP-CATEGORY", "Upgrade category", null);
            skuId = catalog.createProduct(ADMIN, entityId, "UP-SKU", "Upgrade SKU", "UP-FAMILY",
                    "UP-CATEGORY", "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
            long warehouse = inventory.createWarehouse(ADMIN, entityId, "UP-WH", "Upgrade warehouse", null);
            binId = inventory.createBin(ADMIN, entityId, warehouse, "UP-BIN", "Upgrade bin");
            long receipt = inventory.createReceipt(ADMIN, entityId, "UP-RCV", binId, DATE, "Baseline stock",
                    List.of(new StockItemRequest(skuId, new BigDecimal("10"), "EA", new BigDecimal("4"),
                            null, null, List.of(), "Baseline")));
            inventory.postReceipt(ADMIN, entityId, receipt);
            // The baseline schema has no hold column; keep a reservation as a plain pre-upgrade balance fact.
            jdbc.update("UPDATE inventory_balance SET reserved = 2 WHERE entity_id = ?", entityId);
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns "
                    + "WHERE table_name = 'INVENTORY_BALANCE' AND column_name = 'QUALITY_HELD'", Integer.class));
        }

        InventoryQualityHold afterRelease;
        try (ConfigurableApplicationContext upgraded = start(database, null)) {
            InventoryService inventory = upgraded.getBean(InventoryService.class);
            InventoryBalance upgradedBalance = inventory.searchStock(VIEWER, entityId, "UP-SKU", null, binId, 0, 10)
                    .entries().getFirst();
            assertEquals(new BigDecimal("10.000000"), upgradedBalance.onHand());
            assertEquals(new BigDecimal("2.000000"), upgradedBalance.reserved());
            assertEquals(new BigDecimal("0.000000"), upgradedBalance.qualityHeld().setScale(6));
            assertEquals(new BigDecimal("8.000000"), upgradedBalance.available());

            InventoryQualityHold hold = inventory.placeQualityHold(ADMIN, entityId, "UP-HOLD", skuId, binId,
                    "@BULK", new BigDecimal("5"), "EA", "INSP-UP", "Upgrade hold");
            afterRelease = inventory.releaseQualityHold(ADMIN, entityId, hold.id(), "UP-REL",
                    new BigDecimal("2"), "EA", "DISP-UP", "Accepted");
            assertEquals(new BigDecimal("3.000000"), afterRelease.remainingQuantity());
        }

        try (ConfigurableApplicationContext reopened = start(database, null)) {
            InventoryService inventory = reopened.getBean(InventoryService.class);
            assertEquals(afterRelease, inventory.qualityHold(VIEWER, entityId, afterRelease.id()));
            InventoryBalance balance = inventory.searchStock(VIEWER, entityId, "UP-SKU", null, binId, 0, 10)
                    .entries().getFirst();
            assertEquals(new BigDecimal("3.000000"), balance.qualityHeld());
            assertEquals(new BigDecimal("5.000000"), balance.available());
            assertEquals(afterRelease, inventory.placeQualityHold(ADMIN, entityId, "UP-HOLD", skuId, binId,
                    "@BULK", new BigDecimal("5"), "EA", "INSP-UP", "Upgrade hold"));
            assertEquals(afterRelease, inventory.releaseQualityHold(ADMIN, entityId, afterRelease.id(), "UP-REL",
                    new BigDecimal("2"), "EA", "DISP-UP", "Accepted"));
            assertThrows(IllegalArgumentException.class, () -> inventory.reserve(ADMIN, entityId, "UP-RES-X", skuId,
                    new BigDecimal("6"), "EA", DATE, null, null));
            inventory.reserve(ADMIN, entityId, "UP-RES-OK", skuId, new BigDecimal("5"), "EA", DATE, null, null);
            assertTrue(inventory.searchStock(VIEWER, entityId, "UP-SKU", null, binId, 0, 10).entries().getFirst()
                    .available().signum() == 0);
        }
    }

    private static ConfigurableApplicationContext start(Path database, String target) {
        String[] properties = {
                "spring.datasource.url=jdbc:h2:file:" + database.toAbsolutePath().normalize()
                        + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=1000",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.flyway.locations=" + MIGRATIONS,
                "spring.aop.proxy-target-class=false",
                "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
                "spring.main.banner-mode=off",
                target == null ? "spring.flyway.target=latest" : "spring.flyway.target=" + target};
        return new SpringApplicationBuilder(InventoryTestApplication.class)
                .web(WebApplicationType.NONE).properties(properties).run();
    }
}
