// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.quotations.api.QuotationService;
import org.kitchensink.erp.quotations.api.QuotationStatus;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesQuoteLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnLineRequest;
import org.kitchensink.erp.sales.api.SalesReturnStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides order entry, order timeline, backorder, hold, return and estimate screens. */
@Controller
public class SalesController {
    private final SalesService sales;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final QuotationService quotations;
    private final Clock clock;

    /** Creates Sales routes using public module APIs only. */
    public SalesController(SalesService sales, PlatformService platform, CrmService crm,
                           CatalogService catalog, PricingService pricing, QuotationService quotations,
                           @Qualifier("salesClock") Clock clock) {
        this.sales = sales;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.quotations = quotations;
        this.clock = clock;
    }

    /** Shows a filterable sales order pipeline and new-order entry forms. */
    @GetMapping("/sales")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) SalesOrderStatus status,
                       @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("orders", sales.searchOrders(actor, entityId, text, status, page, size));
            model.addAttribute("statuses", SalesOrderStatus.values());
            model.addAttribute("customers", crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                    .filter(account -> account.customerIdentifier() != null
                            && account.mergedIntoAccountId() == null).toList());
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            model.addAttribute("priceBooks", pricing.searchPriceBooks(actor, entityId, "", null,
                    PricingStatus.ACTIVE, 0, 100).entries());
            model.addAttribute("acceptedQuotes", quotations.searchQuotes(actor, entityId, "",
                    QuotationStatus.ACCEPTED, 0, 100).entries());
            model.addAttribute("commissionRate", sales.commissionRate(actor, entityId));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "sales/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Reads one order with quantity reconciliation, reservations and lifecycle events. */
    @GetMapping("/sales/orders/{id}")
    public String detail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("order", sales.order(actor, entityId, id));
            model.addAttribute("reservations", sales.reservations(actor, entityId, id));
            model.addAttribute("history", sales.history(actor, entityId, id));
            model.addAttribute("reservationKey", "RSV-" + UUID.randomUUID());
            model.addAttribute("fulfillmentKey", "FUL-" + UUID.randomUUID());
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "sales/detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a multi-line direct-order draft with Pricing and optional negotiated-price snapshots. */
    @PostMapping("/sales/orders")
    public String createOrder(@RequestParam String reference, @RequestParam long accountId,
                              @RequestParam long priceBookId, @RequestParam LocalDate orderDate,
                              @RequestParam String countryCode, @RequestParam List<String> skuId,
                              @RequestParam List<String> quantity,
                              @RequestParam List<String> negotiatedUnitPrice,
                              @RequestParam List<String> negotiationReason,
                              HttpSession session, RedirectAttributes redirect) {
        try {
            long id = sales.createOrder(actor(session), entityId(session), reference, accountId, priceBookId,
                    orderDate, countryCode, directOrderLines(skuId, quantity, negotiatedUnitPrice,
                            negotiationReason));
            redirect.addFlashAttribute("message", "Sales order draft created.");
            return "redirect:/sales/orders/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/sales";
        }
    }

    /** Converts selected accepted quotation lines into one order draft. */
    @PostMapping("/sales/orders/from-quote")
    public String createFromQuote(@RequestParam String reference, @RequestParam long quotationId,
                                  @RequestParam LocalDate orderDate, @RequestParam List<String> lineNumber,
                                  @RequestParam List<String> quantity, HttpSession session,
                                  RedirectAttributes redirect) {
        try {
            long id = sales.createOrderFromQuote(actor(session), entityId(session), reference, quotationId,
                    orderDate, quoteOrderLines(lineNumber, quantity));
            redirect.addFlashAttribute("message", "Quote-backed sales order draft created.");
            return "redirect:/sales/orders/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/sales";
        }
    }

    /** Saves the entity's illustrative commission estimate rate. */
    @PostMapping("/sales/settings/commission")
    public String configureCommission(@RequestParam BigDecimal ratePercent, HttpSession session,
                                      RedirectAttributes redirect) {
        return update(() -> sales.configureCommissionRate(actor(session), entityId(session), ratePercent),
                "Commission estimate rate saved.", "/sales", redirect);
    }

    /** Submits an order draft for the current CRM credit check. */
    @PostMapping("/sales/orders/{id}/submit")
    public String submit(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return update(() -> sales.submitOrder(actor(session), entityId(session), id),
                "Sales order submitted.", "/sales/orders/" + id, redirect);
    }

    /** Releases a held order after its CRM account becomes approved. */
    @PostMapping("/sales/orders/{id}/release-hold")
    public String releaseHold(@PathVariable long id, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        return update(() -> sales.releaseCreditHold(actor(session), entityId(session), id, reason),
                "Credit hold released.", "/sales/orders/" + id, redirect);
    }

    /** Amends an unshipped order line and retains its prior snapshot. */
    @PostMapping("/sales/orders/{id}/amend")
    public String amend(@PathVariable long id, @RequestParam int lineNumber,
                        @RequestParam BigDecimal orderedQuantity,
                        @RequestParam(required = false) BigDecimal unitPrice,
                        @RequestParam String reason, HttpSession session, RedirectAttributes redirect) {
        return update(() -> sales.amendLine(actor(session), entityId(session), id, lineNumber,
                orderedQuantity, unitPrice, reason), "Sales order amendment recorded.", "/sales/orders/" + id,
                redirect);
    }

    /** Reserves an exact backorder quantity through Inventory. */
    @PostMapping("/sales/orders/{id}/lines/{lineNumber}/reserve")
    public String reserve(@PathVariable long id, @PathVariable int lineNumber, @RequestParam String requestKey,
                          @RequestParam BigDecimal quantity, @RequestParam(required = false) String lotCode,
                          @RequestParam(required = false) String serialCode, HttpSession session,
                          RedirectAttributes redirect) {
        try {
            sales.reserveLine(actor(session), entityId(session), id, lineNumber, requestKey, quantity,
                    LocalDate.now(clock.withZone(ZoneOffset.UTC)), lotCode, serialCode);
            redirect.addFlashAttribute("message", "Order quantity reserved from Inventory.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/sales/orders/" + id;
    }

    /** Releases one active Inventory reservation back to the order backlog. */
    @PostMapping("/sales/reservations/{id}/release")
    public String releaseReservation(@PathVariable long id, @RequestParam long orderId,
                                     @RequestParam String reason, HttpSession session,
                                     RedirectAttributes redirect) {
        return update(() -> sales.releaseReservation(actor(session), entityId(session), id, reason),
                "Order reservation released.", "/sales/orders/" + orderId, redirect);
    }

    /** Fulfills a reservation through Inventory and records its shipped quantity exactly once. */
    @PostMapping("/sales/reservations/{id}/fulfill")
    public String fulfillReservation(@PathVariable long id, @RequestParam long orderId,
                                     @RequestParam String fulfillmentKey, HttpSession session,
                                     RedirectAttributes redirect) {
        return update(() -> sales.fulfillReservation(actor(session), entityId(session), id, fulfillmentKey),
                "Inventory reservation fulfilled and sales quantity shipped.", "/sales/orders/" + orderId,
                redirect);
    }

    /** Cancels all remaining, unshipped order quantity and releases active reservations. */
    @PostMapping("/sales/orders/{id}/cancel")
    public String cancel(@PathVariable long id, @RequestParam String reason,
                         HttpSession session, RedirectAttributes redirect) {
        return update(() -> sales.cancelRemaining(actor(session), entityId(session), id, reason),
                "Remaining order quantity cancelled.", "/sales/orders/" + id, redirect);
    }

    /** Requests a return authorization for an already-shipped order line. */
    @PostMapping("/sales/orders/{id}/returns")
    public String requestReturn(@PathVariable long id, @RequestParam String reference,
                                @RequestParam String sourceKey, @RequestParam int lineNumber,
                                @RequestParam BigDecimal quantity, @RequestParam String reason,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            long returnId = sales.requestReturn(actor(session), entityId(session), id, reference, sourceKey,
                    reason, List.of(new SalesReturnLineRequest(lineNumber, quantity)));
            redirect.addFlashAttribute("message", "Return authorization request recorded.");
            return "redirect:/sales/returns/" + returnId;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/sales/orders/" + id;
        }
    }

    /** Reads one return request for review. */
    @GetMapping("/sales/returns/{id}")
    public String returnDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("authorization", sales.returnAuthorization(actor, entityId, id));
            model.addAttribute("history", sales.returnHistory(actor, entityId, id));
            return "sales/return-detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Approves or rejects a requested return without receiving stock or posting a credit. */
    @PostMapping("/sales/returns/{id}/decision")
    public String decideReturn(@PathVariable long id, @RequestParam boolean approve,
                               @RequestParam String reason, @RequestParam long orderId,
                               HttpSession session, RedirectAttributes redirect) {
        return update(() -> sales.decideReturn(actor(session), entityId(session), id, approve, reason),
                approve ? "Return authorization approved." : "Return authorization rejected.",
                "/sales/orders/" + orderId, redirect);
    }

    /** Shows the open order-line backlog. */
    @GetMapping("/sales/backlog")
    public String backlog(@RequestParam(defaultValue = "") String text,
                          @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("backlog", sales.backlog(actor, entityId, text, page, size));
            return "sales/backlog";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows the customer credit hold queue. */
    @GetMapping("/sales/holds")
    public String holds(@RequestParam(defaultValue = "") String text,
                        @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("orders", sales.holdQueue(actor, entityId, text, page, size));
            return "sales/holds";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows requested, approved and rejected return authorizations. */
    @GetMapping("/sales/returns")
    public String returns(@RequestParam(defaultValue = "") String text,
                          @RequestParam(required = false) SalesReturnStatus status,
                          @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("statuses", SalesReturnStatus.values());
            model.addAttribute("page", page);
            model.addAttribute("returns", sales.searchReturns(actor, entityId, text, status, page, size));
            return "sales/returns";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows commission estimates by order and representative. */
    @GetMapping("/sales/commissions")
    public String commissions(@RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("commissions", sales.commissions(actor, entityId, text, page, size));
            return "sales/commissions";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows shipped quantities available for the future Receivables invoice workflow. */
    @GetMapping("/sales/billing")
    public String billing(@RequestParam(defaultValue = "") String text,
                          @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("billingLines", sales.billingCandidates(actor, entityId, text, page, size));
            return "sales/billing";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    private String update(Runnable operation, String message, String destination, RedirectAttributes redirect) {
        try {
            operation.run();
            redirect.addFlashAttribute("message", message);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + destination;
    }

    private List<SalesOrderLineRequest> directOrderLines(List<String> skuIds, List<String> quantities,
                                                          List<String> negotiatedPrices,
                                                          List<String> negotiationReasons) {
        if (skuIds.size() != quantities.size() || skuIds.size() != negotiatedPrices.size()
                || skuIds.size() != negotiationReasons.size()) {
            throw new IllegalArgumentException("Each direct-order line must provide matching fields.");
        }
        ArrayList<SalesOrderLineRequest> lines = new ArrayList<>();
        for (int i = 0; i < skuIds.size(); i++) {
            String sku = value(skuIds.get(i));
            String quantity = value(quantities.get(i));
            String price = value(negotiatedPrices.get(i));
            String reason = value(negotiationReasons.get(i));
            if (sku.isEmpty()) {
                if (!quantity.isEmpty() || !price.isEmpty() || !reason.isEmpty()) {
                    throw new IllegalArgumentException("Choose a SKU for every populated order line.");
                }
                continue;
            }
            if (quantity.isEmpty()) {
                throw new IllegalArgumentException("Enter a quantity for every selected SKU.");
            }
            lines.add(new SalesOrderLineRequest(Long.parseLong(sku), new BigDecimal(quantity),
                    price.isEmpty() ? null : new BigDecimal(price), reason.isEmpty() ? null : reason));
        }
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Select at least one SKU for the order.");
        }
        return List.copyOf(lines);
    }

    private List<SalesQuoteLineRequest> quoteOrderLines(List<String> lineNumbers, List<String> quantities) {
        if (lineNumbers.size() != quantities.size()) {
            throw new IllegalArgumentException("Each quotation line must provide a matching quantity.");
        }
        ArrayList<SalesQuoteLineRequest> lines = new ArrayList<>();
        for (int i = 0; i < lineNumbers.size(); i++) {
            String lineNumber = value(lineNumbers.get(i));
            String quantity = value(quantities.get(i));
            if (lineNumber.isEmpty() && quantity.isEmpty()) {
                continue;
            }
            if (lineNumber.isEmpty() || quantity.isEmpty()) {
                throw new IllegalArgumentException("Provide both a quotation line number and its quantity.");
            }
            lines.add(new SalesQuoteLineRequest(Integer.parseInt(lineNumber), new BigDecimal(quantity)));
        }
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Select at least one accepted quotation line.");
        }
        return List.copyOf(lines);
    }

    private String value(String value) {
        return value == null ? "" : value.trim();
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }
}
