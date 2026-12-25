// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.payables.api.ExpenseLineRequest;
import org.kitchensink.erp.payables.api.PayableCreditLineRequest;
import org.kitchensink.erp.payables.api.PayableInvoiceLineRequest;
import org.kitchensink.erp.payables.api.PayablesPage;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.payables.api.PurchaseOrderSpendAggregate;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.quality.api.QualityService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies posted PO spend composition and its separate Procurement evidence through public module APIs. */
@SpringBootTest(classes = ReportingProcurementSpendTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_procurement_spend",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReportingProcurementSpendTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor APPROVER = new Actor("procurement-approver", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate BASE_DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private ProcurementService procurement;
    @Autowired private PayablesService payables;
    @Autowired private ReportingService reporting;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private String taxCategory;
    private LocalDate fromDate;
    private long supplierId;
    private long skuId;

    /** Creates unique invoice, receipt, and order fixtures using the real owner services. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        fromDate = BASE_DATE.plusDays(RUN.get() * 10L);
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        try {
            platform.localActor(APPROVER.id());
        } catch (IllegalArgumentException exception) {
            platform.createLocalPersona(ADMIN, APPROVER.id(), "Procurement approver", Actor.Role.ADMIN);
        }
        supplierId = crm.createAccount(ADMIN, 1, "RPT-SPEND-SUP-" + suffix,
                "=SUM(1,1)", AccountType.ORGANIZATION, null, null, "RPT-SPEND-VENDOR-" + suffix);
        String family = "RPT-SPEND-FAM-" + suffix;
        String category = "RPT-SPEND-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "Spend family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "Spend category " + suffix, null);
        try {
            catalog.unit(ADMIN, 1, "EA");
        } catch (IllegalArgumentException exception) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "RPT-SPEND-SKU-" + suffix, "Spend item " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        taxCategory = "RPT-SPEND-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Spend VAT " + suffix);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        procurement.configure(ADMIN, 1, new BigDecimal("10000.00"), new BigDecimal("5.00"));
        payables.configure(ADMIN, 1, BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("10000.00"));
    }

    /** Computes PO invoice net less document-date credits and keeps receipts and the live pipeline out of spend. */
    @Test
    void composesPostedSpendWithSeparateReceiptAndPipelineEvidenceAcrossAllOutputs() throws Exception {
        LocalDate throughDate = fromDate.plusDays(2);
        PurchaseOrderFixture received = order("RECEIVED", new BigDecimal("10"), new BigDecimal("10.00"),
                fromDate, new BigDecimal("10"));
        long invoiceId = supplierInvoice(received, "POSTED", fromDate, new BigDecimal("10"),
                new BigDecimal("12.00"));
        creditNote(invoiceId, "POSTED", throughDate, new BigDecimal("2"));
        long paymentId = payables.recordPayment(ADMIN, 1, "RPT-SPEND-PAY-" + suffix,
                "RPT-SPEND-PAY-KEY-" + suffix, supplierId, new BigDecimal("10.00"), "EUR", throughDate);
        payables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("10.00"));
        openOrder("OPEN", new BigDecimal("2"), new BigDecimal("5.00"));
        pricing.setFxRate(ADMIN, 1, "USD", "EUR", fromDate, new BigDecimal("0.90000000"));
        order("HELD", new BigDecimal("2"), new BigDecimal("11.00"), fromDate, BigDecimal.ONE, "USD");
        procurement.returnToSupplier(ADMIN, 1, received.receiptId(), 1, "RPT-SPEND-RETURN-" + suffix,
                BigDecimal.ONE, throughDate.plusDays(1), "Return evidence outside receipt period");
        postExpense(throughDate, new BigDecimal("77.00"));

        var report = reporting.procurementSpend(ADMIN, 1, fromDate, throughDate, 0);

        assertEquals(1, report.postedPoGroups().size());
        assertEquals(1, report.postedPoGroupCount());
        assertFalse(report.hasNext());
        assertEquals(1, report.currencyTotals().size());
        assertEquals(1, report.currencyTotals().getFirst().postedInvoiceCount());
        assertEquals(new BigDecimal("120.00"), report.currencyTotals().getFirst().postedInvoiceNetAmount());
        assertEquals(1, report.currencyTotals().getFirst().postedCreditCount());
        assertEquals(new BigDecimal("24.00"), report.currencyTotals().getFirst().postedCreditNetAmount());
        assertEquals(new BigDecimal("96.00"), report.functionalCurrencyNetSpend());
        assertEquals(1, report.postedPoGroups().getFirst().receiptAllocationsWithSourceAmount());
        assertEquals(2, report.currentOpenPipeline().size());
        assertEquals(new BigDecimal("10.00"), report.currentOpenPipeline().stream()
                .filter(line -> line.currency().equals("EUR")).findFirst().orElseThrow().remainingNet());
        assertEquals(new BigDecimal("11.00"), report.currentOpenPipeline().stream()
                .filter(line -> line.currency().equals("USD")).findFirst().orElseThrow().remainingNet());
        assertEquals(2, report.receiptEvidence().receiptCount());
        assertEquals(1, report.receiptEvidence().heldLineCount());
        var heldReceipt = report.receiptEvidence().groups().stream()
                .filter(group -> group.valuationStatus() == PurchaseReceiptValuationStatus.HELD).findFirst().orElseThrow();
        assertEquals("USD", heldReceipt.sourceCurrency());
        assertEquals(new BigDecimal("11.00"), heldReceipt.sourceExtension());
        var returnedReceipt = report.receiptEvidence().groups().stream()
                .filter(group -> group.valuationStatus() == PurchaseReceiptValuationStatus.AVAILABLE)
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("100.00"), returnedReceipt.sourceExtension());
        assertEquals(1, returnedReceipt.supplierReturns().size());
        assertFalse(returnedReceipt.supplierReturns().getFirst().financiallyPosted());
        assertEquals("EUR", report.currencyTotals().getFirst().currency());
        assertEquals("COMPLETE", report.receiptStatus().name());

        String html = mockMvc.perform(get("/reporting/procurement-spend").session(session("admin", 1))
                        .param("fromDate", fromDate.toString()).param("toDate", throughDate.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("96.00"), html);
        assertTrue(html.contains("120.00"), html);
        assertTrue(html.contains("100.00"), html);
        assertTrue(html.contains("10.00"), html);
        assertTrue(html.contains("not a ledger-reconciled total"), html);
        assertTrue(html.contains("=SUM(1,1)"), html);
        assertTrue(html.contains("HELD"), html);
        assertTrue(html.contains("RPT-SPEND-RETURN-" + suffix), html);
        assertFalse(html.contains("77.00"), html);

        String print = mockMvc.perform(get("/reporting/procurement-spend/print").session(session("admin", 1))
                        .param("fromDate", fromDate.toString()).param("toDate", throughDate.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(print.contains("96.00"), print);
        assertTrue(print.contains("100.00"), print);
        assertTrue(print.contains("not a"), print);

        String csv = mockMvc.perform(get("/reporting/procurement-spend.csv").session(session("admin", 1))
                        .param("fromDate", fromDate.toString()).param("toDate", throughDate.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String[] csvRows = csv.split("\r\n");
        assertEquals(27, csvRows[0].split(",", -1).length);
        assertTrue(csvRows.length > 5, csv);
        assertTrue(csv.contains("\"'=SUM(1,1)\""), csv);
        assertTrue(csv.contains("96.00"), csv);
        assertTrue(csv.contains("100.00"), csv);
        assertTrue(csv.contains("10.00"), csv);
        assertTrue(csv.contains("SUPPLIER_RETURN_EVIDENCE"), csv);
        assertTrue(csv.contains("RPT-SPEND-RETURN-" + suffix), csv);
        assertTrue(csv.contains("USD"), csv);
        assertFalse(csv.contains("77.00"), csv);

        var emptyPage = reporting.procurementSpend(ADMIN, 1, fromDate, throughDate, 1);
        assertTrue(emptyPage.postedPoGroups().isEmpty());
        assertEquals(new BigDecimal("96.00"), emptyPage.functionalCurrencyNetSpend());
        assertFalse(emptyPage.hasNext());
        long emptyEntity = createEntity("Empty period entity");
        var emptyReport = reporting.procurementSpend(ADMIN, emptyEntity, fromDate, throughDate, 0);
        assertEquals(new BigDecimal("0.00"), emptyReport.functionalCurrencyNetSpend());
        assertEquals(0, emptyReport.postedPoGroupCount());
        assertTrue(emptyReport.currencyTotals().stream().allMatch(total -> total.postedInvoiceCount() == 0
                && total.postedCreditCount() == 0));
    }

    /** Applies a period credit even when its posted invoice is outside that interval and preserves negative spend. */
    @Test
    void includesCreditByItsOwnInclusiveDateAndKeepsCreditOnlyPeriodsNegative() {
        LocalDate invoiceDate = fromDate.minusDays(2);
        PurchaseOrderFixture received = order("CREDIT-ONLY", BigDecimal.ONE, new BigDecimal("10.00"),
                invoiceDate, BigDecimal.ONE);
        long invoiceId = supplierInvoice(received, "OLD-INVOICE", invoiceDate, BigDecimal.ONE,
                new BigDecimal("10.00"));
        creditNote(invoiceId, "CREDIT-ONLY", fromDate, BigDecimal.ONE);

        var report = reporting.procurementSpend(ADMIN, 1, fromDate, fromDate, 0);

        assertEquals(new BigDecimal("-10.00"), report.functionalCurrencyNetSpend());
        assertEquals(0, report.currencyTotals().getFirst().postedInvoiceCount());
        assertEquals(1, report.currencyTotals().getFirst().postedCreditCount());
        assertEquals(1, report.postedPoGroups().getFirst().postedCreditCount());
        assertEquals(0, report.receiptEvidence().receiptCount());
    }

    /** Keeps legacy receipt amounts unavailable instead of inferring them while preserving a complete spend zero. */
    @Test
    void reportsUnavailableLegacyReceiptValuesWithoutInferringAnAmount() throws Exception {
        PurchaseOrderFixture received = order("LEGACY", BigDecimal.ONE, new BigDecimal("10.00"),
                fromDate, BigDecimal.ONE);
        jdbc.update("UPDATE procurement_receipt_line SET source_currency = NULL, source_unit_price = NULL, "
                        + "source_extension = NULL, valuation_status = 'UNAVAILABLE' "
                        + "WHERE entity_id = ? AND receipt_id = ? AND line_number = 1", 1, received.receiptId());

        var report = reporting.procurementSpend(ADMIN, 1, fromDate, fromDate, 0);

        assertEquals(new BigDecimal("0.00"), report.functionalCurrencyNetSpend());
        assertEquals(1, report.receiptEvidence().unavailableLineCount());
        assertEquals("UNAVAILABLE_LEGACY_VALUES", report.receiptStatus().name());
        assertTrue(report.receiptEvidence().groups().getFirst().sourceExtension() == null);
        String csv = mockMvc.perform(get("/reporting/procurement-spend.csv").session(session("admin", 1))
                        .param("fromDate", fromDate.toString()).param("toDate", fromDate.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains("UNAVAILABLE_LEGACY_VALUES"), csv);
        assertTrue(csv.contains(",UNAVAILABLE,"), csv);
    }

    /** Refuses truncated or impractically large aggregate sources rather than returning an incomplete total. */
    @Test
    void rejectsIncompleteAndOversizedPayablesAggregatePages() {
        ReportingServiceImpl incomplete = reportingWithPayablesPage(new PayablesPage<>(List.of(), 2, true));
        ReportingServiceImpl oversized = reportingWithPayablesPage(new PayablesPage<>(List.of(), 100_101, true));

        assertThrows(IllegalStateException.class,
                () -> incomplete.procurementSpend(ADMIN, 1, fromDate, fromDate, 0));
        assertThrows(IllegalArgumentException.class,
                () -> oversized.procurementSpend(ADMIN, 1, fromDate, fromDate, 0));
    }

    /** Keeps a complete Payables total while marking a missing Procurement receipt source unavailable. */
    @Test
    void missingReceiptSummaryDoesNotDiscardPayablesSpend() {
        ReportingServiceImpl service = reportingWithPayablesPage(
                new PayablesPage<>(List.of(postedSpendFixture()), 1, false));

        var report = service.procurementSpend(ADMIN, 1, fromDate, fromDate, 0);

        assertEquals(new BigDecimal("25.00"), report.functionalCurrencyNetSpend());
        assertEquals("UNAVAILABLE_SOURCE", report.receiptStatus().name());
        assertNull(report.receiptEvidence());
        assertTrue(report.currentOpenPipelineAvailable());
        assertTrue(report.currentOpenPipeline().isEmpty());
        String csv = ProcurementSpendCsv.render(report);
        assertTrue(csv.contains("25.00"), csv);
        assertTrue(csv.contains("UNAVAILABLE_SOURCE"), csv);
        assertTrue(csv.contains("receipt evidence=UNAVAILABLE"), csv);
    }

    /** Keeps posted spend while identifying a missing current pipeline as unavailable rather than an empty pipeline. */
    @Test
    void missingPipelineSnapshotDoesNotDiscardPayablesSpend() {
        ReportingServiceImpl service = reportingWithPayablesPage(
                new PayablesPage<>(List.of(postedSpendFixture()), 1, false), false);

        var report = service.procurementSpend(ADMIN, 1, fromDate, fromDate, 0);

        assertEquals(new BigDecimal("25.00"), report.functionalCurrencyNetSpend());
        assertFalse(report.currentOpenPipelineAvailable());
        assertTrue(report.currentOpenPipeline().isEmpty());
        String csv = ProcurementSpendCsv.render(report);
        assertTrue(csv.contains("current pipeline=UNAVAILABLE"), csv);
    }

    /** Rejects invalid ranges and pages and protects every report representation from non-administrator access. */
    @Test
    void rejectsInvalidInputsAndViewerRoutes() throws Exception {
        assertThrows(SecurityException.class,
                () -> reporting.procurementSpend(VIEWER, 1, fromDate, fromDate, 0));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.procurementSpend(ADMIN, 0, fromDate, fromDate, 0));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.procurementSpend(ADMIN, 1, fromDate.plusDays(1), fromDate, 0));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.procurementSpend(ADMIN, 1, null, fromDate, 0));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.procurementSpend(ADMIN, 1, fromDate, fromDate, 1001));

        MockHttpSession viewer = session("viewer", 1);
        mockMvc.perform(get("/reporting/procurement-spend").session(viewer)
                        .param("fromDate", fromDate.toString()).param("toDate", fromDate.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/procurement-spend/print").session(viewer)
                        .param("fromDate", fromDate.toString()).param("toDate", fromDate.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/procurement-spend.csv").session(viewer)
                        .param("fromDate", fromDate.toString()).param("toDate", fromDate.toString()))
                .andExpect(status().isForbidden());
    }

    private PurchaseOrderFixture order(String token, BigDecimal quantity, BigDecimal unitPrice,
                                       LocalDate orderDate, BigDecimal receivedQuantity) {
        return order(token, quantity, unitPrice, orderDate, receivedQuantity, "EUR");
    }

    private PurchaseOrderFixture order(String token, BigDecimal quantity, BigDecimal unitPrice,
                                       LocalDate orderDate, BigDecimal receivedQuantity, String currency) {
        String reference = "RPT-SPEND-PO-" + token + "-" + suffix;
        long orderId = procurement.createPurchaseOrder(ADMIN, 1, reference, supplierId, currency, orderDate,
                List.of(new PurchaseOrderLineRequest(skuId, quantity, "EA", unitPrice, reference)));
        procurement.submitPurchaseOrder(ADMIN, 1, orderId);
        procurement.approvePurchaseOrder(APPROVER, 1, orderId, "Within approval limit");
        procurement.acknowledgePurchaseOrder(ADMIN, 1, orderId, "ACK-" + token + "-" + suffix, orderDate);
        long receiptId = 0;
        if (receivedQuantity.signum() > 0) {
            receiptId = procurement.recordReceipt(ADMIN, 1, orderId, "RPT-SPEND-RCV-" + token + "-" + suffix,
                    "RPT-SPEND-RCV-REF-" + token + "-" + suffix, orderDate,
                    List.of(new PurchaseReceiptLineRequest(1, receivedQuantity, "EA", null, null)));
        }
        return new PurchaseOrderFixture(orderId, receiptId, reference);
    }

    private void openOrder(String token, BigDecimal quantity, BigDecimal unitPrice) {
        order(token, quantity, unitPrice, fromDate, BigDecimal.ZERO);
    }

    private long supplierInvoice(PurchaseOrderFixture order, String token, LocalDate invoiceDate,
                                 BigDecimal quantity, BigDecimal unitPrice) {
        long invoiceId = payables.createSupplierInvoice(ADMIN, 1, "RPT-SPEND-INV-" + token + "-" + suffix,
                "RPT-SPEND-INV-KEY-" + token + "-" + suffix, supplierId, order.orderId(), invoiceDate,
                "RPT-SPEND-SUP-INV-" + token + "-" + suffix,
                List.of(new PayableInvoiceLineRequest(1, quantity, unitPrice, taxCategory,
                        order.receiptId() == 0 ? null : order.receiptId(), order.receiptId() == 0 ? null : 1)));
        payables.matchInvoice(ADMIN, 1, invoiceId);
        payables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private void creditNote(long invoiceId, String token, LocalDate creditDate, BigDecimal quantity) {
        long creditId = payables.createCreditNote(ADMIN, 1, "RPT-SPEND-CREDIT-" + token + "-" + suffix,
                "RPT-SPEND-CREDIT-KEY-" + token + "-" + suffix, invoiceId, creditDate,
                List.of(new PayableCreditLineRequest(1, quantity)));
        payables.postCreditNote(ADMIN, 1, creditId);
    }

    private void postExpense(LocalDate invoiceDate, BigDecimal netAmount) {
        long expense = payables.createExpenseInvoice(ADMIN, 1, "RPT-SPEND-EXP-" + suffix,
                "RPT-SPEND-EXP-KEY-" + suffix, supplierId, invoiceDate, "RPT-SPEND-EXP-NO-" + suffix,
                "EUR", "Excluded expense", List.of(new ExpenseLineRequest("Excluded expense", netAmount, taxCategory)));
        payables.submitForApproval(ADMIN, 1, expense, null);
        payables.approve(ADMIN, 1, expense, "Approved expense fixture");
        payables.postInvoice(ADMIN, 1, expense);
    }

    private long createEntity(String name) {
        String code = "RPT-SPEND-EMPTY-" + suffix;
        platform.createLegalEntity(ADMIN, code, name + " " + suffix, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
    }

    private PurchaseOrderSpendAggregate postedSpendFixture() {
        BigDecimal zero = BigDecimal.ZERO.setScale(2);
        return new PurchaseOrderSpendAggregate(1, 500, "SUP-500", "Supplier 500",
                PurchaseOrderSpendAggregate.SpendType.PURCHASE_ORDER, 900L, "PO-900", "EUR",
                1, new BigDecimal("25.00"), zero, new BigDecimal("25.00"), 0,
                zero, zero, zero, 1, 0, 1, 0, 0, 0);
    }

    private ReportingServiceImpl reportingWithPayablesPage(PayablesPage<PurchaseOrderSpendAggregate> page) {
        return reportingWithPayablesPage(page, true);
    }

    private ReportingServiceImpl reportingWithPayablesPage(PayablesPage<PurchaseOrderSpendAggregate> page,
            boolean pipelineAvailable) {
        PlatformService testPlatform = mock(PlatformService.class);
        when(testPlatform.legalEntity(ADMIN, 1)).thenReturn(new LegalEntity(1, "TEST", "Test entity", "EUR"));
        when(testPlatform.entityTimeZone(ADMIN, 1)).thenReturn("Europe/Amsterdam");
        ProcurementService testProcurement = mock(ProcurementService.class);
        if (pipelineAvailable) {
            when(testProcurement.purchasePipeline(ADMIN, 1)).thenReturn(List.of());
        } else {
            when(testProcurement.purchasePipeline(ADMIN, 1))
                    .thenThrow(new IllegalStateException("Procurement pipeline source unavailable"));
        }
        PayablesService testPayables = mock(PayablesService.class);
        when(testPayables.searchPostedPurchaseOrderSpend(ADMIN, 1, fromDate, fromDate, 0, 100)).thenReturn(page);
        return new ReportingServiceImpl(testPlatform, mock(AccountingService.class),
                mock(org.kitchensink.erp.inventory.api.InventoryService.class), mock(RiskService.class),
                mock(ProjectsService.class), mock(WorkforceService.class), mock(WorkOrderProductionService.class),
                mock(QualityService.class),
                mock(ServiceTicketService.class),
                mock(QuotationService.class), mock(SalesService.class), mock(ReceivablesService.class),
                mock(FulfillmentService.class), testProcurement,
                testPayables, mock(org.kitchensink.erp.subscriptions.api.SubscriptionService.class),
                mock(org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService.class),
                Clock.fixed(Instant.parse("2032-01-01T00:00:00Z"), java.time.ZoneOffset.UTC));
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private record PurchaseOrderFixture(long orderId, long receiptId, String reference) {}
}