// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalStatus;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.ReturnCondition;
import org.kitchensink.erp.fulfillment.api.ReturnLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.DunningLevel;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedPaymentRefund;
import org.kitchensink.erp.receivables.api.ReceivableAllocatedRefundRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableCreditStatus;
import org.kitchensink.erp.receivables.api.ReceivableDebitLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableDebitStatus;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePaymentStatus;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentPage;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesDocumentType;
import org.kitchensink.erp.receivables.api.ReceivableSalesInvoiceLine;
import org.kitchensink.erp.receivables.api.ReceivableSalesShippingCharge;
import org.kitchensink.erp.receivables.api.ReceivableSubscriptionInvoiceAdjustment;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;

/** Exercises AR invoice, credit, payment, aging and posting rules against H2/Flyway. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_service;DB_CLOSE_DELAY=-1",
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
@Transactional
@Rollback
class ReceivablesServiceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private ReceivablesService receivables;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private SalesService sales;
    @Autowired private FulfillmentService fulfillment;
    @Autowired private JdbcTemplate jdbc;

    private String suffix;
    private long accountId;
    private long skuId;
    private long priceBookId;

    /** Creates customer, 20% VAT price book item at 70, fiscal period and stock helpers. */
    @BeforeEach
    void setUp() {
        suffix = Integer.toString(RUN.incrementAndGet());
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(ADMIN, 1, "FY30", LocalDate.of(2030, 1, 1),
                    LocalDate.of(2030, 12, 31));
        }
        accountId = crm.createAccount(ADMIN, 1, "AR-CUST-" + suffix, "AR Customer " + suffix,
                AccountType.ORGANIZATION, null, "AR-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, accountId, CreditStatus.APPROVED);
        String family = "AR-FAM-" + suffix;
        String category = "AR-CAT-" + suffix;
        catalog.createFamily(ADMIN, 1, family, "AR family " + suffix);
        catalog.createCategory(ADMIN, 1, category, "AR category " + suffix, null);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_unit WHERE entity_id = 1 AND code = 'EA'",
                Integer.class) == 0) {
            catalog.createUnit(ADMIN, 1, "EA", "Each", "COUNT", BigDecimal.ONE);
        }
        skuId = catalog.createProduct(ADMIN, 1, "AR-SKU-" + suffix, "AR pump " + suffix,
                family, category, "EA", TrackingPolicy.BULK, null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        pricing.createTaxCategory(ADMIN, 1, "VAT20-" + suffix, "Exclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, "VAT20-" + suffix, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        pricing.createTaxCategory(ADMIN, 1, "VAT-IN-" + suffix, "Inclusive 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, "VAT-IN-" + suffix, new BigDecimal("20"), true,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        pricing.createTaxCategory(ADMIN, 1, "VAT0-" + suffix, "Zero percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, "VAT0-" + suffix, BigDecimal.ZERO, false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        pricing.createTaxCategory(ADMIN, 1, "VAT-FUTURE-" + suffix, "Future 20 percent " + suffix);
        pricing.createTaxRule(ADMIN, 1, "VAT-FUTURE-" + suffix, new BigDecimal("20"), false,
                LocalDate.of(2031, 1, 1), LocalDate.of(2099, 12, 31));
        priceBookId = pricing.createPriceBook(ADMIN, 1, "AR-BOOK-" + suffix, "AR book " + suffix,
                PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("70.00"), "VAT20-" + suffix);
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        receivables.configurePaymentTerms(ADMIN, 1, 30);
    }

    /** Reference AR slice: 3 @ 70 + 20% VAT = 252, post, pay 100+152, AR clears. */
    @Test
    void referenceArSliceInvoicePaymentAndTrialBalance() {
        long orderId = shipOrder(new BigDecimal("3"));
        var lines = List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-INV-" + suffix,
                "AR-INV-KEY-" + suffix, orderId, DATE, lines);
        assertEquals(invoiceId, receivables.createSalesInvoice(ADMIN, 1, "AR-INV-" + suffix,
                "AR-INV-KEY-" + suffix, orderId, DATE, lines));
        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertEquals(new BigDecimal("210.00"), draft.netAmount());
        assertEquals(new BigDecimal("42.00"), draft.taxAmount());
        assertEquals(new BigDecimal("252.00"), draft.grossAmount());
        assertEquals(new BigDecimal("0.00"), draft.openBalance());
        assertEquals("1100", accounting.requireMappedAccount(VIEWER, 1, AccountRole.ACCOUNTS_RECEIVABLE).code());
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertEquals(new BigDecimal("252.00"), posted.openBalance());
        assertEquals(DATE.plusDays(30), posted.dueDate());
        assertEquals(new BigDecimal("3.000000"), sales.order(VIEWER, 1, orderId).lines().getFirst()
                .invoicedQuantity());
        assertThrows(SecurityException.class, () -> receivables.recordPayment(VIEWER, 1,
                "AR-PAY-VIEWER-" + suffix, "AR-PAY-VIEWER-KEY-" + suffix,
                accountId, new BigDecimal("1.00"), "EUR", DATE));
        long pay1 = receivables.recordPayment(ADMIN, 1, "AR-PAY-1-" + suffix, "AR-PAY-KEY-1-" + suffix,
                accountId, new BigDecimal("100.00"), "EUR", DATE);
        assertEquals(pay1, receivables.recordPayment(ADMIN, 1, "AR-PAY-1-" + suffix,
                "AR-PAY-KEY-1-" + suffix, accountId, new BigDecimal("100.00"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                "AR-PAY-1-CHANGED-" + suffix, "AR-PAY-KEY-1-" + suffix,
                accountId, new BigDecimal("100.00"), "EUR", DATE));
        receivables.allocatePayment(ADMIN, 1, pay1, invoiceId, new BigDecimal("100.00"));
        assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        long pay2 = receivables.recordPayment(ADMIN, 1, "AR-PAY-2-" + suffix, "AR-PAY-KEY-2-" + suffix,
                accountId, new BigDecimal("152.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, pay2, invoiceId, new BigDecimal("152.00"));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("0.00"), receivables.customerOpenBalance(VIEWER, 1, accountId));
        assertEquals(ReceivablePaymentStatus.ALLOCATED, receivables.payment(VIEWER, 1, pay1).status());
        assertEquals(ReceivablePaymentStatus.ALLOCATED, receivables.payment(VIEWER, 1, pay2).status());
        TrialBalanceRow ar = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("1100")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("0.00"), ar.debitBalance());
        assertEquals(new BigDecimal("0.00"), ar.creditBalance());
        long cashAccountId = accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).id();
        TrialBalanceRow cash = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountId() == cashAccountId).findFirst().orElseThrow();
        assertEquals(new BigDecimal("252.00"), cash.debitTotal());
        assertEquals(new BigDecimal("0.00"), cash.creditTotal());
        assertEquals(new BigDecimal("252.00"), cash.debitBalance());
        assertEquals(BigDecimal.ZERO, cash.creditBalance());
    }

    /** Captured shipping tax joins the Sales invoice without changing billed item quantity. */
    @Test
    void salesInvoiceIncludesCapturedShippingAndSettlesCombinedGross() {
        long orderId = shipOrder(BigDecimal.ONE);
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT20-" + suffix, DATE).id();
        var shipping = new ReceivableSalesShippingCharge("EUR", new BigDecimal("5.00"),
                new BigDecimal("1.00"), new BigDecimal("6.00"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20.0000"), false);
        String reference = "AR-SHIPPING-" + suffix;
        String sourceKey = "AR-SHIPPING-KEY-" + suffix;
        var lines = List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null));

        long invoiceId = receivables.createSalesInvoiceWithShipping(ADMIN, 1, reference, sourceKey,
                orderId, DATE, lines, shipping);
        assertEquals(invoiceId, receivables.createSalesInvoiceWithShipping(ADMIN, 1, reference, sourceKey,
                orderId, DATE, lines, shipping));

        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceSourceType.SALES, draft.sourceType());
        assertEquals("EUR", draft.currency());
        assertEquals(new BigDecimal("75.00"), draft.netAmount());
        assertEquals(new BigDecimal("15.00"), draft.taxAmount());
        assertEquals(new BigDecimal("90.00"), draft.grossAmount());
        assertEquals(2, draft.lines().size());
        var shippingLine = draft.lines().getLast();
        assertNull(shippingLine.salesOrderLineNumber());
        assertNull(shippingLine.skuId());
        assertEquals("Captured shipping", shippingLine.description());
        assertEquals(taxRuleId, shippingLine.taxRuleId());
        assertEquals(new BigDecimal("5.000000"), shippingLine.unitPrice());
        assertEquals(new BigDecimal("1.00"), shippingLine.taxAmount());

        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(new BigDecimal("1.000000"), sales.order(VIEWER, 1, orderId).lines().getFirst()
                .invoicedQuantity());
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-SHIPPING-PAY-" + suffix,
                "AR-SHIPPING-PAY-KEY-" + suffix, accountId, new BigDecimal("90.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("90.00"));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
    }

    /** Captured checkout line amounts must not be rebuilt from the undiscounted Sales order price. */
    @Test
    void salesInvoiceUsesCapturedCheckoutLineAmountsWithShipping() {
        ShippedOrder shipped = shippedOrder(BigDecimal.ONE, new BigDecimal("44.00"));
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT20-" + suffix, DATE).id();
        var shipping = new ReceivableSalesShippingCharge("EUR", new BigDecimal("2.80"),
                new BigDecimal("0.56"), new BigDecimal("3.36"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20.0000"), false);
        String reference = "AR-CHECKOUT-" + suffix;
        String sourceKey = "AR-CHECKOUT-KEY-" + suffix;
        var lines = List.of(new ReceivableSalesInvoiceLine(1, BigDecimal.ONE, shipped.shipmentId(),
                new BigDecimal("35.00"), new BigDecimal("7.00"), new BigDecimal("42.00")));
        long invoiceId = receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, 1,
                reference, sourceKey, shipped.orderId(), DATE, lines, shipping);
        assertEquals(invoiceId, receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, 1,
                reference, sourceKey, shipped.orderId(), DATE, lines, shipping));

        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(new BigDecimal("37.80"), draft.netAmount());
        assertEquals(new BigDecimal("7.56"), draft.taxAmount());
        assertEquals(new BigDecimal("45.36"), draft.grossAmount());
        assertEquals(new BigDecimal("35.00"), draft.lines().getFirst().netAmount());
        assertEquals(new BigDecimal("7.00"), draft.lines().getFirst().taxAmount());
        assertEquals(new BigDecimal("42.00"), draft.lines().getFirst().grossAmount());

        var changedLine = new ReceivableSalesInvoiceLine(1, BigDecimal.ONE, shipped.shipmentId(),
                new BigDecimal("36.00"), new BigDecimal("7.20"), new BigDecimal("43.20"));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, 1, reference, sourceKey, shipped.orderId(), DATE, List.of(changedLine), shipping));
        var changedShipping = new ReceivableSalesShippingCharge("EUR", new BigDecimal("3.00"),
                new BigDecimal("0.60"), new BigDecimal("3.60"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20.0000"), false);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, 1, reference, sourceKey, shipped.orderId(), DATE, lines, changedShipping));
        var unbalancedLine = new ReceivableSalesInvoiceLine(1, BigDecimal.ONE, shipped.shipmentId(),
                new BigDecimal("35.00"), new BigDecimal("7.00"), new BigDecimal("42.01"));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, 1, reference + "-UNBALANCED", sourceKey + "-UNBALANCED", shipped.orderId(),
                DATE, List.of(unbalancedLine), shipping));
        var overbilledLine = new ReceivableSalesInvoiceLine(1, new BigDecimal("2"), shipped.shipmentId(),
                new BigDecimal("35.00"), new BigDecimal("7.00"), new BigDecimal("42.00"));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithCapturedLineAmounts(
                ADMIN, 1, reference + "-OVERBILL", sourceKey + "-OVERBILL", shipped.orderId(),
                DATE, List.of(overbilledLine), shipping));

        receivables.postInvoice(ADMIN, 1, invoiceId);
        var trialBalance = accounting.trialBalance(VIEWER, 1, DATE);
        assertEquals(new BigDecimal("45.36"), trialBalance.stream()
                .filter(row -> row.accountCode().equals("1100")).findFirst().orElseThrow().debitBalance());
        assertEquals(new BigDecimal("37.80"), trialBalance.stream()
                .filter(row -> row.accountId() == accounting.requireMappedAccount(VIEWER, 1,
                        AccountRole.REVENUE).id()).findFirst().orElseThrow().creditBalance());
        assertEquals(new BigDecimal("7.56"), trialBalance.stream()
                .filter(row -> row.accountId() == accounting.requireMappedAccount(VIEWER, 1,
                        AccountRole.OUTPUT_VAT).id()).findFirst().orElseThrow().creditBalance());
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-CHECKOUT-PAY-" + suffix,
                "AR-CHECKOUT-PAY-KEY-" + suffix, accountId, new BigDecimal("45.36"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("45.36"));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(ReceivablePaymentStatus.ALLOCATED, receivables.payment(VIEWER, 1, paymentId).status());
    }

    /** Captured inclusive tax is retained; every shipping field participates in the source retry identity. */
    @Test
    void salesShippingInclusiveAmountsAndRetryConflictsUseCapturedEvidence() {
        long orderId = shipOrder(BigDecimal.ONE);
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT-IN-" + suffix, DATE).id();
        var shipping = new ReceivableSalesShippingCharge("EUR", new BigDecimal("10.00"),
                new BigDecimal("2.00"), new BigDecimal("12.00"), "VAT-IN-" + suffix,
                taxRuleId, new BigDecimal("20"), true);
        String reference = "AR-SHIPPING-INCLUSIVE-" + suffix;
        String sourceKey = "AR-SHIPPING-INCLUSIVE-KEY-" + suffix;
        var lines = List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null));
        long invoiceId = receivables.createSalesInvoiceWithShipping(ADMIN, 1, reference, sourceKey,
                orderId, DATE, lines, shipping);

        assertEquals(invoiceId, receivables.createSalesInvoiceWithShipping(ADMIN, 1, reference, sourceKey,
                orderId, DATE, lines, shipping));
        assertEquals(new BigDecimal("80.00"), receivables.invoice(VIEWER, 1, invoiceId).netAmount());
        assertEquals(new BigDecimal("16.00"), receivables.invoice(VIEWER, 1, invoiceId).taxAmount());
        assertEquals(new BigDecimal("96.00"), receivables.invoice(VIEWER, 1, invoiceId).grossAmount());

        var changedAmount = new ReceivableSalesShippingCharge("EUR", new BigDecimal("11.00"),
                new BigDecimal("2.20"), new BigDecimal("13.20"), "VAT-IN-" + suffix,
                taxRuleId, new BigDecimal("20"), true);
        var changedCurrency = new ReceivableSalesShippingCharge("USD", shipping.netAmount(),
                shipping.taxAmount(), shipping.grossAmount(), shipping.taxCategory(), taxRuleId,
                shipping.taxRatePercent(), shipping.taxInclusive());
        var changedRule = new ReceivableSalesShippingCharge("EUR", shipping.netAmount(),
                shipping.taxAmount(), shipping.grossAmount(), shipping.taxCategory(), taxRuleId + 1,
                shipping.taxRatePercent(), shipping.taxInclusive());
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                reference, sourceKey, orderId, DATE, lines, changedAmount));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                reference, sourceKey, orderId, DATE, lines, changedCurrency));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                reference, sourceKey, orderId, DATE, lines, changedRule));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                reference, sourceKey, orderId, DATE, lines));
    }

    /** Target-currency tax remains the captured amount when source tax was rounded before FX conversion. */
    @Test
    void salesShippingPreservesRoundedTargetCurrencyTaxSnapshot() {
        long orderId = shipOrder(BigDecimal.ONE);
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT20-" + suffix, DATE).id();
        var shipping = new ReceivableSalesShippingCharge("EUR", new BigDecimal("0.05"),
                new BigDecimal("0.02"), new BigDecimal("0.07"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20"), false);

        long invoiceId = receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                "AR-SHIPPING-FX-" + suffix, "AR-SHIPPING-FX-KEY-" + suffix,
                orderId, DATE, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)), shipping);

        assertEquals(new BigDecimal("70.05"), receivables.invoice(VIEWER, 1, invoiceId).netAmount());
        assertEquals(new BigDecimal("14.02"), receivables.invoice(VIEWER, 1, invoiceId).taxAmount());
        assertEquals(new BigDecimal("84.07"), receivables.invoice(VIEWER, 1, invoiceId).grossAmount());
    }

    /** Shipping currency and incomplete or contradictory captured tax evidence fail before invoice creation. */
    @Test
    void salesShippingRejectsCurrencyMismatchAndInvalidTaxSnapshots() {
        long orderId = shipOrder(BigDecimal.ONE);
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT20-" + suffix, DATE).id();
        var lines = List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null));
        var wrongCurrency = new ReceivableSalesShippingCharge("USD", new BigDecimal("5.00"),
                new BigDecimal("1.00"), new BigDecimal("6.00"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20"), false);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                "AR-SHIPPING-WRONG-CURRENCY-" + suffix, "AR-SHIPPING-WRONG-CURRENCY-KEY-" + suffix,
                orderId, DATE, lines, wrongCurrency));

        var inconsistentTax = new ReceivableSalesShippingCharge("EUR", new BigDecimal("5.00"),
                BigDecimal.ZERO, new BigDecimal("5.01"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20"), false);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                "AR-SHIPPING-BAD-TAX-" + suffix, "AR-SHIPPING-BAD-TAX-KEY-" + suffix,
                orderId, DATE, lines, inconsistentTax));

        var missingRule = new ReceivableSalesShippingCharge("EUR", new BigDecimal("5.00"),
                new BigDecimal("1.00"), new BigDecimal("6.00"), "VAT20-" + suffix,
                0, new BigDecimal("20"), false);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoiceWithShipping(ADMIN, 1,
                "AR-SHIPPING-NO-RULE-" + suffix, "AR-SHIPPING-NO-RULE-KEY-" + suffix,
                orderId, DATE, lines, missingRule));
        assertThrows(SecurityException.class, () -> receivables.createSalesInvoiceWithShipping(VIEWER, 1,
                "AR-SHIPPING-VIEWER-" + suffix, "AR-SHIPPING-VIEWER-KEY-" + suffix,
                orderId, DATE, lines, wrongCurrency));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM receivables_invoice WHERE entity_id = 1 "
                        + "AND source_key LIKE 'AR-SHIPPING-%-' || ?", Integer.class, suffix));
    }

    /** A Workflow-owned Service source creates one typed, idempotent invoice with a tax-rule snapshot. */
    @Test
    void createsServiceInvoiceWithStableSourceAndEffectiveTaxRuleId() {
        String reference = "AR-SERVICE-" + suffix;
        long serviceWorkId = 50_000L + RUN.get();
        List<ManualInvoiceLineRequest> lines = List.of(new ManualInvoiceLineRequest(null,
                "Approved service labor", new BigDecimal("2.50"), new BigDecimal("80.00"),
                "VAT20-" + suffix));
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT20-" + suffix, DATE).id();

        long invoiceId = receivables.createServiceInvoice(ADMIN, 1, reference, serviceWorkId,
                accountId, "EUR", DATE, "DE", lines);

        assertEquals(invoiceId, receivables.createServiceInvoice(ADMIN, 1, reference, serviceWorkId,
                accountId, "EUR", DATE, "DE", lines));
        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceSourceType.SERVICE, draft.sourceType());
        assertEquals("SERVICE:" + serviceWorkId, draft.sourceKey());
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        assertEquals(taxRuleId, draft.lines().getFirst().taxRuleId());
        assertEquals(new BigDecimal("200.00"), draft.netAmount());
        assertEquals(new BigDecimal("40.00"), draft.taxAmount());
        assertEquals(new BigDecimal("240.00"), draft.grossAmount());
        assertThrows(IllegalArgumentException.class, () -> receivables.createServiceInvoice(ADMIN, 1,
                reference + "-CHANGED", serviceWorkId, accountId, "EUR", DATE, "DE", lines));

        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
    }

    /** A USD manual draft cannot post into the EUR ledger or alter saved invoices. */
    @Test
    void foreignManualInvoiceCannotPostAndLegacyInvoiceRemainsUnchanged() {
        String legacyReference = "AR-FX-LEGACY-" + suffix;
        long legacyInvoiceId = receivables.createManualInvoice(ADMIN, 1, legacyReference,
                legacyReference + "-KEY", accountId, "EUR", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Legacy service", BigDecimal.ONE,
                        new BigDecimal("100.00"), "VAT20-" + suffix)));
        receivables.postInvoice(ADMIN, 1, legacyInvoiceId);
        jdbc.update("UPDATE receivables_invoice SET currency = 'USD' WHERE entity_id = 1 AND id = ?",
                legacyInvoiceId);
        var legacyBefore = receivables.invoice(VIEWER, 1, legacyInvoiceId);

        String reference = "AR-FX-MANUAL-" + suffix;
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, reference,
                reference + "-KEY", accountId, "USD", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Foreign service", BigDecimal.ONE,
                        new BigDecimal("100.00"), "VAT20-" + suffix)));
        var invoiceBefore = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.DRAFT, invoiceBefore.status());
        assertEquals("USD", invoiceBefore.currency());
        List<?> historyBefore = receivables.invoiceHistory(VIEWER, 1, invoiceId);
        List<TrialBalanceRow> balanceBefore = accounting.trialBalance(VIEWER, 1, DATE);
        int journalCountBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class);
        int journalLineCountBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_line WHERE entity_id = 1", Integer.class);
        int auditCountBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, invoiceId));

        assertEquals(invoiceBefore, receivables.invoice(VIEWER, 1, invoiceId));
        assertEquals(historyBefore, receivables.invoiceHistory(VIEWER, 1, invoiceId));
        assertEquals(0, accounting.searchJournals(VIEWER, 1, reference, null, 0, 10).entries().size());
        assertEquals(journalCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));
        assertEquals(journalLineCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal_line WHERE entity_id = 1", Integer.class));
        assertEquals(balanceBefore, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(auditCountBefore,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(legacyBefore, receivables.invoice(VIEWER, 1, legacyInvoiceId));

        String proFormaReference = "AR-FX-PRO-FORMA-" + suffix;
        long proFormaId = receivables.createProFormaInvoice(ADMIN, 1, proFormaReference,
                proFormaReference + "-KEY", accountId, "USD", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Foreign pro forma service", BigDecimal.ONE,
                        new BigDecimal("100.00"), "VAT20-" + suffix)));
        assertTrue(receivables.invoice(VIEWER, 1, proFormaId).proForma());
        receivables.convertProForma(ADMIN, 1, proFormaId);
        var convertedProForma = receivables.invoice(VIEWER, 1, proFormaId);
        assertFalse(convertedProForma.proForma());
        List<?> convertedHistory = receivables.invoiceHistory(VIEWER, 1, proFormaId);
        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, proFormaId));
        assertEquals(convertedProForma, receivables.invoice(VIEWER, 1, proFormaId));
        assertEquals(convertedHistory, receivables.invoiceHistory(VIEWER, 1, proFormaId));
    }

    /** A USD invoice posts when USD is the legal entity's actual functional currency. */
    @Test
    void manualInvoicePostsInUsdEntityFunctionalCurrency() {
        EntityCustomer usdEntity = createUsdEntity();
        String category = "AR-FX-USD-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, usdEntity.entityId(), category, "USD entity VAT");
        pricing.createTaxRule(ADMIN, usdEntity.entityId(), category, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        String reference = "AR-FX-USD-INVOICE-" + suffix;
        long invoiceId = receivables.createManualInvoice(ADMIN, usdEntity.entityId(), reference,
                reference + "-KEY", usdEntity.customerId(), "USD", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "USD functional-currency service",
                        BigDecimal.ONE, new BigDecimal("100.00"), category)));

        receivables.postInvoice(ADMIN, usdEntity.entityId(), invoiceId);

        var posted = receivables.invoice(VIEWER, usdEntity.entityId(), invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertEquals("USD", posted.currency());
        assertEquals(new BigDecimal("120.00"), posted.openBalance());
        assertEquals(1, accounting.searchJournals(VIEWER, usdEntity.entityId(), reference,
                null, 0, 10).entries().size());
    }

    /** A foreign Sales invoice is rejected before journaling or marking its shipped quantity billed. */
    @Test
    void foreignSalesInvoiceCannotPostOrAdvanceBilledQuantity() {
        String token = "AR-FX-USD-" + suffix;
        long usdPriceBookId = pricing.createPriceBook(ADMIN, 1, token + "-BOOK", token + " book",
                PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, usdPriceBookId, skuId, new BigDecimal("100.00"),
                "VAT20-" + suffix);
        pricing.changePriceBookStatus(ADMIN, 1, usdPriceBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "USD",
                BigDecimal.ZERO, BigDecimal.ZERO, null, "VAT20-" + suffix);
        long orderId = shipOrder(BigDecimal.ONE, usdPriceBookId);
        assertEquals("USD", sales.order(VIEWER, 1, orderId).currency());

        String reference = "AR-FX-SALES-INV-" + suffix;
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, reference, reference + "-KEY",
                orderId, DATE, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        var invoiceBefore = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals("USD", invoiceBefore.currency());
        BigDecimal billedBefore = sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity();
        List<?> historyBefore = receivables.invoiceHistory(VIEWER, 1, invoiceId);
        List<TrialBalanceRow> balanceBefore = accounting.trialBalance(VIEWER, 1, DATE);
        int journalCountBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class);
        int auditCountBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, invoiceId));

        assertEquals(invoiceBefore, receivables.invoice(VIEWER, 1, invoiceId));
        assertEquals(ReceivableInvoiceStatus.DRAFT, receivables.invoice(VIEWER, 1, invoiceId).status());
        assertEquals(historyBefore, receivables.invoiceHistory(VIEWER, 1, invoiceId));
        assertEquals(billedBefore, sales.order(VIEWER, 1, orderId).lines().getFirst().invoicedQuantity());
        assertEquals(journalCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));
        assertEquals(balanceBefore, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(auditCountBefore,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
        assertEquals(0, accounting.searchJournals(VIEWER, 1, reference, null, 0, 10).entries().size());
    }

    /** Payment currency is entity-scoped; rejection leaves the key free for a valid retry. */
    @Test
    void paymentCurrencyGuardPreservesRetriesAndUsesTheOwningEntityCurrency() {
        String reference = "AR-FX-PAY-" + suffix;
        String sourceKey = reference + "-KEY";
        List<TrialBalanceRow> balanceBefore = accounting.trialBalance(VIEWER, 1, DATE);
        int journalCountBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class);
        int auditCountBefore = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);

        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                reference, sourceKey, accountId, new BigDecimal("100.00"), "USD", DATE));

        assertEquals(0, receivables.searchPayments(VIEWER, 1, reference, null, 0, 10).total());
        assertEquals(0, accounting.searchJournals(VIEWER, 1, reference, null, 0, 10).entries().size());
        assertEquals(journalCountBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = 1", Integer.class));
        assertEquals(balanceBefore, accounting.trialBalance(VIEWER, 1, DATE));
        assertEquals(auditCountBefore,
                jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));

        long eurPaymentId = receivables.recordPayment(ADMIN, 1, reference, sourceKey, accountId,
                new BigDecimal("100.00"), "EUR", DATE);
        assertEquals(eurPaymentId, receivables.recordPayment(ADMIN, 1, reference, sourceKey, accountId,
                new BigDecimal("100.00"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                reference, sourceKey, accountId, new BigDecimal("101.00"), "EUR", DATE));

        EntityCustomer usdEntity = createUsdEntity();
        String usdReference = "AR-FX-USD-PAY-" + suffix;
        String usdSourceKey = usdReference + "-KEY";
        long usdPaymentId = receivables.recordPayment(ADMIN, usdEntity.entityId(), usdReference,
                usdSourceKey, usdEntity.customerId(), new BigDecimal("100.00"), "USD", DATE);
        assertEquals(usdPaymentId, receivables.recordPayment(ADMIN, usdEntity.entityId(), usdReference,
                usdSourceKey, usdEntity.customerId(), new BigDecimal("100.00"), "USD", DATE));
        int usdJournalCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class,
                usdEntity.entityId());
        int usdAuditCount = jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class);
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN,
                usdEntity.entityId(), usdReference + "-EUR", usdSourceKey + "-EUR",
                usdEntity.customerId(), new BigDecimal("100.00"), "EUR", DATE));
        assertEquals(1, receivables.searchPayments(VIEWER, usdEntity.entityId(), usdReference,
                null, 0, 10).total());
        assertEquals(usdJournalCount, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class,
                usdEntity.entityId()));
        assertEquals(usdAuditCount, jdbc.queryForObject("SELECT COUNT(*) FROM organization_audit", Integer.class));
    }

    /** Payment source keys and CASH postings remain isolated to the selected legal entity. */
    @Test
    void paymentSourceKeysAndCashBalancesAreEntityScoped() {
        String entityCode = "AR-PAY-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Receivables payment entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, entityCode);
        platform.createFiscalPeriod(ADMIN, otherEntityId, "FY30-PAY-" + suffix,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long otherCashAccountId = accounting.createAccount(ADMIN, otherEntityId, "1000", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long otherArAccountId = accounting.createAccount(ADMIN, otherEntityId, "1100", "Accounts receivable",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, otherEntityId, AccountRole.CASH, otherCashAccountId);
        accounting.mapAccount(ADMIN, otherEntityId, AccountRole.ACCOUNTS_RECEIVABLE, otherArAccountId);
        long otherAccountId = crm.createAccount(ADMIN, otherEntityId, "AR-PAY-CUSTOMER-" + suffix,
                "Receivables payment customer " + suffix, AccountType.ORGANIZATION, null,
                "AR-PAY-CUSTOMER-ID-" + suffix, null);
        crm.setCreditStatus(ADMIN, otherEntityId, otherAccountId, CreditStatus.APPROVED);

        String sourceKey = "AR-PAY-ENTITY-KEY-" + suffix;
        String reference = "AR-PAY-ENTITY-REF-" + suffix;
        long firstPaymentId = receivables.recordPayment(ADMIN, 1, reference, sourceKey,
                accountId, new BigDecimal("100.00"), "EUR", DATE);
        long secondPaymentId = receivables.recordPayment(ADMIN, otherEntityId, reference, sourceKey,
                otherAccountId, new BigDecimal("200.00"), "EUR", DATE);

        assertEquals(firstPaymentId, receivables.recordPayment(ADMIN, 1, reference, sourceKey,
                accountId, new BigDecimal("100.00"), "EUR", DATE));
        assertEquals(secondPaymentId, receivables.recordPayment(ADMIN, otherEntityId, reference, sourceKey,
                otherAccountId, new BigDecimal("200.00"), "EUR", DATE));
        assertEquals(ReceivablePaymentStatus.UNALLOCATED, receivables.payment(VIEWER, 1,
                firstPaymentId).status());
        assertEquals(ReceivablePaymentStatus.UNALLOCATED, receivables.payment(VIEWER, otherEntityId,
                secondPaymentId).status());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.payment(VIEWER, otherEntityId, firstPaymentId));

        long firstCashAccountId = accounting.requireMappedAccount(VIEWER, 1, AccountRole.CASH).id();
        TrialBalanceRow firstCash = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountId() == firstCashAccountId).findFirst().orElseThrow();
        TrialBalanceRow secondCash = accounting.trialBalance(VIEWER, otherEntityId, DATE).stream()
                .filter(row -> row.accountId() == otherCashAccountId).findFirst().orElseThrow();
        assertEquals(new BigDecimal("100.00"), firstCash.debitBalance());
        assertEquals(BigDecimal.ZERO, firstCash.creditBalance());
        assertEquals(new BigDecimal("200.00"), secondCash.debitBalance());
        assertEquals(BigDecimal.ZERO, secondCash.creditBalance());
    }

    /** Rejects cross-customer, draft and excess allocations while allowing repeated partial rows. */
    @Test
    void paymentAllocationsEnforceBalancesAndCanBeSplitAcrossInvoices() {
        long draftOrderId = shipOrder(BigDecimal.ONE);
        long draftInvoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ALLOC-DRAFT-" + suffix,
                "AR-ALLOC-DRAFT-KEY-" + suffix, draftOrderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        long firstOrderId = shipOrder(new BigDecimal("3"));
        long firstInvoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ALLOC-FIRST-" + suffix,
                "AR-ALLOC-FIRST-KEY-" + suffix, firstOrderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, firstInvoiceId);
        long secondOrderId = shipOrder(BigDecimal.ONE);
        long secondInvoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ALLOC-SECOND-" + suffix,
                "AR-ALLOC-SECOND-KEY-" + suffix, secondOrderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, secondInvoiceId);
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-PAY-" + suffix,
                "AR-ALLOC-PAY-KEY-" + suffix, accountId, new BigDecimal("300.00"), "EUR", DATE);

        assertThrows(IllegalArgumentException.class,
                () -> receivables.allocatePayment(ADMIN, 1, paymentId, draftInvoiceId, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, firstInvoiceId, new BigDecimal("301.00")));
        assertThrows(IllegalArgumentException.class, () -> receivables.allocatePayment(ADMIN, 1,
                paymentId, firstInvoiceId, new BigDecimal("253.00")));
        long otherAccount = crm.createAccount(ADMIN, 1, "AR-ALLOC-OTHER-" + suffix,
                "Other allocation customer " + suffix, AccountType.ORGANIZATION, null,
                "AR-ALLOC-OTHER-REF-" + suffix, null);
        crm.setCreditStatus(ADMIN, 1, otherAccount, CreditStatus.APPROVED);
        long otherPayment = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-OTHER-PAY-" + suffix,
                "AR-ALLOC-OTHER-PAY-KEY-" + suffix, otherAccount, BigDecimal.ONE, "EUR", DATE);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.allocatePayment(ADMIN, 1, otherPayment, firstInvoiceId, BigDecimal.ONE));

        receivables.allocatePayment(ADMIN, 1, paymentId, firstInvoiceId, new BigDecimal("100.00"));
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                paymentId, "AR-REF-OVER-" + suffix, new BigDecimal("201.00"), "Exceeds unallocated remainder"));
        receivables.refundUnallocated(ADMIN, 1, paymentId, "AR-REF-PARTIAL-ALLOC-" + suffix,
                new BigDecimal("20.00"), "Refund unallocated part");
        receivables.refundUnallocated(ADMIN, 1, paymentId, "AR-REF-PARTIAL-ALLOC-" + suffix,
                new BigDecimal("20.00"), "Refund unallocated part");
        var afterRefund = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(ReceivablePaymentStatus.PARTIALLY_ALLOCATED, afterRefund.status());
        assertEquals(new BigDecimal("100.00"), afterRefund.allocatedAmount());
        assertEquals(new BigDecimal("20.00"), afterRefund.refundedAmount());
        assertEquals(new BigDecimal("180.00"), afterRefund.remainingAmount());
        receivables.allocatePayment(ADMIN, 1, paymentId, firstInvoiceId, new BigDecimal("152.00"));
        var partial = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(ReceivablePaymentStatus.PARTIALLY_ALLOCATED, partial.status());
        assertEquals(new BigDecimal("252.00"), partial.allocations().getFirst().amount());
        assertEquals(new BigDecimal("20.00"), partial.refundedAmount());
        assertEquals(new BigDecimal("28.00"), partial.remainingAmount());
        receivables.allocatePayment(ADMIN, 1, paymentId, secondInvoiceId, new BigDecimal("28.00"));
        var allocated = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(ReceivablePaymentStatus.ALLOCATED, allocated.status());
        assertEquals(BigDecimal.ZERO.setScale(2), allocated.remainingAmount());
        assertEquals(new BigDecimal("280.00"), allocated.allocatedAmount());
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, firstInvoiceId).openBalance());
        assertEquals(new BigDecimal("56.00"), receivables.invoice(VIEWER, 1, secondInvoiceId).openBalance());
    }

    /** Full and partial refunds preserve the unallocated amount and payment lifecycle history. */
    @Test
    void refundsUpdatePaymentStateAndSearchResults() {
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                "AR-REFUND-INVALID-" + suffix, "AR-REFUND-INVALID-KEY-" + suffix,
                accountId, BigDecimal.ZERO, "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                "AR-REFUND-INVALID-" + suffix, "AR-REFUND-INVALID-KEY-" + suffix,
                accountId, new BigDecimal("-1.00"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                "AR-REFUND-INVALID-" + suffix, "AR-REFUND-INVALID-KEY-" + suffix,
                accountId, new BigDecimal("1.001"), "EUR", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                "AR-REFUND-INVALID-" + suffix, "AR-REFUND-INVALID-KEY-" + suffix,
                accountId, BigDecimal.ONE, "EURO", DATE));
        assertThrows(IllegalArgumentException.class, () -> receivables.recordPayment(ADMIN, 1,
                "AR-REFUND-INVALID-" + suffix, "AR-REFUND-INVALID-KEY-" + suffix,
                accountId, BigDecimal.ONE, "EUR", null));
        long fullRefundPayment = receivables.recordPayment(ADMIN, 1, "AR-REFUND-FULL-" + suffix,
                "AR-REFUND-FULL-KEY-" + suffix, accountId, new BigDecimal("50.00"), "EUR", DATE);
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                fullRefundPayment, "AR-REF-TOO-MUCH-" + suffix, new BigDecimal("51.00"), "Too much"));
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                fullRefundPayment, "AR-REF-ZERO-" + suffix, BigDecimal.ZERO, "Zero refund"));
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                fullRefundPayment, "AR-REF-NEGATIVE-" + suffix, new BigDecimal("-1.00"), "Negative refund"));
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                fullRefundPayment, "AR-REF-SCALE-" + suffix, new BigDecimal("1.001"), "Over-precision refund"));
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                fullRefundPayment, "AR-REF-REASON-" + suffix, BigDecimal.ONE, " "));
        String fullRefundReference = "AR-REFUND-FULL-REF-" + suffix;
        receivables.refundUnallocated(ADMIN, 1, fullRefundPayment, fullRefundReference,
                new BigDecimal("50.00"), "Full refund");
        receivables.refundUnallocated(ADMIN, 1, fullRefundPayment, fullRefundReference,
                new BigDecimal("50.00"), "Full refund");
        assertThrows(IllegalArgumentException.class, () -> receivables.refundUnallocated(ADMIN, 1,
                fullRefundPayment, fullRefundReference, new BigDecimal("49.00"), "Changed retry"));
        var refunded = receivables.payment(VIEWER, 1, fullRefundPayment);
        assertEquals(ReceivablePaymentStatus.REFUNDED, refunded.status());
        assertEquals(new BigDecimal("50.00"), refunded.amount());
        assertEquals(new BigDecimal("50.00"), refunded.refundedAmount());
        assertEquals(new BigDecimal("0.00"), refunded.remainingAmount());
        assertEquals(2, receivables.paymentHistory(VIEWER, 1, fullRefundPayment).size());

        long partialRefundPayment = receivables.recordPayment(ADMIN, 1, "AR-REFUND-PARTIAL-" + suffix,
                "AR-REFUND-PARTIAL-KEY-" + suffix, accountId, new BigDecimal("60.00"), "EUR", DATE);
        receivables.refundUnallocated(ADMIN, 1, partialRefundPayment,
                "AR-REFUND-PARTIAL-1-" + suffix, new BigDecimal("10.00"), "Partial refund");
        receivables.refundUnallocated(ADMIN, 1, partialRefundPayment,
                "AR-REFUND-PARTIAL-1-" + suffix, new BigDecimal("10.00"), "Partial refund");
        receivables.refundUnallocated(ADMIN, 1, partialRefundPayment,
                "AR-REFUND-PARTIAL-2-" + suffix, new BigDecimal("5.00"), "Second partial refund");
        var partial = receivables.payment(VIEWER, 1, partialRefundPayment);
        assertEquals(ReceivablePaymentStatus.UNALLOCATED, partial.status());
        assertEquals(new BigDecimal("60.00"), partial.amount());
        assertEquals(new BigDecimal("15.00"), partial.refundedAmount());
        assertEquals(new BigDecimal("45.00"), partial.remainingAmount());
        assertEquals(3, receivables.paymentHistory(VIEWER, 1, partialRefundPayment).size());
        long invoiceOrder = shipOrder(BigDecimal.ONE);
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-REFUND-ALLOC-" + suffix,
                "AR-REFUND-ALLOC-KEY-" + suffix, invoiceOrder, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        receivables.allocatePayment(ADMIN, 1, partialRefundPayment, invoiceId, new BigDecimal("45.00"));
        var settled = receivables.payment(VIEWER, 1, partialRefundPayment);
        assertEquals(ReceivablePaymentStatus.ALLOCATED, settled.status());
        assertEquals(new BigDecimal("15.00"), settled.refundedAmount());
        assertEquals(new BigDecimal("0.00"), settled.remainingAmount());
        var page = receivables.searchPayments(VIEWER, 1, null, null, 0, 1);
        assertEquals(2, page.total());
        assertTrue(page.hasNext());
        assertFalse(receivables.searchPayments(VIEWER, 1, "AR-REFUND-PARTIAL-" + suffix,
                ReceivablePaymentStatus.ALLOCATED, 0, 1).hasNext());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPayments(VIEWER, 1, "", null, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPayments(VIEWER, 1, "", null, 0, 101));
    }

    /** A damaged received return credits its invoice snapshot and reverses only the named allocation event. */
    @Test
    void allocatedReturnRefundPostsExactCreditAndRefundWithRetryEvidence() {
        var shipped = shippedOrder(new BigDecimal("2"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ALLOC-REFUND-INV-" + suffix,
                "AR-ALLOC-REFUND-INV-KEY-" + suffix, shipped.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-REFUND-PAY-" + suffix,
                "AR-ALLOC-REFUND-PAY-KEY-" + suffix, accountId, new BigDecimal("168.00"), "EUR", DATE);
        String allocationReference = "AR-ALLOC-EVENT-" + suffix;
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, allocationReference,
                new BigDecimal("168.00"));
        long salesReturnId = sales.requestReturn(ADMIN, 1, shipped.orderId(), "AR-ALLOC-SALES-RETURN-" + suffix,
                "AR-ALLOC-SALES-RETURN-KEY-" + suffix, "Damaged customer return",
                List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, salesReturnId, true, "Return approved.");
        long fulfillmentReturnId = fulfillment.receiveReturn(ADMIN, 1,
                "AR-ALLOC-FULFILLMENT-RETURN-" + suffix, salesReturnId,
                List.of(new ReturnLineRequest(1, BigDecimal.ONE)));
        fulfillment.inspectReturnLine(ADMIN, 1, fulfillmentReturnId, 1,
                ReturnCondition.DAMAGED, "Damaged on arrival.");

        String refundReference = "AR-ALLOC-REFUND-" + suffix;
        var request = new ReceivableAllocatedRefundRequest(paymentId, invoiceId, allocationReference,
                salesReturnId, fulfillmentReturnId, "AR-ALLOC-CREDIT-" + suffix,
                DATE.plusDays(1), "Refund damaged returned unit",
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        int journalsBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, 1);
        int refundsBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_payment_refund WHERE entity_id = ?", Integer.class, 1);

        var refund = receivables.refundAllocatedPayment(ADMIN, 1, refundReference, request);
        assertEquals(refund, receivables.refundAllocatedPayment(ADMIN, 1, refundReference, request));
        assertEquals(refund, receivables.allocatedPaymentRefund(VIEWER, 1, refundReference));
        assertEquals(new BigDecimal("84.00"), refund.amount());
        assertEquals("EUR", refund.currency());
        assertEquals(DATE.plusDays(1), refund.refundDate());
        assertEquals(paymentId, refund.paymentId());
        assertEquals(invoiceId, refund.invoiceId());
        assertEquals(allocationReference, refund.allocationReference());
        assertEquals(salesReturnId, refund.salesReturnId());
        assertEquals(fulfillmentReturnId, refund.fulfillmentReturnId());

        var credit = receivables.creditNote(VIEWER, 1, refund.creditNoteId());
        assertEquals(ReceivableCreditStatus.POSTED, credit.status());
        assertEquals(new BigDecimal("70.00"), credit.netAmount());
        assertEquals(new BigDecimal("14.00"), credit.taxAmount());
        assertEquals(new BigDecimal("84.00"), credit.grossAmount());
        assertEquals(refund.creditJournalId(), credit.journalId());
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());

        var payment = receivables.payment(VIEWER, 1, paymentId);
        assertEquals(ReceivablePaymentStatus.ALLOCATED, payment.status());
        assertEquals(new BigDecimal("168.00"), payment.amount());
        assertEquals(new BigDecimal("84.00"), payment.allocatedAmount());
        assertEquals(new BigDecimal("84.00"), payment.refundedAmount());
        assertEquals(new BigDecimal("0.00"), payment.remainingAmount());
        assertEquals(new BigDecimal("84.00"), payment.allocations().getFirst().amount());
        assertEquals(new BigDecimal("168.00"), jdbc.queryForObject(
                "SELECT amount FROM receivables_payment_allocation_event WHERE entity_id = ? "
                        + "AND allocation_reference = ?", BigDecimal.class, 1, allocationReference));
        assertEquals(refund.amount(), jdbc.queryForObject(
                "SELECT amount FROM receivables_payment_refund WHERE entity_id = ? AND reference = ?",
                BigDecimal.class, 1, refundReference));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_allocated_payment_refund WHERE entity_id = ? "
                        + "AND refund_reference = ?", Integer.class, 1, refundReference));
        assertEquals(journalsBefore + 2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, 1));
        assertEquals(refundsBefore + 1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_payment_refund WHERE entity_id = ?", Integer.class, 1));
        assertEquals(3, receivables.paymentHistory(VIEWER, 1, paymentId).size());
        assertEquals(2, receivables.creditHistory(VIEWER, 1, credit.id()).size());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                        + "AND source_type = 'CUSTOMER-CREDIT' AND source_reference = ?",
                Integer.class, 1, credit.reference()));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ? "
                        + "AND source_type = 'CUSTOMER-REFUND' AND source_reference = ?",
                Integer.class, 1, refundReference));
        assertThrows(IllegalArgumentException.class, () -> receivables.refundAllocatedPayment(ADMIN, 1,
                refundReference, new ReceivableAllocatedRefundRequest(paymentId, invoiceId, allocationReference,
                        salesReturnId, fulfillmentReturnId, request.creditNoteReference(), DATE.plusDays(1),
                        "Changed retry", request.creditLines())));
    }

    /** Cumulative source-cent allocation preserves invoice net/tax totals across partial refunds. */
    @Test
    void allocatedReturnRefundConservesPersistedInvoiceCentsAcrossPartialCredits() {
        var shipped = shippedOrder(new BigDecimal("3"), new BigDecimal("70.005"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ALLOC-CENTS-INV-" + suffix,
                "AR-ALLOC-CENTS-INV-KEY-" + suffix, shipped.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), shipped.shipmentId())));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var invoiceLine = receivables.invoice(VIEWER, 1, invoiceId).lines().getFirst();
        assertEquals(new BigDecimal("210.02"), invoiceLine.netAmount());
        assertEquals(new BigDecimal("42.00"), invoiceLine.taxAmount());
        assertEquals(new BigDecimal("252.02"), invoiceLine.grossAmount());
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-CENTS-PAY-" + suffix,
                "AR-ALLOC-CENTS-PAY-KEY-" + suffix, accountId, invoiceLine.grossAmount(), "EUR", DATE);
        String allocationReference = "AR-ALLOC-CENTS-EVENT-" + suffix;
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, allocationReference,
                invoiceLine.grossAmount());
        long salesReturnId = sales.requestReturn(ADMIN, 1, shipped.orderId(), "AR-ALLOC-CENTS-SALES-" + suffix,
                "AR-ALLOC-CENTS-SALES-KEY-" + suffix, "Two-unit partial return",
                List.of(new SalesReturnLineRequest(1, new BigDecimal("2"))));
        sales.decideReturn(ADMIN, 1, salesReturnId, true, "Return approved.");
        long fulfillmentReturnId = fulfillment.receiveReturn(ADMIN, 1,
                "AR-ALLOC-CENTS-FULFILLMENT-" + suffix, salesReturnId,
                List.of(new ReturnLineRequest(1, new BigDecimal("2"))));
        fulfillment.inspectReturnLine(ADMIN, 1, fulfillmentReturnId, 1,
                ReturnCondition.DAMAGED, "Both units are damaged.");

        var firstRequest = new ReceivableAllocatedRefundRequest(paymentId, invoiceId, allocationReference,
                salesReturnId, fulfillmentReturnId, "AR-ALLOC-CENTS-CREDIT-1-" + suffix,
                DATE.plusDays(1), "First returned unit", List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        var firstRefund = receivables.refundAllocatedPayment(ADMIN, 1,
                "AR-ALLOC-CENTS-REFUND-1-" + suffix, firstRequest);
        var firstCredit = receivables.creditNote(VIEWER, 1, firstRefund.creditNoteId());
        assertEquals(new BigDecimal("70.01"), firstCredit.netAmount());
        assertEquals(new BigDecimal("14.00"), firstCredit.taxAmount());
        assertEquals(new BigDecimal("84.01"), firstCredit.grossAmount());

        var secondRequest = new ReceivableAllocatedRefundRequest(paymentId, invoiceId, allocationReference,
                salesReturnId, fulfillmentReturnId, "AR-ALLOC-CENTS-CREDIT-2-" + suffix,
                DATE.plusDays(1), "Second returned unit", List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        var secondRefund = receivables.refundAllocatedPayment(ADMIN, 1,
                "AR-ALLOC-CENTS-REFUND-2-" + suffix, secondRequest);
        var secondCredit = receivables.creditNote(VIEWER, 1, secondRefund.creditNoteId());
        assertEquals(new BigDecimal("70.00"), secondCredit.netAmount());
        assertEquals(new BigDecimal("14.00"), secondCredit.taxAmount());
        assertEquals(new BigDecimal("84.00"), secondCredit.grossAmount());
        assertEquals(new BigDecimal("140.01"), firstCredit.netAmount().add(secondCredit.netAmount()));
        assertEquals(new BigDecimal("28.00"), firstCredit.taxAmount().add(secondCredit.taxAmount()));
        assertEquals(new BigDecimal("168.01"), firstCredit.grossAmount().add(secondCredit.grossAmount()));
        assertEquals(new BigDecimal("168.01"), receivables.payment(VIEWER, 1, paymentId).refundedAmount());
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());

        assertEquals(secondRefund, receivables.allocatedPaymentRefund(VIEWER, 1, secondRefund.id()));
        List<ReceivableAllocatedPaymentRefund> byDate = receivables.searchAllocatedPaymentRefunds(
                VIEWER, 1, DATE.plusDays(1), DATE.plusDays(1), null, "EUR", 10);
        assertEquals(List.of(secondRefund.id(), firstRefund.id()),
                byDate.stream().map(ReceivableAllocatedPaymentRefund::id).toList());
        assertEquals(secondRefund, byDate.getFirst());
        assertEquals(List.of(secondRefund.id()), receivables.searchAllocatedPaymentRefunds(
                VIEWER, 1, DATE.plusDays(10), DATE.plusDays(11), "refund-2-", "eur", 1)
                .stream().map(ReceivableAllocatedPaymentRefund::id).toList());
        assertTrue(receivables.searchAllocatedPaymentRefunds(VIEWER, 1, DATE.plusDays(1), DATE.plusDays(1),
                secondRefund.reference(), "USD", 10).isEmpty());
        assertEquals(List.of(secondRefund.id()), receivables.searchAllocatedPaymentRefunds(
                VIEWER, 1, DATE.plusDays(1), DATE.plusDays(1), null, "EUR", 1)
                .stream().map(ReceivableAllocatedPaymentRefund::id).toList());

        String otherEntityCode = "AR-SRCH-" + suffix;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Refund search entity " + suffix, "EUR");
        long otherEntityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, otherEntityCode);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.allocatedPaymentRefund(VIEWER, otherEntityId, secondRefund.id()));
        assertTrue(receivables.searchAllocatedPaymentRefunds(VIEWER, otherEntityId,
                DATE.plusDays(10), DATE.plusDays(11), secondRefund.reference(), "EUR", 10).isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.allocatedPaymentRefund(VIEWER, 1, 0));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchAllocatedPaymentRefunds(VIEWER, 1, DATE.plusDays(2), DATE.plusDays(1),
                        null, "EUR", 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchAllocatedPaymentRefunds(VIEWER, 1, DATE, DATE, null, "EUR", 0));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchAllocatedPaymentRefunds(VIEWER, 1, DATE, DATE, null, "EUR", 101));
    }

    /** Uninspected and over-received credit quantities reject without consuming a retry key or allocation. */
    @Test
    void allocatedReturnRefundRequiresInspectedReceivedQuantities() {
        var shipped = shippedOrder(new BigDecimal("2"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ALLOC-BOUNDARY-INV-" + suffix,
                "AR-ALLOC-BOUNDARY-INV-KEY-" + suffix, shipped.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-ALLOC-BOUNDARY-PAY-" + suffix,
                "AR-ALLOC-BOUNDARY-PAY-KEY-" + suffix, accountId, new BigDecimal("168.00"), "EUR", DATE);
        String allocationReference = "AR-ALLOC-BOUNDARY-EVENT-" + suffix;
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, allocationReference,
                new BigDecimal("168.00"));
        long salesReturnId = sales.requestReturn(ADMIN, 1, shipped.orderId(), "AR-ALLOC-BOUNDARY-SALES-" + suffix,
                "AR-ALLOC-BOUNDARY-SALES-KEY-" + suffix, "Partial return",
                List.of(new SalesReturnLineRequest(1, BigDecimal.ONE)));
        sales.decideReturn(ADMIN, 1, salesReturnId, true, "Return approved.");
        long fulfillmentReturnId = fulfillment.receiveReturn(ADMIN, 1,
                "AR-ALLOC-BOUNDARY-FULFILLMENT-" + suffix, salesReturnId,
                List.of(new ReturnLineRequest(1, BigDecimal.ONE)));
        String refundReference = "AR-ALLOC-BOUNDARY-REFUND-" + suffix;
        var overQuantity = new ReceivableAllocatedRefundRequest(paymentId, invoiceId, allocationReference,
                salesReturnId, fulfillmentReturnId, "AR-ALLOC-BOUNDARY-CREDIT-" + suffix,
                DATE.plusDays(1), "Refund return", List.of(new ReceivableCreditLineRequest(1,
                new BigDecimal("2"))));
        int journalsBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, 1);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.refundAllocatedPayment(ADMIN, 1, refundReference, overQuantity));
        fulfillment.inspectReturnLine(ADMIN, 1, fulfillmentReturnId, 1,
                ReturnCondition.RESTOCKABLE, "Inspected and resalable.");
        assertThrows(IllegalArgumentException.class,
                () -> receivables.refundAllocatedPayment(ADMIN, 1, refundReference, overQuantity));
        assertEquals(journalsBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM accounting_journal WHERE entity_id = ?", Integer.class, 1));
        assertEquals(0, jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_allocated_payment_refund WHERE entity_id = ? "
                        + "AND refund_reference = ?", Integer.class, 1, refundReference));
        assertEquals(new BigDecimal("168.00"), receivables.payment(VIEWER, 1, paymentId).allocatedAmount());

        var accepted = new ReceivableAllocatedRefundRequest(paymentId, invoiceId, allocationReference,
                salesReturnId, fulfillmentReturnId, "AR-ALLOC-BOUNDARY-CREDIT-" + suffix,
                DATE.plusDays(1), "Refund return", List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        var refund = receivables.refundAllocatedPayment(ADMIN, 1, refundReference, accepted);
        assertEquals(new BigDecimal("84.00"), refund.amount());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM receivables_allocated_payment_refund WHERE entity_id = ? "
                        + "AND refund_reference = ?", Integer.class, 1, refundReference));
    }

    /** Partial invoice is allowed; over-billing billable quantity is rejected. */
    @Test
    void partialInvoiceAndOverBillRejection() {
        long orderId = shipOrder(new BigDecimal("5"));
        long first = receivables.createSalesInvoice(ADMIN, 1, "AR-PART-" + suffix,
                "AR-PART-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, first);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-OVER-" + suffix, "AR-OVER-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("4"), null))));
        long second = receivables.createSalesInvoice(ADMIN, 1, "AR-REST-" + suffix,
                "AR-REST-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        assertEquals(new BigDecimal("252.00"), receivables.invoice(VIEWER, 1, second).grossAmount());
        sales.recordInvoicedQuantity(ADMIN, 1, "AR-ADVANCE-INVOICE-" + suffix,
                orderId, 1, new BigDecimal("3"));
        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, second));
        assertEquals(ReceivableInvoiceStatus.DRAFT, receivables.invoice(VIEWER, 1, second).status());
    }

    /** A Sales invoice may snapshot only a Fulfillment shipment belonging to its order. */
    @Test
    void salesInvoiceShipmentReferencesAreEntityAndOrderScoped() {
        var first = shippedOrder(BigDecimal.ONE);
        var second = shippedOrder(BigDecimal.ONE);
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-SHIP-INV-" + suffix,
                "AR-SHIP-INV-KEY-" + suffix, first.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, first.shipmentId())));
        assertEquals(first.shipmentId(), receivables.invoice(VIEWER, 1, invoiceId).lines().getFirst().shipmentId());
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-SHIP-OTHER-" + suffix, "AR-SHIP-OTHER-KEY-" + suffix, first.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, second.shipmentId()))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-SHIP-MISSING-" + suffix, "AR-SHIP-MISSING-KEY-" + suffix, first.orderId(), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, Long.MAX_VALUE))));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
    }

    /** Conflicting payload for the same source key is rejected. */
    @Test
    void duplicateSourceKeyConflict() {
        long orderId = shipOrder(new BigDecimal("3"));
        receivables.createSalesInvoice(ADMIN, 1, "AR-DUP-" + suffix, "AR-DUP-KEY-" + suffix,
                orderId, DATE, List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-DUP-OTHER-" + suffix, "AR-DUP-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("1"), null))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-DUP-REFERENCE-" + suffix, "AR-DUP-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null))));
    }

    /** Credit note cannot exceed invoice; posting reduces open balance. */
    @Test
    void creditNoteCannotExceedInvoiceAndReducesOpenBalance() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-CR-INV-" + suffix,
                "AR-CR-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CR-BAD-" + suffix, "AR-CR-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("4")))));
        long creditId = receivables.createCreditNote(ADMIN, 1, "AR-CR-" + suffix,
                "AR-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("1"))));
        assertEquals(creditId, receivables.createCreditNote(ADMIN, 1, "AR-CR-" + suffix,
                "AR-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("1")))));
        assertEquals(new BigDecimal("84.00"), receivables.creditNote(VIEWER, 1, creditId).grossAmount());
        receivables.postCreditNote(ADMIN, 1, creditId);
        assertEquals(ReceivableCreditStatus.POSTED, receivables.creditNote(VIEWER, 1, creditId).status());
        assertEquals(new BigDecimal("168.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(new BigDecimal("1.000000"), receivables.invoice(VIEWER, 1, invoiceId).lines()
                .getFirst().creditedQuantity());
    }

    /** Entity isolation and VIEWER write denial. */
    @Test
    void entityIsolationAndViewerCannotWrite() {
        long orderId = shipOrder(new BigDecimal("1"));
        assertThrows(SecurityException.class, () -> receivables.createSalesInvoice(VIEWER, 1,
                "AR-VIEW-" + suffix, "AR-VIEW-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null))));
        assertThrows(SecurityException.class, () -> receivables.configurePaymentTerms(VIEWER, 1, 15));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-ISO-" + suffix,
                "AR-ISO-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertThrows(SecurityException.class, () -> receivables.writeOffInvoice(VIEWER, 1, invoiceId,
                "AR-WO-V-" + suffix, "AR-WO-V-KEY-" + suffix, new BigDecimal("1.00"), DATE, "nope"));
        assertThrows(SecurityException.class, () -> receivables.createDebitNote(VIEWER, 1,
                "AR-DN-V-" + suffix, "AR-DN-V-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE))));
        assertThrows(SecurityException.class, () -> receivables.runDunningSimulation(VIEWER, 1, DATE,
                "AR-DUN-V-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> receivables.invoice(VIEWER, 99999, invoiceId));
        assertEquals(30, receivables.paymentTermsDays(VIEWER, 1));
        var statement = receivables.customerStatement(VIEWER, 1, accountId, DATE.minusDays(1), DATE);
        assertEquals(accountId, statement.accountId());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.customerStatement(VIEWER, 1, accountId, DATE, DATE.minusDays(1)));
    }

    /** Partial then full write-off posts EXPENSE/AR and is idempotent on source key. */
    @Test
    void writeOffPartialThenRemainderAndIdempotent() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-WO-INV-" + suffix,
                "AR-WO-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertThrows(IllegalArgumentException.class, () -> receivables.writeOffInvoice(ADMIN, 1, invoiceId,
                "AR-WO-OVER-" + suffix, "AR-WO-OVER-KEY-" + suffix, new BigDecimal("253.00"),
                DATE, "Exceeds open balance"));
        long first = receivables.writeOffInvoice(ADMIN, 1, invoiceId, "AR-WO-1-" + suffix,
                "AR-WO-KEY-1-" + suffix, new BigDecimal("100.00"), DATE, "Partial bad debt");
        assertEquals(first, receivables.writeOffInvoice(ADMIN, 1, invoiceId, "AR-WO-1-" + suffix,
                "AR-WO-KEY-1-" + suffix, new BigDecimal("100.00"), DATE, "Partial bad debt"));
        assertThrows(IllegalArgumentException.class, () -> receivables.writeOffInvoice(ADMIN, 1, invoiceId,
                "AR-WO-1-" + suffix, "AR-WO-KEY-1-" + suffix,
                new BigDecimal("101.00"), DATE, "Changed retry"));
        assertEquals(new BigDecimal("152.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
        receivables.writeOffInvoice(ADMIN, 1, invoiceId, "AR-WO-2-" + suffix,
                "AR-WO-KEY-2-" + suffix, new BigDecimal("152.00"), DATE, "Remainder");
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
        assertThrows(IllegalArgumentException.class, () -> receivables.writeOffInvoice(ADMIN, 1, invoiceId,
                "AR-WO-ZERO-" + suffix, "AR-WO-ZERO-KEY-" + suffix,
                BigDecimal.ONE, DATE, "No remaining balance"));
        TrialBalanceRow expense = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("6000")).findFirst().orElseThrow();
        assertTrue(expense.debitBalance().compareTo(new BigDecimal("252.00")) >= 0);
        assertTrue(receivables.invoiceHistory(VIEWER, 1, invoiceId).stream()
                .anyMatch(event -> event.note().contains("Write-off")));
    }

    /** Debit note increases open balance and posts a balanced CUSTOMER-DEBIT journal. */
    @Test
    void debitNoteIncreasesOpenBalanceAndPostsJournal() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-DN-INV-" + suffix,
                "AR-DN-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long debitId = receivables.createDebitNote(ADMIN, 1, "AR-DN-" + suffix,
                "AR-DN-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE)));
        assertEquals(debitId, receivables.createDebitNote(ADMIN, 1, "AR-DN-" + suffix,
                "AR-DN-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE))));
        assertEquals(new BigDecimal("84.00"), receivables.debitNote(VIEWER, 1, debitId).grossAmount());
        receivables.postDebitNote(ADMIN, 1, debitId);
        assertEquals(ReceivableDebitStatus.POSTED, receivables.debitNote(VIEWER, 1, debitId).status());
        assertEquals(new BigDecimal("336.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        TrialBalanceRow ar = accounting.trialBalance(VIEWER, 1, DATE).stream()
                .filter(row -> row.accountCode().equals("1100")).findFirst().orElseThrow();
        assertEquals(new BigDecimal("336.00"), ar.debitBalance());
    }

    /** Source, document-date, status and posting evidence are preserved in a bounded adjustment read. */
    @Test
    void subscriptionAdjustmentReadFiltersPostedSourceAndDateWithPostingEvidence() {
        LocalDate fromDate = LocalDate.of(2030, 7, 1);
        LocalDate toDate = LocalDate.of(2030, 7, 31);
        String taxCategory = "VAT20-" + suffix;
        long creditInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-CREDIT-INV-" + suffix);
        long creditId = createPostedCreditNote(1, creditInvoice, fromDate, "AR-SUB-ADJ-CREDIT-IN-" + suffix);
        LocalDate reversedCreditDate = fromDate.plusDays(14);
        long reversedCreditInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-REVERSED-INV-" + suffix);
        long reversedCreditId = createPostedCreditNote(1, reversedCreditInvoice, reversedCreditDate,
                "AR-SUB-ADJ-CREDIT-REVERSED-" + suffix);
        long reversedCreditJournalId = receivables.creditNote(VIEWER, 1, reversedCreditId).journalId();
        accounting.reverseJournal(ADMIN, 1, reversedCreditJournalId, "AR-SUB-ADJ-REV-" + suffix,
                reversedCreditDate.plusDays(1), "Reverse Subscription credit adjustment journal");
        long debitInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-DEBIT-INV-" + suffix);
        long debitId = createPostedDebitNote(1, debitInvoice, toDate, "AR-SUB-ADJ-DEBIT-IN-" + suffix);

        long beforeInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-BEFORE-INV-" + suffix);
        createPostedCreditNote(1, beforeInvoice, fromDate.minusDays(1), "AR-SUB-ADJ-CREDIT-BEFORE-" + suffix);
        long afterInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-AFTER-INV-" + suffix);
        createPostedDebitNote(1, afterInvoice, toDate.plusDays(1), "AR-SUB-ADJ-DEBIT-AFTER-" + suffix);
        long manualInvoice = receivables.createManualInvoice(ADMIN, 1, "AR-SUB-ADJ-MANUAL-" + suffix,
                "AR-SUB-ADJ-MANUAL-KEY-" + suffix, accountId, "EUR", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Manual service", BigDecimal.ONE,
                        new BigDecimal("10.00"), "VAT20-" + suffix)));
        receivables.postInvoice(ADMIN, 1, manualInvoice);
        createPostedCreditNote(1, manualInvoice, fromDate.plusDays(10), "AR-SUB-ADJ-CREDIT-MANUAL-" + suffix);
        long draftInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-DRAFT-INV-" + suffix);
        receivables.createCreditNote(ADMIN, 1, "AR-SUB-ADJ-CREDIT-DRAFT-" + suffix,
                "AR-SUB-ADJ-CREDIT-DRAFT-KEY-" + suffix, draftInvoice, fromDate.plusDays(5),
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.createDebitNote(ADMIN, 1, "AR-SUB-ADJ-DEBIT-DRAFT-" + suffix,
                "AR-SUB-ADJ-DEBIT-DRAFT-KEY-" + suffix, draftInvoice, fromDate.plusDays(5),
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE)));
        long cancelledInvoice = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SUB-ADJ-CANCELLED-INV-" + suffix);
        long cancelledCredit = receivables.createCreditNote(ADMIN, 1, "AR-SUB-ADJ-CREDIT-CANCELLED-" + suffix,
                "AR-SUB-ADJ-CREDIT-CANCELLED-KEY-" + suffix, cancelledInvoice, fromDate.plusDays(6),
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.cancelCreditDraft(ADMIN, 1, cancelledCredit, "Cancelled before posting");

        EntityCustomer otherEntity = createSubscriptionAdjustmentEntity();
        String otherTaxCategory = "VAT20-ISO-" + suffix;
        long otherInvoice = postedSubscriptionInvoice(otherEntity.entityId(), otherEntity.customerId(), "USD",
                otherTaxCategory, "AR-SUB-ADJ-OTHER-INV-" + suffix);
        createPostedCreditNote(otherEntity.entityId(), otherInvoice, fromDate.plusDays(2),
                "AR-SUB-ADJ-OTHER-CREDIT-" + suffix);

        var firstPage = receivables.searchPostedSubscriptionInvoiceAdjustments(VIEWER, 1,
                fromDate, toDate, 0, 2);
        assertEquals(3, firstPage.total());
        assertEquals(2, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertAdjustmentEvidence(firstPage.entries().get(0), debitId, debitInvoice,
                ReceivableSubscriptionInvoiceAdjustment.DocumentType.DEBIT_NOTE,
                "AR-SUB-ADJ-DEBIT-IN-" + suffix, toDate, false);
        assertAdjustmentEvidence(firstPage.entries().get(1), reversedCreditId, reversedCreditInvoice,
                ReceivableSubscriptionInvoiceAdjustment.DocumentType.CREDIT_NOTE,
                "AR-SUB-ADJ-CREDIT-REVERSED-" + suffix, reversedCreditDate, true);

        var lastPage = receivables.searchPostedSubscriptionInvoiceAdjustments(VIEWER, 1,
                fromDate, toDate, 1, 2);
        assertEquals(3, lastPage.total());
        assertEquals(1, lastPage.entries().size());
        assertFalse(lastPage.hasNext());
        assertAdjustmentEvidence(lastPage.entries().getFirst(), creditId, creditInvoice,
                ReceivableSubscriptionInvoiceAdjustment.DocumentType.CREDIT_NOTE,
                "AR-SUB-ADJ-CREDIT-IN-" + suffix, fromDate, false);

        var singleDate = receivables.searchPostedSubscriptionInvoiceAdjustments(VIEWER, 1,
                fromDate, fromDate, 0, 10);
        assertEquals(1, singleDate.total());
        assertEquals(creditId, singleDate.entries().getFirst().id());
        var otherEntityPage = receivables.searchPostedSubscriptionInvoiceAdjustments(ADMIN, otherEntity.entityId(),
                fromDate, toDate, 0, 10);
        assertEquals(1, otherEntityPage.total());
        assertEquals(otherEntity.entityId(), otherEntityPage.entries().getFirst().entityId());
        assertEquals("USD", otherEntityPage.entries().getFirst().currency());
        var empty = receivables.searchPostedSubscriptionInvoiceAdjustments(VIEWER, 1,
                toDate.plusDays(2), toDate.plusDays(3), 0, 10);
        assertEquals(0, empty.total());
        assertTrue(empty.entries().isEmpty());
        assertFalse(empty.hasNext());
        assertThrows(IllegalArgumentException.class, () -> receivables.searchPostedSubscriptionInvoiceAdjustments(
                VIEWER, 1, toDate, fromDate, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> receivables.searchPostedSubscriptionInvoiceAdjustments(
                VIEWER, 1, null, toDate, 0, 10));
        assertThrows(IllegalArgumentException.class, () -> receivables.searchPostedSubscriptionInvoiceAdjustments(
                VIEWER, 1, fromDate, toDate, -1, 10));
        assertThrows(IllegalArgumentException.class, () -> receivables.searchPostedSubscriptionInvoiceAdjustments(
                VIEWER, 1, fromDate, toDate, 0, 101));
        assertThrows(IllegalArgumentException.class, () -> receivables.searchPostedSubscriptionInvoiceAdjustments(
                ADMIN, Long.MAX_VALUE, fromDate, toDate, 0, 10));
    }

    /** Sales documents use their own dates, preserve source-line attribution and expose linked reversals. */
    @Test
    void postedSalesDocumentsFilterBySourceAndDocumentDateWithStablePaging() {
        LocalDate fromDate = LocalDate.of(2030, 7, 1);
        LocalDate toDate = LocalDate.of(2030, 7, 31);
        ShippedOrder shipped = shippedOrder(new BigDecimal("2"), new BigDecimal("44.00"));
        long taxRuleId = pricing.taxRule(ADMIN, 1, "VAT20-" + suffix, DATE).id();
        var shipping = new ReceivableSalesShippingCharge("EUR", new BigDecimal("2.80"),
                new BigDecimal("0.56"), new BigDecimal("3.36"), "VAT20-" + suffix,
                taxRuleId, new BigDecimal("20.0000"), false);
        String invoiceReference = "AR-SALES-DOC-INVOICE-" + suffix;
        long invoiceId = receivables.createSalesInvoiceWithCapturedLineAmounts(ADMIN, 1,
                invoiceReference, invoiceReference + "-KEY", shipped.orderId(), fromDate,
                List.of(new ReceivableSalesInvoiceLine(1, new BigDecimal("2"), shipped.shipmentId(),
                        new BigDecimal("70.00"), new BigDecimal("14.00"), new BigDecimal("84.00"))), shipping);
        receivables.postInvoice(ADMIN, 1, invoiceId);

        LocalDate creditDate = toDate;
        String creditReference = "AR-SALES-DOC-CREDIT-" + suffix;
        long creditId = receivables.createCreditNote(ADMIN, 1, creditReference, creditReference + "-KEY",
                invoiceId, creditDate, List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.postCreditNote(ADMIN, 1, creditId);
        long creditJournalId = receivables.creditNote(VIEWER, 1, creditId).journalId();
        long reversalId = accounting.reverseJournal(ADMIN, 1, creditJournalId,
                "AR-SALES-DOC-REV-" + suffix, creditDate.plusDays(1), "Reverse Sales credit posting");

        LocalDate debitDate = fromDate.plusDays(14);
        String debitReference = "AR-SALES-DOC-DEBIT-" + suffix;
        long debitId = receivables.createDebitNote(ADMIN, 1, debitReference, debitReference + "-KEY",
                invoiceId, debitDate, List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE)));
        receivables.postDebitNote(ADMIN, 1, debitId);

        long olderOrderId = shipOrder(BigDecimal.ONE);
        long olderInvoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-SALES-DOC-OLDER-" + suffix,
                "AR-SALES-DOC-OLDER-KEY-" + suffix, olderOrderId, fromDate.minusDays(1),
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, olderInvoiceId);
        long inRangeCreditId = createPostedCreditNote(1, olderInvoiceId, fromDate.plusDays(9),
                "AR-SALES-DOC-OLDER-CREDIT-" + suffix);

        String taxCategory = "VAT20-" + suffix;
        long subscriptionInvoiceId = postedSubscriptionInvoice(1, accountId, "EUR", taxCategory,
                "AR-SALES-DOC-SUBSCRIPTION-" + suffix);
        createPostedCreditNote(1, subscriptionInvoiceId, fromDate.plusDays(5),
                "AR-SALES-DOC-SUBSCRIPTION-CREDIT-" + suffix);
        long manualInvoiceId = receivables.createManualInvoice(ADMIN, 1, "AR-SALES-DOC-MANUAL-" + suffix,
                "AR-SALES-DOC-MANUAL-KEY-" + suffix, accountId, "EUR", fromDate, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Manual service", BigDecimal.ONE,
                        new BigDecimal("10.00"), taxCategory)));
        receivables.postInvoice(ADMIN, 1, manualInvoiceId);
        createPostedCreditNote(1, manualInvoiceId, fromDate.plusDays(6),
                "AR-SALES-DOC-MANUAL-CREDIT-" + suffix);
        receivables.createCreditNote(ADMIN, 1, "AR-SALES-DOC-DRAFT-CREDIT-" + suffix,
                "AR-SALES-DOC-DRAFT-CREDIT-KEY-" + suffix, invoiceId, fromDate.plusDays(7),
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));

        var firstPage = receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 0, 2);
        assertEquals(4, firstPage.total());
        assertEquals(2, firstPage.entries().size());
        assertTrue(firstPage.hasNext());
        assertEquals(ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, firstPage.evidenceAvailability());
        assertEquals(ReceivableSalesDocumentType.CREDIT_NOTE, firstPage.entries().getFirst().documentType());
        assertEquals(creditId, firstPage.entries().getFirst().id());
        assertEquals(creditJournalId, firstPage.entries().getFirst().accountingEvidence().journalId());
        assertEquals(reversalId, firstPage.entries().getFirst().accountingEvidence().reversalJournalId());
        assertEquals(creditDate.plusDays(1), firstPage.entries().getFirst().accountingEvidence().reversalJournalDate());
        assertEquals(ReceivableSalesDocumentType.DEBIT_NOTE, firstPage.entries().getLast().documentType());
        assertEquals(debitId, firstPage.entries().getLast().id());

        var secondPage = receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 1, 2);
        assertEquals(4, secondPage.total());
        assertEquals(2, secondPage.entries().size());
        assertFalse(secondPage.hasNext());
        assertEquals(inRangeCreditId, secondPage.entries().getFirst().id());
        assertEquals(olderInvoiceId, secondPage.entries().getFirst().invoiceId());
        assertEquals(ReceivableSalesDocumentType.INVOICE, secondPage.entries().getLast().documentType());
        var invoice = secondPage.entries().getLast();
        assertEquals(invoiceId, invoice.id());
        assertEquals(shipped.orderId(), invoice.salesOrderId());
        assertEquals(accountId, invoice.customerAccountId());
        assertEquals(new BigDecimal("72.80"), invoice.netAmount());
        assertEquals(new BigDecimal("14.56"), invoice.taxAmount());
        assertEquals(new BigDecimal("87.36"), invoice.grossAmount());
        assertEquals(ReceivableSalesDocumentLine.Bucket.PRODUCT, invoice.lines().getFirst().bucket());
        assertEquals(skuId, invoice.lines().getFirst().skuId());
        assertEquals(1, invoice.lines().getFirst().salesOrderLineNumber());
        assertEquals(shipped.shipmentId(), invoice.lines().getFirst().shipmentId());
        assertEquals(ReceivableSalesDocumentLine.Bucket.NON_PRODUCT, invoice.lines().getLast().bucket());
        assertNull(invoice.lines().getLast().skuId());
        assertEquals(1, firstPage.entries().getFirst().lines().getFirst().invoiceLineNumber());
        assertEquals(1, firstPage.entries().getFirst().lines().getFirst().salesOrderLineNumber());

        var inclusiveBoundary = receivables.searchPostedSalesDocuments(VIEWER, 1,
                fromDate, fromDate, 0, 10);
        assertEquals(1, inclusiveBoundary.total());
        assertEquals(invoiceId, inclusiveBoundary.entries().getFirst().id());
        var empty = receivables.searchPostedSalesDocuments(VIEWER, 1,
                toDate.plusDays(2), toDate.plusDays(3), 0, 10);
        assertEquals(0, empty.total());
        assertTrue(empty.entries().isEmpty());
        assertEquals(ReceivableSalesDocumentPage.EvidenceAvailability.AVAILABLE, empty.evidenceAvailability());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPostedSalesDocuments(VIEWER, 1, toDate, fromDate, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPostedSalesDocuments(VIEWER, 1, null, toDate, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 1001, 10));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.searchPostedSalesDocuments(ADMIN, Long.MAX_VALUE, fromDate, toDate, 0, 10));
    }

    /** A reversal inside the cohort brings its earlier posted Sales document into the bounded page. */
    @Test
    void postedSalesDocumentsIncludeEarlierDocumentsReversedInsideTheDateWindow() {
        LocalDate invoiceDate = LocalDate.of(2030, 7, 1);
        LocalDate fromDate = LocalDate.of(2030, 7, 10);
        LocalDate toDate = LocalDate.of(2030, 7, 20);
        LocalDate reversalDate = LocalDate.of(2030, 7, 15);
        long orderId = shipOrder(BigDecimal.ONE);
        String reference = "AR-SALES-REV-" + suffix;
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, reference, reference + "-KEY",
                orderId, invoiceDate, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long sourceJournalId = receivables.invoice(VIEWER, 1, invoiceId).journalId();
        accounting.reverseJournal(ADMIN, 1, sourceJournalId, "AR-REV-WINDOW-" + suffix,
                reversalDate, "Reverse earlier Sales invoice");

        LocalDate insideDocumentDate = LocalDate.of(2030, 7, 12);
        long insideOrderId = shipOrder(BigDecimal.ONE);
        String insideReference = "AR-SALES-BOTH-" + suffix;
        long insideInvoiceId = receivables.createSalesInvoice(ADMIN, 1, insideReference,
                insideReference + "-KEY", insideOrderId, insideDocumentDate,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, insideInvoiceId);
        long insideSourceJournalId = receivables.invoice(VIEWER, 1, insideInvoiceId).journalId();
        accounting.reverseJournal(ADMIN, 1, insideSourceJournalId, "AR-REV-BOTH-" + suffix,
                reversalDate, "Reverse Sales invoice inside both windows");

        LocalDate outsideReversalDate = toDate.plusDays(1);
        LocalDate latestDocumentDate = LocalDate.of(2030, 7, 18);
        long latestOrderId = shipOrder(BigDecimal.ONE);
        String latestReference = "AR-SALES-OUT-" + suffix;
        long latestInvoiceId = receivables.createSalesInvoice(ADMIN, 1, latestReference,
                latestReference + "-KEY", latestOrderId, latestDocumentDate,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, latestInvoiceId);
        long latestSourceJournalId = receivables.invoice(VIEWER, 1, latestInvoiceId).journalId();
        accounting.reverseJournal(ADMIN, 1, latestSourceJournalId, "AR-REV-OUT-" + suffix,
                outsideReversalDate, "Reverse Sales invoice after the window");

        var firstPage = receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 0, 1);
        var secondPage = receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 1, 1);
        var thirdPage = receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, toDate, 2, 1);

        assertEquals(3, firstPage.total());
        assertEquals(1, firstPage.entries().size());
        assertEquals(latestInvoiceId, firstPage.entries().getFirst().id());
        assertEquals(outsideReversalDate, firstPage.entries().getFirst().accountingEvidence().reversalJournalDate());
        assertTrue(firstPage.hasNext());
        assertEquals(insideInvoiceId, secondPage.entries().getFirst().id());
        assertEquals(reversalDate, secondPage.entries().getFirst().accountingEvidence().reversalJournalDate());
        assertTrue(secondPage.hasNext());
        assertEquals(invoiceId, thirdPage.entries().getFirst().id());
        assertEquals(reversalDate, thirdPage.entries().getFirst().accountingEvidence().reversalJournalDate());
        assertFalse(thirdPage.hasNext());
    }

    /** Mismatched source identities and broken reciprocal reversal links make a page explicitly unavailable. */
    @Test
    void postedSalesDocumentsMarkIncompleteAccountingEvidenceUnavailable() {
        LocalDate fromDate = LocalDate.of(2030, 7, 5);
        long missingJournalOrder = shipOrder(BigDecimal.ONE);
        long missingJournalInvoice = receivables.createSalesInvoice(ADMIN, 1,
                "AR-SALES-DOC-MISSING-JOURNAL-" + suffix, "AR-SALES-DOC-MISSING-JOURNAL-KEY-" + suffix,
                missingJournalOrder, fromDate, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, missingJournalInvoice);
        long missingJournalId = receivables.invoice(VIEWER, 1, missingJournalInvoice).journalId();
        jdbc.update("UPDATE accounting_journal SET source_reference = ? WHERE entity_id = ? AND id = ?",
                "BROKEN-SALES-DOC-REFERENCE-" + suffix, 1, missingJournalId);

        var missing = receivables.searchPostedSalesDocuments(VIEWER, 1, fromDate, fromDate, 0, 10);
        assertEquals(ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE, missing.evidenceAvailability());
        assertTrue(missing.limitationNote().contains("Accounting evidence"));
        assertTrue(missing.entries().getFirst().postingJournalId() != null);
        assertNull(missing.entries().getFirst().accountingEvidence());

        LocalDate reversalDate = fromDate.plusDays(1);
        LocalDate sourceDate = fromDate.minusDays(1);
        long reversedOrder = shipOrder(BigDecimal.ONE);
        long reversedInvoice = receivables.createSalesInvoice(ADMIN, 1,
                "AR-SALES-DOC-BROKEN-REVERSAL-" + suffix, "AR-SALES-DOC-BROKEN-REVERSAL-KEY-" + suffix,
                reversedOrder, sourceDate, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, reversedInvoice);
        long originalJournalId = receivables.invoice(VIEWER, 1, reversedInvoice).journalId();
        accounting.reverseJournal(ADMIN, 1, originalJournalId, "AR-DOC-BROKEN-REV-" + suffix,
                reversalDate, "Sales source reversal evidence test");
        jdbc.update("UPDATE accounting_journal SET reversed_by_id = NULL WHERE entity_id = ? AND id = ?",
                1, originalJournalId);

        var brokenReversal = receivables.searchPostedSalesDocuments(VIEWER, 1,
                reversalDate, reversalDate, 0, 10);
        assertEquals(ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE,
                brokenReversal.evidenceAvailability());
        assertTrue(brokenReversal.entries().getFirst().postingJournalId() != null);
        assertNull(brokenReversal.entries().getFirst().accountingEvidence());

        LocalDate reciprocalOnlyReversalDate = reversalDate.plusDays(1);
        long reciprocalOnlyOrder = shipOrder(BigDecimal.ONE);
        long reciprocalOnlyInvoice = receivables.createSalesInvoice(ADMIN, 1,
                "AR-SALES-DOC-RECIPROCAL-" + suffix, "AR-SALES-DOC-RECIPROCAL-KEY-" + suffix,
                reciprocalOnlyOrder, sourceDate, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, reciprocalOnlyInvoice);
        long reciprocalOnlySourceId = receivables.invoice(VIEWER, 1, reciprocalOnlyInvoice).journalId();
        long reciprocalOnlyReversalId = accounting.reverseJournal(ADMIN, 1, reciprocalOnlySourceId,
                "AR-DOC-RECIP-REV-" + suffix, reciprocalOnlyReversalDate,
                "Sales source with one-sided reversal evidence");
        jdbc.update("UPDATE accounting_journal SET reversal_of_id = NULL WHERE entity_id = ? AND id = ?",
                1, reciprocalOnlyReversalId);

        var reciprocalOnly = receivables.searchPostedSalesDocuments(VIEWER, 1,
                reciprocalOnlyReversalDate, reciprocalOnlyReversalDate, 0, 10);
        assertEquals(ReceivableSalesDocumentPage.EvidenceAvailability.UNAVAILABLE,
                reciprocalOnly.evidenceAvailability());
        assertEquals(reciprocalOnlyInvoice, reciprocalOnly.entries().getFirst().id());
        assertNull(reciprocalOnly.entries().getFirst().accountingEvidence());
    }

    /** Draft credits reserve remaining capacity; credit and debit drafts cancel with history. */
    @Test
    void creditAndDebitDraftsCanBeCancelledAndRead() {
        long orderId = shipOrder(new BigDecimal("3"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-CANCEL-NOTE-INV-" + suffix,
                "AR-CANCEL-NOTE-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);

        var creditLines = List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, null, creditLines));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE, null));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE, List.of()));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE,
                java.util.Collections.nCopies(41, creditLines.getFirst())));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ZERO))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("-1")))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("1.0000001")))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(99, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-BAD-" + suffix, "AR-CREDIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(creditLines.getFirst(), creditLines.getFirst())));
        long creditId = receivables.createCreditNote(ADMIN, 1, "AR-CREDIT-DRAFT-" + suffix,
                "AR-CREDIT-DRAFT-KEY-" + suffix, invoiceId, DATE, creditLines);
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-DRAFT-" + suffix, "AR-CREDIT-DRAFT-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("2")))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-RESERVED-" + suffix, "AR-CREDIT-RESERVED-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, new BigDecimal("3")))));
        long secondCreditId = receivables.createCreditNote(ADMIN, 1,
                "AR-CREDIT-DRAFT-EXTRA-" + suffix, "AR-CREDIT-DRAFT-EXTRA-KEY-" + suffix,
                invoiceId, DATE, creditLines);
        var creditSearch = receivables.searchCreditNotes(VIEWER, 1, "AR-CREDIT-DRAFT-",
                ReceivableCreditStatus.DRAFT, 0, 1);
        assertEquals(2, creditSearch.total());
        assertTrue(creditSearch.hasNext());
        assertFalse(receivables.searchCreditNotes(VIEWER, 1, "", null, 1, 1).hasNext());
        assertEquals(1, receivables.creditHistory(VIEWER, 1, creditId).size());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelCreditDraft(ADMIN, 1, creditId, " "));
        assertThrows(SecurityException.class,
                () -> receivables.cancelCreditDraft(VIEWER, 1, creditId, "Viewer denied"));
        receivables.cancelCreditDraft(ADMIN, 1, creditId, "Customer requested cancellation");
        receivables.cancelCreditDraft(ADMIN, 1, secondCreditId, "Customer requested cancellation");
        assertEquals(ReceivableCreditStatus.CANCELLED, receivables.creditNote(VIEWER, 1, creditId).status());
        assertEquals(2, receivables.creditHistory(VIEWER, 1, creditId).size());
        assertThrows(IllegalArgumentException.class, () -> receivables.postCreditNote(ADMIN, 1, creditId));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelCreditDraft(ADMIN, 1, creditId, "Already cancelled"));

        var debitLines = List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, null, debitLines));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE, null));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE, List.of()));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE,
                java.util.Collections.nCopies(41, debitLines.getFirst())));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ZERO))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, new BigDecimal("-1")))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, new BigDecimal("1.0000001")))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(99, BigDecimal.ONE))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-BAD-" + suffix, "AR-DEBIT-BAD-KEY-" + suffix, invoiceId, DATE,
                List.of(debitLines.getFirst(), debitLines.getFirst())));
        long debitId = receivables.createDebitNote(ADMIN, 1, "AR-DEBIT-DRAFT-" + suffix,
                "AR-DEBIT-DRAFT-KEY-" + suffix, invoiceId, DATE, debitLines);
        assertEquals(debitId, receivables.createDebitNote(ADMIN, 1, "AR-DEBIT-DRAFT-" + suffix,
                "AR-DEBIT-DRAFT-KEY-" + suffix, invoiceId, DATE, debitLines));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-DRAFT-" + suffix, "AR-DEBIT-DRAFT-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, new BigDecimal("2")))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createDebitNote(ADMIN, 1,
                "AR-DEBIT-DUP-" + suffix, "AR-DEBIT-DUP-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE),
                        new ReceivableDebitLineRequest(1, BigDecimal.ONE))));
        assertEquals(1, receivables.debitHistory(VIEWER, 1, debitId).size());
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelDebitDraft(ADMIN, 1, debitId, " "));
        assertThrows(SecurityException.class,
                () -> receivables.cancelDebitDraft(VIEWER, 1, debitId, "Viewer denied"));
        receivables.cancelDebitDraft(ADMIN, 1, debitId, "Charge withdrawn");
        assertEquals(ReceivableDebitStatus.CANCELLED, receivables.debitNote(VIEWER, 1, debitId).status());
        assertEquals(2, receivables.debitHistory(VIEWER, 1, debitId).size());
        assertThrows(IllegalArgumentException.class, () -> receivables.postDebitNote(ADMIN, 1, debitId));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelDebitDraft(ADMIN, 1, debitId, "Already cancelled"));
    }

    /** A credit draft cannot post for more than the invoice balance after intervening allocation. */
    @Test
    void creditPostingRechecksTheCurrentInvoiceBalance() {
        long orderId = shipOrder(BigDecimal.ONE);
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-STALE-CR-INV-" + suffix,
                "AR-STALE-CR-INV-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        long creditId = receivables.createCreditNote(ADMIN, 1, "AR-STALE-CR-" + suffix,
                "AR-STALE-CR-KEY-" + suffix, invoiceId, DATE,
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        long paymentId = receivables.recordPayment(ADMIN, 1, "AR-STALE-CR-PAY-" + suffix,
                "AR-STALE-CR-PAY-KEY-" + suffix, accountId, new BigDecimal("84.00"), "EUR", DATE);
        receivables.allocatePayment(ADMIN, 1, paymentId, invoiceId, new BigDecimal("84.00"));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, invoiceId).openBalance());
        assertThrows(IllegalArgumentException.class, () -> receivables.postCreditNote(ADMIN, 1, creditId));
        assertEquals(ReceivableCreditStatus.DRAFT, receivables.creditNote(VIEWER, 1, creditId).status());
    }

    /** Dunning simulation assigns L1/L2/L3 from days overdue thresholds. */
    @Test
    void dunningSimulationAssignsLevels() {
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        assertThrows(IllegalArgumentException.class, () -> receivables.simulateDunning(VIEWER, 1, null));
        long orderL1 = shipOrder(new BigDecimal("1"));
        long invL1 = receivables.createSalesInvoice(ADMIN, 1, "AR-DUN-L1-" + suffix,
                "AR-DUN-L1-KEY-" + suffix, orderL1, DATE.minusDays(5),
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invL1);
        long orderL2 = shipOrder(new BigDecimal("2"));
        long invL2 = receivables.createSalesInvoice(ADMIN, 1, "AR-DUN-L2-" + suffix,
                "AR-DUN-L2-KEY-" + suffix, orderL2, DATE.minusDays(35),
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("2"), null)));
        receivables.postInvoice(ADMIN, 1, invL2);
        long orderL3 = shipOrder(new BigDecimal("3"));
        long invL3 = receivables.createSalesInvoice(ADMIN, 1, "AR-DUN-L3-" + suffix,
                "AR-DUN-L3-KEY-" + suffix, orderL3, DATE.minusDays(70),
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("3"), null)));
        receivables.postInvoice(ADMIN, 1, invL3);
        var notices = receivables.simulateDunning(VIEWER, 1, DATE);
        assertEquals(DunningLevel.L1, notices.stream().filter(n -> n.invoiceId() == invL1).findFirst()
                .orElseThrow().level());
        assertEquals(DunningLevel.L2, notices.stream().filter(n -> n.invoiceId() == invL2).findFirst()
                .orElseThrow().level());
        assertEquals(DunningLevel.L3, notices.stream().filter(n -> n.invoiceId() == invL3).findFirst()
                .orElseThrow().level());
        long runId = receivables.runDunningSimulation(ADMIN, 1, DATE, "AR-DUN-RUN-" + suffix);
        assertEquals(runId, receivables.runDunningSimulation(ADMIN, 1, DATE, "AR-DUN-RUN-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> receivables.runDunningSimulation(ADMIN, 1,
                DATE.plusDays(1), "AR-DUN-RUN-" + suffix));
        assertTrue(receivables.dunningRun(VIEWER, 1, runId).noticeCount() >= 3);
        long draftId = receivables.createSalesInvoice(ADMIN, 1, "AR-PREV-" + suffix,
                "AR-PREV-KEY-" + suffix, shipOrder(new BigDecimal("4")), DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        var preview = receivables.previewInvoicePosting(VIEWER, 1, draftId);
        assertTrue(preview.stream().anyMatch(line -> line.role().equals("ACCOUNTS_RECEIVABLE")));
    }

    /** Draft cancel works; posted invoices cannot be cancelled. */
    @Test
    void cancelDraftButNotPosted() {
        long orderId = shipOrder(new BigDecimal("1"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-CAN-" + suffix,
                "AR-CAN-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        assertThrows(IllegalArgumentException.class, () -> receivables.writeOffInvoice(ADMIN, 1, invoiceId,
                "AR-CAN-WO-" + suffix, "AR-CAN-WO-KEY-" + suffix, BigDecimal.ONE,
                DATE, "Draft invoice"));
        receivables.cancelDraft(ADMIN, 1, invoiceId, "Customer withdrew.");
        assertEquals(ReceivableInvoiceStatus.CANCELLED, receivables.invoice(VIEWER, 1, invoiceId).status());
        long postedId = receivables.createSalesInvoice(ADMIN, 1, "AR-CAN2-" + suffix,
                "AR-CAN2-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, postedId);
        assertThrows(IllegalArgumentException.class,
                () -> receivables.cancelDraft(ADMIN, 1, postedId, "Too late."));
    }

    /** Aging buckets classify overdue open balances. */
    @Test
    void agingBucketsWithOverdueInvoice() {
        long orderId = shipOrder(new BigDecimal("1"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-AGE-" + suffix,
                "AR-AGE-KEY-" + suffix, orderId, DATE.minusDays(45),
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        receivables.postInvoice(ADMIN, 1, invoiceId);
        postedInvoiceDueOn("AR-AGE-CURRENT-" + suffix, DATE);
        postedInvoiceDueOn("AR-AGE-DAY-1-" + suffix, DATE.minusDays(1));
        postedInvoiceDueOn("AR-AGE-DAY-30-" + suffix, DATE.minusDays(30));
        postedInvoiceDueOn("AR-AGE-DAY-31-" + suffix, DATE.minusDays(31));
        postedInvoiceDueOn("AR-AGE-DAY-60-" + suffix, DATE.minusDays(60));
        postedInvoiceDueOn("AR-AGE-DAY-61-" + suffix, DATE.minusDays(61));
        postedInvoiceDueOn("AR-AGE-DAY-90-" + suffix, DATE.minusDays(90));
        postedInvoiceDueOn("AR-AGE-DAY-91-" + suffix, DATE.minusDays(91));
        var buckets = receivables.aging(VIEWER, 1, DATE);
        assertEquals(1, buckets.stream().filter(bucket -> bucket.code() == AgingBucketCode.CURRENT)
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(2, buckets.stream().filter(bucket -> bucket.code() == AgingBucketCode.DAYS_1_30)
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(3, buckets.stream().filter(bucket -> bucket.code() == AgingBucketCode.DAYS_31_60)
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(2, buckets.stream().filter(bucket -> bucket.code() == AgingBucketCode.DAYS_61_90)
                .findFirst().orElseThrow().invoiceCount());
        assertEquals(1, buckets.stream().filter(bucket -> bucket.code() == AgingBucketCode.DAYS_90_PLUS)
                .findFirst().orElseThrow().invoiceCount());
        assertTrue(receivables.collectionsQueue(VIEWER, 1, "AR-AGE-" + suffix, 0, 10).total() >= 1);
        var collectionPage = receivables.collectionsQueue(VIEWER, 1, "", 0, 1);
        assertEquals(9, collectionPage.total());
        assertTrue(collectionPage.hasNext());
    }

    /** Pro forma cannot post until converted; GL posts after convert. */
    @Test
    void proFormaRejectsPostUntilConvertedThenPosts() {
        var lines = List.of(new ManualInvoiceLineRequest(null, "Pro forma consulting", BigDecimal.ONE,
                new BigDecimal("100.00"), "VAT20-" + suffix));
        long invoiceId = receivables.createProFormaInvoice(ADMIN, 1, "AR-PF-" + suffix,
                "AR-PF-KEY-" + suffix, accountId, "EUR", DATE, "DE", lines);
        assertEquals(invoiceId, receivables.createProFormaInvoice(ADMIN, 1, "AR-PF-" + suffix,
                "AR-PF-KEY-" + suffix, accountId, "EUR", DATE, "DE", lines));
        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertTrue(draft.proForma());
        assertEquals(ReceivableInvoiceStatus.DRAFT, draft.status());
        IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                () -> receivables.postInvoice(ADMIN, 1, invoiceId));
        assertTrue(rejected.getMessage().toLowerCase().contains("pro forma"));
        assertTrue(receivables.invoice(VIEWER, 1, invoiceId).proForma());
        receivables.convertProForma(ADMIN, 1, invoiceId);
        assertFalse(receivables.invoice(VIEWER, 1, invoiceId).proForma());
        assertTrue(receivables.invoiceHistory(VIEWER, 1, invoiceId).stream()
                .anyMatch(event -> event.note().toLowerCase().contains("pro forma converted")));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertTrue(posted.journalId() != null && posted.journalId() > 0);
        assertEquals(new BigDecimal("120.00"), posted.openBalance());
    }

    /** Manual invoices snapshot Catalog/CRM/Pricing details and post without Sales quantity effects. */
    @Test
    void manualInvoiceUsesHistoricalSnapshotsAndPosts() {
        var lines = List.of(new ManualInvoiceLineRequest(skuId, " ", new BigDecimal("2"),
                new BigDecimal("35.00"), "VAT20-" + suffix),
                new ManualInvoiceLineRequest(null, "Inclusive pump", BigDecimal.ONE,
                        new BigDecimal("70.00"), "VAT-IN-" + suffix),
                new ManualInvoiceLineRequest(skuId, "Pump custom description", BigDecimal.ONE,
                        new BigDecimal("10.00"), "VAT0-" + suffix));
        long invoiceId = receivables.createManualInvoice(ADMIN, 1, "AR-MANUAL-" + suffix,
                "AR-MANUAL-KEY-" + suffix, accountId, "EUR", DATE, "DE", lines);
        assertEquals(invoiceId, receivables.createManualInvoice(ADMIN, 1, "AR-MANUAL-" + suffix,
                "AR-MANUAL-KEY-" + suffix, accountId, "EUR", DATE, "DE", lines));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-MANUAL-" + suffix, "AR-MANUAL-KEY-" + suffix, accountId, "EUR", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(skuId, " ", new BigDecimal("2"),
                        new BigDecimal("36.00"), "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.convertProForma(ADMIN, 1, invoiceId));
        long zeroVatInvoice = receivables.createManualInvoice(ADMIN, 1, "AR-MANUAL-NOVAT-" + suffix,
                "AR-MANUAL-NOVAT-KEY-" + suffix, accountId, "EUR", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "Zero-rated service", BigDecimal.ONE,
                        new BigDecimal("10.00"), "VAT0-" + suffix)));
        assertEquals(new BigDecimal("0.00"), receivables.invoice(VIEWER, 1, zeroVatInvoice).taxAmount());
        assertEquals(2, receivables.previewInvoicePosting(VIEWER, 1, zeroVatInvoice).size());
        var drafts = receivables.searchInvoices(VIEWER, 1, "", ReceivableInvoiceStatus.DRAFT, 0, 1);
        assertEquals(2, drafts.total());
        assertTrue(drafts.hasNext());

        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals("MANUAL", draft.sourceType().name());
        assertEquals("AR pump " + suffix, draft.lines().getFirst().description());
        assertEquals(new BigDecimal("138.33"), draft.netAmount());
        assertEquals(new BigDecimal("25.67"), draft.taxAmount());
        assertEquals(new BigDecimal("164.00"), draft.grossAmount());
        assertEquals(new BigDecimal("20.0000"), draft.lines().getFirst().taxRate());
        assertEquals("Pump custom description", draft.lines().getLast().description());
        assertTrue(draft.lines().get(1).taxInclusive());
        assertEquals(new BigDecimal("58.33"), draft.lines().get(1).netAmount());
        assertEquals(new BigDecimal("11.67"), draft.lines().get(1).taxAmount());
        var search = receivables.searchInvoices(VIEWER, 1, "AR-MANUAL-" + suffix,
                ReceivableInvoiceStatus.DRAFT, 0, 10);
        assertEquals(1, search.total());
        assertEquals(invoiceId, search.entries().getFirst().id());
        assertFalse(search.hasNext());
        assertEquals(3, receivables.previewInvoicePosting(VIEWER, 1, invoiceId).size());

        receivables.postInvoice(ADMIN, 1, invoiceId);
        assertEquals(ReceivableInvoiceStatus.POSTED, receivables.invoice(VIEWER, 1, invoiceId).status());
        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, invoiceId));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.previewInvoicePosting(VIEWER, 1, invoiceId));
        assertEquals(2, receivables.invoiceHistory(VIEWER, 1, invoiceId).size());
        receivables.postInvoice(ADMIN, 1, zeroVatInvoice);
        long zeroVatDebit = receivables.createDebitNote(ADMIN, 1, "AR-ZERO-DEBIT-" + suffix,
                "AR-ZERO-DEBIT-KEY-" + suffix, zeroVatInvoice, DATE,
                List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE)));
        receivables.postDebitNote(ADMIN, 1, zeroVatDebit);
        long zeroVatCredit = receivables.createCreditNote(ADMIN, 1, "AR-ZERO-CREDIT-" + suffix,
                "AR-ZERO-CREDIT-KEY-" + suffix, zeroVatInvoice, DATE,
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.postCreditNote(ADMIN, 1, zeroVatCredit);
        assertEquals(new BigDecimal("10.00"), receivables.invoice(VIEWER, 1, zeroVatInvoice).openBalance());
        assertThrows(IllegalArgumentException.class, () -> receivables.convertProForma(ADMIN, 1, invoiceId));
    }

    /** Subscription invoices use an exclusive dated rule and post through the standard AR journal path. */
    @Test
    void subscriptionInvoiceIsSourceTypedIdempotentAndPostsBalanced() {
        String reference = "AR-SUBSCRIPTION-" + suffix;
        String sourceKey = "SUBSCRIPTION-1-" + suffix;
        String taxCategory = "AR-SUB-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Subscription invoice tax snapshot");
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), DATE);
        pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("5"), false,
                DATE.plusDays(1), LocalDate.of(2099, 12, 31));
        List<ManualInvoiceLineRequest> lines = List.of(new ManualInvoiceLineRequest(null,
                "Subscription service", BigDecimal.ONE, new BigDecimal("100.00"), taxCategory));
        long invoiceId = receivables.createSubscriptionInvoice(ADMIN, 1, reference, sourceKey,
                accountId, "EUR", DATE, "NL", lines);
        assertEquals(invoiceId, receivables.createSubscriptionInvoice(ADMIN, 1, reference, sourceKey,
                accountId, "EUR", DATE, "NL", lines));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSubscriptionInvoice(ADMIN, 1,
                reference, sourceKey, accountId, "EUR", DATE, "NL",
                List.of(new ManualInvoiceLineRequest(null, "Subscription service", BigDecimal.ONE,
                        new BigDecimal("101.00"), taxCategory))));

        var draft = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceSourceType.SUBSCRIPTION, draft.sourceType());
        assertEquals(DATE, draft.invoiceDate());
        assertEquals("NL", draft.countryCode());
        assertEquals(new BigDecimal("100.00"), draft.netAmount());
        assertEquals(new BigDecimal("20.00"), draft.taxAmount());
        assertEquals(new BigDecimal("120.00"), draft.grossAmount());
        var filtered = receivables.searchInvoices(VIEWER, 1, reference,
                ReceivableInvoiceStatus.DRAFT, 0, 10);
        assertEquals(1, filtered.total());
        assertEquals(ReceivableInvoiceSourceType.SUBSCRIPTION, filtered.entries().getFirst().sourceType());

        long manualInvoiceId = receivables.createManualInvoice(ADMIN, 1, "AR-MANUAL-SUB-" + suffix,
                "AR-MANUAL-SUB-KEY-" + suffix, accountId, "EUR", DATE, "NL", lines);
        var subscriptionPreview = receivables.previewInvoicePosting(VIEWER, 1, invoiceId);
        var manualPreview = receivables.previewInvoicePosting(VIEWER, 1, manualInvoiceId);
        List<String> subscriptionShape = subscriptionPreview.stream()
                .map(line -> line.role() + ":" + line.debit() + ":" + line.credit()).toList();
        List<String> manualShape = manualPreview.stream()
                .map(line -> line.role() + ":" + line.debit() + ":" + line.credit()).toList();
        assertEquals(manualShape, subscriptionShape);
        assertEquals(new BigDecimal("120.00"), subscriptionPreview.stream()
                .map(line -> line.debit()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("120.00"), subscriptionPreview.stream()
                .map(line -> line.credit()).reduce(BigDecimal.ZERO, BigDecimal::add));

        receivables.postInvoice(ADMIN, 1, invoiceId);
        var posted = receivables.invoice(VIEWER, 1, invoiceId);
        var journal = accounting.journal(VIEWER, 1, posted.journalId());
        assertEquals(ReceivableInvoiceStatus.POSTED, posted.status());
        assertEquals(3, journal.lines().size());
        assertEquals(new BigDecimal("120.00"), journal.lines().stream()
                .map(line -> line.debit()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("120.00"), journal.lines().stream()
                .map(line -> line.credit()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(invoiceId, receivables.createSubscriptionInvoice(ADMIN, 1, reference, sourceKey,
                accountId, "EUR", DATE, "NL", lines));

        long creditId = receivables.createCreditNote(ADMIN, 1, "AR-SUB-CREDIT-" + suffix,
                "AR-SUB-CREDIT-KEY-" + suffix, invoiceId, DATE.plusDays(1),
                List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        var credit = receivables.creditNote(VIEWER, 1, creditId);
        assertEquals(new BigDecimal("100.00"), credit.netAmount());
        assertEquals(new BigDecimal("20.00"), credit.taxAmount());
        assertEquals(new BigDecimal("120.00"), credit.grossAmount());
        receivables.postCreditNote(ADMIN, 1, creditId);
        var creditJournal = accounting.journal(VIEWER, 1,
                receivables.creditNote(VIEWER, 1, creditId).journalId());
        assertEquals(new BigDecimal("120.00"), creditJournal.lines().stream()
                .map(line -> line.debit()).reduce(BigDecimal.ZERO, BigDecimal::add));
        assertEquals(new BigDecimal("120.00"), creditJournal.lines().stream()
                .map(line -> line.credit()).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    /** Subscription source keys are entity-scoped; dated tax and functional-currency guards remain enforced. */
    @Test
    void subscriptionInvoiceUsesEntityScopedSourceKeyAndRejectsInvalidTaxOrCurrency() {
        String sourceKey = "SUBSCRIPTION-SHARED-" + suffix;
        long eurInvoiceId = receivables.createSubscriptionInvoice(ADMIN, 1, "AR-SUB-SHARED-EUR-" + suffix,
                sourceKey, accountId, "EUR", DATE, "DE",
                List.of(new ManualInvoiceLineRequest(null, "EUR subscription", BigDecimal.ONE,
                        new BigDecimal("100.00"), "VAT20-" + suffix)));

        EntityCustomer usdEntity = createUsdEntity();
        String usdCategory = "AR-SUB-USD-VAT-" + suffix;
        pricing.createTaxCategory(ADMIN, usdEntity.entityId(), usdCategory, "USD subscription VAT");
        pricing.createTaxRule(ADMIN, usdEntity.entityId(), usdCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        long usdInvoiceId = receivables.createSubscriptionInvoice(ADMIN, usdEntity.entityId(),
                "AR-SUB-SHARED-USD-" + suffix, sourceKey, usdEntity.customerId(), "USD", DATE, "US",
                List.of(new ManualInvoiceLineRequest(null, "USD subscription", BigDecimal.ONE,
                        new BigDecimal("100.00"), usdCategory)));
        assertTrue(eurInvoiceId != usdInvoiceId);
        assertEquals(usdInvoiceId, receivables.createSubscriptionInvoice(ADMIN, usdEntity.entityId(),
                "AR-SUB-SHARED-USD-" + suffix, sourceKey, usdEntity.customerId(), "USD", DATE, "US",
                List.of(new ManualInvoiceLineRequest(null, "USD subscription", BigDecimal.ONE,
                        new BigDecimal("100.00"), usdCategory))));

        long foreignDraftId = receivables.createSubscriptionInvoice(ADMIN, usdEntity.entityId(),
                "AR-SUB-FOREIGN-" + suffix, "SUBSCRIPTION-FOREIGN-" + suffix,
                usdEntity.customerId(), "EUR", DATE, "US",
                List.of(new ManualInvoiceLineRequest(null, "Foreign subscription", BigDecimal.ONE,
                        new BigDecimal("100.00"), usdCategory)));
        assertThrows(IllegalArgumentException.class,
                () -> receivables.postInvoice(ADMIN, usdEntity.entityId(), foreignDraftId));
        assertEquals(ReceivableInvoiceStatus.DRAFT,
                receivables.invoice(VIEWER, usdEntity.entityId(), foreignDraftId).status());

        assertThrows(IllegalArgumentException.class, () -> receivables.createSubscriptionInvoice(ADMIN, 1,
                "AR-SUB-INCLUSIVE-" + suffix, "SUBSCRIPTION-INCLUSIVE-" + suffix, accountId, "EUR",
                DATE, "DE", List.of(new ManualInvoiceLineRequest(null, "Inclusive subscription",
                        BigDecimal.ONE, new BigDecimal("100.00"), "VAT-IN-" + suffix))));
        String futureReference = "AR-SUB-FUTURE-" + suffix;
        String futureSourceKey = "SUBSCRIPTION-FUTURE-" + suffix;
        List<ManualInvoiceLineRequest> futureLines = List.of(new ManualInvoiceLineRequest(null,
                "Future subscription", BigDecimal.ONE, new BigDecimal("100.00"), "VAT-FUTURE-" + suffix));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSubscriptionInvoice(ADMIN, 1,
                futureReference, futureSourceKey, accountId, "EUR", DATE, "DE", futureLines));
        long futureInvoiceId = receivables.createSubscriptionInvoice(ADMIN, 1, futureReference,
                futureSourceKey, accountId, "EUR", DATE.plusYears(1), "DE", futureLines);
        assertEquals(new BigDecimal("20.0000"), receivables.invoice(VIEWER, 1, futureInvoiceId)
                .lines().getFirst().taxRate());
    }

    /** Validates sales and manual request boundaries before invoice persistence. */
    @Test
    void invoiceInputsRejectMalformedQuantitiesAndSnapshots() {
        long orderId = shipOrder(BigDecimal.ONE);
        var salesLine = new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null);
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE, null));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE, List.of()));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                java.util.Collections.nCopies(41, salesLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, null, List.of(salesLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, null, null))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ZERO, null))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("-1"), null))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, new BigDecimal("1.0000001"), null))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                List.of(salesLine, salesLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createSalesInvoice(ADMIN, 1,
                "AR-INPUT-SALES-" + suffix, "AR-INPUT-SALES-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(99, BigDecimal.ONE, null))));

        var manualLine = new ManualInvoiceLineRequest(null, "Consulting", BigDecimal.ONE,
                BigDecimal.ONE, "VAT20-" + suffix);
        long noCustomerIdentifier = crm.createAccount(ADMIN, 1, "AR-NO-ID-" + suffix,
                "Missing customer identifier " + suffix, AccountType.ORGANIZATION, null, null, null);
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-NO-ID-" + suffix, "AR-INPUT-NO-ID-KEY-" + suffix, noCustomerIdentifier,
                "EUR", DATE, "DE", List.of(manualLine)));
        long mergedAccount = crm.createAccount(ADMIN, 1, "AR-MERGED-SOURCE-" + suffix,
                "Merged source " + suffix, AccountType.ORGANIZATION, null,
                "AR-MERGED-CUSTOMER-" + suffix, null);
        long mergeTarget = crm.createAccount(ADMIN, 1, "AR-MERGED-TARGET-" + suffix,
                "Merge target " + suffix, AccountType.ORGANIZATION, null,
                "AR-MERGED-TARGET-CUSTOMER-" + suffix, null);
        crm.mergeAccounts(ADMIN, 1, mergedAccount, mergeTarget);
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MERGED-" + suffix, "AR-INPUT-MERGED-KEY-" + suffix, mergedAccount,
                "EUR", DATE, "DE", List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "Bad reference", "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE, "DE",
                List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, null, accountId, "EUR", DATE, "DE", List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EURO", DATE,
                "DE", List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DEU", List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", null,
                "DE", List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, Long.MAX_VALUE, "EUR", DATE,
                "DE", List.of(manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", null));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of()));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", java.util.Collections.nCopies(41, manualLine)));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, "Consulting", null, BigDecimal.ONE,
                        "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, "Consulting", BigDecimal.ONE, null,
                        "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, "Consulting", BigDecimal.ONE,
                        new BigDecimal("-1.00"), "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, "Consulting", BigDecimal.ONE,
                        new BigDecimal("1.0000001"), "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, "Consulting", BigDecimal.ONE, BigDecimal.ONE,
                        "VAT-FUTURE-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(Long.MAX_VALUE, "Consulting", BigDecimal.ONE,
                        BigDecimal.ONE, "VAT20-" + suffix))));
        long draftSku = catalog.createProduct(ADMIN, 1, "AR-DRAFT-SKU-" + suffix, "Draft SKU",
                "AR-FAM-" + suffix, "AR-CAT-" + suffix, "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(draftSku, "Draft SKU", BigDecimal.ONE,
                        BigDecimal.ONE, "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, " ", BigDecimal.ONE,
                        BigDecimal.ONE, "VAT20-" + suffix))));
        assertThrows(IllegalArgumentException.class, () -> receivables.createManualInvoice(ADMIN, 1,
                "AR-INPUT-MANUAL-" + suffix, "AR-INPUT-MANUAL-KEY-" + suffix, accountId, "EUR", DATE,
                "DE", List.of(new ManualInvoiceLineRequest(null, "x".repeat(161), BigDecimal.ONE,
                        BigDecimal.ONE, "VAT20-" + suffix))));

        assertEquals(30, receivables.paymentTermsDays(VIEWER, 1));
        assertThrows(IllegalArgumentException.class, () -> receivables.configurePaymentTerms(ADMIN, 1, -1));
        assertThrows(IllegalArgumentException.class, () -> receivables.configurePaymentTerms(ADMIN, 1, 121));
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        receivables.configurePaymentTerms(ADMIN, 1, 0);
        assertEquals(0, receivables.paymentTermsDays(VIEWER, 1));
        receivables.configurePaymentTerms(ADMIN, 1, 120);
        assertEquals(120, receivables.paymentTermsDays(VIEWER, 1));
        String entityCode = "AR-TERMS-DEFAULT-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Receivables default terms " + suffix, "EUR");
        long noSettingsEntity = jdbc.queryForObject(
                "SELECT id FROM legal_entity WHERE code = ?", Long.class, entityCode);
        assertEquals(30, receivables.paymentTermsDays(ADMIN, noSettingsEntity));
    }

    /** Posting failure (missing role mapping) rolls back invoice status. */
    @Test
    void postingFailureRollsBackInvoiceStatus() {
        long orderId = shipOrder(new BigDecimal("1"));
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, "AR-RB-" + suffix,
                "AR-RB-KEY-" + suffix, orderId, DATE,
                List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        accounting.clearAccountMapping(ADMIN, 1, AccountRole.OUTPUT_VAT);
        assertThrows(IllegalArgumentException.class, () -> receivables.postInvoice(ADMIN, 1, invoiceId));
        assertEquals(ReceivableInvoiceStatus.DRAFT, receivables.invoice(VIEWER, 1, invoiceId).status());
        assertEquals(new BigDecimal("0.000000"), sales.order(VIEWER, 1, orderId).lines().getFirst()
                .invoicedQuantity());
    }

    private long postedInvoiceDueOn(String reference, LocalDate dueDate) {
        long orderId = shipOrder(BigDecimal.ONE);
        long invoiceId = receivables.createSalesInvoice(ADMIN, 1, reference, reference + "-KEY",
                orderId, dueDate, List.of(new ReceivableInvoiceLineRequest(1, BigDecimal.ONE, null)));
        receivables.postInvoice(ADMIN, 1, invoiceId);
        return invoiceId;
    }

    private ShippedOrder shippedOrder(BigDecimal quantity) {
        return shippedOrder(quantity, null);
    }

    private ShippedOrder shippedOrder(BigDecimal quantity, BigDecimal negotiatedUnitPrice) {
        String token = suffix + "-SHIP-" + RUN.incrementAndGet();
        long bin = stockBin(token);
        receive(bin, quantity.add(BigDecimal.ONE).toPlainString(), token);
        long orderId = sales.createOrder(ADMIN, 1, "AR-SHIP-ORDER-" + token,
                accountId, priceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, quantity, negotiatedUnitPrice,
                        negotiatedUnitPrice == null ? null : "Cent-allocation test price")));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservation = sales.reserveLine(ADMIN, 1, orderId, 1, "AR-SHIP-RESERVATION-" + token,
                quantity, DATE, null, null);
        long wave = fulfillment.createPickWave(ADMIN, 1, "AR-SHIP-WAVE-" + token, orderId,
                List.of(reservation));
        fulfillment.releasePickWave(ADMIN, 1, wave);
        fulfillment.recordPick(ADMIN, 1, wave, 1, quantity);
        long shipment = fulfillment.createShipment(ADMIN, 1, "AR-SHIPMENT-" + token, wave,
                "Receiving desk", "10 Example Street", "Bonn", "53111", "DE");
        long parcel = fulfillment.createParcel(ADMIN, 1, shipment, "AR-SHIP-PARCEL-" + token,
                "Carton", BigDecimal.ONE, new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("15"));
        fulfillment.addParcelLine(ADMIN, 1, shipment, parcel, 1, quantity);
        var rate = fulfillment.simulateRates(ADMIN, 1, shipment, "AR-SHIP-RATE-" + token).getFirst();
        fulfillment.selectRate(ADMIN, 1, shipment, rate.id());
        fulfillment.markPacked(ADMIN, 1, shipment);
        fulfillment.confirmShipment(ADMIN, 1, shipment);
        return new ShippedOrder(orderId, shipment);
    }

    private record ShippedOrder(long orderId, long shipmentId) {}

    private long shipOrder(BigDecimal quantity) {
        return shipOrder(quantity, priceBookId);
    }

    private long shipOrder(BigDecimal quantity, long orderPriceBookId) {
        String token = suffix + "-" + quantity.toPlainString() + "-" + RUN.incrementAndGet();
        long bin = stockBin(token);
        receive(bin, quantity.add(new BigDecimal("1")).toPlainString(), token);
        long orderId = sales.createOrder(ADMIN, 1, "AR-SO-" + token,
                accountId, orderPriceBookId, DATE, "DE",
                List.of(new SalesOrderLineRequest(skuId, quantity, null, null)));
        sales.submitOrder(ADMIN, 1, orderId);
        long reservation = sales.reserveLine(ADMIN, 1, orderId, 1, "AR-RSV-" + token,
                quantity, DATE, null, null);
        sales.fulfillReservation(ADMIN, 1, reservation, "AR-FUL-" + token);
        return orderId;
    }

    private EntityCustomer createUsdEntity() {
        String entityCode = "AR-FX-ENTITY-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Receivables USD entity " + suffix, "USD");
        long entityId = jdbc.queryForObject("SELECT id FROM legal_entity WHERE code = ?",
                Long.class, entityCode);
        platform.createFiscalPeriod(ADMIN, entityId, "FY30-FX-" + suffix,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long cash = accounting.createAccount(ADMIN, entityId, "1000", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long receivable = accounting.createAccount(ADMIN, entityId, "1100", "Accounts receivable",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long revenue = accounting.createAccount(ADMIN, entityId, "4000", "Revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE, null);
        long outputVat = accounting.createAccount(ADMIN, entityId, "2100", "Output VAT",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, receivable);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, outputVat);
        long customerId = crm.createAccount(ADMIN, entityId, "AR-FX-CUSTOMER-" + suffix,
                "Receivables FX customer " + suffix, AccountType.ORGANIZATION, null,
                "AR-FX-CUSTOMER-ID-" + suffix, null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        return new EntityCustomer(entityId, customerId);
    }

    private record EntityCustomer(long entityId, long customerId) {}

    /** Creates a separate USD entity and only the public data required to post a Subscription adjustment. */
    private EntityCustomer createSubscriptionAdjustmentEntity() {
        String entityCode = "AR-SUB-ISO-" + suffix;
        platform.createLegalEntity(ADMIN, entityCode, "Subscription adjustment entity " + suffix, "USD");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.createFiscalPeriod(ADMIN, entityId, "FY30-SUB-ISO-" + suffix,
                LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        long cash = accounting.createAccount(ADMIN, entityId, "1000", "Cash",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long ar = accounting.createAccount(ADMIN, entityId, "1100", "Accounts receivable",
                org.kitchensink.erp.accounting.api.AccountType.ASSET, null);
        long revenue = accounting.createAccount(ADMIN, entityId, "4000", "Revenue",
                org.kitchensink.erp.accounting.api.AccountType.REVENUE, null);
        long outputVat = accounting.createAccount(ADMIN, entityId, "2100", "Output VAT",
                org.kitchensink.erp.accounting.api.AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, entityId, AccountRole.CASH, cash);
        accounting.mapAccount(ADMIN, entityId, AccountRole.ACCOUNTS_RECEIVABLE, ar);
        accounting.mapAccount(ADMIN, entityId, AccountRole.REVENUE, revenue);
        accounting.mapAccount(ADMIN, entityId, AccountRole.OUTPUT_VAT, outputVat);
        long customerId = crm.createAccount(ADMIN, entityId, "AR-SUB-ISO-CUST-" + suffix,
                "Subscription adjustment customer " + suffix, AccountType.ORGANIZATION, null,
                "AR-SUB-ISO-CUSTOMER-" + suffix, null);
        crm.setCreditStatus(ADMIN, entityId, customerId, CreditStatus.APPROVED);
        String taxCategory = "VAT20-ISO-" + suffix;
        pricing.createTaxCategory(ADMIN, entityId, taxCategory, "Exclusive 20 percent Subscription tax");
        pricing.createTaxRule(ADMIN, entityId, taxCategory, new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        return new EntityCustomer(entityId, customerId);
    }

    /** Checks the mixed adjustment row against its source invoice and Accounting posting evidence. */
    private void assertAdjustmentEvidence(ReceivableSubscriptionInvoiceAdjustment adjustment, long expectedId,
                                          long invoiceId,
                                          ReceivableSubscriptionInvoiceAdjustment.DocumentType documentType,
                                          String reference, LocalDate documentDate, boolean reversed) {
        assertEquals(expectedId, adjustment.id());
        assertEquals(1, adjustment.entityId());
        assertEquals(documentType, adjustment.documentType());
        assertEquals(reference, adjustment.reference());
        assertEquals(invoiceId, adjustment.invoiceId());
        assertEquals(documentDate, adjustment.documentDate());
        assertEquals("EUR", adjustment.currency());
        assertEquals(new BigDecimal("10.00"), adjustment.netAmount());
        assertEquals(new BigDecimal("2.00"), adjustment.taxAmount());
        assertEquals(new BigDecimal("12.00"), adjustment.grossAmount());
        var invoice = receivables.invoice(VIEWER, 1, invoiceId);
        assertEquals(ReceivableInvoiceSourceType.SUBSCRIPTION, invoice.sourceType());
        assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
        assertEquals(invoice.reference(), adjustment.invoiceReference());
        var journal = accounting.journal(VIEWER, 1, adjustment.journalId());
        assertEquals(journal.id(), adjustment.journalId());
        assertEquals(journal.reference(), adjustment.journalReference());
        assertEquals(journal.journalDate(), adjustment.journalDate());
        assertEquals(documentDate, adjustment.journalDate());
        assertEquals(reversed, journal.status() == JournalStatus.REVERSED);
        assertEquals(reversed, adjustment.journalReversed());
        assertTrue(adjustment.journalPostedAt() != null);
        assertEquals(journal.postedAt(), adjustment.journalPostedAt());
    }

    /** Creates and posts a Subscription-sourced invoice through the Receivables public contract. */
    private long postedSubscriptionInvoice(long entityId, long customerId, String currency,
                                           String taxCategory, String reference) {
        long invoiceId = receivables.createSubscriptionInvoice(ADMIN, entityId, reference, reference + "-KEY",
                customerId, currency, DATE, "DE", List.of(new ManualInvoiceLineRequest(null,
                        "Subscription service", BigDecimal.ONE, new BigDecimal("10.00"), taxCategory)));
        receivables.postInvoice(ADMIN, entityId, invoiceId);
        return invoiceId;
    }

    /** Creates and posts one credit note against the supplied invoice. */
    private long createPostedCreditNote(long entityId, long invoiceId, LocalDate documentDate, String reference) {
        long creditId = receivables.createCreditNote(ADMIN, entityId, reference, reference + "-KEY", invoiceId,
                documentDate, List.of(new ReceivableCreditLineRequest(1, BigDecimal.ONE)));
        receivables.postCreditNote(ADMIN, entityId, creditId);
        return creditId;
    }

    /** Creates and posts one debit note against the supplied invoice. */
    private long createPostedDebitNote(long entityId, long invoiceId, LocalDate documentDate, String reference) {
        long debitId = receivables.createDebitNote(ADMIN, entityId, reference, reference + "-KEY", invoiceId,
                documentDate, List.of(new ReceivableDebitLineRequest(1, BigDecimal.ONE)));
        receivables.postDebitNote(ADMIN, entityId, debitId);
        return debitId;
    }

    private long stockBin(String token) {
        long warehouse = inventory.createWarehouse(ADMIN, 1, "AR-WH-" + token,
                "AR warehouse " + token, null);
        return inventory.createBin(ADMIN, 1, warehouse, "MAIN", "Main bin");
    }

    private void receive(long binId, String quantity, String token) {
        long receipt = inventory.createReceipt(ADMIN, 1, "AR-RCV-" + token, binId, DATE,
                "AR test stock", List.of(new StockItemRequest(skuId, new BigDecimal(quantity),
                        "EA", new BigDecimal("20.00"), null, null, List.of(), "AR test stock")));
        inventory.postReceipt(ADMIN, 1, receipt);
    }
}
