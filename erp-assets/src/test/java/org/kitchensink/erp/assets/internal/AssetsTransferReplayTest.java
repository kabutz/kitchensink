// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetTransfer;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies stable acquisition identity and ordered assignment history through the public Assets service. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AssetsTransferReplayTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate ACQUIRED_ON = LocalDate.of(2028, 1, 1);
    private static final LocalDate IN_SERVICE_ON = LocalDate.of(2028, 1, 1);
    private static final LocalDate TRANSFER_DATE = LocalDate.of(2028, 3, 1);
    private static final String DATABASE_URL = "jdbc:h2:file:" + Path.of("target",
            "assets-transfer-replay-" + UUID.randomUUID()).toAbsolutePath() + ";DB_CLOSE_ON_EXIT=FALSE";

    @Autowired
    private AssetService assets;
    @Autowired
    private CatalogService catalog;
    @Autowired
    private AccountingService accounting;
    @Autowired
    private PlatformService platform;
    @Autowired
    private JdbcTemplate jdbc;

    private static long persistedEntityId;
    private static long persistedSkuId;
    private static long originalCostCenterId;
    private static long currentCostCenterId;
    private static long assignedAssetId;
    private static long unassignedAssetId;
    private static String assignedAssetReference;
    private static String assignedAcquisitionReference;
    private static String assignedAcquisitionKey;
    private static String unassignedAssetReference;
    private static String unassignedAcquisitionReference;
    private static String unassignedAcquisitionKey;

    /** Uses one unique file database so the ordered tests can reopen persisted history. */
    @DynamicPropertySource
    static void fileDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DATABASE_URL);
    }

    /** Creates transferred assets and retires their original Catalog and cost-center references. */
    @Order(1)
    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.AFTER_METHOD)
    void persistsOriginalAssignmentBeforeContextRestart() {
        persistedEntityId = newEntity();
        persistedSkuId = createSku(persistedEntityId);
        originalCostCenterId = accounting.createCostCenter(ADMIN, persistedEntityId,
                reference("CC"), "Fictional original asset center");
        currentCostCenterId = accounting.createCostCenter(ADMIN, persistedEntityId,
                reference("CC"), "Fictional current asset center");

        assignedAssetReference = reference("AST");
        assignedAcquisitionReference = reference("AP");
        assignedAcquisitionKey = "restart-assigned-" + UUID.randomUUID();
        assignedAssetId = registerAsset(persistedEntityId, persistedSkuId, assignedAssetReference,
                assignedAcquisitionReference, originalCostCenterId, assignedAcquisitionKey);
        assets.activateAsset(ADMIN, persistedEntityId, assignedAssetId, IN_SERVICE_ON, "Fictional asset activation");
        assets.transferAsset(ADMIN, persistedEntityId, assignedAssetId, currentCostCenterId, TRANSFER_DATE,
                "Move after acquisition", "restart-assigned-transfer");
        assertEquals(assignedAssetId, registerAsset(persistedEntityId, persistedSkuId, assignedAssetReference,
                assignedAcquisitionReference, originalCostCenterId, assignedAcquisitionKey));

        unassignedAssetReference = reference("AST");
        unassignedAcquisitionReference = reference("AP");
        unassignedAcquisitionKey = "restart-unassigned-" + UUID.randomUUID();
        unassignedAssetId = registerAsset(persistedEntityId, persistedSkuId, unassignedAssetReference,
                unassignedAcquisitionReference, null, unassignedAcquisitionKey);
        assets.activateAsset(ADMIN, persistedEntityId, unassignedAssetId, IN_SERVICE_ON,
                "Fictional unassigned asset activation");
        assets.transferAsset(ADMIN, persistedEntityId, unassignedAssetId, currentCostCenterId,
                TRANSFER_DATE.plusDays(1), "Assign previously unassigned asset", "restart-unassigned-transfer");

        accounting.setCostCenterActive(ADMIN, persistedEntityId, originalCostCenterId, false);
        catalog.changeLifecycle(ADMIN, persistedEntityId, persistedSkuId, CatalogLifecycle.DISCONTINUED);
    }

    /** Replays original acquisition payloads after restart without restoring their former assignments. */
    @Order(2)
    @Test
    void replaysAcquisitionsFromPersistedHistoryAfterRestart() {
        assertEquals(assignedAssetId, registerAsset(persistedEntityId, persistedSkuId, assignedAssetReference,
                assignedAcquisitionReference, originalCostCenterId, assignedAcquisitionKey));
        assertEquals(unassignedAssetId, registerAsset(persistedEntityId, persistedSkuId, unassignedAssetReference,
                unassignedAcquisitionReference, null, unassignedAcquisitionKey));
        assertEquals(currentCostCenterId, assets.asset(ADMIN, persistedEntityId, assignedAssetId).costCenterId());
        assertEquals(currentCostCenterId, assets.asset(ADMIN, persistedEntityId, unassignedAssetId).costCenterId());
        assertEquals(1, acquisitionEvents(assignedAssetId));
        assertEquals(1, acquisitionEvents(unassignedAssetId));

        var assignedHistory = assets.transfers(ADMIN, persistedEntityId, assignedAssetId);
        assertEquals(1, assignedHistory.size());
        assertEquals(originalCostCenterId, assignedHistory.getFirst().fromCostCenterId());
        assertEquals(currentCostCenterId, assignedHistory.getFirst().toCostCenterId());
        var unassignedHistory = assets.transfers(ADMIN, persistedEntityId, unassignedAssetId);
        assertEquals(1, unassignedHistory.size());
        assertNull(unassignedHistory.getFirst().fromCostCenterId());
        assertEquals(currentCostCenterId, unassignedHistory.getFirst().toCostCenterId());

        var report = assets.costCenterReport(ADMIN, persistedEntityId);
        assertEquals(1, report.size());
        assertEquals(currentCostCenterId, report.getFirst().costCenterId());
        assertEquals(2, report.getFirst().registeredAssets());

        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, persistedEntityId,
                assignedAssetReference, persistedSkuId, null, assignedAcquisitionReference, ACQUIRED_ON,
                new BigDecimal("1201.00"), new BigDecimal("20.00"), 12, DepreciationMethod.STRAIGHT_LINE,
                null, originalCostCenterId, assignedAcquisitionKey));
        assertEquals(currentCostCenterId, assets.asset(ADMIN, persistedEntityId, assignedAssetId).costCenterId());
        assertEquals(1, assets.transfers(ADMIN, persistedEntityId, assignedAssetId).size());
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, persistedEntityId,
                reference("AST"), persistedSkuId, null, reference("AP"), ACQUIRED_ON,
                new BigDecimal("120.00"), new BigDecimal("20.00"), 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "new-acquisition-retired-sku"));

        long activeSkuId = createSku(persistedEntityId);
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, persistedEntityId,
                reference("AST"), activeSkuId, null, reference("AP"), ACQUIRED_ON,
                new BigDecimal("120.00"), new BigDecimal("20.00"), 12, DepreciationMethod.STRAIGHT_LINE,
                null, originalCostCenterId, "new-acquisition-disabled-center"));
    }

    /** Rejects a backdated move and verifies effective-date/ID order matches the current assignment. */
    @Order(3)
    @Test
    void rejectsOutOfOrderTransfersAndKeepsSameDayChainConsistent() {
        long entityId = newEntity();
        long skuId = createSku(entityId);
        long firstCenter = createCostCenter(entityId, "First transfer center");
        long secondCenter = createCostCenter(entityId, "Second transfer center");
        long thirdCenter = createCostCenter(entityId, "Third transfer center");
        long fourthCenter = createCostCenter(entityId, "Fourth transfer center");
        long assetId = registerAsset(entityId, skuId, reference("AST"), reference("AP"), firstCenter,
                "chronology-acquisition-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, IN_SERVICE_ON, "Fictional transfer activation");

        assets.transferAsset(ADMIN, entityId, assetId, secondCenter, TRANSFER_DATE,
                "March transfer", "chronology-march");
        assertThrows(IllegalStateException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                thirdCenter, TRANSFER_DATE.minusMonths(1), "Backdated February transfer", "chronology-february"));
        assertEquals(secondCenter, assets.asset(ADMIN, entityId, assetId).costCenterId());
        assertEquals(1, assets.transfers(ADMIN, entityId, assetId).size());

        AssetTransfer second = assets.transferAsset(ADMIN, entityId, assetId, thirdCenter, TRANSFER_DATE,
                "Same-day second transfer", "chronology-same-day-second");
        AssetTransfer third = assets.transferAsset(ADMIN, entityId, assetId, fourthCenter, TRANSFER_DATE,
                "Same-day third transfer", "chronology-same-day-third");
        var history = assets.transfers(ADMIN, entityId, assetId);
        assertEquals(3, history.size());
        assertTrue(history.get(0).id() < second.id());
        assertTrue(second.id() < third.id());
        assertEquals(firstCenter, history.get(0).fromCostCenterId());
        assertEquals(secondCenter, history.get(0).toCostCenterId());
        assertEquals(secondCenter, history.get(1).fromCostCenterId());
        assertEquals(thirdCenter, history.get(1).toCostCenterId());
        assertEquals(thirdCenter, history.get(2).fromCostCenterId());
        assertEquals(fourthCenter, history.get(2).toCostCenterId());
        assertEquals(fourthCenter, assets.asset(ADMIN, entityId, assetId).costCenterId());

        long otherEntity = newEntity();
        long otherCenter = createCostCenter(otherEntity, "Foreign transfer center");
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, otherEntity, assetId,
                otherCenter, TRANSFER_DATE, "Foreign entity transfer", "chronology-foreign-entity"));
        assertEquals(3, assets.transfers(ADMIN, entityId, assetId).size());
        var report = assets.costCenterReport(ADMIN, entityId);
        assertEquals(1, report.size());
        assertEquals(fourthCenter, report.getFirst().costCenterId());
        assertEquals(1, report.getFirst().registeredAssets());
    }

    /** Ensures simultaneous exact acquisition requests return one persisted identity and one history event. */
    @Order(4)
    @Test
    void concurrentExactAcquisitionRequestsReturnTheSameAsset() throws Exception {
        long entityId = newEntity();
        long skuId = createSku(entityId);
        String assetReference = reference("AST");
        String acquisitionReference = reference("AP");
        String key = "concurrent-acquisition-" + UUID.randomUUID();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> registerConcurrently(ready, start, entityId, skuId,
                    assetReference, acquisitionReference, key));
            var second = executor.submit(() -> registerConcurrently(ready, start, entityId, skuId,
                    assetReference, acquisitionReference, key));
            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS), "Both acquisition workers should reach the start gate");
            } finally {
                start.countDown();
            }
            long firstId = first.get(15, TimeUnit.SECONDS);
            long secondId = second.get(15, TimeUnit.SECONDS);
            assertEquals(firstId, secondId);
            assertEquals(1, assets.searchAssets(ADMIN, entityId, assetReference, null, 0, 10).entries().size());
            assertEquals(1, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM assets_history
                    WHERE entity_id = ? AND asset_id = ? AND event_type = 'ACQUISITION_REGISTERED'
                    """, Integer.class, entityId, firstId));
        }
    }

    /** Serializes concurrent same-day moves and verifies the persisted chain ends at the reported center. */
    @Order(5)
    @Test
    void concurrentSameDayTransfersKeepAContinuousChain() throws Exception {
        long entityId = newEntity();
        long skuId = createSku(entityId);
        long originalCenter = createCostCenter(entityId, "Concurrent original center");
        long firstTarget = createCostCenter(entityId, "Concurrent first target");
        long secondTarget = createCostCenter(entityId, "Concurrent second target");
        long assetId = registerAsset(entityId, skuId, reference("AST"), reference("AP"), originalCenter,
                "concurrent-transfer-acquisition-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, IN_SERVICE_ON, "Fictional concurrent activation");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> transferConcurrently(ready, start, entityId, assetId,
                    firstTarget, "concurrent-transfer-first"));
            var second = executor.submit(() -> transferConcurrently(ready, start, entityId, assetId,
                    secondTarget, "concurrent-transfer-second"));
            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS), "Both transfer workers should reach the start gate");
            } finally {
                start.countDown();
            }
            first.get(15, TimeUnit.SECONDS);
            second.get(15, TimeUnit.SECONDS);
        }

        var history = assets.transfers(ADMIN, entityId, assetId);
        assertEquals(2, history.size());
        assertEquals(originalCenter, history.getFirst().fromCostCenterId());
        assertTrue(history.get(0).id() < history.get(1).id());
        assertEquals(history.getFirst().toCostCenterId(), history.get(1).fromCostCenterId());
        assertEquals(history.getLast().toCostCenterId(), assets.asset(ADMIN, entityId, assetId).costCenterId());
        assertEquals(history.getLast().toCostCenterId(), assets.costCenterReport(ADMIN, entityId)
                .getFirst().costCenterId());
    }

    /** Waits for the shared gate before submitting an identical acquisition command. */
    private long registerConcurrently(CountDownLatch ready, CountDownLatch start, long entityId, long skuId,
                                      String assetReference, String acquisitionReference, String key)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent acquisition start gate was not released.");
        }
        return registerAsset(entityId, skuId, assetReference, acquisitionReference, null, key);
    }

    /** Waits for the shared gate before submitting one concurrent same-day transfer. */
    private AssetTransfer transferConcurrently(CountDownLatch ready, CountDownLatch start, long entityId,
                                               long assetId, long targetCenter, String key)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent transfer start gate was not released.");
        }
        return assets.transferAsset(ADMIN, entityId, assetId, targetCenter, TRANSFER_DATE,
                "Concurrent same-day transfer", key);
    }

    /** Counts acquisition registration events for one persisted asset. */
    private int acquisitionEvents(long assetId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM assets_history
                WHERE entity_id = ? AND asset_id = ? AND event_type = 'ACQUISITION_REGISTERED'
                """, Integer.class, persistedEntityId, assetId);
    }

    /** Registers an asset with deterministic fictional EUR values for a scenario. */
    private long registerAsset(long entityId, long skuId, String assetReference, String acquisitionReference,
                               Long costCenterId, String key) {
        return assets.registerAcquisition(ADMIN, entityId, assetReference, skuId, null, acquisitionReference,
                ACQUIRED_ON, new BigDecimal("120.00"), new BigDecimal("20.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, costCenterId, key);
    }

    /** Creates an active fictional Accounting cost center. */
    private long createCostCenter(long entityId, String name) {
        return accounting.createCostCenter(ADMIN, entityId, reference("CC"), name);
    }

    /** Creates a fresh fictional EUR legal entity. */
    private long newEntity() {
        String code = "AST-TR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional asset transfer entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    /** Creates and activates a fictional bulk-tracked Catalog SKU. */
    private long createSku(long entityId) {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String family = "F-" + suffix;
        String category = "C-" + suffix;
        String item = "SKU-" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "Fictional asset family");
        catalog.createCategory(ADMIN, entityId, category, "Fictional asset category", null);
        try {
            catalog.unit(ADMIN, entityId, "EA");
        } catch (IllegalArgumentException ex) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, entityId, item, "Fictional industrial asset", family,
                category, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    /** Creates a unique uppercase reference with the supplied domain prefix. */
    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}