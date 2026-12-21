// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.assets.api.AssetDisposalLedgerFacts;
import org.kitchensink.erp.assets.api.AssetDisposalPreview;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerPostingEventType;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.assets.api.AssetImpairmentPreview;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivable;
import org.kitchensink.erp.receivables.api.AssetDisposalReceivableStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.workflow.api.AssetDisposalProceedsRequest;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationBatchItemRequest;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationBatchPreview;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJob;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJobService;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies fixed-asset charges, disposals and durable depreciation batches against real owner modules.
 */
@SpringBootTest(classes = FixedAssetPostingTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FixedAssetChargeWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate JAN_1 = LocalDate.of(2026, 1, 1);
    private static final LocalDate JAN_31 = LocalDate.of(2026, 1, 31);
    private static final LocalDate FEB_1 = LocalDate.of(2026, 2, 1);
    private static final LocalDate FEB_28 = LocalDate.of(2026, 2, 28);
    private static final LocalDate MAR_1 = LocalDate.of(2026, 3, 1);
    private static final LocalDate MAR_31 = LocalDate.of(2026, 3, 31);
    private static final LocalDate APR_1 = LocalDate.of(2026, 4, 1);
    private static final LocalDate APR_30 = LocalDate.of(2026, 4, 30);
    private static final BigDecimal COST = new BigDecimal("2000.00");
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger RUN = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private PricingService pricing;
    @Autowired private CatalogService catalog;
    @Autowired private PayablesService payables;
    @Autowired private AccountingService accounting;
    @Autowired private AssetService assets;
    @Autowired private ReceivablesService receivables;
    @Autowired private FixedAssetPostingWorkflowService workflow;
    @Autowired private FixedAssetDepreciationJobService depreciationJobs;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long supplierId;
    private String taxCategory;

    /** Registers an isolated file-H2 database and the owner-module migration locations. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporaryDirectory.resolve("fixed-asset-charge").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates an open 2026 year, a supplier, a tax and the fixed-asset and disposal account mappings. */
    @BeforeEach
    void setUpFixture() {
        FixedAssetPostingTestApplication.clearFault();
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("FC-FY26"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "FC-FY26", LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 12, 31));
            payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100000.00"));
        }
        map(AccountRole.FIXED_ASSET_COST, AccountType.ASSET);
        map(AccountRole.ACCUMULATED_DEPRECIATION, AccountType.ASSET);
        map(AccountRole.DEPRECIATION_EXPENSE, AccountType.EXPENSE);
        map(AccountRole.ACCUMULATED_IMPAIRMENT, AccountType.ASSET);
        map(AccountRole.IMPAIRMENT_LOSS, AccountType.EXPENSE);
        map(AccountRole.ACCOUNTS_RECEIVABLE, AccountType.ASSET);
        map(AccountRole.CASH, AccountType.ASSET);
        map(AccountRole.OUTPUT_VAT, AccountType.LIABILITY);
        map(AccountRole.ASSET_DISPOSAL_CLEARING, AccountType.ASSET);
        map(AccountRole.ASSET_DISPOSAL_GAIN, AccountType.REVENUE);
        map(AccountRole.ASSET_DISPOSAL_LOSS, AccountType.EXPENSE);
        supplierId = crm.createAccount(ADMIN, ENTITY_ID, "FC-SUP-" + suffix, "Charge supplier " + suffix,
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, null, "FC-VENDOR-" + suffix);
        taxCategory = "FCTAX" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Charge tax " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
    }

    /** Never leaves an armed fault for another test. */
    @AfterEach
    void disarmFault() {
        FixedAssetPostingTestApplication.clearFault();
    }

    /** EUR 2,000 at 24%: 40 for January; a separate 100 impairment and 37.20 depreciation in February. */
    @Test
    void januaryDepreciationThenFebruaryImpairmentAndDepreciation() {
        long assetId = capitalizedAsset("A");
        DepreciationPreview january = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");
        assertEquals(new BigDecimal("40.00"), january.depreciationAmount());
        int audits = auditCount();

        FixedAssetChargeResult janCharge = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, january.id());

        assertEquals("DEPRECIATION", janCharge.eventType());
        assertEquals(new BigDecimal("40.00"), janCharge.amount());
        assertEquals(JAN_31, janCharge.postingDate());
        assertEquals("FA-DEPRECIATION", janCharge.sourceType());
        assertEquals("ASSET:" + assetId + ":PERIOD:2026-01", janCharge.sourceReference());
        assertEquals("FAD" + Long.toString(janCharge.id(), 36).toUpperCase(), janCharge.journalReference());
        assertJournal(janCharge, AccountRole.DEPRECIATION_EXPENSE, AccountRole.ACCUMULATED_DEPRECIATION);
        assertEquals(janCharge, workflow.charge(ADMIN, ENTITY_ID, janCharge.id()));
        assertTrue(auditCount() > audits);

        AssetImpairmentPreview impairment = assets.recordImpairment(ADMIN, ENTITY_ID, assetId, FEB_1,
                new BigDecimal("100.00"), "FC-IMP-" + suffix, "Fictional damage", "imp-" + suffix);
        assets.approveImpairmentPreview(ADMIN, ENTITY_ID, impairment.id());
        DepreciationPreview february = approvedDepreciation(assetId, FEB_1, FEB_28, "feb");
        assertEquals(new BigDecimal("37.20"), february.depreciationAmount());
        assertEquals(new BigDecimal("1822.80"), february.closingCarryingValue());

        FixedAssetChargeResult impairmentCharge = workflow.postImpairment(ADMIN, ENTITY_ID, assetId, impairment.id());
        FixedAssetChargeResult febCharge = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, february.id());

        assertEquals(new BigDecimal("100.00"), impairmentCharge.amount());
        assertEquals(FEB_1, impairmentCharge.postingDate());
        assertEquals("ASSET:" + assetId + ":IMPAIRMENT:" + impairment.id(), impairmentCharge.sourceReference());
        assertJournal(impairmentCharge, AccountRole.IMPAIRMENT_LOSS, AccountRole.ACCUMULATED_IMPAIRMENT);
        assertEquals(new BigDecimal("37.20"), febCharge.amount());
        assertEquals(FEB_28, febCharge.postingDate());
        assertEquals(new BigDecimal("77.20"), accumulated(AccountRole.ACCUMULATED_DEPRECIATION, assetId));
        assertEquals(new BigDecimal("100.00"), accumulated(AccountRole.ACCUMULATED_IMPAIRMENT, assetId));
        BigDecimal netCarrying = COST.subtract(accumulated(AccountRole.ACCUMULATED_DEPRECIATION, assetId))
                .subtract(accumulated(AccountRole.ACCUMULATED_IMPAIRMENT, assetId));
        assertEquals(february.closingCarryingValue(), netCarrying);
        assertEquals(3, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).stream()
                .filter(posting -> posting.eventType() != org.kitchensink.erp.assets.api
                        .AssetLedgerPostingEventType.CAPITALIZATION).count());
    }

    /** Finance example 012T: the Receivables invoice and exact asset gain journal are separate owner postings. */
    @Test
    void positiveGainDisposalPostsReceivableAndReplaysWithoutDuplicateEffects() {
        long assetId = disposalAsset("gain");
        long buyerId = buyerAccount();
        AssetDisposalPreview disposal = confirmedDisposal(assetId, "gain", new BigDecimal("350.00"));
        AssetDisposalProceedsRequest request = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-012T", taxCategory);
        String sourceReference = "ASSET:" + assetId + ":DISPOSAL:" + disposal.id();

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id()));
        assertEquals(0, journalCount("FA-DISPOSAL", sourceReference));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, disposal.id()));

        int auditsBefore = auditCount();
        FixedAssetPostingResult result = workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request);
        AssetDisposalReceivable receivable = receivables.assetDisposalReceivableForDisposal(
                ADMIN, ENTITY_ID, disposal.id());

        assertEquals(AssetDisposalReceivableStatus.POSTED, receivable.status());
        assertEquals(buyerId, receivable.crmAccountId());
        assertEquals(request.buyerObligationReference(), receivable.buyerObligationReference());
        assertEquals(new BigDecimal("350.00"), receivable.netProceeds());
        assertEquals(new BigDecimal("70.00"), receivable.taxAmount());
        assertEquals(new BigDecimal("420.00"), receivable.grossAmount());
        assertEquals("D" + ENTITY_ID + "-" + disposal.id(), receivable.reference());
        assertEquals("AD-" + ENTITY_ID + "-" + disposal.id(), receivable.sourceKey());
        assertEquals(receivable.invoiceId(), result.invoiceId());
        assertEquals(receivable.journalId(), result.apJournalId());
        assertTrue(result.apPostedByWorkflow());
        assertEquals(0, result.lineNumber());
        assertEquals(new BigDecimal("300.00"), result.amount());
        assertEquals("FA-DISPOSAL", result.sourceType());
        assertEquals(sourceReference, result.sourceReference());
        assertEquals(request.buyerObligationReference(), result.reason());
        assertEquals(MAR_31, result.postingDate());
        assertDisposalJournal(result, assetId, disposal.id(), MAR_31, new BigDecimal("900.00"), BigDecimal.ZERO,
                new BigDecimal("350.00"), new BigDecimal("50.00"), BigDecimal.ZERO);
        assertReceivableJournal(receivable);

        AssetLedgerPosting evidence = assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL)
                .findFirst().orElseThrow();
        AssetDisposalLedgerFacts facts = evidence.disposalFacts();
        assertEquals(result.assetEvidenceId(), evidence.id());
        assertEquals(result.id(), evidence.workflowPostingId());
        assertEquals(new BigDecimal("1200.00"), facts.costAmount());
        assertEquals(new BigDecimal("900.00"), facts.accumulatedDepreciation());
        assertEquals(new BigDecimal("0.00"), facts.accumulatedImpairment());
        assertEquals(new BigDecimal("350.00"), facts.proceeds());
        assertEquals(new BigDecimal("50.00"), facts.gain());
        assertEquals(new BigDecimal("0.00"), facts.loss());
        assertEquals(receivable.invoiceId(), facts.proceedsReceivableId());
        assertEquals(AssetLedgerStatus.DISPOSAL_POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertTrue(auditCount() > auditsBefore);

        long paymentId = receivables.recordPayment(ADMIN, ENTITY_ID, "FC-PAY-" + suffix,
                "FC-PAY-KEY-" + suffix, buyerId, new BigDecimal("100.00"), "EUR", MAR_31.plusDays(1));
        receivables.allocatePayment(ADMIN, ENTITY_ID, paymentId, receivable.invoiceId(),
                "FC-ALLOC-" + suffix, new BigDecimal("100.00"));
        AssetDisposalReceivable partiallySettled = receivables.assetDisposalReceivableForDisposal(
                ADMIN, ENTITY_ID, disposal.id());
        assertEquals(AssetDisposalReceivableStatus.PARTIALLY_SETTLED, partiallySettled.status());
        assertEquals(new BigDecimal("320.00"), partiallySettled.openBalance());

        int auditsAfter = auditCount();
        assertEquals(result, workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request));
        assertEquals(auditsAfter, auditCount());
        try (ConfigurableApplicationContext reloaded = reloadApplication()) {
            FixedAssetPostingWorkflowService reloadedWorkflow = reloaded.getBean(FixedAssetPostingWorkflowService.class);
            assertEquals(result, reloadedWorkflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request));
        }
        assertEquals(auditsAfter, auditCount());
        assertEquals(1, journalCount("FA-DISPOSAL", sourceReference));
        assertEquals(1, journalCount("ASSET-DISPOSAL-AR", receivable.reference()));
        assertEquals(1, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL).count());
        assertThrows(IllegalArgumentException.class, () -> workflow.postDisposal(ADMIN, ENTITY_ID, assetId,
                disposal.id(), new AssetDisposalProceedsRequest(buyerId, "CHANGED-" + suffix, taxCategory)));
        assertEquals(1, journalCount("FA-DISPOSAL", sourceReference));
    }

    /** A foreign entity cannot consume another entity's confirmed disposal or create any posting effects. */
    @Test
    void crossEntityDisposalIsRejectedWithoutOwnerEffects() {
        long assetId = disposalAsset("foreign");
        long buyerId = buyerAccount();
        AssetDisposalPreview disposal = confirmedDisposal(assetId, "foreign", new BigDecimal("350.00"));
        AssetDisposalProceedsRequest request = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-FOREIGN", taxCategory);
        String sourceReference = "ASSET:" + assetId + ":DISPOSAL:" + disposal.id();
        String foreignCode = "FC-FOREIGN-" + suffix;
        platform.createLegalEntity(ADMIN, foreignCode, "Foreign disposal test " + suffix, "EUR");
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(foreignCode)).findFirst().orElseThrow().id();
        int auditsBefore = auditCount();

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postDisposal(ADMIN, foreignEntityId, assetId, disposal.id(), request));

        assertEquals(0, journalCount("FA-DISPOSAL", sourceReference));
        assertEquals(0, journalCount("ASSET-DISPOSAL-AR", "D" + ENTITY_ID + "-" + disposal.id()));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, disposal.id()));
        assertEquals(4, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertEquals(auditsBefore, auditCount());
    }

    /** Finance examples 013 and 018: positive proceeds can recognize a loss; zero proceeds create no receivable. */
    @Test
    void positiveLossAndZeroProceedsDisposalsUseOnlyTheirExactJournalVectors() {
        long lossAssetId = impairedDisposalAsset("loss");
        long buyerId = buyerAccount();
        AssetDisposalPreview lossDisposal = confirmedDisposal(lossAssetId, "loss", new BigDecimal("140.00"), APR_30);
        AssetDisposalProceedsRequest lossRequest = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-013", taxCategory);
        FixedAssetPostingResult lossResult = workflow.postDisposal(ADMIN, ENTITY_ID, lossAssetId,
                lossDisposal.id(), lossRequest);
        AssetDisposalReceivable lossReceivable = receivables.assetDisposalReceivableForDisposal(
                ADMIN, ENTITY_ID, lossDisposal.id());

        assertEquals(new BigDecimal("140.00"), lossReceivable.netProceeds());
        assertEquals(new BigDecimal("28.00"), lossReceivable.taxAmount());
        assertEquals(new BigDecimal("168.00"), lossReceivable.grossAmount());
        assertDisposalJournal(lossResult, lossAssetId, lossDisposal.id(), APR_30, new BigDecimal("910.00"),
                new BigDecimal("100.00"), new BigDecimal("140.00"), BigDecimal.ZERO, new BigDecimal("50.00"));

        long zeroNbvAssetId = fullyDepreciatedDisposalAsset("zero-nbv");
        AssetDisposalPreview zeroNbvDisposal = confirmedDisposal(zeroNbvAssetId, "zero-nbv",
                new BigDecimal("350.00"));
        AssetDisposalProceedsRequest zeroNbvRequest = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-ZERO-NBV", taxCategory);
        FixedAssetPostingResult zeroNbvResult = workflow.postDisposal(ADMIN, ENTITY_ID, zeroNbvAssetId,
                zeroNbvDisposal.id(), zeroNbvRequest);
        AssetLedgerPosting zeroNbvEvidence = assets.ledgerPostings(ADMIN, ENTITY_ID, zeroNbvAssetId).stream()
                .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("0.00"), zeroNbvResult.amount());
        assertEquals(new BigDecimal("0.00"), zeroNbvEvidence.eventAmount());
        assertEquals(new BigDecimal("350.00"), zeroNbvEvidence.disposalFacts().gain());
        assertDisposalJournal(zeroNbvResult, zeroNbvAssetId, zeroNbvDisposal.id(), MAR_31,
                new BigDecimal("1200.00"), BigDecimal.ZERO, new BigDecimal("350.00"),
                new BigDecimal("350.00"), BigDecimal.ZERO);

        long zeroAssetId = disposalAsset("zero");
        AssetDisposalPreview zeroDisposal = confirmedDisposal(zeroAssetId, "zero", BigDecimal.ZERO);
        AssetDisposalProceedsRequest invalidRequest = new AssetDisposalProceedsRequest(buyerId,
                "SHOULD-NOT-BE-USED", taxCategory);
        assertThrows(IllegalArgumentException.class, () -> workflow.postDisposal(ADMIN, ENTITY_ID, zeroAssetId,
                zeroDisposal.id(), invalidRequest));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, zeroDisposal.id()));
        String zeroSourceReference = "ASSET:" + zeroAssetId + ":DISPOSAL:" + zeroDisposal.id();
        assertEquals(0, journalCount("FA-DISPOSAL", zeroSourceReference));

        FixedAssetPostingResult zeroResult = workflow.postDisposal(ADMIN, ENTITY_ID, zeroAssetId, zeroDisposal.id());
        assertEquals(0, zeroResult.invoiceId());
        assertEquals(0, zeroResult.apJournalId());
        assertEquals(new BigDecimal("300.00"), zeroResult.amount());
        assertFalse(zeroResult.apPostedByWorkflow());
        assertDisposalJournal(zeroResult, zeroAssetId, zeroDisposal.id(), MAR_31, new BigDecimal("900.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("300.00"));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, zeroDisposal.id()));
        assertEquals(zeroResult, workflow.postDisposal(ADMIN, ENTITY_ID, zeroAssetId, zeroDisposal.id()));
    }

    /** Failure after Assets writes rolls back both journals, the receivable, evidence and audit events. */
    @Test
    void failureAfterDisposalEvidenceRollsBackEveryOwnerAndAllowsRetry() {
        long assetId = disposalAsset("rollback");
        long buyerId = buyerAccount();
        AssetDisposalPreview disposal = confirmedDisposal(assetId, "rollback", new BigDecimal("350.00"));
        AssetDisposalProceedsRequest request = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-ROLLBACK", taxCategory);
        String sourceReference = "ASSET:" + assetId + ":DISPOSAL:" + disposal.id();
        int auditsBefore = auditCount();

        FixedAssetPostingTestApplication.failAfter("recordLedgerPosting");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request));
        assertEquals("Injected failure after recordLedgerPosting", failure.getMessage());
        FixedAssetPostingTestApplication.clearFault();

        assertEquals(0, journalCount("FA-DISPOSAL", sourceReference));
        assertEquals(0, journalCount("ASSET-DISPOSAL-AR", "D" + ENTITY_ID + "-" + disposal.id()));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, disposal.id()));
        assertEquals(4, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertEquals(auditsBefore, auditCount());

        FixedAssetPostingResult retried = workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request);
        assertEquals(1, journalCount("FA-DISPOSAL", sourceReference));
        assertEquals(1, journalCount("ASSET-DISPOSAL-AR", "D" + ENTITY_ID + "-" + disposal.id()));
        assertEquals(AssetLedgerStatus.DISPOSAL_POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertTrue(auditCount() > auditsBefore);
        assertEquals(0, retried.amount().compareTo(new BigDecimal("300.00")));
    }

    /** A closed disposal period rolls back the positive-proceeds invoice draft and every coupled write. */
    @Test
    void closedPeriodRejectsDisposalWithoutPartialReceivablesOrAssetsEffects() {
        long assetId = disposalAssetInYear("closed", 2025, "FC-CL-" + suffix);
        long buyerId = buyerAccount();
        AssetDisposalPreview disposal = confirmedDisposal(assetId, "closed", new BigDecimal("350.00"),
                LocalDate.of(2025, 3, 31));
        AssetDisposalProceedsRequest request = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-CLOSED", taxCategory);
        String sourceReference = "ASSET:" + assetId + ":DISPOSAL:" + disposal.id();
        long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals("FC-CL-" + suffix)).findFirst().orElseThrow().id();
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        int auditsBefore = auditCount();

        assertThrows(RuntimeException.class,
                () -> workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request));

        assertEquals(0, journalCount("FA-DISPOSAL", sourceReference));
        assertEquals(0, journalCount("ASSET-DISPOSAL-AR", "D" + ENTITY_ID + "-" + disposal.id()));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.assetDisposalReceivableForDisposal(ADMIN, ENTITY_ID, disposal.id()));
        assertEquals(4, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertEquals(auditsBefore, auditCount());
    }

    /** The entity lock serializes identical disposal calls into one receivable and one asset journal. */
    @Test
    void concurrentIdenticalDisposalRequestsReturnOneCommittedResult() throws Exception {
        long assetId = disposalAsset("concurrent");
        long buyerId = buyerAccount();
        AssetDisposalPreview disposal = confirmedDisposal(assetId, "concurrent", new BigDecimal("350.00"));
        AssetDisposalProceedsRequest request = new AssetDisposalProceedsRequest(buyerId,
                "SALE-" + suffix + "-CONCURRENT", taxCategory);
        String sourceReference = "ASSET:" + assetId + ":DISPOSAL:" + disposal.id();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<FixedAssetPostingResult>> futures = List.of(
                    executor.submit(() -> {
                        start.await();
                        return workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request);
                    }),
                    executor.submit(() -> {
                        start.await();
                        return workflow.postDisposal(ADMIN, ENTITY_ID, assetId, disposal.id(), request);
                    }));
            start.countDown();
            FixedAssetPostingResult first = futures.getFirst().get(60, TimeUnit.SECONDS);
            FixedAssetPostingResult second = futures.getLast().get(60, TimeUnit.SECONDS);

            assertEquals(first, second);
            assertEquals(1, journalCount("FA-DISPOSAL", sourceReference));
            assertEquals(1, journalCount("ASSET-DISPOSAL-AR", "D" + ENTITY_ID + "-" + disposal.id()));
            assertEquals(1, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).stream()
                    .filter(posting -> posting.eventType() == AssetLedgerPostingEventType.DISPOSAL).count());
        } finally {
            executor.shutdownNow();
        }
    }

    /** An exact retry replays the stored charge: no second journal, evidence or audit. */
    @Test
    void repeatedPostingReturnsTheSameChargeWithoutADoubleEntry() {
        long assetId = capitalizedAsset("B");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");
        FixedAssetChargeResult first = workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id());
        int audits = auditCount();

        assertEquals(first, workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()));

        assertEquals(1, journalCount("FA-DEPRECIATION", first.sourceReference()));
        assertEquals(2, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size());
        assertEquals(audits, auditCount());
        long otherAsset = capitalizedAsset("B2");
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postDepreciation(ADMIN, ENTITY_ID, otherAsset, preview.id()));
    }

    /** Concurrent identical requests commit one charge; both callers see the same result. */
    @Test
    void concurrentRequestsPostOnce() throws Exception {
        long assetId = capitalizedAsset("C");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<FixedAssetChargeResult>> futures = List.of(
                    executor.submit(() -> {
                        start.await();
                        return workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id());
                    }),
                    executor.submit(() -> {
                        start.await();
                        return workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id());
                    }));
            start.countDown();
            assertEquals(futures.get(0).get(60, TimeUnit.SECONDS), futures.get(1).get(60, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
        assertEquals(1, journalCount("FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:2026-01"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_fa_charge WHERE entity_id = ? "
                + "AND asset_id = ?", Integer.class, ENTITY_ID, assetId));
    }

    /** A pending preview, a viewer and a zero charge are rejected without a journal; approval then succeeds. */
    @Test
    void unapprovedPreviewIsRejectedAndLaterPosts() {
        long assetId = capitalizedAsset("D");
        DepreciationPreview pending = assets.previewDepreciation(ADMIN, ENTITY_ID, assetId, JAN_1, JAN_31,
                "pending-" + suffix);
        String reference = "ASSET:" + assetId + ":PERIOD:2026-01";

        assertThrows(IllegalStateException.class,
                () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, pending.id()));
        assertThrows(SecurityException.class,
                () -> workflow.postDepreciation(VIEWER, ENTITY_ID, assetId, pending.id()));
        assertThrows(SecurityException.class, () -> workflow.charge(VIEWER, ENTITY_ID, 1));
        assertThrows(IllegalArgumentException.class, () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, 0));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, Long.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> workflow.charge(ADMIN, ENTITY_ID, Long.MAX_VALUE));
        assertEquals(0, journalCount("FA-DEPRECIATION", reference));

        assets.approveDepreciationPreview(ADMIN, ENTITY_ID, pending.id());
        assertEquals(new BigDecimal("40.00"),
                workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, pending.id()).amount());
        assertEquals(1, journalCount("FA-DEPRECIATION", reference));
    }

    /** An asset without capitalization evidence cannot be charged, and nothing is left behind. */
    @Test
    void assetWithoutCapitalizationIsRejectedWithoutPartialPosting() {
        long assetId = asset(COST, "E");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");

        assertThrows(RuntimeException.class, () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()));

        assertEquals(0, journalCount("FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:2026-01"));
        assertTrue(assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).isEmpty());
        assertEquals(0, chargeRows(assetId));
    }

    /** A missing mapping rejects the whole command; once corrected, the retry posts exactly once. */
    @Test
    void missingMappingLeavesNoEffectAndCorrectedRetrySucceeds() {
        long assetId = capitalizedAsset("F");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");
        long contra = accounting.requireMappedAccount(ADMIN, ENTITY_ID, AccountRole.ACCUMULATED_DEPRECIATION).id();
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.ACCUMULATED_DEPRECIATION);
        try {
            assertThrows(IllegalArgumentException.class,
                    () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()));
            assertEquals(0, journalCount("FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:2026-01"));
            assertEquals(0, chargeRows(assetId));
        } finally {
            accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.ACCUMULATED_DEPRECIATION, contra);
        }
        assertEquals(new BigDecimal("40.00"),
                workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()).amount());
    }

    /** A failure after any owner write rolls back the journal, evidence, charge row and audit together. */
    @Test
    void failureAfterEachOwnerWriteRollsBackEverything() {
        long assetId = capitalizedAsset("G");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");
        String reference = "ASSET:" + assetId + ":PERIOD:2026-01";
        int audits = auditCount();
        for (String method : List.of("postBalanced", "recordLedgerPosting", "recordAuditEvent")) {
            FixedAssetPostingTestApplication.failAfter(method);
            assertThrows(IllegalStateException.class,
                    () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()), method);
            assertEquals(0, journalCount("FA-DEPRECIATION", reference), method);
            assertEquals(1, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size(), method);
            assertEquals(0, chargeRows(assetId), method);
            assertEquals(audits, auditCount(), method);
        }
        assertEquals(new BigDecimal("40.00"),
                workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()).amount());
        assertEquals(1, journalCount("FA-DEPRECIATION", reference));
    }

    /** A closed ledger period rejects the charge with no partial posting. */
    @Test
    void closedPeriodRejectsTheChargeWithoutPartialPosting() {
        String name = "FC-CL" + suffix;
        platform.createFiscalPeriod(ADMIN, ENTITY_ID, name, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 12, 31));
        long assetId = capitalizedAsset("H", LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 10));
        DepreciationPreview preview = approvedDepreciation(assetId, LocalDate.of(2024, 1, 1),
                LocalDate.of(2024, 1, 31), "jan24");
        long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals(name)).findFirst().orElseThrow().id();
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);

        assertThrows(RuntimeException.class, () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()));

        assertEquals(0, journalCount("FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:2024-01"));
        assertEquals(1, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size());
        assertEquals(0, chargeRows(assetId));
    }

    /** An approved preview with no charge (carrying value at the residual floor) posts nothing. */
    @Test
    void zeroChargeAtResidualPostsNothing() {
        long assetId = capitalizedAsset("I", COST, COST);
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "jan");
        assertEquals(0, preview.depreciationAmount().signum());

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id()));

        assertEquals(0, journalCount("FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:2026-01"));
        assertEquals(0, chargeRows(assetId));
    }

    /** Batch preview is read-only and distinguishes approval, zero-charge and missing-source boundaries. */
    @Test
    void batchPreviewIsReadOnlyAndReportsReadinessAndBoundaries() {
        long readyAsset = capitalizedAsset("JOB-PREVIEW-READY");
        DepreciationPreview ready = approvedDepreciation(readyAsset, JAN_1, JAN_31, "batch-ready");
        long pendingAsset = capitalizedAsset("JOB-PREVIEW-PENDING");
        DepreciationPreview pending = assets.previewDepreciation(ADMIN, ENTITY_ID, pendingAsset, JAN_1, JAN_31,
                "batch-pending-" + suffix);
        long zeroAsset = capitalizedAsset("JOB-PREVIEW-ZERO", COST, COST);
        DepreciationPreview zero = approvedDepreciation(zeroAsset, JAN_1, JAN_31, "batch-zero");
        List<FixedAssetDepreciationBatchItemRequest> requests = List.of(
                new FixedAssetDepreciationBatchItemRequest(pendingAsset, pending.id()),
                new FixedAssetDepreciationBatchItemRequest(zeroAsset, zero.id()),
                new FixedAssetDepreciationBatchItemRequest(readyAsset, ready.id()),
                new FixedAssetDepreciationBatchItemRequest(readyAsset, Long.MAX_VALUE));
        int jobsBefore = jobCount();
        int depreciationJournalsBefore = depreciationJournalCount();
        int auditsBefore = auditCount();

        FixedAssetDepreciationBatchPreview preview = depreciationJobs.previewBatch(ADMIN, ENTITY_ID, requests);

        assertEquals(4, preview.items().size());
        assertEquals(FixedAssetDepreciationBatchPreview.Readiness.READY, previewItem(preview, readyAsset, ready.id())
                .readiness());
        assertEquals(new BigDecimal("40.00"), previewItem(preview, readyAsset, ready.id()).amount());
        assertEquals(JAN_31, previewItem(preview, readyAsset, ready.id()).postingDate());
        assertEquals(FixedAssetDepreciationBatchPreview.Readiness.NOT_APPROVED,
                previewItem(preview, pendingAsset, pending.id()).readiness());
        assertEquals(FixedAssetDepreciationBatchPreview.Readiness.ZERO_CHARGE,
                previewItem(preview, zeroAsset, zero.id()).readiness());
        assertEquals(0, previewItem(preview, zeroAsset, zero.id()).amount().signum());
        FixedAssetDepreciationBatchPreview.Item missing = previewItem(preview, readyAsset, Long.MAX_VALUE);
        assertEquals(FixedAssetDepreciationBatchPreview.Readiness.NOT_FOUND, missing.readiness());
        assertNull(missing.amount());
        assertNull(missing.currency());
        assertNull(missing.postingDate());
        assertEquals(jobsBefore, jobCount());
        assertEquals(depreciationJournalsBefore, depreciationJournalCount());
        assertEquals(auditsBefore, auditCount());

        assertThrows(IllegalArgumentException.class, () -> depreciationJobs.previewBatch(ADMIN, ENTITY_ID, List.of()));
        assertThrows(IllegalArgumentException.class, () -> depreciationJobs.previewBatch(ADMIN, ENTITY_ID,
                List.of(requests.getFirst(), requests.getFirst())));
        List<FixedAssetDepreciationBatchItemRequest> tooMany = new ArrayList<>();
        for (long identifier = 1; identifier <= 101; identifier++) {
            tooMany.add(new FixedAssetDepreciationBatchItemRequest(identifier, identifier));
        }
        assertThrows(IllegalArgumentException.class, () -> depreciationJobs.previewBatch(ADMIN, ENTITY_ID, tooMany));
        assertThrows(IllegalArgumentException.class, () -> new FixedAssetDepreciationBatchItemRequest(0, 1));
    }

    /** Approved previews post once with exact charge evidence; same-key retries return the durable job unchanged. */
    @Test
    void batchPostsApprovedPreviewsOnceAndReplaysExactRequests() {
        long firstAsset = capitalizedAsset("JOB-POST-FIRST");
        DepreciationPreview firstPreview = approvedDepreciation(firstAsset, JAN_1, JAN_31, "batch-first");
        long secondAsset = capitalizedAsset("JOB-POST-SECOND");
        DepreciationPreview secondPreview = approvedDepreciation(secondAsset, JAN_1, JAN_31, "batch-second");
        List<FixedAssetDepreciationBatchItemRequest> requests = List.of(
                new FixedAssetDepreciationBatchItemRequest(secondAsset, secondPreview.id()),
                new FixedAssetDepreciationBatchItemRequest(firstAsset, firstPreview.id()));
        String requestKey = "FA-DEPR-" + suffix;
        int jobsBefore = jobCount();

        FixedAssetDepreciationJob job = depreciationJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests);

        assertEquals(FixedAssetDepreciationJob.State.COMPLETED, job.state());
        assertEquals(2, job.totalItems());
        assertEquals(2, job.postedItems());
        assertEquals(0, job.failedItems());
        assertEquals(Instant.parse("2026-06-15T10:00:00Z"), job.history().getFirst().occurredAt());
        assertEquals(firstAsset, job.items().getFirst().assetId());
        assertEquals(secondAsset, job.items().get(1).assetId());
        for (FixedAssetDepreciationJob.Item item : job.items()) {
            assertEquals(FixedAssetDepreciationJob.ItemState.POSTED, item.state());
            assertEquals(1, item.attempts());
            FixedAssetChargeResult charge = workflow.charge(ADMIN, ENTITY_ID, item.chargeId());
            assertEquals(item.assetId(), charge.assetId());
            assertEquals(item.previewId(), charge.previewId());
            assertEquals(charge.amount(), item.amount());
            assertEquals("EUR", item.currency());
            assertEquals(JAN_31, item.postingDate());
            assertEquals(charge.journalId(), item.journalId());
            assertEquals(charge.journalReference(), item.journalReference());
            assertEquals(charge.sourceReference(), item.sourceReference());
            assertEquals(charge.assetEvidenceId(), item.assetEvidenceId());
            assertEquals("FAD" + Long.toString(charge.id(), 36).toUpperCase(), item.journalReference());
            assertJournal(charge, AccountRole.DEPRECIATION_EXPENSE, AccountRole.ACCUMULATED_DEPRECIATION);
            assertEquals(1, journalCount("FA-DEPRECIATION", charge.sourceReference()));
        }
        assertEquals(1, historyEventCount(job, FixedAssetDepreciationJob.EventType.JOB_CREATED));
        assertEquals(1, historyEventCount(job, FixedAssetDepreciationJob.EventType.JOB_COMPLETED));
        assertEquals(2, historyEventCount(job, FixedAssetDepreciationJob.EventType.ITEM_POSTED));
        assertEquals(jobsBefore + 1, jobCount());

        assertEquals(job, depreciationJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests));
        assertThrows(IllegalArgumentException.class, () -> depreciationJobs.executeBatch(ADMIN, ENTITY_ID,
                requestKey, List.of(requests.getFirst())));
        assertEquals(1, jobCount() - jobsBefore);
        for (FixedAssetDepreciationJob.Item item : job.items()) {
            assertEquals(1, journalCount("FA-DEPRECIATION", item.sourceReference()));
        }
    }

    /** A partial file-H2 job survives reload and recovery retries only the failed item. */
    @Test
    void partialBatchSurvivesReloadAndRecoversOnlyFailedItems() {
        long failedAsset = capitalizedAsset("JOB-RECOVER-FAILED");
        DepreciationPreview failedPreview = approvedDepreciation(failedAsset, JAN_1, JAN_31, "recover-failed");
        long postedAsset = capitalizedAsset("JOB-RECOVER-POSTED");
        DepreciationPreview postedPreview = approvedDepreciation(postedAsset, JAN_1, JAN_31, "recover-posted");
        List<FixedAssetDepreciationBatchItemRequest> requests = List.of(
                new FixedAssetDepreciationBatchItemRequest(postedAsset, postedPreview.id()),
                new FixedAssetDepreciationBatchItemRequest(failedAsset, failedPreview.id()));
        String requestKey = "FA-DEPR-RECOVER-" + suffix;
        String failedSource = "ASSET:" + failedAsset + ":PERIOD:2026-01";
        String postedSource = "ASSET:" + postedAsset + ":PERIOD:2026-01";
        FixedAssetPostingTestApplication.failAfter("recordLedgerPosting");

        FixedAssetDepreciationJob partial = depreciationJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests);

        assertEquals(FixedAssetDepreciationJob.State.PARTIAL, partial.state());
        assertEquals(1, partial.postedItems());
        assertEquals(1, partial.failedItems());
        FixedAssetDepreciationJob.Item postedBefore = jobItem(partial, postedAsset, postedPreview.id());
        FixedAssetDepreciationJob.Item failedBefore = jobItem(partial, failedAsset, failedPreview.id());
        assertEquals(FixedAssetDepreciationJob.ItemState.POSTED, postedBefore.state());
        assertEquals(FixedAssetDepreciationJob.ItemState.FAILED, failedBefore.state());
        assertEquals(1, postedBefore.attempts());
        assertEquals(1, failedBefore.attempts());
        assertTrue(failedBefore.failureMessage().contains("recordLedgerPosting"), failedBefore.failureMessage());
        assertEquals(1, journalCount("FA-DEPRECIATION", postedSource));
        assertEquals(0, journalCount("FA-DEPRECIATION", failedSource));
        assertEquals(0, chargeRows(failedAsset));

        try (ConfigurableApplicationContext reloaded = reloadApplication()) {
            FixedAssetDepreciationJobService reloadedJobs = reloaded.getBean(FixedAssetDepreciationJobService.class);
            FixedAssetDepreciationJob persisted = reloadedJobs.job(ADMIN, ENTITY_ID, partial.id());
            assertEquals(partial, persisted);
            assertEquals(1, historyEventCount(persisted, FixedAssetDepreciationJob.EventType.ITEM_FAILED));

            FixedAssetDepreciationJob completed = reloadedJobs.recoverJob(ADMIN, ENTITY_ID, partial.id());

            assertEquals(FixedAssetDepreciationJob.State.COMPLETED, completed.state());
            assertEquals(2, completed.postedItems());
            assertEquals(0, completed.failedItems());
            assertEquals(1, jobItem(completed, postedAsset, postedPreview.id()).attempts());
            assertEquals(2, jobItem(completed, failedAsset, failedPreview.id()).attempts());
            assertEquals(1, historyEventCount(completed, FixedAssetDepreciationJob.EventType.JOB_RECOVERY_STARTED));
            assertEquals(1, historyEventCount(completed, FixedAssetDepreciationJob.EventType.ITEM_RECOVERY_STARTED));
            assertEquals(2, historyEventCount(completed, FixedAssetDepreciationJob.EventType.ITEM_POSTED));
            assertEquals(1, journalCount("FA-DEPRECIATION", postedSource));
            assertEquals(1, journalCount("FA-DEPRECIATION", failedSource));
            assertEquals(completed, reloadedJobs.recoverJob(ADMIN, ENTITY_ID, partial.id()));
            assertEquals(1, jobItem(reloadedJobs.job(ADMIN, ENTITY_ID, partial.id()), postedAsset,
                    postedPreview.id()).attempts());
        }
    }

    /** Concurrent exact requests create one job and one depreciation charge. */
    @Test
    void concurrentExactBatchRequestsCreateOneJobAndCharge() throws Exception {
        long assetId = capitalizedAsset("JOB-CONCURRENT");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "batch-concurrent");
        List<FixedAssetDepreciationBatchItemRequest> requests = List.of(
                new FixedAssetDepreciationBatchItemRequest(assetId, preview.id()));
        String requestKey = "FA-DEPR-CONCURRENT-" + suffix;
        int jobsBefore = jobCount();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<FixedAssetDepreciationJob> first = executor.submit(
                    () -> executeBatchAtGate(ready, start, requestKey, requests));
            Future<FixedAssetDepreciationJob> second = executor.submit(
                    () -> executeBatchAtGate(ready, start, requestKey, requests));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            FixedAssetDepreciationJob firstJob = first.get(60, TimeUnit.SECONDS);
            FixedAssetDepreciationJob secondJob = second.get(60, TimeUnit.SECONDS);
            assertEquals(firstJob.id(), secondJob.id());
            assertEquals(FixedAssetDepreciationJob.State.COMPLETED,
                    depreciationJobs.job(ADMIN, ENTITY_ID, firstJob.id()).state());
            assertEquals(jobsBefore + 1, jobCount());
            assertEquals(1, journalCount("FA-DEPRECIATION", "ASSET:" + assetId + ":PERIOD:2026-01"));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    /** Batch commands require an administrator and cannot reveal another entity's job or preview facts. */
    @Test
    void batchCommandsDenyViewersAndForeignEntities() {
        long assetId = capitalizedAsset("JOB-ISOLATE");
        DepreciationPreview preview = approvedDepreciation(assetId, JAN_1, JAN_31, "batch-isolate");
        List<FixedAssetDepreciationBatchItemRequest> requests = List.of(
                new FixedAssetDepreciationBatchItemRequest(assetId, preview.id()));
        FixedAssetDepreciationJob job = depreciationJobs.executeBatch(ADMIN, ENTITY_ID,
                "FA-DEPR-ISOLATE-" + suffix, requests);

        assertThrows(SecurityException.class, () -> depreciationJobs.previewBatch(VIEWER, ENTITY_ID, requests));
        assertThrows(SecurityException.class, () -> depreciationJobs.executeBatch(VIEWER, ENTITY_ID,
                "FA-DEPR-VIEWER-" + suffix, requests));
        assertThrows(SecurityException.class, () -> depreciationJobs.job(VIEWER, ENTITY_ID, job.id()));
        assertThrows(SecurityException.class, () -> depreciationJobs.recoverJob(VIEWER, ENTITY_ID, job.id()));

        String code = "FA-JOB-FOR-" + suffix;
        platform.createLegalEntity(ADMIN, code, "Fictional foreign job entity", "EUR");
        long foreignEntity = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
        assertThrows(IllegalArgumentException.class, () -> depreciationJobs.job(ADMIN, foreignEntity, job.id()));
        assertThrows(IllegalArgumentException.class, () -> depreciationJobs.recoverJob(ADMIN, foreignEntity, job.id()));
        FixedAssetDepreciationBatchPreview foreignPreview = depreciationJobs.previewBatch(ADMIN, foreignEntity,
                requests);
        assertEquals(FixedAssetDepreciationBatchPreview.Readiness.NOT_FOUND,
                foreignPreview.items().getFirst().readiness());
        assertNull(foreignPreview.items().getFirst().amount());
    }

    private FixedAssetDepreciationBatchPreview.Item previewItem(FixedAssetDepreciationBatchPreview preview,
                                                                 long assetId, long previewId) {
        return preview.items().stream().filter(item -> item.assetId() == assetId && item.previewId() == previewId)
                .findFirst().orElseThrow();
    }

    private FixedAssetDepreciationJob.Item jobItem(FixedAssetDepreciationJob job, long assetId, long previewId) {
        return job.items().stream().filter(item -> item.assetId() == assetId && item.previewId() == previewId)
                .findFirst().orElseThrow();
    }

    private long historyEventCount(FixedAssetDepreciationJob job, FixedAssetDepreciationJob.EventType eventType) {
        return job.history().stream().filter(entry -> entry.eventType() == eventType).count();
    }

    private int jobCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_fixed_asset_depreciation_job WHERE entity_id = ?",
                Integer.class, ENTITY_ID);
    }

    private int depreciationJournalCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                + "AND source_type = 'FA-DEPRECIATION' AND status = 'POSTED'", Integer.class, ENTITY_ID);
    }

    private FixedAssetDepreciationJob executeBatchAtGate(CountDownLatch ready, CountDownLatch start,
                                                         String requestKey,
                                                         List<FixedAssetDepreciationBatchItemRequest> requests) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out waiting to release concurrent depreciation batches.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting to execute a depreciation batch.", exception);
        }
        return depreciationJobs.executeBatch(ADMIN, ENTITY_ID, requestKey, requests);
    }

    private ConfigurableApplicationContext reloadApplication() {
        return new SpringApplicationBuilder(FixedAssetPostingTestApplication.class).web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl(), "spring.datasource.username=sa",
                        "spring.datasource.password=", "spring.flyway.locations=" + MIGRATIONS,
                        "spring.flyway.out-of-order=true", "spring.flyway.validate-on-migrate=true",
                        "spring.aop.proxy-target-class=false", "spring.main.banner-mode=off").run();
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("fixed-asset-charge").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    private void assertJournal(FixedAssetChargeResult charge, AccountRole debitRole, AccountRole creditRole) {
        JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, charge.journalId());
        assertEquals(charge.sourceType(), journal.sourceType());
        assertEquals(charge.sourceReference(), journal.sourceReference());
        assertEquals(charge.postingDate(), journal.journalDate());
        assertEquals(2, journal.lines().size());
        long debit = accounting.requireMappedAccount(ADMIN, ENTITY_ID, debitRole).id();
        long credit = accounting.requireMappedAccount(ADMIN, ENTITY_ID, creditRole).id();
        assertEquals(0, charge.amount().compareTo(journal.lines().stream()
                .filter(line -> line.accountId() == debit).findFirst().orElseThrow().debit()));
        assertEquals(0, charge.amount().compareTo(journal.lines().stream()
                .filter(line -> line.accountId() == credit).findFirst().orElseThrow().credit()));
        AssetLedgerPosting evidence = assets.ledgerPostings(ADMIN, ENTITY_ID, charge.assetId()).stream()
                .filter(posting -> posting.id() == charge.assetEvidenceId()).findFirst().orElseThrow();
        assertEquals(charge.id(), evidence.workflowPostingId());
        assertEquals(charge.journalId(), evidence.journalId());
    }

    /** Sums the credits this asset's evidence journals posted to the mapped accumulated account. */
    private BigDecimal accumulated(AccountRole role, long assetId) {
        long account = accounting.requireMappedAccount(ADMIN, ENTITY_ID, role).id();
        return jdbc.queryForObject("SELECT COALESCE(SUM(c.amount), 0) FROM workflow_fa_charge c "
                + "JOIN accounting_journal_line l ON l.journal_id = c.journal_id AND l.account_id = ? "
                + "WHERE c.entity_id = ? AND c.asset_id = ?", BigDecimal.class, account, ENTITY_ID, assetId)
                .setScale(2);
    }

    private DepreciationPreview approvedDepreciation(long assetId, LocalDate from, LocalDate to, String key) {
        DepreciationPreview preview = assets.previewDepreciation(ADMIN, ENTITY_ID, assetId, from, to,
                key + "-" + assetId);
        return assets.approveDepreciationPreview(ADMIN, ENTITY_ID, preview.id());
    }

    private void map(AccountRole role, AccountType type) {
        try {
            accounting.requireMappedAccount(ADMIN, ENTITY_ID, role);
        } catch (IllegalArgumentException unmapped) {
            long account = accounting.createAccount(ADMIN, ENTITY_ID, "FC-" + role.name().substring(0, 4)
                    + "-" + role.ordinal() + "-" + suffix, "Fictional " + role, type, null);
            accounting.mapAccount(ADMIN, ENTITY_ID, role, account);
        }
    }

    private long capitalizedAsset(String scenario) {
        return capitalizedAsset(scenario, COST, BigDecimal.ZERO);
    }

    private long capitalizedAsset(String scenario, BigDecimal cost, BigDecimal residual) {
        return capitalizedAsset(scenario, cost, residual, JAN_1, LocalDate.of(2026, 1, 5));
    }

    private long capitalizedAsset(String scenario, LocalDate acquiredOn, LocalDate invoiceDate) {
        return capitalizedAsset(scenario, COST, BigDecimal.ZERO, acquiredOn, invoiceDate);
    }

    private long capitalizedAsset(String scenario, BigDecimal cost, BigDecimal residual, LocalDate acquiredOn,
                                  LocalDate invoiceDate) {
        return capitalizedAsset(scenario, cost, residual, acquiredOn, invoiceDate, 60,
                DepreciationMethod.DECLINING_BALANCE);
    }

    private long capitalizedAsset(String scenario, BigDecimal cost, BigDecimal residual, LocalDate acquiredOn,
                                  LocalDate invoiceDate, int usefulLifeMonths, DepreciationMethod method) {
        long assetId = asset(cost, scenario, residual, acquiredOn, usefulLifeMonths, method);
        String reference = "FC-INV-" + suffix + "-" + scenario.toUpperCase(Locale.ROOT);
        long invoiceId = payables.createExpenseInvoice(ADMIN, ENTITY_ID, reference, reference + "-KEY", supplierId,
                invoiceDate, reference + "-SUP", "EUR", "Fictional equipment purchase",
                List.of(new ExpenseLineRequest("Fictional workshop press", cost, taxCategory)));
        payables.submitForApproval(ADMIN, ENTITY_ID, invoiceId, null);
        payables.approve(ADMIN, ENTITY_ID, invoiceId, "Approve charge fixture");
        workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId, invoiceId, 1, cost, invoiceDate, null);
        return assetId;
    }

    private long asset(BigDecimal cost, String scenario) {
        return asset(cost, scenario, BigDecimal.ZERO, JAN_1);
    }

    private long asset(BigDecimal cost, String scenario, BigDecimal residual, LocalDate acquiredOn) {
        return asset(cost, scenario, residual, acquiredOn, 60, DepreciationMethod.DECLINING_BALANCE);
    }

    private long asset(BigDecimal cost, String scenario, BigDecimal residual, LocalDate acquiredOn,
                       int usefulLifeMonths, DepreciationMethod method) {
        String code = suffix + "-" + scenario.toUpperCase(Locale.ROOT) + "-" + RUN.incrementAndGet();
        catalog.createFamily(ADMIN, ENTITY_ID, "FCF-" + code, "Fictional asset family");
        catalog.createCategory(ADMIN, ENTITY_ID, "FCC-" + code, "Fictional asset category", null);
        try {
            catalog.unit(ADMIN, ENTITY_ID, "EA");
        } catch (IllegalArgumentException missing) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, "FCS-" + code, "Fictional workshop press", "FCF-" + code,
                "FCC-" + code, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        long assetId = assets.registerAcquisition(ADMIN, ENTITY_ID, "FC-AST-" + code, skuId, null,
                "SUPPLIER-TEXT-" + code, acquiredOn, cost, residual, usefulLifeMonths, method,
                method == DepreciationMethod.DECLINING_BALANCE ? new BigDecimal("24") : null,
                null, "fc-asset-" + code);
        assets.activateAsset(ADMIN, ENTITY_ID, assetId, acquiredOn, "In service for charge tests");
        return assetId;
    }

    private long disposalAsset(String scenario) {
        return disposalAssetInYear(scenario, 2026, "FC-FY26");
    }

    private long disposalAssetInYear(String scenario, int year, String periodName) {
        LocalDate yearStart = LocalDate.of(year, 1, 1);
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals(periodName))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, periodName, yearStart, LocalDate.of(year, 12, 31));
        }
        long assetId = capitalizedAsset(scenario, new BigDecimal("1200.00"), BigDecimal.ZERO, yearStart,
                LocalDate.of(year, 1, 5), 4, DepreciationMethod.STRAIGHT_LINE);
        LocalDate[][] periods = {{yearStart, LocalDate.of(year, 1, 31)},
                {LocalDate.of(year, 2, 1), LocalDate.of(year, 2, 28)},
                {LocalDate.of(year, 3, 1), LocalDate.of(year, 3, 31)}};
        for (int index = 0; index < periods.length; index++) {
            DepreciationPreview preview = approvedDepreciation(assetId, periods[index][0], periods[index][1],
                    "disposal-" + scenario + "-" + index);
            assertEquals(new BigDecimal("300.00"), preview.depreciationAmount());
            workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id());
        }
        return assetId;
    }

    private long impairedDisposalAsset(String scenario) {
        long assetId = capitalizedAsset(scenario, new BigDecimal("1200.00"), BigDecimal.ZERO, JAN_1,
                LocalDate.of(2026, 1, 5), 5, DepreciationMethod.STRAIGHT_LINE);
        LocalDate[][] periods = {{JAN_1, JAN_31}, {FEB_1, FEB_28}, {MAR_1, MAR_31}};
        for (int index = 0; index < periods.length; index++) {
            DepreciationPreview preview = approvedDepreciation(assetId, periods[index][0], periods[index][1],
                    "impaired-disposal-" + scenario + "-" + index);
            assertEquals(new BigDecimal("240.00"), preview.depreciationAmount());
            workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id());
        }
        AssetImpairmentPreview impairment = assets.recordImpairment(ADMIN, ENTITY_ID, assetId, APR_1,
                new BigDecimal("100.00"), "FC-IMP-" + suffix + "-DISPOSAL", "Fictional disposal impairment",
                "FC-IMPAIRMENT-" + suffix + "-DISPOSAL");
        assets.approveImpairmentPreview(ADMIN, ENTITY_ID, impairment.id());
        workflow.postImpairment(ADMIN, ENTITY_ID, assetId, impairment.id());
        DepreciationPreview april = approvedDepreciation(assetId, APR_1, APR_30, "impaired-disposal-" + scenario);
        assertEquals(new BigDecimal("190.00"), april.depreciationAmount());
        workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, april.id());
        return assetId;
    }

    private long fullyDepreciatedDisposalAsset(String scenario) {
        long assetId = capitalizedAsset(scenario, new BigDecimal("1200.00"), BigDecimal.ZERO, JAN_1,
                LocalDate.of(2026, 1, 5), 3, DepreciationMethod.STRAIGHT_LINE);
        LocalDate[][] periods = {{JAN_1, JAN_31}, {FEB_1, FEB_28}, {MAR_1, MAR_31}};
        for (int index = 0; index < periods.length; index++) {
            DepreciationPreview preview = approvedDepreciation(assetId, periods[index][0], periods[index][1],
                    "zero-nbv-disposal-" + scenario + "-" + index);
            assertEquals(new BigDecimal("400.00"), preview.depreciationAmount());
            workflow.postDepreciation(ADMIN, ENTITY_ID, assetId, preview.id());
        }
        return assetId;
    }

    private AssetDisposalPreview confirmedDisposal(long assetId, String scenario, BigDecimal proceeds) {
        return confirmedDisposal(assetId, scenario, proceeds, MAR_31);
    }

    private AssetDisposalPreview confirmedDisposal(long assetId, String scenario, BigDecimal proceeds,
                                                    LocalDate effectiveOn) {
        var review = assets.reviewDisposal(ADMIN, ENTITY_ID, assetId, effectiveOn, proceeds);
        String reference = "FC-DSP-" + suffix + "-" + scenario.toUpperCase(Locale.ROOT);
        return assets.confirmDisposal(ADMIN, ENTITY_ID, assetId, effectiveOn, proceeds,
                reference, "Fictional disposal for Workflow test",
                "FC-DISPOSAL-" + suffix + "-" + scenario.toUpperCase(Locale.ROOT), review.revision());
    }

    private long buyerAccount() {
        return crm.createAccount(ADMIN, ENTITY_ID, "FC-BUY-" + suffix, "Disposal buyer " + suffix,
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, "FC-CUSTOMER-" + suffix, null);
    }

    private void assertDisposalJournal(FixedAssetPostingResult result, long assetId, long disposalId,
                                       LocalDate postingDate,
                                       BigDecimal depreciation, BigDecimal impairment, BigDecimal proceeds,
                                       BigDecimal gain, BigDecimal loss) {
        JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, result.reclassJournalId());
        assertEquals("FA-DISPOSAL", journal.sourceType());
        assertEquals("ASSET:" + assetId + ":DISPOSAL:" + disposalId, journal.sourceReference());
        assertEquals(postingDate, journal.journalDate());
        assertEquals("FAD" + Long.toString(result.id(), 36).toUpperCase(), journal.reference());
        BigDecimal netBookValue = new BigDecimal("1200.00").subtract(depreciation).subtract(impairment);
        assertEquals(0, result.amount().compareTo(netBookValue));
        assertJournalLine(journal, AccountRole.ACCUMULATED_DEPRECIATION, depreciation, BigDecimal.ZERO);
        assertJournalLine(journal, AccountRole.ACCUMULATED_IMPAIRMENT, impairment, BigDecimal.ZERO);
        assertJournalLine(journal, AccountRole.ASSET_DISPOSAL_CLEARING, proceeds, BigDecimal.ZERO);
        assertJournalLine(journal, AccountRole.ASSET_DISPOSAL_LOSS, loss, BigDecimal.ZERO);
        assertJournalLine(journal, AccountRole.FIXED_ASSET_COST, BigDecimal.ZERO, new BigDecimal("1200.00"));
        assertJournalLine(journal, AccountRole.ASSET_DISPOSAL_GAIN, BigDecimal.ZERO, gain);
        int expectedLines = (int) List.of(depreciation, impairment, proceeds, gain, loss,
                        new BigDecimal("1200.00")).stream().filter(amount -> amount.signum() > 0).count();
        assertEquals(expectedLines, journal.lines().size());
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits));
    }

    private void assertReceivableJournal(AssetDisposalReceivable receivable) {
        JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, receivable.journalId());
        assertEquals("ASSET-DISPOSAL-AR", journal.sourceType());
        assertEquals(receivable.reference(), journal.sourceReference());
        assertEquals(MAR_31, journal.journalDate());
        assertJournalLine(journal, AccountRole.ACCOUNTS_RECEIVABLE, receivable.grossAmount(), BigDecimal.ZERO);
        assertJournalLine(journal, AccountRole.ASSET_DISPOSAL_CLEARING, BigDecimal.ZERO, receivable.netProceeds());
        assertJournalLine(journal, AccountRole.OUTPUT_VAT, BigDecimal.ZERO, receivable.taxAmount());
        assertEquals(3, journal.lines().size());
    }

    private void assertJournalLine(JournalEntry journal, AccountRole role, BigDecimal debit, BigDecimal credit) {
        long accountId = accounting.requireMappedAccount(ADMIN, ENTITY_ID, role).id();
        List<JournalLine> lines = journal.lines().stream().filter(line -> line.accountId() == accountId).toList();
        if (debit.signum() == 0 && credit.signum() == 0) {
            assertTrue(lines.isEmpty(), role.name());
            return;
        }
        assertEquals(1, lines.size(), role.name());
        assertEquals(0, debit.compareTo(lines.getFirst().debit()), role.name());
        assertEquals(0, credit.compareTo(lines.getFirst().credit()), role.name());
    }

    private int chargeRows(long assetId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM workflow_fa_charge WHERE entity_id = ? AND asset_id = ?",
                Integer.class, ENTITY_ID, assetId);
    }

    private int journalCount(String sourceType, String sourceReference) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND source_type = ? "
                + "AND source_reference = ?", Integer.class, ENTITY_ID, sourceType, sourceReference);
    }

    private int auditCount() {
        return platform.audit(ADMIN).size();
    }
}
