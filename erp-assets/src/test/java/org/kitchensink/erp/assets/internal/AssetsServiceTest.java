// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Exercises asset depreciation, register states and non-posting disposal estimates on H2. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class AssetsServiceTest {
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
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private MockMvc mvc;

    @Test
    void straightLinePartialPeriodRoundingAndFinalResidualAreExact() {
        long entityId = newEntity();
        long skuId = sku(entityId, TrackingPolicy.SERIAL);
        String key = "acquisition-" + UUID.randomUUID();
        String assetReference = reference("AST");
        long assetId = assets.registerAcquisition(ADMIN, entityId, assetReference, skuId,
                "SERIAL-EDU-01", "AP-INV-EDU-01", LocalDate.of(2028, 1, 10),
                new BigDecimal("1200.00"), new BigDecimal("120.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, key);
        assertEquals(assetId, assets.registerAcquisition(ADMIN, entityId, assetReference, skuId,
                "SERIAL-EDU-01", "AP-INV-EDU-01", LocalDate.of(2028, 1, 10),
                new BigDecimal("1200.00"), new BigDecimal("120.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, key));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), skuId, "SERIAL-EDU-01", "AP-INV-EDU-DUP", LocalDate.of(2028, 1, 10),
                new BigDecimal("1200.00"), new BigDecimal("120.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, "duplicate-serial-" + UUID.randomUUID()));
        var draft = assets.asset(ADMIN, entityId, assetId);
        assertEquals(AssetStatus.DRAFT, draft.status());
        assertEquals(AssetLedgerStatus.NOT_POSTED, draft.ledgerStatus());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 15), "Fictional placed in service");

        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "dep-jan-" + UUID.randomUUID());
        assertEquals(17, january.serviceDays());
        assertEquals(new BigDecimal("49.35"), january.depreciationAmount());
        assertEquals(new BigDecimal("1150.65"), january.closingCarryingValue());
        assertEquals(DepreciationPreviewStatus.PREVIEW, january.status());
        assertEquals(january, assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), january.idempotencyKey()));
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "different-dep-key"));
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "next-month-before-approval"));
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        var december = january;
        for (int month = 2; month <= 12; month++) {
            LocalDate start = LocalDate.of(2028, month, 1);
            LocalDate end = start.with(java.time.temporal.TemporalAdjusters.lastDayOfMonth());
            december = assets.previewDepreciation(ADMIN, entityId, assetId, start, end,
                    "dep-month-" + month + "-" + UUID.randomUUID());
            assets.approveDepreciationPreview(ADMIN, entityId, december.id());
        }
        assertEquals(new BigDecimal("1080.00"), december.accumulatedDepreciation());
        assertEquals(new BigDecimal("120.00"), december.closingCarryingValue());
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "beyond-life"));
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(12, assets.depreciationPreviews(ADMIN, entityId, assetId).size());
    }

    @Test
    void revisionResidualCannotExceedEffectiveCarryingValueAndRejectedKeyCanBeReused() {
        long entityId = newEntity();
        long skuId = sku(entityId, TrackingPolicy.BULK);
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 1, 1), new BigDecimal("1200.00"), BigDecimal.ZERO,
                12, DepreciationMethod.STRAIGHT_LINE, null, null, "revision-carrying-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1), "Fictional activation");

        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "revision-carrying-jan");
        assertEquals(new BigDecimal("100.00"), january.depreciationAmount());
        var approvedJanuary = assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        String revisionKey = "revision-carrying-feb-" + UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), new BigDecimal("1150.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, "Residual exceeds carrying value", revisionKey));

        var revision = assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("1100.00"), 12, DepreciationMethod.STRAIGHT_LINE, null,
                "Corrected residual equals carrying value", revisionKey);
        assertEquals(new BigDecimal("1100.00"), revision.residualValue());
        var february = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "revision-carrying-feb-preview");
        assertEquals(new BigDecimal("0.00"), february.depreciationAmount());
        assertEquals(new BigDecimal("1100.00"), february.closingCarryingValue());
        assertEquals(approvedJanuary, assets.depreciationPreviews(ADMIN, entityId, assetId).getFirst());
    }

    @Test
    void usefulLifeRevisionMustLeaveEffectiveMonthCalculable() {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, LocalDate.of(2028, 1, 1), new BigDecimal("1200.00"),
                new BigDecimal("100.00"), 12);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "life-boundary-jan");
        assertEquals(new BigDecimal("91.67"), january.depreciationAmount());
        var approvedJanuary = assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        String revisionKey = "life-boundary-feb-" + UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), new BigDecimal("100.00"), 1,
                DepreciationMethod.STRAIGHT_LINE, null, "Life ends before effective month", revisionKey));

        var revision = assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("100.00"), 2, DepreciationMethod.STRAIGHT_LINE, null,
                "Corrected life leaves a final period", revisionKey);
        assertEquals(2, revision.usefulLifeMonths());
        var february = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "life-boundary-feb-preview");
        assertEquals(new BigDecimal("1008.33"), february.depreciationAmount());
        assertEquals(new BigDecimal("100.00"), february.closingCarryingValue());
        assertEquals(approvedJanuary, assets.depreciationPreviews(ADMIN, entityId, assetId).getFirst());
    }

    @Test
    void unresolvedPeriodBlocksLaterEstimateAndImpairmentUntilApproved() {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, LocalDate.of(2028, 1, 1), new BigDecimal("1200.00"),
                BigDecimal.ZERO, 12);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "unresolved-jan-preview");
        String revisionKey = "unresolved-revision-" + UUID.randomUUID();
        IllegalStateException revisionBlocked = assertThrows(IllegalStateException.class,
                () -> assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                        BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE, null,
                        "Waiting for January", revisionKey));
        assertTrue(revisionBlocked.getMessage().contains("2028-01"));

        String impairmentKey = "unresolved-impairment-" + UUID.randomUUID();
        String impairmentReference = reference("IMP");
        IllegalStateException impairmentBlocked = assertThrows(IllegalStateException.class,
                () -> assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                        new BigDecimal("10.00"), impairmentReference, "Waiting for January", impairmentKey));
        assertTrue(impairmentBlocked.getMessage().contains("2028-01"));

        assets.approveDepreciationPreview(ADMIN, entityId, january.id());
        var revision = assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE, null,
                "January resolved", revisionKey);
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("10.00"), impairmentReference, "January resolved", impairmentKey);
        assertEquals(LocalDate.of(2028, 2, 1), revision.effectiveOn());
        assertEquals(new BigDecimal("10.00"), impairment.amount());
    }

    @Test
    void revisionAndImpairmentRespectTheSameMonthCapacityInEitherOrder() {
        long revisionFirstEntity = newEntity();
        long revisionFirstAsset = inServiceAsset(revisionFirstEntity, LocalDate.of(2029, 1, 1),
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12);
        var firstJanuary = assets.previewDepreciation(ADMIN, revisionFirstEntity, revisionFirstAsset,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "revision-first-jan");
        assets.approveDepreciationPreview(ADMIN, revisionFirstEntity, firstJanuary.id());

        assets.reviseEstimates(ADMIN, revisionFirstEntity, revisionFirstAsset, LocalDate.of(2029, 2, 1),
                new BigDecimal("1050.00"), 12, DepreciationMethod.STRAIGHT_LINE, null,
                "Reserve February residual", "revision-first-key");
        String firstImpairmentKey = "revision-first-impairment-" + UUID.randomUUID();
        String firstImpairmentReference = reference("IMP");
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, revisionFirstEntity,
                revisionFirstAsset, LocalDate.of(2029, 2, 1), new BigDecimal("100.00"),
                firstImpairmentReference, "Exceeds remaining February capacity", firstImpairmentKey));
        var firstImpairment = assets.recordImpairment(ADMIN, revisionFirstEntity, revisionFirstAsset,
                LocalDate.of(2029, 2, 1), new BigDecimal("50.00"), firstImpairmentReference,
                "Corrected February capacity", firstImpairmentKey);
        assets.approveImpairmentPreview(ADMIN, revisionFirstEntity, firstImpairment.id());

        long impairmentFirstEntity = newEntity();
        long impairmentFirstAsset = inServiceAsset(impairmentFirstEntity, LocalDate.of(2029, 1, 1),
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12);
        var secondJanuary = assets.previewDepreciation(ADMIN, impairmentFirstEntity, impairmentFirstAsset,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "impairment-first-jan");
        assets.approveDepreciationPreview(ADMIN, impairmentFirstEntity, secondJanuary.id());

        String secondRevisionKey = "impairment-first-revision-" + UUID.randomUUID();
        String secondImpairmentReference = reference("IMP");
        var secondImpairment = assets.recordImpairment(ADMIN, impairmentFirstEntity, impairmentFirstAsset,
                LocalDate.of(2029, 2, 1), new BigDecimal("100.00"), secondImpairmentReference,
                "Reserve February carrying value", "impairment-first-key");
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, impairmentFirstEntity,
                impairmentFirstAsset, LocalDate.of(2029, 2, 1), new BigDecimal("1050.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, "Exceeds post-impairment carrying value", secondRevisionKey));
        var secondRevision = assets.reviseEstimates(ADMIN, impairmentFirstEntity, impairmentFirstAsset,
                LocalDate.of(2029, 2, 1), new BigDecimal("1000.00"), 12, DepreciationMethod.STRAIGHT_LINE,
                null, "Corrected post-impairment residual", secondRevisionKey);
        assertEquals(new BigDecimal("1000.00"), secondRevision.residualValue());
        assets.approveImpairmentPreview(ADMIN, impairmentFirstEntity, secondImpairment.id());
    }

    @Test
    void concurrentRevisionAndImpairmentCannotExceedEffectiveCarryingValue() throws Exception {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, LocalDate.of(2029, 1, 1),
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "concurrent-timeline-jan");
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        String revisionKey = "concurrent-timeline-revision-" + UUID.randomUUID();
        String impairmentKey = "concurrent-timeline-impairment-" + UUID.randomUUID();
        String impairmentReference = reference("IMP");
        try {
            var revision = executor.submit(() -> {
                start.await();
                try {
                    assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2029, 2, 1),
                            new BigDecimal("1050.00"), 12, DepreciationMethod.STRAIGHT_LINE, null,
                            "Concurrent residual reservation", revisionKey);
                    return true;
                } catch (IllegalArgumentException ex) {
                    return false;
                }
            });
            var impairment = executor.submit(() -> {
                start.await();
                try {
                    assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2029, 2, 1),
                            new BigDecimal("100.00"), impairmentReference, "Concurrent capacity reservation",
                            impairmentKey);
                    return true;
                } catch (IllegalArgumentException ex) {
                    return false;
                }
            });
            start.countDown();
            assertTrue(revision.get(10, TimeUnit.SECONDS) ^ impairment.get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, assets.estimateRevisions(ADMIN, entityId, assetId).size()
                + assets.impairmentPreviews(ADMIN, entityId, assetId).size());
    }

    @Test
    void concurrentImpairmentApprovalsRecordOnlyOneAcceptanceEvent() throws Exception {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, LocalDate.of(2029, 1, 1),
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "impairment-approval-jan");
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2029, 2, 1),
                new BigDecimal("50.00"), reference("IMP"), "Concurrent approval fixture",
                "concurrent-impairment-approval-" + UUID.randomUUID());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent approval start gate was not released.");
                }
                return assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
            });
            var second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent approval start gate was not released.");
                }
                return assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW, first.get(10, TimeUnit.SECONDS).status());
            assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW, second.get(10, TimeUnit.SECONDS).status());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
        assertEquals(1, approvalEventCount(entityId, assetId, "IMPAIRMENT", impairment.id(),
                "IMPAIRMENT_PREVIEW_APPROVED"));
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.impairmentPreviews(ADMIN, entityId, assetId).getFirst().status());
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.approveImpairmentPreview(ADMIN, entityId, impairment.id()).status());
        assertEquals(1, approvalEventCount(entityId, assetId, "IMPAIRMENT", impairment.id(),
                "IMPAIRMENT_PREVIEW_APPROVED"));
    }

    @Test
    void concurrentDepreciationApprovalsRecordOnlyOneAcceptanceEvent() throws Exception {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, LocalDate.of(2029, 1, 1),
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12);
        var depreciation = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "concurrent-depreciation-approval");

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent approval start gate was not released.");
                }
                return assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
            });
            var second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent approval start gate was not released.");
                }
                return assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW, first.get(10, TimeUnit.SECONDS).status());
            assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW, second.get(10, TimeUnit.SECONDS).status());
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
        assertEquals(1, approvalEventCount(entityId, assetId, "DEPRECIATION", depreciation.id(),
                "DEPRECIATION_PREVIEW_APPROVED"));
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id()).status());
        assertEquals(1, approvalEventCount(entityId, assetId, "DEPRECIATION", depreciation.id(),
                "DEPRECIATION_PREVIEW_APPROVED"));
    }

    @Test
    void impairmentApprovalRollsBackStatusAndHistoryTogether() {
        long entityId = newEntity();
        long assetId = inServiceAsset(entityId, LocalDate.of(2029, 1, 1),
                new BigDecimal("1200.00"), BigDecimal.ZERO, 12);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 1, 1), LocalDate.of(2029, 1, 31), "impairment-rollback-jan");
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2029, 2, 1),
                new BigDecimal("50.00"), reference("IMP"), "Rollback approval fixture",
                "rollback-impairment-approval-" + UUID.randomUUID());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                    assets.approveImpairmentPreview(ADMIN, entityId, impairment.id()).status());
            status.setRollbackOnly();
        });
        assertEquals(DepreciationPreviewStatus.PREVIEW,
                assets.impairmentPreviews(ADMIN, entityId, assetId).getFirst().status());
        assertEquals(0, approvalEventCount(entityId, assetId, "IMPAIRMENT", impairment.id(),
                "IMPAIRMENT_PREVIEW_APPROVED"));

        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.approveImpairmentPreview(ADMIN, entityId, impairment.id()).status());
        assertEquals(1, approvalEventCount(entityId, assetId, "IMPAIRMENT", impairment.id(),
                "IMPAIRMENT_PREVIEW_APPROVED"));
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.approveImpairmentPreview(ADMIN, entityId, impairment.id()).status());
        assertEquals(1, approvalEventCount(entityId, assetId, "IMPAIRMENT", impairment.id(),
                "IMPAIRMENT_PREVIEW_APPROVED"));
    }

    @Test
    void decliningBalanceImpairmentTransfersMaintenanceDisposalAndCloseAreNonPosting() {
        long entityId = newEntity();
        long skuId = sku(entityId, TrackingPolicy.BULK);
        long fromCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Plant");
        long toCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Workshop");
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId,
                null, "AP-INV-EDU-02", LocalDate.of(2028, 2, 1), new BigDecimal("2000.00"),
                new BigDecimal("200.00"), 12, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("24.0000"), fromCostCenter, "acquire-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1), "Fictional placed in service");
        var february = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "dep-feb-" + UUID.randomUUID());
        assertEquals(new BigDecimal("40.00"), february.depreciationAmount());
        assets.approveDepreciationPreview(ADMIN, entityId, february.id());

        String revisionKey = "revise-" + UUID.randomUUID();
        var revision = assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 1),
                new BigDecimal("300.00"), 11, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("24.0000"), "Fictional prospective estimate update", revisionKey);
        assertEquals(revision, assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 1),
                new BigDecimal("300.00"), 11, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("24.0000"), "Fictional prospective estimate update", revisionKey));

        String transferKey = "transfer-" + UUID.randomUUID();
        var transfer = assets.transferAsset(ADMIN, entityId, assetId, toCostCenter,
                LocalDate.of(2028, 3, 1), "Fictional cost-center move", transferKey);
        assertEquals(transfer, assets.transferAsset(ADMIN, entityId, assetId, toCostCenter,
                LocalDate.of(2028, 3, 1), "Fictional cost-center move", transferKey));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId, null,
                LocalDate.of(2028, 3, 1), "Changed transfer", transferKey));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                toCostCenter, LocalDate.of(2028, 3, 2), "Fictional cost-center move", transferKey));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                toCostCenter, LocalDate.of(2028, 3, 1), "Changed transfer reason", transferKey));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                toCostCenter, LocalDate.of(2028, 3, 1), "Already assigned", "transfer-new-key"));
        assertEquals(fromCostCenter, transfer.fromCostCenterId());

        String impairmentKey = "impair-" + UUID.randomUUID();
        String impairmentReference = reference("IMP");
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), BigDecimal.ZERO, reference("IMP"), "Zero impairment",
                "zero-impairment"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), new BigDecimal("-1.00"), reference("IMP"), "Negative impairment",
                "negative-impairment"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 2), BigDecimal.ONE, reference("IMP"), "Invalid effective date",
                "invalid-impairment-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                null, BigDecimal.ONE, reference("IMP"), "Missing effective date", "impair-null-date"));
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 1),
                new BigDecimal("100.00"), impairmentReference, "Fictional impairment", impairmentKey);
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31), "depreciation-before-impairment"));
        var approvedImpairment = assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
        assertEquals(approvedImpairment, assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 1),
                new BigDecimal("100.00"), impairment.reference(), impairment.reason(), impairment.idempotencyKey()));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), new BigDecimal("101.00"), impairment.reference(),
                impairment.reason(), impairment.idempotencyKey()));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), new BigDecimal("100.00"), impairment.reference(),
                impairment.reason(), impairment.idempotencyKey()));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), new BigDecimal("100.00"), impairment.reference(),
                "Changed impairment reason", impairment.idempotencyKey()));
        var march = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31), "dep-mar-" + UUID.randomUUID());
        assertEquals(new BigDecimal("100.00"), march.impairmentAmount());
        assertEquals(new BigDecimal("37.20"), march.depreciationAmount());
        assets.approveDepreciationPreview(ADMIN, entityId, march.id());
        assets.recordMaintenance(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 15),
                "INSPECTION", "Fictional safety inspection", "AP-INV-MAINT-01", "maint-" + UUID.randomUUID());

        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 30), new BigDecimal("1000.00"), reference("DSP"),
                "Mid-month disposal", "dispose-midmonth"));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                null, BigDecimal.ONE, reference("DSP"), "Null disposal date", "null-disposal-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2030, 3, 31), BigDecimal.ONE, reference("DSP"), "Future disposal", "future-disposal"));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 31), BigDecimal.ONE, reference("DSP"), "Before service", "early-disposal"));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 31), new BigDecimal("1.001"), reference("DSP"),
                "Imprecise proceeds", "imprecise-proceeds"));
        String disposalKey = "dispose-" + UUID.randomUUID();
        var disposal = assets.disposeAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 31),
                new BigDecimal("1000.00"), reference("DSP"), "Fictional sale", disposalKey);
        assertEquals(new BigDecimal("1822.80"), disposal.carryingValue());
        assertEquals(new BigDecimal("-822.80"), disposal.estimatedGainLoss());
        assertEquals(disposal, assets.disposeAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 3, 31),
                new BigDecimal("1000.00"), disposal.reference(), disposal.reason(), disposalKey));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 31), new BigDecimal("999.00"), disposal.reference(),
                disposal.reason(), disposalKey));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 30), new BigDecimal("1000.00"), disposal.reference(),
                disposal.reason(), disposalKey));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 31), new BigDecimal("1000.00"), reference("DSP"),
                disposal.reason(), disposalKey));
        assertThrows(IllegalArgumentException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 3, 31), new BigDecimal("-1.00"), reference("DSP"),
                "Negative proceeds", "negative-proceeds"));
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), LocalDate.of(2028, 4, 30), "dep-apr-" + UUID.randomUUID()));

        String closeKey = "close-mar-" + UUID.randomUUID();
        var close = assets.closeAssetPeriod(ADMIN, entityId, LocalDate.of(2028, 3, 1),
                LocalDate.of(2028, 3, 31), "Fictional register close", closeKey);
        assertEquals("CLOSED_PREVIEW", close.status());
        assertEquals(close, assets.closeAssetPeriod(ADMIN, entityId, LocalDate.of(2028, 3, 1),
                LocalDate.of(2028, 3, 31), "Fictional register close", closeKey));
        assertThrows(IllegalArgumentException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31), "Changed close reason", closeKey));
        assertThrows(IllegalStateException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31), "Duplicate close",
                "close-mar-different-key"));
        var summary = assets.registerSummary(ADMIN, entityId);
        assertEquals(new BigDecimal("2000.00"), summary.acquisitionCost());
        assertEquals(new BigDecimal("77.20"), summary.accumulatedDepreciation());
        assertEquals(new BigDecimal("100.00"), summary.impairmentPreviews());
        assertEquals(new BigDecimal("0.00"), summary.estimatedCarryingValue());
        assertEquals(new BigDecimal("-822.80"), summary.estimatedDisposalGainLoss());
        assertEquals(1, summary.disposedAssets());
        assertEquals(AssetLedgerStatus.PREVIEW_ONLY, summary.ledgerStatus());

        long laterAsset = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 4, 1), new BigDecimal("100.00"),
                BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE, null, null,
                "later-asset-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, laterAsset, LocalDate.of(2028, 4, 1), "Fictional later activation");
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, laterAsset,
                LocalDate.of(2028, 4, 1), BigDecimal.ONE, impairment.reference(),
                "Duplicate impairment ref", "duplicate-impairment-reference"));
    }

    @Test
    void validatesCatalogEntityCurrencyAmountsAndRoleBoundaries() {
        long entityId = newEntity();
        long otherEntity = newEntity();
        long skuId = sku(entityId, TrackingPolicy.SERIAL);
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), skuId, null, "AP-INV-EDU", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), new BigDecimal("110.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, "asset-residual-too-high"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), skuId, null, "AP-INV-EDU", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.001"), BigDecimal.ZERO, 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, "asset-precision"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, otherEntity,
                reference("AST"), skuId, "SERIAL-OTHER", "AP-INV-EDU", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, "asset-wrong-entity"));
        assertThrows(SecurityException.class, () -> assets.searchAssets(VIEWER, entityId, "", null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.asset(ADMIN, entityId, Long.MAX_VALUE));
    }

    @Test
    void acquisitionActivationSearchRevisionAndImpairmentGuardsAreDeterministic() {
        long entityId = newEntity();
        long otherEntity = newEntity();
        long serialSku = sku(entityId, TrackingPolicy.SERIAL);
        long bulkSku = sku(entityId, TrackingPolicy.BULK);
        long inactiveSku = sku(entityId, TrackingPolicy.BULK, false);
        long localCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional local center");
        long otherCostCenter = accounting.createCostCenter(ADMIN, otherEntity,
                reference("CC"), "Fictional other entity");

        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), inactiveSku, null, "AP-INACTIVE", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "inactive-sku"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), serialSku, null, "AP-SERIAL", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "serial-required"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                "lower-case", bulkSku, null, "AP-LOWER", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "invalid-asset-reference"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                null, bulkSku, null, "AP-NULL-REFERENCE", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "null-asset-reference"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, null, LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "null-acquisition-reference"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "lower-case", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "invalid-source-reference"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-FUTURE", LocalDate.of(2030, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "future-acquisition"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-NULL-DATE", null,
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "null-acquisition-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-ZERO-COST", LocalDate.of(2028, 1, 1),
                BigDecimal.ZERO, BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "zero-acquisition-cost"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-NEGATIVE-COST", LocalDate.of(2028, 1, 1),
                new BigDecimal("-1.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "negative-acquisition-cost"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-NEGATIVE-RESIDUAL", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), new BigDecimal("-1.00"), 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, "negative-residual"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-NULL-COST", LocalDate.of(2028, 1, 1),
                null, BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE, null, null, "null-cost"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-LONG-LIFE", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 601, DepreciationMethod.STRAIGHT_LINE,
                null, null, "long-useful-life"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-NULL-KEY", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, null, null));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-LIFE", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 0, DepreciationMethod.STRAIGHT_LINE,
                null, null, "invalid-life"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-METHOD", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, null,
                null, null, "missing-method"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-SL-RATE", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                BigDecimal.ONE, null, "stray-rate"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-DB-RATE", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.DECLINING_BALANCE,
                null, null, "missing-rate"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-DB-HIGH", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("100.0001"), null, "high-rate"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-DB-PRECISION", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("1.00001"), null, "high-rate-precision"));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-CURRENCY", LocalDate.of(2028, 1, 1),
                new BigDecimal("100.00"), BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE,
                null, otherCostCenter, "foreign-cost-center"));

        String assetReference = reference("AST");
        String acquisitionKey = "valid-acquisition-" + UUID.randomUUID();
        long assetId = assets.registerAcquisition(ADMIN, entityId, assetReference, bulkSku, null,
                "AP-VALID-01", LocalDate.of(2028, 1, 15), new BigDecimal("100.00"),
                new BigDecimal("10.00"), 12, DepreciationMethod.STRAIGHT_LINE, null, null,
                acquisitionKey);
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-CHANGED", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                reference("AST"), bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, serialSku, "SERIAL-ALT", "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, "SERIAL-ALT", "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 16),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("101.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("11.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 13,
                DepreciationMethod.STRAIGHT_LINE, null, null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.DECLINING_BALANCE, new BigDecimal("24.0000"), null, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-VALID-01", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, localCostCenter, acquisitionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, bulkSku, null, "AP-DUP-REF", LocalDate.of(2028, 1, 15),
                new BigDecimal("100.00"), new BigDecimal("10.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, "duplicate-asset-reference"));
        assertThrows(IllegalArgumentException.class, () -> assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 14), "Before acquisition"));
        assertThrows(IllegalArgumentException.class, () -> assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2030, 1, 1), "Future activation"));
        assertThrows(IllegalArgumentException.class, () -> assets.activateAsset(ADMIN, entityId, assetId,
                null, "Missing activation date"));
        assertThrows(IllegalArgumentException.class, () -> assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 15), " "));
        assertThrows(IllegalArgumentException.class, () -> assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 15), "x".repeat(301)));
        var active = assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 15), "Fictional activation");
        assertEquals(active, assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 15), "Repeated activation"));
        assertThrows(IllegalStateException.class, () -> assets.activateAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 16), "Changed activation date"));
        assertThrows(IllegalArgumentException.class, () -> assets.searchAssets(ADMIN, entityId,
                null, null, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.searchAssets(ADMIN, entityId,
                "", null, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> assets.searchAssets(ADMIN, entityId,
                "", null, 1001, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.searchAssets(ADMIN, entityId,
                "", null, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> assets.searchAssets(ADMIN, entityId,
                "", null, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> assets.searchAssets(ADMIN, entityId,
                "x".repeat(101), null, 0, 10));
        assertThrows(SecurityException.class, () -> assets.registerSummary(null, entityId));
        assertEquals(1, assets.searchAssets(ADMIN, entityId, assetReference, AssetStatus.IN_SERVICE,
                0, 10).entries().size());
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "skip-january"));
        assertThrows(IllegalArgumentException.class, () -> assets.approveDepreciationPreview(ADMIN,
                entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> assets.disposalPreview(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 2), LocalDate.of(2028, 1, 31), "invalid-period"));
        assertThrows(IllegalArgumentException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                null, LocalDate.of(2028, 1, 31), "null-period-start"));
        assertThrows(IllegalArgumentException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), null, "null-period-end"));
        assertThrows(IllegalArgumentException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 30), "invalid-period-end"));
        assertThrows(IllegalArgumentException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2029, 2, 1), LocalDate.of(2029, 2, 28), "future-period"));
    }

    @Test
    void draftAndClosedPeriodGuardsRejectUnreadyAssetOperations() {
        long entityId = newEntity();
        long skuId = sku(entityId, TrackingPolicy.BULK);
        var emptySummary = assets.registerSummary(ADMIN, entityId);
        assertEquals(BigDecimal.ZERO.setScale(2), emptySummary.acquisitionCost());
        var emptyClose = assets.closeAssetPeriod(ADMIN, entityId, LocalDate.of(2028, 1, 1),
                LocalDate.of(2028, 1, 31), "No assets in the month", "empty-month-close");
        assertThrows(IllegalStateException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "Duplicate close",
                "empty-month-close-new-key"));
        assertThrows(IllegalArgumentException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 1, 2), LocalDate.of(2028, 1, 31), "Invalid period", "bad-month-close"));
        assertThrows(IllegalArgumentException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                null, LocalDate.of(2028, 1, 31), "Null start", "null-close-start"));
        assertThrows(IllegalArgumentException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 1, 1), null, "Null end", "null-close-end"));

        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 2, 1), new BigDecimal("600.00"),
                new BigDecimal("60.00"), 12, DepreciationMethod.STRAIGHT_LINE, null, null,
                "closed-period-asset-" + UUID.randomUUID());
        assertThrows(IllegalStateException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                null, LocalDate.of(2028, 2, 1), "Draft transfer", "draft-transfer"));
        assertThrows(IllegalStateException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), new BigDecimal("60.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, "Draft revision", "draft-revision"));
        assertThrows(IllegalStateException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), new BigDecimal("10.00"), reference("IMP"),
                "Draft impairment", "draft-impairment"));
        assertThrows(IllegalStateException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), "REPAIR", "Draft maintenance", reference("AP"),
                "draft-maintenance"));
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "draft-depreciation"));
        assertThrows(IllegalArgumentException.class, () -> assets.approveImpairmentPreview(ADMIN,
                entityId, Long.MAX_VALUE));
        assertThrows(IllegalStateException.class, () -> assets.disposeAsset(ADMIN, entityId, assetId,
                LocalDate.of(2028, 2, 29), BigDecimal.ZERO, reference("DSP"), "Draft disposal",
                "draft-disposal"));
        assertThrows(IllegalArgumentException.class, () -> assets.estimateRevisions(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> assets.depreciationPreviews(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> assets.transfers(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> assets.maintenanceRecords(ADMIN, entityId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> assets.impairmentPreviews(ADMIN, entityId, Long.MAX_VALUE));

        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1), "Fictional activation");
        assertThrows(IllegalStateException.class, () -> assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "closed-prior-period"));
        assertEquals(emptyClose, assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 1, 31), "No assets in the month",
                "empty-month-close"));
    }

    @Test
    void estimateTransferMaintenanceDisposalAndRegisterCloseRejectInvalidChanges() {
        long entityId = newEntity();
        long otherEntity = newEntity();
        long skuId = sku(entityId, TrackingPolicy.BULK);
        long firstCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional First Center");
        long secondCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Second Center");
        String assetReference = reference("AST");
        String acquisitionKey = "asset-lifecycle-" + UUID.randomUUID();
        long assetId = assets.registerAcquisition(ADMIN, entityId, assetReference, skuId, null,
                reference("AP"), LocalDate.of(2028, 4, 1), new BigDecimal("1000.00"),
                new BigDecimal("100.00"), 12, DepreciationMethod.STRAIGHT_LINE, null,
                firstCostCenter, acquisitionKey);
        long secondAssetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 4, 1), new BigDecimal("100.00"),
                BigDecimal.ZERO, 12, DepreciationMethod.STRAIGHT_LINE, null, null,
                "second-asset-" + UUID.randomUUID());
        assertThrows(IllegalArgumentException.class, () -> assets.registerAcquisition(ADMIN, entityId,
                assetReference, skuId, null, "AP-CHANGED", LocalDate.of(2028, 4, 1),
                new BigDecimal("1000.00"), new BigDecimal("100.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, firstCostCenter, acquisitionKey));
        assertEquals(1, assets.searchAssets(ADMIN, entityId, "", AssetStatus.DRAFT, 0, 1).entries().size());
        assertEquals(true, assets.searchAssets(ADMIN, entityId, "", null, 0, 1).hasNext());
        assertEquals(1, assets.searchAssets(ADMIN, entityId, assetReference, null, 0, 10).entries().size());

        assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 4, 1), "Fictional activation");
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                firstCostCenter, LocalDate.of(2028, 4, 2), "Same center", "same-center"));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                Long.MAX_VALUE, LocalDate.of(2028, 4, 2), "Unknown center", "unknown-center"));
        String transferKey = "asset-transfer-" + UUID.randomUUID();
        var transfer = assets.transferAsset(ADMIN, entityId, assetId, secondCostCenter,
                LocalDate.of(2028, 4, 2), "Fictional transfer", transferKey);
        assertEquals(transfer, assets.transferAsset(ADMIN, entityId, assetId, secondCostCenter,
                LocalDate.of(2028, 4, 2), "Fictional transfer", transferKey));

        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 2), new BigDecimal("100.00"), 11,
                DepreciationMethod.STRAIGHT_LINE, null, "Not month start", "revision-invalid-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), new BigDecimal("1001.00"), 11,
                DepreciationMethod.STRAIGHT_LINE, null, "Residual too high", "revision-high-residual"));
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), new BigDecimal("100.00"), 601,
                DepreciationMethod.STRAIGHT_LINE, null, "Life too long", "revision-long-life"));
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), new BigDecimal("100.00"), 11,
                DepreciationMethod.STRAIGHT_LINE, BigDecimal.ONE, "Invalid method rate", "revision-rate"));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                firstCostCenter, LocalDate.of(2030, 1, 1), "Future transfer", "future-transfer"));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                firstCostCenter, null, "Null transfer date", "null-transfer-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.transferAsset(ADMIN, entityId, assetId,
                firstCostCenter, LocalDate.of(2028, 3, 1), "Before service", "transfer-before-service"));

        String aprilKey = "asset-april-" + UUID.randomUUID();
        var april = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), LocalDate.of(2028, 4, 30), aprilKey);
        assertEquals(new BigDecimal("75.00"), april.depreciationAmount());
        assertThrows(IllegalStateException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 4, 1), LocalDate.of(2028, 4, 30), "Preview not accepted", "close-april-pending"));
        assertThrows(IllegalStateException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 4, 1), new BigDecimal("100.00"), 11,
                DepreciationMethod.STRAIGHT_LINE, null, "Prior preview", "revision-prior-month"));
        var approvedApril = assets.approveDepreciationPreview(ADMIN, entityId, april.id());
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW, approvedApril.status());
        assertEquals(approvedApril, assets.approveDepreciationPreview(ADMIN, entityId, april.id()));

        String revisionKey = "prospective-" + UUID.randomUUID();
        var revision = assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 5, 1),
                new BigDecimal("80.00"), 11, DepreciationMethod.STRAIGHT_LINE, null,
                "Fictional prospective change", revisionKey);
        assertEquals(revision, assets.reviseEstimates(ADMIN, entityId, assetId, LocalDate.of(2028, 5, 1),
                new BigDecimal("80.00"), 11, DepreciationMethod.STRAIGHT_LINE, null,
                "Fictional prospective change", revisionKey));
        assertThrows(IllegalArgumentException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 1), new BigDecimal("80.00"), 10,
                DepreciationMethod.STRAIGHT_LINE, null, "Changed under same key", revisionKey));
        assertThrows(IllegalStateException.class, () -> assets.reviseEstimates(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 1), new BigDecimal("80.00"), 10,
                DepreciationMethod.STRAIGHT_LINE, null, "Duplicate effective date", "revision-duplicate-date"));

        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 1), new BigDecimal("2000.00"), reference("IMP"),
                "Above carrying value", "impair-too-high"));
        String impairmentReference = reference("IMP");
        String impairmentKey = "prospective-impairment-" + UUID.randomUUID();
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 5, 1),
                new BigDecimal("20.00"), impairmentReference, "Fictional impairment", impairmentKey);
        assertEquals(impairment, assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 5, 1),
                new BigDecimal("20.00"), impairmentReference, "Fictional impairment", impairmentKey));
        var approvedImpairment = assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW, approvedImpairment.status());
        assertEquals(approvedImpairment, assets.approveImpairmentPreview(ADMIN, entityId, impairment.id()));
        var may = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 1), LocalDate.of(2028, 5, 31), "asset-may-" + UUID.randomUUID());
        assertEquals(new BigDecimal("20.00"), may.impairmentAmount());
        assertEquals(1, assets.estimateRevisions(ADMIN, entityId, assetId).size());
        assets.approveDepreciationPreview(ADMIN, entityId, may.id());

        assertThrows(IllegalStateException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 1), BigDecimal.ONE, reference("IMP"),
                "Too late for month", "late-impairment"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 2), BigDecimal.ONE, reference("IMP"),
                "Not first of month", "impair-invalid-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordImpairment(ADMIN, entityId, assetId,
                null, BigDecimal.ONE, reference("IMP"), "Null effective date", "impair-null-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2030, 1, 1), "REPAIR", "Future work", "AP-FUTURE", "future-maintenance"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), "REPAIR", "Bad source ref", "lower-case", "bad-maintenance"));
        String maintenanceKey = "maintenance-replay-" + UUID.randomUUID();
        var maintenance = assets.recordMaintenance(ADMIN, entityId, assetId, LocalDate.of(2028, 5, 20),
                "INSPECTION", "Fictional scheduled inspection", "AP-MAINT-01", maintenanceKey);
        assertEquals(maintenance, assets.recordMaintenance(ADMIN, entityId, assetId, LocalDate.of(2028, 5, 20),
                "INSPECTION", "Fictional scheduled inspection", "AP-MAINT-01", maintenanceKey));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), "INSPECTION", "Changed payload", "AP-MAINT-01", maintenanceKey));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                null, "INSPECTION", "Missing service date", "AP-MAINT-02", "null-maintenance-date"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), " ", "Blank category", "AP-MAINT-03", "blank-maintenance-category"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), "INSPECTION", " ", "AP-MAINT-04", "blank-maintenance-description"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), "INSPECTION", "x".repeat(241), "AP-MAINT-04",
                "long-maintenance-description"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), "INSPECTION", "Bad source ref", "lower-case",
                "invalid-maintenance-source"));
        assertThrows(IllegalArgumentException.class, () -> assets.recordMaintenance(ADMIN, entityId, assetId,
                LocalDate.of(2028, 5, 20), "INSPECTION", "Missing key", "AP-MAINT-05", null));
        assertEquals(1, assets.transfers(ADMIN, entityId, assetId).size());
        assertEquals(1, assets.maintenanceRecords(ADMIN, entityId, assetId).size());
        assertEquals(null, assets.disposalPreview(ADMIN, entityId, assetId));
        assertThrows(IllegalStateException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2028, 6, 1), LocalDate.of(2028, 6, 30), "Missing preview", "close-missing"));
        assertThrows(IllegalArgumentException.class, () -> assets.closeAssetPeriod(ADMIN, entityId,
                LocalDate.of(2029, 2, 1), LocalDate.of(2029, 2, 28), "Future close", "close-future"));
        assertThrows(IllegalStateException.class, () -> assets.recordMaintenance(ADMIN, entityId,
                secondAssetId, LocalDate.of(2028, 4, 5), "REPAIR", "Draft asset", "AP-DRAFT",
                "maintenance-draft"));
        assertEquals(BigDecimal.ZERO.setScale(2), assets.registerSummary(ADMIN, otherEntity).acquisitionCost());
        assertThrows(IllegalArgumentException.class, () -> assets.asset(ADMIN, otherEntity, assetId));
        assertEquals(AssetStatus.DRAFT, assets.asset(ADMIN, entityId, secondAssetId).status());
    }

    @Test
    void assetRegisterRendersForAdminAndHidesFinancialDataFromViewer() throws Exception {
        long entityId = newEntity();
        String adminPage = mvc.perform(get("/assets").sessionAttr("persona", "admin").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("assets/index"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(adminPage.contains("Current register by cost center"));
        String viewerPage = mvc.perform(get("/assets").sessionAttr("persona", "viewer").sessionAttr("entityId", entityId))
                .andExpect(status().isOk())
                .andExpect(view().name("assets/index"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(viewerPage.contains("Current register by cost center"));
    }

    @Test
    void costCenterReportFollowsCurrentAssignmentAndExcludesDisposedAndOtherEntityAssets() {
        long entityId = newEntity();
        long otherEntity = newEntity();
        long skuId = sku(entityId, TrackingPolicy.BULK);
        long firstCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional First Center");
        long secondCostCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional Second Center");
        long transferredAsset = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 2, 1), new BigDecimal("2000.00"),
                new BigDecimal("200.00"), 12, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("24.0000"), firstCostCenter, "report-acquire-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, transferredAsset, LocalDate.of(2028, 2, 1), "Fictional activation");
        var february = assets.previewDepreciation(ADMIN, entityId, transferredAsset,
                LocalDate.of(2028, 2, 1), LocalDate.of(2028, 2, 29), "report-dep-feb-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, february.id());
        assets.transferAsset(ADMIN, entityId, transferredAsset, secondCostCenter, LocalDate.of(2028, 3, 1),
                "Fictional report transfer", "report-transfer-" + UUID.randomUUID());
        var impairment = assets.recordImpairment(ADMIN, entityId, transferredAsset, LocalDate.of(2028, 3, 1),
                new BigDecimal("100.00"), reference("IMP"), "Fictional report impairment",
                "report-impair-" + UUID.randomUUID());
        assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());

        long retainedAsset = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), LocalDate.of(2028, 2, 1), new BigDecimal("500.00"), BigDecimal.ZERO,
                12, DepreciationMethod.STRAIGHT_LINE, null, firstCostCenter,
                "report-retained-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, retainedAsset, LocalDate.of(2028, 2, 1), "Fictional activation");
        assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null, reference("AP"),
                LocalDate.of(2028, 2, 1), new BigDecimal("100.00"), BigDecimal.ZERO,
                12, DepreciationMethod.STRAIGHT_LINE, null, null, "report-unassigned-" + UUID.randomUUID());

        long otherSku = sku(otherEntity, TrackingPolicy.BULK);
        long otherCostCenter = accounting.createCostCenter(ADMIN, otherEntity, reference("CC"), "Fictional Other Center");
        assets.registerAcquisition(ADMIN, otherEntity, reference("AST"), otherSku, null, reference("AP"),
                LocalDate.of(2028, 2, 1), new BigDecimal("9000.00"), BigDecimal.ZERO,
                12, DepreciationMethod.STRAIGHT_LINE, null, otherCostCenter,
                "report-other-entity-" + UUID.randomUUID());

        var report = assets.costCenterReport(ADMIN, entityId);
        assertEquals(3, report.size());
        var unassigned = report.get(0);
        assertNull(unassigned.costCenterId());
        assertEquals(1, unassigned.registeredAssets());
        assertEquals(1, unassigned.draftAssets());
        assertEquals(0, unassigned.inServiceAssets());
        assertEquals(new BigDecimal("100.00"), unassigned.acquisitionCost());
        assertEquals(new BigDecimal("100.00"), unassigned.estimatedCarryingValue());

        var firstCenter = report.get(1);
        assertEquals(firstCostCenter, firstCenter.costCenterId());
        assertEquals(1, firstCenter.registeredAssets());
        assertEquals(1, firstCenter.inServiceAssets());
        assertEquals(new BigDecimal("500.00"), firstCenter.estimatedCarryingValue());

        var secondCenter = report.get(2);
        assertEquals(secondCostCenter, secondCenter.costCenterId());
        assertEquals(1, secondCenter.registeredAssets());
        assertEquals(1, secondCenter.inServiceAssets());
        assertEquals(new BigDecimal("2000.00"), secondCenter.acquisitionCost());
        assertEquals(new BigDecimal("40.00"), secondCenter.accumulatedDepreciation());
        assertEquals(new BigDecimal("100.00"), secondCenter.approvedImpairments());
        assertEquals(new BigDecimal("1860.00"), secondCenter.estimatedCarryingValue());
        assertEquals("EUR", secondCenter.currency());
        assertEquals(AssetLedgerStatus.PREVIEW_ONLY, secondCenter.ledgerStatus());
        assertThrows(SecurityException.class, () -> assets.costCenterReport(VIEWER, entityId));
        assertEquals(Long.valueOf(otherCostCenter), assets.costCenterReport(ADMIN, otherEntity).getFirst().costCenterId());

        var march = assets.previewDepreciation(ADMIN, entityId, transferredAsset,
                LocalDate.of(2028, 3, 1), LocalDate.of(2028, 3, 31), "report-dep-mar-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, march.id());
        assets.disposeAsset(ADMIN, entityId, transferredAsset, LocalDate.of(2028, 3, 31),
                new BigDecimal("1000.00"), reference("DSP"), "Fictional disposal", "report-disposal-" + UUID.randomUUID());
        var afterDisposal = assets.costCenterReport(ADMIN, entityId);
        assertEquals(2, afterDisposal.size());
        assertTrue(afterDisposal.stream().noneMatch(row -> row.costCenterId() != null
                && row.costCenterId() == secondCostCenter));
    }

    private int approvalEventCount(long entityId, long assetId, String recordType, long recordId, String eventType) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM assets_history
                WHERE entity_id = ? AND asset_id = ? AND record_type = ? AND record_id = ? AND event_type = ?
                """, Integer.class, entityId, assetId, recordType, recordId, eventType);
    }

    private long inServiceAsset(long entityId, LocalDate inServiceOn, BigDecimal costAmount,
                                BigDecimal residualValue, int usefulLifeMonths) {
        long skuId = sku(entityId, TrackingPolicy.BULK);
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), skuId, null,
                reference("AP"), inServiceOn, costAmount, residualValue, usefulLifeMonths,
                DepreciationMethod.STRAIGHT_LINE, null, null, "timeline-asset-" + UUID.randomUUID());
        assets.activateAsset(ADMIN, entityId, assetId, inServiceOn, "Fictional timeline activation");
        return assetId;
    }

    private long newEntity() {
        String code = "AST-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional Asset test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private long sku(long entityId, TrackingPolicy trackingPolicy) {
        return sku(entityId, trackingPolicy, true);
    }

    private long sku(long entityId, TrackingPolicy trackingPolicy, boolean activate) {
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
                category, "EA", trackingPolicy, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "", Map.of());
        if (activate) {
            catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        }
        return skuId;
    }

    private static String reference(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

}