// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.pricing.api.PricingQuoteResult;

/** Public entity-scoped catalog, cart, wish-list and simulated checkout operations. */
public interface StorefrontService {
    /**
     * Searches active SKUs published to the B2C channel with bounded paging.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal Catalog search text
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return matching items with a non-reserving stock snapshot
     */
    StorefrontProductPage searchProducts(Actor actor, long entityId, String text, int page, int size);

    /**
     * Searches active SKUs published to B2C with optional exact family and category facets.
     * Facets are applied by Catalog before pagination; blank values do not filter.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal Catalog search text
     * @param familyCode optional family facet
     * @param categoryCode optional category facet
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return matching items with a non-reserving stock snapshot
     */
    StorefrontProductPage searchProducts(Actor actor, long entityId, String text,
                                          String familyCode, String categoryCode, int page, int size);

    /**
     * Reads one item only if it is active and published to B2C.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param skuId Catalog SKU identifier
     * @return current Catalog details and non-reserving stock snapshot
     */
    StorefrontItem product(Actor actor, long entityId, long skuId);

    /**
     * Reads the current persona's entity-scoped cart.
     * @param actor local persona
     * @param entityId owning legal entity
     * @return current cart and informational stock snapshots
     */
    StorefrontCart cart(Actor actor, long entityId);

    /**
     * Sets an active B2C SKU quantity in the persona's cart.
     * Mutations are administrator-only because local demo roles have no shopper role.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param skuId active B2C SKU identifier
     * @param quantity positive quantity up to 999.999 in the SKU's stock unit
     */
    void setCartQuantity(Actor actor, long entityId, long skuId, BigDecimal quantity);

    /**
     * Removes one line from the persona's cart.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param skuId Catalog SKU identifier
     */
    void removeCartLine(Actor actor, long entityId, long skuId);

    /**
     * Lists the current persona's entity-scoped wish-list items.
     * @param actor local persona
     * @param entityId owning legal entity
     * @return wish-list products in stable SKU order
     */
    List<StorefrontItem> wishlist(Actor actor, long entityId);

    /**
     * Adds an active B2C SKU to the persona's wish list idempotently.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param skuId active B2C SKU identifier
     */
    void addToWishlist(Actor actor, long entityId, long skuId);

    /**
     * Removes a SKU from the persona's wish list.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param skuId Catalog SKU identifier
     */
    void removeFromWishlist(Actor actor, long entityId, long skuId);

    /**
     * Calculates an authoritative current quote for the entire cart. Each call reads current cart quantities and
     * delegates pricing rules to Pricing; it does not reuse a prior quote or trust client-supplied amounts.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param accountId optional same-entity CRM customer
     * @param priceBookId active B2C Pricing book
     * @param couponCode optional Pricing coupon
     * @param targetCurrency ISO target currency
     * @param countryCode two-letter destination country
     * @param asOf calculation date
     * @return Pricing's line-level promotion, coupon, tax, shipping and FX snapshot
     */
    PricingQuoteResult previewCart(Actor actor, long entityId, Long accountId, long priceBookId,
                                   String couponCode, String targetCurrency, String countryCode,
                                   LocalDate asOf);

    /**
     * Recalculates current prices and rechecks Inventory availability before recording an idempotent simulated
     * payment outcome against the current cart. Insufficient stock leaves no checkout snapshot or audit event.
     * Approved outcomes remain pending Workflow; neither outcome posts payment, creates a Sales order
     * or reserves stock, and the availability check is not a reservation.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param requestKey stable checkout idempotency key
     * @param accountId optional same-entity CRM customer
     * @param priceBookId active B2C Pricing book
     * @param couponCode optional Pricing coupon
     * @param targetCurrency ISO target currency
     * @param countryCode destination country
     * @param asOf calculation date
     * @param outcome selected local simulation result
     * @return the immutable checkout snapshot, including on an exact retry
     */
    StorefrontCheckout simulateCheckout(Actor actor, long entityId, String requestKey, Long accountId,
                                        long priceBookId, String couponCode, String targetCurrency,
                                        String countryCode, LocalDate asOf, StorefrontPaymentOutcome outcome);

    /**
     * Records the complete immutable financial source for an account checkout. The source captures current
     * same-entity address revisions, Pricing evidence and the entity's functional currency; it does not create
     * a Sales order, payment or inventory reservation. Only the local {@code STANDARD_DELIVERY} estimate option is
     * currently supported. Exact retries return the original source; changed inputs with the same key fail.
     * @param actor administrator
     * @param entityId owning legal entity
     * @param requestKey stable checkout idempotency key scoped to entity and persona
     * @param request customer, address, price, currency and shipping-option selection
     * @param outcome selected local simulation result
     * @return the complete immutable source snapshot, including on an exact retry
     * @throws IllegalArgumentException if the request, customer, address, currency, shipping option, quote,
     *         availability or retry payload is invalid
     * @throws SecurityException if the actor cannot mutate Storefront state in this entity
     */
    StorefrontCheckoutSource simulateCheckout(Actor actor, long entityId, String requestKey,
                                              StorefrontCheckoutRequest request,
                                              StorefrontPaymentOutcome outcome);

    /**
     * Reads a complete supported source only for the entity and original persona that created it. Legacy
     * simulations remain available through checkout history but are not reconstructed or returned as sources.
     * The caller must still reject {@code DECLINED}; this query does not make an attempt eligible for consumption.
     * @param actor original local persona with access to the entity
     * @param entityId owning legal entity
     * @param checkoutId entity-scoped checkout identity
     * @return complete persisted source snapshot
     * @throws IllegalArgumentException if the checkout is not owned by this persona/entity or lacks a supported
     *         complete source snapshot
     * @throws SecurityException if the actor has no access to the entity
     */
    StorefrontCheckoutSource checkoutSource(Actor actor, long entityId, long checkoutId);

    /**
     * Searches the current persona's checkout history.
     * @param actor local persona
     * @param entityId owning legal entity
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return newest checkouts first
     */
    StorefrontCheckoutPage searchCheckouts(Actor actor, long entityId, int page, int size);

    /**
     * Restores a prior approved B2B checkout snapshot to the same persona's cart.
     * This rebuilds a basket only; it does not create a Sales order.
     * @param actor administrator who owns the prior checkout
     * @param entityId owning legal entity
     * @param checkoutId prior checkout identifier
     */
    void rebuildCartFromCheckout(Actor actor, long entityId, long checkoutId);
}
