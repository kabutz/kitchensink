// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.web;

import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.Notification;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.storefront.api.StorefrontPaymentOutcome;
import org.kitchensink.erp.storefront.api.StorefrontService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;
import java.time.Clock;
import java.time.LocalDate;

/** Renders the public-looking local catalog, basket, checkout simulation and history. */
@Controller
public class StorefrontController {
    private final StorefrontService storefront;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final Clock clock;

    /**
     * Creates the Storefront controller.
     * @param storefront cart and checkout use cases
     * @param platform local persona and entity context
     * @param catalog family and category facets
     * @param pricing active B2C price-book choices
     * @param clock deterministic date source
     */
    public StorefrontController(StorefrontService storefront, PlatformService platform, CatalogService catalog,
                                PricingService pricing,
                                @Qualifier("storefrontClock") Clock clock) {
        this.storefront = storefront;
        this.platform = platform;
        this.catalog = catalog;
        this.pricing = pricing;
        this.clock = clock;
    }

    /**
     * Displays a searchable catalog with current cart and wish list.
     * @param text literal catalog search
     * @param familyCode optional exact family facet
     * @param categoryCode optional exact category facet
     * @param page zero-based page index
     * @param session local demo session
     * @param model rendered page model
     * @return storefront catalog
     */
    @GetMapping("/storefront")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(defaultValue = "") String familyCode,
                       @RequestParam(defaultValue = "") String categoryCode,
                       @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            var products = storefront.searchProducts(actor, entityId, text, familyCode, categoryCode, page, size);
            addShellModel(actor, entityId, model);
            model.addAttribute("entityId", entityId);
            model.addAttribute("text", text);
            model.addAttribute("familyCode", familyCode);
            model.addAttribute("categoryCode", categoryCode);
            model.addAttribute("page", page);
            model.addAttribute("products", products);
            model.addAttribute("families", catalog.searchFamilies(actor, entityId, "", 0, 100).entries());
            model.addAttribute("categories", catalog.categories(actor, entityId));
            model.addAttribute("cart", storefront.cart(actor, entityId));
            model.addAttribute("wishlist", storefront.wishlist(actor, entityId));
            model.addAttribute("priceBooks", pricing.searchPriceBooks(actor, entityId, "",
                    PricingChannel.B2C, PricingStatus.ACTIVE, 0, size).entries());
            model.addAttribute("currency", platform.legalEntity(actor, entityId).currency());
            model.addAttribute("asOf", LocalDate.now(clock));
            model.addAttribute("checkouts", storefront.searchCheckouts(actor, entityId, 0, size));
            return "storefront/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /**
     * Displays one item that is active and published on the B2C channel.
     * @param skuId Catalog SKU identifier
     * @param session local demo session
     * @param model rendered page model
     * @return product details
     */
    @GetMapping("/storefront/products/{skuId}")
    public String product(@PathVariable long skuId, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            addShellModel(actor, entityId, model);
            model.addAttribute("item", storefront.product(actor, entityId, skuId));
            return "storefront/product";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /**
     * Displays Pricing's current server-side cart quote.
     * @param accountId optional same-entity customer
     * @param priceBookId active B2C price book
     * @param couponCode optional active coupon
     * @param targetCurrency ISO target currency
     * @param countryCode destination country
     * @param session local demo session
     * @param model rendered page model
     * @return checkout quote page
     */
    @GetMapping("/storefront/checkout")
    public String checkout(@RequestParam(required = false) Long accountId,
                            @RequestParam long priceBookId,
                            @RequestParam(defaultValue = "") String couponCode,
                            @RequestParam(defaultValue = "") String targetCurrency,
                            @RequestParam String countryCode, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            String currency = targetCurrency.isBlank()
                    ? platform.legalEntity(actor, entityId).currency() : targetCurrency;
            var quote = storefront.previewCart(actor, entityId, accountId, priceBookId, couponCode,
                    currency, countryCode, LocalDate.now(clock));
            addShellModel(actor, entityId, model);
            model.addAttribute("quote", quote);
            model.addAttribute("accountId", accountId);
            model.addAttribute("priceBookId", priceBookId);
            model.addAttribute("couponCode", couponCode);
            model.addAttribute("countryCode", countryCode);
            model.addAttribute("asOf", LocalDate.now(clock));
            model.addAttribute("outcomes", StorefrontPaymentOutcome.values());
            return "storefront/checkout";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /**
     * Persists an idempotent payment simulation, never a real payment.
     * @param requestKey stable retry key
     * @param accountId optional B2B customer
     * @param priceBookId active B2C price book
     * @param couponCode optional coupon
     * @param targetCurrency target currency
     * @param countryCode destination country
     * @param outcome selected local outcome
     * @param session local demo session
     * @param redirect flash-message target
     * @return redirect to checkout history
     */
    @PostMapping("/storefront/checkout/simulate")
    public String simulateCheckout(@RequestParam String requestKey,
                                   @RequestParam(required = false) Long accountId,
                                   @RequestParam long priceBookId,
                                   @RequestParam(defaultValue = "") String couponCode,
                                   @RequestParam String targetCurrency,
                                   @RequestParam String countryCode,
                                   @RequestParam StorefrontPaymentOutcome outcome,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            var checkout = storefront.simulateCheckout(actor, entityId(session), requestKey, accountId,
                    priceBookId, couponCode, targetCurrency, countryCode, LocalDate.now(clock), outcome);
            redirect.addFlashAttribute("message", checkout.paymentMessage());
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/storefront/orders";
    }

    /**
     * Displays the current persona's persisted checkout simulations.
     * @param page zero-based page
     * @param session local demo session
     * @param model rendered page model
     * @return checkout history
     */
    @GetMapping("/storefront/orders")
    public String orders(@RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            addShellModel(actor, entityId, model);
            model.addAttribute("page", page);
            model.addAttribute("checkouts", storefront.searchCheckouts(actor, entityId, page, size));
            return "storefront/orders";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Sets a cart quantity.
     * @param skuId Catalog SKU identifier
     * @param quantity positive quantity
     * @param session local demo session
     * @param redirect flash-message target
     * @return catalog redirect
     */
    @PostMapping("/storefront/cart")
    public String setCartQuantity(@RequestParam long skuId, @RequestParam java.math.BigDecimal quantity,
                                  HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Cart quantity saved.",
                actor -> storefront.setCartQuantity(actor, entityId(session), skuId, quantity));
    }

    /** Removes a cart line.
     * @param skuId Catalog SKU identifier
     * @param session local demo session
     * @param redirect flash-message target
     * @return catalog redirect
     */
    @PostMapping("/storefront/cart/remove")
    public String removeCartLine(@RequestParam long skuId, HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Cart line removed.",
                actor -> storefront.removeCartLine(actor, entityId(session), skuId));
    }

    /** Adds a product to the wish list.
     * @param skuId Catalog SKU identifier
     * @param session local demo session
     * @param redirect flash-message target
     * @return catalog redirect
     */
    @PostMapping("/storefront/wishlist")
    public String addToWishlist(@RequestParam long skuId, HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Wish-list item saved.",
                actor -> storefront.addToWishlist(actor, entityId(session), skuId));
    }

