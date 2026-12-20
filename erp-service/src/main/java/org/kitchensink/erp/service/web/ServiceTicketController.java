// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.ServiceEstimateCalculator;
import org.kitchensink.erp.service.api.ServiceEstimatePartRequest;
import org.kitchensink.erp.service.api.ServiceEstimatePreview;
import org.kitchensink.erp.service.api.ServiceEstimateRequest;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves the entity-scoped Service Desk, non-posting estimate previews and diagnostic ticket workflow. */
@Controller
public class ServiceTicketController {
    private static final int MAX_ESTIMATE_PART_LINES = 100;
    private static final int MAX_ESTIMATE_PART_TEXT_LENGTH = 16_000;

    private final ServiceTicketService tickets;
    private final CatalogService catalog;
    private final PlatformService platform;
    private final Clock clock;
    private final ServiceEstimateCalculator estimateCalculator = new ServiceEstimateCalculator();

    /** Creates ticket pages using public Service, Catalog and Platform APIs. */
    public ServiceTicketController(ServiceTicketService tickets, CatalogService catalog,
                                   PlatformService platform, Clock clock) {
        this.tickets = tickets;
        this.catalog = catalog;
        this.platform = platform;
        this.clock = clock;
    }

    /** Lists entity-owned tickets and exposes an evidence-backed open-ticket form. */
    @GetMapping("/service/tickets")
    public String tickets(@RequestParam(defaultValue = "") String text,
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
            model.addAttribute("tickets", tickets.searchTickets(actor, entityId, text, state, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("requestKey", UUID.randomUUID().toString());
            return "service/tickets";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Shows a ticket, immutable warranty snapshot, history and current SLA measurement. */
    @GetMapping("/service/tickets/{ticketId}")
    public String ticket(@PathVariable long ticketId, HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
            model.addAttribute("ticket", ticket);
            model.addAttribute("slaStatus", tickets.slaStatus(actor, entityId, ticketId, clock.instant()));
            model.addAttribute("actor", actor);
            model.addAttribute("transitionRequestKey", UUID.randomUUID().toString());
            model.addAttribute("noteRequestKey", UUID.randomUUID().toString());
            if (actor.role() == Actor.Role.ADMIN) {
                model.addAttribute("estimateCoverage", ticket.warrantyCoverage());
                model.addAttribute("entityCurrency", platform.legalEntity(actor, entityId).currency());
            }
            return "service/ticket-detail";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Opens a ticket with explicitly supplied, evidence-backed SLA terms and calendar. */
    @PostMapping("/service/tickets")
    public String openTicket(@RequestParam String requestKey,
                             @RequestParam long assetId,
                             @RequestParam String issueCode,
                             @RequestParam String description,
                             @RequestParam long targetBusinessMinutes,
                             @RequestParam String zoneId,
                             @RequestParam String workingDays,
                             @RequestParam String opensAt,
                             @RequestParam String closesAt,
                             @RequestParam(defaultValue = "") String holidays,
                             @RequestParam String slaEvidenceReference,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            Set<DayOfWeek> days = Arrays.stream(workingDays.split(","))
                    .map(String::strip).filter(day -> !day.isEmpty())
                    .map(day -> DayOfWeek.valueOf(day.toUpperCase(Locale.ROOT)))
                    .collect(Collectors.toCollection(TreeSet::new));
            Set<LocalDate> holidayDates = Arrays.stream(holidays.split(","))
                    .map(String::strip).filter(date -> !date.isEmpty()).map(LocalDate::parse)
                    .collect(Collectors.toCollection(TreeSet::new));
            BusinessHoursCalendar calendar = new BusinessHoursCalendar(ZoneId.of(zoneId.strip()), days,
                    LocalTime.parse(opensAt), LocalTime.parse(closesAt), holidayDates);
            ServiceTicketOpenRequest request = new ServiceTicketOpenRequest(requestKey, assetId, issueCode, description,
                    new ServiceSlaPolicy(Duration.ofMinutes(targetBusinessMinutes)), calendar, slaEvidenceReference);
            ServiceTicket ticket = tickets.openTicket(actor(session), entityId(session), request);
            redirect.addFlashAttribute("message", "Service ticket " + ticket.reference() + " opened.");
            return "redirect:/service/tickets/" + ticket.id();
        } catch (DateTimeException | ArithmeticException exception) {
            redirect.addFlashAttribute("error", "Enter valid SLA time-zone, calendar and date values.");
            return "redirect:/service/tickets";
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/service/tickets";
        }
    }

    /** Applies a generic ticket transition and preserves its operator explanation. */
    @PostMapping("/service/tickets/{ticketId}/transition")
    public String transition(@PathVariable long ticketId,
                             @RequestParam String requestKey,
                             @RequestParam ServiceTicketCommand command,
                             @RequestParam String detail,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            tickets.transition(actor(session), entityId(session), ticketId,
                    new ServiceTicketTransitionRequest(requestKey, command, detail));
            redirect.addFlashAttribute("message", "Service ticket " + ticketId + " updated.");
        } catch (IllegalArgumentException | SecurityException | ServiceTicketTransitionConflictException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/service/tickets/" + ticketId;
        }
        return "redirect:/service/tickets/" + ticketId;
    }

    /** Appends a work note without changing ticket state or stock. */
    @PostMapping("/service/tickets/{ticketId}/notes")
    public String workNote(@PathVariable long ticketId,
                           @RequestParam String requestKey,
                           @RequestParam String note,
                           HttpSession session, RedirectAttributes redirect) {
        try {
            tickets.addWorkNote(actor(session), entityId(session), ticketId,
                    new ServiceTicketWorkNoteRequest(requestKey, note));
            redirect.addFlashAttribute("message", "Work note added to ticket " + ticketId + ".");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/service/tickets/" + ticketId;
    }

    /** Calculates an evidence-referenced, non-persisting estimate without stock or billing effects. */
    @PostMapping("/service/tickets/{ticketId}/estimate-preview")
    public String estimatePreview(@PathVariable long ticketId,
                                  @RequestParam String priceEvidenceReference,
                                  @RequestParam String laborHours,
                                  @RequestParam String laborHourlyCharge,
                                  @RequestParam(defaultValue = "") String parts,
                                  HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            if (actor.role() != Actor.Role.ADMIN) {
                throw new SecurityException("Only an administrator can calculate a Service estimate preview");
            }
            long entityId = entityId(session);
            ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
            if (ticket.state() == ServiceTicketState.CANCELLED
                    || ticket.state() == ServiceTicketState.COMPLETED_NO_PARTS
                    || ticket.state() == ServiceTicketState.COMPLETED_WITH_PARTS) {
                throw new IllegalArgumentException("An estimate preview requires an active diagnostic ticket");
            }
            if (laborHours.length() > 40 || laborHourlyCharge.length() > 40) {
                throw new IllegalArgumentException("Estimate decimal values exceed the supported form limit");
            }
            Currency currency = Currency.getInstance(platform.legalEntity(actor, entityId).currency());
            ServiceEstimateRequest request = new ServiceEstimateRequest(priceEvidenceReference, ticket.warrantyCoverage(),
                    new BigDecimal(laborHours), new Money(new BigDecimal(laborHourlyCharge), currency),
                    parseEstimateParts(actor, entityId, parts, currency));
            ServiceEstimatePreview preview = estimateCalculator.calculate(request);
            redirect.addFlashAttribute("estimatePreview", preview);
            redirect.addFlashAttribute("message",
                    "Non-posting estimate preview calculated; coverage or customer-charge review is still required.");
        } catch (NumberFormatException exception) {
            redirect.addFlashAttribute("error", "Enter valid decimal estimate quantities and charges.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/service/tickets/" + ticketId;
    }

    private List<ServiceEstimatePartRequest> parseEstimateParts(Actor actor, long entityId, String partText,
                                                                 Currency currency) {
        if (partText.length() > MAX_ESTIMATE_PART_TEXT_LENGTH) {
            throw new IllegalArgumentException("Service estimate part details exceed the supported form limit");
        }
        List<ServiceEstimatePartRequest> partLines = new ArrayList<>();
        for (String line : partText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (partLines.size() >= MAX_ESTIMATE_PART_LINES) {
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

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        return selected instanceof Number number ? number.longValue() : 1L;
    }
}