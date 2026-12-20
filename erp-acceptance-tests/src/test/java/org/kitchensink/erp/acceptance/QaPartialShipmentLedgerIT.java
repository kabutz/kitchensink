// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.FinancialSourceDrilldown;
import org.kitchensink.erp.accounting.api.JournalEntry;
import org.kitchensink.erp.accounting.api.JournalLine;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReservation;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.workflow.api.MovementCostPostingStatus;
import org.kitchensink.erp.workflow.api.MovementLineCostPosting;
import org.kitchensink.erp.workflow.api.ShipmentCostPostingRun;
import org.kitchensink.erp.workflow.api.ShipmentPostingWorkflowService;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Reconciles two partial FIFO shipments, rollback recovery, and receivable journals after restart. */
class QaPartialShipmentLedgerIT {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Instant CLOCK_TIME = Instant.parse("2030-07-05T12:00:00Z");
    private static final LocalDate FIRST_SHIPMENT_DATE = LocalDate.of(2030, 7, 1);
    private static final LocalDate SECOND_SHIPMENT_DATE = LocalDate.of(2030, 7, 2);
    private static final BigDecimal FIRST_LAYER_QUANTITY = new BigDecimal("2");
    private static final BigDecimal SECOND_LAYER_QUANTITY = new BigDecimal("2");
    private static final BigDecimal FIRST_LAYER_UNIT_COST = new BigDecimal("10.00");
    private static final BigDecimal SECOND_LAYER_UNIT_COST = new BigDecimal("20.00");
    private static final BigDecimal UNIT_PRICE = new BigDecimal("50.00");
    private static final BigDecimal VAT_RATE = new BigDecimal("20.00");
    private static final String UNIT = "QA251-EA";
    private static final String SKU = "QA251-SKU";
    private static final String TAX_CATEGORY = "QA251-VAT20";
    private static final String CUSTOMER_REFERENCE = "QA251-CUSTOMER";
    private static final String FIRST_INVOICE_REFERENCE = "QA251-AR-ONE";
    private static final String FIRST_INVOICE_KEY = "QA251-AR-KEY-ONE";
    private static final String SECOND_INVOICE_REFERENCE = "QA251-AR-TWO";
    private static final String SECOND_INVOICE_KEY = "QA251-AR-KEY-TWO";
    private static final int PAYMENT_TERMS_DAYS = 14;

    /** Verifies rollback, retry, partial billing and source idempotency over a file-backed restart. */
    @Test
    void partialShipmentFailurePreservesFifoSalesAndReceivablesAcrossRestart(@TempDir Path temporary)
            throws ClassNotFoundException {
        Path database = temporary.resolve("qa-partial-shipment-ledger").toAbsolutePath().normalize();
        Scenario scenario;

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            scenario = createAndPostScenario(context);
            assertFinalState(context, scenario);
        }

