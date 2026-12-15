// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.internal;

import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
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
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontCart;
import org.kitchensink.erp.storefront.api.StorefrontCartLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckout;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutLine;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutPage;
import org.kitchensink.erp.storefront.api.StorefrontCheckoutStatus;
import org.kitchensink.erp.storefront.api.StorefrontItem;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontProductPage;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
import java.util.Objects;

/** JDBC persistence and transaction boundaries for Storefront-owned state. */
public class JdbcStorefrontService implements StorefrontService {
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("999.999");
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
                    return new CartRequestLine(skuId, sku.sku(), sku.name(), rs.getBigDecimal("quantity"));
                }, entityId, actor.id());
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

    private String requestHash(Long accountId, long priceBookId, String couponCode, String targetCurrency,
                               String countryCode, LocalDate asOf, StorefrontPaymentOutcome outcome,
                               List<CartRequestLine> lines) {
        String canonical = accountId + "|" + priceBookId + "|" + optional(couponCode, 40, "coupon code") + "|"
                + currency(targetCurrency) + "|" + country(countryCode) + "|" + requiredDate(asOf) + "|"
                + outcome + "|"
                + lines.stream().map(line -> line.skuId() + ":" + decimal(line.quantity()))
                .reduce((left, right) -> left + "|" + right).orElse("");
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }

    private static String decimal(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static Long throwChangedRetry() {
        throw new IllegalArgumentException("Checkout request key was already used with different details.");
    }

    private record CartRequestLine(long skuId, String sku, String name, BigDecimal quantity) {}
}
