// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves the entity-scoped work-order draft queue and its safe draft-only commands. */
@Controller
public class ManufacturingController {
    private final WorkOrderService workOrders;
    private final CatalogService catalog;
    private final PlatformService platform;

    /** Creates Manufacturing pages using only public business-module APIs. */
    public ManufacturingController(WorkOrderService workOrders, CatalogService catalog, PlatformService platform) {
        this.workOrders = workOrders;
        this.catalog = catalog;
        this.platform = platform;
    }

    /** Shows active finished SKUs and a paged, entity-scoped work-order queue. */
    @GetMapping("/manufacturing/work-orders")
    public String workOrders(@RequestParam(defaultValue = "") String text,
                             @RequestParam(defaultValue = "") String state,
                             @RequestParam(defaultValue = "0") int page,
                             HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("state", state);
            model.addAttribute("page", page);
            model.addAttribute("orders", workOrders.searchWorkOrders(actor, entityId, text, state,
                    page, platform.entityPageSize(actor, entityId)));
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            return "manufacturing/work-orders";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Shows an entity-owned work order, its frozen material lineage and state history. */
    @GetMapping("/manufacturing/work-orders/{workOrderId}")
    public String workOrder(@PathVariable long workOrderId, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            model.addAttribute("actor", actor);
            model.addAttribute("workOrder", workOrders.workOrder(actor, entityId(session), workOrderId));
            return "manufacturing/work-order-detail";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Creates a draft through the public service and redirects to its persisted detail. */
    @PostMapping("/manufacturing/work-orders")
    public String createDraft(@RequestParam String requestKey, @RequestParam String reference,
                              @RequestParam String skuId, @RequestParam String quantity,
                              @RequestParam String requiredOn, HttpSession session,
                              RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            WorkOrder order = workOrders.createDraft(actor, entityId(session), new WorkOrderDraftRequest(
                    requestKey, reference, Long.parseLong(skuId), new BigDecimal(quantity),
                    LocalDate.parse(requiredOn)));
            redirect.addFlashAttribute("message", "Draft work order " + order.reference() + " saved.");
            return "redirect:/manufacturing/work-orders/" + order.id();
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/manufacturing/work-orders";
        }
    }

    /** Cancels an entity-owned draft and preserves its append-only history. */
    @PostMapping("/manufacturing/work-orders/{workOrderId}/cancel")
    public String cancelDraft(@PathVariable long workOrderId, @RequestParam String reason,
                              HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            WorkOrder order = workOrders.cancelDraft(actor, entityId(session), workOrderId, reason);
            redirect.addFlashAttribute("message", "Draft work order " + order.reference() + " cancelled.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/manufacturing/work-orders";
        }
        return "redirect:/manufacturing/work-orders/" + workOrderId;
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        return selected instanceof Number number ? number.longValue() : 1L;
    }
}