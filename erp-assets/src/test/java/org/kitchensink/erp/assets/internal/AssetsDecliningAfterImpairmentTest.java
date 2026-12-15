// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises declining-balance calculations across approved impairments using persisted H2 records. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_declining_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AssetsDecliningAfterImpairmentTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired
    private AssetService assets;
    @Autowired
    private CatalogService catalog;
    @Autowired
    private PlatformService platform;

    @Test
    void approvedImpairmentsAffectDecliningBalanceBasisExactlyOnce() {
        long entityId = newEntity();
        long skuId = sku(entityId);
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("2000.00"), BigDecimal.ZERO,
                12, DepreciationMethod.DECLINING_BALANCE, new BigDecimal("24.0000"), null,
                "declining-acquire-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1), "Fictional asset in service");

        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "declining-jan-" + UUID.randomUUID());
        assertEquals(new BigDecimal("40.00"), january.depreciationAmount());
        assertEquals(new BigDecimal("1960.00"), january.closingCarryingValue());
        var januaryApproved = assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        var firstImpairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("40.00"), reference("IMP"), "Fictional February impairment A",
                "declining-impair-a-" + UUID.randomUUID());
        var secondImpairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("60.00"), reference("IMP"), "Fictional February impairment B",
                "declining-impair-b-" + UUID.randomUUID());
        assets.approveImpairmentPreview(ADMIN, entityId, firstImpairment.id());
        assets.approveImpairmentPreview(ADMIN, entityId, secondImpairment.id());

        var february = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "declining-feb-" + UUID.randomUUID());
        assertEquals(new BigDecimal("1960.00"), february.openingCarryingValue());
        assertEquals(new BigDecimal("100.00"), february.impairmentAmount());
        assertEquals(new BigDecimal("37.20"), february.depreciationAmount());
        assertEquals(new BigDecimal("1822.80"), february.closingCarryingValue());
        var februaryApproved = assets.approveDepreciationPreview(ADMIN, entityId, february.id());
        assertEquals(februaryApproved, assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), february.idempotencyKey()));

        var march = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31), "declining-mar-" + UUID.randomUUID());
        assertEquals(new BigDecimal("1822.80"), march.openingCarryingValue());
        assertEquals(new BigDecimal("0.00"), march.impairmentAmount());
        assertEquals(new BigDecimal("36.46"), march.depreciationAmount());
        assertEquals(new BigDecimal("1786.34"), march.closingCarryingValue());
        var marchApproved = assets.approveDepreciationPreview(ADMIN, entityId, march.id());

        var finalPreview = march;
        for (int month = 4; month <= 12; month++) {
            LocalDate startsOn = LocalDate.of(2028, month, 1);
            LocalDate endsOn = startsOn.with(TemporalAdjusters.lastDayOfMonth());
            finalPreview = assets.previewDepreciation(ADMIN, entityId, assetId, startsOn, endsOn,
                    "declining-month-" + month + "-" + UUID.randomUUID());
            assertTrue(finalPreview.depreciationAmount().signum() >= 0);
            assertTrue(finalPreview.closingCarryingValue().compareTo(finalPreview.residualValue()) >= 0);
            assets.approveDepreciationPreview(ADMIN, entityId, finalPreview.id());
        }
        assertEquals(new BigDecimal("0.00"), finalPreview.closingCarryingValue());
        assertEquals(finalPreview.openingCarryingValue(), finalPreview.depreciationAmount());
        assertEquals(12, assets.depreciationPreviews(ADMIN, entityId, assetId).size());
        assertTrue(assets.depreciationPreviews(ADMIN, entityId, assetId).contains(januaryApproved));
        assertTrue(assets.depreciationPreviews(ADMIN, entityId, assetId).contains(februaryApproved));
        assertTrue(assets.depreciationPreviews(ADMIN, entityId, assetId).contains(marchApproved));
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "declining-after-life"));
    }

    @Test
    void decliningBalanceNeverDepreciatesBelowResidualValue() {
        long entityId = newEntity();
        long skuId = sku(entityId);
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("2000.00"),
                new BigDecimal("1990.00"), 12, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("100.0000"), null, "residual-acquire-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1), "Fictional asset in service");

        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "residual-jan-" + UUID.randomUUID());
        assertEquals(new BigDecimal("10.00"), january.depreciationAmount());
        assertEquals(new BigDecimal("1990.00"), january.closingCarryingValue());
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        var february = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "residual-feb-" + UUID.randomUUID());
        assertEquals(new BigDecimal("0.00"), february.depreciationAmount());
        assertEquals(new BigDecimal("1990.00"), february.closingCarryingValue());
    }

    private long newEntity() {
        String code = "AST-DB-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional declining-balance entity", "EUR");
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
        long skuId = catalog.createProduct(ADMIN, entityId, item, "Fictional industrial asset", family,
                category, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}