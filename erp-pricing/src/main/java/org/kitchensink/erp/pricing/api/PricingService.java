// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped price configuration and deterministic, non-posting quote simulation. */
public interface PricingService {
    /** Creates an audited draft price book; a customer scope must belong to the same entity. */
    long createPriceBook(Actor actor, long entityId, String code, String name, PricingChannel channel,
                         String currency, Long customerAccountId, BigDecimal markupPercent);

    /** Creates or replaces a SKU's draft book price and its tax category. */
    void setBookItem(Actor actor, long entityId, long priceBookId, long skuId,
                     BigDecimal unitPrice, String taxCategoryCode);

    /** Creates an inclusive minimum-quantity tier for a draft book item. */
    void setVolumeTier(Actor actor, long entityId, long priceBookId, long skuId,
                       BigDecimal minimumQuantity, BigDecimal unitPrice);

    /** Reads book items and their volume tiers in stable SKU/quantity order. */
    List<PricingBookItem> bookItems(Actor actor, long entityId, long priceBookId);

    /** Searches price books by literal code/name with bounded pagination. */
    PricingPage<PricingPriceBook> searchPriceBooks(Actor actor, long entityId, String text,
                                                    PricingChannel channel, PricingStatus status,
                                                    int page, int size);

    /** Reads one price book scoped to an entity. */
    PricingPriceBook priceBook(Actor actor, long entityId, long priceBookId);

    /** Changes a book state; only a non-empty draft can activate and closed is terminal. */
    void changePriceBookStatus(Actor actor, long entityId, long priceBookId, PricingStatus status);

    /** Reads immutable book state changes oldest first. */
    List<PricingStatusEvent> priceBookHistory(Actor actor, long entityId, long priceBookId);

    /** Creates an automatic SKU-specific or global promotion in DRAFT. */
    long createPromotion(Actor actor, long entityId, String code, String name, Long skuId,
                         DiscountKind kind, BigDecimal value, int priority, boolean stackable,
                         LocalDate startsOn, LocalDate endsOn);

    /** Changes a promotion lifecycle using DRAFT→ACTIVE/CLOSED and ACTIVE→CLOSED. */
    void changePromotionStatus(Actor actor, long entityId, long promotionId, PricingStatus status);

    /** Reads immutable promotion lifecycle changes oldest first. */
    List<PricingStatusEvent> promotionHistory(Actor actor, long entityId, long promotionId);

    /** Searches promotions by literal code/name and optional state. */
    PricingPage<PricingPromotion> searchPromotions(Actor actor, long entityId, String text,
                                                    PricingStatus status, int page, int size);

    /** Creates a dated draft coupon; fixed coupon value is allocated proportionally across matching lines. */
    long createCoupon(Actor actor, long entityId, String code, String name, DiscountKind kind,
                      BigDecimal value, LocalDate startsOn, LocalDate endsOn);

    /** Changes a coupon lifecycle using DRAFT→ACTIVE/CLOSED and ACTIVE→CLOSED. */
    void changeCouponStatus(Actor actor, long entityId, long couponId, PricingStatus status);

    /** Reads immutable coupon lifecycle changes oldest first. */
    List<PricingStatusEvent> couponHistory(Actor actor, long entityId, long couponId);

    /** Searches coupons by literal code/name and optional state. */
    PricingPage<PricingCoupon> searchCoupons(Actor actor, long entityId, String text,
                                              PricingStatus status, int page, int size);

    /** Creates an immutable account/SKU/date-range contract price. */
    long createContractPrice(Actor actor, long entityId, long accountId, long skuId,
                             BigDecimal unitPrice, LocalDate startsOn, LocalDate endsOn);

    /** Reads a contract price for an account/SKU and date, or null if none matches. */
    BigDecimal contractPrice(Actor actor, long entityId, long accountId, long skuId, LocalDate asOf);

    /** Reads one immutable contract-price record with CRM and Catalog public-API snapshots. */
    PricingContractPrice contractPriceRecord(Actor actor, long entityId, long contractPriceId);

    /** Searches contract-price history by optional account and SKU IDs with bounded pagination. */
    PricingPage<PricingContractPrice> searchContractPrices(Actor actor, long entityId, Long accountId,
                                                            Long skuId, int page, int size);

    /** Creates a tax category code used by book items and shipping rules. */
    long createTaxCategory(Actor actor, long entityId, String code, String name);

    /** Lists tax categories in stable code order. */
    List<PricingTaxCategory> taxCategories(Actor actor, long entityId);

    /** Adds a dated inclusive or exclusive percentage tax rule. Overlapping periods are rejected. */
    long createTaxRule(Actor actor, long entityId, String categoryCode, BigDecimal ratePercent,
                       boolean inclusive, LocalDate startsOn, LocalDate endsOn);

    /** Reads the rule effective for a category and date, or null if no rule matches. */
    PricingTaxRule taxRule(Actor actor, long entityId, String categoryCode, LocalDate asOf);

    /** Searches tax rules by optional category code with bounded paging. */
    PricingPage<PricingTaxRule> searchTaxRules(Actor actor, long entityId, String categoryCode,
                                               int page, int size);

    /**
     * Records a positive, explicit FX observation for a distinct supported source-to-target currency pair.
     * Each entity/pair/date key is unique; a duplicate replay is rejected without replacing the stored rate.
     * The entity functional currency need not be either currency in the pair.
     *
     * @param actor administrator recording the rate
     * @param entityId owning entity
     * @param sourceCurrency supported source ISO code (EUR, GBP or USD)
     * @param targetCurrency supported target ISO code, distinct from the source
     * @param asOf effective date of the observation
     * @param rate positive multiplier with at most eight decimal places
     * @return persisted FX observation identifier
     * @throws IllegalArgumentException for an invalid entity, pair, date or rate, or a duplicate pair/date
     * @throws SecurityException if the actor is not an administrator
     */
    long setFxRate(Actor actor, long entityId, String sourceCurrency, String targetCurrency,
                   LocalDate asOf, BigDecimal rate);

    /** Searches exchange-rate observations by optional currency pair and bounded paging. */
    PricingPage<PricingFxRate> searchFxRates(Actor actor, long entityId, String sourceCurrency,
                                              String targetCurrency, int page, int size);

    /** Creates or replaces a local shipping estimate for channel, destination and currency. */
    void setShippingRule(Actor actor, long entityId, PricingChannel channel, String countryCode,
                         String currency, BigDecimal flatFee, BigDecimal perGram, BigDecimal freeOver,
                         String taxCategoryCode);

    /** Searches configured shipping estimates for an entity. */
    List<PricingShippingRule> shippingRules(Actor actor, long entityId);

    /**
     * Simulates item prices, promotions, coupon allocation, tax, shipping and optional FX conversion.
     * Promotion and coupon date ranges include both endpoints; a supplied coupon outside its active range is rejected.
     * At most one matching automatic promotion applies per line, ordered by priority descending, then code and ID ascending.
     * For non-stackable discounts, the larger line discount wins and ties favor the promotion.
     * Does not persist a quote, reserve inventory, or post a financial event.
     */
    PricingQuoteResult simulate(Actor actor, long entityId, PricingQuoteRequest request);
}
