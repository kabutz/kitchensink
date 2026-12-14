// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.web;

import jakarta.servlet.http.HttpSession;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.UUID;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.MaintenancePlan;
import org.kitchensink.erp.service.api.MaintenancePlanCommandRequest;
import org.kitchensink.erp.service.api.MaintenancePlanCompletionRequest;
import org.kitchensink.erp.service.api.MaintenancePlanCreateRequest;
import org.kitchensink.erp.service.api.MaintenancePlanPage;
import org.kitchensink.erp.service.api.MaintenancePlanService;
import org.kitchensink.erp.service.api.MaintenancePlanState;
import org.kitchensink.erp.service.api.MaintenanceSchedulePreview;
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

/** Serves persisted preventive-maintenance plans and their non-posting schedule preview. */
@Controller
public class MaintenancePlanController {
    private static final int PAGE_SIZE = 20;

    private final MaintenancePlanService plans;
    private final InstalledAssetService assets;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates maintenance pages over public Service contracts.
     * @param plans persisted maintenance-plan commands and schedule preview
     * @param assets entity-owned installed equipment
     * @param platform selected actor and entity access
     * @param clock deterministic UTC date source
     */
    public MaintenancePlanController(MaintenancePlanService plans, InstalledAssetService assets,
                                     PlatformService platform, @Qualifier("serviceClock") Clock clock) {
        this.plans = plans;
        this.assets = assets;
        this.platform = platform;
        this.clock = clock;
    }

    /** Shows searchable plans, their recurrence preview and an optional selected registered asset. */
    @GetMapping("/service/maintenance")
    public String maintenance(@RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "") String state,
                              @RequestParam(defaultValue = "0") int page,
                              @RequestParam(required = false) String asOf,
                              @RequestParam(required = false) String throughDate,
                              @RequestParam(required = false) Long assetId,
                              HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate planningDate = dateOrDefault(asOf, LocalDate.ofInstant(clock.instant(), java.time.ZoneOffset.UTC));
            LocalDate horizon = dateOrDefault(throughDate, planningDate.plusDays(30));
            MaintenancePlanState stateFilter = state == null || state.isBlank()
                    ? null : MaintenancePlanState.valueOf(state.trim().toUpperCase(java.util.Locale.ROOT));
            MaintenancePlanPage results = plans.searchPlans(actor, entityId, text, stateFilter, page, PAGE_SIZE);
            MaintenanceSchedulePreview preview = plans.previewSchedule(actor, entityId, planningDate, horizon);
            model.addAttribute("actorIsAdmin", actor.role() == Actor.Role.ADMIN);
            model.addAttribute("text", text);
            model.addAttribute("state", stateFilter == null ? "" : stateFilter.name());
            model.addAttribute("page", results.page());
            model.addAttribute("pageSize", results.size());
            model.addAttribute("hasNext", results.hasNext());
            model.addAttribute("plans", results.entries());
            model.addAttribute("preview", preview);
            model.addAttribute("asOf", planningDate);
            model.addAttribute("throughDate", horizon);
            model.addAttribute("commandRequestKey", UUID.randomUUID());
            if (assetId != null) {
                model.addAttribute("selectedAsset", assets.installedAsset(actor, entityId, assetId));
                model.addAttribute("createRequestKey", UUID.randomUUID());
            }
            return "service/maintenance";
        } catch (DateTimeException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Maintenance search or date range is invalid",
                    exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Shows one plan and its append-only command history. */
    @GetMapping("/service/maintenance/{planId}")
    public String detail(@PathVariable long planId, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            MaintenancePlan plan = plans.plan(actor, entityId(session), planId);
            model.addAttribute("plan", plan);
            model.addAttribute("actorIsAdmin", actor.role() == Actor.Role.ADMIN);
            model.addAttribute("today", LocalDate.ofInstant(clock.instant(), java.time.ZoneOffset.UTC));
            model.addAttribute("commandRequestKey", UUID.randomUUID());
            return "service/maintenance-plan-detail";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Maintenance plan was not found", exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Creates a plan for the selected registered asset without creating work or parts effects. */
    @PostMapping("/service/maintenance")
    public String create(@RequestParam String requestKey, @RequestParam String planReference,
                         @RequestParam long assetId, @RequestParam String firstDueOn,
                         @RequestParam int intervalDays, @RequestParam String evidenceReference,
                         HttpSession session, RedirectAttributes redirect) {
        try {
            MaintenancePlanCreateRequest request = new MaintenancePlanCreateRequest(requestKey, planReference,
                    assetId, LocalDate.parse(firstDueOn), intervalDays, evidenceReference);
            MaintenancePlan plan = plans.createPlan(actor(session), entityId(session), request);
            redirect.addFlashAttribute("message", "Maintenance plan " + plan.planReference() + " saved.");
            return "redirect:/service/maintenance/" + plan.id();
        } catch (DateTimeException | IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/service/maintenance?assetId=" + assetId;
        }
    }

    /** Records a cited completion and advances the next due date; no work-order or stock transaction is implied. */
    @PostMapping("/service/maintenance/{planId}/complete")
    public String complete(@PathVariable long planId, @RequestParam String requestKey,
                           @RequestParam String completedOn, @RequestParam String evidenceReference,
                           HttpSession session, RedirectAttributes redirect) {
        try {
            MaintenancePlanCompletionRequest request = new MaintenancePlanCompletionRequest(requestKey,
                    LocalDate.parse(completedOn), evidenceReference);
            plans.recordCompletion(actor(session), entityId(session), planId, request);
            redirect.addFlashAttribute("message", "Maintenance completion recorded.");
        } catch (DateTimeException | IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/service/maintenance/" + planId;
    }

    /** Cancels the plan while retaining its immutable history. */
    @PostMapping("/service/maintenance/{planId}/cancel")
    public String cancel(@PathVariable long planId, @RequestParam String requestKey,
                         @RequestParam String reason, HttpSession session, RedirectAttributes redirect) {
        try {
            plans.cancelPlan(actor(session), entityId(session), planId,
                    new MaintenancePlanCommandRequest(requestKey, reason));
            redirect.addFlashAttribute("message", "Maintenance plan cancelled.");
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/service/maintenance/" + planId;
    }

    private LocalDate dateOrDefault(String value, LocalDate defaultDate) {
        if (value == null || value.isBlank()) {
            return defaultDate;
        }
        if (value.length() > 10) {
            throw new IllegalArgumentException("Maintenance date is outside its supported input bound");
        }
        return LocalDate.parse(value);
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