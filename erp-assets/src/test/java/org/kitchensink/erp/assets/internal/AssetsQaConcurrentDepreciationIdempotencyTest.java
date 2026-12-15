// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independently checks concurrent same-key depreciation previews have one persisted effect. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_qa_concurrent_preview;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AssetsQaConcurrentDepreciationIdempotencyTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate PERIOD_START = LocalDate.of(2028, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2028, 1, 31);
    private static final String IDEMPOTENCY_KEY = "qa-concurrent-depreciation-2028-01";

    @Autowired private AssetService assets;
    @Autowired private CatalogService catalog;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;

    /** Simultaneous identical requests resolve to one preview and one history effect. */
    @Test
    void concurrentSameKeyRequestsReturnOnePreviewWithoutDuplicateHistory() throws Exception {
        long entityId = newEntity();
        long skuId = createSku(entityId);
        long assetId = assets.registerAcquisition(ADMIN, entityId, "QA-AST-CONCURRENT", skuId,
                null, "QA-AP-CONCURRENT", PERIOD_START, new BigDecimal("1000.00"),
                new BigDecimal("100.00"), 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "qa-concurrent-acquisition");
        assets.activateAsset(ADMIN, entityId, assetId, PERIOD_START, "QA concurrent preview fixture");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> requestPreview(ready, start, entityId, assetId));
            var second = executor.submit(() -> requestPreview(ready, start, entityId, assetId));
            try {
                assertTrue(ready.await(5, TimeUnit.SECONDS), "Both preview workers should reach the start gate");
            } finally {
                start.countDown();
            }
            var firstPreview = first.get(15, TimeUnit.SECONDS);
            var secondPreview = second.get(15, TimeUnit.SECONDS);

            assertEquals(firstPreview.id(), secondPreview.id());
            assertEquals(firstPreview, secondPreview);
            assertEquals(new BigDecimal("75.00"), firstPreview.depreciationAmount());
            assertEquals(new BigDecimal("925.00"), firstPreview.closingCarryingValue());
            assertEquals(1, assets.depreciationPreviews(ADMIN, entityId, assetId).size());
            assertEquals(1, jdbc.queryForObject("""
                    SELECT COUNT(*) FROM assets_history
                    WHERE entity_id = ? AND asset_id = ? AND record_type = 'DEPRECIATION'
                        AND record_id = ? AND event_type = 'DEPRECIATION_PREVIEW_CREATED'
                    """, Integer.class, entityId, assetId, firstPreview.id()));
        }
    }

    private DepreciationPreview requestPreview(CountDownLatch ready,
            CountDownLatch start, long entityId, long assetId) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent preview start gate was not released.");
        }
        return assets.previewDepreciation(ADMIN, entityId, assetId, PERIOD_START, PERIOD_END, IDEMPOTENCY_KEY);
    }

    private long newEntity() {
        String code = "QA-AST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "QA concurrent asset entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private long createSku(long entityId) {
        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String family = "QA-AF-" + suffix;
        String category = "QA-AC-" + suffix;
        String code = "QA-AS-" + suffix;
        catalog.createFamily(ADMIN, entityId, family, "QA asset family");
        catalog.createCategory(ADMIN, entityId, category, "QA asset category", null);
        try {
            catalog.unit(ADMIN, entityId, "EA");
        } catch (IllegalArgumentException ex) {
            catalog.createUnit(ADMIN, entityId, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, entityId, code, "QA concurrent asset SKU",
                family, category, "EA", TrackingPolicy.BULK,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }
}