// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.DiscountKind;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingCoupon;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingQuoteLineRequest;
import org.kitchensink.erp.pricing.api.PricingQuoteRequest;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatusEvent;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Renders price-book, promotion, tax, FX and quote-simulation workflows. */
@Controller
public class PricingController {
    private final PricingService pricing;
    private final PlatformService platform;

    /**
     * Creates local pricing routes.
     * @param pricing public pricing use cases
     * @param platform local persona and entity authorization
     */
    public PricingController(PricingService pricing, PlatformService platform) {
        this.pricing = pricing;
        this.platform = platform;
    }

    /** Lists pricing configuration and presents the price book editor. */
    @GetMapping("/pricing")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) PricingChannel channel,
                       @RequestParam(required = false) PricingStatus status,
                       @RequestParam(defaultValue = "") String promotionText,
                       @RequestParam(required = false) PricingStatus promotionStatus,
                       @RequestParam(defaultValue = "") String couponText,
                       @RequestParam(required = false) PricingStatus couponStatus,
                       @RequestParam(defaultValue = "") String taxCategoryCode,
                       @RequestParam(defaultValue = "") String fxSource,
                       @RequestParam(defaultValue = "") String fxTarget,
                       @RequestParam(required = false) Long contractAccountId,
                       @RequestParam(required = false) Long contractSkuId,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "0") int promotionPage,
                       @RequestParam(defaultValue = "0") int couponPage,
                       @RequestParam(defaultValue = "0") int taxPage,
                       @RequestParam(defaultValue = "0") int fxPage,
                       @RequestParam(defaultValue = "0") int contractPage,
                       HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("channel", channel);
            model.addAttribute("status", status);
            model.addAttribute("promotionText", promotionText);
            model.addAttribute("promotionStatus", promotionStatus);
            model.addAttribute("couponText", couponText);
            model.addAttribute("couponStatus", couponStatus);
            model.addAttribute("taxCategoryCode", taxCategoryCode);
            model.addAttribute("fxSource", fxSource);
            model.addAttribute("fxTarget", fxTarget);
            model.addAttribute("contractAccountId", contractAccountId);
            model.addAttribute("contractSkuId", contractSkuId);
            model.addAttribute("channels", PricingChannel.values());
            model.addAttribute("statuses", PricingStatus.values());
            model.addAttribute("discountKinds", DiscountKind.values());
            model.addAttribute("books", pricing.searchPriceBooks(actor, entityId, text, channel, status, page, 20));
            model.addAttribute("promotions",
                    pricing.searchPromotions(actor, entityId, promotionText, promotionStatus, promotionPage, 20));
            model.addAttribute("coupons",
                    pricing.searchCoupons(actor, entityId, couponText, couponStatus, couponPage, 20));
            model.addAttribute("taxCategories", pricing.taxCategories(actor, entityId));
            model.addAttribute("taxRules",
                    pricing.searchTaxRules(actor, entityId, taxCategoryCode, taxPage, 20));
            model.addAttribute("fxRates",
                    pricing.searchFxRates(actor, entityId, fxSource, fxTarget, fxPage, 20));
            model.addAttribute("shippingRules", pricing.shippingRules(actor, entityId));
            model.addAttribute("contractPrices", pricing.searchContractPrices(actor, entityId,
                    contractAccountId, contractSkuId, contractPage, 20));
            model.addAttribute("page", page);
            model.addAttribute("promotionPage", promotionPage);
            model.addAttribute("couponPage", couponPage);
            model.addAttribute("taxPage", taxPage);
            model.addAttribute("fxPage", fxPage);
            model.addAttribute("contractPage", contractPage);
            return "pricing/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows an immutable negotiated price and its CRM/Catalog reference snapshots. */
    @GetMapping("/pricing/contract")
    public String contract(@RequestParam long id, HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("contract", pricing.contractPriceRecord(actor, entityId, id));
            return "pricing/contract";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a price book's current items and immutable lifecycle history. */
    @GetMapping("/pricing/book")
    public String book(@RequestParam long id, HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("book", pricing.priceBook(actor, entityId, id));
            model.addAttribute("items", pricing.bookItems(actor, entityId, id));
            model.addAttribute("history", pricing.priceBookHistory(actor, entityId, id));
            return "pricing/book";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows immutable lifecycle history for a price book, promotion or coupon. */
    @GetMapping("/pricing/history")
    public String history(@RequestParam String kind, @RequestParam long id,
                          HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        List<PricingStatusEvent> events;
        try {
            events = switch (kind) {
                case "book" -> pricing.priceBookHistory(actor, entityId, id);
                case "promotion" -> pricing.promotionHistory(actor, entityId, id);
                case "coupon" -> pricing.couponHistory(actor, entityId, id);
                default -> throw new IllegalArgumentException("Unknown pricing history type.");
            };
            model.addAttribute("kind", kind);
            model.addAttribute("id", id);
            model.addAttribute("events", events);
            return "pricing/history";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Adds a draft channel price book. */
    @PostMapping("/pricing/books")
    public String createBook(@RequestParam String code, @RequestParam String name,
                             @RequestParam PricingChannel channel, @RequestParam String currency,
                             @RequestParam(defaultValue = "") String customerAccountId,
                             @RequestParam BigDecimal markupPercent, HttpSession session,
                             RedirectAttributes redirect) {
        try {
            long id = pricing.createPriceBook(actor(session), entityId(session), code, name, channel, currency,
                    optionalId(customerAccountId), markupPercent);
            redirect.addFlashAttribute("message", "Draft price book created (ID " + id + ").");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing";
    }

    /** Adds or replaces a SKU price in a draft book. */
    @PostMapping("/pricing/books/item")
    public String setBookItem(@RequestParam long priceBookId, @RequestParam long skuId,
                              @RequestParam BigDecimal unitPrice, @RequestParam String taxCategoryCode,
                              HttpSession session, RedirectAttributes redirect) {
        return update(() -> pricing.setBookItem(actor(session), entityId(session), priceBookId, skuId,
                unitPrice, taxCategoryCode), "Price book item saved.", redirect);
    }

    /** Adds or replaces a volume-price boundary. */
    @PostMapping("/pricing/books/tier")
    public String setVolumeTier(@RequestParam long priceBookId, @RequestParam long skuId,
                                @RequestParam BigDecimal minimumQuantity, @RequestParam BigDecimal unitPrice,
                                HttpSession session, RedirectAttributes redirect) {
        return update(() -> pricing.setVolumeTier(actor(session), entityId(session), priceBookId, skuId,
                minimumQuantity, unitPrice), "Volume tier saved.", redirect);
    }

    /** Changes a price book lifecycle. */
    @PostMapping("/pricing/books/status")
    public String changeBookStatus(@RequestParam long id, @RequestParam PricingStatus status,
                                   HttpSession session, RedirectAttributes redirect) {
        return update(() -> pricing.changePriceBookStatus(actor(session), entityId(session), id, status),
                "Price book status saved.", redirect);
    }

    /** Creates a dated draft automatic promotion. */
    @PostMapping("/pricing/promotions")
    public String createPromotion(@RequestParam String code, @RequestParam String name,
                                  @RequestParam(defaultValue = "") String skuId,
                                  @RequestParam DiscountKind kind, @RequestParam BigDecimal value,
                                  @RequestParam int priority, @RequestParam(defaultValue = "false") boolean stackable,
                                  @RequestParam LocalDate startsOn, @RequestParam LocalDate endsOn,
                                  HttpSession session, RedirectAttributes redirect) {
        try {
            long id = pricing.createPromotion(actor(session), entityId(session), code, name,
                    optionalId(skuId), kind, value, priority, stackable, startsOn, endsOn);
            redirect.addFlashAttribute("message", "Draft promotion created (ID " + id + ").");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing#promotions";
    }

    /** Changes a promotion lifecycle. */
    @PostMapping("/pricing/promotions/status")
    public String changePromotionStatus(@RequestParam long id, @RequestParam PricingStatus status,
                                        HttpSession session, RedirectAttributes redirect) {
        return update(() -> pricing.changePromotionStatus(actor(session), entityId(session), id, status),
                "Promotion status saved.", redirect, "/pricing#promotions");
    }

    /** Creates a draft coupon code. */
    @PostMapping("/pricing/coupons")
    public String createCoupon(@RequestParam String code, @RequestParam String name,
                               @RequestParam DiscountKind kind, @RequestParam BigDecimal value,
                               @RequestParam LocalDate startsOn, @RequestParam LocalDate endsOn,
                               HttpSession session, RedirectAttributes redirect) {
        try {
            long id = pricing.createCoupon(actor(session), entityId(session), code, name,
                    kind, value, startsOn, endsOn);
            redirect.addFlashAttribute("message", "Draft coupon created (ID " + id + ").");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing#promotions";
    }

    /** Changes a coupon lifecycle. */
    @PostMapping("/pricing/coupons/status")
    public String changeCouponStatus(@RequestParam long id, @RequestParam PricingStatus status,
                                    HttpSession session, RedirectAttributes redirect) {
        return update(() -> pricing.changeCouponStatus(actor(session), entityId(session), id, status),
                "Coupon status saved.", redirect, "/pricing#promotions");
    }

    /** Creates a non-overlapping account/SKU contract price. */
    @PostMapping("/pricing/contracts")
    public String createContractPrice(@RequestParam long accountId, @RequestParam long skuId,
                                      @RequestParam BigDecimal unitPrice, @RequestParam LocalDate startsOn,
                                      @RequestParam LocalDate endsOn, HttpSession session,
                                      RedirectAttributes redirect) {
        try {
            long id = pricing.createContractPrice(actor(session), entityId(session), accountId, skuId,
                    unitPrice, startsOn, endsOn);
            redirect.addFlashAttribute("message", "Contract price saved (ID " + id + ").");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing";
    }

    /** Creates a configurable tax category. */
    @PostMapping("/pricing/tax-categories")
    public String createTaxCategory(@RequestParam String code, @RequestParam String name,
                                    HttpSession session, RedirectAttributes redirect) {
        try {
            pricing.createTaxCategory(actor(session), entityId(session), code, name);
            redirect.addFlashAttribute("message", "Tax category created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing#tax-fx";
    }

    /** Adds a dated inclusive or exclusive tax rate. */
    @PostMapping("/pricing/tax-rules")
    public String createTaxRule(@RequestParam String categoryCode, @RequestParam BigDecimal ratePercent,
                                @RequestParam(defaultValue = "false") boolean inclusive,
                                @RequestParam LocalDate startsOn, @RequestParam LocalDate endsOn,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            pricing.createTaxRule(actor(session), entityId(session), categoryCode, ratePercent,
                    inclusive, startsOn, endsOn);
            redirect.addFlashAttribute("message", "Tax rule created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing#tax-fx";
    }

    /** Adds a dated manual exchange-rate observation. */
    @PostMapping("/pricing/fx")
    public String setFxRate(@RequestParam String sourceCurrency, @RequestParam String targetCurrency,
                            @RequestParam LocalDate asOf, @RequestParam BigDecimal rate,
                            HttpSession session, RedirectAttributes redirect) {
        try {
            pricing.setFxRate(actor(session), entityId(session), sourceCurrency, targetCurrency, asOf, rate);
            redirect.addFlashAttribute("message", "FX rate saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/pricing#tax-fx";
    }

    /** Adds or replaces a destination-specific shipping estimate. */
    @PostMapping("/pricing/shipping")
    public String setShipping(@RequestParam PricingChannel channel, @RequestParam String countryCode,
                              @RequestParam String currency, @RequestParam BigDecimal flatFee,
                              @RequestParam BigDecimal perGram, @RequestParam(required = false) BigDecimal freeOver,
                              @RequestParam String taxCategoryCode, HttpSession session,
                              RedirectAttributes redirect) {
        return update(() -> pricing.setShippingRule(actor(session), entityId(session), channel, countryCode,
                currency, flatFee, perGram, freeOver, taxCategoryCode),
                "Shipping estimate saved.", redirect, "/pricing#tax-fx");
    }

    /** Renders the simulator and, when all inputs are supplied, a full quote calculation trace. */
    @GetMapping("/pricing/simulate")
    public String simulate(@RequestParam(required = false) Long priceBookId,
                           @RequestParam(required = false) Long accountId,
                           @RequestParam(required = false) String lines,
                           @RequestParam(defaultValue = "") String couponCode,
                           @RequestParam(defaultValue = "") String targetCurrency,
                           @RequestParam(defaultValue = "DE") String countryCode,
                           @RequestParam(required = false) LocalDate asOf,
                           HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        model.addAttribute("actor", actor);
        model.addAttribute("books", pricing.searchPriceBooks(actor, entityId, "", null,
                PricingStatus.ACTIVE, 0, 100).entries());
        model.addAttribute("priceBookId", priceBookId);
        model.addAttribute("accountId", accountId);
        model.addAttribute("lines", lines);
        model.addAttribute("couponCode", couponCode);
        model.addAttribute("targetCurrency", targetCurrency);
        model.addAttribute("countryCode", countryCode);
        model.addAttribute("asOf", asOf);
        if (priceBookId != null || lines != null || asOf != null) {
            try {
                if (priceBookId == null || lines == null || asOf == null || targetCurrency.isBlank()) {
                    throw new IllegalArgumentException("Select a book, date, target currency and at least one SKU line.");
                }
                model.addAttribute("quote", pricing.simulate(actor, entityId,
                        new PricingQuoteRequest(priceBookId, accountId, parseLines(lines), couponCode,
                                targetCurrency, countryCode, asOf)));
            } catch (IllegalArgumentException ex) {
                model.addAttribute("error", ex.getMessage());
            } catch (SecurityException ex) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
            }
        }
        return "pricing/simulate";
    }

    private String update(Runnable action, String success, RedirectAttributes redirect) {
        return update(action, success, redirect, "/pricing");
    }

    private String update(Runnable action, String success, RedirectAttributes redirect, String path) {
        try {
            action.run();
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + path;
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private static long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    private static Long optionalId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Identifier must be a whole number.", ex);
        }
    }

    private static List<PricingQuoteLineRequest> parseLines(String value) {
        List<PricingQuoteLineRequest> result = new ArrayList<>();
        for (String part : value.split(";", -1)) {
            String[] fields = part.strip().split(":", -1);
            if (fields.length != 2) {
                throw new IllegalArgumentException("Quote lines use SKU-ID:quantity pairs separated by semicolons.");
            }
            try {
                result.add(new PricingQuoteLineRequest(Long.parseLong(fields[0].strip()),
                        new BigDecimal(fields[1].strip())));
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("Quote SKU identifiers and quantities must be numeric.", ex);
            }
        }
        return result;
    }
}
