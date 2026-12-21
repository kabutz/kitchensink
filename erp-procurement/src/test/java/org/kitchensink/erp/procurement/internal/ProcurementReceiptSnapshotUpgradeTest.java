// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifies legacy receipt rows survive the V07002-to-V07004 upgrade and application restart. */
class ProcurementReceiptSnapshotUpgradeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2025, 1, 15);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration";

    @TempDir Path temporaryDirectory;

    /** Existing receipt rows gain unavailable metadata without inferred price or base quantity on restart. */
    @Test
    void legacyReceiptRemainsUnavailableAfterV07002UpgradeAndContextRestart() {
        String databaseUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("procurement-snapshot-upgrade");
        long receiptId;
        long orderId;
        long skuId;

        try (ConfigurableApplicationContext previous = application(databaseUrl, true)) {
            PlatformService platform = previous.getBean(PlatformService.class);
            CrmService crm = previous.getBean(CrmService.class);
            CatalogService catalog = previous.getBean(CatalogService.class);
            ProcurementService procurement = previous.getBean(ProcurementService.class);
            JdbcTemplate jdbc = previous.getBean(JdbcTemplate.class);
            platform.createLocalPersona(ADMIN, "snapshot-upgrade-approver", "Snapshot Upgrade Approver",
                    Actor.Role.ADMIN);
            Actor approver = platform.localActor("snapshot-upgrade-approver");
            long supplierId = crm.createAccount(ADMIN, 1, "UPGRADE-SUPPLIER", "Upgrade Supplier",
                    AccountType.ORGANIZATION, null, null, "UPGRADE-VENDOR");
            catalog.createFamily(ADMIN, 1, "UPGRADE-FAMILY", "Snapshot upgrade family");
            catalog.createCategory(ADMIN, 1, "UPGRADE-CATEGORY", "Snapshot upgrade category", null);
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
            skuId = catalog.createProduct(ADMIN, 1, "UPGRADE-SKU", "Snapshot upgrade item",
                    "UPGRADE-FAMILY", "UPGRADE-CATEGORY", "EA", TrackingPolicy.BULK,
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
            catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
            orderId = procurement.createPurchaseOrder(ADMIN, 1, "PO-UPGRADE-SNAPSHOT", supplierId, "EUR", DATE,
                    List.of(new PurchaseOrderLineRequest(skuId, new BigDecimal("2"), "EA",
                            new BigDecimal("10.00"), "Legacy receipt snapshot")));
            procurement.submitPurchaseOrder(ADMIN, 1, orderId);
            procurement.approvePurchaseOrder(approver, 1, orderId, "Approved for upgrade test");
            procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-UPGRADE-SNAPSHOT", DATE);

            jdbc.update("INSERT INTO procurement_receipt (entity_id, purchase_order_id, source_key, reference, "
                            + "received_on, status, created_by) VALUES (1, ?, 'UPGRADE-SOURCE', 'UPGRADE-RCV', ?, "
                            + "'RECORDED', 'admin')", orderId, DATE);
            receiptId = jdbc.queryForObject("SELECT id FROM procurement_receipt "
                    + "WHERE entity_id = 1 AND source_key = 'UPGRADE-SOURCE'", Long.class);
            jdbc.update("INSERT INTO procurement_receipt_line (entity_id, receipt_id, purchase_order_id, "
                            + "line_number, order_line_number, sku_id, sku_code, quantity, unit_code, lot_code, "
                            + "supplier_serial) VALUES (1, ?, ?, 1, 1, ?, 'UPGRADE-SKU', 1, 'EA', '', '')",
                    receiptId, orderId, skuId);
            jdbc.update("UPDATE procurement_purchase_order_line SET received_quantity = 1 "
                    + "WHERE entity_id = 1 AND purchase_order_id = ? AND line_number = 1", orderId);
            jdbc.update("UPDATE procurement_purchase_order SET status = 'PARTIALLY_RECEIVED' "
                    + "WHERE entity_id = 1 AND id = ?", orderId);
        }

        try (ConfigurableApplicationContext upgraded = application(databaseUrl, false)) {
            ProcurementService procurement = upgraded.getBean(ProcurementService.class);
            PurchaseReceiptMatchingSnapshot snapshot = procurement.receiptMatchingSnapshot(ADMIN, 1, receiptId);

            assertEquals(orderId, snapshot.purchaseOrderId());
            assertEquals("UPGRADE-SOURCE", snapshot.sourceKey());
            assertNull(snapshot.currency());
            assertEquals(1, snapshot.lines().size());
            assertEquals(PurchaseReceiptValuationStatus.UNAVAILABLE,
                    snapshot.lines().getFirst().valuationStatus());
            assertNull(snapshot.lines().getFirst().baseQuantity());
            assertNull(snapshot.lines().getFirst().currency());
            assertNull(snapshot.lines().getFirst().sourceUnitPrice());
            assertNull(snapshot.lines().getFirst().sourceExtension());
        }
    }

    /** Starts a non-web context before or after V07003 against the same isolated file database.
     * @param databaseUrl file-backed H2 URL shared between the two contexts
     * @param stopAtV07002 whether Flyway should stop at the legacy schema version
     * @return the configured application context
     */
    private ConfigurableApplicationContext application(String databaseUrl, boolean stopAtV07002) {
        List<String> properties = new ArrayList<>(List.of(
                "spring.datasource.url=" + databaseUrl,
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.flyway.locations=" + MIGRATIONS,
                "spring.flyway.out-of-order=true",
                "spring.flyway.validate-on-migrate=true",
                "spring.aop.proxy-target-class=false"));
        if (stopAtV07002) {
            properties.add("spring.flyway.target=07002");
        }
        return new SpringApplicationBuilder(ProcurementTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties(properties.toArray(String[]::new))
                .run();
    }
}