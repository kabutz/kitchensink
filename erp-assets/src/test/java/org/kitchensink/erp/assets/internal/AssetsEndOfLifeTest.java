// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetPeriodClose;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies end-of-life asset close and disposal behavior against the real H2-backed service. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_end_of_life_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
class AssetsEndOfLifeTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);

    @Autowired
    private AssetService assets;
    @Autowired
    private CatalogService catalog;
    @Autowired
    private AccountingService accounting;
    @Autowired
    private PlatformService platform;

    /** Verifies closure and retry after an asset's final depreciation month without inventing a later preview. */
    @Test
    void closesAfterFinalDepreciationWithoutCreatingAnotherPreview() {
        long entityId = newEntity();
        long otherEntityId = newEntity();
        long assetId = inServiceAsset(entityId, 1);
        inServiceAsset(otherEntityId, 1);
        var january = approvedPreview(entityId, assetId, 1, "final-january");
        assertEquals(new BigDecimal("100.00"), january.depreciationAmount());
        assertEquals(new BigDecimal("20.00"), january.closingCarryingValue());

        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "past-final-month"));

        var close = assets.closeAssetPeriod(ADMIN, entityId, LocalDate.of(2028, 2, 1),
                LocalDate.of(2028, 2, 29), "Close after completed useful life", "final-february-close");
        assertEquals("CLOSED_PREVIEW", close.status());
        assertEquals(close, assets.closeAssetPeriod(ADMIN, entityId, LocalDate.of(2028, 2, 1),
                LocalDate.of(2028, 2, 29), "Close after completed useful life", "final-february-close"));
        assertThrows(IllegalArgumentException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "Changed close reason",
                "final-february-close"));
        assertThrows(IllegalStateException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 29), new BigDecimal("25.00"), reference("DSP"),
                "Disposal after register close", "closed-month-disposal"));
        assertNull(assets.disposalPreview(ADMIN, entityId, assetId));
        assertEquals(1, assets.depreciationPreviews(ADMIN, entityId, assetId).size());
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertTrue(accounting.searchJournals(ADMIN, entityId, "", null, 0, 100).entries().isEmpty());
    }

    /** Ensures a missing or pending eligible preview blocks closure even beside a completed schedule. */
    @Test
    void eligibleOrPendingPreviewStillBlocksCloseAfterAnotherAssetCompletesItsLife() {
        long entityId = newEntity();
        long completedAssetId = inServiceAsset(entityId, 1);
        long eligibleAssetId = inServiceAsset(entityId, 2);
        approvedPreview(entityId, completedAssetId, 1, "completed-january");
        approvedPreview(entityId, eligibleAssetId, 1, "eligible-january");
        String closeKey = "eligible-february-close-" + UUID.randomUUID();

        assertThrows(IllegalStateException.class, () -> closeFebruary(entityId, closeKey));
        var pendingFebruary = assets.previewDepreciation(ADMIN, entityId, eligibleAssetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "eligible-february-preview");
        assertThrows(IllegalStateException.class, () -> closeFebruary(entityId, closeKey));

        assets.approveDepreciationPreview(ADMIN, entityId, pendingFebruary.id());
        var close = closeFebruary(entityId, closeKey);
        assertEquals(close, closeFebruary(entityId, closeKey));
        assertEquals(1, assets.depreciationPreviews(ADMIN, entityId, completedAssetId).size());
        assertEquals(2, assets.depreciationPreviews(ADMIN, entityId, eligibleAssetId).size());
        assertTrue(accounting.searchJournals(ADMIN, entityId, "", null, 0, 100).entries().isEmpty());
    }

    /** Ensures a prospective useful-life extension makes its effective depreciation month eligible. */
    @Test
    void prospectiveLifeExtensionMakesTheEffectiveMonthRequiredForClose() {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, 1);
        approvedPreview(entityId, assetId, 1, "extension-january");
        assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("20.00"), 2, DepreciationMethod.STRAIGHT_LINE, null,
                "Extend useful life prospectively", "extend-life-february");

        assertThrows(IllegalStateException.class, () -> closeFebruary(entityId, "extension-close"));
        var february = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "extension-february-preview");
        assets.approveDepreciationPreview(ADMIN, entityId, february.id());
        assertEquals("CLOSED_PREVIEW", closeFebruary(entityId, "extension-close").status());
    }

    /** Checks disposal carrying values before, during, and after the final eligible depreciation month. */
    @Test
    void disposalUsesApprovedPeriodOrCarriesFinalResidualBeforeOnAndAfterLastMonth() {
        long entityId = newEntity();
        long beforeLastMonth = inServiceAsset(entityId, 2);
        var january = approvedPreview(entityId, beforeLastMonth, 1, "dispose-before-last-january");
        var januaryDisposal = assets.disposeAsset(ADMIN, entityId, beforeLastMonth, LocalDate.of(2028, 1, 31),
                new BigDecimal("75.00"), reference("DSP"), "Dispose before final schedule month",
                "dispose-before-last");
        assertEquals(january.closingCarryingValue(), januaryDisposal.carryingValue());

        long onLastMonth = inServiceAsset(entityId, 1);
        var finalJanuary = approvedPreview(entityId, onLastMonth, 1, "dispose-on-last-january");
        var finalDisposal = assets.disposeAsset(ADMIN, entityId, onLastMonth, LocalDate.of(2028, 1, 31),
                new BigDecimal("25.00"), reference("DSP"), "Dispose in final schedule month",
                "dispose-on-last");
        assertEquals(new BigDecimal("20.00"), finalJanuary.closingCarryingValue());
        assertEquals(new BigDecimal("20.00"), finalDisposal.carryingValue());

        long afterLastMonth = inServiceAsset(entityId, 1);
        approvedPreview(entityId, afterLastMonth, 1, "dispose-after-last-january");
        var disposal = assets.disposeAsset(ADMIN, entityId, afterLastMonth, LocalDate.of(2028, 2, 29),
                new BigDecimal("25.00"), reference("DSP"), "Dispose after completed schedule",
                "dispose-after-last");
        assertEquals(new BigDecimal("20.00"), disposal.carryingValue());
        assertEquals(new BigDecimal("5.00"), disposal.estimatedGainLoss());
        assertEquals(disposal, assets.disposeAsset(ADMIN, entityId, afterLastMonth, LocalDate.of(2028, 2, 29),
                new BigDecimal("25.00"), disposal.reference(), disposal.reason(), disposal.idempotencyKey()));
        assertEquals(AssetStatus.DISPOSED, assets.asset(ADMIN, entityId, afterLastMonth).status());
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, afterLastMonth).ledgerStatus());
        assertEquals(1, assets.depreciationPreviews(ADMIN, entityId, afterLastMonth).size());
        assertTrue(accounting.searchJournals(ADMIN, entityId, "", null, 0, 100).entries().isEmpty());
    }

    /** Preserves later depreciation history when a conflicting earlier disposal is rejected. */
    @Test
    void disposalCannotBeBackdatedBeforeLaterRecordedDepreciation() {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, 2);
        approvedPreview(entityId, assetId, 1, "backdated-disposal-january");
        var february = approvedPreview(entityId, assetId, 2, "backdated-disposal-february");

        assertThrows(IllegalStateException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 31), new BigDecimal("25.00"), reference("DSP"),
                "Backdated disposal before recorded February depreciation", "backdated-disposal"));

        assertEquals(february, assets.depreciationPreviews(ADMIN, entityId, assetId).get(1));
        assertNull(assets.disposalPreview(ADMIN, entityId, assetId));
        assertEquals(AssetStatus.IN_SERVICE, assets.asset(ADMIN, entityId, assetId).status());
        assertTrue(accounting.searchJournals(ADMIN, entityId, "", null, 0, 100).entries().isEmpty());
    }

    /** Closes the fixed February 2028 test period. */
    private AssetPeriodClose closeFebruary(long entityId, String key) {
        return assets.closeAssetPeriod(ADMIN, entityId, LocalDate.of(2028, 2, 1),
                LocalDate.of(2028, 2, 29), "Close February asset register", key);
    }

    /** Creates and approves a monthly depreciation preview in 2028. */
    private DepreciationPreview approvedPreview(long entityId, long assetId, int month, String key) {
        LocalDate startsOn = LocalDate.of(2028, month, 1);
        var preview = assets.previewDepreciation(ADMIN, entityId, assetId, startsOn,
                startsOn.with(TemporalAdjusters.lastDayOfMonth()), key);
        return assets.approveDepreciationPreview(ADMIN, entityId, preview.id());
    }

    /** Registers and activates a fictional EUR 120 asset with the supplied useful life. */
    private long inServiceAsset(long entityId, int usefulLifeMonths) {
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), sku(entityId), null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("120.00"), new BigDecimal("20.00"),
                usefulLifeMonths, DepreciationMethod.STRAIGHT_LINE, null, null,
                "end-of-life-acquire-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1), "Fictional asset activation");
        return assetId;
    }

    /** Creates a fresh fictional EUR legal entity for one test scenario. */
    private long newEntity() {
        String code = "AST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional end-of-life test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    /** Creates an active bulk-tracked Catalog SKU owned by the entity. */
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

    /** Creates a unique uppercase reference with the supplied domain prefix. */
    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }
}