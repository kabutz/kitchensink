// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerPostingRequest;
import org.kitchensink.erp.assets.api.AssetLedgerReconciliation;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetPostingSource;
import org.kitchensink.erp.assets.api.AssetPostingSourceType;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies durable capitalization evidence, journal validation and reversal lifecycle. */
@SpringBootTest(classes = AssetsTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:assets_ledger_posting_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/assets/db/migration",
        "spring.aop.proxy-target-class=false"
})
class AssetsLedgerPostingEvidenceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final BigDecimal ASSET_COST = new BigDecimal("1200.00");
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final LocalDate JOURNAL_DATE = LocalDate.of(2028, 1, 31);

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

    @Test
    void recordsAndReplaysCapitalizationEvidenceAndDerivesLedgerStatus() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, false);
        String sourceReference = sourceReference(assetId);
        long journalId = postCapitalization(entityId, chart, sourceReference, ASSET_COST);
        AssetLedgerPostingRequest request = request(sourceReference, nextId(), journalId);

        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, entityId, assetId, request);

        assertEquals(AssetLedgerPostingEventType.CAPITALIZATION, evidence.eventType());
        assertEquals(CAPITALIZATION_SOURCE_TYPE, evidence.eventSourceType());
        assertEquals(sourceReference, evidence.eventSourceReference());
        assertEquals(request.workflowPostingId(), evidence.workflowPostingId());
        assertEquals(journalId, evidence.journalId());
        assertEquals(CAPITALIZATION_SOURCE_TYPE, evidence.accountingSourceType());
        assertEquals(sourceReference, evidence.accountingSourceReference());
        assertEquals(ASSET_COST, evidence.eventAmount());
        assertEquals("EUR", evidence.currency());
        assertEquals(JOURNAL_DATE, evidence.effectiveOn());
        assertEquals("admin", evidence.recordedBy());
        assertEquals(Instant.parse("2029-01-31T12:00:00Z"), evidence.recordedAt());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(AssetLedgerStatus.PREVIEW_ONLY, assets.registerSummary(ADMIN, entityId).ledgerStatus());
        assertEquals(AssetLedgerStatus.PREVIEW_ONLY,
                assets.costCenterReport(ADMIN, entityId).getFirst().ledgerStatus());
        assertEquals(evidence, assets.recordLedgerPosting(ADMIN, entityId, assetId, request));
        assertEquals(List.of(evidence), assets.ledgerPostings(ADMIN, entityId, assetId));
        assertEquals(evidence, assets.ledgerPosting(ADMIN, entityId, assetId,
                AssetLedgerPostingEventType.CAPITALIZATION, CAPITALIZATION_SOURCE_TYPE, sourceReference)
                .orElseThrow());
        assertEquals(1, evidenceHistoryCount(entityId, assetId));
        assertThrows(SecurityException.class, () -> assets.ledgerPostings(VIEWER, entityId, assetId));

        long otherEntity = newEntity();
        assertThrows(IllegalArgumentException.class, () -> assets.ledgerPosting(ADMIN, otherEntity, assetId,
                AssetLedgerPostingEventType.CAPITALIZATION, CAPITALIZATION_SOURCE_TYPE, sourceReference));
        assertFalse(assets.ledgerPosting(ADMIN, entityId, assetId,
                AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL, CAPITALIZATION_REVERSAL_SOURCE_TYPE,
                "POSTING:" + nextId()).isPresent());
    }

    @Test
    void recordsAndReplaysApprovedDepreciationEvidence() {
        ApprovedEvent event = approvedEvent(AssetLedgerPostingEventType.DEPRECIATION);
        long journalId = postCharge(event, chargeLines(event));
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                event.sourceReference(), nextId(), journalId);

        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), request);

        assertEquals(AssetLedgerPostingEventType.DEPRECIATION, evidence.eventType());
        assertEquals(event.sourceType(), evidence.eventSourceType());
        assertEquals(event.sourceReference(), evidence.eventSourceReference());
        assertEquals(event.amount(), evidence.eventAmount());
        assertEquals(event.effectiveOn(), evidence.effectiveOn());
        assertEquals(event.sourceType(), evidence.accountingSourceType());
        assertEquals(event.sourceReference(), evidence.accountingSourceReference());
        assertEquals(evidence, assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), request));
        assertEquals(evidence, assets.ledgerPosting(ADMIN, event.entityId(), event.assetId(), event.eventType(),
                event.sourceType(), event.sourceReference()).orElseThrow());
        assertEquals(2, assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).size());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, event.entityId(), event.assetId()).ledgerStatus());
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.depreciationPreviews(ADMIN, event.entityId(), event.assetId()).getFirst().status());
        assertEquals(2, evidenceHistoryCount(event.entityId(), event.assetId()));
        assertThrows(IllegalArgumentException.class, () -> assets.recordLedgerPosting(ADMIN, newEntity(),
                event.assetId(), request));
        AssetLedgerPostingRequest changedRetry = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                event.sourceReference(), request.workflowPostingId() + 1, request.journalId());
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), changedRetry));
        assertEquals(2, assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).size());
        assertEquals(2, evidenceHistoryCount(event.entityId(), event.assetId()));
    }

    @Test
    void recordsAndReplaysApprovedImpairmentEvidence() {
        ApprovedEvent event = approvedEvent(AssetLedgerPostingEventType.IMPAIRMENT);
        long journalId = postCharge(event, chargeLines(event));
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                event.sourceReference(), nextId(), journalId);

        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), request);

        assertEquals(AssetLedgerPostingEventType.IMPAIRMENT, evidence.eventType());
        assertEquals(event.sourceType(), evidence.eventSourceType());
        assertEquals(event.sourceReference(), evidence.eventSourceReference());
        assertEquals(event.amount(), evidence.eventAmount());
        assertEquals(event.effectiveOn(), evidence.effectiveOn());
        assertEquals(event.sourceType(), evidence.accountingSourceType());
        assertEquals(event.sourceReference(), evidence.accountingSourceReference());
        assertEquals(evidence, assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), request));
        assertEquals(evidence, assets.ledgerPosting(ADMIN, event.entityId(), event.assetId(), event.eventType(),
                event.sourceType(), event.sourceReference()).orElseThrow());
        assertEquals(2, assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).size());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, event.entityId(), event.assetId()).ledgerStatus());
        assertEquals(DepreciationPreviewStatus.APPROVED_PREVIEW,
                assets.impairmentPreviews(ADMIN, event.entityId(), event.assetId()).getFirst().status());
        assertEquals(2, evidenceHistoryCount(event.entityId(), event.assetId()));
        assertThrows(IllegalArgumentException.class, () -> assets.recordLedgerPosting(ADMIN, newEntity(),
                event.assetId(), request));
        AssetLedgerPostingRequest changedRetry = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                event.sourceReference(), request.workflowPostingId() + 1, request.journalId());
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), changedRetry));
        assertEquals(2, assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).size());
        assertEquals(2, evidenceHistoryCount(event.entityId(), event.assetId()));
    }

    @Test
    void rejectsDepreciationAndImpairmentJournalsWithWrongAmountDateOrMappedRoles() {
        for (AssetLedgerPostingEventType eventType : List.of(
                AssetLedgerPostingEventType.DEPRECIATION, AssetLedgerPostingEventType.IMPAIRMENT)) {
            assertRejectedApprovedCharge(eventType, ChargeMismatch.AMOUNT);
            assertRejectedApprovedCharge(eventType, ChargeMismatch.DATE);
            assertRejectedApprovedCharge(eventType, ChargeMismatch.ROLES);
        }
    }

    @Test
    void requiresActiveCapitalizationEvidenceForDependentChargeEvents() {
        for (AssetLedgerPostingEventType eventType : List.of(
                AssetLedgerPostingEventType.DEPRECIATION, AssetLedgerPostingEventType.IMPAIRMENT)) {
            ApprovedEvent event = approvedEvent(eventType, false);
            long journalId = postCharge(event, chargeLines(event));
            AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                    event.sourceReference(), nextId(), journalId);

            assertThrows(IllegalStateException.class,
                    () -> assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), request));

            assertTrue(assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).isEmpty());
            assertEquals(AssetLedgerStatus.NOT_POSTED,
                    assets.asset(ADMIN, event.entityId(), event.assetId()).ledgerStatus());
            assertEquals(0, evidenceHistoryCount(event.entityId(), event.assetId()));
        }
    }

    @Test
    void exactConcurrentDepreciationRequestsSerializeOnTheAssetRow() throws Exception {
        ApprovedEvent event = approvedEvent(AssetLedgerPostingEventType.DEPRECIATION);
        long journalId = postCharge(event, chargeLines(event));
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                event.sourceReference(), nextId(), journalId);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfterStart(event.entityId(), event.assetId(), request, ready, start));
            var second = executor.submit(() -> recordAfterStart(event.entityId(), event.assetId(), request, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            AssetLedgerPosting firstResult = first.get(10, TimeUnit.SECONDS);
            AssetLedgerPosting secondResult = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
        }

        assertEquals(2, assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).size());
        assertEquals(2, evidenceHistoryCount(event.entityId(), event.assetId()));
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, event.entityId(), event.assetId()).ledgerStatus());
    }

    @Test
    void rejectsUnsupportedAndMismatchedJournalsWithoutEvidenceOrSuccessHistory() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, false);
        String sourceReference = sourceReference(assetId);
        long draftJournalId = accounting.createDraft(ADMIN, entityId, reference("DRAFT"),
                CAPITALIZATION_SOURCE_TYPE, sourceReference, JOURNAL_DATE, "Fictional capitalization draft",
                capitalizationLines(chart, ASSET_COST));
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(sourceReference, nextId(), draftJournalId)));

        String wrongSourceReference = sourceReference(assetId);
        String requestedSourceReference = sourceReference(assetId);
        long mismatchedSourceJournal = postCapitalization(entityId, chart, wrongSourceReference, ASSET_COST);
        assertThrows(IllegalArgumentException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(requestedSourceReference, nextId(), mismatchedSourceJournal)));

        String wrongAmountSource = sourceReference(assetId);
        long wrongAmountJournal = postCapitalization(entityId, chart, wrongAmountSource,
                new BigDecimal("1199.99"));
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(wrongAmountSource, nextId(), wrongAmountJournal)));

        String wrongRolesSource = sourceReference(assetId);
        long wrongRolesJournal = accounting.postBalanced(ADMIN, entityId, reference("JRN"),
                CAPITALIZATION_SOURCE_TYPE, wrongRolesSource, JOURNAL_DATE, "Fictional wrong-role journal",
                List.of(new JournalLineRequest(chart.expenseId(), ASSET_COST, ZERO, null, "Wrong debit role"),
                        new JournalLineRequest(chart.fixedAssetCostId(), ZERO, ASSET_COST, null,
                                "Wrong credit role")));
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(wrongRolesSource, nextId(), wrongRolesJournal)));

        AssetLedgerPostingRequest unsupported = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, "FA-DISPOSAL",
                "ASSET:" + assetId + ":DISPOSAL:" + nextId(), nextId(), nextId());
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, unsupported));
        assertThrows(IllegalArgumentException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request("AP:123:LINE:1:ASSET:" + (assetId + 1), nextId(), wrongAmountJournal)));

        assertTrue(assets.ledgerPostings(ADMIN, entityId, assetId).isEmpty());
        assertEquals(0, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void exactConcurrentCapitalizationRequestsSerializeOnTheAssetRow() throws Exception {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, false);
        String sourceReference = sourceReference(assetId);
        long journalId = postCapitalization(entityId, chart, sourceReference, ASSET_COST);
        AssetLedgerPostingRequest request = request(sourceReference, nextId(), journalId);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> recordAfterStart(entityId, assetId, request, ready, start));
            var second = executor.submit(() -> recordAfterStart(entityId, assetId, request, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            AssetLedgerPosting firstResult = first.get(10, TimeUnit.SECONDS);
            AssetLedgerPosting secondResult = second.get(10, TimeUnit.SECONDS);
            assertEquals(firstResult, secondResult);
        }

        assertEquals(1, assets.ledgerPostings(ADMIN, entityId, assetId).size());
        assertEquals(1, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void capitalizationReversalIsLinkedIdempotentAndDerivesHistoryStatus() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, false);
        String firstSource = sourceReference(assetId);
        long firstJournalId = postCapitalization(entityId, chart, firstSource, ASSET_COST);
        AssetLedgerPosting firstEvidence = assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(firstSource, nextId(), firstJournalId));
        String reversalReference = reference("REV");
        String reason = "Fictional capitalization correction";
        LocalDate reversalDate = LocalDate.of(2028, 2, 1);
        long reversalJournalId = accounting.reverseJournal(ADMIN, entityId, firstJournalId, reversalReference,
                reversalDate, reason);

        AssetLedgerPosting reversal = assets.recordCapitalizationReversal(ADMIN, entityId, assetId,
                firstEvidence.id(), reversalJournalId, reversalReference, reversalDate, reason);

        assertEquals(AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL, reversal.eventType());
        assertEquals(CAPITALIZATION_REVERSAL_SOURCE_TYPE, reversal.eventSourceType());
        assertEquals("POSTING:" + firstEvidence.workflowPostingId(), reversal.eventSourceReference());
        assertEquals(firstEvidence.workflowPostingId(), reversal.workflowPostingId());
        assertEquals(reversalJournalId, reversal.journalId());
        assertEquals("REVERSAL", reversal.accountingSourceType());
        assertEquals("JOURNAL-" + firstJournalId, reversal.accountingSourceReference());
        assertEquals(firstEvidence.id(), reversal.reversesEvidenceId());
        assertEquals(firstJournalId, reversal.reversedJournalId());
        assertEquals(reversalReference, reversal.reversalReference());
        assertEquals(reason, reversal.reversalReason());
        assertEquals(reversalDate, reversal.effectiveOn());
        assertEquals(ASSET_COST, reversal.eventAmount());
        assertEquals(AssetLedgerStatus.REVERSED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(reversal, assets.recordCapitalizationReversal(ADMIN, entityId, assetId,
                firstEvidence.id(), reversalJournalId, reversalReference, reversalDate, reason));
        AssetLedgerReconciliation beforeReversal = assets.ledgerReconciliation(ADMIN, entityId, JOURNAL_DATE);
        assertEquals(ASSET_COST, beforeReversal.registerGrossCost());
        assertEquals(ASSET_COST, beforeReversal.ledgerGrossCost());
        AssetLedgerReconciliation afterReversal = assets.ledgerReconciliation(ADMIN, entityId, reversalDate);
        assertEquals(ZERO, afterReversal.registerGrossCost());
        assertEquals(ZERO, afterReversal.ledgerGrossCost());
        long otherAssetId = asset(entityId, false);
        assertThrows(IllegalArgumentException.class, () -> assets.ledgerPosting(ADMIN, entityId, otherAssetId,
                AssetLedgerPostingEventType.CAPITALIZATION_REVERSAL, CAPITALIZATION_REVERSAL_SOURCE_TYPE,
                reversal.eventSourceReference()));
        assertThrows(IllegalArgumentException.class, () -> assets.recordCapitalizationReversal(ADMIN, entityId,
                assetId, firstEvidence.id(), reversalJournalId, reversalReference, reversalDate, "Changed reason"));

        String laterSource = sourceReference(assetId);
        long laterJournalId = postCapitalization(entityId, chart, laterSource, ASSET_COST);
        AssetLedgerPosting laterEvidence = assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(laterSource, nextId(), laterJournalId));
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(firstEvidence, assets.ledgerPosting(ADMIN, entityId, assetId,
                AssetLedgerPostingEventType.CAPITALIZATION, CAPITALIZATION_SOURCE_TYPE, firstSource).orElseThrow());
        assertEquals(List.of(firstEvidence, laterEvidence, reversal), assets.ledgerPostings(ADMIN, entityId, assetId));
        assertEquals(3, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void reconcilesPostedAssetEventsAtInclusiveCutoffAndReportsManualLedgerDifference() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);

        var impairmentPreview = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                new BigDecimal("25.00"), reference("IMP"), "Fictional fixed-asset impairment",
                "reconcile-impairment-" + UUID.randomUUID());
        impairmentPreview = assets.approveImpairmentPreview(ADMIN, entityId, impairmentPreview.id());
        AssetLedgerPosting impairment = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.IMPAIRMENT, impairmentPreview.id());

        var depreciationPreview = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "reconcile-depreciation-" + UUID.randomUUID());
        depreciationPreview = assets.approveDepreciationPreview(ADMIN, entityId, depreciationPreview.id());
        AssetLedgerPosting depreciation = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, depreciationPreview.id());

        var unpostedPreview = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                LocalDate.of(2028, 2, 29), "reconcile-unposted-depreciation-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, unpostedPreview.id());

        int historyBeforeReads = evidenceHistoryCount(entityId, assetId);
        int journalCountBeforeReads = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, entityId);
        AssetLedgerReconciliation beforePostingDate = assets.ledgerReconciliation(ADMIN, entityId,
                JOURNAL_DATE.minusDays(1));
        assertEquals(ZERO, beforePostingDate.registerGrossCost());
        assertEquals(ZERO, beforePostingDate.ledgerGrossCost());

        AssetLedgerReconciliation atPostingDate = assets.ledgerReconciliation(ADMIN, entityId, JOURNAL_DATE);
        BigDecimal depreciationAmount = depreciation.eventAmount();
        BigDecimal impairmentAmount = impairment.eventAmount();
        BigDecimal netCarryingValue = ASSET_COST.subtract(depreciationAmount).subtract(impairmentAmount);
        assertEquals(ASSET_COST, atPostingDate.registerGrossCost());
        assertEquals(ASSET_COST, atPostingDate.ledgerGrossCost());
        assertEquals(ZERO, atPostingDate.grossCostVariance());
        assertEquals(depreciationAmount, atPostingDate.registerAccumulatedDepreciation());
        assertEquals(depreciationAmount, atPostingDate.ledgerAccumulatedDepreciation());
        assertEquals(impairmentAmount, atPostingDate.registerAccumulatedImpairment());
        assertEquals(impairmentAmount, atPostingDate.ledgerAccumulatedImpairment());
        assertEquals(netCarryingValue, atPostingDate.registerNetCarryingValue());
        assertEquals(netCarryingValue, atPostingDate.ledgerNetCarryingValue());
        assertEquals(ZERO, atPostingDate.netCarryingValueVariance());

        assertEquals(journalCountBeforeReads, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, entityId));
        long manualJournalId = accounting.postBalanced(ADMIN, entityId, reference("JRN"), "MANUAL-ADJUSTMENT",
                reference("MANUAL"), LocalDate.of(2028, 2, 1), "Fictional unexplained asset-account debit",
                List.of(new JournalLineRequest(chart.fixedAssetCostId(), new BigDecimal("10.00"), ZERO,
                                null, "Unexplained asset debit"),
                        new JournalLineRequest(chart.expenseId(), ZERO, new BigDecimal("10.00"),
                                null, "Manual adjustment credit")));
        assertTrue(manualJournalId > 0);
        int journalCountAfterManual = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, entityId);

        AssetLedgerReconciliation afterManualDebit = assets.ledgerReconciliation(ADMIN, entityId,
                LocalDate.of(2028, 2, 29));
        assertEquals(ASSET_COST, afterManualDebit.registerGrossCost());
        assertEquals(new BigDecimal("1210.00"), afterManualDebit.ledgerGrossCost());
        assertEquals(new BigDecimal("10.00"), afterManualDebit.grossCostVariance());
        assertEquals(depreciationAmount, afterManualDebit.registerAccumulatedDepreciation());
        assertEquals(new BigDecimal("10.00"), afterManualDebit.netCarryingValueVariance());
        assertEquals(historyBeforeReads, evidenceHistoryCount(entityId, assetId));
        assertEquals(journalCountAfterManual, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, entityId));
        assertThrows(SecurityException.class,
                () -> assets.ledgerReconciliation(VIEWER, entityId, JOURNAL_DATE));

        long otherEntity = newEntity();
        chart(otherEntity);
        AssetLedgerReconciliation isolated = assets.ledgerReconciliation(ADMIN, otherEntity, JOURNAL_DATE);
        assertEquals(ZERO, isolated.registerGrossCost());
        assertEquals(ZERO, isolated.ledgerGrossCost());
    }

    @Test
    void rejectsConfirmedDisposalForCutoffsThatIncludeUnsupportedEvent() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        var preview = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "unsupported-disposal-depreciation-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, preview.id());
        var review = assets.reviewDisposal(ADMIN, entityId, assetId, JOURNAL_DATE, ZERO);
        assets.confirmDisposal(ADMIN, entityId, assetId, JOURNAL_DATE, ZERO, reference("DSP"),
                "Fictional confirmed disposal", "unsupported-disposal-" + UUID.randomUUID(), review.revision());

        AssetLedgerReconciliation beforeDisposal = assets.ledgerReconciliation(ADMIN, entityId,
                JOURNAL_DATE.minusDays(1));
        assertEquals(ZERO, beforeDisposal.registerGrossCost());
        assertThrows(IllegalStateException.class,
                () -> assets.ledgerReconciliation(ADMIN, entityId, JOURNAL_DATE));
    }

    @Test
    void callerTransactionRollsBackEvidenceAndHistoryTogether() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, false);
        String sourceReference = sourceReference(assetId);
        long workflowPostingId = nextId();
        AtomicLong journalId = new AtomicLong();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            long postedJournalId = accounting.postBalanced(ADMIN, entityId, reference("JRN"),
                    CAPITALIZATION_SOURCE_TYPE, sourceReference, JOURNAL_DATE,
                    "Fictional coordinated capitalization", capitalizationLines(chart, ASSET_COST));
            journalId.set(postedJournalId);
            assets.recordLedgerPosting(ADMIN, entityId, assetId,
                    request(sourceReference, workflowPostingId, postedJournalId));
            throw new IllegalStateException("rollback the coordinator transaction");
        }));

        assertTrue(assets.ledgerPostings(ADMIN, entityId, assetId).isEmpty());
        assertEquals(0, evidenceHistoryCount(entityId, assetId));
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertThrows(IllegalArgumentException.class,
                () -> accounting.journal(ADMIN, entityId, journalId.get()));
    }

    @Test
    void capitalizationReversalFailsClosedForDependentPreviewsAndConfirmedDisposal() {
        long entityId = newEntity();
        Chart chart = chart(entityId);

        long depreciationAssetId = asset(entityId, true);
        AssetLedgerPosting depreciationEvidence = capitalizationEvidence(entityId, chart, depreciationAssetId);
        assets.previewDepreciation(ADMIN, entityId, depreciationAssetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "pending-depreciation-" + UUID.randomUUID());
        assertBlockedReversal(entityId, depreciationAssetId, depreciationEvidence);

        long impairmentAssetId = asset(entityId, true);
        AssetLedgerPosting impairmentEvidence = capitalizationEvidence(entityId, chart, impairmentAssetId);
        var impairment = assets.recordImpairment(ADMIN, entityId, impairmentAssetId, LocalDate.of(2028, 1, 1),
                new BigDecimal("10.00"), reference("IMP"), "Fictional impairment", "pending-impairment-"
                        + UUID.randomUUID());
        assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
        assertBlockedReversal(entityId, impairmentAssetId, impairmentEvidence);

        long disposalAssetId = asset(entityId, true);
        AssetLedgerPosting disposalEvidence = capitalizationEvidence(entityId, chart, disposalAssetId);
        var depreciation = assets.previewDepreciation(ADMIN, entityId, disposalAssetId,
                LocalDate.of(2028, 1, 1), JOURNAL_DATE, "disposal-depreciation-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
        var disposalReview = assets.reviewDisposal(ADMIN, entityId, disposalAssetId, JOURNAL_DATE, ZERO);
        assets.confirmDisposal(ADMIN, entityId, disposalAssetId, JOURNAL_DATE, ZERO, reference("DSP"),
                "Fictional confirmed disposal", "confirmed-disposal-" + UUID.randomUUID(),
                disposalReview.revision());
        assertBlockedReversal(entityId, disposalAssetId, disposalEvidence);
    }

    private AssetLedgerPosting recordAfterStart(long entityId, long assetId, AssetLedgerPostingRequest request,
                                                CountDownLatch ready, CountDownLatch start) throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent evidence requests did not start.");
        }
        return assets.recordLedgerPosting(ADMIN, entityId, assetId, request);
    }

    private AssetLedgerPosting capitalizationEvidence(long entityId, Chart chart, long assetId) {
        String sourceReference = sourceReference(assetId);
        long journalId = postCapitalization(entityId, chart, sourceReference, ASSET_COST);
        return assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request(sourceReference, nextId(), journalId));
    }

    private ApprovedEvent approvedEvent(AssetLedgerPostingEventType eventType) {
        return approvedEvent(eventType, true);
    }

    private ApprovedEvent approvedEvent(AssetLedgerPostingEventType eventType, boolean recordCapitalization) {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        if (recordCapitalization) {
            capitalizationEvidence(entityId, chart, assetId);
        }
        if (eventType == AssetLedgerPostingEventType.DEPRECIATION) {
            var preview = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                    JOURNAL_DATE, "ledger-depreciation-" + UUID.randomUUID());
            assets.approveDepreciationPreview(ADMIN, entityId, preview.id());
            return new ApprovedEvent(entityId, assetId, eventType, "FA-DEPRECIATION",
                    "ASSET:" + assetId + ":PERIOD:2028-01", preview.depreciationAmount(), preview.periodEndsOn(),
                    chart.depreciationExpenseId(), chart.accumulatedDepreciationId(), chart.expenseId());
        }
        var preview = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                new BigDecimal("60.00"), reference("IMP"), "Fictional approved impairment",
                "ledger-impairment-" + UUID.randomUUID());
        preview = assets.approveImpairmentPreview(ADMIN, entityId, preview.id());
        return new ApprovedEvent(entityId, assetId, eventType, "FA-IMPAIRMENT",
                "ASSET:" + assetId + ":IMPAIRMENT:" + preview.id(), preview.amount(), preview.effectiveOn(),
                chart.impairmentLossId(), chart.accumulatedImpairmentId(), chart.expenseId());
    }

    private void assertRejectedApprovedCharge(AssetLedgerPostingEventType eventType, ChargeMismatch mismatch) {
        ApprovedEvent event = approvedEvent(eventType);
        BigDecimal amount = mismatch == ChargeMismatch.AMOUNT
                ? event.amount().add(new BigDecimal("0.01")) : event.amount();
        long expenseAccountId = mismatch == ChargeMismatch.ROLES ? event.otherExpenseAccountId()
                : event.expenseAccountId();
        LocalDate journalDate = mismatch == ChargeMismatch.DATE ? event.effectiveOn().minusDays(1)
                : event.effectiveOn();
        long journalId = accounting.postBalanced(ADMIN, event.entityId(), reference("JRN"), event.sourceType(),
                event.sourceReference(), journalDate, "Fictional mismatched fixed-asset charge",
                List.of(new JournalLineRequest(expenseAccountId, amount, ZERO, null, "Charge debit"),
                        new JournalLineRequest(event.contraAccountId(), ZERO, amount, null, "Charge credit")));
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(event.eventType(), event.sourceType(),
                event.sourceReference(), nextId(), journalId);

        assertThrows(IllegalStateException.class,
                () -> assets.recordLedgerPosting(ADMIN, event.entityId(), event.assetId(), request));

        assertEquals(1, assets.ledgerPostings(ADMIN, event.entityId(), event.assetId()).size());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, event.entityId(), event.assetId()).ledgerStatus());
        assertEquals(1, evidenceHistoryCount(event.entityId(), event.assetId()));
    }

    private long postCharge(ApprovedEvent event, List<JournalLineRequest> lines) {
        return accounting.postBalanced(ADMIN, event.entityId(), reference("JRN"), event.sourceType(),
                event.sourceReference(), event.effectiveOn(), "Fictional approved fixed-asset charge", lines);
    }

    private List<JournalLineRequest> chargeLines(ApprovedEvent event) {
        return List.of(new JournalLineRequest(event.expenseAccountId(), event.amount(), ZERO, null,
                        "Approved fixed-asset charge"),
                new JournalLineRequest(event.contraAccountId(), ZERO, event.amount(), null,
                        "Accumulated fixed-asset amount"));
    }

    private AssetLedgerPosting postChargeEvidence(long entityId, long assetId, Chart chart,
                                                   AssetLedgerPostingEventType eventType, long previewId) {
        AssetPostingSourceType sourceType = switch (eventType) {
            case DEPRECIATION -> AssetPostingSourceType.DEPRECIATION;
            case IMPAIRMENT -> AssetPostingSourceType.IMPAIRMENT;
            default -> throw new IllegalArgumentException("Only approved charge events are supported here.");
        };
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId, sourceType, previewId);
        long expenseAccountId = eventType == AssetLedgerPostingEventType.DEPRECIATION
                ? chart.depreciationExpenseId() : chart.impairmentLossId();
        long contraAccountId = eventType == AssetLedgerPostingEventType.DEPRECIATION
                ? chart.accumulatedDepreciationId() : chart.accumulatedImpairmentId();
        long journalId = accounting.postBalanced(ADMIN, entityId, reference("JRN"), source.accountingSourceType(),
                source.accountingSourceReference(), source.effectiveOn(), "Fictional approved fixed-asset charge",
                List.of(new JournalLineRequest(expenseAccountId, source.amount(), ZERO, null, "Fixed-asset charge"),
                        new JournalLineRequest(contraAccountId, ZERO, source.amount(), null,
                                "Accumulated fixed-asset amount")));
        return assets.recordLedgerPosting(ADMIN, entityId, assetId,
                new AssetLedgerPostingRequest(eventType, source.accountingSourceType(),
                        source.accountingSourceReference(), nextId(), journalId));
    }

    private void assertBlockedReversal(long entityId, long assetId, AssetLedgerPosting evidence) {
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> assets.recordCapitalizationReversal(ADMIN, entityId, assetId, evidence.id(), Long.MAX_VALUE,
                        reference("REV"), LocalDate.of(2028, 2, 1), "Blocked by dependent asset event"));
        assertTrue(failure.getMessage().contains("depends on this capitalization"));
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(1, assets.ledgerPostings(ADMIN, entityId, assetId).size());
    }

    private AssetLedgerPostingRequest request(String sourceReference, long workflowPostingId, long journalId) {
        return new AssetLedgerPostingRequest(AssetLedgerPostingEventType.CAPITALIZATION,
                CAPITALIZATION_SOURCE_TYPE, sourceReference, workflowPostingId, journalId);
    }

    private long postCapitalization(long entityId, Chart chart, String sourceReference, BigDecimal amount) {
        return accounting.postBalanced(ADMIN, entityId, reference("JRN"), CAPITALIZATION_SOURCE_TYPE,
                sourceReference, JOURNAL_DATE, "Fictional fixed-asset capitalization",
                capitalizationLines(chart, amount));
    }

    private List<JournalLineRequest> capitalizationLines(Chart chart, BigDecimal amount) {
        return List.of(new JournalLineRequest(chart.fixedAssetCostId(), amount, ZERO, null, "Fixed-asset cost"),
                new JournalLineRequest(chart.expenseId(), ZERO, amount, null, "Expense reclassification"));
    }

    private Chart chart(long entityId) {
        String suffix = suffix();
        long fixedAssetCost = accounting.createAccount(ADMIN, entityId, "FAC-" + suffix,
                "Fictional fixed-asset cost", AccountType.ASSET, null);
        long expense = accounting.createAccount(ADMIN, entityId, "FAE-" + suffix,
                "Fictional fixed-asset expense", AccountType.EXPENSE, null);
        long depreciationExpense = accounting.createAccount(ADMIN, entityId, "FAD-" + suffix,
                "Fictional depreciation expense", AccountType.EXPENSE, null);
        long accumulatedDepreciation = accounting.createAccount(ADMIN, entityId, "FADC-" + suffix,
                "Fictional accumulated depreciation", AccountType.ASSET, null);
        long impairmentLoss = accounting.createAccount(ADMIN, entityId, "FAI-" + suffix,
                "Fictional impairment loss", AccountType.EXPENSE, null);
        long accumulatedImpairment = accounting.createAccount(ADMIN, entityId, "FAIC-" + suffix,
                "Fictional accumulated impairment", AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.FIXED_ASSET_COST, fixedAssetCost);
        accounting.mapAccount(ADMIN, entityId, AccountRole.EXPENSE, expense);
        accounting.mapAccount(ADMIN, entityId, AccountRole.DEPRECIATION_EXPENSE, depreciationExpense);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCUMULATED_DEPRECIATION, accumulatedDepreciation);
        accounting.mapAccount(ADMIN, entityId, AccountRole.IMPAIRMENT_LOSS, impairmentLoss);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCUMULATED_IMPAIRMENT, accumulatedImpairment);
        return new Chart(fixedAssetCost, expense, depreciationExpense, accumulatedDepreciation,
                impairmentLoss, accumulatedImpairment);
    }

    private long asset(long entityId, boolean activate) {
        long catalogSkuId = sku(entityId);
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), catalogSkuId, null,
                reference("AP"), LocalDate.of(2028, 1, 1), ASSET_COST, new BigDecimal("120.00"), 12,
                DepreciationMethod.STRAIGHT_LINE, null, null, "ledger-acquisition-" + UUID.randomUUID());
        if (activate) {
            assets.activateAsset(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1), "Fictional asset activation");
        }
        return assetId;
    }

    private long newEntity() {
        String code = "FA-" + suffix();
        platform.createLegalEntity(ADMIN, code, "Fictional fixed-asset evidence entity", "EUR");
        long entityId = platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
        platform.createFiscalPeriod(ADMIN, entityId, "FA-2027", LocalDate.of(2027, 1, 1), LocalDate.of(2027, 12, 31));
        platform.createFiscalPeriod(ADMIN, entityId, "FA-2028", LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
        return entityId;
    }

    private long sku(long entityId) {
        String suffix = suffix();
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
        long skuId = catalog.createProduct(ADMIN, entityId, item, "Fictional asset evidence SKU", family,
                category, "EA", TrackingPolicy.BULK, ZERO, ZERO, ZERO, ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private String sourceReference(long assetId) {
        return "AP:" + nextId() + ":LINE:1:ASSET:" + assetId;
    }

    private int evidenceHistoryCount(long entityId, long assetId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM assets_history WHERE entity_id = ? AND asset_id = ? "
                + "AND record_type = 'LEDGER_POSTING'", Integer.class, entityId, assetId);
    }

    private long nextId() {
        long value = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        return Math.max(value, 1);
    }

    private String reference(String prefix) {
        return prefix + "-" + suffix();
    }

    private String suffix() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private enum ChargeMismatch {
        AMOUNT, DATE, ROLES
    }

    private record ApprovedEvent(long entityId, long assetId, AssetLedgerPostingEventType eventType,
                                 String sourceType, String sourceReference, BigDecimal amount,
                                 LocalDate effectiveOn, long expenseAccountId, long contraAccountId,
                                 long otherExpenseAccountId) {}

    private record Chart(long fixedAssetCostId, long expenseId, long depreciationExpenseId,
                         long accumulatedDepreciationId, long impairmentLossId, long accumulatedImpairmentId) {}

    private static final String CAPITALIZATION_SOURCE_TYPE = "FA-CAPITALIZATION";
    private static final String CAPITALIZATION_REVERSAL_SOURCE_TYPE = "FA-POSTING-REVERSAL";
}