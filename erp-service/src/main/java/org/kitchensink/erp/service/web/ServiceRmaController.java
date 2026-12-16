// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceEstimatePartRequest;
import org.kitchensink.erp.service.api.ServiceEstimateRequest;
import org.kitchensink.erp.service.api.ServiceRma;
import org.kitchensink.erp.service.api.ServiceRmaCommand;
import org.kitchensink.erp.service.api.ServiceRmaPage;
import org.kitchensink.erp.service.api.ServiceRmaRequest;
import org.kitchensink.erp.service.api.ServiceRmaService;
import org.kitchensink.erp.service.api.ServiceRmaStatus;
import org.kitchensink.erp.service.api.ServiceRmaTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves entity-scoped RMA search, snapshot detail, opening and permitted lifecycle commands. */
@Controller
public class ServiceRmaController {
    private static final int MAX_PART_LINES = 100;
    private static final int MAX_PART_TEXT_LENGTH = 16_000;

    private final ServiceRmaService rmas;
    private final ServiceTicketService tickets;
    private final CatalogService catalog;
    private final PlatformService platform;

    /** Creates the RMA workbench over the published Service, Catalog and Platform contracts. */
    public ServiceRmaController(ServiceRmaService rmas, ServiceTicketService tickets,
                                CatalogService catalog, PlatformService platform) {
        this.rmas = rmas;
        this.tickets = tickets;
        this.catalog = catalog;
        this.platform = platform;
    }

    /** Searches entity-owned RMAs and presents the administrator opening form. */
    @GetMapping("/service/rmas")
    public String search(@RequestParam(defaultValue = "") String text,
                         @RequestParam(defaultValue = "") String status,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(required = false) Long ticketId,
                         HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            ServiceRmaStatus filter = status.isBlank()
                    ? null : ServiceRmaStatus.valueOf(status.strip().toUpperCase(Locale.ROOT));
            ServiceRmaPage results = rmas.searchRmas(actor, entityId, text, filter, page,
                    platform.entityPageSize(actor, entityId));
            model.addAttribute("actor", actor);
            model.addAttribute("actorIsAdmin", actor.role() == Actor.Role.ADMIN);
            model.addAttribute("text", text);
            model.addAttribute("status", filter == null ? "" : filter.name());
            model.addAttribute("page", results.page());
            model.addAttribute("pageSize", results.size());
            model.addAttribute("rmas", results);
            model.addAttribute("ticketId", ticketId == null ? "" : ticketId);
            model.addAttribute("requestKey", UUID.randomUUID().toString());
            if (actor.role() == Actor.Role.ADMIN) {
                model.addAttribute("entityCurrency", platform.legalEntity(actor, entityId).currency());
            }
            return "service/rmas";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "RMA search filters are invalid", exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Shows one entity-owned RMA with its ticket, immutable estimate and append-only history. */
    @GetMapping("/service/rmas/{rmaId}")
    public String detail(@PathVariable long rmaId, HttpSession session, Model model) {
        Actor actor = actor(session);
        try {
            ServiceRma rma = rmas.rma(actor, entityId(session), rmaId);
            model.addAttribute("rma", rma);
            model.addAttribute("actor", actor);
            model.addAttribute("actorIsAdmin", actor.role() == Actor.Role.ADMIN);
            model.addAttribute("commandRequestKey", UUID.randomUUID().toString());
            return "service/rma-detail";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Service RMA was not found", exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Opens an RMA from a same-entity ticket and its immutable warranty snapshot. */
    @PostMapping("/service/rmas")
    public String open(@RequestParam String requestKey,
                       @RequestParam String reference,
                       @RequestParam long ticketId,
                       @RequestParam String reason,
                       @RequestParam String priceEvidenceReference,
                       @RequestParam String laborHours,
                       @RequestParam String laborHourlyCharge,
                       @RequestParam(defaultValue = "") String parts,
                       HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            requireAdministrator(actor);
            long entityId = entityId(session);
            ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
            if (ticket.state() == ServiceTicketState.CANCELLED) {
                throw new IllegalArgumentException("An RMA requires a non-cancelled Service ticket");
            }
            if (laborHours.length() > 40 || laborHourlyCharge.length() > 40) {
                throw new IllegalArgumentException("Estimate decimal values exceed the supported form limit");
            }
            Currency currency = Currency.getInstance(platform.legalEntity(actor, entityId).currency());
            ServiceEstimateRequest estimate = new ServiceEstimateRequest(priceEvidenceReference,
                    ticket.warrantyCoverage(), new BigDecimal(laborHours),
                    new Money(new BigDecimal(laborHourlyCharge), currency),
                    parseParts(actor, entityId, parts, currency));
            ServiceRmaRequest request = new ServiceRmaRequest(requestKey, reference, ticketId, reason, estimate);
            ServiceRma rma = rmas.openRma(actor, entityId, request);
            redirect.addFlashAttribute("message", "Service RMA " + rma.reference() + " opened.");
            return "redirect:/service/rmas/" + rma.id();
        } catch (NumberFormatException exception) {
            redirect.addFlashAttribute("error", "Enter valid decimal estimate quantities and charges.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/service/rmas?ticketId=" + ticketId;
    }

    /** Applies one existing RMA command using its entity/RMA-scoped stable key. */
    @PostMapping("/service/rmas/{rmaId}/transition")
    public String transition(@PathVariable long rmaId,
                             @RequestParam String requestKey,
                             @RequestParam ServiceRmaCommand command,
                             @RequestParam String detail,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            requireAdministrator(actor);
            rmas.transition(actor, entityId(session), rmaId,
                    new ServiceRmaTransitionRequest(requestKey, command, detail));
            redirect.addFlashAttribute("message", "Service RMA " + rmaId + " updated.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/service/rmas/" + rmaId;
    }

    private List<ServiceEstimatePartRequest> parseParts(Actor actor, long entityId, String partText,
                                                         Currency currency) {
        if (partText.length() > MAX_PART_TEXT_LENGTH) {
            throw new IllegalArgumentException("Service estimate part details exceed the supported form limit");
        }
        List<ServiceEstimatePartRequest> partLines = new ArrayList<>();
        for (String line : partText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (partLines.size() >= MAX_PART_LINES) {
                throw new IllegalArgumentException("A Service estimate supports at most 100 part lines");
            }
            String[] columns = trimmed.split(",", -1);
            if (columns.length != 4) {
                throw new IllegalArgumentException(
                        "Each part line must contain line number, Catalog SKU ID, quantity and unit charge");
            }
            int lineNumber = Integer.parseInt(columns[0].trim());
            long skuId = Long.parseLong(columns[1].trim());
            CatalogSku sku = catalog.sku(actor, entityId, skuId);
            if (sku.entityId() != entityId || sku.lifecycle() != CatalogLifecycle.ACTIVE) {
                throw new IllegalArgumentException("Estimate parts must reference active SKUs in this entity");
            }
            partLines.add(new ServiceEstimatePartRequest(lineNumber, sku.id(), sku.sku(), sku.name(),
                    new Quantity(new BigDecimal(columns[2].trim()), sku.unitCode()),
                    new Money(new BigDecimal(columns[3].trim()), currency)));
        }
        return partLines;
    }

    private void requireAdministrator(Actor actor) {
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator can open or change Service RMAs");
        }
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