// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutRequest;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies complete immutable checkout sources against the Storefront-owned H2 schema and public module APIs. */
@SpringBootTest(classes = StorefrontTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:storefront_source;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.aop.proxy-target-class=false",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/storefront/db/migration"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class StorefrontCheckoutSourceTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final AtomicInteger NEXT_FIXTURE = new AtomicInteger();

    @Autowired private StorefrontService storefront;
    @Autowired private CrmService crm;
    @Autowired private CatalogService catalog;
    @Autowired private PricingService pricing;
    @Autowired private InventoryService inventory;
    @Autowired private PlatformService platform;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PlatformTransactionManager transactionManager;

    private int fixture;
    private LocalDate pricedOn;
    private long accountId;
    private long priceBookId;
    private long skuId;
    private long billToAddressId;
    private long shipToAddressId;
    private String billToLine1;
    private String shipToLine1;
    private String couponCode;
    private String skuCode;
    private String unitCode;
    private String receiptReference;
    private long taxRuleId;

    @BeforeEach
    void setUp() {
        fixture = NEXT_FIXTURE.incrementAndGet();
        pricedOn = LocalDate.now(Clock.systemUTC()).minusDays(fixture);
        for (var line : storefront.cart(ADMIN, 1).lines()) {
            storefront.removeCartLine(ADMIN, 1, line.item().skuId());
        }
        String customerCode = "SF-SRC-CUSTOMER-" + fixture;
        accountId = crm.createAccount(ADMIN, 1, customerCode, "Source customer " + fixture,
                AccountType.ORGANIZATION, null, customerCode + "-ID", null);
        billToLine1 = "1 Billing Street " + fixture;
        shipToLine1 = "2 Shipping Street " + fixture;
        billToAddressId = crm.createAddress(ADMIN, 1, accountId, AddressType.BILLING,
                billToLine1, "", "Berlin", "", "10115", "DE");
        shipToAddressId = crm.createAddress(ADMIN, 1, accountId, AddressType.SHIPPING,
                shipToLine1, "", "Berlin", "", "10117", "DE");

        String familyCode = "SF-SRC-FAMILY-" + fixture;
        String categoryCode = "SF-SRC-CATEGORY-" + fixture;
        unitCode = "SF-SRC-EA-" + fixture;
        skuCode = "SF-SRC-SKU-" + fixture;
        catalog.createFamily(ADMIN, 1, familyCode, "Source family " + fixture);
        catalog.createCategory(ADMIN, 1, categoryCode, "Source category " + fixture, null);
        catalog.createUnit(ADMIN, 1, unitCode, "Source each " + fixture, "COUNT", BigDecimal.ONE);
        skuId = catalog.createProduct(ADMIN, 1, skuCode, "Source product " + fixture,
                familyCode, categoryCode, unitCode, TrackingPolicy.BULK, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"), "", Map.of());
        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.ACTIVE);
        long publicationId = catalog.createPublication(ADMIN, 1, "SF-SRC-B2C-" + fixture,
                "Source publication " + fixture, CatalogChannel.B2C);
        catalog.includeSku(ADMIN, 1, publicationId, skuId);
        catalog.changePublicationStatus(ADMIN, 1, publicationId, PublicationStatus.ACTIVE);

        String taxCategory = "SF-SRC-VAT-" + fixture;
        pricing.createTaxCategory(ADMIN, 1, taxCategory, "Source VAT " + fixture);
        taxRuleId = pricing.createTaxRule(ADMIN, 1, taxCategory, new BigDecimal("20.0000"), false,
                pricedOn.minusDays(1), pricedOn.plusYears(1));
        priceBookId = pricing.createPriceBook(ADMIN, 1, "SF-SRC-BOOK-" + fixture,
                "Source book " + fixture, PricingChannel.B2C, "USD", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, priceBookId, skuId, new BigDecimal("25.00"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, 1, priceBookId, PricingStatus.ACTIVE);
        assertTrue(pricing.bookItems(ADMIN, 1, priceBookId).stream().anyMatch(item -> item.skuId() == skuId));
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "USD",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, taxCategory);
        pricing.setFxRate(ADMIN, 1, "USD", "EUR", pricedOn.minusDays(2), new BigDecimal("0.90000000"));
        long promotionId = pricing.createPromotion(ADMIN, 1, "SF-SRC-PROMO-" + fixture,
                "Source promotion " + fixture, skuId, DiscountKind.PERCENT,
                new BigDecimal("10.00"), 10, true, pricedOn, pricedOn);
        pricing.changePromotionStatus(ADMIN, 1, promotionId, PricingStatus.ACTIVE);
        couponCode = "SF-SRC-COUPON-" + fixture;
        long couponId = pricing.createCoupon(ADMIN, 1, couponCode, "Source coupon " + fixture,
                DiscountKind.FIXED, new BigDecimal("5.00"), pricedOn, pricedOn);
        pricing.changeCouponStatus(ADMIN, 1, couponId, PricingStatus.ACTIVE);

        long warehouseId = inventory.createWarehouse(ADMIN, 1, "SF-SRC-WH-" + fixture,
                "Source warehouse " + fixture, null);
        long binId = inventory.createBin(ADMIN, 1, warehouseId, "MAIN", "Source main bin " + fixture);
        receiptReference = "SF-SRC-RECEIPT-" + fixture;
        long receiptId = inventory.createReceipt(ADMIN, 1, receiptReference, binId, pricedOn,
                "Source availability fixture", List.of(new StockItemRequest(skuId, new BigDecimal("10.000000"),
                        unitCode, new BigDecimal("4.00"), null, null, List.of(), "Source test stock")));
        inventory.postReceipt(ADMIN, 1, receiptId);
        storefront.setCartQuantity(ADMIN, 1, skuId, new BigDecimal("2.000"));
    }

    /** Captures exact quote/address evidence, and later reads never reconstruct it from mutable source modules. */
    @Test
    void persistsCompleteSourceAndExactRetryAfterAddressChange() {
        String requestKey = key("SOURCE");
        StorefrontCheckoutRequest request = request();
        BigDecimal availableBefore = storefront.product(ADMIN, 1, skuId).available();
        int movementCountBefore = inventory.searchMovements(VIEWER, 1, receiptReference, 0, 10).entries().size();
        int auditBefore = platform.audit(ADMIN).size();

        StorefrontCheckoutSource source = storefront.simulateCheckout(ADMIN, 1, requestKey,
                request, StorefrontPaymentOutcome.APPROVED);

        assertEquals(1, source.entityId());
        assertEquals("admin", source.sourceActorId());
        assertEquals(requestKey, source.requestKey());
        assertEquals(1, source.snapshotVersion());
        assertEquals(pricedOn, source.pricedOn());
        assertEquals(accountId, source.accountId());
        assertEquals("SF-SRC-CUSTOMER-" + fixture, source.accountReference());
        assertEquals("Source customer " + fixture, source.accountName());
        assertEquals(priceBookId, source.priceBookId());
        assertEquals(couponCode, source.couponCode());
        assertEquals("USD", source.sourceCurrency());
        assertEquals("EUR", source.currency());
        assertEquals("EUR", source.functionalCurrency());
        assertEquals(new BigDecimal("0.90000000"), source.fxRate());
        assertEquals(pricedOn.minusDays(2), source.fxAsOf());
        assertEquals(billToAddressId, source.billTo().crmAddressId());
        assertEquals(1, source.billTo().crmRevision());
        assertEquals(billToLine1, source.billTo().line1());
        assertEquals("DE", source.billTo().countryCode());
        assertEquals(shipToAddressId, source.shipTo().crmAddressId());
        assertEquals(1, source.shipTo().crmRevision());
        assertEquals(shipToLine1, source.shipTo().line1());
        assertEquals("DE", source.shipTo().countryCode());
        assertEquals(new BigDecimal("40.00"), source.sourceMerchandiseNet());
        assertEquals(new BigDecimal("8.00"), source.sourceMerchandiseTax());
        assertEquals(new BigDecimal("48.00"), source.sourceMerchandiseGross());
        assertEquals(new BigDecimal("50.40"), source.sourceTotal());
        assertEquals(new BigDecimal("36.00"), source.merchandiseNet());
        assertEquals(new BigDecimal("7.20"), source.merchandiseTax());
        assertEquals(new BigDecimal("43.20"), source.merchandiseGross());
        assertEquals(new BigDecimal("45.36"), source.total());
        assertEquals("STANDARD_DELIVERY", source.shipping().optionCode());
        assertEquals("DELIVERY", source.shipping().methodCode());
        assertEquals("Standard delivery estimate", source.shipping().description());
        assertEquals(new BigDecimal("2.00"), source.shipping().sourceNet());
        assertEquals(new BigDecimal("0.40"), source.shipping().sourceTax());
        assertEquals(new BigDecimal("2.40"), source.shipping().sourceGross());
        assertEquals(new BigDecimal("1.80"), source.shipping().netAmount());
        assertEquals(new BigDecimal("0.36"), source.shipping().taxAmount());
        assertEquals(new BigDecimal("2.16"), source.shipping().grossAmount());
        assertEquals("SF-SRC-VAT-" + fixture, source.shipping().taxCategory());
        assertEquals(taxRuleId, source.shipping().taxRuleId());
        assertEquals(new BigDecimal("20.0000"), source.shipping().taxRatePercent());
        assertFalse(source.shipping().taxInclusive());
        assertEquals(1, source.lines().size());

        var line = source.lines().getFirst();
        assertEquals(1, line.lineNumber());
        assertEquals(skuId, line.skuId());
        assertEquals(skuCode, line.sku());
        assertEquals("Source product " + fixture, line.itemName());
        assertEquals(unitCode, line.unitCode());
        assertEquals(new BigDecimal("2.000"), line.quantity());
        assertEquals(new BigDecimal("25.00"), line.sourceBaseUnitPrice());
        assertEquals(new BigDecimal("25.00"), line.sourceEffectiveUnitPrice());
        assertEquals(new BigDecimal("50.00"), line.sourceSubtotal());
        assertEquals(new BigDecimal("5.00"), line.sourcePromotionDiscount());
        assertEquals(new BigDecimal("5.00"), line.sourceCouponDiscount());
        assertEquals(new BigDecimal("10.00"), line.sourceDiscount());
        assertEquals(new BigDecimal("40.00"), line.sourceNetAmount());
        assertEquals(new BigDecimal("8.00"), line.sourceTaxAmount());
        assertEquals(new BigDecimal("48.00"), line.sourceGrossAmount());
        assertEquals(new BigDecimal("22.50"), line.targetBaseUnitPrice());
        assertEquals(new BigDecimal("22.50"), line.targetEffectiveUnitPrice());
        assertEquals(new BigDecimal("45.00"), line.targetSubtotal());
        assertEquals(new BigDecimal("9.00"), line.targetDiscount());
        assertEquals(new BigDecimal("36.00"), line.netAmount());
        assertEquals(new BigDecimal("7.20"), line.taxAmount());
        assertEquals(new BigDecimal("43.20"), line.grossAmount());
        assertEquals("SF-SRC-VAT-" + fixture, line.taxCategory());
        assertEquals(taxRuleId, line.taxRuleId());
        assertEquals(new BigDecimal("20.0000"), line.taxRatePercent());
        assertFalse(line.taxInclusive());
        assertEquals("SF-SRC-PROMO-" + fixture, line.promotionCode());
        assertEquals(couponCode, line.couponCode());

        assertEquals(source, storefront.checkoutSource(ADMIN, 1, source.checkoutId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source "
                + "WHERE entity_id = 1 AND checkout_id = ?", Integer.class, source.checkoutId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source_line "
                + "WHERE entity_id = 1 AND checkout_id = ?", Integer.class, source.checkoutId()));
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());

        crm.updateAddress(ADMIN, 1, accountId, shipToAddressId, AddressType.SHIPPING,
                "99 Changed street " + fixture, "", "Berlin", "", "10117", "DE");
        int auditAfterAddressChange = platform.audit(ADMIN).size();
        assertEquals(source, storefront.simulateCheckout(ADMIN, 1, requestKey, request,
                StorefrontPaymentOutcome.APPROVED));
        assertEquals(shipToLine1, storefront.checkoutSource(ADMIN, 1, source.checkoutId()).shipTo().line1());
        assertEquals(auditAfterAddressChange, platform.audit(ADMIN).size());
        assertEquals(availableBefore, storefront.product(ADMIN, 1, skuId).available());
        assertEquals(movementCountBefore,
                inventory.searchMovements(VIEWER, 1, receiptReference, 0, 10).entries().size());

        catalog.changeLifecycle(ADMIN, 1, skuId, CatalogLifecycle.INACTIVE);
        int auditAfterCatalogChange = platform.audit(ADMIN).size();
        assertEquals(source, storefront.simulateCheckout(ADMIN, 1, requestKey, request,
                StorefrontPaymentOutcome.APPROVED));
        assertEquals(auditAfterCatalogChange, platform.audit(ADMIN).size());

        StorefrontCheckoutRequest changedRevision = withShipToRevision(request, 2);
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1, requestKey,
                changedRevision, StorefrontPaymentOutcome.APPROVED));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source "
                + "WHERE entity_id = 1 AND checkout_id = ?", Integer.class, source.checkoutId()));
        assertEquals(auditAfterCatalogChange, platform.audit(ADMIN).size());
    }

    /** Legacy rows stay ineligible, while source lookup is limited to the captured persona and entity. */
    @Test
    void rejectsLegacyAndCrossPersonaOrEntitySourceReads() {
        var legacy = storefront.simulateCheckout(ADMIN, 1, key("LEGACY"), accountId, priceBookId,
                couponCode, "EUR", "DE", pricedOn, StorefrontPaymentOutcome.APPROVED);
        assertThrows(IllegalArgumentException.class,
                () -> storefront.checkoutSource(ADMIN, 1, legacy.id()));

        StorefrontCheckoutSource source = createSource(key("OWNER"), request(), StorefrontPaymentOutcome.APPROVED);
        assertThrows(IllegalArgumentException.class,
                () -> storefront.checkoutSource(VIEWER, 1, source.checkoutId()));
        String secondPersonaId = "source-admin-" + fixture;
        platform.createLocalPersona(ADMIN, secondPersonaId, "Second source administrator", Actor.Role.ADMIN);
        Actor secondAdmin = platform.localActor(secondPersonaId);
        assertThrows(IllegalArgumentException.class,
                () -> storefront.checkoutSource(secondAdmin, 1, source.checkoutId()));

        String otherEntityCode = "SF-SRC-OTHER-" + fixture;
        platform.createLegalEntity(ADMIN, otherEntityCode, "Other source entity " + fixture, "EUR");
        long otherEntityId = platform.searchLegalEntities(ADMIN, otherEntityCode, 0, 10)
                .entries().getFirst().id();
        assertThrows(IllegalArgumentException.class,
                () -> storefront.checkoutSource(ADMIN, otherEntityId, source.checkoutId()));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.checkoutSource(ADMIN, 1, Long.MAX_VALUE));
    }

    /** Same-currency sources retain Pricing's one-to-one rate without inventing an FX observation date. */
    @Test
    void sameCurrencySourceDoesNotInventFxEvidence() {
        String taxCategory = "SF-SRC-VAT-" + fixture;
        long euroBookId = pricing.createPriceBook(ADMIN, 1, "SF-SRC-EUR-BOOK-" + fixture,
                "Same-currency source book " + fixture, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, euroBookId, skuId, new BigDecimal("25.00"), taxCategory);
        pricing.changePriceBookStatus(ADMIN, 1, euroBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "EUR",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, taxCategory);
        StorefrontCheckoutRequest request = new StorefrontCheckoutRequest(accountId, euroBookId, couponCode,
                "EUR", pricedOn, billToAddressId, 1, shipToAddressId, 1, "STANDARD_DELIVERY");

        StorefrontCheckoutSource source = createSource(key("SAME-CURRENCY"), request,
                StorefrontPaymentOutcome.APPROVED);

        assertEquals("EUR", source.sourceCurrency());
        assertEquals("EUR", source.currency());
        assertEquals("EUR", source.functionalCurrency());
        assertEquals(new BigDecimal("1.00000000"), source.fxRate());
        assertNull(source.fxAsOf());
        assertEquals(source, storefront.checkoutSource(ADMIN, 1, source.checkoutId()));
    }

    /** Invalid evidence creates no checkout/audit, while declines stay non-posting and recover with a new key. */
    @Test
    void rejectsInvalidSourcesAndKeepsDeclinedAttemptsNonPosting() {
        StorefrontCheckoutRequest valid = request();
        StorefrontCheckoutRequest wrongCurrency = withTargetCurrency(valid, "USD");
        StorefrontCheckoutRequest staleAddress = withBillToRevision(valid, 99);
        long otherAccountId = crm.createAccount(ADMIN, 1, "SF-SRC-OTHER-CUSTOMER-" + fixture,
                "Unrelated source customer " + fixture, AccountType.ORGANIZATION,
                null, "SF-SRC-OTHER-CUSTOMER-ID-" + fixture, null);
        StorefrontCheckoutRequest crossAccountAddress = withAccount(valid, otherAccountId);
        StorefrontCheckoutRequest unsupportedShipping = withShippingOption(valid, "EXPRESS");
        long noFxBookId = pricing.createPriceBook(ADMIN, 1, "SF-SRC-GBP-BOOK-" + fixture,
                "Missing FX source book " + fixture, PricingChannel.B2C, "GBP", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, 1, noFxBookId, skuId, new BigDecimal("25.00"), "SF-SRC-VAT-" + fixture);
        pricing.changePriceBookStatus(ADMIN, 1, noFxBookId, PricingStatus.ACTIVE);
        pricing.setShippingRule(ADMIN, 1, PricingChannel.B2C, "DE", "GBP",
                new BigDecimal("2.00"), BigDecimal.ZERO, null, "SF-SRC-VAT-" + fixture);
        StorefrontCheckoutRequest missingFx = new StorefrontCheckoutRequest(accountId, noFxBookId, couponCode,
                "EUR", pricedOn, billToAddressId, 1, shipToAddressId, 1, "STANDARD_DELIVERY");
        int checkoutsBefore = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1",
                Integer.class);
        int sourcesBefore = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source WHERE entity_id = 1",
                Integer.class);
        int linesBefore = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source_line "
                + "WHERE entity_id = 1", Integer.class);
        int auditBefore = platform.audit(ADMIN).size();
        BigDecimal availableBefore = storefront.product(ADMIN, 1, skuId).available();

        assertThrows(SecurityException.class, () -> storefront.simulateCheckout(VIEWER, 1,
                key("VIEWER"), valid, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("CURRENCY"), wrongCurrency, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("ADDRESS"), staleAddress, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("ACCOUNT"), crossAccountAddress, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("SHIPPING"), unsupportedShipping, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("MISSING-FX"), missingFx, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("NULL-REQUEST"), null, StorefrontPaymentOutcome.APPROVED));
        assertThrows(IllegalArgumentException.class, () -> storefront.simulateCheckout(ADMIN, 1,
                key("NULL-OUTCOME"), valid, null));
        assertEquals(checkoutsBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1", Integer.class));
        assertEquals(sourcesBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storefront_checkout_source WHERE entity_id = 1", Integer.class));
        assertEquals(linesBefore, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storefront_checkout_source_line WHERE entity_id = 1", Integer.class));
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        String declinedKey = key("DECLINED");
        StorefrontCheckoutSource declined = createSource(declinedKey, valid, StorefrontPaymentOutcome.DECLINED);
        assertEquals(StorefrontCheckoutStatus.DECLINED, declined.status());
        assertEquals(declined, storefront.checkoutSource(ADMIN, 1, declined.checkoutId()));
        assertThrows(IllegalArgumentException.class,
                () -> storefront.simulateCheckout(ADMIN, 1, declinedKey, valid, StorefrontPaymentOutcome.APPROVED));
        StorefrontCheckoutSource recovered = createSource(key("RECOVERED"), valid,
                StorefrontPaymentOutcome.APPROVED);
        assertEquals(StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW, recovered.status());
        assertNotEquals(declined.checkoutId(), recovered.checkoutId());
        assertEquals(availableBefore, storefront.product(ADMIN, 1, skuId).available());
        assertEquals(auditBefore + 2, platform.audit(ADMIN).size());
        assertEquals(checkoutsBefore + 2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM storefront_checkout WHERE entity_id = 1", Integer.class));
    }

    /** Caller rollback and simultaneous exact retries preserve one complete source and one audit event. */
    @Test
    void sourceCreationRollsBackAndConcurrentExactRetryCreatesOneSource() throws Exception {
        String requestKey = key("CONCURRENT");
        StorefrontCheckoutRequest request = request();
        int auditBefore = platform.audit(ADMIN).size();
        BigDecimal availableBefore = storefront.product(ADMIN, 1, skuId).available();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            storefront.simulateCheckout(ADMIN, 1, requestKey, request, StorefrontPaymentOutcome.APPROVED);
            throw new IllegalStateException("Abort the enclosing checkout-source transaction.");
        }));
        assertEquals(0, checkoutCount(requestKey));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source "
                + "WHERE entity_id = 1 AND checkout_id IN (SELECT id FROM storefront_checkout "
                + "WHERE entity_id = 1 AND actor_id = 'admin' AND request_key = ?)", Integer.class, requestKey));
        assertEquals(auditBefore, platform.audit(ADMIN).size());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        StorefrontCheckoutSource first;
        StorefrontCheckoutSource second;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> sourceAfterRelease(ready, start, requestKey, request));
            var secondResult = executor.submit(() -> sourceAfterRelease(ready, start, requestKey, request));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            first = firstResult.get(10, TimeUnit.SECONDS);
            second = secondResult.get(10, TimeUnit.SECONDS);
        }
        assertEquals(first, second);
        assertEquals(1, checkoutCount(requestKey));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source "
                + "WHERE entity_id = 1 AND checkout_id = ?", Integer.class, first.checkoutId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_source_line "
                + "WHERE entity_id = 1 AND checkout_id = ?", Integer.class, first.checkoutId()));
        assertEquals(auditBefore + 1, platform.audit(ADMIN).size());
        assertEquals(availableBefore, storefront.product(ADMIN, 1, skuId).available());
    }

    private StorefrontCheckoutRequest request() {
        return new StorefrontCheckoutRequest(accountId, priceBookId, couponCode, "EUR", pricedOn,
                billToAddressId, 1, shipToAddressId, 1, "STANDARD_DELIVERY");
    }

    private StorefrontCheckoutRequest withShipToRevision(StorefrontCheckoutRequest request, int revision) {
        return new StorefrontCheckoutRequest(request.accountId(), request.priceBookId(), request.couponCode(),
                request.targetCurrency(), request.asOf(), request.billToAddressId(), request.billToRevision(),
                request.shipToAddressId(), revision, request.shippingOptionCode());
    }

    private StorefrontCheckoutRequest withBillToRevision(StorefrontCheckoutRequest request, int revision) {
        return new StorefrontCheckoutRequest(request.accountId(), request.priceBookId(), request.couponCode(),
                request.targetCurrency(), request.asOf(), request.billToAddressId(), revision,
                request.shipToAddressId(), request.shipToRevision(), request.shippingOptionCode());
    }

    private StorefrontCheckoutRequest withTargetCurrency(StorefrontCheckoutRequest request, String currency) {
        return new StorefrontCheckoutRequest(request.accountId(), request.priceBookId(), request.couponCode(),
                currency, request.asOf(), request.billToAddressId(), request.billToRevision(),
                request.shipToAddressId(), request.shipToRevision(), request.shippingOptionCode());
    }

    private StorefrontCheckoutRequest withAccount(StorefrontCheckoutRequest request, long otherAccountId) {
        return new StorefrontCheckoutRequest(otherAccountId, request.priceBookId(), request.couponCode(),
                request.targetCurrency(), request.asOf(), request.billToAddressId(), request.billToRevision(),
                request.shipToAddressId(), request.shipToRevision(), request.shippingOptionCode());
    }

    private StorefrontCheckoutRequest withShippingOption(StorefrontCheckoutRequest request, String optionCode) {
        return new StorefrontCheckoutRequest(request.accountId(), request.priceBookId(), request.couponCode(),
                request.targetCurrency(), request.asOf(), request.billToAddressId(), request.billToRevision(),
                request.shipToAddressId(), request.shipToRevision(), optionCode);
    }

    private StorefrontCheckoutSource createSource(String requestKey, StorefrontCheckoutRequest request,
                                                  StorefrontPaymentOutcome outcome) {
        return storefront.simulateCheckout(ADMIN, 1, requestKey, request, outcome);
    }

    private StorefrontCheckoutSource sourceAfterRelease(CountDownLatch ready, CountDownLatch start,
                                                        String requestKey, StorefrontCheckoutRequest request)
            throws InterruptedException {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent source retry was not released.");
        }
        return createSource(requestKey, request, StorefrontPaymentOutcome.APPROVED);
    }

    private int checkoutCount(String requestKey) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout "
                + "WHERE entity_id = 1 AND actor_id = 'admin' AND request_key = ?", Integer.class, requestKey);
    }

    private String key(String prefix) {
        return "SF-SRC-" + prefix + "-" + fixture;
    }
}