// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetPostingSourceStatus;
import org.kitchensink.erp.assets.api.AssetPostingSourceType;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Verifies stable read-only asset posting facts and effective-date dimension snapshots. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_posting_source_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AssetsPostingSourceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);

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

    @Test
    void approvedEventsKeepStableFactsAndHistoricalDimensionsWithoutPosting() {
        long entityId = newEntity();
        long otherEntityId = newEntity();
        long skuId = sku(entityId);
        long originalCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Original Center");
        long intermediateCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"),
                "Fictional Intermediate Center");
        long laterCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Later Center");
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("1200.00"),
                new BigDecimal("120.00"), 12, DepreciationMethod.STRAIGHT_LINE, null, originalCenter,
                "source-acquire-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1), "Fictional asset activation");

        var january = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                LocalDate.of(2028, 1, 31), "source-dep-jan-" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, january.id()));
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        assets.transferAsset(ADMIN, entityId, assetId, laterCenter, LocalDate.of(2028, 2, 1),
                "Fictional later transfer", "source-transfer-first-" + UUID.randomUUID());
        assets.transferAsset(ADMIN, entityId, assetId, intermediateCenter, LocalDate.of(2028, 2, 1),
                "Fictional same-day transfer", "source-transfer-second-" + UUID.randomUUID());
        assets.transferAsset(ADMIN, entityId, assetId, laterCenter, LocalDate.of(2028, 2, 1),
                "Fictional final same-day transfer", "source-transfer-third-" + UUID.randomUUID());
        assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1), new BigDecimal("200.00"),
                10, DepreciationMethod.STRAIGHT_LINE, null, "Fictional prospective estimate", "source-revise-"
                        + UUID.randomUUID());
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("100.00"), reference("IMP"), "Fictional impairment", "source-impair-"
                        + UUID.randomUUID());
        assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
        var february = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                LocalDate.of(2028, 2, 29), "source-dep-feb-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, february.id());
        var disposalReview = assets.reviewDisposal(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 29),
                new BigDecimal("350.00"));
        var disposal = assets.confirmDisposal(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 29),
                new BigDecimal("350.00"), reference("DSP"), "Fictional disposal", "source-disposal-"
                        + UUID.randomUUID(), disposalReview.revision());

        int historyCount = historyCount(entityId, assetId);
        int journalCount = journalCount(entityId);
        var depreciationSource = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, january.id());
        assertEquals(new BigDecimal("90.00"), depreciationSource.amount());
        assertEquals(LocalDate.of(2028, 1, 31), depreciationSource.effectiveOn());
        assertEquals(originalCenter, depreciationSource.costCenterId());
        assertEquals(AssetPostingSourceStatus.APPROVED_PREVIEW, depreciationSource.status());
        assertEquals("FA-DEPRECIATION", depreciationSource.accountingSourceType());
        assertEquals("ASSET:" + assetId + ":PERIOD:2028-01", depreciationSource.accountingSourceReference());

        var impairmentSource = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.IMPAIRMENT, impairment.id());
        assertEquals(new BigDecimal("100.00"), impairmentSource.amount());
        assertEquals(laterCenter, impairmentSource.costCenterId());
        assertEquals("ASSET:" + assetId + ":IMPAIRMENT:" + impairment.id(),
                impairmentSource.accountingSourceReference());

        var laterDepreciationSource = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, february.id());
        assertEquals(laterCenter, laterDepreciationSource.costCenterId());
        assertNotEquals(depreciationSource.accountingSourceReference(),
                laterDepreciationSource.accountingSourceReference());

        var disposalSource = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        assertEquals(AssetPostingSourceStatus.CONFIRMED_NOT_POSTED, disposalSource.status());
        assertEquals(new BigDecimal("350.00"), disposalSource.proceeds());
        assertEquals(disposal.carryingValue(), disposalSource.carryingValue());
        assertEquals(laterCenter, disposalSource.costCenterId());
        assertEquals("ASSET:" + assetId + ":DISPOSAL:" + disposal.id(),
                disposalSource.accountingSourceReference());

        assertEquals(depreciationSource, assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, january.id()));
        var restartedService = new JdbcAssetService(jdbc, platform, catalog, accounting,
                Clock.fixed(Instant.parse("2029-01-31T12:00:00Z"), ZoneOffset.UTC));
        assertEquals(depreciationSource, restartedService.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, january.id()));
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(historyCount, historyCount(entityId, assetId));
        assertEquals(journalCount, journalCount(entityId));
        assertEquals(0, journalCount);

        assertThrows(SecurityException.class, () -> assets.postingSource(VIEWER, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, january.id()));
        assertThrows(IllegalArgumentException.class, () -> assets.postingSource(ADMIN, otherEntityId, assetId,
                AssetPostingSourceType.DEPRECIATION, january.id()));
        assertThrows(IllegalArgumentException.class, () -> assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DEPRECIATION, Long.MAX_VALUE));
    }

    private int historyCount(long entityId, long assetId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM assets_history WHERE entity_id = ? AND asset_id = ?",
                Integer.class, entityId, assetId);
    }

    private int journalCount(long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?",
                Integer.class, entityId);
    }

    private long newEntity() {
        String code = "AST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional Asset source entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private long sku(long entityId) {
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
        long skuId = catalog.createProduct(ADMIN, entityId, item, "Fictional asset source SKU", family,
                category, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}