        try (ConfigurableApplicationContext context = startDatabase(database)) {
            assertReplayAndDurability(context, scenario);
        }
    }

    /** Builds both packed shipments, injects a missing COGS mapping, then recovers through public APIs. */
    private static Scenario createAndPostScenario(ConfigurableApplicationContext context) {
        PlatformService platform = context.getBean(PlatformService.class);
        CrmService crm = context.getBean(CrmService.class);
        CatalogService catalog = context.getBean(CatalogService.class);
        PricingService pricing = context.getBean(PricingService.class);
        InventoryService inventory = context.getBean(InventoryService.class);
        SalesService sales = context.getBean(SalesService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        ShipmentPostingWorkflowService workflow = context.getBean(ShipmentPostingWorkflowService.class);

        long entityId = platform.legalEntities(ADMIN).getFirst().id();
        if (platform.fiscalPeriodOn(ADMIN, entityId, FIRST_SHIPMENT_DATE).isEmpty()) {
            platform.createFiscalPeriod(ADMIN, entityId, "QA251-FY2030",
                    LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
        long customerId = crm.createAccount(ADMIN, entityId, CUSTOMER_REFERENCE,
                "QA partial shipment customer", AccountType.ORGANIZATION,
                null, "QA251-CUSTOMER-ID", null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);

        catalog.createFamily(ADMIN, entityId, "QA251-FAMILY", "QA partial shipment parts");
        catalog.createCategory(ADMIN, entityId, "QA251-CATEGORY", "QA partial shipment item", null);
        catalog.createUnit(ADMIN, entityId, UNIT, "QA each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entityId, SKU, "Fictional replacement pump",
                "QA251-FAMILY", "QA251-CATEGORY", UNIT, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entityId, skuId, CatalogLifecycle.ACTIVE);

        pricing.createTaxCategory(ADMIN, entityId, TAX_CATEGORY, "Exclusive QA VAT");
        pricing.createTaxRule(ADMIN, entityId, TAX_CATEGORY, VAT_RATE, false,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long priceBookId = pricing.createPriceBook(ADMIN, entityId, "QA251-BOOK",
                "QA partial shipment book", PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entityId, priceBookId, skuId, UNIT_PRICE, TAX_CATEGORY);
        pricing.changePriceBookStatus(ADMIN, entityId, priceBookId, PricingStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, entityId, "QA251-WH",
                "QA partial shipment warehouse", null);
        long binId = inventory.createBin(ADMIN, entityId, warehouseId, "QA251-BIN", "FIFO pick bin");
        postReceipt(inventory, entityId, binId, skuId, "QA251-RECEIPT-ONE",
                FIRST_LAYER_QUANTITY, FIRST_LAYER_UNIT_COST, FIRST_SHIPMENT_DATE.minusDays(2));
        postReceipt(inventory, entityId, binId, skuId, "QA251-RECEIPT-TWO",
                SECOND_LAYER_QUANTITY, SECOND_LAYER_UNIT_COST, FIRST_SHIPMENT_DATE.minusDays(1));

        InventoryValuation openingValuation = inventory.valuation(ADMIN, entityId, warehouseId);
        assertValuation(openingValuation, skuId, "4", "60.00");
        assertStock(inventory, entityId, warehouseId, binId, "4", "0", "4");

        long salesOrderId = sales.createOrder(ADMIN, entityId, "QA251-SALES-ORDER", customerId,
                priceBookId, FIRST_SHIPMENT_DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, new BigDecimal("3"), null, null)));
        sales.submitOrder(ADMIN, entityId, salesOrderId);
        long firstReservationId = sales.reserveLine(ADMIN, entityId, salesOrderId, 1,
                "QA251-RESERVATION-ONE", BigDecimal.ONE, FIRST_SHIPMENT_DATE, null, null);
        long secondReservationId = sales.reserveLine(ADMIN, entityId, salesOrderId, 1,
                "QA251-RESERVATION-TWO", new BigDecimal("2"), SECOND_SHIPMENT_DATE, null, null);
        long firstShipmentId = createPackedShipment(fulfillment, entityId, salesOrderId,
                firstReservationId, BigDecimal.ONE, "QA251-WAVE-ONE", "QA251-SHIP-ONE", "QA251-PARCEL-ONE");
        long secondShipmentId = createPackedShipment(fulfillment, entityId, salesOrderId,
                secondReservationId, new BigDecimal("2"), "QA251-WAVE-TWO", "QA251-SHIP-TWO",
                "QA251-PARCEL-TWO");
        SalesOrder order = sales.order(ADMIN, entityId, salesOrderId);
        assertMoney("3.000000", order.lines().getFirst().orderedQuantity());
        assertMoney("150.00", order.netAmount());
        assertMoney("30.00", order.taxAmount());
        assertMoney("180.00", order.grossAmount());
        assertEquals("PACKED", fulfillment.shipment(ADMIN, entityId, firstShipmentId).status());
        assertEquals("PACKED", fulfillment.shipment(ADMIN, entityId, secondShipmentId).status());
        assertStock(inventory, entityId, warehouseId, binId, "4", "3", "1");

        ShipmentCostPostingRun firstRun = workflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, firstShipmentId, FIRST_SHIPMENT_DATE);
        assertShipmentPosting(context, firstRun, FIRST_SHIPMENT_DATE, "1", "10.00");
        assertEquals("CONFIRMED", fulfillment.shipment(ADMIN, entityId, firstShipmentId).status());
        assertEquals("PACKED", fulfillment.shipment(ADMIN, entityId, secondShipmentId).status());
        assertSalesQuantities(sales, entityId, salesOrderId, "1", "0");
        assertReservation(sales, entityId, salesOrderId, firstReservationId, "FULFILLED", true);
        assertReservation(sales, entityId, salesOrderId, secondReservationId, "ACTIVE", false);
        InventoryValuation afterFirstShipment = inventory.valuation(ADMIN, entityId, warehouseId);
        assertValuation(afterFirstShipment, skuId, "3", "50.00");
        assertStock(inventory, entityId, warehouseId, binId, "3", "2", "1");

        receivables.configurePaymentTerms(ADMIN, entityId, PAYMENT_TERMS_DAYS);
        long firstInvoiceId = createAndPostInvoice(receivables, entityId, customerId, salesOrderId,
                firstShipmentId, FIRST_INVOICE_REFERENCE, FIRST_INVOICE_KEY,
                FIRST_SHIPMENT_DATE, "1");
        ReceivableInvoice firstInvoice = receivables.invoice(ADMIN, entityId, firstInvoiceId);
        assertInvoice(firstInvoice, customerId, salesOrderId, firstShipmentId, FIRST_INVOICE_REFERENCE,
                FIRST_INVOICE_KEY, FIRST_SHIPMENT_DATE, "1", "50.00", "10.00", "60.00");
        assertSalesQuantities(sales, entityId, salesOrderId, "1", "1");
        assertPostedInvoiceJournal(accounting, entityId, firstInvoice, "60.00", "50.00", "10.00");
        assertTrialBalance(accounting, entityId, FIRST_SHIPMENT_DATE,
                "10.00", "60.00", "50.00", "10.00");
        assertEquals(1, shipmentJournalCount(accounting, entityId));

        long cogsAccountId = accounting.requireMappedAccount(ADMIN, entityId, AccountRole.COGS).id();
        accounting.clearAccountMapping(ADMIN, entityId, AccountRole.COGS);
        try {
            assertThrows(IllegalArgumentException.class, () -> workflow.confirmShipmentAndPostCogs(
                    ADMIN, entityId, secondShipmentId, SECOND_SHIPMENT_DATE));
        } finally {
            accounting.mapAccount(ADMIN, entityId, AccountRole.COGS, cogsAccountId);
        }

        assertEquals(firstRun, workflow.shipmentCostPostingRun(ADMIN, entityId, firstRun.runId()));
        assertEquals(firstInvoice, receivables.invoice(ADMIN, entityId, firstInvoiceId));
        assertEquals("CONFIRMED", fulfillment.shipment(ADMIN, entityId, firstShipmentId).status());
        assertEquals("PACKED", fulfillment.shipment(ADMIN, entityId, secondShipmentId).status());
        assertSalesQuantities(sales, entityId, salesOrderId, "1", "1");
        assertReservation(sales, entityId, salesOrderId, firstReservationId, "FULFILLED", true);
        assertReservation(sales, entityId, salesOrderId, secondReservationId, "ACTIVE", false);
        assertTrue(fulfillment.shipmentStockEffects(ADMIN, entityId, secondShipmentId).isEmpty());
        assertEquals(3, inventory.searchMovements(ADMIN, entityId, SKU, 0, 20).entries().size());
        assertValuation(inventory.valuation(ADMIN, entityId, warehouseId), skuId, "3", "50.00");
        assertStock(inventory, entityId, warehouseId, binId, "3", "2", "1");
        assertEquals(1, shipmentJournalCount(accounting, entityId));
        assertEquals(1, receivables.searchInvoices(ADMIN, entityId, "QA251-AR",
                ReceivableInvoiceStatus.POSTED, 0, 10).entries().size());
        assertTrialBalance(accounting, entityId, FIRST_SHIPMENT_DATE,
                "10.00", "60.00", "50.00", "10.00");

        ShipmentCostPostingRun secondRun = workflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, secondShipmentId, SECOND_SHIPMENT_DATE);
        assertShipmentPosting(context, secondRun, SECOND_SHIPMENT_DATE, "2", "30.00");
        assertEquals("CONFIRMED", fulfillment.shipment(ADMIN, entityId, secondShipmentId).status());
        assertSalesQuantities(sales, entityId, salesOrderId, "3", "1");
        assertReservation(sales, entityId, salesOrderId, firstReservationId, "FULFILLED", true);
        assertReservation(sales, entityId, salesOrderId, secondReservationId, "FULFILLED", true);
        InventoryValuation finalValuation = inventory.valuation(ADMIN, entityId, warehouseId);
        assertValuation(finalValuation, skuId, "1", "20.00");
        assertMoney("40.00", openingValuation.totalValue().subtract(finalValuation.totalValue()));
        assertMoney("40.00", firstRun.postings().getFirst().cogsAmount()
                .add(secondRun.postings().getFirst().cogsAmount()));
        assertStock(inventory, entityId, warehouseId, binId, "1", "0", "1");

        long secondInvoiceId = createAndPostInvoice(receivables, entityId, customerId, salesOrderId,
                secondShipmentId, SECOND_INVOICE_REFERENCE, SECOND_INVOICE_KEY,
                SECOND_SHIPMENT_DATE, "2");
        ReceivableInvoice secondInvoice = receivables.invoice(ADMIN, entityId, secondInvoiceId);
        assertInvoice(secondInvoice, customerId, salesOrderId, secondShipmentId, SECOND_INVOICE_REFERENCE,
                SECOND_INVOICE_KEY, SECOND_SHIPMENT_DATE, "2", "100.00", "20.00", "120.00");
        assertSalesQuantities(sales, entityId, salesOrderId, "3", "3");

        assertEquals(firstRun, workflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, firstShipmentId, FIRST_SHIPMENT_DATE));
        assertEquals(secondRun, workflow.confirmShipmentAndPostCogs(
                ADMIN, entityId, secondShipmentId, SECOND_SHIPMENT_DATE));
        assertEquals(firstInvoiceId, receivables.createSalesInvoice(ADMIN, entityId,
                FIRST_INVOICE_REFERENCE, FIRST_INVOICE_KEY, salesOrderId, FIRST_SHIPMENT_DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, firstShipmentId))));
        assertEquals(secondInvoiceId, receivables.createSalesInvoice(ADMIN, entityId,
                SECOND_INVOICE_REFERENCE, SECOND_INVOICE_KEY, salesOrderId, SECOND_SHIPMENT_DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), secondShipmentId))));
        assertEquals(firstInvoice, receivables.invoice(ADMIN, entityId, firstInvoiceId));
        assertEquals(secondInvoice, receivables.invoice(ADMIN, entityId, secondInvoiceId));

        return new Scenario(entityId, customerId, skuId, warehouseId, binId, salesOrderId,
                firstReservationId, secondReservationId, firstShipmentId, secondShipmentId,
                openingValuation, firstRun, secondRun, firstInvoice, secondInvoice);
    }

    /** Creates and posts one FIFO receipt without asserting a receipt-accrual journal. */
    private static void postReceipt(InventoryService inventory, long entityId, long binId, long skuId,
                                    String reference, BigDecimal quantity, BigDecimal unitCost, LocalDate date) {
        long receiptId = inventory.createReceipt(ADMIN, entityId, reference, binId, date,
                "Independent FIFO cost layer", List.of(new StockItemRequest(skuId, quantity, UNIT,
                        unitCost, null, null, List.of(), "Distinct acceptance FIFO layer")));
        inventory.postReceipt(ADMIN, entityId, receiptId);
    }

    /** Reserves, picks, parcels and packs one shipment through public Sales and Fulfillment APIs. */
    private static long createPackedShipment(FulfillmentService fulfillment, long entityId,
                                             long salesOrderId, long reservationId,
                                             BigDecimal quantity,
                                             String waveReference, String shipmentReference,
                                             String parcelReference) {
        long waveId = fulfillment.createPickWave(ADMIN, entityId, waveReference,
                salesOrderId, List.of(reservationId));
        fulfillment.releasePickWave(ADMIN, entityId, waveId);
        fulfillment.recordPick(ADMIN, entityId, waveId, 1, quantity);
        long shipmentId = fulfillment.createShipment(ADMIN, entityId, shipmentReference, waveId,
                "QA acceptance recipient", "1 Fictional Road", "Bonn", "53111", "DE");
        long parcelId = fulfillment.createParcel(ADMIN, entityId, shipmentId, parcelReference,
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, entityId, shipmentId, parcelId, 1, quantity);
        var rates = fulfillment.simulateRates(ADMIN, entityId, shipmentId, shipmentReference + "-RATE");
        fulfillment.selectRate(ADMIN, entityId, shipmentId, rates.getFirst().id());
        fulfillment.markPacked(ADMIN, entityId, shipmentId);
        return shipmentId;
    }

    /** Creates and posts a Receivables invoice for one shipment's shipped order-line quantity. */
    private static long createAndPostInvoice(ReceivablesService receivables, long entityId,
                                             long customerId, long salesOrderId, long shipmentId,
                                             String reference, String sourceKey,
                                             LocalDate invoiceDate, String quantity) {
        long invoiceId = receivables.createSalesInvoice(ADMIN, entityId, reference, sourceKey,
                salesOrderId, invoiceDate, List.of(new ReceivableInvoiceLineRequest(1,
                        new BigDecimal(quantity), shipmentId)));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        assertEquals(customerId, receivables.invoice(ADMIN, entityId, invoiceId).accountId());
        return invoiceId;
    }

    /** Verifies the exact physical movement and its one-line COGS source journal. */
    private static void assertShipmentPosting(ConfigurableApplicationContext context,
                                              ShipmentCostPostingRun run, LocalDate shippedOn,
                                              String quantity, String cogsAmount) {
        InventoryService inventory = context.getBean(InventoryService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        assertEquals(shippedOn, run.shippedOn());
        assertEquals(1, run.postings().size());
        MovementLineCostPosting posting = run.postings().getFirst();
        assertEquals(MovementCostPostingStatus.POSTED, posting.status());
        assertEquals(shippedOn, posting.movementDate());
        assertEquals("EUR", posting.currency());
        assertMoney(cogsAmount, posting.cogsAmount());
        InventoryMovement movement = inventory.movement(ADMIN, run.entityId(), posting.inventoryMovementId());
        assertEquals(shippedOn, movement.movementDate());
        assertEquals(1, movement.lines().size());
        assertEquals(posting.movementLineNumber(), movement.lines().getFirst().lineNumber());
        assertMoney(quantity, movement.lines().getFirst().quantity());
        assertMoney(cogsAmount, movement.lines().getFirst().extendedCost());
        List<FulfillmentStockEffect> effects = fulfillment.shipmentStockEffects(
                ADMIN, run.entityId(), run.shipmentId());
        assertEquals(1, effects.size());
        FulfillmentStockEffect effect = effects.getFirst();
        assertEquals(run.shipmentId(), effect.shipmentId());
        assertEquals(posting.inventoryMovementId(), effect.inventoryMovementId());
        assertEquals(posting.movementLineNumber(), effect.inventoryMovementLineNumber());
        assertEquals(posting.inventoryMovementId(), effect.sourceIssueMovementId());
        assertEquals(posting.movementLineNumber(), effect.sourceIssueMovementLineNumber());
        assertMoney(quantity, effect.quantity());
        assertMoney("-" + cogsAmount, effect.stockValueChange());
        assertEquals(shippedOn, effect.movementDate());
        assertEquals("EUR", effect.currency());
        assertJournal(accounting, run.entityId(), "SHIPMENT_COGS",
                posting.inventoryMovementId() + ":" + posting.movementLineNumber(), shippedOn, Map.of(
                        AccountRole.COGS, new ExpectedLine(cogsAmount, "0.00"),
                        AccountRole.INVENTORY, new ExpectedLine("0.00", cogsAmount)));
    }

    /** Checks posted invoice snapshots, tax, balance and source identity. */
    private static void assertInvoice(ReceivableInvoice invoice, long customerId, long salesOrderId,
                                      long shipmentId, String reference, String sourceKey, LocalDate invoiceDate,
                                      String quantity, String net, String tax, String gross) {
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertEquals(ReceivableInvoiceSourceType.SALES, invoice.sourceType());
        assertEquals(reference, invoice.reference());
        assertEquals(sourceKey, invoice.sourceKey());
        assertEquals(customerId, invoice.accountId());
        assertEquals(salesOrderId, invoice.salesOrderId());
        assertEquals("EUR", invoice.currency());
        assertEquals(invoiceDate, invoice.invoiceDate());
        assertEquals(invoiceDate.plusDays(PAYMENT_TERMS_DAYS), invoice.dueDate());
        assertMoney(gross, invoice.openBalance());
        assertMoney(net, invoice.netAmount());
        assertMoney(tax, invoice.taxAmount());
        assertMoney(gross, invoice.grossAmount());
        assertEquals(1, invoice.lines().size());
        ReceivableInvoiceLine line = invoice.lines().getFirst();
        assertEquals(1, line.salesOrderLineNumber());
        assertEquals(shipmentId, line.shipmentId());
        assertMoney(quantity, line.quantity());
        assertMoney("50.00", line.unitPrice());
        assertEquals(TAX_CATEGORY, line.taxCategory());
        assertMoney("20.00", line.taxRate());
        assertFalse(line.taxInclusive());
        assertMoney(net, line.netAmount());
        assertMoney(tax, line.taxAmount());
        assertMoney(gross, line.grossAmount());
    }

    /** Rechecks durable runs, shipments, invoices, movements, source journals and balances after restart. */
    private static void assertReplayAndDurability(ConfigurableApplicationContext context, Scenario scenario) {
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        ShipmentPostingWorkflowService workflow = context.getBean(ShipmentPostingWorkflowService.class);

        assertEquals(scenario.firstRun(), workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.firstShipmentId(), FIRST_SHIPMENT_DATE));
        assertEquals(scenario.secondRun(), workflow.confirmShipmentAndPostCogs(
                ADMIN, scenario.entityId(), scenario.secondShipmentId(), SECOND_SHIPMENT_DATE));
        assertEquals(scenario.firstInvoice().id(), receivables.createSalesInvoice(ADMIN, scenario.entityId(),
                FIRST_INVOICE_REFERENCE, FIRST_INVOICE_KEY, scenario.salesOrderId(), FIRST_SHIPMENT_DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, scenario.firstShipmentId()))));
        assertEquals(scenario.secondInvoice().id(), receivables.createSalesInvoice(ADMIN, scenario.entityId(),
                SECOND_INVOICE_REFERENCE, SECOND_INVOICE_KEY, scenario.salesOrderId(), SECOND_SHIPMENT_DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), scenario.secondShipmentId()))));
        assertFinalState(context, scenario);
    }

    /** Confirms the final order, inventory valuation, receivables and exact ledger activity. */
    private static void assertFinalState(ConfigurableApplicationContext context, Scenario scenario) {
        InventoryService inventory = context.getBean(InventoryService.class);
        SalesService sales = context.getBean(SalesService.class);
        FulfillmentService fulfillment = context.getBean(FulfillmentService.class);
        ReceivablesService receivables = context.getBean(ReceivablesService.class);
        AccountingService accounting = context.getBean(AccountingService.class);
        ShipmentPostingWorkflowService workflow = context.getBean(ShipmentPostingWorkflowService.class);

        assertEquals(scenario.firstRun(), workflow.shipmentCostPostingRun(
                ADMIN, scenario.entityId(), scenario.firstRun().runId()));
        assertEquals(scenario.secondRun(), workflow.shipmentCostPostingRun(
                ADMIN, scenario.entityId(), scenario.secondRun().runId()));
        assertSalesQuantities(sales, scenario.entityId(), scenario.salesOrderId(), "3", "3");
        assertReservation(sales, scenario.entityId(), scenario.salesOrderId(),
                scenario.firstReservationId(), "FULFILLED", true);
        assertReservation(sales, scenario.entityId(), scenario.salesOrderId(),
                scenario.secondReservationId(), "FULFILLED", true);
        assertEquals("CONFIRMED", fulfillment.shipment(ADMIN, scenario.entityId(),
                scenario.firstShipmentId()).status());
        assertEquals("CONFIRMED", fulfillment.shipment(ADMIN, scenario.entityId(),
                scenario.secondShipmentId()).status());
        ReceivableInvoice firstInvoice = receivables.invoice(ADMIN, scenario.entityId(), scenario.firstInvoice().id());
        ReceivableInvoice secondInvoice = receivables.invoice(ADMIN, scenario.entityId(), scenario.secondInvoice().id());
        assertEquals(scenario.firstInvoice(), firstInvoice);
        assertEquals(scenario.secondInvoice(), secondInvoice);
        assertInvoice(firstInvoice, scenario.customerId(), scenario.salesOrderId(),
                scenario.firstShipmentId(), FIRST_INVOICE_REFERENCE, FIRST_INVOICE_KEY,
                FIRST_SHIPMENT_DATE, "1", "50.00", "10.00", "60.00");
        assertInvoice(secondInvoice, scenario.customerId(), scenario.salesOrderId(),
                scenario.secondShipmentId(), SECOND_INVOICE_REFERENCE, SECOND_INVOICE_KEY,
                SECOND_SHIPMENT_DATE, "2", "100.00", "20.00", "120.00");
        assertEquals(2, receivables.searchInvoices(ADMIN, scenario.entityId(), "QA251-AR",
                ReceivableInvoiceStatus.POSTED, 0, 10).entries().size());
        assertValuation(inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()),
                scenario.skuId(), "1", "20.00");
        assertStock(inventory, scenario.entityId(), scenario.warehouseId(), scenario.binId(), "1", "0", "1");
        assertMoney("40.00", scenario.openingValuation().totalValue()
                .subtract(inventory.valuation(ADMIN, scenario.entityId(), scenario.warehouseId()).totalValue()));
        assertEquals(4, inventory.searchMovements(ADMIN, scenario.entityId(), SKU, 0, 20).entries().size());
        assertFinalFinancialTotals(accounting, scenario.entityId());
        assertPostedInvoiceJournal(accounting, scenario.entityId(), firstInvoice,
                "60.00", "50.00", "10.00");
        assertPostedInvoiceJournal(accounting, scenario.entityId(), secondInvoice,
                "120.00", "100.00", "20.00");
        assertShipmentPosting(context, scenario.firstRun(), FIRST_SHIPMENT_DATE, "1", "10.00");
        assertShipmentPosting(context, scenario.secondRun(), SECOND_SHIPMENT_DATE, "2", "30.00");
        assertEquals(2, shipmentJournalCount(accounting, scenario.entityId()));
    }

    /** Checks ordered, shipped and invoiced quantities through the public Sales contract. */
    private static void assertSalesQuantities(SalesService sales, long entityId, long orderId,
                                              String shipped, String invoiced) {
        SalesOrder order = sales.order(ADMIN, entityId, orderId);
        assertMoney("3.000000", order.lines().getFirst().orderedQuantity());
        assertMoney(shipped + ".000000", order.lines().getFirst().shippedQuantity());
        assertMoney(invoiced + ".000000", order.lines().getFirst().invoicedQuantity());
    }

    /** Checks the two persisted reservation states by stable public identifiers. */
    private static void assertReservation(SalesService sales, long entityId, long orderId,
                                         long reservationId, String status, boolean hasMovement) {
        SalesReservation reservation = sales.reservations(ADMIN, entityId, orderId).stream()
                .filter(candidate -> candidate.id() == reservationId).findFirst().orElseThrow();
        assertEquals(status, reservation.status());
        if (hasMovement) {
            assertTrue(reservation.inventoryMovementId() != null && reservation.inventoryMovementId() > 0);
        } else {
            assertNull(reservation.inventoryMovementId());
        }
    }

    /** Asserts quantity, reservation and availability from the entity-scoped stock query. */
    private static void assertStock(InventoryService inventory, long entityId, long warehouseId,
                                    long binId, String onHand, String reserved, String available) {
        List<InventoryBalance> balances = inventory.searchStock(ADMIN, entityId, SKU,
                warehouseId, binId, 0, 10).entries();
        assertEquals(1, balances.size());
        assertMoney(onHand, balances.getFirst().onHand());
        assertMoney(reserved, balances.getFirst().reserved());
        assertMoney(available, balances.getFirst().available());
    }

    /** Asserts independently calculated FIFO quantity and remaining value. */
    private static void assertValuation(InventoryValuation valuation, long skuId,
                                        String quantity, String value) {
        assertMoney(value, valuation.totalValue());
        assertEquals(1, valuation.rows().size());
        assertEquals(skuId, valuation.rows().getFirst().skuId());
        assertMoney(quantity, valuation.rows().getFirst().quantity());
        assertMoney(value, valuation.rows().getFirst().value());
    }

    /** Checks COGS, AR, revenue and VAT without assuming an opening receipt-accrual journal. */
    private static void assertFinalFinancialTotals(AccountingService accounting, long entityId) {
        assertTrialBalance(accounting, entityId, SECOND_SHIPMENT_DATE,
                "40.00", "180.00", "150.00", "30.00");
    }

    /** Verifies the inclusive trial balance through an explicit business cutoff. */
    private static void assertTrialBalance(AccountingService accounting, long entityId, LocalDate asOf,
                                          String cogs, String receivables, String revenue, String outputVat) {
        List<TrialBalanceRow> rows = accounting.trialBalance(ADMIN, entityId, asOf);
        assertAccountTotals(rows, accounting, entityId, AccountRole.COGS,
                cogs, "0.00", cogs, "0.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.ACCOUNTS_RECEIVABLE,
                receivables, "0.00", receivables, "0.00");
        assertAccountTotals(rows, accounting, entityId, AccountRole.REVENUE,
                "0.00", revenue, "0.00", revenue);
        assertAccountTotals(rows, accounting, entityId, AccountRole.OUTPUT_VAT,
                "0.00", outputVat, "0.00", outputVat);
    }

    /** Resolves each public role mapping and checks posted debit, credit and ending balances. */
    private static void assertAccountTotals(List<TrialBalanceRow> rows, AccountingService accounting,
                                            long entityId, AccountRole role, String debitTotal,
                                            String creditTotal, String debitBalance, String creditBalance) {
        long accountId = accounting.requireMappedAccount(ADMIN, entityId, role).id();
        TrialBalanceRow row = rows.stream().filter(candidate -> candidate.accountId() == accountId)
                .findFirst().orElseThrow();
        assertMoney(debitTotal, row.debitTotal());
        assertMoney(creditTotal, row.creditTotal());
        assertMoney(debitBalance, row.debitBalance());
        assertMoney(creditBalance, row.creditBalance());
    }

    /** Checks exactly one source journal with expected account lines and effective date. */
    private static void assertJournal(AccountingService accounting, long entityId, String sourceType,
                                      String sourceReference, LocalDate journalDate,
                                      Map<AccountRole, ExpectedLine> expectedLines) {
        FinancialSourceDrilldown source = accounting.sourceJournals(ADMIN, entityId,
                sourceType, sourceReference, 0, 10);
        assertEquals(1L, source.totalJournalCount());
        assertEquals(1, source.journals().entries().size());
        JournalEntry journal = source.journals().entries().getFirst();
        assertEquals(JournalStatus.POSTED, journal.status());
        assertEquals(entityId, journal.entityId());
        assertEquals(sourceType, journal.sourceType());
        assertEquals(sourceReference, journal.sourceReference());
        assertEquals(journalDate, journal.journalDate());
        assertEquals(expectedLines.size(), journal.lines().size());
        for (Map.Entry<AccountRole, ExpectedLine> expected : expectedLines.entrySet()) {
            long accountId = accounting.requireMappedAccount(ADMIN, entityId, expected.getKey()).id();
            JournalLine line = journal.lines().stream().filter(candidate -> candidate.accountId() == accountId)
                    .findFirst().orElseThrow();
            assertMoney(expected.getValue().debit(), line.debit());
            assertMoney(expected.getValue().credit(), line.credit());
        }
        BigDecimal debits = journal.lines().stream().map(JournalLine::debit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credits = journal.lines().stream().map(JournalLine::credit)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(debits.toPlainString(), credits);
    }

    /** Asserts the invoice's posted AR, revenue and VAT journal. */
    private static void assertPostedInvoiceJournal(AccountingService accounting, long entityId,
                                                   ReceivableInvoice invoice, String gross,
                                                   String net, String vat) {
        assertEquals("CUSTOMER-INVOICE", accounting.journal(ADMIN, entityId, invoice.journalId()).sourceType());
        assertJournal(accounting, entityId, "CUSTOMER-INVOICE", invoice.reference(), invoice.invoiceDate(),
                Map.of(AccountRole.ACCOUNTS_RECEIVABLE, new ExpectedLine(gross, "0.00"),
                        AccountRole.REVENUE, new ExpectedLine("0.00", net),
                        AccountRole.OUTPUT_VAT, new ExpectedLine("0.00", vat)));
    }

    /** Counts the posted shipment journals to detect leaked or duplicate COGS effects. */
    private static int shipmentJournalCount(AccountingService accounting, long entityId) {
        return accounting.searchJournals(ADMIN, entityId, "Shipment cost of goods sold",
                JournalStatus.POSTED, 0, 20).entries().size();
    }

    /** Compares money and quantities by value without requiring incidental BigDecimal scales. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    /** Starts the real application on a disposable file-backed H2 database with controlled business clocks. */
    private static ConfigurableApplicationContext startDatabase(Path database) throws ClassNotFoundException {
        String databaseUrl = "jdbc:h2:file:" + database + ";DB_CLOSE_ON_EXIT=FALSE";
        Clock clock = Clock.fixed(CLOCK_TIME, ZoneOffset.UTC);
        Class<?> application = Class.forName("org.kitchensink.erp.app.KitchenSinkApplication");
        return new SpringApplicationBuilder(application)
                .initializers(context -> context.addBeanFactoryPostProcessor(beanFactory -> {
                    beanFactory.registerSingleton("salesClock", clock);
                    beanFactory.registerSingleton("fulfillmentClock", clock);
                    beanFactory.registerSingleton("receivablesClock", clock);
                }))
                .run("--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--server.port=0",
                        "--erp.demo.seed=false",
                        "--spring.main.banner-mode=off",
                        "--logging.level.root=ERROR");
    }

    private record ExpectedLine(String debit, String credit) {}

    private record Scenario(long entityId, long customerId, long skuId, long warehouseId, long binId,
                            long salesOrderId, long firstReservationId, long secondReservationId,
                            long firstShipmentId, long secondShipmentId, InventoryValuation openingValuation,
                            ShipmentCostPostingRun firstRun, ShipmentCostPostingRun secondRun,
                            ReceivableInvoice firstInvoice, ReceivableInvoice secondInvoice) {}
}