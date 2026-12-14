// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingBookItem;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingCoupon;
import org.kitchensink.erp.pricing.api.PricingContractPrice;
import org.kitchensink.erp.pricing.api.PricingFxRate;
import org.kitchensink.erp.pricing.api.PricingPage;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingPromotion;
import org.kitchensink.erp.pricing.api.PricingQuoteLine;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteResult;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingShippingRule;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.pricing.api.PricingStatusEvent;
import org.kitchensink.erp.pricing.api.PricingTaxCategory;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.pricing.api.PricingVolumeTier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entity-scoped price maintenance and deterministic quote calculation using SQL and local transactions.
 * The service stores configuration only; quote simulations never post financial or inventory effects.
 */
public class JdbcPricingService implements PricingService {
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,29}");
    private static final Set<String> CURRENCIES = Set.of("EUR", "GBP", "USD");
    private static final RowMapper<PricingPriceBook> BOOK_ROW = (rs, row) -> new PricingPriceBook(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"), rs.getString("name"),
            PricingChannel.valueOf(rs.getString("channel")), rs.getString("currency"),
            rs.getObject("customer_account_id", Long.class), rs.getBigDecimal("markup_percent"),
            PricingStatus.valueOf(rs.getString("status")));
    private static final RowMapper<PricingPromotion> PROMOTION_ROW = (rs, row) -> new PricingPromotion(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"), rs.getString("name"),
            rs.getObject("sku_id", Long.class), DiscountKind.valueOf(rs.getString("discount_kind")),
            rs.getBigDecimal("discount_value"), rs.getInt("priority"), rs.getBoolean("stackable"),
            rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate(),
            PricingStatus.valueOf(rs.getString("status")));
    private static final RowMapper<PricingCoupon> COUPON_ROW = (rs, row) -> new PricingCoupon(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"), rs.getString("name"),
            DiscountKind.valueOf(rs.getString("discount_kind")), rs.getBigDecimal("discount_value"),
            rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate(),
            PricingStatus.valueOf(rs.getString("status")));
    private static final RowMapper<PricingTaxRule> TAX_ROW = (rs, row) -> new PricingTaxRule(
            rs.getLong("id"), rs.getString("category_code"), rs.getBigDecimal("rate_percent"),
            rs.getBoolean("inclusive"), rs.getDate("starts_on").toLocalDate(),
            rs.getDate("ends_on").toLocalDate());
    private static final RowMapper<PricingFxRate> FX_ROW = (rs, row) -> new PricingFxRate(
            rs.getString("source_currency"), rs.getString("target_currency"),
            rs.getDate("as_of").toLocalDate(), rs.getBigDecimal("rate"));
    private static final RowMapper<PricingShippingRule> SHIPPING_ROW = (rs, row) ->
            new PricingShippingRule(PricingChannel.valueOf(rs.getString("channel")),
                    rs.getString("country_code"), rs.getString("currency"), rs.getBigDecimal("flat_fee"),
                    rs.getBigDecimal("per_gram"), rs.getBigDecimal("free_over"),
                    rs.getString("tax_category_code"));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;

    /**
     * Creates the JDBC pricing service.
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit operations
     * @param crm public account contract for customer-scoped pricing
     * @param catalog public SKU contract for product validation and snapshots
     */
    public JdbcPricingService(JdbcTemplate jdbc, PlatformService platform, CrmService crm, CatalogService catalog) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
    }

    @Override
    @Transactional
    public long createPriceBook(Actor actor, long entityId, String code, String name, PricingChannel channel,
                                String currency, Long customerAccountId, BigDecimal markupPercent) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeCode(code, "price book code");
        String normalizedName = requiredText(name, 120, "price book name");
        if (channel == null) {
            throw new IllegalArgumentException("Pricing channel is required.");
        }
        String normalizedCurrency = currency(currency);
        BigDecimal markup = percent(markupPercent, new BigDecimal("500"), "price book markup");
        if (customerAccountId != null) {
            requireUnmergedAccount(actor, entityId, customerAccountId);
        }
        try {
            long id = insertId("INSERT INTO pricing_price_book "
                            + "(entity_id, code, name, channel, currency, customer_account_id, markup_percent, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, channel.name(), normalizedCurrency,
                    customerAccountId, markup, actor.id());
            recordStatus("pricing_price_book_status_history", "price_book_id", entityId, id,
                    null, PricingStatus.DRAFT, actor.id());
            audit(actor, "Pricing price book created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Price book code already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public void setBookItem(Actor actor, long entityId, long priceBookId, long skuId,
                            BigDecimal unitPrice, String taxCategoryCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PricingPriceBook book = lockBook(entityId, priceBookId);
        requireDraft(book.status(), "Only draft price books can be edited.");
        CatalogSku sku = requireSku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Only active catalog SKUs can be priced.");
        }
        BigDecimal price = nonNegative(unitPrice, 4, "unit price");
        long taxId = taxCategoryId(entityId, normalizeCode(taxCategoryCode, "tax category code"));
        jdbc.update("MERGE INTO pricing_price_book_item (entity_id, price_book_id, sku_id, unit_price, tax_category_id) "
                        + "KEY (entity_id, price_book_id, sku_id) VALUES (?, ?, ?, ?, ?)",
                entityId, priceBookId, skuId, price, taxId);
        audit(actor, "Pricing item saved for book " + book.code() + ", SKU " + sku.sku());
    }

    @Override
    @Transactional
    public void setVolumeTier(Actor actor, long entityId, long priceBookId, long skuId,
                              BigDecimal minimumQuantity, BigDecimal unitPrice) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PricingPriceBook book = lockBook(entityId, priceBookId);
        requireDraft(book.status(), "Only draft price books can be edited.");
        CatalogSku sku = requireSku(actor, entityId, skuId);
        positive(minimumQuantity, 6, "minimum tier quantity");
        BigDecimal price = nonNegative(unitPrice, 4, "tier unit price");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM pricing_price_book_item "
                        + "WHERE entity_id = ? AND price_book_id = ? AND sku_id = ?",
                Integer.class, entityId, priceBookId, skuId) == 0) {
            throw new IllegalArgumentException("Create the price book item before its volume tiers.");
        }
        jdbc.update("MERGE INTO pricing_volume_tier "
                        + "(entity_id, price_book_id, sku_id, minimum_quantity, unit_price) "
                        + "KEY (entity_id, price_book_id, sku_id, minimum_quantity) VALUES (?, ?, ?, ?, ?)",
                entityId, priceBookId, skuId, minimumQuantity.setScale(6), price);
        audit(actor, "Pricing volume tier saved for book " + book.code() + ", SKU " + sku.sku());
    }

    @Override
    public List<PricingBookItem> bookItems(Actor actor, long entityId, long priceBookId) {
        authorizeRead(actor, entityId);
        requireBook(entityId, priceBookId, false);
        return List.copyOf(jdbc.query("SELECT i.sku_id, i.unit_price, tc.code AS tax_category "
                        + "FROM pricing_price_book_item i JOIN pricing_tax_category tc "
                        + "ON tc.entity_id = i.entity_id AND tc.id = i.tax_category_id "
                        + "WHERE i.entity_id = ? AND i.price_book_id = ? ORDER BY i.sku_id",
                (rs, row) -> {
                    CatalogSku sku = requireSku(actor, entityId, rs.getLong("sku_id"));
                    return new PricingBookItem(sku.id(), sku.sku(), sku.name(),
                            rs.getBigDecimal("unit_price"), rs.getString("tax_category"),
                            jdbc.query("SELECT minimum_quantity, unit_price FROM pricing_volume_tier "
                                            + "WHERE entity_id = ? AND price_book_id = ? AND sku_id = ? "
                                            + "ORDER BY minimum_quantity",
                                    (tier, tierRow) -> new PricingVolumeTier(tier.getBigDecimal("minimum_quantity"),
                                            tier.getBigDecimal("unit_price")),
                                    entityId, priceBookId, sku.id()));
                }, entityId, priceBookId));
    }

    @Override
    public PricingPage<PricingPriceBook> searchPriceBooks(Actor actor, long entityId, String text,
                                                           PricingChannel channel, PricingStatus status,
                                                           int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String channelFilter = channel == null ? "" : " AND channel = ?";
        String statusFilter = status == null ? "" : " AND status = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text));
        if (channel != null) {
            args.add(channel.name());
        }
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<PricingPriceBook> rows = jdbc.query("SELECT * FROM pricing_price_book WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + channelFilter + statusFilter + " ORDER BY code, id LIMIT ? OFFSET ?",
                BOOK_ROW, args.toArray());
        return page(rows, page, size);
    }

    @Override
    public PricingPriceBook priceBook(Actor actor, long entityId, long priceBookId) {
        authorizeRead(actor, entityId);
        return requireBook(entityId, priceBookId, false);
    }

    @Override
    @Transactional
    public void changePriceBookStatus(Actor actor, long entityId, long priceBookId, PricingStatus target) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PricingPriceBook current = lockBook(entityId, priceBookId);
        if (target == null) {
            throw new IllegalArgumentException("Price book status is required.");
        }
        if (target == current.status()) {
            return;
        }
        if (!statusTransitionAllowed(current.status(), target)) {
            throw new IllegalArgumentException("Price book status transition is not allowed.");
        }
        if (target == PricingStatus.ACTIVE) {
            int count = jdbc.queryForObject("SELECT COUNT(*) FROM pricing_price_book_item "
                    + "WHERE entity_id = ? AND price_book_id = ?", Integer.class, entityId, priceBookId);
            if (count == 0) {
                throw new IllegalArgumentException("A price book needs at least one priced SKU before activation.");
            }
        }
        jdbc.update("UPDATE pricing_price_book SET status = ? WHERE entity_id = ? AND id = ?",
                target.name(), entityId, priceBookId);
        recordStatus("pricing_price_book_status_history", "price_book_id", entityId, priceBookId,
                current.status(), target, actor.id());
        audit(actor, "Pricing price book status changed: " + current.code() + " to " + target);
    }

    @Override
    public List<PricingStatusEvent> priceBookHistory(Actor actor, long entityId, long priceBookId) {
        authorizeRead(actor, entityId);
        requireBook(entityId, priceBookId, false);
        return statusHistory("pricing_price_book_status_history", "price_book_id", entityId, priceBookId);
    }

    @Override
    @Transactional
    public long createPromotion(Actor actor, long entityId, String code, String name, Long skuId,
                                DiscountKind kind, BigDecimal value, int priority, boolean stackable,
                                LocalDate startsOn, LocalDate endsOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeCode(code, "promotion code");
        String normalizedName = requiredText(name, 120, "promotion name");
        if (skuId != null) {
            requireSku(actor, entityId, skuId);
        }
        validateDiscount(kind, value);
        if (priority < 0 || priority > 1000 || startsOn == null || endsOn == null || startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Invalid promotion priority or date range.");
        }
        try {
            long id = insertId("INSERT INTO pricing_promotion "
                            + "(entity_id, code, name, sku_id, discount_kind, discount_value, priority, "
                            + "stackable, starts_on, ends_on, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, skuId, kind.name(), value, priority,
                    stackable, startsOn, endsOn, actor.id());
            recordStatus("pricing_promotion_status_history", "promotion_id", entityId, id,
                    null, PricingStatus.DRAFT, actor.id());
            audit(actor, "Pricing promotion created: " + normalizedCode);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Promotion code already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public void changePromotionStatus(Actor actor, long entityId, long promotionId, PricingStatus target) {
        changeStatus(actor, entityId, promotionId, target, "pricing_promotion",
                "pricing_promotion_status_history", "promotion_id", "promotion");
    }

    @Override
    public List<PricingStatusEvent> promotionHistory(Actor actor, long entityId, long promotionId) {
        authorizeRead(actor, entityId);
        requirePricingRecord(entityId, "pricing_promotion", promotionId, "promotion");
        return statusHistory("pricing_promotion_status_history", "promotion_id", entityId, promotionId);
    }

    @Override
    public PricingPage<PricingPromotion> searchPromotions(Actor actor, long entityId, String text,
                                                           PricingStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String statusFilter = status == null ? "" : " AND status = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text));
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<PricingPromotion> rows = jdbc.query("SELECT * FROM pricing_promotion WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + statusFilter + " ORDER BY priority DESC, code, id LIMIT ? OFFSET ?",
                PROMOTION_ROW, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long createCoupon(Actor actor, long entityId, String code, String name, DiscountKind kind,
                             BigDecimal value, LocalDate startsOn, LocalDate endsOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeCode(code, "coupon code");
        String normalizedName = requiredText(name, 120, "coupon name");
        validateDiscount(kind, value);
        validateDateRange(startsOn, endsOn, "coupon");
        try {
            long id = insertId("INSERT INTO pricing_coupon "
                            + "(entity_id, code, name, discount_kind, discount_value, starts_on, ends_on, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, kind.name(), value,
                    startsOn, endsOn, actor.id());
            recordStatus("pricing_coupon_status_history", "coupon_id", entityId, id,
                    null, PricingStatus.DRAFT, actor.id());
            audit(actor, "Pricing coupon created: " + normalizedCode);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Coupon code already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public void changeCouponStatus(Actor actor, long entityId, long couponId, PricingStatus target) {
        changeStatus(actor, entityId, couponId, target, "pricing_coupon",
                "pricing_coupon_status_history", "coupon_id", "coupon");
    }

    @Override
    public List<PricingStatusEvent> couponHistory(Actor actor, long entityId, long couponId) {
        authorizeRead(actor, entityId);
        requirePricingRecord(entityId, "pricing_coupon", couponId, "coupon");
        return statusHistory("pricing_coupon_status_history", "coupon_id", entityId, couponId);
    }

    @Override
    public PricingPage<PricingCoupon> searchCoupons(Actor actor, long entityId, String text,
                                                     PricingStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String statusFilter = status == null ? "" : " AND status = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text));
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<PricingCoupon> rows = jdbc.query("SELECT * FROM pricing_coupon WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0)"
                        + statusFilter + " ORDER BY code, id LIMIT ? OFFSET ?",
                COUPON_ROW, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long createContractPrice(Actor actor, long entityId, long accountId, long skuId,
                                   BigDecimal unitPrice, LocalDate startsOn, LocalDate endsOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireUnmergedAccount(actor, entityId, accountId);
        CatalogSku sku = requireSku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Only active catalog SKUs can receive contract prices.");
        }
        BigDecimal price = nonNegative(unitPrice, 4, "contract unit price");
        validateDateRange(startsOn, endsOn, "contract price");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM pricing_contract_price WHERE entity_id = ? "
                        + "AND account_id = ? AND sku_id = ? AND starts_on <= ? AND ends_on >= ?",
                Integer.class, entityId, accountId, skuId, endsOn, startsOn) > 0) {
            throw new IllegalArgumentException("Contract price date range overlaps an existing price.");
        }
        try {
            long id = insertId("INSERT INTO pricing_contract_price "
                            + "(entity_id, account_id, sku_id, unit_price, starts_on, ends_on, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, accountId, skuId, price, startsOn, endsOn, actor.id());
            audit(actor, "Pricing contract price created for account " + accountId + ", SKU " + sku.sku());
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("A contract price already starts on this date.", ex);
        }
    }

    @Override
    public BigDecimal contractPrice(Actor actor, long entityId, long accountId, long skuId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        requireAccount(actor, entityId, accountId);
        requireSku(actor, entityId, skuId);
        if (asOf == null) {
            throw new IllegalArgumentException("Contract price date is required.");
        }
        return jdbc.query("SELECT unit_price FROM pricing_contract_price WHERE entity_id = ? "
                        + "AND account_id = ? AND sku_id = ? AND starts_on <= ? AND ends_on >= ?",
                (rs, row) -> rs.getBigDecimal(1), entityId, accountId, skuId, asOf, asOf)
                .stream().findFirst().orElse(null);
    }

    @Override
    public PricingContractPrice contractPriceRecord(Actor actor, long entityId, long contractPriceId) {
        authorizeRead(actor, entityId);
        ContractRow row = contractRow(entityId, contractPriceId);
        return contractSnapshot(actor, entityId, row);
    }

    @Override
    public PricingPage<PricingContractPrice> searchContractPrices(Actor actor, long entityId, Long accountId,
                                                                   Long skuId, int page, int size) {
        authorizeRead(actor, entityId);
        validatePage(page, size);
        if (accountId != null) {
            requireAccount(actor, entityId, accountId);
        }
        if (skuId != null) {
            requireSku(actor, entityId, skuId);
        }
        String accountFilter = accountId == null ? "" : " AND account_id = ?";
        String skuFilter = skuId == null ? "" : " AND sku_id = ?";
        List<Object> args = new ArrayList<>(List.of(entityId));
        if (accountId != null) {
            args.add(accountId);
        }
        if (skuId != null) {
            args.add(skuId);
        }
        args.add(size + 1);
        args.add(page * size);
        List<ContractRow> rows = jdbc.query("SELECT * FROM pricing_contract_price WHERE entity_id = ?"
                        + accountFilter + skuFilter + " ORDER BY starts_on DESC, id DESC LIMIT ? OFFSET ?",
                (rs, row) -> mapContractRow(rs), args.toArray());
        List<PricingContractPrice> snapshots = rows.stream()
                .map(row -> contractSnapshot(actor, entityId, row)).toList();
        return page(snapshots, page, size);
    }

    @Override
    @Transactional
    public long createTaxCategory(Actor actor, long entityId, String code, String name) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeCode(code, "tax category code");
        String normalizedName = requiredText(name, 100, "tax category name");
        try {
            long id = insertId("INSERT INTO pricing_tax_category (entity_id, code, name) VALUES (?, ?, ?)",
                    entityId, normalizedCode, normalizedName);
            audit(actor, "Pricing tax category created: " + normalizedCode);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Tax category code already exists in this entity.", ex);
        }
    }

    @Override
    public List<PricingTaxCategory> taxCategories(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT id, entity_id, code, name FROM pricing_tax_category "
                        + "WHERE entity_id = ? ORDER BY code",
                (rs, row) -> new PricingTaxCategory(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("code"), rs.getString("name")), entityId));
    }

    @Override
    @Transactional
    public long createTaxRule(Actor actor, long entityId, String categoryCode, BigDecimal ratePercent,
                              boolean inclusive, LocalDate startsOn, LocalDate endsOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        long categoryId = taxCategoryId(entityId, normalizeCode(categoryCode, "tax category code"));
        BigDecimal rate = percent(ratePercent, new BigDecimal("100"), "tax rate");
        validateDateRange(startsOn, endsOn, "tax rule");
        if (jdbc.queryForObject("SELECT COUNT(*) FROM pricing_tax_rule WHERE entity_id = ? "
                        + "AND tax_category_id = ? AND starts_on <= ? AND ends_on >= ?",
                Integer.class, entityId, categoryId, endsOn, startsOn) > 0) {
            throw new IllegalArgumentException("Tax rule date range overlaps an existing rule.");
        }
        long id = insertId("INSERT INTO pricing_tax_rule "
                        + "(entity_id, tax_category_id, rate_percent, inclusive, starts_on, ends_on, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, categoryId, rate, inclusive, startsOn, endsOn, actor.id());
        audit(actor, "Pricing tax rule created for " + categoryCode + " from " + startsOn);
        return id;
    }

    @Override
    public PricingTaxRule taxRule(Actor actor, long entityId, String categoryCode, LocalDate asOf) {
        authorizeRead(actor, entityId);
        long categoryId = taxCategoryId(entityId, normalizeCode(categoryCode, "tax category code"));
        if (asOf == null) {
            throw new IllegalArgumentException("Tax rule date is required.");
        }
        return taxRuleFor(entityId, categoryId, categoryCode, asOf);
    }

    @Override
    public PricingPage<PricingTaxRule> searchTaxRules(Actor actor, long entityId, String categoryCode,
                                                       int page, int size) {
        authorizeRead(actor, entityId);
        validatePage(page, size);
        String code = categoryCode == null || categoryCode.isBlank()
                ? null : normalizeCode(categoryCode, "tax category code");
        List<PricingTaxRule> rows = jdbc.query("SELECT r.*, c.code AS category_code FROM pricing_tax_rule r "
                        + "JOIN pricing_tax_category c ON c.entity_id = r.entity_id AND c.id = r.tax_category_id "
                        + "WHERE r.entity_id = ? AND (? IS NULL OR c.code = ?) "
                        + "ORDER BY c.code, r.starts_on DESC LIMIT ? OFFSET ?",
                TAX_ROW, entityId, code, code, size + 1, (long) page * size);
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long setFxRate(Actor actor, long entityId, String sourceCurrency, String targetCurrency,
                          LocalDate asOf, BigDecimal rate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String source = currency(sourceCurrency);
        String target = currency(targetCurrency);
        if (source.equals(target)) {
            throw new IllegalArgumentException("FX source and target currencies must differ.");
        }
        if (asOf == null) {
            throw new IllegalArgumentException("FX effective date is required.");
        }
        BigDecimal normalizedRate = positive(rate, 8, "FX rate");
        try {
            long id = insertId("INSERT INTO pricing_fx_rate "
                            + "(entity_id, source_currency, target_currency, as_of, rate, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, source, target, asOf, normalizedRate, actor.id());
            audit(actor, "Pricing FX rate saved: " + source + "/" + target + " on " + asOf);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("An FX rate already exists for this currency pair and date.", ex);
        }
    }

    @Override
    public PricingPage<PricingFxRate> searchFxRates(Actor actor, long entityId, String sourceCurrency,
                                                     String targetCurrency, int page, int size) {
        authorizeRead(actor, entityId);
        validatePage(page, size);
        String source = sourceCurrency == null || sourceCurrency.isBlank() ? null : currency(sourceCurrency);
        String target = targetCurrency == null || targetCurrency.isBlank() ? null : currency(targetCurrency);
        String sourceFilter = source == null ? "" : " AND source_currency = ?";
        String targetFilter = target == null ? "" : " AND target_currency = ?";
        List<Object> args = new ArrayList<>(List.of(entityId));
        if (source != null) {
            args.add(source);
        }
        if (target != null) {
            args.add(target);
        }
        args.add(size + 1);
        args.add(page * size);
        List<PricingFxRate> rows = jdbc.query("SELECT * FROM pricing_fx_rate WHERE entity_id = ?"
                        + sourceFilter + targetFilter + " ORDER BY as_of DESC, source_currency, target_currency "
                        + "LIMIT ? OFFSET ?", FX_ROW, args.toArray());
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public void setShippingRule(Actor actor, long entityId, PricingChannel channel, String countryCode,
                                String currency, BigDecimal flatFee, BigDecimal perGram, BigDecimal freeOver,
                                String taxCategoryCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (channel == null) {
            throw new IllegalArgumentException("Shipping channel is required.");
        }
        String country = countryCode(countryCode);
        String normalizedCurrency = currency(currency);
        BigDecimal flat = nonNegative(flatFee, 2, "shipping flat fee");
        BigDecimal gramRate = nonNegative(perGram, 6, "shipping per-gram rate");
        BigDecimal threshold = freeOver == null ? null : nonNegative(freeOver, 2, "free-shipping threshold");
        long taxId = taxCategoryId(entityId, normalizeCode(taxCategoryCode, "tax category code"));
        jdbc.update("MERGE INTO pricing_shipping_rule "
                        + "(entity_id, channel, country_code, currency, flat_fee, per_gram, free_over, tax_category_id) "
                        + "KEY (entity_id, channel, country_code, currency) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, channel.name(), country, normalizedCurrency, flat, gramRate, threshold, taxId);
        audit(actor, "Pricing shipping estimate saved for " + channel + "/" + country + "/" + normalizedCurrency);
    }

    @Override
    public List<PricingShippingRule> shippingRules(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT s.*, t.code AS tax_category_code FROM pricing_shipping_rule s "
                        + "JOIN pricing_tax_category t ON t.entity_id = s.entity_id AND t.id = s.tax_category_id "
                        + "WHERE s.entity_id = ? ORDER BY s.channel, s.country_code, s.currency",
                SHIPPING_ROW, entityId));
    }

    @Override
    public PricingQuoteResult simulate(Actor actor, long entityId, PricingQuoteRequest request) {
        authorizeRead(actor, entityId);
        return calculateQuote(actor, entityId, request);
    }

    private PricingQuoteResult calculateQuote(Actor actor, long entityId, PricingQuoteRequest request) {
        if (request == null || request.lines() == null || request.lines().isEmpty() || request.lines().size() > 50
                || request.asOf() == null) {
            throw new IllegalArgumentException("A dated quote with one to fifty lines is required.");
        }
        PricingPriceBook book = requireBook(entityId, request.priceBookId(), false);
        if (book.status() != PricingStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active price books can be simulated.");
        }
        CrmAccount account = request.accountId() == null ? null
                : requireUnmergedAccount(actor, entityId, request.accountId());
        if (book.customerAccountId() != null
                && !Objects.equals(book.customerAccountId(), request.accountId())) {
            throw new IllegalArgumentException("This price book is restricted to its configured customer.");
        }
        String targetCurrency = currency(request.targetCurrency());
        String country = countryCode(request.countryCode());
        if (!book.currency().equals(currency(book.currency()))) {
            throw new IllegalStateException("Price book currency is invalid.");
        }
        BigDecimal fx = fxRate(entityId, book.currency(), targetCurrency, request.asOf());

        Set<Long> uniqueSkus = new HashSet<>();
        List<LineDraft> drafts = new ArrayList<>();
        for (PricingQuoteLineRequest line : request.lines()) {
            if (line == null || line.skuId() < 1 || !uniqueSkus.add(line.skuId())) {
                throw new IllegalArgumentException("Quote lines require distinct valid SKU identifiers.");
            }
            BigDecimal quantity = positive(line.quantity(), 6, "quote quantity");
            CatalogSku sku = requireSku(actor, entityId, line.skuId());
            if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
                throw new IllegalArgumentException("Only active catalog SKUs can be quoted.");
            }
            BookItemRow item = bookItem(entityId, book.id(), sku.id());
            if (item == null) {
                throw new IllegalArgumentException("SKU " + sku.sku() + " has no price in this book.");
            }
            List<String> trace = new ArrayList<>();
            BigDecimal baseUnit = contractUnitPrice(entityId, account, sku.id(), request.asOf());
            boolean contract = baseUnit != null;
            BigDecimal tierQuantity = null;
            BigDecimal effectiveUnit;
            if (contract) {
                effectiveUnit = baseUnit.setScale(2, RoundingMode.HALF_UP);
                trace.add("Account contract price overrides book price and volume tiers.");
            } else {
                TierRow tier = volumeTier(entityId, book.id(), sku.id(), quantity);
                if (tier == null) {
                    baseUnit = item.unitPrice();
                    trace.add("Book unit price selected; no quantity tier applies.");
                } else {
                    baseUnit = tier.unitPrice();
                    tierQuantity = tier.minimumQuantity();
                    trace.add("Volume tier at quantity " + tierQuantity.stripTrailingZeros().toPlainString()
                            + " selected inclusively.");
                }
                effectiveUnit = baseUnit.multiply(BigDecimal.ONE.add(book.markupPercent()
                        .divide(new BigDecimal("100"), 8, RoundingMode.HALF_UP)))
                        .setScale(2, RoundingMode.HALF_UP);
                if (book.markupPercent().signum() > 0) {
                    trace.add("Price-book markup " + book.markupPercent().toPlainString()
                            + "% applied and rounded to currency cents.");
                }
            }
            BigDecimal subtotal = effectiveUnit.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
            PromotionChoice promotion = promotionFor(entityId, sku.id(), request.asOf(), subtotal, quantity);
            if (promotion != null) {
                trace.add("Promotion " + promotion.promotion().code() + " selected by highest priority, "
                        + "then code ascending.");
            }
            drafts.add(new LineDraft(sku, quantity, baseUnit, effectiveUnit, tierQuantity, subtotal,
                    item.taxCategoryId(), item.taxCategoryCode(), promotion, trace));
        }

        PricingCoupon coupon = request.couponCode() == null || request.couponCode().isBlank()
                ? null : activeCoupon(entityId, request.couponCode(), request.asOf());
        if (coupon != null) {
            allocateCoupon(drafts, coupon);
        }

        List<PricingQuoteLine> lines = new ArrayList<>();
        BigDecimal subtotal = moneyZero();
        BigDecimal discount = moneyZero();
        BigDecimal merchandiseNet = moneyZero();
        BigDecimal merchandiseTax = moneyZero();
        BigDecimal merchandiseGross = moneyZero();
        BigDecimal targetSubtotal = moneyZero();
        BigDecimal targetDiscount = moneyZero();
        BigDecimal targetMerchandiseNet = moneyZero();
        BigDecimal targetMerchandiseTax = moneyZero();
        BigDecimal targetMerchandiseGross = moneyZero();
        for (LineDraft draft : drafts) {
            BigDecimal promoAmount = draft.promotion() == null ? moneyZero() : draft.promotionDiscount();
            BigDecimal couponAmount = draft.couponDiscount();
            boolean stacks = draft.promotion() != null && draft.promotion().promotion().stackable();
            BigDecimal appliedPromo;
            BigDecimal appliedCoupon;
            if (coupon == null) {
                appliedPromo = promoAmount;
                appliedCoupon = moneyZero();
            } else if (stacks) {
                appliedPromo = promoAmount;
                appliedCoupon = couponAmount;
                draft.trace().add("Coupon stacks because the selected promotion permits stacking.");
            } else if (promoAmount.compareTo(couponAmount) >= 0) {
                appliedPromo = promoAmount;
                appliedCoupon = moneyZero();
                if (couponAmount.signum() > 0) {
                    draft.trace().add(promoAmount.compareTo(couponAmount) == 0
                            ? "Non-stackable promotion and coupon discounts tied; promotion wins."
                            : "Non-stackable promotion excluded the smaller coupon discount.");
                }
            } else {
                appliedPromo = moneyZero();
                appliedCoupon = couponAmount;
                draft.trace().add("Coupon replaced the smaller non-stackable promotion discount.");
            }
            BigDecimal lineDiscount = appliedPromo.add(appliedCoupon).min(draft.subtotal())
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal discountedAmount = draft.subtotal().subtract(lineDiscount).setScale(2, RoundingMode.HALF_UP);
            PricingTaxRule tax = taxRuleFor(entityId, draft.taxCategoryId(), draft.taxCategoryCode(), request.asOf());
            if (tax == null) {
                throw new IllegalArgumentException("No tax rule is effective for " + draft.taxCategoryCode()
                        + " on " + request.asOf() + ".");
            }
            Amounts amounts = applyTax(discountedAmount, tax);
            draft.trace().add(tax.inclusive() ? "Tax is included in the discounted amount."
                    : "Tax is added to the discounted net amount.");
            PricingPromotion selectedPromotion = draft.promotion() == null ? null : draft.promotion().promotion();
            String appliedPromotionCode = appliedPromo.signum() == 0 || selectedPromotion == null
                    ? null : selectedPromotion.code();
            String appliedCouponCode = appliedCoupon.signum() == 0 || coupon == null ? null : coupon.code();
            BigDecimal targetNet = convert(amounts.net(), fx);
            BigDecimal targetTax = convert(amounts.tax(), fx);
            BigDecimal targetGross = convert(amounts.gross(), fx);
            lines.add(new PricingQuoteLine(draft.sku().id(), draft.sku().sku(), draft.sku().name(),
                    draft.quantity(), draft.baseUnitPrice(), draft.effectiveUnitPrice(), draft.subtotal(),
                    appliedPromo, appliedCoupon, lineDiscount, amounts.net(), amounts.tax(), amounts.gross(),
                    draft.taxCategoryCode(), tax.inclusive(), appliedPromotionCode, appliedCouponCode,
                    targetNet, targetTax, targetGross, draft.trace()));
            subtotal = subtotal.add(draft.subtotal());
            discount = discount.add(lineDiscount);
            merchandiseNet = merchandiseNet.add(amounts.net());
            merchandiseTax = merchandiseTax.add(amounts.tax());
            merchandiseGross = merchandiseGross.add(amounts.gross());
            targetSubtotal = targetSubtotal.add(convert(draft.subtotal(), fx));
            targetDiscount = targetDiscount.add(convert(lineDiscount, fx));
            targetMerchandiseNet = targetMerchandiseNet.add(targetNet);
            targetMerchandiseTax = targetMerchandiseTax.add(targetTax);
            targetMerchandiseGross = targetMerchandiseGross.add(targetGross);
        }

        PricingShippingRule shippingRule = shippingRule(entityId, book.channel(), country, book.currency());
        BigDecimal totalWeight = drafts.stream().map(line -> line.sku().weightGrams().multiply(line.quantity()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal merchandiseBeforeTax = merchandiseNet;
        BigDecimal shippingGross = shippingRule.freeOver() != null
                && merchandiseBeforeTax.compareTo(shippingRule.freeOver()) >= 0
                ? moneyZero()
                : shippingRule.flatFee().add(shippingRule.perGram().multiply(totalWeight))
                        .setScale(2, RoundingMode.HALF_UP);
        PricingTaxRule shippingTaxRule = taxRuleFor(entityId,
                taxCategoryId(entityId, normalizeCode(shippingRule.taxCategoryCode(), "tax category code")),
                shippingRule.taxCategoryCode(), request.asOf());
        if (shippingTaxRule == null) {
            throw new IllegalArgumentException("No shipping tax rule is effective on " + request.asOf() + ".");
        }
        Amounts shipping = applyTax(shippingGross, shippingTaxRule);
        BigDecimal targetShippingNet = convert(shipping.net(), fx);
        BigDecimal targetShippingTax = convert(shipping.tax(), fx);
        BigDecimal targetShippingGross = convert(shipping.gross(), fx);
        BigDecimal total = merchandiseGross.add(shipping.gross()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal targetTotal = targetMerchandiseGross.add(targetShippingGross).setScale(2, RoundingMode.HALF_UP);
        List<String> trace = new ArrayList<>();
        trace.add("Price book " + book.code() + " (" + book.channel() + ", " + book.currency() + ").");
        trace.add("Promotion precedence is priority descending, then code ascending; at most one automatic "
                + "promotion applies per line.");
        trace.add("Fixed coupon " + (coupon == null ? "not used" : coupon.code())
                + " is allocated proportionally after automatic promotion discounts, with the final cent "
                + "assigned to the last eligible line.");
        trace.add("Shipping estimate is fixed fee plus per-gram amount; free threshold uses discounted "
                + "merchandise net before tax.");
        trace.add("FX rate " + book.currency() + "/" + targetCurrency + " = " + fx.toPlainString()
                + " as of " + request.asOf() + "; each displayed amount is converted and rounded once to cents.");
        return new PricingQuoteResult(book.id(), book.currency(), targetCurrency, fx, request.asOf(), lines,
                subtotal, discount, merchandiseNet, merchandiseTax, merchandiseGross,
                shipping.net(), shipping.tax(), shipping.gross(), total,
                targetSubtotal, targetDiscount, targetMerchandiseNet, targetMerchandiseTax,
                targetMerchandiseGross, targetShippingNet, targetShippingTax, targetShippingGross,
                targetTotal, trace);
    }

    private void allocateCoupon(List<LineDraft> lines, PricingCoupon coupon) {
        List<LineDraft> eligible = lines.stream()
                .filter(line -> line.subtotal().subtract(line.promotionDiscount()).signum() > 0)
                .toList();
        BigDecimal remainingBase = eligible.stream()
                .map(line -> line.subtotal().subtract(line.promotionDiscount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (coupon.discountKind() == DiscountKind.PERCENT) {
            for (LineDraft line : eligible) {
                BigDecimal base = line.subtotal().subtract(line.promotionDiscount());
                line.couponDiscount(base.multiply(coupon.discountValue())
                        .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP).min(base));
            }
            return;
        }
        BigDecimal toAllocate = coupon.discountValue().setScale(2, RoundingMode.HALF_UP).min(remainingBase);
        BigDecimal allocated = moneyZero();
        for (int i = 0; i < eligible.size(); i++) {
            LineDraft line = eligible.get(i);
            BigDecimal base = line.subtotal().subtract(line.promotionDiscount());
            BigDecimal amount;
            if (i == eligible.size() - 1) {
                amount = toAllocate.subtract(allocated).max(BigDecimal.ZERO).min(base);
            } else {
                amount = toAllocate.multiply(base).divide(remainingBase, 2, RoundingMode.HALF_UP)
                        .min(base).min(toAllocate.subtract(allocated).max(BigDecimal.ZERO));
            }
            line.couponDiscount(amount);
            allocated = allocated.add(amount);
        }
    }

    private PromotionChoice promotionFor(long entityId, long skuId, LocalDate asOf,
                                         BigDecimal subtotal, BigDecimal quantity) {
        List<PricingPromotion> candidates = jdbc.query("SELECT * FROM pricing_promotion WHERE entity_id = ? "
                        + "AND status = 'ACTIVE' AND starts_on <= ? AND ends_on >= ? "
                        + "AND (sku_id IS NULL OR sku_id = ?) ORDER BY priority DESC, code, id",
                PROMOTION_ROW, entityId, asOf, asOf, skuId);
        if (candidates.isEmpty()) {
            return null;
        }
        PricingPromotion selected = candidates.getFirst();
        BigDecimal amount = discountAmount(selected.discountKind(), selected.discountValue(), subtotal, quantity);
        return new PromotionChoice(selected, amount);
    }

    private PricingCoupon activeCoupon(long entityId, String code, LocalDate asOf) {
        String normalizedCode = normalizeCode(code, "coupon code");
        PricingCoupon coupon = jdbc.query("SELECT * FROM pricing_coupon WHERE entity_id = ? AND code = ?",
                        COUPON_ROW, entityId, normalizedCode).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Coupon code was not found in this entity."));
        if (coupon.status() != PricingStatus.ACTIVE || asOf.isBefore(coupon.startsOn())
                || asOf.isAfter(coupon.endsOn())) {
            throw new IllegalArgumentException("Coupon is inactive or outside its effective dates.");
        }
        return coupon;
    }

    private PricingTaxRule taxRuleFor(long entityId, long categoryId, String categoryCode, LocalDate asOf) {
        return jdbc.query("SELECT r.*, c.code AS category_code FROM pricing_tax_rule r "
                        + "JOIN pricing_tax_category c ON c.entity_id = r.entity_id AND c.id = r.tax_category_id "
                        + "WHERE r.entity_id = ? AND r.tax_category_id = ? AND r.starts_on <= ? AND r.ends_on >= ?",
                TAX_ROW, entityId, categoryId, asOf, asOf).stream().findFirst().orElse(null);
    }

    private PricingShippingRule shippingRule(long entityId, PricingChannel channel, String country, String currency) {
        return jdbc.query("SELECT s.*, c.code AS tax_category_code FROM pricing_shipping_rule s "
                        + "JOIN pricing_tax_category c ON c.entity_id = s.entity_id AND c.id = s.tax_category_id "
                        + "WHERE s.entity_id = ? AND s.channel = ? AND s.country_code = ? AND s.currency = ?",
                SHIPPING_ROW, entityId, channel.name(), country, currency).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No shipping estimate matches this channel, "
                        + "destination and price-book currency."));
    }

    private BigDecimal fxRate(long entityId, String source, String target, LocalDate asOf) {
        if (source.equals(target)) {
            return BigDecimal.ONE;
        }
        return jdbc.query("SELECT rate FROM pricing_fx_rate WHERE entity_id = ? AND source_currency = ? "
                        + "AND target_currency = ? AND as_of <= ? ORDER BY as_of DESC LIMIT 1",
                (rs, row) -> rs.getBigDecimal(1), entityId, source, target, asOf).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No FX rate exists for " + source + "/" + target
                        + " on or before " + asOf + "."));
    }

    private BigDecimal contractUnitPrice(long entityId, CrmAccount account, long skuId, LocalDate asOf) {
        if (account == null) {
            return null;
        }
        return jdbc.query("SELECT unit_price FROM pricing_contract_price WHERE entity_id = ? AND account_id = ? "
                        + "AND sku_id = ? AND starts_on <= ? AND ends_on >= ? ORDER BY starts_on DESC LIMIT 1",
                (rs, row) -> rs.getBigDecimal(1), entityId, account.id(), skuId, asOf, asOf)
                .stream().findFirst().orElse(null);
    }

    private TierRow volumeTier(long entityId, long bookId, long skuId, BigDecimal quantity) {
        return jdbc.query("SELECT minimum_quantity, unit_price FROM pricing_volume_tier WHERE entity_id = ? "
                        + "AND price_book_id = ? AND sku_id = ? AND minimum_quantity <= ? "
                        + "ORDER BY minimum_quantity DESC LIMIT 1",
                (rs, row) -> new TierRow(rs.getBigDecimal("minimum_quantity"), rs.getBigDecimal("unit_price")),
                entityId, bookId, skuId, quantity).stream().findFirst().orElse(null);
    }

    private BookItemRow bookItem(long entityId, long bookId, long skuId) {
        return jdbc.query("SELECT i.unit_price, tc.id AS tax_category_id, tc.code AS tax_category_code "
                        + "FROM pricing_price_book_item i JOIN pricing_tax_category tc "
                        + "ON tc.entity_id = i.entity_id AND tc.id = i.tax_category_id "
                        + "WHERE i.entity_id = ? AND i.price_book_id = ? AND i.sku_id = ?",
                (rs, row) -> new BookItemRow(rs.getBigDecimal("unit_price"),
                        rs.getLong("tax_category_id"), rs.getString("tax_category_code")),
                entityId, bookId, skuId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("SKU has no price in this price book."));
    }

    private static BigDecimal discountAmount(DiscountKind kind, BigDecimal value,
                                             BigDecimal subtotal, BigDecimal quantity) {
        BigDecimal amount = kind == DiscountKind.PERCENT
                ? subtotal.multiply(value).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                : value.multiply(quantity).setScale(2, RoundingMode.HALF_UP);
        return amount.min(subtotal).setScale(2, RoundingMode.HALF_UP);
    }

    private static Amounts applyTax(BigDecimal amount, PricingTaxRule rule) {
        BigDecimal tax;
        BigDecimal net;
        BigDecimal gross;
        if (rule.inclusive()) {
            gross = amount.setScale(2, RoundingMode.HALF_UP);
            tax = gross.multiply(rule.ratePercent())
                    .divide(new BigDecimal("100").add(rule.ratePercent()), 2, RoundingMode.HALF_UP);
            net = gross.subtract(tax).setScale(2, RoundingMode.HALF_UP);
        } else {
            net = amount.setScale(2, RoundingMode.HALF_UP);
            tax = net.multiply(rule.ratePercent())
                    .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
            gross = net.add(tax).setScale(2, RoundingMode.HALF_UP);
        }
        return new Amounts(net, tax, gross);
    }

    private static BigDecimal convert(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal moneyZero() {
        return BigDecimal.ZERO.setScale(2);
    }

    private void changeStatus(Actor actor, long entityId, long id, PricingStatus target,
                              String table, String historyTable, String idColumn, String label) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (target == null) {
            throw new IllegalArgumentException("Pricing status is required.");
        }

        String oldStatus = jdbc.query("SELECT status FROM " + table
                        + " WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getString(1), entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException(label + " not found in this entity."));
        PricingStatus current = PricingStatus.valueOf(oldStatus);
        if (current == target) {
            return;
        }
        if (!statusTransitionAllowed(current, target)) {
            throw new IllegalArgumentException(label + " status transition is not allowed.");
        }
        if (target == PricingStatus.ACTIVE && table.equals("pricing_promotion")) {
            PricingPromotion promotion = jdbc.query("SELECT * FROM pricing_promotion WHERE entity_id = ? AND id = ?",
                            PROMOTION_ROW, entityId, id).getFirst();
            validateDiscount(promotion.discountKind(), promotion.discountValue());
        } else if (target == PricingStatus.ACTIVE && table.equals("pricing_coupon")) {
            PricingCoupon coupon = jdbc.query("SELECT * FROM pricing_coupon WHERE entity_id = ? AND id = ?",
                    COUPON_ROW, entityId, id).getFirst();
            validateDiscount(coupon.discountKind(), coupon.discountValue());
        }
        jdbc.update("UPDATE " + table + " SET status = ? WHERE entity_id = ? AND id = ?",
                target.name(), entityId, id);
        recordStatus(historyTable, idColumn, entityId, id, current, target, actor.id());
        audit(actor, "Pricing " + label + " status changed from " + current + " to " + target
                + " for entity " + entityId);
    }

    private void requirePricingRecord(long entityId, String table, long id, String label) {
        if (id < 1 || jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE entity_id = ? AND id = ?", Integer.class, entityId, id) == 0) {
            throw new IllegalArgumentException(label + " not found in this entity.");
        }
    }

    private ContractRow contractRow(long entityId, long id) {
        if (id < 1) {
            throw new IllegalArgumentException("Contract price not found in this entity.");
        }
        return jdbc.query("SELECT * FROM pricing_contract_price WHERE entity_id = ? AND id = ?",
                        (rs, row) -> mapContractRow(rs), entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Contract price not found in this entity."));
    }

    private PricingContractPrice contractSnapshot(Actor actor, long entityId, ContractRow row) {
        CrmAccount account = requireAccount(actor, entityId, row.accountId());
        CatalogSku sku = requireSku(actor, entityId, row.skuId());
        return new PricingContractPrice(row.id(), entityId, account.id(), account.reference(), account.name(),
                sku.id(), sku.sku(), sku.name(), row.unitPrice(), row.startsOn(), row.endsOn(),
                row.createdBy(), row.createdAt());
    }

    private static ContractRow mapContractRow(ResultSet rs) throws SQLException {
        return new ContractRow(rs.getLong("id"), rs.getLong("account_id"), rs.getLong("sku_id"),
                rs.getBigDecimal("unit_price"), rs.getDate("starts_on").toLocalDate(),
                rs.getDate("ends_on").toLocalDate(), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant());
    }

    private static void requireDraft(PricingStatus status, String message) {
        if (status != PricingStatus.DRAFT) {
            throw new IllegalArgumentException(message);
        }
    }

    private List<PricingStatusEvent> statusHistory(String table, String idColumn, long entityId, long id) {
        return List.copyOf(jdbc.query("SELECT from_status, to_status, changed_by, changed_at FROM "
                        + table + " WHERE entity_id = ? AND " + idColumn + " = ? ORDER BY revision",
                (rs, row) -> new PricingStatusEvent(rs.getString("from_status"), rs.getString("to_status"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()),
                entityId, id));
    }

    private void recordStatus(String table, String idColumn, long entityId, long id,
                              PricingStatus from, PricingStatus to, String actorId) {
        Integer revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 FROM " + table
                + " WHERE entity_id = ? AND " + idColumn + " = ?", Integer.class, entityId, id);
        jdbc.update("INSERT INTO " + table + " (entity_id, " + idColumn
                        + ", revision, from_status, to_status, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, id, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private PricingPriceBook requireBook(long entityId, long id, boolean lock) {
        return bookQuery(entityId, id, lock).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Price book not found in this entity."));
    }

    private PricingPriceBook lockBook(long entityId, long id) {
        return requireBook(entityId, id, true);
    }

    private List<PricingPriceBook> bookQuery(long entityId, long id, boolean lock) {
        return jdbc.query("SELECT * FROM pricing_price_book WHERE entity_id = ? AND id = ?"
                        + (lock ? " FOR UPDATE" : ""), BOOK_ROW, entityId, id);
    }

    private long taxCategoryId(long entityId, String code) {
        return jdbc.query("SELECT id FROM pricing_tax_category WHERE entity_id = ? AND code = ?",
                        (rs, row) -> rs.getLong(1), entityId, code).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Tax category not found in this entity."));
    }

    private CatalogSku requireSku(Actor actor, long entityId, long skuId) {
        if (skuId < 1) {
            throw new IllegalArgumentException("Invalid catalog SKU identifier.");
        }
        return catalog.sku(actor, entityId, skuId);
    }

    private CrmAccount requireAccount(Actor actor, long entityId, long accountId) {
        if (accountId < 1) {
            throw new IllegalArgumentException("Invalid CRM account identifier.");
        }
        return crm.account(actor, entityId, accountId);
    }

    private CrmAccount requireUnmergedAccount(Actor actor, long entityId, long accountId) {
        CrmAccount account = requireAccount(actor, entityId, accountId);
        if (account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("Merged CRM accounts cannot receive pricing.");
        }
        return account;
    }

    private long insertId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        Object keyValue = keyHolder.getKeyList().stream().findFirst().map(keys -> keys.get("ID")).orElse(null);
        if (!(keyValue instanceof Number key)) {
            throw new IllegalStateException("The database did not return a generated pricing identifier.");
        }
        return key.longValue();
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change pricing records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private static BigDecimal positive(BigDecimal value, int scale, String label) {
        BigDecimal normalized = nonNegative(value, scale, label);
        if (normalized.signum() <= 0) {
            throw new IllegalArgumentException(label + " must be positive.");
        }
        return normalized;
    }

    private static BigDecimal nonNegative(BigDecimal value, int scale, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must not be negative or missing.");
        }
        try {
            BigDecimal normalized = value.setScale(scale, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new IllegalArgumentException(label + " exceeds supported precision.");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " has too many decimal places.", ex);
        }
    }

    private static BigDecimal percent(BigDecimal value, BigDecimal maximum, String label) {
        BigDecimal normalized = nonNegative(value, 4, label);
        if (normalized.compareTo(maximum) > 0) {
            throw new IllegalArgumentException(label + " exceeds " + maximum.toPlainString() + "%.");
        }
        return normalized;
    }

    private static void validateDiscount(DiscountKind kind, BigDecimal value) {
        if (kind == null) {
            throw new IllegalArgumentException("Discount type is required.");
        }
        BigDecimal normalized = positive(value, 4, "discount value");
        if (kind == DiscountKind.PERCENT && normalized.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("Percentage discounts cannot exceed 100%.");
        }
    }

    private static void validateDateRange(LocalDate startsOn, LocalDate endsOn, String label) {
        if (startsOn == null || endsOn == null || startsOn.isAfter(endsOn)) {
            throw new IllegalArgumentException("Invalid " + label + " date range.");
        }
    }

    private static String normalizeCode(String value, String label) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String requiredText(String value, int maximum, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String currency(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CURRENCIES.contains(normalized)) {
            throw new IllegalArgumentException("Currency must be EUR, GBP or USD.");
        }
        return normalized;
    }

    private static String countryCode(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (normalized.length() != 2 || !java.util.Arrays.asList(Locale.getISOCountries()).contains(normalized)) {
            throw new IllegalArgumentException("Country must be a supported ISO alpha-2 code.");
        }
        return normalized;
    }

    private static void validateSearch(String text, int page, int size) {
        if (text == null || text.length() > 100) {
            throw new IllegalArgumentException("Invalid pricing search text.");
        }
        validatePage(page, size);
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid pricing search page.");
        }
    }

    private static <T> PricingPage<T> page(List<T> rows, int page, int size) {
        boolean hasNext = rows.size() > size && page < 1000;
        return new PricingPage<>(hasNext ? rows.subList(0, size) : rows, hasNext);
    }

    private static boolean statusTransitionAllowed(PricingStatus from, PricingStatus to) {
        return (from == PricingStatus.DRAFT
                && (to == PricingStatus.ACTIVE || to == PricingStatus.CLOSED))
                || (from == PricingStatus.ACTIVE && to == PricingStatus.CLOSED);
    }

    private record BookItemRow(BigDecimal unitPrice, long taxCategoryId, String taxCategoryCode) {}
    private record TierRow(BigDecimal minimumQuantity, BigDecimal unitPrice) {}
    private record PromotionChoice(PricingPromotion promotion, BigDecimal discount) {}
    private record Amounts(BigDecimal net, BigDecimal tax, BigDecimal gross) {}
    private record ContractRow(long id, long accountId, long skuId, BigDecimal unitPrice,
                               LocalDate startsOn, LocalDate endsOn, String createdBy, Instant createdAt) {}

    private static final class LineDraft {
        private final CatalogSku sku;
        private final BigDecimal quantity;
        private final BigDecimal baseUnitPrice;
        private final BigDecimal effectiveUnitPrice;
        private final BigDecimal tierQuantity;
        private final BigDecimal subtotal;
        private final long taxCategoryId;
        private final String taxCategoryCode;
        private final PromotionChoice promotion;
        private final List<String> trace;
        private BigDecimal couponDiscount = moneyZero();

        private LineDraft(CatalogSku sku, BigDecimal quantity, BigDecimal baseUnitPrice,
                          BigDecimal effectiveUnitPrice, BigDecimal tierQuantity, BigDecimal subtotal,
                          long taxCategoryId, String taxCategoryCode,
                          PromotionChoice promotion, List<String> trace) {
            this.sku = sku;
            this.quantity = quantity;
            this.baseUnitPrice = baseUnitPrice;
            this.effectiveUnitPrice = effectiveUnitPrice;
            this.tierQuantity = tierQuantity;
            this.subtotal = subtotal;
            this.taxCategoryId = taxCategoryId;
            this.taxCategoryCode = taxCategoryCode;
            this.promotion = promotion;
            this.trace = trace;
        }

        private CatalogSku sku() { return sku; }
        private BigDecimal quantity() { return quantity; }
        private BigDecimal baseUnitPrice() { return baseUnitPrice; }
        private BigDecimal effectiveUnitPrice() { return effectiveUnitPrice; }
        private BigDecimal tierQuantity() { return tierQuantity; }
        private BigDecimal subtotal() { return subtotal; }
        private long taxCategoryId() { return taxCategoryId; }
        private String taxCategoryCode() { return taxCategoryCode; }
        private PromotionChoice promotion() { return promotion; }
        private List<String> trace() { return trace; }
        private BigDecimal couponDiscount() { return couponDiscount; }
        private void couponDiscount(BigDecimal amount) { couponDiscount = amount; }
        private BigDecimal promotionDiscount() { return promotion == null ? moneyZero() : promotion.discount(); }
    }
}
