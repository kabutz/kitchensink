// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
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
import org.kitchensink.erp.payables.api.PayableCreditNote;
import org.kitchensink.erp.payables.api.PayableCreditStatus;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayableReturnCreditLineRequest;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnResult;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.SupplierReturn;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingResult;
import org.kitchensink.erp.workflow.api.PurchaseReceiptPostingWorkflowService;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingResult;
import org.kitchensink.erp.workflow.api.SupplierReturnPostingWorkflowService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** Real-owner regression tests for Procurement receipt, Inventory and accrual-journal coordination. */
@SpringBootTest(classes = CheckoutWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class PurchaseReceiptPostingWorkflowTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final String SOURCE_TYPE = "PROCUREMENT-RECEIPT";
    private static final String WORKFLOW_LOCATION = "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/quotations/db/migration,"
            + "classpath:META-INF/kitchensink/sales/db/migration,"
            + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/subscriptions/db/migration," + WORKFLOW_LOCATION;
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private ProcurementService procurement;
    @MockitoSpyBean private InventoryService inventory;
    @MockitoSpyBean private AccountingService accounting;
    @Autowired private PayablesService payables;
    @Autowired private PricingService pricing;
    @Autowired private PurchaseReceiptPostingWorkflowService workflow;
    @Autowired private SupplierReturnPostingWorkflowService supplierReturnWorkflow;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private String periodName;
    private LocalDate date;
    private Actor approver;
    private long supplierId;
    private long mainBinId;
    private long alternateBinId;
    private long inventoryAccountId;
    private long accrualAccountId;
    private long payableAccountId;
    private long inputVatAccountId;
    private long varianceAccountId;
    private String taxCategory;
    private long periodId;

    private record SupplierReturnSource(long skuId, long purchaseOrderId, long receiptId,
                                        PurchaseReceiptPostingResult receiptPosting, long invoiceId,
                                        PayableInvoice invoice) {}
    private record SupplierReturnCase(long supplierReturnId, long creditNoteId, LocalDate returnedOn,
                                      BigDecimal quantity, String reason, String creditReference) {}

    /** Configures an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", PurchaseReceiptPostingWorkflowTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates the entity, date, supplier, storage and role-mapped ledger fixture. */
    @BeforeEach
    void setUp() {
        CheckoutWorkflowTestApplication.clearFault();
        int fixtureNumber = NEXT_FIXTURE.incrementAndGet();
        suffix = Integer.toString(fixtureNumber);
        int year = 2040 + fixtureNumber;
        date = LocalDate.of(year, 6, 15);
        periodName = "PR-FY-" + suffix;
        platform.createFiscalPeriod(ADMIN, ENTITY_ID, periodName, LocalDate.of(year, 1, 1),
                LocalDate.of(year, 12, 31));
        periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals(periodName)).findFirst().orElseThrow().id();
        String approverId = "pr-approver-" + suffix;
        platform.createLocalPersona(ADMIN, approverId, "Receipt approver " + suffix, Actor.Role.ADMIN);
        approver = platform.localActor(approverId);
        supplierId = crm.createAccount(ADMIN, ENTITY_ID, "PR-SUP-" + suffix, "Receipt supplier " + suffix,
                org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null, null, "PR-VENDOR-" + suffix);
        ensureUnit("EA", "Each", BigDecimal.ONE);
        ensureUnit("PACK", "Pack", new BigDecimal("6"));
        long warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, "PR-WH-" + suffix,
                "Receipt warehouse " + suffix, null);
        mainBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "PR-BIN-" + suffix,
                "Receipt bin " + suffix);
        alternateBinId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, "PR-ALT-" + suffix,
                "Alternate receipt bin " + suffix);
        inventoryAccountId = accounting.createAccount(ADMIN, ENTITY_ID, "PR-INV-" + suffix,
                "Receipt inventory " + suffix, AccountType.ASSET, null);
        accrualAccountId = accounting.createAccount(ADMIN, ENTITY_ID, "PR-ACC-" + suffix,
                "Receipt accrual " + suffix, AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.INVENTORY, inventoryAccountId);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.RECEIPT_ACCRUAL, accrualAccountId);
        payableAccountId = accounting.createAccount(ADMIN, ENTITY_ID, "PR-AP-" + suffix,
                "Supplier return AP " + suffix, AccountType.LIABILITY, null);
        inputVatAccountId = accounting.createAccount(ADMIN, ENTITY_ID, "PR-VAT-" + suffix,
                "Supplier return input VAT " + suffix, AccountType.ASSET, null);
        varianceAccountId = accounting.createAccount(ADMIN, ENTITY_ID, "PR-EXP-" + suffix,
                "Supplier return variance " + suffix, AccountType.EXPENSE, null);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.ACCOUNTS_PAYABLE, payableAccountId);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.INPUT_VAT, inputVatAccountId);
        accounting.mapAccount(ADMIN, ENTITY_ID, AccountRole.EXPENSE, varianceAccountId);
        payables.configure(ADMIN, ENTITY_ID, BigDecimal.ZERO, new BigDecimal("100.00"),
                new BigDecimal("10000.00"));
        taxCategory = "PR-ZERO-" + suffix;
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Supplier-return zero tax " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, BigDecimal.ZERO, false,
                LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
    }

    /** Never leaves the audit fault injector armed for another test. */
    @AfterEach
    void clearFault() {
        CheckoutWorkflowTestApplication.clearFault();
    }

    /** Partial receipts retain their receipt-time prices across an amendment and post exact accrual values. */
    @Test
    void postsFourAtTenAndSixAtTwelveAsSeparateReceiptAccruals() {
        long skuId = createSku("AMEND", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("AMEND", skuId, new BigDecimal("10"), "EA", new BigDecimal("10.00"), "EUR");
        long firstReceiptId = recordReceipt("AMEND-4", orderId, new BigDecimal("4"), "EA", "", "");

        PurchaseReceiptPostingResult first = workflow.postReceipt(ADMIN, ENTITY_ID, firstReceiptId, mainBinId);

        assertDecimal(new BigDecimal("40.00"), first.lines().getFirst().sourceExtension());
        assertMovement(first, skuId, new BigDecimal("4.000000"), new BigDecimal("10.000000"),
                new BigDecimal("40.00"));
        assertJournal(first, new BigDecimal("40.00"));

        procurement.amendPurchaseOrderLine(ADMIN, ENTITY_ID, orderId, 1, new BigDecimal("10"),
                new BigDecimal("12.00"), "Amend only the outstanding six units");
        long secondReceiptId = recordReceipt("AMEND-6", orderId, new BigDecimal("6"), "EA", "", "");
        PurchaseReceiptPostingResult second = workflow.postReceipt(ADMIN, ENTITY_ID, secondReceiptId, mainBinId);

        assertDecimal(new BigDecimal("72.00"), second.lines().getFirst().sourceExtension());
        assertMovement(second, skuId, new BigDecimal("6.000000"), new BigDecimal("12.000000"),
                new BigDecimal("72.00"));
        assertJournal(second, new BigDecimal("72.00"));
        assertDecimal(new BigDecimal("112.00"), first.lines().getFirst().sourceExtension()
                .add(second.lines().getFirst().sourceExtension()));
        assertEquals(2, journalCountForReceipt(firstReceiptId) + journalCountForReceipt(secondReceiptId));
    }

    /** Return-linked credits follow the original receipt layer's cumulative cent allocation and replay exactly. */
    @Test
    void postsPartialReturnsWithCumulativeCentConservation() {
        SupplierReturnSource source = postedSupplierInvoice("CENT", new BigDecimal("4"), "EA",
                new BigDecimal("0.0025"), new BigDecimal("0.00625"), TrackingPolicy.BULK, "");
        assertDecimal(new BigDecimal("0.01"), source.receiptPosting().lines().getFirst().sourceExtension());
        assertDecimal(new BigDecimal("0.03"), source.invoice().netAmount());
        List<BigDecimal> expectedLayerValues = List.of(BigDecimal.ZERO, new BigDecimal("0.01"), BigDecimal.ZERO);
        List<SupplierReturnPostingResult> results = new java.util.ArrayList<>();

        for (int index = 0; index < expectedLayerValues.size(); index++) {
            SupplierReturnCase returned = returnAndCredit(source, "CENT-" + index, BigDecimal.ONE,
                    date.plusDays(index + 1), date.plusDays(index + 1));
            SupplierReturnPostingResult result = supplierReturnWorkflow.postSupplierReturnAndCredit(
                    ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId());
            assertEquals(source.receiptPosting().destinationBinId(), result.sourceBinId());
            assertDecimal(expectedLayerValues.get(index), result.inventoryValueRemoved());
            assertDecimal(BigDecimal.ONE, result.baseQuantity());
            assertEquals(1, result.allocations().size());
            assertTrue(result.allocations().getFirst().sourceLayerId() > 0);
            assertDecimal(expectedLayerValues.get(index), result.allocations().getFirst().extendedCost());
            if (expectedLayerValues.get(index).signum() == 0) {
                assertNull(result.returnJournalId());
            } else {
                assertNotNull(result.returnJournalId());
                JournalEntry returnJournal = accounting.journal(ADMIN, ENTITY_ID, result.returnJournalId());
                assertEquals("PROC-SUPPLIER-RETURN", returnJournal.sourceType());
                assertEquals(Long.toString(returned.supplierReturnId()), returnJournal.sourceReference());
                assertEquals(returned.returnedOn(), returnJournal.journalDate());
                assertEquals(2, returnJournal.lines().size());
            }
            PayableCreditNote postedCredit = payables.creditNote(ADMIN, ENTITY_ID, returned.creditNoteId());
            assertEquals(PayableCreditStatus.POSTED, postedCredit.status());
            assertNotNull(postedCredit.journalId());
            assertDecimal(new BigDecimal("0.01"), postedCredit.netAmount());
            assertDecimal(expectedLayerValues.get(index), postedCredit.lines().getFirst().receiptSourceAccrualAmount());
            assertTrue(procurement.supplierReturn(ADMIN, ENTITY_ID, returned.supplierReturnId()).financiallyPosted());

            InventorySupplierReturnResult inventoryResult = inventory.issueSupplierReturn(ADMIN, ENTITY_ID,
                    returned.supplierReturnId(), source.receiptPosting().inventoryReceiptId(),
                    source.receiptPosting().lines().getFirst().inventoryReceiptLineNumber(), result.baseQuantity(),
                    List.of(), returned.returnedOn(), returned.reason());
            assertEquals(result.inventoryMovementId(), inventoryResult.movementId());
            assertEquals(result.inventoryValueRemoved(), inventoryResult.extendedCost());
            assertEquals(1, inventoryResult.allocations().size());
            assertEquals(result.allocations().getFirst().sourceLayerId(),
                    inventoryResult.allocations().getFirst().sourceLayerId());
            assertDecimal(BigDecimal.ONE, result.allocations().getFirst().quantity());
            assertEquals(result, supplierReturnWorkflow.postSupplierReturnAndCredit(
                    ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId()));
            assertEquals(result, supplierReturnWorkflow.supplierReturnPostingResult(
                    ADMIN, ENTITY_ID, returned.supplierReturnId()));
            results.add(result);
        }

        assertDecimal(BigDecimal.ZERO, payables.invoice(ADMIN, ENTITY_ID, source.invoiceId()).openBalance());
        for (SupplierReturnPostingResult result : results) {
            assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM workflow_supplier_return_posting "
                    + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, result.supplierReturnId()));
            assertEquals(result.allocations().size(), count(jdbc,
                    "SELECT COUNT(*) FROM workflow_supplier_return_posting_allocation "
                            + "WHERE entity_id = ? AND supplier_return_id = ?",
                    ENTITY_ID, result.supplierReturnId()));
        }
        assertEquals(1, results.stream().filter(result -> result.returnJournalId() != null).count());
        assertEquals(3, results.stream().filter(result -> result.creditJournalId() > 0).count());
        var trialBalance = accounting.trialBalance(ADMIN, ENTITY_ID, date.plusDays(3));
        BigDecimal debits = trialBalance.stream().map(row -> row.debitTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = trialBalance.stream().map(row -> row.creditTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertDecimal(BigDecimal.ZERO, debits.subtract(credits));
    }

    /** Serialized return movements retain the source serial and consume its exact original FIFO identity. */
    @Test
    void postsOneSerialReturnAgainstItsReceiptLayer() {
        String serial = "PRSERIAL-" + suffix;
        SupplierReturnSource source = postedSupplierInvoice("SERIAL", BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), new BigDecimal("10.00"), TrackingPolicy.SERIAL, serial);
        SupplierReturnCase returned = returnAndCredit(source, "SERIAL", BigDecimal.ONE,
                date.plusDays(1), date.plusDays(1));

        SupplierReturnPostingResult result = supplierReturnWorkflow.postSupplierReturnAndCredit(
                ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId());
        assertEquals(serial, result.allocations().getFirst().serialCode());

        var sourceReceiptLine = inventory.receipt(ADMIN, ENTITY_ID,
                source.receiptPosting().inventoryReceiptId()).lines().getFirst();
        InventorySupplierReturnResult inventoryResult = inventory.issueSupplierReturn(ADMIN, ENTITY_ID,
                returned.supplierReturnId(), source.receiptPosting().inventoryReceiptId(),
                source.receiptPosting().lines().getFirst().inventoryReceiptLineNumber(), result.baseQuantity(),
                sourceReceiptLine.serialNumbers(), returned.returnedOn(), returned.reason());
        assertEquals(serial, inventoryResult.allocations().getFirst().serialCode());
        var movement = inventory.movement(ADMIN, ENTITY_ID, result.inventoryMovementId());
        assertEquals(serial, movement.lines().getFirst().serialCode());
        assertTrue(procurement.supplierReturn(ADMIN, ENTITY_ID, returned.supplierReturnId()).financiallyPosted());
    }

    /** Concurrent identical requests serialize on the entity and produce one movement, credit and mapping. */
    @Test
    void concurrentSupplierReturnRetryPersistsOnePosting() throws Exception {
        SupplierReturnSource source = postedSupplierInvoice("CONCURRENT", BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), new BigDecimal("10.00"), TrackingPolicy.BULK, "");
        SupplierReturnCase returned = returnAndCredit(source, "CONCURRENT", BigDecimal.ONE,
                date.plusDays(1), date.plusDays(1));
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent return start timed out.");
                return supplierReturnWorkflow.postSupplierReturnAndCredit(
                        ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId());
            });
            var second = executor.submit(() -> {
                ready.countDown();
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent return start timed out.");
                return supplierReturnWorkflow.postSupplierReturnAndCredit(
                        ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId());
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertEquals(first.get(15, TimeUnit.SECONDS), second.get(15, TimeUnit.SECONDS));
        }
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM workflow_supplier_return_posting "
                + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, returned.supplierReturnId()));
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM inventory_supplier_return "
                + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, returned.supplierReturnId()));
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM payables_credit_note WHERE entity_id = ? AND id = ? "
                + "AND status = 'POSTED'", ENTITY_ID, returned.creditNoteId()));
    }

    /** PACK source amounts convert to base-unit quantity and per-base-unit Inventory cost without repricing. */
    @Test
    void convertsPackQuantityAndCostToCatalogBaseUnits() {
        long skuId = createSku("PACK", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("PACK", skuId, new BigDecimal("2"), "PACK", new BigDecimal("12.00"), "EUR");
        long receiptId = recordReceipt("PACK", orderId, new BigDecimal("2"), "PACK", "", "");

        PurchaseReceiptPostingResult result = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);

        assertDecimal(new BigDecimal("12.000000"), result.lines().getFirst().baseQuantity());
        assertDecimal(new BigDecimal("2.000000"), result.lines().getFirst().unitCost());
        assertDecimal(new BigDecimal("24.00"), result.lines().getFirst().sourceExtension());
        assertMovement(result, skuId, new BigDecimal("12.000000"), new BigDecimal("2.000000"),
                new BigDecimal("24.00"));
        assertJournal(result, new BigDecimal("24.00"));
    }

    /** A zero-valued available snapshot records stock without inventing a zero-amount journal. */
    @Test
    void recordsExplicitZeroValuationWithoutCreatingAZeroJournal() {
        long skuId = createSku("ZERO", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("ZERO", skuId, BigDecimal.ONE, "EA", BigDecimal.ZERO, "EUR");
        long receiptId = recordReceipt("ZERO", orderId, BigDecimal.ONE, "EA", "", "");

        PurchaseReceiptPostingResult result = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);

        assertDecimal(BigDecimal.ZERO, result.lines().getFirst().sourceExtension());
        assertDecimal(BigDecimal.ZERO, result.lines().getFirst().unitCost());
        assertNull(result.lines().getFirst().journalId());
        assertMovement(result, skuId, BigDecimal.ONE.setScale(6), BigDecimal.ZERO.setScale(6), BigDecimal.ZERO);
        assertEquals(0, journalCountForReceipt(receiptId));
        assertEquals(result, workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
    }

    /** A receipt containing several source lines has one independently keyed journal per positive line. */
    @Test
    void postsOneAccrualJournalForEachReceiptLine() {
        long firstSku = createSku("MULTI-A", "EA", TrackingPolicy.BULK);
        long secondSku = createSku("MULTI-B", "EA", TrackingPolicy.BULK);
        long orderId = procurement.createPurchaseOrder(ADMIN, ENTITY_ID, "PRPO" + suffix + "MULTI",
                supplierId, "EUR", date, List.of(
                        new PurchaseOrderLineRequest(firstSku, BigDecimal.ONE, "EA", new BigDecimal("10.00"),
                                "First receipt line"),
                        new PurchaseOrderLineRequest(secondSku, BigDecimal.ONE, "EA", new BigDecimal("20.00"),
                                "Second receipt line")));
        procurement.submitPurchaseOrder(ADMIN, ENTITY_ID, orderId);
        procurement.approvePurchaseOrder(approver, ENTITY_ID, orderId, "Approve multi-line receipt");
        procurement.acknowledgePurchaseOrder(ADMIN, ENTITY_ID, orderId, "ACK-" + suffix + "MULTI", date);
        long receiptId = procurement.recordReceipt(ADMIN, ENTITY_ID, orderId, "PRSRC" + suffix + "MULTI",
                "PRDEL" + suffix + "MULTI", date, List.of(
                        new PurchaseReceiptLineRequest(1, BigDecimal.ONE, "EA", "", ""),
                        new PurchaseReceiptLineRequest(2, BigDecimal.ONE, "EA", "", "")));

        PurchaseReceiptPostingResult result = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);

        assertEquals(2, result.lines().size());
        assertEquals(1, result.lines().get(0).procurementReceiptLineNumber());
        assertEquals(1, result.lines().get(0).inventoryMovementLineNumber());
        assertEquals(2, result.lines().get(1).procurementReceiptLineNumber());
        assertEquals(2, result.lines().get(1).inventoryMovementLineNumber());
        assertJournal(result, 0, new BigDecimal("10.00"));
        assertJournal(result, 1, new BigDecimal("20.00"));
        assertNotEquals(result.lines().get(0).journalId(), result.lines().get(1).journalId());
        assertEquals(2, journalCountForReceipt(receiptId));
    }

    /** Quantity and Inventory precision failures occur before any physical receipt draft is created. */
    @Test
    void rejectsInexactQuantityAndUnrepresentableUnitCostBeforeDraft() {
        String caseUnit = "CASE" + suffix;
        ensureUnit(caseUnit, "Three each", new BigDecimal("3"));
        long caseSku = createSku("CASE", caseUnit, TrackingPolicy.BULK);
        long caseOrder = approvedOrder("CASE", caseSku, BigDecimal.ONE, "EA", new BigDecimal("1.00"), "EUR");
        long inexactReceipt = recordReceipt("INEXACT", caseOrder, BigDecimal.ONE, "EA", "", "");

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, inexactReceipt, mainBinId));
        assertNoEffects(inexactReceipt);

        String hugeUnit = "HUGE" + suffix;
        ensureUnit(hugeUnit, "Twenty thousand each", new BigDecimal("20000"));
        long eachSku = createSku("PRECISION", "EA", TrackingPolicy.BULK);
        long hugeOrder = approvedOrder("PRECISION", eachSku, BigDecimal.ONE, hugeUnit,
                new BigDecimal("0.01"), "EUR");
        long overPreciseReceipt = recordReceipt("OVERPRECISION", hugeOrder, BigDecimal.ONE, hugeUnit, "", "");

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, overPreciseReceipt, mainBinId));
        assertNoEffects(overPreciseReceipt);

        long residualSku = createSku("RESIDUAL", "EA", TrackingPolicy.BULK);
        long residualOrder = approvedOrder("RESIDUAL", residualSku, new BigDecimal("3"), "EA",
                new BigDecimal("0.3333"), "EUR");
        long residualReceipt = recordReceipt("RESIDUAL", residualOrder, new BigDecimal("3"), "EA", "", "");
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, residualReceipt, mainBinId));
        assertNoEffects(residualReceipt);
    }

    /** SERIAL output accepts one valid source serial and refuses a serialized quantity above one base unit. */
    @Test
    void serialReceiptRequiresOneBaseUnitAndOneSupplierSerial() {
        long skuId = createSku("SERIAL", "EA", TrackingPolicy.SERIAL);
        long orderId = approvedOrder("SERIAL", skuId, BigDecimal.ONE, "EA", new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("SERIAL-OK", orderId, BigDecimal.ONE, "EA", "", "SER-" + suffix);

        PurchaseReceiptPostingResult result = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);

        assertEquals("SER-" + suffix, inventory.movement(ADMIN, ENTITY_ID, result.inventoryMovementId())
                .lines().getFirst().serialCode());
        assertJournal(result, new BigDecimal("10.00"));

        long invalidOrder = approvedOrder("SERIAL-MULTI", skuId, new BigDecimal("6"), "EA",
                new BigDecimal("10.00"), "EUR");
        long invalidReceipt = recordReceipt("SERIAL-MULTI", invalidOrder, new BigDecimal("1"), "EA", "",
                "SER-MULTI-" + suffix);
        jdbc.update("UPDATE procurement_receipt_line SET quantity = ?, source_extension = ? "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 1",
                new BigDecimal("2"), new BigDecimal("20.00"), ENTITY_ID, invalidReceipt);

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, invalidReceipt, mainBinId));
        assertNoEffects(invalidReceipt);
    }

    /** HELD foreign-currency and legacy UNAVAILABLE snapshots are rejected without substituting a value. */
    @Test
    void rejectsHeldAndUnavailableValuationWithoutEffects() {
        long skuId = createSku("HELD", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("HELD", skuId, BigDecimal.ONE, "EA", new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("HELD", orderId, BigDecimal.ONE, "EA", "", "");
        jdbc.update("UPDATE procurement_receipt_line SET valuation_status = 'HELD', source_currency = 'USD' "
                + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 1", ENTITY_ID, receiptId);

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);

        jdbc.update("UPDATE procurement_receipt_line SET valuation_status = 'UNAVAILABLE', source_currency = NULL, "
                        + "source_unit_price = NULL, source_extension = NULL "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 1",
                ENTITY_ID, receiptId);
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);
    }

    /** Platform-period and mapped-account failures occur before any inventory posting. */
    @Test
    void rejectsClosedPlatformPeriodWithoutEffects() {
        long skuId = createSku("PLATFORM-CLOSE", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("PLATFORM-CLOSE", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("PLATFORM-CLOSE", orderId, BigDecimal.ONE, "EA", "", "");
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);
    }

    /** A missing ledger role fails before Inventory creates a receipt draft. */
    @Test
    void missingLedgerRoleMappingRejectsBeforeInventory() {
        long skuId = createSku("UNMAPPED", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("UNMAPPED", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long openReceipt = recordReceipt("UNMAPPED", orderId, BigDecimal.ONE, "EA", "", "");
        accounting.clearAccountMapping(ADMIN, ENTITY_ID, AccountRole.INVENTORY);

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, openReceipt, mainBinId));
        assertNoEffects(openReceipt);
    }

    /** An Accounting close overlay rejects and rolls back an already-created Inventory movement. */
    @Test
    void accountingCloseRollsBackInventoryDraftAndMovement() {
        long skuId = createSku("ACCOUNTING-CLOSE", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("ACCOUNTING-CLOSE", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("ACCOUNTING-CLOSE", orderId, BigDecimal.ONE, "EA", "", "");
        accounting.closePeriod(ADMIN, ENTITY_ID, periodId, "Close before receipt accrual posting");

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);
    }

    /** A failure after Inventory creates its draft rolls the draft back with no mapping or journal. */
    @Test
    void draftCreationFailureRollsBackTheDraft() {
        long skuId = createSku("FAIL-DRAFT", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("FAIL-DRAFT", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("FAIL-DRAFT", orderId, BigDecimal.ONE, "EA", "", "");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("Injected failure after Inventory draft creation.");
        }).when(inventory).createReceipt(eq(ADMIN), eq(ENTITY_ID), anyString(), eq(mainBinId), eq(date),
                anyString(), anyList());

        assertThrows(IllegalStateException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);
        assertEquals("RECORDED", procurement.receipt(ADMIN, ENTITY_ID, receiptId).status());
    }

    /** A failure after Inventory posts the movement rolls back the draft and physical stock changes. */
    @Test
    void movementPostingFailureRollsBackTheMovement() {
        long skuId = createSku("FAIL-MOVEMENT", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("FAIL-MOVEMENT", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("FAIL-MOVEMENT", orderId, BigDecimal.ONE, "EA", "", "");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("Injected failure after Inventory movement posting.");
        }).when(inventory).postReceipt(eq(ADMIN), eq(ENTITY_ID), org.mockito.ArgumentMatchers.anyLong());

        assertThrows(IllegalStateException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);
    }

    /** A failure after Accounting posts its journal rolls every participant back to the recorded source receipt. */
    @Test
    void journalPostingFailureRollsBackInventoryAndWorkflowLinks() {
        long skuId = createSku("FAIL-JOURNAL", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("FAIL-JOURNAL", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("FAIL-JOURNAL", orderId, BigDecimal.ONE, "EA", "", "");
        doAnswer(invocation -> {
            invocation.callRealMethod();
            throw new IllegalStateException("Injected failure after Accounting journal posting.");
        }).when(accounting).postBalanced(eq(ADMIN), eq(ENTITY_ID), anyString(), anyString(), anyString(),
                eq(date), anyString(), anyList());

        assertThrows(IllegalStateException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
        assertNoEffects(receiptId);
    }

    /** A matching Inventory reference is a collision, never permission to adopt an unrelated draft. */
    @Test
    void refusesToAdoptAnUnrelatedInventoryDraftWithTheDeterministicReference() {
        long skuId = createSku("COLLISION", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("COLLISION", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("COLLISION", orderId, BigDecimal.ONE, "EA", "", "");
        String reference = inventoryReference(receiptId);
        long unrelatedDraft = inventory.createReceipt(ADMIN, ENTITY_ID, reference, mainBinId, date,
                "Unrelated draft with a matching reference",
                List.of(new StockItemRequest(skuId, BigDecimal.ONE, "EA", new BigDecimal("10.00"),
                        null, null, List.of(), "Unrelated source")));

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));

        assertEquals(unrelatedDraft, inventory.receipt(ADMIN, ENTITY_ID, unrelatedDraft).id());
        assertEquals(0, movementCount(reference));
        assertEquals(0, journalCountForReceipt(receiptId));
        assertEquals(0, workflowMappingCount(receiptId));
    }

    /** A new context returns durable links after close, while a changed destination conflicts. */
    @Test
    void exactRetrySurvivesContextReloadAndChangedBinConflicts() {
        long skuId = createSku("RESTART", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("RESTART", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("RESTART", orderId, BigDecimal.ONE, "EA", "", "");
        PurchaseReceiptPostingResult original = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);

        try (ConfigurableApplicationContext restarted = application(databaseUrl())) {
            PurchaseReceiptPostingWorkflowService reloaded = restarted.getBean(PurchaseReceiptPostingWorkflowService.class);
            assertEquals(original, reloaded.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));
            assertThrows(IllegalArgumentException.class,
                    () -> reloaded.postReceipt(ADMIN, ENTITY_ID, receiptId, alternateBinId));
            JdbcTemplate reloadedJdbc = restarted.getBean(JdbcTemplate.class);
            assertEquals(1, count(reloadedJdbc, "SELECT COUNT(*) FROM workflow_purchase_receipt_posting "
                    + "WHERE entity_id = ? AND procurement_receipt_id = ?", ENTITY_ID, receiptId));
        }

        assertEquals(1, receiptCount(inventoryReference(receiptId)));
        assertEquals(1, movementCount(inventoryReference(receiptId)));
        assertEquals(1, journalCountForReceipt(receiptId));
    }


    /** Reversed receipt-accrual or AP-invoice journals reject the credit before Inventory can move stock. */
    @Test
    void refusesReturnsWhoseReceiptOrInvoiceJournalWasReversed() {
        SupplierReturnSource receiptReversedSource = postedSupplierInvoice("REVERSE-RECEIPT", BigDecimal.ONE,
                "EA", new BigDecimal("0.01"), new BigDecimal("0.01"), TrackingPolicy.BULK, "");
        SupplierReturnCase receiptReversed = returnAndCredit(receiptReversedSource, "REVERSE-RECEIPT",
                BigDecimal.ONE, date.plusDays(1), date.plusDays(1));
        accounting.reverseJournal(ADMIN, ENTITY_ID,
                receiptReversedSource.receiptPosting().lines().getFirst().journalId(),
                "PR-REV-RCPT-" + suffix, date.plusDays(2), "Fixture receipt accrual reversal");

        assertThrows(IllegalArgumentException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                ADMIN, ENTITY_ID, receiptReversed.supplierReturnId(), receiptReversed.creditNoteId()));
        assertNoSupplierReturnEffects(receiptReversedSource, receiptReversed);

        SupplierReturnSource invoiceReversedSource = postedSupplierInvoice("REVERSE-INVOICE", BigDecimal.ONE,
                "EA", new BigDecimal("0.01"), new BigDecimal("0.01"), TrackingPolicy.BULK, "");
        SupplierReturnCase invoiceReversed = returnAndCredit(invoiceReversedSource, "REVERSE-INVOICE",
                BigDecimal.ONE, date.plusDays(1), date.plusDays(1));
        accounting.reverseJournal(ADMIN, ENTITY_ID, invoiceReversedSource.invoice().journalId(),
                "PR-REV-INV-" + suffix, date.plusDays(2), "Fixture AP invoice reversal");

        assertThrows(IllegalArgumentException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                ADMIN, ENTITY_ID, invoiceReversed.supplierReturnId(), invoiceReversed.creditNoteId()));
        assertNoSupplierReturnEffects(invoiceReversedSource, invoiceReversed);
    }

    /** An injected failure after the final audit event rolls back Inventory, both journals, Payables and Procurement. */
    @Test
    void auditFailureRollsBackEverySupplierReturnParticipant() {
        SupplierReturnSource source = postedSupplierInvoice("AUDIT-ROLLBACK", BigDecimal.ONE,
                "EA", new BigDecimal("0.01"), new BigDecimal("0.01"), TrackingPolicy.BULK, "");
        SupplierReturnCase returned = returnAndCredit(source, "AUDIT-ROLLBACK", BigDecimal.ONE,
                date.plusDays(1), date.plusDays(1));
        String audit = "Workflow posted supplier return "
                + procurement.supplierReturn(ADMIN, ENTITY_ID, returned.supplierReturnId()).reference()
                + " and Payables credit " + returned.creditReference() + " with Inventory value 0.01.";
        CheckoutWorkflowTestApplication.failAfterAudit(audit);
        try {
            assertThrows(IllegalStateException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                    ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId()));
        } finally {
            CheckoutWorkflowTestApplication.clearFault();
        }

        assertNoSupplierReturnEffects(source, returned);
    }

    /** A closed credit fiscal period fails before Inventory, AP or Workflow effects are committed. */
    @Test
    void closedCreditPeriodRejectsSupplierReturnBeforePhysicalAndFinancialEffects() {
        SupplierReturnSource source = postedSupplierInvoice("CLOSED-PERIOD", BigDecimal.ONE,
                "EA", new BigDecimal("0.01"), new BigDecimal("0.01"), TrackingPolicy.BULK, "");
        LocalDate closedDate = date.plusDays(1);
        SupplierReturnCase returned = returnAndCredit(source, "CLOSED-PERIOD", BigDecimal.ONE,
                closedDate, closedDate);
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);

        assertThrows(IllegalArgumentException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId()));
        assertNoSupplierReturnEffects(source, returned);
    }

    /** A zero-cent receipt line has no accrual journal and cannot be returned through the linked-credit workflow. */
    @Test
    void zeroValuedReceiptWithoutAccrualJournalFailsClosedBeforeInventory() {
        SupplierReturnSource source = postedSupplierInvoice("ZERO-SOURCE", BigDecimal.ONE,
                "EA", new BigDecimal("0.0001"), new BigDecimal("0.01"), TrackingPolicy.BULK, "");
        assertDecimal(BigDecimal.ZERO, source.receiptPosting().lines().getFirst().sourceExtension());
        assertNull(source.receiptPosting().lines().getFirst().journalId());
        SupplierReturnCase returned = returnAndCredit(source, "ZERO-SOURCE", BigDecimal.ONE,
                date.plusDays(1), date.plusDays(1));
        assertNull(payables.creditNote(ADMIN, ENTITY_ID, returned.creditNoteId())
                .lines().getFirst().receiptAccrualJournalId());

        assertThrows(IllegalArgumentException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                ADMIN, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId()));

        assertNoSupplierReturnEffects(source, returned);
    }

    /** Workflow write/read operations are administrator-only and cannot cross entity boundaries. */
    @Test
    void deniesViewerAndForeignEntitySupplierReturnAccess() {
        SupplierReturnSource source = postedSupplierInvoice("ACCESS", BigDecimal.ONE,
                "EA", new BigDecimal("0.01"), new BigDecimal("0.01"), TrackingPolicy.BULK, "");
        SupplierReturnCase returned = returnAndCredit(source, "ACCESS", BigDecimal.ONE,
                date.plusDays(1), date.plusDays(1));
        String otherCode = "PR-OTHER-" + suffix;
        platform.createLegalEntity(ADMIN, otherCode, "Other supplier return entity " + suffix, "EUR");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(otherCode)).findFirst().orElseThrow().id();

        assertThrows(SecurityException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                VIEWER, ENTITY_ID, returned.supplierReturnId(), returned.creditNoteId()));
        assertThrows(SecurityException.class, () -> supplierReturnWorkflow.supplierReturnPostingResult(
                VIEWER, ENTITY_ID, returned.supplierReturnId()));
        assertThrows(IllegalArgumentException.class, () -> supplierReturnWorkflow.postSupplierReturnAndCredit(
                ADMIN, otherEntityId, returned.supplierReturnId(), returned.creditNoteId()));
        assertThrows(IllegalArgumentException.class, () -> supplierReturnWorkflow.supplierReturnPostingResult(
                ADMIN, otherEntityId, returned.supplierReturnId()));
        assertNoSupplierReturnEffects(source, returned);
    }

    /** A changed authoritative source amount conflicts with an existing posting instead of creating new effects. */
    @Test
    void changedSourceAmountConflictsWithPersistedRequestHash() {
        long skuId = createSku("AMOUNT-CONFLICT", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("AMOUNT-CONFLICT", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("AMOUNT-CONFLICT", orderId, BigDecimal.ONE, "EA", "", "");
        PurchaseReceiptPostingResult original = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);
        jdbc.update("UPDATE procurement_receipt_line SET source_extension = ? "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 1",
                new BigDecimal("11.00"), ENTITY_ID, receiptId);

        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId));

        assertEquals(1, receiptCount(inventoryReference(receiptId)));
        assertEquals(1, movementCount(inventoryReference(receiptId)));
        assertEquals(1, journalCountForReceipt(receiptId));
        assertEquals(original.inventoryMovementId(), jdbc.queryForObject("SELECT inventory_movement_id "
                + "FROM workflow_purchase_receipt_posting WHERE entity_id = ? AND procurement_receipt_id = ?",
                Long.class, ENTITY_ID, receiptId));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, alternateBinId));
    }

    /** Concurrent exact requests serialize on the entity and produce one receipt, movement, and journal. */
    @Test
    void concurrentExactRequestsConvergeOnOnePosting() throws Exception {
        long skuId = createSku("CONCURRENT", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("CONCURRENT", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("CONCURRENT", orderId, BigDecimal.ONE, "EA", "", "");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var task = (java.util.concurrent.Callable<PurchaseReceiptPostingResult>) () -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);
            };
            var first = executor.submit(task);
            var second = executor.submit(task);
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            PurchaseReceiptPostingResult firstResult = first.get(20, TimeUnit.SECONDS);
            assertEquals(firstResult, second.get(20, TimeUnit.SECONDS));
        }

        assertEquals(1, receiptCount(inventoryReference(receiptId)));
        assertEquals(1, movementCount(inventoryReference(receiptId)));
        assertEquals(1, journalCountForReceipt(receiptId));
        assertEquals(1, workflowMappingCount(receiptId));
    }

    /** VIEWER and foreign-entity attempts fail without physical or ledger effects. */
    @Test
    void deniesViewerAndForeignEntityRequests() {
        long skuId = createSku("ACCESS", "EA", TrackingPolicy.BULK);
        long orderId = approvedOrder("ACCESS", skuId, BigDecimal.ONE, "EA",
                new BigDecimal("10.00"), "EUR");
        long receiptId = recordReceipt("ACCESS", orderId, BigDecimal.ONE, "EA", "", "");
        platform.createLegalEntity(ADMIN, "PR-FOREIGN-" + suffix, "Foreign receipt entity " + suffix, "EUR");
        long foreignEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("PR-FOREIGN-" + suffix)).findFirst().orElseThrow().id();

        assertThrows(SecurityException.class,
                () -> workflow.postReceipt(VIEWER, ENTITY_ID, receiptId, mainBinId));
        assertThrows(IllegalArgumentException.class,
                () -> workflow.postReceipt(ADMIN, foreignEntityId, receiptId, mainBinId));
        assertNoEffects(receiptId);
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ?", foreignEntityId));
    }

    private long createSku(String label, String baseUnit, TrackingPolicy trackingPolicy) {
        String family = "PRF" + suffix + label;
        String category = "PRC" + suffix + label;
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Receipt family " + label);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Receipt category " + label, null);
        long skuId = catalog.createProduct(ADMIN, ENTITY_ID, "PRS" + suffix + label,
                "Receipt item " + label, family, category, baseUnit, trackingPolicy,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, java.util.Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);
        return skuId;
    }

    private SupplierReturnSource postedSupplierInvoice(String label, BigDecimal quantity, String sourceUnit,
            BigDecimal poUnitPrice, BigDecimal invoiceUnitPrice, TrackingPolicy trackingPolicy, String serial) {
        long skuId = createSku(label, "EA", trackingPolicy);
        long orderId = approvedOrder(label, skuId, quantity, sourceUnit, poUnitPrice, "EUR");
        long receiptId = recordReceipt(label, orderId, quantity, sourceUnit, "", serial);
        PurchaseReceiptPostingResult receiptPosting = workflow.postReceipt(ADMIN, ENTITY_ID, receiptId, mainBinId);
        String invoiceReference = "PRINV" + suffix + label;
        long invoiceId = payables.createSupplierInvoice(ADMIN, ENTITY_ID, invoiceReference,
                invoiceReference + "-KEY", supplierId, orderId, date, invoiceReference + "-SUP",
                List.of(new PayableInvoiceLineRequest(1, quantity, invoiceUnitPrice, taxCategory, receiptId, 1)));
        payables.matchInvoice(ADMIN, ENTITY_ID, invoiceId);
        PayableInvoice matched = payables.invoice(ADMIN, ENTITY_ID, invoiceId);
        if (matched.status() == PayableInvoiceStatus.MATCHED || matched.status() == PayableInvoiceStatus.EXCEPTION) {
            payables.submitForApproval(ADMIN, ENTITY_ID, invoiceId,
                    matched.status() == PayableInvoiceStatus.EXCEPTION ? "Approve controlled price variance" : null);
            matched = payables.invoice(ADMIN, ENTITY_ID, invoiceId);
        }
        if (matched.status() == PayableInvoiceStatus.PENDING_APPROVAL) {
            payables.approve(ADMIN, ENTITY_ID, invoiceId, "Approve supplier return source invoice");
        }
        assertEquals(PayableInvoiceStatus.APPROVED, payables.invoice(ADMIN, ENTITY_ID, invoiceId).status());
        payables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        PayableInvoice invoice = payables.invoice(ADMIN, ENTITY_ID, invoiceId);
        assertEquals(PayableInvoiceStatus.POSTED, invoice.status());
        return new SupplierReturnSource(skuId, orderId, receiptId, receiptPosting, invoiceId, invoice);
    }

    private SupplierReturnCase returnAndCredit(SupplierReturnSource source, String label, BigDecimal quantity,
            LocalDate returnedOn, LocalDate creditDate) {
        String returnReference = "PRRET" + suffix + label;
        String reason = "Supplier return test " + label;
        long supplierReturnId = procurement.returnToSupplier(ADMIN, ENTITY_ID, source.receiptId(), 1,
                returnReference, quantity, returnedOn, reason);
        String creditReference = "PRCR" + suffix + label;
        long creditNoteId = payables.createReturnCreditNote(ADMIN, ENTITY_ID, creditReference,
                creditReference + "-KEY", source.invoiceId(), creditDate,
                List.of(new PayableReturnCreditLineRequest(supplierReturnId, 1, quantity)));
        return new SupplierReturnCase(supplierReturnId, creditNoteId, returnedOn, quantity, reason, creditReference);
    }

    private void assertNoSupplierReturnEffects(SupplierReturnSource source, SupplierReturnCase returned) {
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM inventory_supplier_return "
                + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, returned.supplierReturnId()));
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM inventory_supplier_return_allocation "
                + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, returned.supplierReturnId()));
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM workflow_supplier_return_posting "
                + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, returned.supplierReturnId()));
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM workflow_supplier_return_posting_allocation "
                + "WHERE entity_id = ? AND supplier_return_id = ?", ENTITY_ID, returned.supplierReturnId()));
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                + "AND source_type = 'PROC-SUPPLIER-RETURN' AND source_reference = ?",
                ENTITY_ID, Long.toString(returned.supplierReturnId())));
        assertFalse(procurement.supplierReturn(ADMIN, ENTITY_ID, returned.supplierReturnId()).financiallyPosted());
        PayableCreditNote credit = payables.creditNote(ADMIN, ENTITY_ID, returned.creditNoteId());
        assertEquals(PayableCreditStatus.DRAFT, credit.status());
        assertNull(credit.journalId());
        assertDecimal(source.invoice().openBalance(), payables.invoice(ADMIN, ENTITY_ID, source.invoiceId()).openBalance());
    }

    private long approvedOrder(String label, long skuId, BigDecimal quantity, String unitCode,
                               BigDecimal unitPrice, String currency) {
        long orderId = procurement.createPurchaseOrder(ADMIN, ENTITY_ID, "PRPO" + suffix + label,
                supplierId, currency, date,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, unitCode, unitPrice,
                        "Receipt valuation source")));
        procurement.submitPurchaseOrder(ADMIN, ENTITY_ID, orderId);
        procurement.approvePurchaseOrder(approver, ENTITY_ID, orderId, "Approve receipt workflow fixture");
        procurement.acknowledgePurchaseOrder(ADMIN, ENTITY_ID, orderId, "ACK-" + suffix + label, date);
        return orderId;
    }

    private long recordReceipt(String label, long orderId, BigDecimal quantity, String unitCode,
                               String lotCode, String supplierSerial) {
        return procurement.recordReceipt(ADMIN, ENTITY_ID, orderId, "PRSRC" + suffix + label,
                "PRDEL" + suffix + label, date,
                List.of(new PurchaseReceiptLineRequest(1, quantity, unitCode, lotCode, supplierSerial)));
    }

    private void ensureUnit(String code, String name, BigDecimal factor) {
        try {
            assertDecimal(factor, catalog.unit(ADMIN, ENTITY_ID, code).factorToBase());
        } catch (IllegalArgumentException missing) {
            catalog.createUnit(ADMIN, ENTITY_ID, code, name, "COUNT", factor);
        }
    }

    private void assertMovement(PurchaseReceiptPostingResult result, long skuId, BigDecimal quantity,
                                BigDecimal unitCost, BigDecimal extendedCost) {
        InventoryMovement movement = inventory.movement(ADMIN, ENTITY_ID, result.inventoryMovementId());
        assertEquals("POSTED", movement.status());
        assertEquals(inventoryReference(result.procurementReceiptId()), movement.reference());
        assertEquals(date, movement.movementDate());
        assertEquals(1, movement.lines().size());
        var line = movement.lines().getFirst();
        assertEquals(skuId, line.skuId());
        assertEquals(Long.valueOf(mainBinId), line.toBinId());
        assertDecimal(quantity, line.quantity());
        assertDecimal(unitCost, line.unitCost());
        assertDecimal(extendedCost, line.extendedCost());
    }

    private void assertJournal(PurchaseReceiptPostingResult result, BigDecimal amount) {
        assertEquals(1, result.lines().size());
        assertJournal(result, 0, amount);
    }

    private void assertJournal(PurchaseReceiptPostingResult result, int lineIndex, BigDecimal amount) {
        assertNotNull(result.lines().get(lineIndex).journalId());
        int sourceLineNumber = lineIndex + 1;
        JournalEntry journal = accounting.journal(ADMIN, ENTITY_ID, result.lines().get(lineIndex).journalId());
        assertEquals(SOURCE_TYPE, journal.sourceType());
        assertEquals(sourceReference(result.procurementReceiptId(), sourceLineNumber), journal.sourceReference());
        assertEquals(date, journal.journalDate());
        assertEquals(2, journal.lines().size());
        JournalLine debit = journal.lines().stream().filter(line -> line.accountId() == inventoryAccountId)
                .findFirst().orElseThrow();
        JournalLine credit = journal.lines().stream().filter(line -> line.accountId() == accrualAccountId)
                .findFirst().orElseThrow();
        assertDecimal(amount, debit.debit());
        assertDecimal(BigDecimal.ZERO, debit.credit());
        assertDecimal(BigDecimal.ZERO, credit.debit());
        assertDecimal(amount, credit.credit());
    }

    private void assertNoEffects(long receiptId) {
        String reference = inventoryReference(receiptId);
        assertEquals(0, receiptCount(reference));
        assertEquals(0, movementCount(reference));
        assertEquals(0, journalCountForReceipt(receiptId));
        assertEquals(0, workflowMappingCount(receiptId));
    }

    private int receiptCount(String reference) {
        return count(jdbc, "SELECT COUNT(*) FROM inventory_receipt WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, reference);
    }

    private int movementCount(String reference) {
        return count(jdbc, "SELECT COUNT(*) FROM inventory_movement WHERE entity_id = ? AND reference = ?",
                ENTITY_ID, reference);
    }


    private int journalCountForReceipt(long receiptId) {
        return count(jdbc, "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? AND source_type = ? "
                + "AND source_reference LIKE ?", ENTITY_ID, SOURCE_TYPE, "RECEIPT:" + receiptId + ":LINE:%");
    }

    private int workflowMappingCount(long receiptId) {
        return count(jdbc, "SELECT COUNT(*) FROM workflow_purchase_receipt_posting "
                + "WHERE entity_id = ? AND procurement_receipt_id = ?", ENTITY_ID, receiptId);
    }

    private static int count(JdbcTemplate template, String sql, Object... args) {
        return template.queryForObject(sql, Integer.class, args);
    }

    private static String sourceReference(long receiptId, int lineNumber) {
        return "RECEIPT:" + receiptId + ":LINE:" + lineNumber;
    }

    private static String inventoryReference(long receiptId) {
        return "PR" + Long.toString(receiptId, 36).toUpperCase(java.util.Locale.ROOT);
    }

    private static void assertDecimal(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("purchase-receipt-posting").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    private static ConfigurableApplicationContext application(String databaseUrl) {
        return new SpringApplicationBuilder(CheckoutWorkflowTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl,
                        "spring.datasource.username=sa", "spring.datasource.password=",
                        "spring.flyway.locations=" + MIGRATIONS, "spring.flyway.out-of-order=true",
                        "spring.flyway.validate-on-migrate=true", "spring.aop.proxy-target-class=false",
                        "spring.main.banner-mode=off")
                .run();
    }
}