// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivableSalesShippingCharge;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutRequest;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.workflow.api.CheckoutConsumptionResult;
import org.kitchensink.erp.workflow.api.CheckoutRefundLineRequest;
import org.kitchensink.erp.workflow.api.CheckoutRefundRequest;
import org.kitchensink.erp.workflow.api.CheckoutRefundResult;
import org.kitchensink.erp.workflow.api.CheckoutSettlementResult;
import org.kitchensink.erp.workflow.api.CheckoutWorkflowService;
import org.kitchensink.erp.workflow.api.CustomerReturnPostingWorkflowService;
import org.kitchensink.erp.workflow.api.MovementCostPostingStatus;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Real-owner regressions for atomic Storefront checkout consumption, settlement and returns/refunds. */
@SpringBootTest(classes = CheckoutWorkflowTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class CheckoutWorkflowServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate PRICED_ON = LocalDate.now(Clock.systemUTC());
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
            + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @TempDir
    static Path temporaryDirectory;

    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private StorefrontService storefront;
    @Autowired private SalesService sales;
    @Autowired private AccountingService accounting;
    @Autowired private FulfillmentService fulfillment;
    @Autowired private ReceivablesService receivables;
    @Autowired private CheckoutWorkflowService workflow;
    @Autowired private CustomerReturnPostingWorkflowService returnPosting;
    @Autowired private ShipmentPostingWorkflowService shipmentPosting;
    @Autowired private JdbcTemplate jdbc;

    private Fixture fixture;

    private record Fixture(String suffix, long entityId, long accountId, long priceBookId, long skuId, long binId,
                           String skuCode, String unitCode, String taxCategory, String couponCode,
                           StorefrontCheckoutRequest request) {}

    private record SettlementReferences(String salesOrderReference, String shipmentReference,
                                        String invoiceReference, String paymentReference,
                                        String allocationReference) {
        private SettlementReferences withInvoiceReference(String reference) {
            return new SettlementReferences(salesOrderReference, shipmentReference, reference,
                    paymentReference, allocationReference);
        }
    }

    /** Registers an isolated file-H2 database and every owner-module migration location. */
    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", CheckoutWorkflowServiceTest::databaseUrl);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    /** Creates one complete checkout fixture for each isolated test entity. */
    @BeforeEach
    void setUp() {
        CheckoutWorkflowTestApplication.clearFault();
        fixture = createFixture(platform, crm, catalog, pricing, inventory, storefront,
                Integer.toString(NEXT_FIXTURE.incrementAndGet()));
    }

    /** Never leaves an armed fault for another test. */
    @AfterEach
    void clearFault() {
        CheckoutWorkflowTestApplication.clearFault();
    }

    /** Consumes the source once, preserves its complete commercial snapshot and returns it on exact replay. */
    @Test
    void consumesCompleteApprovalOnceWithoutRepricingOrSettling() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "SUCCESS");
        jdbc.update("UPDATE pricing_price_book_item SET unit_price = ? WHERE entity_id = ? "
                        + "AND price_book_id = ? AND sku_id = ?",
                new BigDecimal("100.00"), fixture.entityId(), fixture.priceBookId(), fixture.skuId());
        int auditBefore = platform.audit(ADMIN).size();
        String reference = "WF-CHECKOUT-" + fixture.suffix();

        CheckoutConsumptionResult result = workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), reference);

        assertEquals(fixture.entityId(), result.entityId());
        assertEquals(source.checkoutId(), result.checkoutId());
        assertEquals("admin", result.sourceActorId());
        assertEquals("admin", result.processedByActorId());
        assertEquals(1, result.sourceSnapshotVersion());
        assertNotNull(result.consumedAt());
        SalesOrder order = sales.order(ADMIN, fixture.entityId(), result.salesOrderId());
        assertEquals(reference, order.reference());
        assertEquals(SalesOrderStatus.READY_TO_FULFILL, order.status());
        assertEquals("EUR", order.currency());
        assertEquals(1, order.lines().size());
        var capturedLine = source.lines().getFirst();
        assertEquals(0, order.lines().getFirst().unitPrice().compareTo(capturedLine.targetEffectiveUnitPrice()));
        assertEquals(0, order.lines().getFirst().netAmount().compareTo(capturedLine.netAmount()));
        assertEquals(0, order.lines().getFirst().taxAmount().compareTo(capturedLine.taxAmount()));
        assertEquals(0, order.lines().getFirst().grossAmount().compareTo(capturedLine.grossAmount()));
        assertEquals(1, sales.reservations(ADMIN, fixture.entityId(), result.salesOrderId()).size());
        assertEquals(1, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(1, rows("sales_order_checkout_source", fixture.entityId()));
        assertEquals(1, rows("sales_order_checkout_source_line", fixture.entityId()));
        assertEquals(0, rows("receivables_invoice", fixture.entityId()));
        assertEquals(0, rows("receivables_payment", fixture.entityId()));
        assertEquals(0, rows("accounting_journal", fixture.entityId()));
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW,
                storefront.checkoutSource(ADMIN, fixture.entityId(), source.checkoutId()).status());
        assertCompleteSalesSnapshot(source, result.salesOrderId());
        int auditAfter = platform.audit(ADMIN).size();
        assertTrue(auditAfter > auditBefore);

        assertEquals(result, workflow.consumeApprovedCheckout(ADMIN, fixture.entityId(), source.checkoutId(), reference));
        assertEquals(auditAfter, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), reference + "-CHANGED"));
        assertEquals(1, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(1, sales.reservations(ADMIN, fixture.entityId(), result.salesOrderId()).size());

        jdbc.update("UPDATE workflow_checkout_consumption SET source_snapshot_version = 2 "
                + "WHERE entity_id = ? AND checkout_id = ?", fixture.entityId(), source.checkoutId());
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), reference));
    }

    /** WF-CHECKOUT-SETTLE-01/02: one approval settles one shipment, invoice and fully allocated payment. */
    @Test
    void settlesApprovedCheckoutThroughShipmentInvoiceAndPaymentExactlyOnce() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "SETTLE");
        prepareSettlement();
        SettlementReferences references = settlementReferences("SUCCESS-" + fixture.suffix());
        int auditBefore = platform.audit(ADMIN).size();

        CheckoutSettlementResult result = settle(source, references, PRICED_ON);

        assertEquals(fixture.entityId(), result.entityId());
        assertEquals(source.checkoutId(), result.checkoutId());
        assertEquals("admin", result.sourceActorId());
        assertEquals("admin", result.processedByActorId());
        assertEquals(1, result.sourceSnapshotVersion());
        assertEquals(references.salesOrderReference(), result.salesOrderReference());
        assertEquals(references.shipmentReference(), result.shipmentReference());
        assertEquals(references.invoiceReference(), result.invoiceReference());
        assertEquals(references.paymentReference(), result.paymentReference());
        assertEquals(references.allocationReference(), result.allocationReference());
        assertEquals(PRICED_ON, result.settlementDate());
        assertEquals(source.currency(), result.currency());
        assertEquals(0, source.total().compareTo(result.grossAmount()));
        assertNotNull(result.settledAt());

        SalesOrder order = sales.order(ADMIN, fixture.entityId(), result.salesOrderId());
        assertEquals(references.salesOrderReference(), order.reference());
        assertEquals(0, order.lines().getFirst().orderedQuantity()
                .compareTo(order.lines().getFirst().shippedQuantity()));
        var shipment = fulfillment.shipment(ADMIN, fixture.entityId(), result.shipmentId());
        assertEquals(references.shipmentReference(), shipment.reference());
        assertEquals("CONFIRMED", shipment.status());
        assertEquals(order.id(), shipment.salesOrderId());
        var postingRun = shipmentPosting.shipmentCostPostingRun(
                ADMIN, fixture.entityId(), result.shipmentPostingRunId());
        assertEquals(shipment.id(), postingRun.shipmentId());
        assertEquals(PRICED_ON, postingRun.shippedOn());
        assertEquals(1, postingRun.postings().size());
        assertEquals(MovementCostPostingStatus.POSTED, postingRun.postings().getFirst().status());
        var stockEffect = fulfillment.shipmentStockEffects(ADMIN, fixture.entityId(), shipment.id()).getFirst();
        assertEquals(0, stockEffect.stockValueChange().negate()
                .compareTo(postingRun.postings().getFirst().cogsAmount()));

        var invoice = receivables.invoice(ADMIN, fixture.entityId(), result.invoiceId());
        assertEquals(references.invoiceReference(), invoice.reference());
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertEquals(order.id(), invoice.salesOrderId());
        assertEquals(0, source.total().compareTo(invoice.grossAmount()));
        assertEquals(0, invoice.openBalance().signum());
        assertEquals(2, invoice.lines().size());
        var capturedLine = source.lines().getFirst();
        var invoiceItemLine = invoice.lines().getFirst();
        assertEquals(capturedLine.lineNumber(), invoiceItemLine.salesOrderLineNumber());
        assertEquals(result.shipmentId(), invoiceItemLine.shipmentId());
        assertDecimalEquals("Captured invoice line net", capturedLine.netAmount(), invoiceItemLine.netAmount());
        assertDecimalEquals("Captured invoice line tax", capturedLine.taxAmount(), invoiceItemLine.taxAmount());
        assertDecimalEquals("Captured invoice line gross", capturedLine.grossAmount(), invoiceItemLine.grossAmount());
        var invoiceShippingLine = invoice.lines().getLast();
        assertNull(invoiceShippingLine.salesOrderLineNumber());
        assertDecimalEquals("Captured shipping net", source.shipping().netAmount(), invoiceShippingLine.netAmount());
        assertDecimalEquals("Captured shipping tax", source.shipping().taxAmount(), invoiceShippingLine.taxAmount());
        assertDecimalEquals("Captured shipping gross", source.shipping().grossAmount(),
                invoiceShippingLine.grossAmount());
        var payment = receivables.payment(ADMIN, fixture.entityId(), result.paymentId());
        assertEquals(references.paymentReference(), payment.reference());
        assertEquals(ReceivablePaymentStatus.ALLOCATED, payment.status());
        assertEquals(invoice.id(), payment.allocations().getFirst().invoiceId());
        assertEquals(0, source.total().compareTo(payment.amount()));
        assertEquals(0, source.total().compareTo(payment.allocatedAmount()));
        assertEquals(0, payment.remainingAmount().signum());
        var trialBalance = accounting.trialBalance(ADMIN, fixture.entityId(), PRICED_ON);
        BigDecimal debits = trialBalance.stream().map(row -> row.debitTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = trialBalance.stream().map(row -> row.creditTotal())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, debits.compareTo(credits));

        int auditAfter = platform.audit(ADMIN).size();
        assertTrue(auditAfter > auditBefore);
        assertEquals(result, settle(source, references, PRICED_ON));
        assertEquals(auditAfter, platform.audit(ADMIN).size());
        assertThrows(IllegalArgumentException.class,
                () -> settle(source, references.withInvoiceReference(references.invoiceReference() + "-OTHER"), PRICED_ON));
        assertThrows(IllegalArgumentException.class,
                () -> settle(source, references, PRICED_ON.plusDays(1)));
        assertSettlementCounts(1);
    }

    /** WF-CHECKOUT-SETTLE-03/04: decline and non-owner callers create no downstream business effects. */
    @Test
    void declinedOrUnauthorizedCheckoutSettlementHasNoEffects() {
        StorefrontCheckoutSource declined = storefront.simulateCheckout(ADMIN, fixture.entityId(),
                "WF-SETTLE-DECLINED-" + fixture.suffix(), fixture.request(), StorefrontPaymentOutcome.DECLINED);
        SettlementReferences declinedReferences = settlementReferences("DECLINED-" + fixture.suffix());
        assertThrows(IllegalArgumentException.class, () -> settle(declined, declinedReferences, PRICED_ON));
        assertNoSettlementEffects(fixture.entityId());

        StorefrontCheckoutSource approved = approvedCheckout(fixture, "SETTLE-AUTH");
        SettlementReferences references = settlementReferences("AUTH-" + fixture.suffix());
        assertThrows(SecurityException.class,
                () -> workflow.settleApprovedCheckout(VIEWER, fixture.entityId(), approved.checkoutId(),
                        references.salesOrderReference(), references.shipmentReference(),
                        references.invoiceReference(), references.paymentReference(),
                        references.allocationReference(), PRICED_ON));
        assertNoSettlementEffects(fixture.entityId());
    }

    /** WF-CHECKOUT-SETTLE-05: closed-period rejection rolls back the complete simulated sale. */
    @Test
    void closedPeriodRejectsSettlementWithoutPartialEffects() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "SETTLE-CLOSED");
        prepareSettlement();
        long periodId = platform.fiscalPeriods(ADMIN, fixture.entityId()).getFirst().id();
        platform.closeFiscalPeriod(ADMIN, fixture.entityId(), periodId);
        SettlementReferences references = settlementReferences("CLOSED-" + fixture.suffix());
        int auditBefore = platform.audit(ADMIN).size();

        assertThrows(IllegalArgumentException.class, () -> settle(source, references, PRICED_ON));

        assertNoSettlementEffects(fixture.entityId());
        assertEquals(auditBefore, platform.audit(ADMIN).size());
    }

    /** WF-CHECKOUT-SETTLE-06: failure after the final audit rolls every owner back and allows an exact retry. */
    @Test
    void settlementAuditFailureRollsBackAllParticipantsThenRetries() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "SETTLE-ROLLBACK");
        prepareSettlement();
        SettlementReferences references = settlementReferences("ROLLBACK-" + fixture.suffix());
        int auditBefore = platform.audit(ADMIN).size();
        CheckoutWorkflowTestApplication.failAfterAudit(settlementAuditDescription(source, references));

        try {
            assertThrows(IllegalStateException.class, () -> settle(source, references, PRICED_ON));
        } finally {
            CheckoutWorkflowTestApplication.clearFault();
        }

        assertNoSettlementEffects(fixture.entityId());
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        CheckoutSettlementResult recovered = settle(source, references, PRICED_ON);
        assertEquals(source.checkoutId(), recovered.checkoutId());
        assertSettlementCounts(1);
    }

    /** WF-CHECKOUT-SETTLE-07: the durable source-to-payment result replays after a file-H2 reload. */
    @Test
    void settlementSurvivesFileDatabaseReload() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "SETTLE-RELOAD");
        prepareSettlement();
        SettlementReferences references = settlementReferences("RELOAD-" + fixture.suffix());
        CheckoutSettlementResult original = settle(source, references, PRICED_ON);

        try (ConfigurableApplicationContext reloaded = application(databaseUrl(), false)) {
            CheckoutWorkflowService reloadedWorkflow = reloaded.getBean(CheckoutWorkflowService.class);
            assertEquals(original, reloadedWorkflow.settleApprovedCheckout(ADMIN, fixture.entityId(),
                    source.checkoutId(), references.salesOrderReference(), references.shipmentReference(),
                    references.invoiceReference(), references.paymentReference(),
                    references.allocationReference(), PRICED_ON));
            assertEquals(1, reloaded.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT COUNT(*) FROM workflow_checkout_settlement WHERE entity_id = ? AND checkout_id = ?",
                    Integer.class, fixture.entityId(), source.checkoutId()));
        }
    }

    /** WF-CHECKOUT-SETTLE-08: concurrent exact settlement callers converge on one result and one payment. */
    @Test
    void concurrentExactSettlementCallersConverge() throws Exception {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "SETTLE-RACE");
        prepareSettlement();
        SettlementReferences references = settlementReferences("RACE-" + fixture.suffix());
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CheckoutSettlementResult first;
        CheckoutSettlementResult second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> settleAfterRelease(ready, start, source, references));
            var secondResult = executor.submit(() -> settleAfterRelease(ready, start, source, references));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first = firstResult.get(30, TimeUnit.SECONDS);
            second = secondResult.get(30, TimeUnit.SECONDS);
        }
        assertEquals(first, second);
        assertSettlementCounts(1);
    }

    /** WF-CHECKOUT-REFUND-01: partial return credits captured merchandise tax and leaves shipping untouched. */
    @Test
    void refundsPartialSettledCheckoutThroughOwnerApisAndReplaysDurableResult() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "REFUND");
        prepareSettlement();
        SettlementReferences settlementReferences = settlementReferences("REFUND-" + fixture.suffix());
        CheckoutSettlementResult settlement = settle(source, settlementReferences, PRICED_ON);
        var invoiceBefore = receivables.invoice(ADMIN, fixture.entityId(), settlement.invoiceId());
        var capturedInvoiceLine = invoiceBefore.lines().getFirst();
        jdbc.update("UPDATE pricing_price_book_item SET unit_price = ? WHERE entity_id = ? "
                        + "AND price_book_id = ? AND sku_id = ?",
                new BigDecimal("999.00"), fixture.entityId(), fixture.priceBookId(), fixture.skuId());
        CheckoutRefundRequest request = refundRequest("SUCCESS-" + fixture.suffix(), BigDecimal.ONE,
                ReturnCondition.RESTOCKABLE);
        int journalCountBefore = rows("accounting_journal", fixture.entityId());
        int auditBefore = platform.audit(ADMIN).size();

        CheckoutRefundResult result = workflow.returnAndRefundCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), request);

        assertEquals(source.checkoutId(), result.checkoutId());
        assertEquals(settlement.salesOrderId(), result.salesOrderId());
        assertEquals(settlement.shipmentId(), result.shipmentId());
        assertEquals(settlement.invoiceId(), result.invoiceId());
        assertEquals(settlement.paymentId(), result.paymentId());
        assertEquals(request.salesReturnReference(), result.salesReturnReference());
        assertEquals(request.fulfillmentReturnReference(), result.fulfillmentReturnReference());
        assertEquals(request.creditNoteReference(), result.creditNoteReference());
        assertEquals(request.refundReference(), result.refundReference());
        assertEquals(request.refundDate(), result.refundDate());
        assertEquals("EUR", result.currency());
        assertNotNull(result.returnCogsJournalId());
        assertTrue(result.inventoryValueRestored().signum() > 0);
        assertNotNull(result.recordedAt());

        var authorization = sales.returnAuthorization(ADMIN, fixture.entityId(), result.salesReturnId());
        assertEquals(SalesReturnStatus.APPROVED, authorization.status());
        var receipt = fulfillment.returnDocument(ADMIN, fixture.entityId(), result.fulfillmentReturnId());
        assertEquals("POSTED", receipt.status());
        assertEquals(ReturnCondition.RESTOCKABLE, receipt.lines().getFirst().condition());
        var disposition = returnPosting.customerReturnPostingResult(
                ADMIN, fixture.entityId(), result.fulfillmentReturnId());
        assertEquals(result.returnCogsJournalId(), disposition.returnCogsJournalId());
        assertEquals(request.destinationBinId(), disposition.destinationBinId());

        var refund = receivables.allocatedPaymentRefund(ADMIN, fixture.entityId(), request.refundReference());
        var credit = receivables.creditNote(ADMIN, fixture.entityId(), result.creditNoteId());
        assertEquals(result.refundId(), refund.id());
        assertEquals(ReceivableCreditStatus.POSTED, credit.status());
        assertEquals(1, credit.lines().size());
        assertEquals(capturedInvoiceLine.lineNumber(), credit.lines().getFirst().invoiceLineNumber());
        assertEquals(0, credit.lines().getFirst().quantity().compareTo(BigDecimal.ONE));
        assertEquals(0, capturedInvoiceLine.taxRate().compareTo(credit.lines().getFirst().taxRate()));
        assertEquals(capturedInvoiceLine.taxCategory(), credit.lines().getFirst().taxCategory());
        assertEquals(0, credit.netAmount().add(credit.taxAmount()).compareTo(credit.grossAmount()));
        assertTrue(credit.taxAmount().signum() > 0);
        assertTrue(result.refundAmount().compareTo(settlement.grossAmount()) < 0);
        assertEquals(0, result.refundAmount().compareTo(credit.grossAmount()));
        assertEquals(2, invoiceBefore.lines().size());
        var payment = receivables.payment(ADMIN, fixture.entityId(), result.paymentId());
        assertEquals(0, payment.refundedAmount().compareTo(result.refundAmount()));
        assertEquals(0, payment.allocatedAmount().compareTo(settlement.grossAmount().subtract(result.refundAmount())));
        assertEquals(0, payment.remainingAmount().signum());
        assertEquals(3, rows("accounting_journal", fixture.entityId()) - journalCountBefore);
        assertEquals(1, rows("workflow_checkout_refund", fixture.entityId()));
        assertEquals(1, rows("workflow_customer_return_posting", fixture.entityId()));
        int auditAfter = platform.audit(ADMIN).size();
        assertTrue(auditAfter > auditBefore);

        assertEquals(result, workflow.returnAndRefundCheckout(ADMIN, fixture.entityId(), source.checkoutId(), request));
        assertEquals(auditAfter, platform.audit(ADMIN).size());
        assertEquals(1, rows("receivables_allocated_payment_refund", fixture.entityId()));
        CheckoutRefundRequest conflicting = refundRequest("SUCCESS-" + fixture.suffix(),
                new BigDecimal("2.000"), ReturnCondition.RESTOCKABLE);
        assertThrows(IllegalArgumentException.class, () -> workflow.returnAndRefundCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), conflicting));
        assertEquals(1, rows("workflow_checkout_refund", fixture.entityId()));

        try (ConfigurableApplicationContext reloaded = application(databaseUrl(), false)) {
            CheckoutWorkflowService reloadedWorkflow = reloaded.getBean(CheckoutWorkflowService.class);
            assertEquals(result, reloadedWorkflow.returnAndRefundCheckout(
                    ADMIN, fixture.entityId(), source.checkoutId(), request));
            assertEquals(1, reloaded.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT COUNT(*) FROM workflow_checkout_refund WHERE entity_id = ? AND refund_reference = ?",
                    Integer.class, fixture.entityId(), request.refundReference()));
        }

        CheckoutRefundRequest secondRequest = refundRequest("SECOND-" + fixture.suffix(), BigDecimal.ONE,
                ReturnCondition.DAMAGED);
        CheckoutRefundResult secondResult = workflow.returnAndRefundCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), secondRequest);
        assertEquals(0, result.refundAmount().add(secondResult.refundAmount())
                .compareTo(capturedInvoiceLine.grossAmount()));
        var fullyRefundedPayment = receivables.payment(ADMIN, fixture.entityId(), result.paymentId());
        assertEquals(0, fullyRefundedPayment.refundedAmount().compareTo(capturedInvoiceLine.grossAmount()));
        assertEquals(0, fullyRefundedPayment.allocatedAmount()
                .compareTo(invoiceBefore.lines().getLast().grossAmount()));
        assertEquals(2, rows("workflow_checkout_refund", fixture.entityId()));
        assertEquals(2, rows("workflow_customer_return_posting", fixture.entityId()));
        assertEquals(2, rows("receivables_allocated_payment_refund", fixture.entityId()));
    }

    /** WF-CHECKOUT-REFUND-02: audit failure rolls the return, inventory, credit and cash effects back together. */
    @Test
    void refundAuditFailureRollsBackEveryOwnerThenAllowsExactRetry() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "REFUND-ROLLBACK");
        prepareSettlement();
        SettlementReferences settlementReferences = settlementReferences("REFUND-ROLLBACK-" + fixture.suffix());
        settle(source, settlementReferences, PRICED_ON);
        CheckoutRefundRequest request = refundRequest("ROLLBACK-" + fixture.suffix(), BigDecimal.ONE,
                ReturnCondition.DAMAGED);
        int journalCountBefore = rows("accounting_journal", fixture.entityId());
        int auditBefore = platform.audit(ADMIN).size();
        CheckoutWorkflowTestApplication.failAfterAudit(refundAuditDescription(source, request));

        try {
            assertThrows(IllegalStateException.class, () -> workflow.returnAndRefundCheckout(
                    ADMIN, fixture.entityId(), source.checkoutId(), request));
        } finally {
            CheckoutWorkflowTestApplication.clearFault();
        }

        assertNoCheckoutReturnEffects(fixture.entityId());
        assertEquals(journalCountBefore, rows("accounting_journal", fixture.entityId()));
        assertEquals(auditBefore, platform.audit(ADMIN).size());
        CheckoutRefundResult recovered = workflow.returnAndRefundCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), request);
        assertEquals(source.checkoutId(), recovered.checkoutId());
        assertEquals(1, rows("workflow_checkout_refund", fixture.entityId()));
        assertEquals(1, rows("receivables_allocated_payment_refund", fixture.entityId()));
    }

    /** WF-CHECKOUT-REFUND-03: settlement locking converges concurrent exact refund callers on one set of effects. */
    @Test
    void concurrentExactCheckoutRefundCallersConverge() throws Exception {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "REFUND-RACE");
        prepareSettlement();
        SettlementReferences settlementReferences = settlementReferences("REFUND-RACE-" + fixture.suffix());
        settle(source, settlementReferences, PRICED_ON);
        CheckoutRefundRequest request = refundRequest("RACE-" + fixture.suffix(), BigDecimal.ONE,
                ReturnCondition.DAMAGED);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CheckoutRefundResult first;
        CheckoutRefundResult second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> refundAfterRelease(ready, start, source, request));
            var secondResult = executor.submit(() -> refundAfterRelease(ready, start, source, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first = firstResult.get(30, TimeUnit.SECONDS);
            second = secondResult.get(30, TimeUnit.SECONDS);
        }
        assertEquals(first, second);
        assertNull(first.returnCogsJournalId());
        assertEquals(0, first.inventoryValueRestored().signum());
        assertEquals(1, rows("workflow_checkout_refund", fixture.entityId()));
        assertEquals(1, rows("workflow_customer_return_posting", fixture.entityId()));
        assertEquals(1, rows("receivables_allocated_payment_refund", fixture.entityId()));
        assertEquals(1, rows("receivables_payment_refund", fixture.entityId()));
    }

    /** WF-CHECKOUT-REFUND-04: declined purchases and non-owner personas cannot create return or refund effects. */
    @Test
    void declinedOrUnauthorizedCheckoutRefundHasNoReturnEffects() {
        StorefrontCheckoutSource declined = storefront.simulateCheckout(ADMIN, fixture.entityId(),
                "WF-REFUND-DECLINED-" + fixture.suffix(), fixture.request(), StorefrontPaymentOutcome.DECLINED);
        CheckoutRefundRequest declinedRequest = refundRequest("DECLINED-" + fixture.suffix(), BigDecimal.ONE,
                ReturnCondition.DAMAGED);
        assertThrows(IllegalArgumentException.class, () -> workflow.returnAndRefundCheckout(
                ADMIN, fixture.entityId(), declined.checkoutId(), declinedRequest));
        assertNoSettlementEffects(fixture.entityId());
        assertNoCheckoutReturnEffects(fixture.entityId());

        StorefrontCheckoutSource approved = approvedCheckout(fixture, "REFUND-AUTH");
        prepareSettlement();
        SettlementReferences settlementReferences = settlementReferences("REFUND-AUTH-" + fixture.suffix());
        settle(approved, settlementReferences, PRICED_ON);
        CheckoutRefundRequest request = refundRequest("AUTH-" + fixture.suffix(), BigDecimal.ONE,
                ReturnCondition.DAMAGED);
        String otherAdminId = "other-refund-" + fixture.suffix();
        platform.createLocalPersona(ADMIN, otherAdminId, "Other checkout administrator", Actor.Role.ADMIN);
        Actor otherAdmin = new Actor(otherAdminId, Actor.Role.ADMIN);
        assertThrows(SecurityException.class, () -> workflow.returnAndRefundCheckout(
                VIEWER, fixture.entityId(), approved.checkoutId(), request));
        assertThrows(IllegalArgumentException.class, () -> workflow.returnAndRefundCheckout(
                otherAdmin, fixture.entityId(), approved.checkoutId(), request));
        long otherEntityId = createEntity(platform, "WFRF-OTHER-" + fixture.suffix());
        assertThrows(IllegalArgumentException.class, () -> workflow.returnAndRefundCheckout(
                ADMIN, otherEntityId, approved.checkoutId(), request));
        assertNoCheckoutReturnEffects(fixture.entityId());
        assertNoCheckoutReturnEffects(otherEntityId);
    }

    /** Declined, legacy-incomplete, foreign-persona, foreign-entity and currency-mismatched sources fail closed. */
    @Test
    void rejectsIneligibleSourcesAndCallersWithoutCreatingSalesEffects() {
        StorefrontCheckoutSource declined = storefront.simulateCheckout(ADMIN, fixture.entityId(),
                "WF-DECLINED-" + fixture.suffix(), fixture.request(), StorefrontPaymentOutcome.DECLINED);
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), declined.checkoutId(), "WF-DECLINED-ORDER-" + fixture.suffix()));

        var incomplete = storefront.simulateCheckout(ADMIN, fixture.entityId(),
                "WF-LEGACY-" + fixture.suffix(), fixture.accountId(), fixture.priceBookId(),
                fixture.couponCode(), "EUR", "DE", PRICED_ON, StorefrontPaymentOutcome.APPROVED);
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), incomplete.id(), "WF-LEGACY-ORDER-" + fixture.suffix()));

        StorefrontCheckoutSource approved = approvedCheckout(fixture, "AUTH");
        String otherAdminId = "other-checkout-" + fixture.suffix();
        platform.createLocalPersona(ADMIN, otherAdminId, "Other checkout administrator", Actor.Role.ADMIN);
        Actor otherAdmin = new Actor(otherAdminId, Actor.Role.ADMIN);
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                otherAdmin, fixture.entityId(), approved.checkoutId(), "WF-FOREIGN-" + fixture.suffix()));
        assertThrows(SecurityException.class, () -> workflow.consumeApprovedCheckout(
                VIEWER, fixture.entityId(), approved.checkoutId(), "WF-VIEWER-" + fixture.suffix()));

        long otherEntityId = createEntity(platform, "WFC-OTHER-" + fixture.suffix());
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, otherEntityId, approved.checkoutId(), "WF-ENTITY-" + fixture.suffix()));

        StorefrontCheckoutSource mismatched = approvedCheckout(fixture, "CURRENCY");
        jdbc.update("UPDATE legal_entity SET currency = 'GBP' WHERE id = ?", fixture.entityId());
        int auditsBefore = platform.audit(ADMIN).size();
        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), mismatched.checkoutId(), "WF-CURRENCY-" + fixture.suffix()));
        assertEquals(auditsBefore, platform.audit(ADMIN).size());
        assertNoSalesEffects(fixture.entityId());
    }

    /** A later reservation failure rolls the draft and Workflow link back; freeing stock permits a clean retry. */
    @Test
    void insufficientStockRollsBackTheOrderAndAllowsRetry() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "STOCK");
        long blockerOrder = sales.createOrder(ADMIN, fixture.entityId(), "WF-BLOCKER-" + fixture.suffix(),
                fixture.accountId(), fixture.priceBookId(), PRICED_ON, "DE",
                List.of(new SalesOrderLineRequest(fixture.skuId(), new BigDecimal("10.000000"), null, null)));
        sales.submitOrder(ADMIN, fixture.entityId(), blockerOrder);
        long blockerReservation = sales.reserveLine(ADMIN, fixture.entityId(), blockerOrder, 1,
                "WF-BLOCKER-RESERVATION-" + fixture.suffix(), new BigDecimal("10.000000"), PRICED_ON, null, null);
        int orderCount = rows("sales_order", fixture.entityId());

        assertThrows(IllegalArgumentException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), "WF-STOCK-ORDER-" + fixture.suffix()));
        assertEquals(orderCount, rows("sales_order", fixture.entityId()));
        assertEquals(0, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(1, sales.reservations(ADMIN, fixture.entityId(), blockerOrder).size());
        sales.releaseReservation(ADMIN, fixture.entityId(), blockerReservation, "Release checkout stock fixture");

        CheckoutConsumptionResult recovered = workflow.consumeApprovedCheckout(ADMIN, fixture.entityId(),
                source.checkoutId(), "WF-STOCK-ORDER-" + fixture.suffix());
        assertEquals(1, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(2, rows("sales_order", fixture.entityId()));
        assertEquals(1, sales.reservations(ADMIN, fixture.entityId(), recovered.salesOrderId()).size());
    }

    /** A failure after the Workflow audit write rolls the Sales order, reservation and consumption row back. */
    @Test
    void workflowAuditFailureRollsBackAllParticipantsThenRetries() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "AUDIT");
        String reference = "WF-AUDIT-ORDER-" + fixture.suffix();
        int auditBefore = platform.audit(ADMIN).size();
        CheckoutWorkflowTestApplication.failAfterAudit("Storefront checkout " + source.checkoutId()
                + " consumed as Sales order " + reference);

        assertThrows(IllegalStateException.class, () -> workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), reference));

        assertEquals(auditBefore, platform.audit(ADMIN).size());
        assertNoSalesEffects(fixture.entityId());
        CheckoutWorkflowTestApplication.clearFault();
        CheckoutConsumptionResult recovered = workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), reference);
        assertEquals(1, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(1, rows("sales_order", fixture.entityId()));
        assertEquals(1, sales.reservations(ADMIN, fixture.entityId(), recovered.salesOrderId()).size());
    }

    /** Concurrent exact consumers converge on one durable source, Sales order and reservation. */
    @Test
    void concurrentExactConsumersConverge() throws Exception {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "RACE");
        String reference = "WF-RACE-ORDER-" + fixture.suffix();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        CheckoutConsumptionResult first;
        CheckoutConsumptionResult second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> consumeAfterRelease(ready, start, source.checkoutId(), reference));
            var secondResult = executor.submit(() -> consumeAfterRelease(ready, start, source.checkoutId(), reference));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first = firstResult.get(30, TimeUnit.SECONDS);
            second = secondResult.get(30, TimeUnit.SECONDS);
        }
        assertEquals(first, second);
        assertEquals(1, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(1, rows("sales_order", fixture.entityId()));
        assertEquals(1, sales.reservations(ADMIN, fixture.entityId(), first.salesOrderId()).size());
        assertEquals(first, workflow.consumeApprovedCheckout(ADMIN, fixture.entityId(), source.checkoutId(), reference));
    }

    /** Workflow consumption and its exact retry survive reopening the file-H2 database. */
    @Test
    void consumptionSurvivesFileDatabaseReload() {
        StorefrontCheckoutSource source = approvedCheckout(fixture, "RELOAD");
        String reference = "WF-RELOAD-ORDER-" + fixture.suffix();
        CheckoutConsumptionResult consumed = workflow.consumeApprovedCheckout(
                ADMIN, fixture.entityId(), source.checkoutId(), reference);

        try (ConfigurableApplicationContext reloaded = application(databaseUrl(), false)) {
            CheckoutWorkflowService reloadedWorkflow = reloaded.getBean(CheckoutWorkflowService.class);
            assertEquals(consumed, reloadedWorkflow.consumeApprovedCheckout(
                    ADMIN, fixture.entityId(), source.checkoutId(), reference));
            assertEquals(1, reloaded.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT COUNT(*) FROM workflow_checkout_consumption WHERE entity_id = ? AND checkout_id = ?",
                    Integer.class, fixture.entityId(), source.checkoutId()));
        }
    }

    /** Current Workflow migrations upgrade a populated V23008 database without changing its source or entity data. */
    @Test
    void migrationUpgradesExistingDatabaseAndPreservesSource() {
        String upgradeUrl = "jdbc:h2:file:" + temporaryDirectory.resolve("checkout-upgrade").toAbsolutePath()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
        StorefrontCheckoutSource source;
        Fixture upgradeFixture;
        try (ConfigurableApplicationContext beforeMigration = application(upgradeUrl, true)) {
            JdbcTemplate upgradeJdbc = beforeMigration.getBean(JdbcTemplate.class);
            assertFalse(tableExists(upgradeJdbc, "WORKFLOW_CHECKOUT_CONSUMPTION"));
            assertFalse(tableExists(upgradeJdbc, "WORKFLOW_CHECKOUT_SETTLEMENT"));
            assertFalse(tableExists(upgradeJdbc, "WORKFLOW_CHECKOUT_REFUND"));
            upgradeFixture = createFixture(beforeMigration.getBean(PlatformService.class),
                    beforeMigration.getBean(CrmService.class), beforeMigration.getBean(CatalogService.class),
                    beforeMigration.getBean(PricingService.class), beforeMigration.getBean(InventoryService.class),
                    beforeMigration.getBean(StorefrontService.class), "UPGRADE");
            source = beforeMigration.getBean(StorefrontService.class).simulateCheckout(ADMIN,
                    upgradeFixture.entityId(), "WF-UPGRADE-SOURCE", upgradeFixture.request(),
                    StorefrontPaymentOutcome.APPROVED);
        }

        try (ConfigurableApplicationContext afterMigration = application(upgradeUrl, false)) {
            JdbcTemplate upgradeJdbc = afterMigration.getBean(JdbcTemplate.class);
            assertTrue(tableExists(upgradeJdbc, "WORKFLOW_CHECKOUT_CONSUMPTION"));
            assertTrue(tableExists(upgradeJdbc, "WORKFLOW_CHECKOUT_SETTLEMENT"));
            assertTrue(tableExists(upgradeJdbc, "WORKFLOW_CHECKOUT_REFUND"));
            assertEquals(1, upgradeJdbc.queryForObject("SELECT COUNT(*) FROM legal_entity WHERE id = ?",
                    Integer.class, upgradeFixture.entityId()));
            StorefrontService upgradeStorefront = afterMigration.getBean(StorefrontService.class);
            assertEquals(source, upgradeStorefront.checkoutSource(ADMIN, upgradeFixture.entityId(), source.checkoutId()));
            CheckoutConsumptionResult result = afterMigration.getBean(CheckoutWorkflowService.class)
                    .consumeApprovedCheckout(ADMIN, upgradeFixture.entityId(), source.checkoutId(), "WF-UPGRADE-ORDER");
            assertEquals(source.checkoutId(), result.checkoutId());
            assertEquals(1, upgradeJdbc.queryForObject(
                    "SELECT COUNT(*) FROM workflow_checkout_consumption WHERE entity_id = ?",
                    Integer.class, upgradeFixture.entityId()));
        }
    }

    private Fixture createFixture(PlatformService fixturePlatform, CrmService fixtureCrm,
                                  CatalogService fixtureCatalog, PricingService fixturePricing,
                                  InventoryService fixtureInventory, StorefrontService fixtureStorefront,
                                  String suffix) {
        long entityId = createEntity(fixturePlatform, "WFCHK-" + suffix);
        String customerCode = "WFCHK-CUST-" + suffix;
        long accountId = fixtureCrm.createAccount(ADMIN, entityId, customerCode, "Checkout customer " + suffix,
                AccountType.ORGANIZATION, null, customerCode + "-ID", null);
        fixtureCrm.setCreditStatus(ADMIN, entityId, accountId, CreditStatus.APPROVED);
        long billToId = fixtureCrm.createAddress(ADMIN, entityId, accountId, AddressType.BILLING,
                "1 Checkout billing " + suffix, "", "Berlin", "", "10115", "DE");
        long shipToId = fixtureCrm.createAddress(ADMIN, entityId, accountId, AddressType.SHIPPING,
                "2 Checkout shipping " + suffix, "", "Berlin", "", "10117", "DE");

        String family = "WFCHK-FAMILY-" + suffix;
        String category = "WFCHK-CATEGORY-" + suffix;
        String skuCode = "WFCHK-SKU-" + suffix;
        String unitCode = "EA";
        fixtureCatalog.createFamily(ADMIN, entityId, family, "Checkout family " + suffix);
        fixtureCatalog.createCategory(ADMIN, entityId, category, "Checkout category " + suffix, null);
        fixtureCatalog.createUnit(ADMIN, entityId, unitCode, "Each", "COUNT", BigDecimal.ONE);
        long skuId = fixtureCatalog.createProduct(ADMIN, entityId, skuCode, "Checkout product " + suffix,
                family, category, unitCode, TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        fixtureCatalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);
        long publication = fixtureCatalog.createPublication(ADMIN, entityId, "WFCHK-B2C-" + suffix,
                "Checkout publication " + suffix, CatalogChannel.B2C);
        fixtureCatalog.includeSku(ADMIN, entityId, publication, skuId);
        fixtureCatalog.changePublicationStatus(ADMIN, entityId, publication, PublicationStatus.ACTIVE);

        String taxCategory = "WFCHK-VAT-" + suffix;
        fixturePricing.createTaxCategory(ADMIN, entityId, taxCategory, "Checkout VAT " + suffix);
        fixturePricing.createTaxRule(ADMIN, entityId, taxCategory, new BigDecimal("20.0000"), false,
                PRICED_ON.minusDays(1), PRICED_ON.plusYears(1));
        long priceBookId = fixturePricing.createPriceBook(ADMIN, entityId, "WFCHK-BOOK-" + suffix,
                "Checkout price book " + suffix, PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        fixturePricing.setBookItem(ADMIN, entityId, priceBookId, skuId, new BigDecimal("25.00"), taxCategory);
        fixturePricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);
        fixturePricing.setShippingRule(ADMIN, entityId, PricingChannel.B2C, "DE", "USD",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, taxCategory);
        fixturePricing.setFxRate(ADMIN, entityId, "USD", "EUR", PRICED_ON.minusDays(2),
                new BigDecimal("0.90000000"));
        long promotion = fixturePricing.createPromotion(ADMIN, entityId, "WFCHK-PROMO-" + suffix,
                "Checkout promotion " + suffix, skuId, DiscountKind.PERCENT,
                new BigDecimal("10.00"), 10, true, PRICED_ON, PRICED_ON);
        fixturePricing.changePromotionStatus(ADMIN, entityId, promotion, PricingStatus.ACTIVE);
        String couponCode = "WFCHK-COUPON-" + suffix;
        long coupon = fixturePricing.createCoupon(ADMIN, entityId, couponCode, "Checkout coupon " + suffix,
                DiscountKind.FIXED, new BigDecimal("5.00"), PRICED_ON, PRICED_ON);
        fixturePricing.changeCouponStatus(ADMIN, entityId, coupon, PricingStatus.ACTIVE);

        long warehouseId = fixtureInventory.createWarehouse(ADMIN, entityId, "WFCHK-WH-" + suffix,
                "Checkout warehouse " + suffix, null);
        long binId = fixtureInventory.createBin(ADMIN, entityId, warehouseId, "MAIN", "Checkout main bin");
        long receipt = fixtureInventory.createReceipt(ADMIN, entityId, "WFRCPT-" + suffix,
                binId, PRICED_ON, "Checkout stock fixture",
                List.of(new StockItemRequest(skuId, new BigDecimal("10.000000"), unitCode,
                        new BigDecimal("4.00"), null, null, List.of(), "Checkout workflow test stock")));
        fixtureInventory.postReceipt(ADMIN, entityId, receipt);
        fixtureStorefront.setCartQuantity(ADMIN, entityId, skuId, new BigDecimal("2.000"));
        StorefrontCheckoutRequest request = new StorefrontCheckoutRequest(accountId, priceBookId, couponCode, "EUR",
                PRICED_ON, billToId, 1, shipToId, 1, "STANDARD_DELIVERY");
        return new Fixture(suffix, entityId, accountId, priceBookId, skuId, binId, skuCode, unitCode,
                taxCategory, couponCode, request);
    }

    private StorefrontCheckoutSource approvedCheckout(Fixture checkoutFixture, String key) {
        return storefront.simulateCheckout(ADMIN, checkoutFixture.entityId(),
                "WF-" + key + "-" + checkoutFixture.suffix(), checkoutFixture.request(),
                StorefrontPaymentOutcome.APPROVED);
    }

    private void prepareSettlement() {
        int year = PRICED_ON.getYear();
        platform.createFiscalPeriod(ADMIN, fixture.entityId(), "WFSET-FY-" + fixture.suffix(),
                LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        long cash = accounting.createAccount(ADMIN, fixture.entityId(), "1000", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long receivablesAccount = accounting.createAccount(ADMIN, fixture.entityId(), "1100", "Trade receivables",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long inventoryAccount = accounting.createAccount(ADMIN, fixture.entityId(), "1200", "Inventory",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long outputVat = accounting.createAccount(ADMIN, fixture.entityId(), "2200", "Output VAT payable",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        long revenue = accounting.createAccount(ADMIN, fixture.entityId(), "4000", "Sales revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE, null);
        long cogs = accounting.createAccount(ADMIN, fixture.entityId(), "5000", "Cost of goods sold",
                org.kitchensink.erp.accounting.api.AccountType.EXPENSE, null);
        accounting.mapAccount(ADMIN, fixture.entityId(), AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, fixture.entityId(), AccountRole.ACCOUNTS_RECEIVABLE, receivablesAccount);
        accounting.mapAccount(ADMIN, fixture.entityId(), AccountRole.INVENTORY, inventoryAccount);
        accounting.mapAccount(ADMIN, fixture.entityId(), AccountRole.OUTPUT_VAT, outputVat);
        accounting.mapAccount(ADMIN, fixture.entityId(), AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, fixture.entityId(), AccountRole.COGS, cogs);
    }

    private SettlementReferences settlementReferences(String suffix) {
        return new SettlementReferences("WFSET-ORDER-" + suffix, "WFSET-SHIP-" + suffix,
                "WFSET-INVOICE-" + suffix, "WFSET-PAYMENT-" + suffix, "WFSET-ALLOC-" + suffix);
    }

    private CheckoutSettlementResult settle(StorefrontCheckoutSource source, SettlementReferences references,
                                              LocalDate settlementDate) {
        return workflow.settleApprovedCheckout(ADMIN, source.entityId(), source.checkoutId(),
                references.salesOrderReference(), references.shipmentReference(), references.invoiceReference(),
                references.paymentReference(), references.allocationReference(), settlementDate);
    }

    private CheckoutSettlementResult settleAfterRelease(CountDownLatch ready, CountDownLatch start,
                                                         StorefrontCheckoutSource source,
                                                         SettlementReferences references) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent settlement timed out.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting to settle checkout.", exception);
        }
        return settle(source, references, PRICED_ON);
    }

    private String settlementAuditDescription(StorefrontCheckoutSource source, SettlementReferences references) {
        return "Storefront checkout " + source.checkoutId() + " settled as Sales order "
                + references.salesOrderReference() + ", shipment " + references.shipmentReference()
                + ", invoice " + references.invoiceReference() + " and payment " + references.paymentReference();
    }

    private CheckoutRefundRequest refundRequest(String suffix, BigDecimal quantity, ReturnCondition condition) {
        return new CheckoutRefundRequest("WFRET-SALES-" + suffix, "WFRET-SOURCE-" + suffix,
                "Customer return " + suffix, "WFRET-FULFILL-" + suffix, "WFRET-CREDIT-" + suffix,
                "WFRET-REFUND-" + suffix, fixture.binId(), PRICED_ON.plusDays(1),
                List.of(new CheckoutRefundLineRequest(1, quantity, condition, "Inspected " + suffix)));
    }

    private CheckoutRefundResult refundAfterRelease(CountDownLatch ready, CountDownLatch start,
                                                     StorefrontCheckoutSource source,
                                                     CheckoutRefundRequest request) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent refund timed out.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting to refund checkout.", exception);
        }
        return workflow.returnAndRefundCheckout(ADMIN, fixture.entityId(), source.checkoutId(), request);
    }

    private String refundAuditDescription(StorefrontCheckoutSource source, CheckoutRefundRequest request) {
        return "Storefront checkout " + source.checkoutId() + " return " + request.salesReturnReference()
                + " credited as " + request.creditNoteReference() + " and refunded as " + request.refundReference();
    }

    private void assertSettlementCounts(int expected) {
        assertEquals(expected, rows("workflow_checkout_settlement", fixture.entityId()));
        assertEquals(expected, rows("workflow_checkout_consumption", fixture.entityId()));
        assertEquals(expected, rows("sales_order", fixture.entityId()));
        assertEquals(expected, rows("fulfillment_pick_wave", fixture.entityId()));
        assertEquals(expected, rows("fulfillment_shipment", fixture.entityId()));
        assertEquals(expected, rows("workflow_shipment_cost_posting_run", fixture.entityId()));
        assertEquals(expected, rows("receivables_invoice", fixture.entityId()));
        assertEquals(expected, rows("receivables_payment", fixture.entityId()));
    }

    private void assertNoSettlementEffects(long entityId) {
        assertNoSalesEffects(entityId);
        assertEquals(0, rows("workflow_checkout_settlement", entityId));
        assertEquals(0, rows("fulfillment_pick_wave", entityId));
        assertEquals(0, rows("fulfillment_shipment", entityId));
        assertEquals(0, rows("workflow_shipment_cost_posting_run", entityId));
    }

    private void assertNoCheckoutReturnEffects(long entityId) {
        assertEquals(0, rows("workflow_checkout_refund", entityId));
        assertEquals(0, rows("workflow_customer_return_posting", entityId));
        assertEquals(0, rows("sales_return_authorization", entityId));
        assertEquals(0, rows("fulfillment_return_receipt", entityId));
        assertEquals(0, rows("receivables_credit_note", entityId));
        assertEquals(0, rows("receivables_allocated_payment_refund", entityId));
        assertEquals(0, rows("receivables_payment_refund", entityId));
    }

    private void assertCompleteSalesSnapshot(StorefrontCheckoutSource source, long salesOrderId) {
        Map<String, Object> header = jdbc.queryForMap("SELECT source_checkout_id, source_actor_id, "
                        + "source_snapshot_version, source_currency, currency, functional_currency, fx_rate, fx_as_of, "
                        + "bill_to_address_id, bill_to_revision, bill_to_line1, ship_to_address_id, ship_to_revision, "
                        + "ship_to_line1, shipping_option_code, shipping_net, shipping_tax, shipping_gross, "
                        + "source_merchandise_net, source_total, merchandise_net, merchandise_tax, total "
                        + "FROM sales_order_checkout_source WHERE entity_id = ? AND order_id = ?",
                source.entityId(), salesOrderId);
        assertEquals(source.checkoutId(), ((Number) header.get("source_checkout_id")).longValue());
        assertEquals(source.sourceActorId(), header.get("source_actor_id"));
        assertEquals(1, ((Number) header.get("source_snapshot_version")).intValue());
        assertEquals("USD", header.get("source_currency").toString().trim());
        assertEquals("EUR", header.get("currency").toString().trim());
        assertEquals("EUR", header.get("functional_currency").toString().trim());
        assertDecimalEquals("FX rate", new BigDecimal("0.90000000"), header.get("fx_rate"));
        assertEquals(java.sql.Date.valueOf(PRICED_ON.minusDays(2)), header.get("fx_as_of"));
        assertEquals(source.billTo().crmAddressId(), ((Number) header.get("bill_to_address_id")).longValue());
        assertEquals(source.billTo().crmRevision(), ((Number) header.get("bill_to_revision")).intValue());
        assertEquals(source.billTo().line1(), header.get("bill_to_line1"));
        assertEquals(source.shipTo().crmAddressId(), ((Number) header.get("ship_to_address_id")).longValue());
        assertEquals(source.shipTo().crmRevision(), ((Number) header.get("ship_to_revision")).intValue());
        assertEquals(source.shipTo().line1(), header.get("ship_to_line1"));
        assertEquals("STANDARD_DELIVERY", header.get("shipping_option_code"));
        assertDecimalEquals("Shipping net", source.shipping().netAmount(), header.get("shipping_net"));
        assertDecimalEquals("Shipping tax", source.shipping().taxAmount(), header.get("shipping_tax"));
        assertDecimalEquals("Shipping gross", source.shipping().grossAmount(), header.get("shipping_gross"));
        assertDecimalEquals("Source merchandise net", source.sourceMerchandiseNet(),
                header.get("source_merchandise_net"));
        assertDecimalEquals("Source total", source.sourceTotal(), header.get("source_total"));
        assertDecimalEquals("Target merchandise net", source.merchandiseNet(), header.get("merchandise_net"));
        assertDecimalEquals("Target merchandise tax", source.merchandiseTax(), header.get("merchandise_tax"));
        assertDecimalEquals("Target total", source.total(), header.get("total"));

        var sourceLine = source.lines().getFirst();
        Map<String, Object> line = jdbc.queryForMap("SELECT sku_code, description, unit_code, quantity, "
                        + "source_base_unit_price, source_effective_unit_price, source_subtotal, "
                        + "source_promotion_discount, source_coupon_discount, source_discount, source_net_amount, "
                        + "source_tax_amount, source_gross_amount, target_base_unit_price, target_effective_unit_price, "
                        + "target_subtotal, target_discount, tax_category, tax_rule_id, tax_rate, tax_inclusive, "
                        + "promotion_code, coupon_code FROM sales_order_checkout_source_line "
                        + "WHERE entity_id = ? AND order_id = ? AND line_number = ?",
                source.entityId(), salesOrderId, sourceLine.lineNumber());
        assertEquals(sourceLine.sku(), line.get("sku_code"));
        assertEquals(sourceLine.itemName(), line.get("description"));
        assertEquals(sourceLine.unitCode(), line.get("unit_code"));
        assertDecimalEquals("Quantity", sourceLine.quantity(), line.get("quantity"));
        assertDecimalEquals("Source base unit price", sourceLine.sourceBaseUnitPrice(), line.get("source_base_unit_price"));
        assertDecimalEquals("Source effective unit price", sourceLine.sourceEffectiveUnitPrice(),
                line.get("source_effective_unit_price"));
        assertDecimalEquals("Source subtotal", sourceLine.sourceSubtotal(), line.get("source_subtotal"));
        assertDecimalEquals("Source promotion discount", sourceLine.sourcePromotionDiscount(),
                line.get("source_promotion_discount"));
        assertDecimalEquals("Source coupon discount", sourceLine.sourceCouponDiscount(),
                line.get("source_coupon_discount"));
        assertDecimalEquals("Source discount", sourceLine.sourceDiscount(), line.get("source_discount"));
        assertDecimalEquals("Source net", sourceLine.sourceNetAmount(), line.get("source_net_amount"));
        assertDecimalEquals("Source tax", sourceLine.sourceTaxAmount(), line.get("source_tax_amount"));
        assertDecimalEquals("Source gross", sourceLine.sourceGrossAmount(), line.get("source_gross_amount"));
        assertDecimalEquals("Target base unit price", sourceLine.targetBaseUnitPrice(),
                line.get("target_base_unit_price"));
        assertDecimalEquals("Target effective unit price", sourceLine.targetEffectiveUnitPrice(),
                line.get("target_effective_unit_price"));
        assertDecimalEquals("Target subtotal", sourceLine.targetSubtotal(), line.get("target_subtotal"));
        assertDecimalEquals("Target discount", sourceLine.targetDiscount(), line.get("target_discount"));
        assertEquals(sourceLine.taxCategory(), line.get("tax_category"));
        assertEquals(sourceLine.taxRuleId(), ((Number) line.get("tax_rule_id")).longValue());
        assertDecimalEquals("Tax rate", sourceLine.taxRatePercent(), line.get("tax_rate"));
        assertEquals(sourceLine.taxInclusive(), line.get("tax_inclusive"));
        assertEquals(sourceLine.promotionCode(), line.get("promotion_code"));
        assertEquals(sourceLine.couponCode(), line.get("coupon_code"));
    }

    private CheckoutConsumptionResult consumeAfterRelease(CountDownLatch ready, CountDownLatch start,
                                                           long checkoutId, String reference) {
        ready.countDown();
        try {
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrent consume timed out.");
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted waiting to consume checkout.", exception);
        }
        return workflow.consumeApprovedCheckout(ADMIN, fixture.entityId(), checkoutId, reference);
    }

    private void assertNoSalesEffects(long entityId) {
        assertEquals(0, rows("workflow_checkout_consumption", entityId));
        assertEquals(0, rows("sales_order", entityId));
        assertEquals(0, rows("sales_order_checkout_source", entityId));
        assertEquals(0, rows("sales_order_reservation", entityId));
        assertEquals(0, rows("receivables_invoice", entityId));
        assertEquals(0, rows("receivables_payment", entityId));
        assertEquals(0, rows("accounting_journal", entityId));
    }

    private void assertDecimalEquals(String label, BigDecimal expected, Object actual) {
        assertTrue(actual instanceof BigDecimal, label + " is stored as a decimal");
        assertEquals(0, expected.compareTo((BigDecimal) actual), label);
    }

    private int rows(String table, long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Integer.class, entityId);
    }

    private static long createEntity(PlatformService fixturePlatform, String code) {
        fixturePlatform.createLegalEntity(ADMIN, code, "Checkout test entity " + code, "EUR");
        return fixturePlatform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private static ConfigurableApplicationContext application(String databaseUrl, boolean stopAtV23008) {
        var builder = new SpringApplicationBuilder(CheckoutWorkflowTestApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + databaseUrl,
                        "spring.datasource.username=sa", "spring.datasource.password=",
                        "spring.flyway.locations=" + MIGRATIONS, "spring.flyway.out-of-order=true",
                        "spring.flyway.validate-on-migrate=true", "spring.aop.proxy-target-class=false",
                        "spring.main.banner-mode=off");
        if (stopAtV23008) builder.properties("spring.flyway.target=23008");
        return builder.run();
    }

    private static String databaseUrl() {
        return "jdbc:h2:file:" + temporaryDirectory.resolve("checkout-workflow").toAbsolutePath()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000";
    }

    private boolean tableExists(JdbcTemplate fixtureJdbc, String tableName) {
        return fixtureJdbc.queryForObject("SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = ?", Integer.class, tableName) > 0;
    }
}