    /** Removes a product from the wish list.
     * @param skuId Catalog SKU identifier
     * @param session local demo session
     * @param redirect flash-message target
     * @return catalog redirect
     */
    @PostMapping("/storefront/wishlist/remove")
    public String removeFromWishlist(@RequestParam long skuId, HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Wish-list item removed.",
                actor -> storefront.removeFromWishlist(actor, entityId(session), skuId));
    }

    /** Rebuilds the cart from a previously approved B2B checkout snapshot.
     * @param checkoutId prior checkout
     * @param session local demo session
     * @param redirect flash-message target
     * @return catalog redirect
     */
    @PostMapping("/storefront/reorder")
    public String reorder(@RequestParam long checkoutId, HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Basket rebuilt from the prior B2B checkout.",
                actor -> storefront.rebuildCartFromCheckout(actor, entityId(session), checkoutId));
    }

    private String perform(HttpSession session, RedirectAttributes redirect, String success, ActorCommand command) {
        try {
            command.run(actor(session));
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/storefront";
    }

    private Actor actor(HttpSession session) {
        Object persona = session.getAttribute("persona");
        return platform.localActor(persona instanceof String id ? id : "viewer");
    }

    private long entityId(HttpSession session) {
        Object entity = session.getAttribute("entityId");
        return entity instanceof Long id ? id : 1L;
    }

    private void addShellModel(Actor actor, long entityId, Model model) {
        LegalEntity selectedEntity = platform.legalEntity(actor, entityId);
        List<LegalEntity> entities = new ArrayList<>(platform.searchLegalEntities(actor, "", 0, 10).entries());
        if (entities.stream().noneMatch(entity -> entity.id() == selectedEntity.id())) {
            entities.add(selectedEntity);
        }
        String actorId = actor.id();
        List<LocalPersona> personaChoices = new ArrayList<>(platform.searchSelectablePersonas("", 0, 10).entries());
        if (personaChoices.stream().noneMatch(persona -> persona.id().equals(actorId))) {
            personaChoices.add(platform.selectablePersona(actorId));
        }
        List<Notification> notifications = platform.inbox(actor, entityId);
        model.addAttribute("actor", actor);
        model.addAttribute("currentPersona", platform.selectablePersona(actorId));
        model.addAttribute("selectedEntity", selectedEntity);
        model.addAttribute("entities", List.copyOf(entities));
        model.addAttribute("personaChoices", List.copyOf(personaChoices));
        model.addAttribute("unreadCount", notifications.stream()
                .filter(notification -> notification.readAt() == null).count());
    }

    @FunctionalInterface
    private interface ActorCommand {
        void run(Actor actor);
    }
}
