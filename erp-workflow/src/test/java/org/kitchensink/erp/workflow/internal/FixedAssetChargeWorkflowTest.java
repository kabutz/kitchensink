// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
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
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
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
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies the approved depreciation and impairment charges of KS-19-011 against real Payables, Accounting, Assets and
 * Workflow: the decision #29 examples 010 and 011 and the EUR 2,000 at 24% scenario (40; then 100 and 37.20).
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
    @Autowired private FixedAssetPostingWorkflowService workflow;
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

    /** Creates an open 2026 year, a supplier, a tax and the five asset account mappings. */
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
        long assetId = asset(cost, scenario, residual, acquiredOn);
        String reference = "FC-INV-" + suffix + "-" + scenario;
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
        String code = suffix + "-" + scenario + "-" + RUN.incrementAndGet();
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
                "SUPPLIER-TEXT-" + code, acquiredOn, cost, residual, 60, DepreciationMethod.DECLINING_BALANCE,
                new BigDecimal("24"), null, "fc-asset-" + code);
        assets.activateAsset(ADMIN, ENTITY_ID, assetId, acquiredOn, "In service for charge tests");
        return assetId;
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
