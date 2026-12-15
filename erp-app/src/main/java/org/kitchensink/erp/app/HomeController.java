// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.ui.Model;
import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.PlatformJobRunner;
import org.kitchensink.erp.platform.api.JobExecutionException;
import org.kitchensink.erp.platform.api.AttachmentStatus;
import org.kitchensink.erp.platform.api.NotificationReadStatus;
import org.kitchensink.erp.platform.api.PlatformJobType;
import org.kitchensink.erp.platform.api.ReadinessStatus;
import org.kitchensink.erp.platform.api.LocationStatus;
import org.kitchensink.erp.platform.api.OrganizationUnitStatus;
import org.kitchensink.erp.platform.api.FiscalPeriodStatus;
import org.kitchensink.erp.platform.api.LocalPersonaStatus;
import org.kitchensink.erp.platform.api.LegalEntity;
import java.time.LocalDate;
import java.time.ZoneId;
import java.io.IOException;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Map;

/**
 * Serves the local application's landing page.
 */
@Controller
public class HomeController {
    private final PlatformService platform;
    private final PlatformJobRunner jobRunner;

    /**
     * Constructs the controller.
     * @param platform public platform use cases
     * @param jobRunner standalone monitored job entry point
     */
    public HomeController(PlatformService platform, PlatformJobRunner jobRunner) {
        this.platform = platform;
        this.jobRunner = jobRunner;
    }

    /**
     * Selects the landing-page template.
     *
     * @param locationPage zero-based location management page
     * @param unitPage zero-based unit management page
     * @param fiscalPage zero-based fiscal-period management page
     * @param seriesPage zero-based number-series management page
     * @param personaPage zero-based persona management page
     * @param session local demo session
     * @param model view model
     * @return the template name
     */
    @GetMapping("/")
    public String home(@RequestParam(defaultValue = "0") int locationPage,
                       @RequestParam(defaultValue = "0") int unitPage,
                       @RequestParam(defaultValue = "0") int fiscalPage,
                       @RequestParam(defaultValue = "0") int seriesPage,
                       @RequestParam(defaultValue = "0") int personaPage, HttpSession session, Model model) {
        if (locationPage < 0 || locationPage > 1000 || unitPage < 0 || unitPage > 1000
                || fiscalPage < 0 || fiscalPage > 1000 || seriesPage < 0 || seriesPage > 1000
                || personaPage < 0 || personaPage > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid dashboard page.");
        }
        Actor actor;
        try {
            actor = actor(session);
        } catch (IllegalArgumentException ex) {
            session.setAttribute("persona", "viewer");
            actor = actor(session);
            model.addAttribute("error", "The previously selected persona is no longer available; Viewer is selected.");
        }
        model.addAttribute("actor", actor);
        model.addAttribute("currentPersona", platform.selectablePersona(actor.id()));
        var activePersonas = platform.searchSelectablePersonas("", 0, 10);
        var personaChoices = new ArrayList<>(activePersonas.entries());
        String actorId = actor.id();
        if (personaChoices.stream().noneMatch(persona -> persona.id().equals(actorId))) {
            personaChoices.add(platform.selectablePersona(actorId));
        }
        model.addAttribute("personaChoices", personaChoices);
        model.addAttribute("recipients", activePersonas.entries());
        model.addAttribute("morePersonas", activePersonas.hasNext());
        model.addAttribute("organization", platform.organizationName());
        long entityId = selectedEntityId(session);
        LegalEntity selectedEntity;
        try {
            selectedEntity = platform.legalEntity(actor, entityId);
        } catch (SecurityException ex) {
            session.setAttribute("entityId", 1L);
            entityId = 1L;
            selectedEntity = platform.legalEntity(actor, entityId);
            model.addAttribute("error", "The previously selected entity is no longer available; the default entity is selected.");
        }
        model.addAttribute("selectedEntity", selectedEntity);
        var entityPage = platform.searchLegalEntities(actor, "", 0, 10);
        var entityChoices = new ArrayList<>(entityPage.entries());
        long chosenEntityId = selectedEntity.id();
        if (entityChoices.stream().noneMatch(entity -> entity.id() == chosenEntityId)) {
            entityChoices.add(selectedEntity);
        }
        model.addAttribute("entities", entityChoices);
        model.addAttribute("moreEntities", entityPage.hasNext());
        model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        int entityPageSize = platform.entityPageSize(actor, entityId);
        model.addAttribute("entityPageSize", entityPageSize);
        var locationResult = platform.searchLocations(actor, entityId, "", LocationStatus.ALL, locationPage, entityPageSize);
        model.addAttribute("locations", locationResult.entries());
        model.addAttribute("locationHasNext", locationResult.hasNext());
        model.addAttribute("locationPage", locationPage);
        var unitResult = platform.searchOrganizationUnits(actor, entityId, "", OrganizationUnitStatus.ALL, unitPage, entityPageSize);
        model.addAttribute("unitResults", unitResult.entries());
        model.addAttribute("unitHasNext", unitResult.hasNext());
        model.addAttribute("unitPage", unitPage);
        var inbox = platform.inbox(actor, entityId);
        model.addAttribute("inbox", inbox);
        model.addAttribute("unreadCount", inbox.stream().filter(notification -> notification.readAt() == null).count());
        var fiscalResult = platform.searchFiscalPeriods(actor, entityId, "", FiscalPeriodStatus.ALL, fiscalPage, entityPageSize);
        model.addAttribute("fiscalPeriods", fiscalResult.entries());
        model.addAttribute("fiscalHasNext", fiscalResult.hasNext());
        model.addAttribute("fiscalPage", fiscalPage);
        if (actor.role() == Actor.Role.ADMIN) {
            model.addAttribute("audit", platform.searchAudit(actor, "", 0, 10).entries());
            var seriesResult = platform.searchNumberSeries(actor, entityId, "", seriesPage, entityPageSize);
            model.addAttribute("seriesResults", seriesResult.entries());
            model.addAttribute("seriesHasNext", seriesResult.hasNext());
            var personaResult = platform.searchLocalPersonas(actor, "", LocalPersonaStatus.ALL, personaPage, 10);
            model.addAttribute("personaResults", personaResult.entries());
            model.addAttribute("personaHasNext", personaResult.hasNext());
            model.addAttribute("viewerAccess", platform.viewerHasEntityAccess(actor, entityId));
            Map<String, Boolean> personaAccess = new HashMap<>();
            for (var persona : personaResult.entries()) {
                if (persona.role() == Actor.Role.VIEWER && !persona.id().equals("viewer")) {
                    personaAccess.put(persona.id(), platform.personaHasEntityAccess(actor, entityId, persona.id()));
                }
                model.addAttribute("seriesPage", seriesPage);
                model.addAttribute("personaPage", personaPage);
            }
            model.addAttribute("personaAccess", personaAccess);
        }

        return "app/home";
    }

