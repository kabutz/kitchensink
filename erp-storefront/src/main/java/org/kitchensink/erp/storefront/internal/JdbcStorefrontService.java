// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.AddressType;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAddress;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteResult;
import org.kitchensink.erp.pricing.api.PricingShippingRule;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.storefront.api.StorefrontAddressSnapshot;
import org.kitchensink.erp.storefront.api.StorefrontCart;
import org.kitchensink.erp.storefront.api.StorefrontCartLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckout;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutPage;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutRequest;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSource;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutSourceLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontItem;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontProductPage;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.kitchensink.erp.storefront.api.StorefrontShippingSnapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Currency;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** JDBC persistence and transaction boundaries for Storefront-owned state. */
public class JdbcStorefrontService implements StorefrontService {
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("999.999");
    private static final int COMPLETE_SOURCE_VERSION = 1;
    private static final String STANDARD_DELIVERY_OPTION = "STANDARD_DELIVERY";
    private static final String STANDARD_DELIVERY_METHOD = "DELIVERY";
    private static final String STANDARD_DELIVERY_DESCRIPTION = "Standard delivery estimate";
    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final org.kitchensink.erp.pricing.api.PricingService pricing;
    private final InventoryService inventory;
    private final Clock clock;

    /**
     * Creates the JDBC service.
     * @param jdbc transaction-aware database access
     * @param platform entity validation and append-only audit
     * @param crm customer ownership validation
     * @param catalog current item data and B2C publication checks
     * @param pricing authoritative quote simulation
     * @param inventory informational stock snapshots
     * @param clock deterministic checkout date source
     */
    public JdbcStorefrontService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                 CatalogService catalog,
                                 org.kitchensink.erp.pricing.api.PricingService pricing,
                                 InventoryService inventory, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.inventory = inventory;
        this.clock = clock;
    }

    @Override
    public StorefrontProductPage searchProducts(Actor actor, long entityId, String text, int page, int size) {
        return searchProducts(actor, entityId, text, "", "", page, size);
    }

    @Override
    public StorefrontProductPage searchProducts(Actor actor, long entityId, String text,
                                                 String familyCode, String categoryCode, int page, int size) {
        authorizeRead(actor, entityId);
        page(page, size);
        var matches = catalog.searchChannelSkus(actor, entityId, CatalogChannel.B2C, text,
                familyCode, categoryCode, page, size);
        List<StorefrontItem> items = matches.entries().stream()
                .map(sku -> storefrontItem(actor, entityId, sku, available(actor, entityId, sku.sku())))
                .toList();
        return new StorefrontProductPage(items, matches.hasNext());
    }

    @Override
    public StorefrontItem product(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE || !publishedToB2c(actor, entityId, sku)) {
            throw new IllegalArgumentException("The product is not available in the online catalog.");
        }
        return storefrontItem(actor, entityId, sku, available(actor, entityId, sku.sku()));
    }

    @Override
    public StorefrontCart cart(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        List<StorefrontCartLine> lines = jdbc.query("SELECT sku_id, quantity FROM storefront_cart_line "
                        + "WHERE entity_id = ? AND actor_id = ? ORDER BY sku_id",
                (rs, row) -> {
                    long skuId = rs.getLong("sku_id");
                    CatalogSku sku = catalog.sku(actor, entityId, skuId);
                    return new StorefrontCartLine(
                            storefrontItem(actor, entityId, sku, available(actor, entityId, sku.sku())),
                            rs.getBigDecimal("quantity"));
                }, entityId, actor.id());
        return new StorefrontCart(lines);
    }

    @Override
    @Transactional
    public void setCartQuantity(Actor actor, long entityId, long skuId, BigDecimal quantity) {
        authorizeWrite(actor, entityId);
        BigDecimal normalized = quantity(quantity);
        StorefrontItem item = product(actor, entityId, skuId);
        lockCart(entityId, actor.id());
        jdbc.update("MERGE INTO storefront_cart_line (entity_id, actor_id, sku_id, quantity, changed_at) "
                        + "KEY (entity_id, actor_id, sku_id) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, actor.id(), skuId, normalized);
        platform.recordAuditEvent(actor, "Storefront cart quantity set for " + item.sku());
    }

    @Override
    @Transactional
    public void removeCartLine(Actor actor, long entityId, long skuId) {
        authorizeWrite(actor, entityId);
        lockCart(entityId, actor.id());
        int removed = jdbc.update("DELETE FROM storefront_cart_line "
                        + "WHERE entity_id = ? AND actor_id = ? AND sku_id = ?",
                entityId, actor.id(), skuId);
        if (removed > 0) {
            platform.recordAuditEvent(actor, "Storefront cart line removed for SKU " + skuId);
        }
    }

    @Override
    public List<StorefrontItem> wishlist(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        List<Long> ids = jdbc.query("SELECT sku_id FROM storefront_wishlist_item "
                        + "WHERE entity_id = ? AND actor_id = ? ORDER BY sku_id",
                (rs, row) -> rs.getLong(1), entityId, actor.id());
        List<StorefrontItem> result = new ArrayList<>();
        for (long id : ids) {
            CatalogSku sku = catalog.sku(actor, entityId, id);
            result.add(storefrontItem(actor, entityId, sku, available(actor, entityId, sku.sku())));
        }
        return List.copyOf(result);
    }

    @Override
    @Transactional
    public void addToWishlist(Actor actor, long entityId, long skuId) {
        authorizeWrite(actor, entityId);
        StorefrontItem item = product(actor, entityId, skuId);
        int exists = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_wishlist_item "
                + "WHERE entity_id = ? AND actor_id = ? AND sku_id = ?", Integer.class,
                entityId, actor.id(), skuId);
        if (exists == 0) {
            jdbc.update("INSERT INTO storefront_wishlist_item (entity_id, actor_id, sku_id) VALUES (?, ?, ?)",
                    entityId, actor.id(), skuId);
            platform.recordAuditEvent(actor, "Storefront wish-list item added for " + item.sku());
        }
    }

    @Override
    @Transactional
    public void removeFromWishlist(Actor actor, long entityId, long skuId) {
        authorizeWrite(actor, entityId);
        int removed = jdbc.update("DELETE FROM storefront_wishlist_item "
                        + "WHERE entity_id = ? AND actor_id = ? AND sku_id = ?",
                entityId, actor.id(), skuId);
        if (removed > 0) {
            platform.recordAuditEvent(actor, "Storefront wish-list item removed for SKU " + skuId);
        }
    }

    @Override
    public PricingQuoteResult previewCart(Actor actor, long entityId, Long accountId, long priceBookId,
                                          String couponCode, String targetCurrency, String countryCode,
                                          LocalDate asOf) {
        authorizeRead(actor, entityId);
        return quote(actor, entityId, accountId, priceBookId, couponCode, targetCurrency, countryCode, asOf,
                cartRequestLines(actor, entityId));
    }

    @Override
    @Transactional
    public StorefrontCheckout simulateCheckout(Actor actor, long entityId, String requestKey, Long accountId,
                                               long priceBookId, String couponCode, String targetCurrency,
                                               String countryCode, LocalDate asOf,
                                               StorefrontPaymentOutcome outcome) {
        authorizeWrite(actor, entityId);
        String key = required(requestKey, 80, "checkout request key");
        if (outcome == null) {
            throw new IllegalArgumentException("A simulated payment outcome is required.");
        }
        lockCart(entityId, actor.id());
        List<CartRequestLine> lines = cartRequestLines(actor, entityId);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Add at least one product before checkout.");
        }
        String hash = requestHash(accountId, priceBookId, couponCode, targetCurrency, countryCode, asOf,
                outcome, lines);
        Long existingId = jdbc.query("SELECT id, request_hash FROM storefront_checkout "
                        + "WHERE entity_id = ? AND actor_id = ? AND request_key = ?",
                rs -> rs.next() ? (hash.equals(rs.getString("request_hash"))
                        ? rs.getLong("id")
                        : throwChangedRetry()) : null,
                entityId, actor.id(), key);
        if (existingId != null) {
            return checkout(actor, entityId, existingId);
        }

        PricingQuoteResult quote = quote(actor, entityId, accountId, priceBookId, couponCode,
                targetCurrency, countryCode, asOf, lines);
        for (CartRequestLine line : lines) {
            BigDecimal available = available(actor, entityId, line.sku());
            if (line.quantity().compareTo(available) > 0) {
                throw new IllegalArgumentException("Current available stock is below the cart quantity for "
                        + line.sku() + ". No order or reservation was created.");
            }
        }

        StorefrontCheckoutStatus status = outcome == StorefrontPaymentOutcome.DECLINED
                ? StorefrontCheckoutStatus.DECLINED
                : StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW;
        String message = status == StorefrontCheckoutStatus.DECLINED
                ? "Simulated decline. No Sales order, payment or stock reservation was created."
                : "Simulation approved. Workflow must create the paid order and reserve stock; no payment was posted.";
        long id = insertCheckout(actor, entityId, key, hash, accountId, priceBookId, status, message,
                quote, couponCode, countryCode, asOf);
        insertCheckoutLines(entityId, id, quote);
        platform.recordAuditEvent(actor, "Storefront checkout simulation " + status + " for request " + key);
        return checkout(actor, entityId, id);
    }

    @Override
    @Transactional
    public StorefrontCheckoutSource simulateCheckout(Actor actor, long entityId, String requestKey,
                                                      StorefrontCheckoutRequest request,
                                                      StorefrontPaymentOutcome outcome) {
        authorizeWrite(actor, entityId);
        String key = required(requestKey, 80, "checkout request key");
        if (request == null) {
            throw new IllegalArgumentException("A complete checkout-source request is required.");
        }
        if (outcome == null) {
            throw new IllegalArgumentException("A simulated payment outcome is required.");
        }
        if (request.accountId() < 1) {
            throw new IllegalArgumentException("A same-entity CRM customer is required for a financial source.");
        }
        LocalDate asOf = requiredDate(request.asOf());
        String targetCurrency = currency(request.targetCurrency());
        String couponCode = optional(request.couponCode(), 40, "coupon code");
        String shippingOptionCode = shippingOption(request.shippingOptionCode());

        lockCart(entityId, actor.id());
        List<CartQuantityLine> cartLines = cartQuantities(entityId, actor.id());
        if (cartLines.isEmpty()) {
            throw new IllegalArgumentException("Add at least one product before checkout.");
        }
        String hash = sourceRequestHash(request.accountId(), request.priceBookId(), couponCode, targetCurrency,
                asOf, request.billToAddressId(), request.billToRevision(), request.shipToAddressId(),
                request.shipToRevision(), shippingOptionCode, outcome, cartLines);
        Long existingId = jdbc.query("SELECT id, request_hash FROM storefront_checkout "
                        + "WHERE entity_id = ? AND actor_id = ? AND request_key = ?",
                rs -> rs.next() ? (hash.equals(rs.getString("request_hash"))
                        ? rs.getLong("id")
                        : throwChangedRetry()) : null,
                entityId, actor.id(), key);
        if (existingId != null) {
            return checkoutSource(actor, entityId, existingId);
        }

        String functionalCurrency = currency(platform.legalEntity(actor, entityId).currency());
        if (!functionalCurrency.equals(targetCurrency)) {
            throw new IllegalArgumentException("Checkout target currency must equal the entity functional currency.");
        }
        List<CartRequestLine> lines = cartRequestLines(actor, entityId);
        CrmAccount account = crm.account(actor, entityId, request.accountId());
        if (account.customerIdentifier() == null || account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("A current CRM customer account is required.");
        }
        CrmAddress billTo = currentAddress(actor, entityId, account.id(), request.billToAddressId(),
                request.billToRevision(), AddressType.BILLING);
        CrmAddress shipTo = currentAddress(actor, entityId, account.id(), request.shipToAddressId(),
                request.shipToRevision(), AddressType.SHIPPING);
        String destinationCountry = country(shipTo.countryCode());
        PricingQuoteResult quote = quote(actor, entityId, account.id(), request.priceBookId(), couponCode,
                targetCurrency, destinationCountry, asOf, lines);
        if (!quote.targetCurrency().equals(functionalCurrency) || !quote.asOf().equals(asOf)) {
            throw new IllegalArgumentException("Pricing returned a quote outside the captured currency/date boundary.");
        }
        for (CartRequestLine line : lines) {
            BigDecimal available = available(actor, entityId, line.sku());
            if (line.quantity().compareTo(available) > 0) {
                throw new IllegalArgumentException("Current available stock is below the cart quantity for "
                        + line.sku() + ". No order or reservation was created.");
            }
        }

        LocalDate fxAsOf = fxAsOf(actor, entityId, quote);
        List<PricingTaxRule> lineTaxRules = quote.lines().stream()
                .map(line -> sourceTaxRule(actor, entityId, line.taxCategory(), asOf, line.taxInclusive()))
                .toList();
        PricingShippingRule shippingRule = shippingRule(actor, entityId, quote, destinationCountry);
        PricingTaxRule shippingTaxRule = sourceTaxRule(actor, entityId, shippingRule.taxCategoryCode(), asOf, null);
        StorefrontShippingSnapshot shipping = new StorefrontShippingSnapshot(shippingOptionCode,
                STANDARD_DELIVERY_METHOD, STANDARD_DELIVERY_DESCRIPTION,
                quote.shippingNet(), quote.shippingTax(), quote.shippingGross(),
                quote.targetShippingNet(), quote.targetShippingTax(), quote.targetShippingGross(),
                shippingTaxRule.categoryCode(), shippingTaxRule.id(), shippingTaxRule.ratePercent(),
                shippingTaxRule.inclusive());

        StorefrontCheckoutStatus status = outcome == StorefrontPaymentOutcome.DECLINED
                ? StorefrontCheckoutStatus.DECLINED
                : StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW;
        String message = status == StorefrontCheckoutStatus.DECLINED
                ? "Simulated decline. No Sales order, payment or stock reservation was created."
                : "Simulation approved. Workflow must create the paid order and reserve stock; no payment was posted.";
        long id = insertCheckout(actor, entityId, key, hash, account.id(), request.priceBookId(), status, message,
                quote, couponCode, destinationCountry, asOf);
        insertCheckoutLines(entityId, id, quote);
        insertCheckoutSource(entityId, id, account, billTo, shipTo, functionalCurrency, fxAsOf, quote, shipping);
        insertCheckoutSourceLines(entityId, id, lines, quote, lineTaxRules);
        platform.recordAuditEvent(actor, "Storefront checkout simulation " + status + " for request " + key);
        return checkoutSource(actor, entityId, id);
    }

    @Override
    public StorefrontCheckoutSource checkoutSource(Actor actor, long entityId, long checkoutId) {
        authorizeRead(actor, entityId);
        return checkoutSourceRow(actor, entityId, checkoutId);
    }

    @Override
    public StorefrontCheckoutPage searchCheckouts(Actor actor, long entityId, int page, int size) {
        authorizeRead(actor, entityId);
        page(page, size);
        List<Long> ids = jdbc.query("SELECT id FROM storefront_checkout WHERE entity_id = ? AND actor_id = ? "
                        + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, actor.id(), size + 1, (long) page * size);
        boolean hasNext = ids.size() > size;
        List<StorefrontCheckout> entries = ids.stream().limit(size)
                .map(id -> checkout(actor, entityId, id)).toList();
        return new StorefrontCheckoutPage(entries, hasNext);
    }

    @Override
    @Transactional
    public void rebuildCartFromCheckout(Actor actor, long entityId, long checkoutId) {
        authorizeWrite(actor, entityId);
        StorefrontCheckout source = checkout(actor, entityId, checkoutId);
        if (source.status() != StorefrontCheckoutStatus.APPROVED_PENDING_WORKFLOW || source.accountId() == null) {
            throw new IllegalArgumentException("Only a prior approved B2B checkout can rebuild a basket.");
        }
        lockCart(entityId, actor.id());
        for (StorefrontCheckoutLine line : source.lines()) {
            StorefrontItem item = product(actor, entityId, line.skuId());
            jdbc.update("MERGE INTO storefront_cart_line (entity_id, actor_id, sku_id, quantity, changed_at) "
                            + "KEY (entity_id, actor_id, sku_id) VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP)",
                    entityId, actor.id(), line.skuId(), line.quantity());
            if (item.skuId() != line.skuId()) {
                throw new IllegalStateException("Catalog returned a mismatched SKU.");
            }
        }
        platform.recordAuditEvent(actor, "Storefront basket rebuilt from checkout " + checkoutId);
    }

    private PricingQuoteResult quote(Actor actor, long entityId, Long accountId, long priceBookId,
                                     String couponCode, String targetCurrency, String countryCode,
                                     LocalDate asOf, List<CartRequestLine> lines) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Add at least one product before requesting a quote.");
        }
        LocalDate date = requiredDate(asOf);
        String currency = currency(targetCurrency);
        String country = country(countryCode);
        if (accountId != null) {
            CrmAccount account = crm.account(actor, entityId, accountId);
            if (account.customerIdentifier() == null || account.mergedIntoAccountId() != null) {
                throw new IllegalArgumentException("A current CRM customer account is required.");
            }
        }
        PricingPriceBook book = pricing.priceBook(actor, entityId, priceBookId);
        if (book.channel() != PricingChannel.B2C || book.status() != PricingStatus.ACTIVE) {
            throw new IllegalArgumentException("An active B2C price book is required.");
        }
        if (book.customerAccountId() != null && !Objects.equals(book.customerAccountId(), accountId)) {
            throw new IllegalArgumentException("The price book belongs to another customer.");
        }
        List<PricingQuoteLineRequest> requested = lines.stream()
                .map(line -> new PricingQuoteLineRequest(line.skuId(), line.quantity())).toList();
        return pricing.simulate(actor, entityId, new PricingQuoteRequest(priceBookId, accountId, requested,
                optional(couponCode, 40, "coupon code"), currency, country, date));
    }

    private CrmAddress currentAddress(Actor actor, long entityId, long accountId, long addressId,
                                      int revision, AddressType expectedType) {
        if (addressId < 1 || revision < 1) {
            throw new IllegalArgumentException("A positive current CRM address ID and revision are required.");
        }
        return crm.addresses(actor, entityId, accountId).stream()
                .filter(address -> address.id() == addressId && address.entityId() == entityId
                        && address.accountId() == accountId && address.revision() == revision
                        && address.type() == expectedType)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The selected CRM address is not the requested "
                        + "current same-entity address revision."));
    }

    private PricingTaxRule sourceTaxRule(Actor actor, long entityId, String categoryCode,
                                         LocalDate asOf, Boolean expectedInclusive) {
        PricingTaxRule taxRule = pricing.taxRule(actor, entityId, categoryCode, asOf);
        if (taxRule == null || !taxRule.categoryCode().equals(categoryCode)
                || expectedInclusive != null && taxRule.inclusive() != expectedInclusive) {
            throw new IllegalArgumentException("Pricing tax evidence is unavailable or inconsistent for "
                    + categoryCode + " on " + asOf + ".");
        }
        return taxRule;
    }

    private PricingShippingRule shippingRule(Actor actor, long entityId, PricingQuoteResult quote,
                                              String countryCode) {
        return pricing.shippingRules(actor, entityId).stream()
                .filter(rule -> rule.channel() == PricingChannel.B2C
                        && rule.countryCode().equals(countryCode)
                        && rule.currency().equals(quote.sourceCurrency()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The Pricing shipping estimate used by the quote "
                        + "is no longer available."));
    }

    private LocalDate fxAsOf(Actor actor, long entityId, PricingQuoteResult quote) {
        if (quote.sourceCurrency().equals(quote.targetCurrency())) {
            if (quote.fxRate().compareTo(BigDecimal.ONE) != 0) {
                throw new IllegalArgumentException("Same-currency Pricing quotes must use an FX rate of one.");
            }
            return null;
        }
        for (int page = 0; page <= 1000; page++) {
            var rates = pricing.searchFxRates(actor, entityId, quote.sourceCurrency(), quote.targetCurrency(),
                    page, 100);
            for (var rate : rates.entries()) {
                if (!rate.asOf().isAfter(quote.asOf())) {
                    if (rate.rate().compareTo(quote.fxRate()) != 0) {
                        throw new IllegalArgumentException("Pricing FX observation does not match the quote rate.");
                    }
                    return rate.asOf();
                }
            }
            if (!rates.hasNext()) {
                break;
            }
        }
        throw new IllegalArgumentException("The effective Pricing FX observation for the quote was not found.");
    }

    private List<CartRequestLine> cartRequestLines(Actor actor, long entityId) {
        return jdbc.query("SELECT sku_id, quantity FROM storefront_cart_line "
                        + "WHERE entity_id = ? AND actor_id = ? ORDER BY sku_id",
                (rs, row) -> {
                    long skuId = rs.getLong("sku_id");
                    CatalogSku sku = catalog.sku(actor, entityId, skuId);
                    if (sku.lifecycle() != CatalogLifecycle.ACTIVE || !publishedToB2c(actor, entityId, sku)) {
                        throw new IllegalArgumentException("Cart contains a product no longer available online: "
                                + sku.sku());
                    }
                    return new CartRequestLine(skuId, sku.sku(), sku.name(), sku.unitCode(),
                            rs.getBigDecimal("quantity"));
                }, entityId, actor.id());
    }

    private List<CartQuantityLine> cartQuantities(long entityId, String actorId) {
        return jdbc.query("SELECT sku_id, quantity FROM storefront_cart_line "
                        + "WHERE entity_id = ? AND actor_id = ? ORDER BY sku_id",
                (rs, row) -> new CartQuantityLine(rs.getLong("sku_id"), rs.getBigDecimal("quantity")),
                entityId, actorId);
    }

    private long insertCheckout(Actor actor, long entityId, String key, String hash, Long accountId,
                                long priceBookId, StorefrontCheckoutStatus status, String message,
                                PricingQuoteResult quote, String couponCode, String countryCode, LocalDate asOf) {
        KeyHolder holder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO storefront_checkout (entity_id, actor_id, request_key, request_hash, account_id, "
                            + "price_book_id, status, payment_message, currency, coupon_code, country_code, as_of, "
                            + "source_currency, merchandise_net, merchandise_tax, shipping_gross, total) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, actor.id());
            statement.setString(3, key);
            statement.setString(4, hash);
            if (accountId == null) {
                statement.setNull(5, java.sql.Types.BIGINT);
            } else {
                statement.setLong(5, accountId);
            }
            statement.setLong(6, priceBookId);
            statement.setString(7, status.name());
            statement.setString(8, message);
            statement.setString(9, quote.targetCurrency());
            statement.setString(10, optional(couponCode, 40, "coupon code"));
            statement.setString(11, country(countryCode));
            statement.setObject(12, asOf);
            statement.setString(13, quote.sourceCurrency());
            statement.setBigDecimal(14, quote.targetMerchandiseNet());
            statement.setBigDecimal(15, quote.targetMerchandiseTax());
            statement.setBigDecimal(16, quote.targetShippingGross());
            statement.setBigDecimal(17, quote.targetTotal());
            return statement;
        }, holder);
        Object keyValue = holder.getKeyList().getFirst().entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase("id"))
                .map(entry -> entry.getValue()).findFirst().orElse(null);
        if (!(keyValue instanceof Number generated)) {
            throw new IllegalStateException("Database did not return a checkout identifier.");
        }
        return generated.longValue();
    }

    private void insertCheckoutLines(long entityId, long checkoutId, PricingQuoteResult quote) {
        int lineNumber = 0;
        for (var line : quote.lines()) {
            jdbc.update("INSERT INTO storefront_checkout_line (entity_id, checkout_id, line_number, sku_id, sku, "
                            + "item_name, quantity, net_amount, tax_amount, gross_amount, discount, tax_category) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, checkoutId, ++lineNumber, line.skuId(), line.sku(), line.name(), line.quantity(),
                    line.targetNetAmount(), line.targetTaxAmount(), line.targetGrossAmount(),
                    line.discount(), line.taxCategory());
        }
    }

    private void insertCheckoutSource(long entityId, long checkoutId, CrmAccount account,
                                      CrmAddress billTo, CrmAddress shipTo, String functionalCurrency,
                                      LocalDate fxAsOf, PricingQuoteResult quote,
                                      StorefrontShippingSnapshot shipping) {
        Object[] values = {
                entityId, checkoutId, COMPLETE_SOURCE_VERSION, account.reference(), account.name(),
                functionalCurrency, quote.fxRate(), fxAsOf,
                billTo.id(), billTo.revision(), billTo.line1(), billTo.line2(), billTo.city(), billTo.region(),
                billTo.postalCode(), billTo.countryCode(),
                shipTo.id(), shipTo.revision(), shipTo.line1(), shipTo.line2(), shipTo.city(), shipTo.region(),
                shipTo.postalCode(), shipTo.countryCode(),
                shipping.optionCode(), shipping.methodCode(), shipping.description(),
                shipping.sourceNet(), shipping.sourceTax(), shipping.sourceGross(), shipping.netAmount(),
                shipping.taxAmount(), shipping.grossAmount(), shipping.taxCategory(), shipping.taxRuleId(),
                shipping.taxRatePercent(), shipping.taxInclusive(),
                quote.merchandiseNet(), quote.merchandiseTax(), quote.merchandiseGross(), quote.total(),
                quote.targetMerchandiseGross()
        };
        String columns = "entity_id, checkout_id, snapshot_version, account_reference, account_name, "
                + "functional_currency, fx_rate, fx_as_of, bill_to_address_id, bill_to_revision, bill_to_line1, "
                + "bill_to_line2, bill_to_city, bill_to_region, bill_to_postal_code, bill_to_country_code, "
                + "ship_to_address_id, ship_to_revision, ship_to_line1, ship_to_line2, ship_to_city, "
                + "ship_to_region, ship_to_postal_code, ship_to_country_code, shipping_option_code, "
                + "shipping_method_code, shipping_description, shipping_source_net, shipping_source_tax, "
                + "shipping_source_gross, shipping_net, shipping_tax, shipping_gross, shipping_tax_category, "
                + "shipping_tax_rule_id, shipping_tax_rate_percent, shipping_tax_inclusive, "
                + "source_merchandise_net, source_merchandise_tax, source_merchandise_gross, source_total, "
                + "merchandise_gross";
        int inserted = jdbc.update("INSERT INTO storefront_checkout_source (" + columns + ") VALUES ("
                + placeholders(values.length) + ")", values);
        if (inserted != 1) {
            throw new IllegalStateException("Checkout source was not persisted.");
        }
    }

    private void insertCheckoutSourceLines(long entityId, long checkoutId,
                                           List<CartRequestLine> cartLines, PricingQuoteResult quote,
                                           List<PricingTaxRule> taxRules) {
        if (quote.lines().size() != cartLines.size() || quote.lines().size() != taxRules.size()) {
            throw new IllegalArgumentException("Pricing returned incomplete checkout line or tax evidence.");
        }
        String columns = "entity_id, checkout_id, line_number, unit_code, source_base_unit_price, "
                + "source_effective_unit_price, source_subtotal, source_promotion_discount, "
                + "source_coupon_discount, source_net_amount, source_tax_amount, source_gross_amount, "
                + "target_base_unit_price, target_effective_unit_price, target_subtotal, target_discount, "
                + "tax_rule_id, tax_rate_percent, tax_inclusive, promotion_code, coupon_code";
        for (int index = 0; index < quote.lines().size(); index++) {
            var line = quote.lines().get(index);
            CartRequestLine cartLine = cartLines.stream().filter(candidate -> candidate.skuId() == line.skuId())
                    .findFirst().orElseThrow(() -> new IllegalArgumentException(
                            "Pricing returned a SKU that is not present in the checkout cart."));
            if (line.quantity().compareTo(cartLine.quantity()) != 0 || !line.sku().equals(cartLine.sku())) {
                throw new IllegalArgumentException("Pricing returned a line that differs from the checkout cart.");
            }
            PricingTaxRule taxRule = taxRules.get(index);
            Object[] values = {
                    entityId, checkoutId, index + 1, cartLine.unitCode(), line.baseUnitPrice(),
                    line.effectiveUnitPrice(), line.subtotal(), line.promotionDiscount(), line.couponDiscount(),
                    line.netAmount(), line.taxAmount(), line.grossAmount(),
                    convert(line.baseUnitPrice(), quote.fxRate()), convert(line.effectiveUnitPrice(), quote.fxRate()),
                    convert(line.subtotal(), quote.fxRate()), convert(line.discount(), quote.fxRate()),
                    taxRule.id(), taxRule.ratePercent(), taxRule.inclusive(),
                    optional(line.promotionCode(), 40, "promotion code"),
                    optional(line.couponCode(), 40, "coupon code")
            };
            int inserted = jdbc.update("INSERT INTO storefront_checkout_source_line (" + columns + ") VALUES ("
                    + placeholders(values.length) + ")", values);
            if (inserted != 1) {
                throw new IllegalStateException("Checkout source line was not persisted.");
            }
        }
    }

    private StorefrontCheckoutSource checkoutSourceRow(Actor actor, long entityId, long checkoutId) {
        return jdbc.query("SELECT c.id AS checkout_id, c.actor_id, c.request_key, c.account_id, c.price_book_id, "
                        + "c.status, c.created_at, c.as_of, c.source_currency, c.currency, c.coupon_code, c.total, "
                        + "c.merchandise_net, c.merchandise_tax, s.snapshot_version, s.account_reference, "
                        + "s.account_name, s.functional_currency, s.fx_rate, s.fx_as_of, "
                        + "s.bill_to_address_id, s.bill_to_revision, s.bill_to_line1, s.bill_to_line2, "
                        + "s.bill_to_city, s.bill_to_region, s.bill_to_postal_code, s.bill_to_country_code, "
                        + "s.ship_to_address_id, s.ship_to_revision, s.ship_to_line1, s.ship_to_line2, "
                        + "s.ship_to_city, s.ship_to_region, s.ship_to_postal_code, s.ship_to_country_code, "
                        + "s.shipping_option_code, s.shipping_method_code, s.shipping_description, "
                        + "s.shipping_source_net, s.shipping_source_tax, s.shipping_source_gross, "
                        + "s.shipping_net, s.shipping_tax, s.shipping_gross, s.shipping_tax_category, "
                        + "s.shipping_tax_rule_id, s.shipping_tax_rate_percent, s.shipping_tax_inclusive, "
                        + "s.source_merchandise_net, s.source_merchandise_tax, s.source_merchandise_gross, "
                        + "s.source_total, s.merchandise_gross "
                        + "FROM storefront_checkout c LEFT JOIN storefront_checkout_source s "
                        + "ON s.entity_id = c.entity_id AND s.checkout_id = c.id "
                        + "WHERE c.entity_id = ? AND c.actor_id = ? AND c.id = ?",
                rs -> {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Complete Storefront checkout source was not found.");
                    }
                    Integer version = rs.getObject("snapshot_version", Integer.class);
                    if (version == null) {
                        throw new IllegalArgumentException("Checkout has no complete versioned source snapshot.");
                    }
                    if (version != COMPLETE_SOURCE_VERSION) {
                        throw new IllegalArgumentException("Checkout source snapshot version is not supported.");
                    }
                    Long accountId = rs.getObject("account_id", Long.class);
                    if (accountId == null) {
                        throw new IllegalArgumentException("Checkout source lacks its required customer identity.");
                    }
                    String sourceCurrency = rs.getString("source_currency");
                    String targetCurrency = rs.getString("currency");
                    String functionalCurrency = rs.getString("functional_currency");
                    BigDecimal fxRate = rs.getBigDecimal("fx_rate");
                    LocalDate fxAsOf = rs.getObject("fx_as_of", LocalDate.class);
                    if (!targetCurrency.equals(functionalCurrency)
                            || (sourceCurrency.equals(targetCurrency)
                            && (fxAsOf != null || fxRate.compareTo(BigDecimal.ONE) != 0))
                            || (!sourceCurrency.equals(targetCurrency) && fxAsOf == null)) {
                        throw new IllegalArgumentException("Checkout source currency or FX evidence is incomplete.");
                    }
                    List<StorefrontCheckoutSourceLine> lines = checkoutSourceLines(entityId, checkoutId);
                    Integer persistedLineCount = jdbc.queryForObject("SELECT COUNT(*) FROM storefront_checkout_line "
                            + "WHERE entity_id = ? AND checkout_id = ?", Integer.class, entityId, checkoutId);
                    if (lines.isEmpty() || persistedLineCount == null || persistedLineCount != lines.size()) {
                        throw new IllegalArgumentException("Checkout source has missing or incomplete line snapshots.");
                    }
                    StorefrontCheckoutStatus status = StorefrontCheckoutStatus.valueOf(rs.getString("status"));
                    return new StorefrontCheckoutSource(entityId, checkoutId, rs.getString("actor_id"),
                            rs.getString("request_key"), version, status,
                            rs.getTimestamp("created_at").toInstant(), rs.getObject("as_of", LocalDate.class),
                            accountId, rs.getString("account_reference"), rs.getString("account_name"),
                            rs.getLong("price_book_id"), rs.getString("coupon_code"), sourceCurrency,
                            targetCurrency, functionalCurrency, fxRate, fxAsOf,
                            new StorefrontAddressSnapshot(rs.getLong("bill_to_address_id"),
                                    rs.getInt("bill_to_revision"), rs.getString("bill_to_line1"),
                                    rs.getString("bill_to_line2"), rs.getString("bill_to_city"),
                                    rs.getString("bill_to_region"), rs.getString("bill_to_postal_code"),
                                    rs.getString("bill_to_country_code")),
                            new StorefrontAddressSnapshot(rs.getLong("ship_to_address_id"),
                                    rs.getInt("ship_to_revision"), rs.getString("ship_to_line1"),
                                    rs.getString("ship_to_line2"), rs.getString("ship_to_city"),
                                    rs.getString("ship_to_region"), rs.getString("ship_to_postal_code"),
                                    rs.getString("ship_to_country_code")),
                            new StorefrontShippingSnapshot(rs.getString("shipping_option_code"),
                                    rs.getString("shipping_method_code"), rs.getString("shipping_description"),
                                    rs.getBigDecimal("shipping_source_net"),
                                    rs.getBigDecimal("shipping_source_tax"),
                                    rs.getBigDecimal("shipping_source_gross"), rs.getBigDecimal("shipping_net"),
                                    rs.getBigDecimal("shipping_tax"), rs.getBigDecimal("shipping_gross"),
                                    rs.getString("shipping_tax_category"), rs.getLong("shipping_tax_rule_id"),
                                    rs.getBigDecimal("shipping_tax_rate_percent"),
                                    rs.getBoolean("shipping_tax_inclusive")),
                            lines, rs.getBigDecimal("source_merchandise_net"),
                            rs.getBigDecimal("source_merchandise_tax"),
                            rs.getBigDecimal("source_merchandise_gross"), rs.getBigDecimal("source_total"),
                            rs.getBigDecimal("merchandise_net"), rs.getBigDecimal("merchandise_tax"),
                            rs.getBigDecimal("merchandise_gross"), rs.getBigDecimal("total"));
                }, entityId, actor.id(), checkoutId);
    }

    private List<StorefrontCheckoutSourceLine> checkoutSourceLines(long entityId, long checkoutId) {
        return jdbc.query("SELECT c.line_number, c.sku_id, c.sku, c.item_name, c.quantity, "
                        + "c.net_amount AS target_net_amount, c.tax_amount AS target_tax_amount, "
                        + "c.gross_amount AS target_gross_amount, c.discount AS source_discount, c.tax_category, "
                        + "s.unit_code, s.source_base_unit_price, s.source_effective_unit_price, s.source_subtotal, "
                        + "s.source_promotion_discount, s.source_coupon_discount, s.source_net_amount, "
                        + "s.source_tax_amount, s.source_gross_amount, s.target_base_unit_price, "
                        + "s.target_effective_unit_price, s.target_subtotal, s.target_discount, s.tax_rule_id, "
                        + "s.tax_rate_percent, s.tax_inclusive, s.promotion_code, s.coupon_code "
                        + "FROM storefront_checkout_line c JOIN storefront_checkout_source_line s "
                        + "ON s.entity_id = c.entity_id AND s.checkout_id = c.checkout_id "
                        + "AND s.line_number = c.line_number "
                        + "WHERE c.entity_id = ? AND c.checkout_id = ? ORDER BY c.line_number",
                (rs, row) -> new StorefrontCheckoutSourceLine(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("sku"), rs.getString("item_name"), rs.getString("unit_code"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("source_base_unit_price"),
                        rs.getBigDecimal("source_effective_unit_price"), rs.getBigDecimal("source_subtotal"),
                        rs.getBigDecimal("source_promotion_discount"), rs.getBigDecimal("source_coupon_discount"),
                        rs.getBigDecimal("source_discount"), rs.getBigDecimal("source_net_amount"),
                        rs.getBigDecimal("source_tax_amount"), rs.getBigDecimal("source_gross_amount"),
                        rs.getBigDecimal("target_base_unit_price"), rs.getBigDecimal("target_effective_unit_price"),
                        rs.getBigDecimal("target_subtotal"), rs.getBigDecimal("target_discount"),
                        rs.getBigDecimal("target_net_amount"), rs.getBigDecimal("target_tax_amount"),
                        rs.getBigDecimal("target_gross_amount"), rs.getString("tax_category"),
                        rs.getLong("tax_rule_id"), rs.getBigDecimal("tax_rate_percent"),
                        rs.getBoolean("tax_inclusive"), rs.getString("promotion_code"), rs.getString("coupon_code")),
                entityId, checkoutId);
    }

    private StorefrontCheckout checkout(Actor actor, long entityId, long checkoutId) {
        return jdbc.query("SELECT * FROM storefront_checkout WHERE entity_id = ? AND actor_id = ? AND id = ?",
                rs -> {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Storefront checkout was not found.");
                    }
                    Long accountId = rs.getObject("account_id", Long.class);
                    List<StorefrontCheckoutLine> lines = jdbc.query("SELECT * FROM storefront_checkout_line "
                                    + "WHERE entity_id = ? AND checkout_id = ? ORDER BY line_number",
                            (lineRs, row) -> new StorefrontCheckoutLine(lineRs.getLong("sku_id"),
                                    lineRs.getString("sku"), lineRs.getString("item_name"),
                                    lineRs.getBigDecimal("quantity"), lineRs.getBigDecimal("net_amount"),
                                    lineRs.getBigDecimal("tax_amount"), lineRs.getBigDecimal("gross_amount"),
                                    lineRs.getBigDecimal("discount"), lineRs.getString("tax_category")),
                            entityId, checkoutId);
                    return new StorefrontCheckout(rs.getLong("id"), rs.getString("request_key"), accountId,
                            StorefrontCheckoutStatus.valueOf(rs.getString("status")),
                            rs.getString("payment_message"), rs.getLong("price_book_id"),
                            rs.getObject("as_of", LocalDate.class), rs.getString("source_currency"),
                            rs.getString("currency"),
                            rs.getString("coupon_code"), rs.getString("country_code"),
                            rs.getBigDecimal("merchandise_net"), rs.getBigDecimal("merchandise_tax"),
                            rs.getBigDecimal("shipping_gross"), rs.getBigDecimal("total"),
                            rs.getTimestamp("created_at").toInstant(), lines);
                }, entityId, actor.id(), checkoutId);
    }

    private StorefrontItem storefrontItem(Actor actor, long entityId, CatalogSku sku, BigDecimal available) {
        return new StorefrontItem(sku.id(), sku.sku(), sku.name(), sku.categoryCode(), sku.unitCode(),
                sku.weightGrams(), available);
    }

    private boolean publishedToB2c(Actor actor, long entityId, CatalogSku sku) {
        return catalog.searchChannelSkus(actor, entityId, CatalogChannel.B2C, sku.sku(), 0, 100)
                .entries().stream().anyMatch(candidate -> candidate.id() == sku.id());
    }

    private BigDecimal available(Actor actor, long entityId, String sku) {
        BigDecimal total = BigDecimal.ZERO;
        for (int page = 0; page <= 1000; page++) {
            var balances = inventory.searchStock(actor, entityId, sku, null, null, page, 100);
            total = total.add(balances.entries().stream()
                    .filter(balance -> balance.sku().equals(sku))
                    .map(InventoryBalance::available).reduce(BigDecimal.ZERO, BigDecimal::add));
            if (!balances.hasNext()) {
                return total;
            }
        }
        throw new IllegalStateException("Inventory availability exceeded the supported page limit.");
    }

    private void lockCart(long entityId, String actorId) {
        jdbc.update("MERGE INTO storefront_cart (entity_id, actor_id, touched_at) "
                        + "KEY (entity_id, actor_id) VALUES (?, ?, CURRENT_TIMESTAMP)",
                entityId, actorId);
        jdbc.queryForObject("SELECT actor_id FROM storefront_cart "
                + "WHERE entity_id = ? AND actor_id = ? FOR UPDATE", String.class, entityId, actorId);
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may change Storefront state.");
        }
        authorizeRead(actor, entityId);
    }

    private static BigDecimal quantity(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.compareTo(MAX_QUANTITY) > 0
                || value.stripTrailingZeros().scale() > 3) {
            throw new IllegalArgumentException("Quantity must be positive, no greater than 999.999, "
                    + "and have at most three decimal places.");
        }
        return value.setScale(3, java.math.RoundingMode.UNNECESSARY);
    }

    private static void page(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Page must be 0–1000 and size must be 1–100.");
        }
    }

    private LocalDate requiredDate(LocalDate date) {
        if (date == null || date.isAfter(LocalDate.now(clock))) {
            throw new IllegalArgumentException("Checkout date must be today or earlier.");
        }
        return date;
    }

    private static String currency(String value) {
        String code = required(value, 3, "currency").toUpperCase(java.util.Locale.ROOT);
        try {
            Currency.getInstance(code);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("A valid ISO currency is required.", ex);
        }
        return code;
    }

    private static String country(String value) {
        String code = required(value, 2, "country code").toUpperCase(java.util.Locale.ROOT);
        if (!code.matches("[A-Z]{2}")) {
            throw new IllegalArgumentException("Country code must contain two ASCII letters.");
        }
        return code;
    }

    private static String required(String value, int maxLength, String label) {
        if (value == null || value.isBlank() || value.trim().length() > maxLength) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return value.trim();
    }

    private static String optional(String value, int maxLength, String label) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return required(value, maxLength, label);
    }

    private static String shippingOption(String value) {
        String code = required(value, 40, "shipping option").toUpperCase(Locale.ROOT);
        if (!STANDARD_DELIVERY_OPTION.equals(code)) {
            throw new IllegalArgumentException("Only the STANDARD_DELIVERY estimate option is supported.");
        }
        return code;
    }

    private String sourceRequestHash(long accountId, long priceBookId, String couponCode, String targetCurrency,
                                     LocalDate asOf, long billToAddressId, int billToRevision,
                                     long shipToAddressId, int shipToRevision, String shippingOptionCode,
                                     StorefrontPaymentOutcome outcome, List<CartQuantityLine> lines) {
        String canonical = "complete-source-v1|" + accountId + "|" + priceBookId + "|" + couponCode + "|"
                + targetCurrency + "|" + asOf + "|" + billToAddressId + ":" + billToRevision + "|"
                + shipToAddressId + ":" + shipToRevision + "|" + shippingOptionCode + "|" + outcome + "|"
                + lines.stream().map(line -> line.skuId() + ":" + decimal(line.quantity()))
                .reduce((left, right) -> left + "|" + right).orElse("");
        return sha256(canonical);
    }

    private String requestHash(Long accountId, long priceBookId, String couponCode, String targetCurrency,
                               String countryCode, LocalDate asOf, StorefrontPaymentOutcome outcome,
                               List<CartRequestLine> lines) {
        String canonical = accountId + "|" + priceBookId + "|" + optional(couponCode, 40, "coupon code") + "|"
                + currency(targetCurrency) + "|" + country(countryCode) + "|" + requiredDate(asOf) + "|"
                + outcome + "|"
                + lines.stream().map(line -> line.skuId() + ":" + decimal(line.quantity()))
                .reduce((left, right) -> left + "|" + right).orElse("");
        return sha256(canonical);
    }

    private static String sha256(String canonical) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private static BigDecimal convert(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private static String placeholders(int count) {
        return String.join(", ", java.util.Collections.nCopies(count, "?"));
    }

    private static String decimal(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static Long throwChangedRetry() {
        throw new IllegalArgumentException("Checkout request key was already used with different details.");
    }

    private record CartQuantityLine(long skuId, BigDecimal quantity) {}

    private record CartRequestLine(long skuId, String sku, String name, String unitCode, BigDecimal quantity) {}
}
