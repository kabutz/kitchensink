// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.CapacityPlan;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevision;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingScheduleRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.RoutingWorkOrderRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterCapacity;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves entity-scoped work-center/routing configuration and non-reserving capacity previews. */
@Controller
public class SchedulingController {
    private static final int MAX_CAPACITY_LINES = 100;
    private static final int MAX_CAPACITY_TEXT_LENGTH = 16_000;
    private static final int MAX_ROUTING_OPERATION_LINES = 100;

    private final RoutingService routings;
    private final CatalogService catalog;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates the schedule-preview page using public Catalog, Manufacturing and Platform APIs. */
    public SchedulingController(RoutingService routings, CatalogService catalog, PlatformService platform,
                                @Qualifier("manufacturingClock") Clock clock) {
        this.routings = routings;
        this.catalog = catalog;
        this.platform = platform;
        this.clock = clock;
    }

    /** Shows active Catalog SKUs, same-entity work centers and a caller-snapshot capacity form. */
    @GetMapping("/manufacturing/schedule")
    public String schedule(HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate asOf = LocalDate.now(clock);
            model.addAttribute("actor", actor);
            model.addAttribute("asOf", asOf);
            model.addAttribute("defaultDueDate", asOf.plusDays(1));
            model.addAttribute("routingRequestKey", UUID.randomUUID().toString());
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            model.addAttribute("workCenters", routings.searchWorkCenters(actor, entityId, "", 0, 100).entries());
            model.addAttribute("routingRevisions",
                    routings.searchRoutingRevisions(actor, entityId, null, "", 0, 100).entries());
            return "manufacturing/schedule-preview";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Creates an entity-owned work center through the audited Manufacturing API. */
    @PostMapping("/manufacturing/work-centers")
    public String createWorkCenter(@RequestParam String code, @RequestParam String name,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            WorkCenter center = routings.createWorkCenter(actor, entityId(session), new WorkCenterRequest(code, name));
            redirect.addFlashAttribute("message", "Work center " + center.code() + " created.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/manufacturing/schedule";
    }

    /** Persists an effective-dated routing revision through the audited Manufacturing API. */
    @PostMapping("/manufacturing/routings")
    public String createRoutingRevision(@RequestParam String requestKey, @RequestParam String skuId,
                                        @RequestParam String revisionCode, @RequestParam String effectiveFrom,
                                        @RequestParam(defaultValue = "") String effectiveThrough,
                                        @RequestParam String operations, HttpSession session,
                                        RedirectAttributes redirect) {
        try {
            if (requestKey.length() > 80 || skuId.length() > 20 || revisionCode.length() > 40
                    || effectiveFrom.length() > 10 || effectiveThrough.length() > 10
                    || operations.length() > MAX_CAPACITY_TEXT_LENGTH) {
                throw new IllegalArgumentException("Routing revision input exceeds its supported form limit");
            }
            Actor actor = actor(session);
            LocalDate end = effectiveThrough.isBlank() ? null : LocalDate.parse(effectiveThrough);
            RoutingRevisionRequest request = new RoutingRevisionRequest(requestKey, Long.parseLong(skuId),
                    revisionCode, LocalDate.parse(effectiveFrom), end, parseRoutingOperations(operations));
            RoutingRevision revision = routings.createRoutingRevision(actor, entityId(session), request);
            redirect.addFlashAttribute("message", "Routing revision " + revision.revisionCode() + " saved.");
        } catch (DateTimeException exception) {
            redirect.addFlashAttribute("error", "Enter valid routing effective dates.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/manufacturing/schedule";
    }

    /** Calculates one persisted route against explicit daily capacity without reserving or persisting it. */
    @PostMapping("/manufacturing/schedule/preview")
    public String preview(@RequestParam String reference, @RequestParam String skuId,
                          @RequestParam String quantity, @RequestParam String routingEffectiveOn,
                          @RequestParam String dueDate, @RequestParam String asOf,
                          @RequestParam(defaultValue = "") String releaseOn,
                          @RequestParam(defaultValue = "") String capacities,
                          HttpSession session, RedirectAttributes redirect) {
        try {
            if (reference.length() > 100 || skuId.length() > 20 || quantity.length() > 40
                    || releaseOn.length() > 10
                    || capacities.length() > MAX_CAPACITY_TEXT_LENGTH) {
                throw new IllegalArgumentException("Schedule preview input exceeds its supported form limit");
            }
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate routingDate = LocalDate.parse(routingEffectiveOn);
            LocalDate requiredBy = LocalDate.parse(dueDate);
            Optional<LocalDate> releaseDate = releaseOn.isBlank()
                    ? Optional.empty() : Optional.of(LocalDate.parse(releaseOn));
            RoutingWorkOrderRequest workOrder = releaseDate
                    .map(date -> new RoutingWorkOrderRequest(reference, Long.parseLong(skuId),
                            new BigDecimal(quantity), routingDate, requiredBy, date))
                    .orElseGet(() -> new RoutingWorkOrderRequest(reference, Long.parseLong(skuId),
                            new BigDecimal(quantity), routingDate, requiredBy));
            RoutingScheduleRequest request = new RoutingScheduleRequest(LocalDate.parse(asOf), List.of(workOrder),
                    parseCapacities(capacities));
            CapacityPlan plan = routings.previewSchedule(actor, entityId, request);
            redirect.addFlashAttribute("schedulePlan", plan);
            redirect.addFlashAttribute("message", "Schedule preview calculated from supplied capacity snapshots; no capacity was reserved.");
        } catch (DateTimeException | ArithmeticException exception) {
            redirect.addFlashAttribute("error", "Enter valid schedule dates and decimal quantities.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/manufacturing/schedule";
    }

    private List<WorkCenterCapacity> parseCapacities(String capacityText) {
        List<WorkCenterCapacity> windows = new ArrayList<>();
        for (String line : capacityText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (windows.size() >= MAX_CAPACITY_LINES) {
                throw new IllegalArgumentException("A schedule preview supports at most 100 capacity windows");
            }
            String[] columns = trimmed.split(",", -1);
            if (columns.length != 4) {
                throw new IllegalArgumentException(
                        "Each capacity window must contain work-center ID, date, total minutes and committed minutes");
            }
            windows.add(new WorkCenterCapacity(Long.parseLong(columns[0].trim()),
                    LocalDate.parse(columns[1].trim()), new BigDecimal(columns[2].trim()),
                    new BigDecimal(columns[3].trim())));
        }
        return windows;
    }

    private List<RoutingOperation> parseRoutingOperations(String operationsText) {
        List<RoutingOperation> operations = new ArrayList<>();
        for (String line : operationsText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (operations.size() >= MAX_ROUTING_OPERATION_LINES) {
                throw new IllegalArgumentException("A routing revision supports at most 100 operations");
            }
            String[] columns = trimmed.split(",", -1);
            if (columns.length != 4) {
                throw new IllegalArgumentException(
                        "Each operation must contain sequence, work-center ID, setup minutes and run minutes per unit");
            }
            operations.add(new RoutingOperation(Integer.parseInt(columns[0].trim()),
                    Long.parseLong(columns[1].trim()), new BigDecimal(columns[2].trim()),
                    new BigDecimal(columns[3].trim())));
        }
        return operations;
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