    /**
     * Reports availability after checking the platform's database connection.
     * @return the local health status
     */
    @GetMapping(value = "/health", produces = "text/plain")
    @ResponseBody
    public String health() {
        platform.organizationName();
        return "UP";
    }

    /**
     * Searches the administrator-only audit trail.
     * @param text literal description filter
     * @param actorText literal actor identifier filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return audit search template
     */
    @GetMapping("/audit")
    public String audit(@RequestParam(defaultValue = "") String text,
                        @RequestParam(defaultValue = "") String actorText,
                        @RequestParam(defaultValue = "0") int page,
                        HttpSession session, Model model) {
        try {
            model.addAttribute("result", platform.searchAudit(actor(session), text, actorText, page, 10));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("actorText", actorText);
        model.addAttribute("page", page);
        return "app/audit";
    }

    /**
     * Searches notifications belonging to the selected persona and entity.
     * @param text literal message filter
     * @param readStatus read-state filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return notification search template
     */
    @GetMapping("/notifications")
    public String notifications(@RequestParam(defaultValue = "") String text,
                                @RequestParam(defaultValue = "ALL") NotificationReadStatus readStatus,
                                @RequestParam(defaultValue = "0") int page,
                                HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchNotifications(actor, entityId, text, readStatus, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("readStatus", readStatus);
        model.addAttribute("page", page);
        return "app/notifications";
    }

    /**
     * Searches legal entities accessible to the selected persona.
     * @param text literal reference, name or currency filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return legal-entity search template
     */
    @GetMapping("/entities/search")
    public String searchEntities(@RequestParam(defaultValue = "") String text,
                                 @RequestParam(defaultValue = "0") int page,
                                 HttpSession session, Model model) {
        try {
            model.addAttribute("result", platform.searchLegalEntities(actor(session), text, page, 10));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("page", page);
        return "app/entity-search";
    }

    /**
     * Searches registered personas for administrator management.
     * @param text literal identifier, name or role filter
     * @param status active-state filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return persona search template
     */
    @GetMapping("/personas/search")
    public String searchPersonas(@RequestParam(defaultValue = "") String text,
                                 @RequestParam(defaultValue = "ALL") LocalPersonaStatus status,
                                 @RequestParam(defaultValue = "0") int page,
                                 HttpSession session, Model model) {
        try {
            model.addAttribute("result", platform.searchLocalPersonas(actor(session), text, status, page, 10));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("status", status);
        model.addAttribute("page", page);
        return "app/persona-search";
    }

    /**
     * Searches freely selectable active personas.
     * @param text literal identifier, name or role filter
     * @param page zero-based page number
     * @param model view model
     * @return selectable persona search template
     */
    @GetMapping("/personas/select")
    public String selectablePersonas(@RequestParam(defaultValue = "") String text,
                                     @RequestParam(defaultValue = "0") int page, Model model) {
        try {
            model.addAttribute("result", platform.searchSelectablePersonas(text, page, 10));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("page", page);
        return "app/persona-select";
    }

    /**
     * Searches active recipients for local notification composition.
     * @param text literal identifier, name or role filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return notification composition template
     */
    @GetMapping("/notifications/compose")
    public String notificationCompose(@RequestParam(defaultValue = "") String text,
                                      @RequestParam(defaultValue = "0") int page,
                                      HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchLocalPersonas(actor, text, LocalPersonaStatus.ACTIVE, page, 10));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("page", page);
        return "app/notification-compose";
    }

    /**
     * Searches locations accessible in the selected entity.
     * @param text literal code, name or address filter
     * @param status active-state filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return location search template
     */
    @GetMapping("/locations/search")
    public String searchLocations(@RequestParam(defaultValue = "") String text,
                                  @RequestParam(defaultValue = "ALL") LocationStatus status,
                                  @RequestParam(defaultValue = "0") int page,
                                  HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchLocations(actor, entityId, text, status, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("actor", actor);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("status", status);
        model.addAttribute("page", page);
        return "app/location-search";
    }

    /**
     * Searches organizational units accessible in the selected entity.
     * @param text literal reference or name filter
     * @param status active-state filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return unit search template
     */
    @GetMapping("/units/search")
    public String searchUnits(@RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "ALL") OrganizationUnitStatus status,
                              @RequestParam(defaultValue = "0") int page,
                              HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchOrganizationUnits(actor, entityId, text, status, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("actor", actor);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("status", status);
        model.addAttribute("page", page);
        return "app/unit-search";
    }

    /**
     * Searches fiscal periods accessible in the selected entity.
     * @param text literal name filter
     * @param status open/closed filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return fiscal-period search template
     */
    @GetMapping("/fiscal-period/search")
    public String searchFiscalPeriods(@RequestParam(defaultValue = "") String text,
                                      @RequestParam(defaultValue = "ALL") FiscalPeriodStatus status,
                                      @RequestParam(defaultValue = "0") int page,
                                      HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchFiscalPeriods(actor, entityId, text, status, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("status", status);
        model.addAttribute("page", page);
        return "app/fiscal-search";
    }

    /**
     * Searches number series in the selected entity.
     * @param text literal code or prefix filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return number-series search template
     */
    @GetMapping("/number-series/search")
    public String searchNumberSeries(@RequestParam(defaultValue = "") String text,
                                     @RequestParam(defaultValue = "0") int page,
                                     HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchNumberSeries(actor, entityId, text, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("text", text);
        model.addAttribute("page", page);
        return "app/series-search";
    }

    /**
     * Lists configuration snapshot runs for the selected entity.
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return job history template
     */
    @GetMapping("/jobs")
    public String jobs(@RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.configurationSnapshots(actor, entityId, page, platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        return "app/jobs";
    }

    /**
     * Runs the configuration snapshot for the selected entity.
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to job history
     */
    @PostMapping("/jobs/configuration-snapshot")
    public String runConfigurationSnapshot(HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            try {
                jobRunner.runSnapshot(actor, entityId);
            } catch (JobExecutionException ex) {
                redirect.addFlashAttribute("error", "Configuration snapshot failed. Reference: " + ex.reference());
                return "redirect:/jobs/failures";
            }
            redirect.addFlashAttribute("message", "Configuration snapshot completed.");
            return "redirect:/jobs";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Lists configuration readiness results for the selected entity.
     * @param status readiness outcome filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return readiness history template
     */
    @GetMapping("/jobs/readiness")
    public String readinessHistory(@RequestParam(defaultValue = "ALL") ReadinessStatus status,
                                   @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.configurationReadinessHistory(actor, entityId, status, page, platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        model.addAttribute("status", status);
        model.addAttribute("statuses", ReadinessStatus.values());
        return "app/readiness";
    }

    /**
     * Runs the readiness check and records either outcome.
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to readiness history
     */
    @PostMapping("/jobs/readiness")
    public String runConfigurationReadiness(HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            boolean passed;
            try {
                passed = jobRunner.runReadiness(actor, entityId);
            } catch (JobExecutionException ex) {
                redirect.addFlashAttribute("error", "Readiness check could not run. Reference: " + ex.reference());
                return "redirect:/jobs/failures";
            }
            redirect.addFlashAttribute(passed ? "message" : "error",
                    passed ? "Readiness check passed." : "Readiness check failed; see the recorded counts.");
            return "redirect:/jobs/readiness";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Lists execution failures recorded by standalone monitored jobs.
     * @param referenceText diagnostic reference substring
     * @param jobType optional job filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return failure history template
     */
    @GetMapping("/jobs/failures")
    public String jobFailures(@RequestParam(defaultValue = "") String referenceText,
                              @RequestParam(required = false) PlatformJobType jobType,
                              @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("result", platform.searchJobExecutionFailures(actor, entityId, referenceText, jobType, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        model.addAttribute("referenceText", referenceText);
        model.addAttribute("jobType", jobType);
        model.addAttribute("jobTypes", PlatformJobType.values());
        return "app/job-failures";
    }

    /**
     * Looks up the fiscal period containing a date in the selected entity.
     * @param date requested date
     * @param session local demo session
     * @param model view model
     * @return fiscal date lookup template
     */
    @GetMapping("/fiscal-period/lookup")
    public String fiscalPeriodLookup(@RequestParam LocalDate date, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("period", platform.fiscalPeriodOn(actor, entityId, date).orElse(null));
            model.addAttribute("date", date);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        return "app/fiscal-lookup";
    }

    /**
     * Lists local attachments for the selected entity.
     * @param text literal filename filter
     * @param status archive status filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return attachment list template
     */
    @GetMapping("/attachments")
    public String attachments(@RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "ALL") AttachmentStatus status,
                              @RequestParam(defaultValue = "0") int page, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            int pageSize = platform.entityPageSize(actor, entityId);
            model.addAttribute("result", platform.searchAttachments(actor, entityId, text, status, page, pageSize));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
            model.addAttribute("actor", actor);
            model.addAttribute("locations", platform.searchLocations(actor, entityId, "", LocationStatus.ALL, 0, pageSize).entries());
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        model.addAttribute("text", text);
        model.addAttribute("status", status);
        model.addAttribute("statuses", AttachmentStatus.values());
        return "app/attachments";
    }

    /**
     * Lists attachments assigned to a location in the selected entity.
     * @param id location identifier
     * @param text literal filename filter
     * @param status archive status filter
     * @param page zero-based page number
     * @param session local demo session
     * @param model view model
     * @return attachment list template
     */
    @GetMapping("/locations/attachments")
    public String locationAttachments(@RequestParam long id, @RequestParam(defaultValue = "") String text,
                                      @RequestParam(defaultValue = "ALL") AttachmentStatus status,
                                      @RequestParam(defaultValue = "0") int page,
                                      HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = selectedEntityId(session);
            int pageSize = platform.entityPageSize(actor, entityId);
            model.addAttribute("result", platform.searchLocationAttachments(actor, entityId, id, text, status, page, pageSize));
            model.addAttribute("selectedEntity", platform.legalEntity(actor, entityId));
            model.addAttribute("timeZone", ZoneId.of(platform.entityTimeZone(actor, entityId)));
            model.addAttribute("actor", actor);
            model.addAttribute("locations", platform.searchLocations(actor, entityId, "", LocationStatus.ALL, 0, pageSize).entries());
            model.addAttribute("locationFilter", id);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        model.addAttribute("page", page);
        model.addAttribute("text", text);
        model.addAttribute("status", status);
        model.addAttribute("statuses", AttachmentStatus.values());
        return "app/attachments";
    }

    /**
     * Uploads a local attachment for the selected entity.
     * @param file uploaded file
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to attachment list
     * @throws IOException if the uploaded content cannot be read
     */
    @PostMapping("/attachments")
    public String uploadAttachment(@RequestParam MultipartFile file, HttpSession session, RedirectAttributes redirect)
            throws IOException {
        try {
            if (file.getSize() > 1048576) {
                throw new IllegalArgumentException("Attachment must contain 1 to 1048576 bytes.");
            }
            platform.addAttachment(actor(session), selectedEntityId(session), file.getOriginalFilename(), file.getBytes());
            redirect.addFlashAttribute("message", "Attachment uploaded.");
            return "redirect:/attachments";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Downloads an attachment from the selected entity.
     * @param id attachment identifier
     * @param session local demo session
     * @return download response
     */
    @GetMapping("/attachments/download")
    public ResponseEntity<byte[]> downloadAttachment(@RequestParam long id, HttpSession session) {
        try {
            var content = platform.attachment(actor(session), selectedEntityId(session), id);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(content.filename()).build().toString())
                    .header("X-Content-Type-Options", "nosniff")
                    .body(content.bytes());
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        }
    }

    /**
     * Archives or restores an attachment in the selected entity.
     * @param id attachment identifier
     * @param archived desired archive state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the attachment list
     */
    @PostMapping("/attachments/archive")
    public String archiveAttachment(@RequestParam long id, @RequestParam boolean archived,
                                    HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setAttachmentArchived(actor(session), selectedEntityId(session), id, archived);
            redirect.addFlashAttribute("message", "Attachment status saved.");
            return "redirect:/attachments";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Assigns an attachment to a location in the selected entity.
     * @param id attachment identifier
     * @param locationId optional location identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to attachment list
     */
    @PostMapping("/attachments/location")
    public String assignAttachmentLocation(@RequestParam long id, @RequestParam(required = false) Long locationId,
                                           HttpSession session, RedirectAttributes redirect) {
        try {
            platform.assignAttachmentLocation(actor(session), selectedEntityId(session), id, locationId);
            redirect.addFlashAttribute("message", "Attachment location saved.");
            return "redirect:/attachments";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/";
        }
    }

    /**
     * Selects a registered local persona for the session.
     * @param persona submitted persona identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the landing page
     */
    @PostMapping("/persona")
    public String selectPersona(@RequestParam String persona, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.localActor(persona);
            session.setAttribute("persona", persona);
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a local persona as an administrator.
     * @param id stable identifier
     * @param name display name
     * @param role role name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to dashboard
     */
    @PostMapping("/personas")
    public String createPersona(@RequestParam String id, @RequestParam String name, @RequestParam String role,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            Actor.Role parsed;
            try {
                parsed = Actor.Role.valueOf(role);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Choose a persona role.", ex);
            }
            platform.createLocalPersona(actor(session), id, name, parsed);
            redirect.addFlashAttribute("message", "Local persona created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames a registered persona.
     * @param personaId persona identifier
     * @param name display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to dashboard
     */
    @PostMapping("/personas/rename")
    public String renamePersona(@RequestParam String personaId, @RequestParam String name,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameLocalPersona(actor(session), personaId, name);
            redirect.addFlashAttribute("message", "Persona name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Activates or deactivates a registered persona.
     * @param personaId persona identifier
     * @param active desired state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to dashboard
     */
    @PostMapping("/personas/status")
    public String setPersonaActive(@RequestParam String personaId, @RequestParam boolean active,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setLocalPersonaActive(actor(session), personaId, active);
            redirect.addFlashAttribute("message", "Persona status saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes a registered persona's role.
     * @param personaId persona identifier
     * @param role desired role
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to dashboard
     */
    @PostMapping("/personas/role")
    public String setPersonaRole(@RequestParam String personaId, @RequestParam String role,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            Actor.Role parsed;
            try {
                parsed = Actor.Role.valueOf(role);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Choose a persona role.", ex);
            }
            platform.setLocalPersonaRole(actor(session), personaId, parsed);
            redirect.addFlashAttribute("message", "Persona role saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes a viewer persona's membership in the selected entity.
     * @param personaId viewer identifier
     * @param allowed desired membership
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to dashboard
     */
    @PostMapping("/personas/entity-access")
    public String setPersonaAccess(@RequestParam String personaId, @RequestParam boolean allowed,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setPersonaEntityAccess(actor(session), selectedEntityId(session), personaId, allowed);
            redirect.addFlashAttribute("message", "Persona entity access saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Selects an existing legal entity in the current demo session.
     * @param id legal entity identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/select")
    public String selectEntity(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.legalEntity(actor(session), id);
            session.setAttribute("entityId", id);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a fictional legal entity as an administrator.
     * @param code unique reference
     * @param name display name
     * @param currency functional currency
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity")
    public String createEntity(@RequestParam String code, @RequestParam String name,
                               @RequestParam String currency, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createLegalEntity(actor(session), code, name, currency);
            redirect.addFlashAttribute("message", "Legal entity created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates the optional fictional platform sample once.
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/platform-sample")
    public String createPlatformSample(HttpSession session, RedirectAttributes redirect) {
        try {
            long entity = platform.createPlatformSample(actor(session));
            redirect.addFlashAttribute("message", "Platform sample ready (entity ID " + entity + "). Select KS-DEMO to explore it.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames the selected legal entity as an administrator.
     * @param name new display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/rename")
    public String renameEntity(@RequestParam String name, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameLegalEntity(actor(session), selectedEntityId(session), name);
            redirect.addFlashAttribute("message", "Legal entity name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the selected entity's display time zone.
     * @param timeZone UTC or an IANA time zone ID
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/time-zone")
    public String setTimeZone(@RequestParam String timeZone, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setEntityTimeZone(actor(session), selectedEntityId(session), timeZone);
            redirect.addFlashAttribute("message", "Entity time zone saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the selected entity's page size.
     * @param pageSize configured number of entries
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/page-size")
    public String setPageSize(@RequestParam int pageSize, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setEntityPageSize(actor(session), selectedEntityId(session), pageSize);
            redirect.addFlashAttribute("message", "Entity page size saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes viewer membership for the selected entity.
     * @param allowed desired viewer access
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/entity/viewer-access")
    public String setViewerAccess(@RequestParam boolean allowed, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setViewerEntityAccess(actor(session), selectedEntityId(session), allowed);
            redirect.addFlashAttribute("message", "Viewer entity access saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates an organizational unit in the selected entity.
     * @param code unit reference
     * @param name display name
     * @param parentId optional parent unit
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units")
    public String createUnit(@RequestParam String code, @RequestParam String name,
                             @RequestParam(required = false) Long parentId,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createOrganizationUnit(actor(session), selectedEntityId(session), code, name, parentId);
            redirect.addFlashAttribute("message", "Organization unit created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Moves an organizational unit in the selected entity.
     * @param id unit identifier
     * @param parentId optional new parent
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units/move")
    public String moveUnit(@RequestParam long id, @RequestParam(required = false) Long parentId,
                           HttpSession session, RedirectAttributes redirect) {
        try {
            platform.moveOrganizationUnit(actor(session), selectedEntityId(session), id, parentId);
            redirect.addFlashAttribute("message", "Organization unit parent saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames an organizational unit in the selected entity.
     * @param id unit identifier
     * @param name display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units/rename")
    public String renameUnit(@RequestParam long id, @RequestParam String name,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameOrganizationUnit(actor(session), selectedEntityId(session), id, name);
            redirect.addFlashAttribute("message", "Organization unit name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the status of an organizational unit in the selected entity.
     * @param id unit identifier
     * @param active desired state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/units/status")
    public String setUnitActive(@RequestParam long id, @RequestParam boolean active,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setOrganizationUnitActive(actor(session), selectedEntityId(session), id, active);
            redirect.addFlashAttribute("message", "Organization unit status saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a location owned by the selected entity.
     * @param code location reference
     * @param name display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations")
    public String createLocation(@RequestParam String code, @RequestParam String name,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createLocation(actor(session), selectedEntityId(session), code, name);
            redirect.addFlashAttribute("message", "Location created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Renames a location in the selected entity.
     * @param id location identifier
     * @param name new display name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/rename")
    public String renameLocation(@RequestParam long id, @RequestParam String name,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            platform.renameLocation(actor(session), selectedEntityId(session), id, name);
            redirect.addFlashAttribute("message", "Location name saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Changes the active state of a location in the selected entity.
     * @param id location identifier
     * @param active desired state
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/status")
    public String setLocationActive(@RequestParam long id, @RequestParam boolean active,
                                    HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setLocationActive(actor(session), selectedEntityId(session), id, active);
            redirect.addFlashAttribute("message", "Location status saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Assigns a location to a unit in the selected entity.
     * @param id location identifier
     * @param unitId optional unit identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/unit")
    public String assignLocationUnit(@RequestParam long id, @RequestParam(required = false) Long unitId,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            platform.assignLocationUnit(actor(session), selectedEntityId(session), id, unitId);
            redirect.addFlashAttribute("message", "Location unit saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Sets the address of a location in the selected entity.
     * @param id location identifier
     * @param address address text, or empty to clear
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/locations/address")
    public String setLocationAddress(@RequestParam long id, @RequestParam String address,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            platform.setLocationAddress(actor(session), selectedEntityId(session), id, address);
            redirect.addFlashAttribute("message", "Location address saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Sends a local notification in the selected entity.
     * @param recipient local recipient
     * @param message notification text
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/notifications")
    public String sendNotification(@RequestParam String recipient, @RequestParam String message,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            platform.sendNotification(actor(session), selectedEntityId(session), recipient, message);
            redirect.addFlashAttribute("message", "Local notification sent.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Marks a notification belonging to the current session persona and entity read.
     * @param id notification identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/notifications/read")
    public String readNotification(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.markNotificationRead(actor(session), selectedEntityId(session), id);
            redirect.addFlashAttribute("message", "Notification marked read.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates a number series in the selected entity.
     * @param code series code
     * @param prefix reference prefix
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/number-series")
    public String createNumberSeries(@RequestParam String code, @RequestParam String prefix,
                                     HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createNumberSeries(actor(session), selectedEntityId(session), code, prefix);
            redirect.addFlashAttribute("message", "Number series created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Allocates or retrieves a number using a caller-supplied retry key.
     * @param code series code
     * @param requestKey stable retry key
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/number-series/allocate")
    public String allocateNumber(@RequestParam String code, @RequestParam String requestKey,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            String reference = platform.allocateNumber(actor(session), selectedEntityId(session), code, requestKey);
            redirect.addFlashAttribute("message", "Allocated reference: " + reference);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Creates an open fiscal period in the selected entity.
     * @param name period name
     * @param startsOn inclusive start
     * @param endsOn inclusive end
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/fiscal-period")
    public String createFiscalPeriod(@RequestParam String name, @RequestParam LocalDate startsOn,
                                     @RequestParam LocalDate endsOn, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.createFiscalPeriod(actor(session), selectedEntityId(session), name, startsOn, endsOn);
            redirect.addFlashAttribute("message", "Fiscal period created.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    /**
     * Closes an open period in the selected entity.
     * @param id period identifier
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the dashboard
     */
    @PostMapping("/fiscal-period/close")
    public String closeFiscalPeriod(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.closeFiscalPeriod(actor(session), selectedEntityId(session), id);
            redirect.addFlashAttribute("message", "Fiscal period closed.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    private long selectedEntityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Long id ? id : 1L;
    }

    /**
     * Changes the organization as the session's administrator.
     * @param name requested organization name
     * @param session local demo session
     * @param redirect flash messages
     * @return redirect to the landing page
     */
    @PostMapping("/organization")
    public String rename(@RequestParam String name, HttpSession session, RedirectAttributes redirect) {
        try {
            platform.rename(actor(session), name);
            redirect.addFlashAttribute("message", "Organization updated.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/";
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String id ? id : "viewer");
    }
}
