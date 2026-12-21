// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivableSalesShippingCharge;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Independently verifies captured checkout shipping through public Receivables contracts. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_shipping_independent_qa;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration"
})
class ReceivablesShippingIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final long ENTITY_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;

    private String suffix;
    private String unitCode;
    private String taxCategory;
    private long accountId;
    private long skuId;
    private long priceBookId;
    private long taxRuleId;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        if (platform.fiscalPeriods(ADMIN, ENTITY_ID).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, ENTITY_ID, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        accountId = crm.createAccount(ADMIN, ENTITY_ID, code("CUSTOMER"), "Fictional shipping customer " + suffix,
                AccountType.ORGANIZATION, null, code("CUSTOMER-ID"), null);
        crm.setCreditStatus(ADMIN, ENTITY_ID, accountId, CreditStatus.APPROVED);

        String family = code("FAMILY");
        String category = code("CATEGORY");
        unitCode = code("EA");
        catalog.createFamily(ADMIN, ENTITY_ID, family, "Fictional shipping family " + suffix);
        catalog.createCategory(ADMIN, ENTITY_ID, category, "Fictional shipping category " + suffix, null);
        catalog.createUnit(ADMIN, ENTITY_ID, unitCode, "Fictional each " + suffix, "COUNT", BigDecimal.ONE);
        skuId = catalog.createProduct(ADMIN, ENTITY_ID, code("SKU"), "Fictional low-value item " + suffix,
                family, category, unitCode, TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, ENTITY_ID, skuId, CatalogLifecycle.ACTIVE);

        taxCategory = code("VAT20");
        pricing.createTaxCategory(ADMIN, ENTITY_ID, taxCategory, "Captured shipping QA VAT " + suffix);
        pricing.createTaxRule(ADMIN, ENTITY_ID, taxCategory, new BigDecimal("20.0000"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        taxRuleId = pricing.taxRule(ADMIN, ENTITY_ID, taxCategory, DATE).id();
        priceBookId = pricing.createPriceBook(ADMIN, ENTITY_ID, code("BOOK"), "Fictional shipping book " + suffix,
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, ENTITY_ID, priceBookId, skuId, new BigDecimal("0.03"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, ENTITY_ID, priceBookId, PricingStatus.ACTIVE);
    }

    @Test
    void roundedCapturedShippingPostsAndSettlesExactGrossAndOrdinaryInvoiceRemainsUnchanged() {
        long orderId = shippedOrder(DATE);
        var itemLines = List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null));
        var shipping = capturedShipping("0.03", "0.01", "0.04");
        String reference = code("SHIP-INV");
        String sourceKey = code("SHIP-KEY");
        long invoiceId = receivables.createSalesInvoiceWithShipping(ADMIN, ENTITY_ID, reference, sourceKey,
                orderId, DATE, itemLines, shipping);

        var draft = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertEquals(ReceivableInvoiceSourceType.SALES, draft.sourceType());
        assertEquals("EUR", draft.currency());
        assertEquals(new BigDecimal("0.06"), draft.netAmount()); // EUR 0.03 item + EUR 0.03 shipping
        assertEquals(new BigDecimal("0.02"), draft.taxAmount()); // each EUR 0.03 net line rounds 0.006 to EUR 0.01
        assertEquals(new BigDecimal("0.08"), draft.grossAmount());
        assertEquals(2, draft.lines().size());
        var item = draft.lines().getFirst();
        assertEquals(new BigDecimal("0.03"), item.netAmount());
        assertEquals(new BigDecimal("0.01"), item.taxAmount());
        assertEquals(new BigDecimal("0.04"), item.grossAmount());
        var shippingLine = draft.lines().getLast();
        assertEquals("Captured shipping", shippingLine.description());
        assertNull(shippingLine.salesOrderLineNumber());
        assertNull(shippingLine.skuId());
        assertEquals(taxCategory, shippingLine.taxCategory());
        assertEquals(taxRuleId, shippingLine.taxRuleId());
        assertEquals(new BigDecimal("20.0000"), shippingLine.taxRate());
        assertFalse(shippingLine.taxInclusive());
        assertEquals(new BigDecimal("0.03"), shippingLine.netAmount());
        assertEquals(new BigDecimal("0.01"), shippingLine.taxAmount());
        assertEquals(new BigDecimal("0.04"), shippingLine.grossAmount());

        var beforePosting = accounting.trialBalance(VIEWER, ENTITY_ID, DATE);
        receivables.postInvoice(ADMIN, ENTITY_ID, invoiceId);
        var posted = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertNotNull(posted.journalId());
        assertEquals(new BigDecimal("0.08"), posted.openBalance());
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, ENTITY_ID, orderId).lines().getFirst()
                .invoicedQuantity());

        long paymentId = receivables.recordPayment(ADMIN, ENTITY_ID, code("PAYMENT"), code("PAYMENT-KEY"),
                accountId, new BigDecimal("0.08"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, ENTITY_ID, paymentId, invoiceId, new BigDecimal("0.08"));
        var settled = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        var payment = receivables.payment(VIEWER, ENTITY_ID, paymentId);
        assertEquals(new BigDecimal("0.00"), settled.openBalance());
        assertEquals(ReceivablePaymentStatus.ALLOCATED, payment.status());
        assertEquals(new BigDecimal("0.08"), payment.allocatedAmount());
        assertEquals(new BigDecimal("0.00"), payment.remainingAmount());
        assertEquals(new BigDecimal("0.00"), receivables.customerOpenBalance(VIEWER, ENTITY_ID, accountId));

        var afterSettlement = accounting.trialBalance(VIEWER, ENTITY_ID, DATE);
        long arId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, AccountRole.ACCOUNTS_RECEIVABLE).id();
        long cashId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, AccountRole.CASH).id();
        long revenueId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, AccountRole.REVENUE).id();
        long taxId = accounting.requireMappedAccount(VIEWER, ENTITY_ID, AccountRole.OUTPUT_VAT).id();
        assertDelta(beforePosting, afterSettlement, arId, new BigDecimal("0.08"), new BigDecimal("0.08"));
        assertDelta(beforePosting, afterSettlement, cashId, new BigDecimal("0.08"), BigDecimal.ZERO);
        assertDelta(beforePosting, afterSettlement, revenueId, BigDecimal.ZERO, new BigDecimal("0.06"));
        assertDelta(beforePosting, afterSettlement, taxId, BigDecimal.ZERO, new BigDecimal("0.02"));

        long ordinaryOrderId = shippedOrder(DATE);
        long ordinaryInvoiceId = receivables.createSalesInvoice(ADMIN, ENTITY_ID, code("ORDINARY-INV"),
                code("ORDINARY-KEY"), ordinaryOrderId, DATE, itemLines);
        var ordinaryInvoice = receivables.invoice(VIEWER, ENTITY_ID, ordinaryInvoiceId);
        assertEquals(ReceivableInvoiceSourceType.SALES, ordinaryInvoice.sourceType());
        assertEquals(new BigDecimal("0.03"), ordinaryInvoice.netAmount());
        assertEquals(new BigDecimal("0.01"), ordinaryInvoice.taxAmount());
        assertEquals(new BigDecimal("0.04"), ordinaryInvoice.grossAmount());
        assertEquals(1, ordinaryInvoice.lines().size());
        assertEquals("Fictional low-value item " + suffix, ordinaryInvoice.lines().getFirst().description());
    }

    @Test
    void identicalShippingRetriesReturnOneInvoiceChangedSnapshotsConflictAndEntitiesStayIsolated() {
        long orderId = shippedOrder(DATE);
        var itemLines = List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null));
        var shipping = capturedShipping("0.03", "0.01", "0.04");
        String reference = code("RETRY-INV");
        String sourceKey = code("RETRY-KEY");
        long invoiceId = receivables.createSalesInvoiceWithShipping(ADMIN, ENTITY_ID, reference, sourceKey,
                orderId, DATE, itemLines, shipping);
        assertEquals(invoiceId, receivables.createSalesInvoiceWithShipping(ADMIN, ENTITY_ID, reference, sourceKey,
                orderId, DATE, itemLines, shipping));

        var changedShipping = capturedShipping("0.04", "0.01", "0.05");
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN,
                ENTITY_ID, reference, sourceKey, orderId, DATE, itemLines, changedShipping));

        long otherEntityId = newEntity();
        assertThrows(IllegalArgumentException.class,
                () -> receivables.invoice(VIEWER, otherEntityId, invoiceId));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN,
                otherEntityId, code("FOREIGN-INV"), sourceKey, orderId, DATE, itemLines, shipping));
        assertEquals(ENTITY_ID, receivables.invoice(VIEWER, ENTITY_ID, invoiceId).entityId());
    }

    @Test
    void closedFiscalPeriodRejectsShippingInvoicePostingWithoutPostingEffects() {
        LocalDate closedDate = LocalDate.of(2028, 3, 1);
        String periodName = code("CLOSED-PERIOD");
        platform.createFiscalPeriod(ADMIN, ENTITY_ID, periodName,
                LocalDate.of(2028, 1, 1), LocalDate.of(2028, 12, 31));
        long periodId = platform.fiscalPeriods(ADMIN, ENTITY_ID).stream()
                .filter(period -> period.name().equals(periodName)).findFirst().orElseThrow().id();
        long orderId = shippedOrder(closedDate);
        long invoiceId = receivables.createSalesInvoiceWithShipping(ADMIN, ENTITY_ID, code("CLOSED-INV"),
                code("CLOSED-KEY"), orderId, closedDate,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)),
                capturedShipping("0.03", "0.01", "0.04"));

        var balancesBefore = accounting.trialBalance(VIEWER, ENTITY_ID, closedDate);
        platform.closeFiscalPeriod(ADMIN, ENTITY_ID, periodId);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.postInvoice(ADMIN, ENTITY_ID, invoiceId));

        var invoice = receivables.invoice(VIEWER, ENTITY_ID, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, invoice.status());
        assertNull(invoice.journalId());
        assertEquals(balancesBefore, accounting.trialBalance(VIEWER, ENTITY_ID, closedDate));
        assertEquals(new BigDecimal("0.000000"), sales.order(VIEWER, ENTITY_ID, orderId).lines().getFirst()
                .invoicedQuantity());
    }

    private long shippedOrder(LocalDate orderDate) {
        String orderToken = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        long warehouseId = inventory.createWarehouse(ADMIN, ENTITY_ID, code("W", orderToken),
                "Fictional shipping warehouse " + suffix, null);
        long binId = inventory.createBin(ADMIN, ENTITY_ID, warehouseId, code("B", orderToken),
                "Fictional shipping stock");
        long receiptId = inventory.createReceipt(ADMIN, ENTITY_ID, code("R", orderToken), binId, orderDate,
                "Fictional QA opening stock", List.of(new StockItemRequest(skuId, new BigDecimal("2.000000"),
                        unitCode, new BigDecimal("20.00"), null, null, List.of(), "Fictional QA stock")));
        inventory.postReceipt(ADMIN, ENTITY_ID, receiptId);

        long orderId = sales.createOrder(ADMIN, ENTITY_ID, code("ORDER", orderToken), accountId, priceBookId,
                orderDate, "DE", List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
        sales.submitOrder(ADMIN, ENTITY_ID, orderId);
        long reservationId = sales.reserveLine(ADMIN, ENTITY_ID, orderId, 1, code("RESERVATION", orderToken),
                BigDecimal.ONE, orderDate, null, null);
        sales.fulfillReservation(ADMIN, ENTITY_ID, reservationId, code("FULFILLMENT", orderToken));
        return orderId;
    }

    private ReceivableSalesShippingCharge capturedShipping(String net, String tax, String gross) {
        return new ReceivableSalesShippingCharge("EUR", new BigDecimal(net), new BigDecimal(tax),
                new BigDecimal(gross), taxCategory, taxRuleId, new BigDecimal("20.0000"), false);
    }

    private long newEntity() {
        String entityCode = code("OTHER");
        platform.createLegalEntity(ADMIN, entityCode, "Fictional isolated shipping entity " + suffix, "EUR");
        return platform.searchLegalEntities(ADMIN, entityCode, 0, 10).entries().getFirst().id();
    }

    private void assertDelta(List<TrialBalanceRow> before, List<TrialBalanceRow> after, long accountId,
                             BigDecimal debitDelta, BigDecimal creditDelta) {
        TrialBalanceRow beforeRow = row(before, accountId);
        TrialBalanceRow afterRow = row(after, accountId);
        assertEquals(beforeRow.debitTotal().add(debitDelta), afterRow.debitTotal());
        assertEquals(beforeRow.creditTotal().add(creditDelta), afterRow.creditTotal());
    }

    private static TrialBalanceRow row(List<TrialBalanceRow> rows, long accountId) {
        return rows.stream().filter(candidate -> candidate.accountId() == accountId).findFirst().orElseThrow();
    }

    private String code(String prefix) {
        return prefix + "-" + suffix;
    }

    private String code(String prefix, String token) {
        return prefix + "-" + suffix + "-" + token;
    }
}