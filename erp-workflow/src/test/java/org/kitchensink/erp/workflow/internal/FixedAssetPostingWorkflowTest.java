// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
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
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.assets.api.AssetLedgerPosting;
import org.kitchensink.erp.assets.api.AssetLedgerStatus;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.workflow.api.FixedAssetPostingResult;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies decision #29 examples 008, 009 and 015–017 with real Payables, Accounting, Assets and Workflow. */
@SpringBootTest(classes = FixedAssetPostingTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class FixedAssetPostingWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate INVOICE_DATE = LocalDate.of(2026, 6, 10);
    private static final LocalDate RECLASS_DATE = LocalDate.of(2026, 6, 15);
    private static final BigDecimal NET = new BigDecimal("1200.00");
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
                + temporaryDirectory.resolve("fixed-asset-posting").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates an open 2026 year, a supplier, a 20% exclusive tax and a FIXED_ASSET_COST mapping. */
    @BeforeEach
    void setUpFixture() {
        FixedAssetPostingTestApplication.clearFault();
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("FA-FY26"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "FA-FY26", LocalDate.of(2026, 1, 1),
                    LocalDate.of(2026, 12, 31));
            payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100000.00"));
        }
        mapFixedAssetCost();
        supplierId = crm.createAccount(ADMIN, ENTITY_ID, "FA-SUP-" + suffix, "Fixed-asset supplier " + suffix,
                AccountType.ORGANIZATION, null, null, "FA-VENDOR-" + suffix);
        taxCategory = "FATAX" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Fixed-asset tax " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
    }

    /** Never leaves an armed fault for another test. */
    @AfterEach
    void disarmFault() {
        FixedAssetPostingTestApplication.clearFault();
    }

    /** Example 008: Workflow posts the approved invoice once, then reclassifies its net line into the asset. */
    @Test
    void approvedInvoiceIsPostedOnceAndCapitalizedAtomically() {
        long invoiceId = approvedInvoice("A", NET);
        long assetId = asset(NET);
        int audits = auditCount();

        FixedAssetPostingResult result = workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId, invoiceId, 1,
                new BigDecimal("1200"), INVOICE_DATE, null);

        PayableInvoice invoice = payables.invoice(ADMIN, ENTITY_ID, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
        assertEquals(new BigDecimal("1440.00"), invoice.openBalance());
        assertEquals(invoice.journalId(), result.apJournalId());
        assertTrue(result.apPostedByWorkflow());
        assertEquals(1, journalCount("SUPPLIER-EXPENSE", invoice.reference()));
        assertEquals("AP:" + invoiceId + ":LINE:1:ASSET:" + assetId, result.sourceReference());
        assertEquals("FA-CAPITALIZATION", result.sourceType());
        assertEquals(NET, result.amount());
        assertEquals("EUR", result.currency());
        assertEquals(INVOICE_DATE, result.postingDate());
        assertEquals("FAC" + Long.toString(result.id(), 36).toUpperCase(), result.reclassJournalReference());
        assertReclassJournal(result, NET);

        AssetLedgerPosting evidence = assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).getFirst();
        assertEquals(result.assetEvidenceId(), evidence.id());
        assertEquals(result.id(), evidence.workflowPostingId());
        assertEquals(result.reclassJournalId(), evidence.journalId());
        assertEquals(AssetLedgerStatus.POSTED, assets.asset(ADMIN, ENTITY_ID, assetId).ledgerStatus());
        assertEquals(NET, allocated(invoiceId, 1));
        assertTrue(auditCount() > audits);
        assertEquals(1, platform.audit(ADMIN).stream().filter(entry -> entry.description()
                .startsWith("Workflow capitalized 1200.00 EUR from AP invoice " + invoice.reference())).count());
        assertEquals(result, workflow.posting(ADMIN, ENTITY_ID, result.id()));

        // An exact retry replays the stored result without a second AP, reclassification, evidence or audit.
        int auditsAfter = auditCount();
        assertEquals(result, workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId, invoiceId, 1,
                new BigDecimal("1200.00"), INVOICE_DATE, "  "));
        assertEquals(1, journalCount("SUPPLIER-EXPENSE", invoice.reference()));
        assertEquals(1, journalCount("FA-CAPITALIZATION", result.sourceReference()));
        assertEquals(1, assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).size());
        assertEquals(auditsAfter, auditCount());
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 1, NET, RECLASS_DATE, "Changed date"));
    }

    /** Example 009 and a direct-post race lost by Workflow: an already posted invoice is only reclassified. */
    @Test
    void postedInvoiceIsReclassifiedWithoutSecondApPosting() {
        long invoiceId = approvedInvoice("B", NET);
        payables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        PayableInvoice posted = payables.invoice(ADMIN, ENTITY_ID, invoiceId);
        long assetId = asset(NET);

        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 1, NET, RECLASS_DATE, null));
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 1, NET, INVOICE_DATE.minusDays(1), "Before invoice"));
        FixedAssetPostingResult result = workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId, invoiceId, 1,
                NET, RECLASS_DATE, "Recognized as equipment after review");

        assertFalse(result.apPostedByWorkflow());
        assertEquals(posted.journalId(), result.apJournalId());
        assertEquals("Recognized as equipment after review", result.reason());
        assertEquals(1, journalCount("SUPPLIER-EXPENSE", posted.reference()));
        assertEquals(posted.openBalance(), payables.invoice(ADMIN, ENTITY_ID, invoiceId).openBalance());
        assertReclassJournal(result, NET);
    }

    /** Examples 015 and 016: a line funds several assets exactly to its net, never a cent beyond it. */
    @Test
    void lineCapacityIsSharedExactlyAcrossAssets() {
        long invoiceId = approvedInvoice("C", NET);
        payables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        long assetA = asset(new BigDecimal("750.00"));
        long assetB = asset(new BigDecimal("450.00"));
        long overAsset = asset(new BigDecimal("450.01"));

        workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetA, invoiceId, 1, new BigDecimal("750.00"),
                RECLASS_DATE, "Split A");
        int journals = journalCount("FA-CAPITALIZATION", null);
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                overAsset, invoiceId, 1, new BigDecimal("450.01"), RECLASS_DATE, "Over by one cent"));
        assertEquals(new BigDecimal("750.00"), allocated(invoiceId, 1));
        assertEquals(journals, journalCount("FA-CAPITALIZATION", null));
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, ENTITY_ID, overAsset).ledgerStatus());

        workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetB, invoiceId, 1, new BigDecimal("450.00"),
                RECLASS_DATE, "Split B");
        assertEquals(NET, allocated(invoiceId, 1));

        long secondInvoice = approvedInvoice("C2", NET);
        payables.postInvoice(ADMIN, ENTITY_ID, secondInvoice);
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetA, secondInvoice, 1, new BigDecimal("750.00"), RECLASS_DATE, "Same asset twice"));
        assertEquals(new BigDecimal("0.00"), allocated(secondInvoice, 1));
    }

    /** Example 017: concurrent allocations serialize on the entity and line locks; only one can fit. */
    @Test
    void concurrentAllocationsNeverExceedTheLine() throws Exception {
        long invoiceId = approvedInvoice("D", NET);
        payables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        long assetA = asset(new BigDecimal("700.00"));
        long assetB = asset(new BigDecimal("300.00"));
        long assetC = asset(new BigDecimal("201.00"));
        FixedAssetPostingResult first = workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetA, invoiceId, 1,
                new BigDecimal("700.00"), RECLASS_DATE, "Concurrent A");

        ExecutorService executor = Executors.newFixedThreadPool(3);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Object>> futures = new ArrayList<>();
            for (Map.Entry<Long, String> request : Map.of(assetB, "300.00", assetC, "201.00").entrySet()) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        return workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, request.getKey(), invoiceId, 1,
                                new BigDecimal(request.getValue()), RECLASS_DATE, "Concurrent");
                    } catch (IllegalArgumentException rejected) {
                        return rejected;
                    }
                }));
            }
            futures.add(executor.submit(() -> {
                start.await();
                return workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetA, invoiceId, 1,
                        new BigDecimal("700.00"), RECLASS_DATE, "Concurrent A");
            }));
            start.countDown();
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get(60, TimeUnit.SECONDS));
            }
            assertEquals(first, outcomes.get(2));
            long committed = outcomes.subList(0, 2).stream().filter(FixedAssetPostingResult.class::isInstance).count();
            assertEquals(1, committed);
        } finally {
            executor.shutdownNow();
        }
        BigDecimal total = allocated(invoiceId, 1);
        assertTrue(total.equals(new BigDecimal("1000.00")) || total.equals(new BigDecimal("901.00")), total::toString);
        assertEquals(total, sumStoredAllocations(invoiceId));
    }

    /** A failure after any owner write rolls back AP posting, journal, evidence, capacity and audit together. */
    @Test
    void failureAfterEachOwnerWriteRollsBackEverything() {
        long invoiceId = approvedInvoice("E", NET);
        long assetId = asset(NET);
        String reference = payables.invoice(ADMIN, ENTITY_ID, invoiceId).reference();
        int audits = auditCount();
        for (String method : List.of("postInvoice", "postBalanced", "recordLedgerPosting", "recordAuditEvent")) {
            FixedAssetPostingTestApplication.failAfter(method);
            assertThrows(IllegalStateException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                    assetId, invoiceId, 1, NET, INVOICE_DATE, null), method);
            assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(ADMIN, ENTITY_ID, invoiceId).status(),
                    method);
            assertEquals(0, journalCount("SUPPLIER-EXPENSE", reference), method);
            assertEquals(0, journalCount("FA-CAPITALIZATION", "AP:" + invoiceId + ":LINE:1:ASSET:" + assetId),
                    method);
            assertTrue(assets.ledgerPostings(ADMIN, ENTITY_ID, assetId).isEmpty(), method);
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_fa_line_capacity "
                    + "WHERE entity_id = ? AND invoice_id = ?", Integer.class, ENTITY_ID, invoiceId), method);
            assertEquals(audits, auditCount(), method);
        }
        FixedAssetPostingResult retried = workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId, invoiceId, 1,
                NET, INVOICE_DATE, null);
        assertTrue(retried.apPostedByWorkflow());
        assertEquals(NET, allocated(invoiceId, 1));
    }

    /** A missing mapping or closed period rejects the whole command; fixing the configuration lets a retry pass. */
    @Test
    void configurationAndPeriodFailuresLeaveNoEffectAndCanBeRetried() {
        long invoiceId = approvedInvoice("F", NET);
        long assetId = asset(NET);
        long fixedAssetAccount = accounting.requireMappedAccount(ADMIN, ENTITY_ID, AccountRole.FIXED_ASSET_COST).id();
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.FIXED_ASSET_COST);
        try {
            assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                    assetId, invoiceId, 1, NET, INVOICE_DATE, null));
            assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(ADMIN, ENTITY_ID, invoiceId).status());
        } finally {
            accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.FIXED_ASSET_COST, fixedAssetAccount);
        }
        assertTrue(workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, assetId, invoiceId, 1, NET, INVOICE_DATE,
                null).apPostedByWorkflow());

        String closedName = "FA-CL" + suffix;
        LocalDate closedStart = LocalDate.of(2025, 1, 1);
        platform.createFiscalPeriod(ADMIN, ENTITY_ID, closedName, closedStart, closedStart.withMonth(12).withDayOfMonth(31));
        long postedInvoice = approvedInvoice("F2", NET, closedStart.withMonth(3));
        payables.postInvoice(ADMIN, ENTITY_ID, postedInvoice);
        long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals(closedName)).findFirst().orElseThrow().id();
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        long secondAsset = asset(NET);
        assertThrows(RuntimeException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, secondAsset,
                postedInvoice, 1, NET, closedStart.withMonth(6), "Closed period"));
        assertEquals(new BigDecimal("0.00"), allocated(postedInvoice, 1));
        assertEquals(AssetLedgerStatus.NOT_POSTED, assets.asset(ADMIN, ENTITY_ID, secondAsset).ledgerStatus());
        assertEquals(RECLASS_DATE, workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID, secondAsset, postedInvoice, 1,
                NET, RECLASS_DATE, "Current open period").postingDate());
    }

    /** Viewers, wrong amounts and lines that do not exist are rejected before any write. */
    @Test
    void rejectsUnauthorizedAndInvalidRequestsBeforeWriting() {
        long invoiceId = approvedInvoice("G", NET);
        long assetId = asset(NET);
        assertThrows(SecurityException.class, () -> workflow.capitalizeApExpenseLine(VIEWER, ENTITY_ID, assetId,
                invoiceId, 1, NET, INVOICE_DATE, null));
        assertThrows(SecurityException.class, () -> workflow.posting(VIEWER, ENTITY_ID, 1));
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 1, new BigDecimal("1199.99"), INVOICE_DATE, null));
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 1, new BigDecimal("1200.001"), INVOICE_DATE, null));
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 2, NET, INVOICE_DATE, null));
        assertThrows(IllegalArgumentException.class, () -> workflow.capitalizeApExpenseLine(ADMIN, ENTITY_ID,
                assetId, invoiceId, 1, NET, RECLASS_DATE, null));
        assertThrows(IllegalArgumentException.class, () -> workflow.posting(ADMIN, ENTITY_ID, Long.MAX_VALUE));
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(ADMIN, ENTITY_ID, invoiceId).status());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM workflow_fa_line_capacity "
                + "WHERE entity_id = ? AND invoice_id = ?", Integer.class, ENTITY_ID, invoiceId));
    }

    private void assertReclassJournal(FixedAssetPostingResult result, BigDecimal amount) {
        JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, result.reclassJournalId());
        assertEquals("FA-CAPITALIZATION", journal.sourceType());
        assertEquals(result.sourceReference(), journal.sourceReference());
        assertEquals(result.postingDate(), journal.journalDate());
        long fixedAssetCost = accounting.requireMappedAccount(ADMIN, ENTITY_ID, AccountRole.FIXED_ASSET_COST).id();
        long expense = accounting.requireMappedAccount(ADMIN, ENTITY_ID, AccountRole.EXPENSE).id();
        assertEquals(2, journal.lines().size());
        JournalLine debit = journal.lines().stream().filter(line -> line.accountId() == fixedAssetCost)
                .findFirst().orElseThrow();
        JournalLine credit = journal.lines().stream().filter(line -> line.accountId() == expense)
                .findFirst().orElseThrow();
        assertEquals(0, amount.compareTo(debit.debit()));
        assertEquals(0, amount.compareTo(credit.credit()));
    }

    private void mapFixedAssetCost() {
        try {
            accounting.requireMappedAccount(ADMIN, ENTITY_ID, AccountRole.FIXED_ASSET_COST);
        } catch (IllegalArgumentException unmapped) {
            long account = accounting.createAccount(ADMIN, ENTITY_ID, "FA-COST-" + suffix, "Fictional equipment cost",
                    org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
            accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.FIXED_ASSET_COST, account);
        }
    }

    private long approvedInvoice(String scenario, BigDecimal net) {
        return approvedInvoice(scenario, net, INVOICE_DATE);
    }

    private long approvedInvoice(String scenario, BigDecimal net, LocalDate invoiceDate) {
        String reference = "FA-INV-" + suffix + "-" + scenario;
        long invoiceId = payables.createExpenseInvoice(ADMIN, ENTITY_ID, reference, reference + "-KEY", supplierId,
                invoiceDate, reference + "-SUP", "EUR", "Fictional equipment purchase",
                List.of(new ExpenseLineRequest("Fictional workshop press", net, taxCategory)));
        payables.submitForApproval(ADMIN, ENTITY_ID, invoiceId, null);
        payables.approve(ADMIN, ENTITY_ID, invoiceId, "Approve fixed-asset fixture");
        return invoiceId;
    }

    private long asset(BigDecimal cost) {
        String code = suffix + "-" + RUN.incrementAndGet();
        catalog.createFamily(ADMIN, ENTITY_ID, "FAF-" + code, "Fictional asset family");
        catalog.createCategory(ADMIN, ENTITY_ID, "FAC-" + code, "Fictional asset category", null);
        try {
            catalog.unit(ADMIN, ENTITY_ID, "EA");
        } catch (IllegalArgumentException missing) {
            catalog.createUnit(ADMIN, ENTITY_ID, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, "FAS-" + code, "Fictional workshop press", "FAF-" + code,
                "FAC-" + code, "EA", TrackingPolicy.BULK, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, "", Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return assets.registerAcquisition(ADMIN, ENTITY_ID, "FA-AST-" + code, skuId, null, "SUPPLIER-TEXT-" + code,
                LocalDate.of(2026, 6, 1), cost, BigDecimal.ZERO, 60, DepreciationMethod.STRAIGHT_LINE, null, null,
                "fa-asset-" + code);
    }

    private BigDecimal allocated(long invoiceId, int line) {
        return jdbc.query("SELECT allocated_amount FROM workflow_fa_line_capacity "
                        + "WHERE entity_id = ? AND invoice_id = ? AND line_number = ?",
                (rs, row) -> rs.getBigDecimal(1), ENTITY_ID, invoiceId, line).stream().findFirst()
                .orElse(new BigDecimal("0.00"));
    }

    private BigDecimal sumStoredAllocations(long invoiceId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) FROM workflow_fa_capitalization "
                + "WHERE entity_id = ? AND invoice_id = ?", BigDecimal.class, ENTITY_ID, invoiceId);
    }

    private int journalCount(String sourceType, String sourceReference) {
        return sourceReference == null
                ? jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND source_type = ?",
                        Integer.class, ENTITY_ID, sourceType)
                : jdbc.queryForObject("SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND source_type = ? "
                        + "AND source_reference = ?", Integer.class, ENTITY_ID, sourceType, sourceReference);
    }

    private int auditCount() {
        return platform.audit(ADMIN).size();
    }
}
