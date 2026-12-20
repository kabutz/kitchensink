// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.internal;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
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
import org.kitchensink.erp.assets.api.AssetDisposalPreview;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerPostingRequest;
import org.kitchensink.erp.assets.api.AssetLedgerReconciliation;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetPostingSource;
import org.kitchensink.erp.assets.api.AssetPostingSourceType;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies durable asset ledger evidence, disposal vectors, journal validation and reversal lifecycle. */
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
    void rejectsUnconfirmedDisposalAndMismatchedJournalsWithoutEvidenceOrSuccessHistory() {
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

        AssetLedgerPostingRequest unconfirmedDisposal = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, "FA-DISPOSAL",
                "ASSET:" + assetId + ":DISPOSAL:" + nextId(), nextId(), nextId());
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, unconfirmedDisposal));
        assertThrows(IllegalArgumentException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                request("AP:123:LINE:1:ASSET:" + (assetId + 1), nextId(), wrongAmountJournal)));

        assertTrue(assets.ledgerPostings(ADMIN, entityId, assetId).isEmpty());
        assertEquals(0, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void recordsConfirmedZeroProceedsDisposalEvidence() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        BigDecimal depreciationTotal = postDepreciationEvidenceThroughMonth(entityId, assetId, chart, 10);
        LocalDate disposedOn = LocalDate.of(2028, 10, 31);
        var disposal = confirmedDisposal(entityId, assetId, disposedOn, ZERO);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        long journalId = postDisposalJournal(chart, source, ASSET_COST, depreciationTotal,
                ZERO, ZERO, ZERO, new BigDecimal("300.00"));
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                source.accountingSourceType(), source.accountingSourceReference(), nextId(), journalId);

        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, entityId, assetId, request);

        assertEquals(AssetLedgerPostingEventType.DISPOSAL, evidence.eventType());
        assertEquals(source.carryingValue(), evidence.eventAmount());
        assertEquals(source.effectiveOn(), evidence.effectiveOn());
        assertEquals("EUR", evidence.currency());
        assertEquals(ASSET_COST, evidence.disposalFacts().costAmount());
        assertEquals(new BigDecimal("900.00"), evidence.disposalFacts().accumulatedDepreciation());
        assertEquals(ZERO, evidence.disposalFacts().accumulatedImpairment());
        assertEquals(ZERO, evidence.disposalFacts().proceeds());
        assertEquals(ZERO, evidence.disposalFacts().gain());
        assertEquals(new BigDecimal("300.00"), evidence.disposalFacts().loss());
        assertNull(evidence.disposalFacts().proceedsReceivableId());
        assertEquals(evidence, assets.recordLedgerPosting(ADMIN, entityId, assetId, request));
        assertEquals(evidence, assets.ledgerPosting(ADMIN, entityId, assetId, AssetLedgerPostingEventType.DISPOSAL,
                source.accountingSourceType(), source.accountingSourceReference()).orElseThrow());
        assertEquals(List.of(evidence), assets.ledgerPostings(ADMIN, entityId, assetId).stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL).toList());
        assertEquals(AssetStatus.DISPOSED, assets.asset(ADMIN, entityId, assetId).status());
        assertEquals(AssetLedgerStatus.DISPOSAL_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertEquals(AssetLedgerStatus.DISPOSAL_POSTED, assets.disposalPreview(ADMIN, entityId, assetId).ledgerStatus());
        AssetLedgerReconciliation reconciliation = assets.ledgerReconciliation(ADMIN, entityId, disposedOn);
        assertEquals(ZERO, reconciliation.registerGrossCost());
        assertEquals(ZERO, reconciliation.ledgerGrossCost());
        assertEquals(ZERO, reconciliation.registerAccumulatedDepreciation());
        assertEquals(ZERO, reconciliation.ledgerAccumulatedDepreciation());
        assertEquals(ZERO, reconciliation.registerNetCarryingValue());
        assertEquals(ZERO, reconciliation.ledgerNetCarryingValue());
        assertEquals(ZERO, reconciliation.netCarryingValueVariance());
        assertEquals(12, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void recordsFinanceExamples012And012TWithIdenticalAssetsVectors() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        for (String example : List.of("012", "012T")) {
            long assetId = asset(entityId, true);
            capitalizationEvidence(entityId, chart, assetId);
            BigDecimal accumulatedDepreciation = postDepreciationEvidenceThroughMonth(entityId, assetId, chart, 10);
            assertEquals(new BigDecimal("900.00"), accumulatedDepreciation, example);
            BigDecimal proceeds = new BigDecimal("350.00");
            var disposal = confirmedDisposal(entityId, assetId, LocalDate.of(2028, 10, 31), proceeds);
            AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                    AssetPostingSourceType.DISPOSAL, disposal.id());
            long journalId = postDisposalJournal(chart, source, ASSET_COST, accumulatedDepreciation,
                    ZERO, proceeds, new BigDecimal("50.00"), ZERO);
            AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, entityId, assetId,
                    new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                            source.accountingSourceType(), source.accountingSourceReference(), nextId(), journalId,
                            nextId()));

            assertEquals(new BigDecimal("300.00"), evidence.eventAmount(), example);
            assertEquals(new BigDecimal("50.00"), evidence.disposalFacts().gain(), example);
            assertEquals(ZERO, evidence.disposalFacts().loss(), example);
            assertEquals(4, accounting.journal(ADMIN, entityId, journalId).lines().size(), example);
        }
    }

    @Test
    void recordsFinanceExample013AsDisposalLoss() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        BigDecimal accumulatedDepreciation = postDepreciationEvidenceThroughMonth(entityId, assetId, chart, 10);
        var disposal = confirmedDisposal(entityId, assetId, LocalDate.of(2028, 10, 31),
                new BigDecimal("250.00"));
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        long journalId = postDisposalJournal(chart, source, ASSET_COST, accumulatedDepreciation,
                ZERO, new BigDecimal("250.00"), ZERO, new BigDecimal("50.00"));
        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        source.accountingSourceType(), source.accountingSourceReference(), nextId(), journalId,
                        nextId()));

        assertEquals(new BigDecimal("300.00"), evidence.eventAmount());
        assertEquals(ZERO, evidence.disposalFacts().gain());
        assertEquals(new BigDecimal("50.00"), evidence.disposalFacts().loss());
        assertEquals(4, accounting.journal(ADMIN, entityId, journalId).lines().size());
    }

    @Test
    void recordsPositiveProceedsDisposalFromPostedImpairmentAtHistoricalCostCenter() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long originalCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional original center");
        long disposalCenter = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional disposal center");
        long assetId = asset(entityId, true, new BigDecimal("120.00"), 12, originalCenter);
        capitalizationEvidence(entityId, chart, assetId);
        var january = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "disposal-center-january-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, january.id());
        AssetLedgerPosting januaryEvidence = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, january.id());
        assets.transferAsset(ADMIN, entityId, assetId, disposalCenter, LocalDate.of(2028, 2, 1),
                "Fictional transfer before disposal", "disposal-center-transfer-" + UUID.randomUUID());
        var impairment = assets.recordImpairment(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                new BigDecimal("100.00"), reference("IMP"), "Fictional posted disposal impairment",
                "disposal-center-impairment-" + UUID.randomUUID());
        assets.approveImpairmentPreview(ADMIN, entityId, impairment.id());
        var february = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 2, 1),
                LocalDate.of(2028, 2, 29), "disposal-center-february-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, february.id());
        AssetLedgerPosting februaryEvidence = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, february.id());
        AssetLedgerPosting impairmentEvidence = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.IMPAIRMENT, impairment.id());
        BigDecimal proceeds = new BigDecimal("1500.00");
        var disposal = confirmedDisposal(entityId, assetId, LocalDate.of(2028, 2, 29), proceeds);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        BigDecimal depreciationTotal = januaryEvidence.eventAmount().add(februaryEvidence.eventAmount());
        BigDecimal netBookValue = ASSET_COST.subtract(depreciationTotal).subtract(impairmentEvidence.eventAmount());
        BigDecimal gain = proceeds.subtract(netBookValue);
        long receivableId = nextId();
        long journalId = postDisposalJournal(chart, source, ASSET_COST, depreciationTotal,
                impairmentEvidence.eventAmount(), proceeds, gain, ZERO);
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                source.accountingSourceType(), source.accountingSourceReference(), nextId(), journalId, receivableId);

        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, entityId, assetId, request);

        assertEquals(disposalCenter, source.costCenterId());
        assertEquals(netBookValue, evidence.eventAmount());
        assertEquals(ASSET_COST, evidence.disposalFacts().costAmount());
        assertEquals(depreciationTotal, evidence.disposalFacts().accumulatedDepreciation());
        assertEquals(impairmentEvidence.eventAmount(), evidence.disposalFacts().accumulatedImpairment());
        assertEquals(proceeds, evidence.disposalFacts().proceeds());
        assertEquals(gain, evidence.disposalFacts().gain());
        assertEquals(ZERO, evidence.disposalFacts().loss());
        assertEquals(receivableId, evidence.disposalFacts().proceedsReceivableId());
        assertEquals(evidence, assets.recordLedgerPosting(ADMIN, entityId, assetId, request));
        assertEquals(AssetLedgerStatus.DISPOSAL_POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());

        var restartedService = new JdbcAssetService(jdbc, platform, catalog, accounting,
                java.time.Clock.fixed(Instant.parse("2029-01-31T12:00:00Z"), java.time.ZoneOffset.UTC));
        assertEquals(evidence, restartedService.ledgerPosting(ADMIN, entityId, assetId,
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference()).orElseThrow());
        assertEquals(5, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void recordsBothZeroNetBookValueProceedsCasesAndRejectsReceivableConflicts() throws Exception {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true, ZERO, 1, null);
        capitalizationEvidence(entityId, chart, assetId);
        var depreciation = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "disposal-zero-carrying-depreciation-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
        AssetLedgerPosting depreciationEvidence = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, depreciation.id());
        BigDecimal proceeds = new BigDecimal("50.00");
        var disposal = confirmedDisposal(entityId, assetId, JOURNAL_DATE, proceeds);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        long receivableId = nextId();
        long journalId = postDisposalJournal(chart, source, ASSET_COST, depreciationEvidence.eventAmount(),
                ZERO, proceeds, proceeds, ZERO);
        AssetLedgerPostingRequest validRequest = new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                source.accountingSourceType(), source.accountingSourceReference(), nextId(), journalId, receivableId);
        AssetLedgerPostingRequest missingReceivable = new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                source.accountingSourceType(), source.accountingSourceReference(), validRequest.workflowPostingId(),
                journalId);
        AssetLedgerPostingRequest nonpositiveReceivable = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference(), validRequest.workflowPostingId(), journalId, 0L);

        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, missingReceivable));
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, nonpositiveReceivable));
        assertEquals(2, evidenceHistoryCount(entityId, assetId));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AssetLedgerPosting first;
        AssetLedgerPosting second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstTask = executor.submit(() -> recordAfterStart(entityId, assetId, validRequest, ready, start));
            var secondTask = executor.submit(() -> recordAfterStart(entityId, assetId, validRequest, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first = firstTask.get(10, TimeUnit.SECONDS);
            second = secondTask.get(10, TimeUnit.SECONDS);
        }

        assertEquals(first, second);
        assertEquals(ZERO, first.eventAmount());
        assertEquals(ZERO, first.disposalFacts().accumulatedDepreciation().subtract(ASSET_COST).abs());
        assertEquals(proceeds, first.disposalFacts().gain());
        assertEquals(receivableId, first.disposalFacts().proceedsReceivableId());
        AssetLedgerPostingRequest changedReceivable = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference(), validRequest.workflowPostingId(), journalId, receivableId + 1);
        AssetLedgerPostingRequest changedWorkflow = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference(), validRequest.workflowPostingId() + 1, journalId, receivableId);
        AssetLedgerPostingRequest changedJournal = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference(), validRequest.workflowPostingId(), journalId + 1, receivableId);
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, changedReceivable));
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, changedWorkflow));
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, assetId, changedJournal));
        assertEquals(3, evidenceHistoryCount(entityId, assetId));

        long otherAssetId = asset(entityId, true, ZERO, 1, null);
        capitalizationEvidence(entityId, chart, otherAssetId);
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, otherAssetId, validRequest));
        var otherDepreciation = assets.previewDepreciation(ADMIN, entityId, otherAssetId,
                LocalDate.of(2028, 1, 1), JOURNAL_DATE, "disposal-duplicate-receivable-dep-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, otherDepreciation.id());
        AssetLedgerPosting otherDepreciationEvidence = postChargeEvidence(entityId, otherAssetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, otherDepreciation.id());
        var otherDisposal = confirmedDisposal(entityId, otherAssetId, JOURNAL_DATE, proceeds);
        AssetPostingSource otherSource = assets.postingSource(ADMIN, entityId, otherAssetId,
                AssetPostingSourceType.DISPOSAL, otherDisposal.id());
        long otherJournalId = postDisposalJournal(chart, otherSource, ASSET_COST,
                otherDepreciationEvidence.eventAmount(), ZERO, proceeds, proceeds, ZERO);
        AssetLedgerPostingRequest duplicateReceivable = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, otherSource.accountingSourceType(),
                otherSource.accountingSourceReference(), nextId(), otherJournalId, receivableId);
        assertThrows(IllegalArgumentException.class,
                () -> assets.recordLedgerPosting(ADMIN, entityId, otherAssetId, duplicateReceivable));
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, otherAssetId).ledgerStatus());
        assertEquals(2, assets.ledgerPostings(ADMIN, entityId, otherAssetId).size());
        assertEquals(2, evidenceHistoryCount(entityId, otherAssetId));

        long zeroProceedsAssetId = asset(entityId, true, ZERO, 1, null);
        capitalizationEvidence(entityId, chart, zeroProceedsAssetId);
        var zeroProceedsDepreciation = assets.previewDepreciation(ADMIN, entityId, zeroProceedsAssetId,
                LocalDate.of(2028, 1, 1), JOURNAL_DATE, "disposal-zero-nbv-zero-proceeds-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, zeroProceedsDepreciation.id());
        AssetLedgerPosting zeroProceedsDepreciationEvidence = postChargeEvidence(entityId, zeroProceedsAssetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, zeroProceedsDepreciation.id());
        var zeroProceedsDisposal = confirmedDisposal(entityId, zeroProceedsAssetId, JOURNAL_DATE, ZERO);
        AssetPostingSource zeroProceedsSource = assets.postingSource(ADMIN, entityId, zeroProceedsAssetId,
                AssetPostingSourceType.DISPOSAL, zeroProceedsDisposal.id());
        long zeroProceedsJournalId = postDisposalJournal(chart, zeroProceedsSource, ASSET_COST,
                zeroProceedsDepreciationEvidence.eventAmount(), ZERO, ZERO, ZERO, ZERO);
        AssetLedgerPosting zeroProceedsEvidence = assets.recordLedgerPosting(ADMIN, entityId, zeroProceedsAssetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        zeroProceedsSource.accountingSourceType(), zeroProceedsSource.accountingSourceReference(),
                        nextId(), zeroProceedsJournalId));
        assertEquals(ZERO, zeroProceedsEvidence.eventAmount());
        assertEquals(ZERO, zeroProceedsEvidence.disposalFacts().proceeds());
        assertEquals(ZERO, zeroProceedsEvidence.disposalFacts().gain());
        assertEquals(ZERO, zeroProceedsEvidence.disposalFacts().loss());
        assertNull(zeroProceedsEvidence.disposalFacts().proceedsReceivableId());
    }

    @Test
    void disposalRequiresActiveCapitalizationAndPostedContraEvidence() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long uncapitalizedAssetId = asset(entityId, true);
        var uncapitalizedDepreciation = assets.previewDepreciation(ADMIN, entityId, uncapitalizedAssetId,
                LocalDate.of(2028, 1, 1), JOURNAL_DATE, "uncapitalized-disposal-dep-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, uncapitalizedDepreciation.id());
        var uncapitalizedDisposal = confirmedDisposal(entityId, uncapitalizedAssetId, JOURNAL_DATE, ZERO);
        AssetPostingSource uncapitalizedSource = assets.postingSource(ADMIN, entityId, uncapitalizedAssetId,
                AssetPostingSourceType.DISPOSAL, uncapitalizedDisposal.id());
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId,
                uncapitalizedAssetId, new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        uncapitalizedSource.accountingSourceType(), uncapitalizedSource.accountingSourceReference(),
                        nextId(), nextId())));
        assertTrue(assets.ledgerPostings(ADMIN, entityId, uncapitalizedAssetId).isEmpty());
        assertEquals(0, evidenceHistoryCount(entityId, uncapitalizedAssetId));

        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        var approvedButUnpostedDepreciation = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 1, 1), JOURNAL_DATE, "unposted-disposal-dep-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, approvedButUnpostedDepreciation.id());
        var disposal = confirmedDisposal(entityId, assetId, JOURNAL_DATE, ZERO);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, assetId).ledgerStatus());
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, assetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        source.accountingSourceType(), source.accountingSourceReference(), nextId(), nextId())));
        assertEquals(List.of(AssetLedgerPostingEventType.CAPITALIZATION), assets.ledgerPostings(ADMIN, entityId,
                assetId).stream().map(AssetLedgerPosting::eventType).toList());
        assertEquals(1, evidenceHistoryCount(entityId, assetId));
    }

    @Test
    void disposalRejectsCapitalizationOrContraEvidenceWhoseJournalWasReversed() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long capAssetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, capAssetId);
        AssetLedgerPosting capitalization = assets.ledgerPostings(ADMIN, entityId, capAssetId).getFirst();
        accounting.reverseJournal(ADMIN, entityId, capitalization.journalId(), reference("REV"),
                LocalDate.of(2028, 2, 1), "Fictional unrecorded capitalization reversal");
        var capDepreciation = assets.previewDepreciation(ADMIN, entityId, capAssetId,
                LocalDate.of(2028, 1, 1), JOURNAL_DATE, "reversed-capitalization-disposal-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, capDepreciation.id());
        var capDisposal = confirmedDisposal(entityId, capAssetId, JOURNAL_DATE, ZERO);
        AssetPostingSource capSource = assets.postingSource(ADMIN, entityId, capAssetId,
                AssetPostingSourceType.DISPOSAL, capDisposal.id());
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, capAssetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        capSource.accountingSourceType(), capSource.accountingSourceReference(), nextId(), nextId())));
        assertEquals(1, evidenceHistoryCount(entityId, capAssetId));

        long contraAssetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, contraAssetId);
        var depreciation = assets.previewDepreciation(ADMIN, entityId, contraAssetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "reversed-contra-disposal-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
        AssetLedgerPosting contra = postChargeEvidence(entityId, contraAssetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, depreciation.id());
        accounting.reverseJournal(ADMIN, entityId, contra.journalId(), reference("REV"),
                LocalDate.of(2028, 2, 1), "Fictional unrecorded depreciation reversal");
        var contraDisposal = confirmedDisposal(entityId, contraAssetId, JOURNAL_DATE, ZERO);
        AssetPostingSource contraSource = assets.postingSource(ADMIN, entityId, contraAssetId,
                AssetPostingSourceType.DISPOSAL, contraDisposal.id());
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId, contraAssetId,
                new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                        contraSource.accountingSourceType(), contraSource.accountingSourceReference(),
                        nextId(), nextId())));
        assertEquals(2, assets.ledgerPostings(ADMIN, entityId, contraAssetId).size());
        assertEquals(2, evidenceHistoryCount(entityId, contraAssetId));
    }

    @Test
    void rejectsDisposalJournalsWithWrongRolesOrEffectiveCostCenter() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        DisposalSetup wrongRoleSetup = prepareOneMonthDisposal(entityId, chart, null, new BigDecimal("350.00"));
        BigDecimal wrongRoleLoss = wrongRoleSetup.source().carryingValue().subtract(wrongRoleSetup.source().proceeds());
        long wrongRoleJournal = accounting.postBalanced(ADMIN, entityId, reference("JRN"),
                wrongRoleSetup.source().accountingSourceType(), wrongRoleSetup.source().accountingSourceReference(),
                wrongRoleSetup.source().effectiveOn(), "Fictional wrong-role disposal journal",
                List.of(new JournalLineRequest(chart.accumulatedDepreciationId(), wrongRoleSetup.depreciation(), ZERO,
                                null, "Derecognize depreciation"),
                        new JournalLineRequest(chart.expenseId(), new BigDecimal("350.00"), ZERO,
                                null, "Wrong proceeds role"),
                        new JournalLineRequest(chart.disposalLossId(), wrongRoleLoss, ZERO,
                                null, "Recognize disposal loss"),
                        new JournalLineRequest(chart.fixedAssetCostId(), ZERO, ASSET_COST,
                                null, "Derecognize cost")));
        AssetLedgerPostingRequest wrongRoleRequest = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, wrongRoleSetup.source().accountingSourceType(),
                wrongRoleSetup.source().accountingSourceReference(), nextId(), wrongRoleJournal, nextId());
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId,
                wrongRoleSetup.assetId(), wrongRoleRequest));

        long center = accounting.createCostCenter(ADMIN, entityId, reference("CC"), "Fictional disposal center");
        DisposalSetup wrongCenterSetup = prepareOneMonthDisposal(entityId, chart, center,
                new BigDecimal("350.00"));
        BigDecimal wrongCenterLoss = wrongCenterSetup.source().carryingValue()
                .subtract(wrongCenterSetup.source().proceeds());
        long wrongCenterJournal = accounting.postBalanced(ADMIN, entityId, reference("JRN"),
                wrongCenterSetup.source().accountingSourceType(), wrongCenterSetup.source().accountingSourceReference(),
                wrongCenterSetup.source().effectiveOn(), "Fictional wrong-center disposal journal",
                List.of(new JournalLineRequest(chart.accumulatedDepreciationId(), wrongCenterSetup.depreciation(), ZERO,
                                center, "Derecognize depreciation"),
                        new JournalLineRequest(chart.disposalClearingId(), new BigDecimal("350.00"), ZERO,
                                center, "Recognize proceeds"),
                        new JournalLineRequest(chart.disposalLossId(), wrongCenterLoss, ZERO,
                                center, "Recognize disposal loss"),
                        new JournalLineRequest(chart.fixedAssetCostId(), ZERO, ASSET_COST,
                                null, "Wrong effective cost center")));
        AssetLedgerPostingRequest wrongCenterRequest = new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, wrongCenterSetup.source().accountingSourceType(),
                wrongCenterSetup.source().accountingSourceReference(), nextId(), wrongCenterJournal, nextId());
        assertThrows(IllegalStateException.class, () -> assets.recordLedgerPosting(ADMIN, entityId,
                wrongCenterSetup.assetId(), wrongCenterRequest));

        assertEquals(2, assets.ledgerPostings(ADMIN, entityId, wrongRoleSetup.assetId()).size());
        assertEquals(2, evidenceHistoryCount(entityId, wrongRoleSetup.assetId()));
        assertEquals(2, assets.ledgerPostings(ADMIN, entityId, wrongCenterSetup.assetId()).size());
        assertEquals(2, evidenceHistoryCount(entityId, wrongCenterSetup.assetId()));
    }

    @Test
    void callerTransactionRollsBackDisposalJournalEvidenceAndHistoryTogether() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        DisposalSetup setup = prepareOneMonthDisposal(entityId, chart, null, new BigDecimal("350.00"));
        AtomicLong journalId = new AtomicLong();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            BigDecimal gainLoss = setup.source().proceeds().subtract(setup.source().carryingValue());
            BigDecimal gain = gainLoss.signum() > 0 ? gainLoss : ZERO;
            BigDecimal loss = gainLoss.signum() < 0 ? gainLoss.negate() : ZERO;
            long postedJournalId = postDisposalJournal(chart, setup.source(), ASSET_COST,
                    setup.depreciation(), ZERO, setup.source().proceeds(), gain, loss);
            journalId.set(postedJournalId);
            assets.recordLedgerPosting(ADMIN, entityId, setup.assetId(), new AssetLedgerPostingRequest(
                    AssetLedgerPostingEventType.DISPOSAL, setup.source().accountingSourceType(),
                    setup.source().accountingSourceReference(), nextId(), postedJournalId, nextId()));
            throw new IllegalStateException("rollback the coordinator transaction");
        }));

        assertEquals(2, assets.ledgerPostings(ADMIN, entityId, setup.assetId()).size());
        assertEquals(2, evidenceHistoryCount(entityId, setup.assetId()));
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, entityId, setup.assetId()).ledgerStatus());
        assertThrows(IllegalArgumentException.class, () -> accounting.journal(ADMIN, entityId, journalId.get()));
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
    void reconcilesDisposalFactsAtInclusiveCutoffWithoutIncludingProceedsOrGain() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long disposedAssetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, disposedAssetId);
        BigDecimal depreciation = postDepreciationEvidenceThroughMonth(entityId, disposedAssetId, chart, 10);
        long activeAssetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, activeAssetId);

        LocalDate disposedOn = LocalDate.of(2028, 10, 31);
        BigDecimal proceeds = new BigDecimal("350.00");
        var disposal = confirmedDisposal(entityId, disposedAssetId, disposedOn, proceeds);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, disposedAssetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        long journalId = postDisposalJournal(chart, source, ASSET_COST, depreciation, ZERO,
                proceeds, new BigDecimal("50.00"), ZERO);
        AssetLedgerPostingRequest request = new AssetLedgerPostingRequest(AssetLedgerPostingEventType.DISPOSAL,
                source.accountingSourceType(), source.accountingSourceReference(), nextId(), journalId, nextId());
        AssetLedgerPosting evidence = assets.recordLedgerPosting(ADMIN, entityId, disposedAssetId, request);

        AssetLedgerReconciliation beforeDisposal = assets.ledgerReconciliation(ADMIN, entityId,
                disposedOn.minusDays(1));
        assertEquals(new BigDecimal("2400.00"), beforeDisposal.registerGrossCost());
        assertEquals(new BigDecimal("810.00"), beforeDisposal.registerAccumulatedDepreciation());
        assertEquals(ZERO, beforeDisposal.registerAccumulatedImpairment());
        assertEquals(new BigDecimal("1590.00"), beforeDisposal.registerNetCarryingValue());
        assertEquals(ZERO, beforeDisposal.grossCostVariance());
        assertEquals(ZERO, beforeDisposal.accumulatedDepreciationVariance());
        assertEquals(ZERO, beforeDisposal.accumulatedImpairmentVariance());
        assertEquals(ZERO, beforeDisposal.netCarryingValueVariance());

        AssetLedgerReconciliation afterDisposal = assets.ledgerReconciliation(ADMIN, entityId, disposedOn);
        assertEquals(new BigDecimal("1200.00"), afterDisposal.registerGrossCost());
        assertEquals(new BigDecimal("1200.00"), afterDisposal.ledgerGrossCost());
        assertEquals(ZERO, afterDisposal.registerAccumulatedDepreciation());
        assertEquals(ZERO, afterDisposal.ledgerAccumulatedDepreciation());
        assertEquals(ZERO, afterDisposal.registerAccumulatedImpairment());
        assertEquals(ZERO, afterDisposal.ledgerAccumulatedImpairment());
        assertEquals(new BigDecimal("1200.00"), afterDisposal.registerNetCarryingValue());
        assertEquals(new BigDecimal("1200.00"), afterDisposal.ledgerNetCarryingValue());
        assertEquals(ZERO, afterDisposal.grossCostVariance());
        assertEquals(ZERO, afterDisposal.accumulatedDepreciationVariance());
        assertEquals(ZERO, afterDisposal.accumulatedImpairmentVariance());
        assertEquals(ZERO, afterDisposal.netCarryingValueVariance());
        assertEquals(evidence, assets.recordLedgerPosting(ADMIN, entityId, disposedAssetId, request));
        assertEquals(afterDisposal, assets.ledgerReconciliation(ADMIN, entityId, disposedOn));
        assertThrows(SecurityException.class,
                () -> assets.ledgerReconciliation(VIEWER, entityId, disposedOn));

        long otherEntityId = newEntity();
        Chart otherChart = chart(otherEntityId);
        long otherAssetId = asset(otherEntityId, true);
        capitalizationEvidence(otherEntityId, otherChart, otherAssetId);
        AssetLedgerReconciliation isolated = assets.ledgerReconciliation(ADMIN, otherEntityId, disposedOn);
        assertEquals(ASSET_COST, isolated.registerGrossCost());
        assertEquals(ASSET_COST, isolated.ledgerGrossCost());
    }

    @Test
    void reconcilesDisposalWithPreviouslyPostedImpairment() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        BigDecimal depreciation = postDepreciationEvidenceThroughMonth(entityId, assetId, chart, 9);
        var impairmentPreview = assets.recordImpairment(ADMIN, entityId, assetId,
                LocalDate.of(2028, 10, 1), new BigDecimal("60.00"), reference("IMP"),
                "Fictional prior impairment", "reconcile-prior-impairment-" + UUID.randomUUID());
        impairmentPreview = assets.approveImpairmentPreview(ADMIN, entityId, impairmentPreview.id());
        AssetLedgerPosting impairment = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.IMPAIRMENT, impairmentPreview.id());
        var octoberPreview = assets.previewDepreciation(ADMIN, entityId, assetId,
                LocalDate.of(2028, 10, 1), LocalDate.of(2028, 10, 31),
                "reconcile-impaired-depreciation-" + UUID.randomUUID());
        octoberPreview = assets.approveDepreciationPreview(ADMIN, entityId, octoberPreview.id());
        AssetLedgerPosting octoberDepreciation = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, octoberPreview.id());
        depreciation = depreciation.add(octoberDepreciation.eventAmount());
        LocalDate disposedOn = LocalDate.of(2028, 10, 31);
        var disposal = confirmedDisposal(entityId, assetId, disposedOn, ZERO);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        BigDecimal loss = ASSET_COST.subtract(depreciation).subtract(impairment.eventAmount());
        long journalId = postDisposalJournal(chart, source, ASSET_COST, depreciation, impairment.eventAmount(),
                ZERO, ZERO, loss);
        assets.recordLedgerPosting(ADMIN, entityId, assetId, new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference(), nextId(), journalId));

        AssetLedgerReconciliation reconciliation = assets.ledgerReconciliation(ADMIN, entityId, disposedOn);

        assertEquals(ZERO, reconciliation.registerGrossCost());
        assertEquals(ZERO, reconciliation.ledgerGrossCost());
        assertEquals(ZERO, reconciliation.registerAccumulatedDepreciation());
        assertEquals(ZERO, reconciliation.ledgerAccumulatedDepreciation());
        assertEquals(ZERO, reconciliation.registerAccumulatedImpairment());
        assertEquals(ZERO, reconciliation.ledgerAccumulatedImpairment());
        assertEquals(ZERO, reconciliation.registerNetCarryingValue());
        assertEquals(ZERO, reconciliation.ledgerNetCarryingValue());
        assertEquals(ZERO, reconciliation.netCarryingValueVariance());
    }

    @Test
    void confirmedButUnpostedDisposalDoesNotReduceReconciliation() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        var preview = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "unposted-disposal-depreciation-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, preview.id());
        LocalDate disposedOn = JOURNAL_DATE;
        confirmedDisposal(entityId, assetId, disposedOn, ZERO);

        AssetLedgerReconciliation reconciliation = assets.ledgerReconciliation(ADMIN, entityId, disposedOn);

        assertEquals(ASSET_COST, reconciliation.registerGrossCost());
        assertEquals(ASSET_COST, reconciliation.ledgerGrossCost());
        assertEquals(ZERO, reconciliation.registerAccumulatedDepreciation());
        assertEquals(ZERO, reconciliation.ledgerAccumulatedDepreciation());
        assertEquals(ASSET_COST, reconciliation.registerNetCarryingValue());
        assertEquals(ASSET_COST, reconciliation.ledgerNetCarryingValue());
        assertEquals(ZERO, reconciliation.grossCostVariance());
        assertEquals(ZERO, reconciliation.netCarryingValueVariance());
    }

    @Test
    void reversesDisposalRegisterAmountsOnlyFromTheInclusiveReversalDate() {
        long entityId = newEntity();
        Chart chart = chart(entityId);
        long assetId = asset(entityId, true);
        capitalizationEvidence(entityId, chart, assetId);
        BigDecimal depreciation = postDepreciationEvidenceThroughMonth(entityId, assetId, chart, 10);
        LocalDate disposedOn = LocalDate.of(2028, 10, 31);
        var disposal = confirmedDisposal(entityId, assetId, disposedOn, ZERO);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        long journalId = postDisposalJournal(chart, source, ASSET_COST, depreciation, ZERO,
                ZERO, ZERO, new BigDecimal("300.00"));
        assets.recordLedgerPosting(ADMIN, entityId, assetId, new AssetLedgerPostingRequest(
                AssetLedgerPostingEventType.DISPOSAL, source.accountingSourceType(),
                source.accountingSourceReference(), nextId(), journalId));
        LocalDate reversedOn = LocalDate.of(2028, 11, 30);
        accounting.reverseJournal(ADMIN, entityId, journalId, reference("REV"), reversedOn,
                "Fictional disposal reversal");

        AssetLedgerReconciliation atDisposal = assets.ledgerReconciliation(ADMIN, entityId, disposedOn);
        assertEquals(ZERO, atDisposal.registerGrossCost());
        assertEquals(ZERO, atDisposal.ledgerGrossCost());
        assertEquals(ZERO, atDisposal.registerAccumulatedDepreciation());
        assertEquals(ZERO, atDisposal.ledgerAccumulatedDepreciation());
        assertEquals(ZERO, atDisposal.netCarryingValueVariance());

        AssetLedgerReconciliation afterReversal = assets.ledgerReconciliation(ADMIN, entityId, reversedOn);
        assertEquals(ASSET_COST, afterReversal.registerGrossCost());
        assertEquals(ASSET_COST, afterReversal.ledgerGrossCost());
        assertEquals(depreciation, afterReversal.registerAccumulatedDepreciation());
        assertEquals(depreciation, afterReversal.ledgerAccumulatedDepreciation());
        assertEquals(new BigDecimal("300.00"), afterReversal.registerNetCarryingValue());
        assertEquals(new BigDecimal("300.00"), afterReversal.ledgerNetCarryingValue());
        assertEquals(ZERO, afterReversal.grossCostVariance());
        assertEquals(ZERO, afterReversal.accumulatedDepreciationVariance());
        assertEquals(ZERO, afterReversal.netCarryingValueVariance());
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

    private BigDecimal postDepreciationEvidenceThroughMonth(long entityId, long assetId, Chart chart,
                                                             int finalMonth) {
        BigDecimal total = ZERO;
        for (int month = 1; month <= finalMonth; month++) {
            LocalDate startsOn = LocalDate.of(2028, month, 1);
            LocalDate endsOn = startsOn.plusMonths(1).minusDays(1);
            var preview = assets.previewDepreciation(ADMIN, entityId, assetId, startsOn, endsOn,
                    "disposal-example-depreciation-" + assetId + "-" + month + "-" + UUID.randomUUID());
            assets.approveDepreciationPreview(ADMIN, entityId, preview.id());
            AssetLedgerPosting evidence = postChargeEvidence(entityId, assetId, chart,
                    AssetLedgerPostingEventType.DEPRECIATION, preview.id());
            total = total.add(evidence.eventAmount());
        }
        return total;
    }

    private long postDisposalJournal(Chart chart, AssetPostingSource source, BigDecimal cost,
                                     BigDecimal accumulatedDepreciation, BigDecimal accumulatedImpairment,
                                     BigDecimal proceeds, BigDecimal gain, BigDecimal loss) {
        List<JournalLineRequest> lines = new ArrayList<>();
        if (accumulatedDepreciation.signum() > 0) {
            lines.add(new JournalLineRequest(chart.accumulatedDepreciationId(), accumulatedDepreciation, ZERO,
                    source.costCenterId(), "Derecognize accumulated depreciation"));
        }
        if (accumulatedImpairment.signum() > 0) {
            lines.add(new JournalLineRequest(chart.accumulatedImpairmentId(), accumulatedImpairment, ZERO,
                    source.costCenterId(), "Derecognize accumulated impairment"));
        }
        if (proceeds.signum() > 0) {
            lines.add(new JournalLineRequest(chart.disposalClearingId(), proceeds, ZERO, source.costCenterId(),
                    "Recognize disposal proceeds receivable"));
        }
        if (loss.signum() > 0) {
            lines.add(new JournalLineRequest(chart.disposalLossId(), loss, ZERO, source.costCenterId(),
                    "Recognize disposal loss"));
        }
        lines.add(new JournalLineRequest(chart.fixedAssetCostId(), ZERO, cost, source.costCenterId(),
                "Derecognize fixed-asset cost"));
        if (gain.signum() > 0) {
            lines.add(new JournalLineRequest(chart.disposalGainId(), ZERO, gain, source.costCenterId(),
                    "Recognize disposal gain"));
        }
        return accounting.postBalanced(ADMIN, source.entityId(), reference("JRN"), source.accountingSourceType(),
                source.accountingSourceReference(), source.effectiveOn(), "Fictional fixed-asset disposal journal", lines);
    }

    private AssetDisposalPreview confirmedDisposal(long entityId, long assetId, LocalDate disposedOn,
                                                   BigDecimal proceeds) {
        var review = assets.reviewDisposal(ADMIN, entityId, assetId, disposedOn, proceeds);
        return assets.confirmDisposal(ADMIN, entityId, assetId, disposedOn, proceeds, reference("DSP"),
                "Fictional confirmed disposal", "confirmed-disposal-" + UUID.randomUUID(), review.revision());
    }

    private DisposalSetup prepareOneMonthDisposal(long entityId, Chart chart, Long costCenterId,
                                                   BigDecimal proceeds) {
        long assetId = asset(entityId, true, new BigDecimal("120.00"), 12, costCenterId);
        capitalizationEvidence(entityId, chart, assetId);
        var depreciation = assets.previewDepreciation(ADMIN, entityId, assetId, LocalDate.of(2028, 1, 1),
                JOURNAL_DATE, "disposal-vector-depreciation-" + UUID.randomUUID());
        assets.approveDepreciationPreview(ADMIN, entityId, depreciation.id());
        AssetLedgerPosting evidence = postChargeEvidence(entityId, assetId, chart,
                AssetLedgerPostingEventType.DEPRECIATION, depreciation.id());
        var disposal = confirmedDisposal(entityId, assetId, JOURNAL_DATE, proceeds);
        AssetPostingSource source = assets.postingSource(ADMIN, entityId, assetId,
                AssetPostingSourceType.DISPOSAL, disposal.id());
        return new DisposalSetup(assetId, source, evidence.eventAmount());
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
        long disposalClearing = accounting.createAccount(ADMIN, entityId, "FADCLEAR-" + suffix,
                "Fictional disposal clearing", AccountType.ASSET, null);
        long disposalGain = accounting.createAccount(ADMIN, entityId, "FADGAIN-" + suffix,
                "Fictional disposal gain", AccountType.REVENUE, null);
        long disposalLoss = accounting.createAccount(ADMIN, entityId, "FADLOSS-" + suffix,
                "Fictional disposal loss", AccountType.EXPENSE, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.FIXED_ASSET_COST, fixedAssetCost);
        accounting.mapAccount(ADMIN, entityId, AccountRole.EXPENSE, expense);
        accounting.mapAccount(ADMIN, entityId, AccountRole.DEPRECIATION_EXPENSE, depreciationExpense);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCUMULATED_DEPRECIATION, accumulatedDepreciation);
        accounting.mapAccount(ADMIN, entityId, AccountRole.IMPAIRMENT_LOSS, impairmentLoss);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCUMULATED_IMPAIRMENT, accumulatedImpairment);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ASSET_DISPOSAL_CLEARING, disposalClearing);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ASSET_DISPOSAL_GAIN, disposalGain);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ASSET_DISPOSAL_LOSS, disposalLoss);
        return new Chart(fixedAssetCost, expense, depreciationExpense, accumulatedDepreciation,
                impairmentLoss, accumulatedImpairment, disposalClearing, disposalGain, disposalLoss);
    }

    private long asset(long entityId, boolean activate) {
        return asset(entityId, activate, new BigDecimal("120.00"), 12, null);
    }

    private long asset(long entityId, boolean activate, BigDecimal residualValue, int usefulLifeMonths,
                       Long costCenterId) {
        long catalogSkuId = sku(entityId);
        long assetId = assets.registerAcquisition(ADMIN, entityId, reference("AST"), catalogSkuId, null,
                reference("AP"), LocalDate.of(2028, 1, 1), ASSET_COST, residualValue, usefulLifeMonths,
                DepreciationMethod.STRAIGHT_LINE, null, costCenterId, "ledger-acquisition-" + UUID.randomUUID());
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

    private record DisposalSetup(long assetId, AssetPostingSource source, BigDecimal depreciation) {}

    private record Chart(long fixedAssetCostId, long expenseId, long depreciationExpenseId,
                         long accumulatedDepreciationId, long impairmentLossId, long accumulatedImpairmentId,
                         long disposalClearingId, long disposalGainId, long disposalLossId) {}

    private static final String CAPITALIZATION_SOURCE_TYPE = "FA-CAPITALIZATION";
    private static final String CAPITALIZATION_REVERSAL_SOURCE_TYPE = "FA-POSTING-REVERSAL";
}