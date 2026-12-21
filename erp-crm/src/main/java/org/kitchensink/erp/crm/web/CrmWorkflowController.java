// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.web;

import jakarta.servlet.http.HttpSession;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.ActivityStatus;
import org.kitchensink.erp.crm.api.ActivityType;
import org.kitchensink.erp.crm.api.CampaignStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.crm.api.CrmWorkflowService;
import org.kitchensink.erp.crm.api.LeadStatus;
import org.kitchensink.erp.crm.api.OpportunityStage;
import org.kitchensink.erp.foundation.api.Actor;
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

/** Renders CRM lead, pipeline, activity, territory and campaign workflows. */
@Controller
public class CrmWorkflowController {
    private final CrmWorkflowService workflows;
    private final PlatformService platform;
    private final CrmService crm;

    /**
     * Creates CRM workflow routes.
     * @param workflows public CRM workflow use cases
     * @param platform local persona and entity access
     * @param crm account search for account selectors
     */
    public CrmWorkflowController(CrmWorkflowService workflows, PlatformService platform, CrmService crm) {
        this.workflows = workflows;
        this.platform = platform;
        this.crm = crm;
    }

    /** Lists and creates entity-scoped leads. */
    @GetMapping("/crm/leads")
    public String leads(@RequestParam(defaultValue = "") String text,
                        @RequestParam(required = false) LeadStatus status,
                        @RequestParam(defaultValue = "0") int page,
                        HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("statuses", LeadStatus.values());
            model.addAttribute("leads", workflows.searchLeads(actor, entityId, text, status, page, 20));
            model.addAttribute("page", page);
            model.addAttribute("accountTypes", AccountType.values());
            return "crm/leads";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a lead and its lifecycle history. */
    @GetMapping("/crm/leads/{id}")
    public String lead(@PathVariable long id, HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("lead", workflows.lead(actor, entityId, id));
            model.addAttribute("history", workflows.leadHistory(actor, entityId, id));
            return "crm/lead";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a lead and redirects to its detail. */
    @PostMapping("/crm/leads/create")
    public String createLead(@RequestParam String reference, @RequestParam String name,
                             @RequestParam(defaultValue = "") String organizationName,
                             @RequestParam AccountType accountType, @RequestParam(defaultValue = "") String email,
                             @RequestParam(defaultValue = "") String phone,
                             @RequestParam(defaultValue = "") String source,
                             HttpSession session, RedirectAttributes redirect) {
        try {
            long id = workflows.createLead(actor(session), entityId(session), reference, name,
                    organizationName, accountType, email, phone, source);
            redirect.addFlashAttribute("message", "Lead created.");
            return "redirect:/crm/leads/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/crm/leads";
        }
    }

    /** Qualifies or disqualifies a new lead. */
    @PostMapping("/crm/leads/qualify")
    public String qualifyLead(@RequestParam long id, @RequestParam boolean qualified,
                              HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.qualifyLead(actor(session), entityId(session), id, qualified),
                "/crm/leads/" + id, "Lead status recorded.", redirect);
    }

    /** Displays the explicit lead-conversion confirmation. */
    @GetMapping("/crm/leads/{id}/convert")
    public String leadConversionPreview(@PathVariable long id, HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            var lead = workflows.lead(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("lead", lead);
            model.addAttribute("existingAccountId", lead.convertedAccountId());
            model.addAttribute("customerIdentifier", lead.convertedAccountId() == null
                    ? "LEAD-" + lead.id()
                    : crm.account(actor, entityId, lead.convertedAccountId()).customerIdentifier());
            return "crm/lead-convert";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        }
    }

    /** Converts a qualified lead only after explicit confirmation. */
    @PostMapping("/crm/leads/convert")
    public String convertLead(@RequestParam long id, @RequestParam(defaultValue = "false") boolean confirm,
                              HttpSession session, RedirectAttributes redirect) {
        if (!confirm) {
            redirect.addFlashAttribute("error", "Confirm the lead conversion before applying it.");
            return "redirect:/crm/leads/" + id;
        }
        try {
            long accountId = workflows.convertLead(actor(session), entityId(session), id);
            redirect.addFlashAttribute("message", "Lead converted to an account and contact.");
            return "redirect:/crm/accounts/" + accountId;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/crm/leads/" + id;
        }
    }

    /** Lists the entity pipeline and offers opportunity creation. */
    @GetMapping("/crm/opportunities")
    public String opportunities(@RequestParam(defaultValue = "") String text,
                                @RequestParam(required = false) OpportunityStage stage,
                                @RequestParam(defaultValue = "0") int page,
                                HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("stage", stage);
            model.addAttribute("stages", OpportunityStage.values());
            var opportunities = workflows.searchOpportunities(actor, entityId, text, stage, page, 20);
            model.addAttribute("opportunities", opportunities);
            model.addAttribute("opportunityHistory", opportunities.entries().stream().collect(
                    java.util.stream.Collectors.toMap(opportunity -> opportunity.id(),
                            opportunity -> workflows.opportunityHistory(actor, entityId, opportunity.id()))));
            model.addAttribute("opportunityRevisions", opportunities.entries().stream().collect(
                    java.util.stream.Collectors.toMap(opportunity -> opportunity.id(),
                            opportunity -> workflows.opportunityRevisions(actor, entityId, opportunity.id()))));
            model.addAttribute("accounts", platformAccounts(actor, entityId));
            model.addAttribute("page", page);
            return "crm/opportunities";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates an illustrative opportunity in the entity's functional currency. */
    @PostMapping("/crm/opportunities/create")
    public String createOpportunity(@RequestParam long accountId, @RequestParam String reference,
                                    @RequestParam String name, @RequestParam java.math.BigDecimal estimatedValue,
                                    @RequestParam java.time.LocalDate expectedCloseDate,
                                    HttpSession session, RedirectAttributes redirect) {
        try {
            long id = workflows.createOpportunity(actor(session), entityId(session), accountId,
                    reference, name, estimatedValue, expectedCloseDate);
            redirect.addFlashAttribute("message", "Pipeline opportunity created.");
            return "redirect:/crm/opportunities";
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/crm/opportunities";
        }
    }

    /** Advances a pipeline stage and redirects to the board. */
    @PostMapping("/crm/opportunities/stage")
    public String opportunityStage(@RequestParam long id, @RequestParam OpportunityStage stage,
                                   HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.changeOpportunityStage(actor(session), entityId(session), id, stage),
                "/crm/opportunities", "Opportunity stage updated.", redirect);
    }

    /** Amends an open opportunity's estimate and expected close date. */
    @PostMapping("/crm/opportunities/amend")
    public String amendOpportunity(@RequestParam long id, @RequestParam java.math.BigDecimal estimatedValue,
                                   @RequestParam java.time.LocalDate expectedCloseDate,
                                   HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.amendOpportunity(actor(session), entityId(session), id,
                        estimatedValue, expectedCloseDate),
                "/crm/opportunities", "Opportunity estimate updated; previous values were retained.", redirect);
    }

    /** Lists the entity activity timeline and follow-up tasks. */
    @GetMapping("/crm/activities")
    public String activities(@RequestParam(defaultValue = "") String text,
                             @RequestParam(required = false) Long accountId,
                             @RequestParam(required = false) ActivityStatus status,
                             @RequestParam(defaultValue = "0") int page,
                             HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("accountId", accountId);
            model.addAttribute("status", status);
            model.addAttribute("statuses", ActivityStatus.values());
            model.addAttribute("types", ActivityType.values());
            var activities = workflows.searchActivities(actor, entityId, text, accountId, status, page, 20);
            model.addAttribute("activities", activities);
            model.addAttribute("activityHistory", activities.entries().stream().collect(
                    java.util.stream.Collectors.toMap(activity -> activity.id(),
                            activity -> workflows.activityHistory(actor, entityId, activity.id()))));
            model.addAttribute("accounts", platformAccounts(actor, entityId));
            model.addAttribute("page", page);
            return "crm/activities";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Records a local activity or follow-up without sending communications. */
    @PostMapping("/crm/activities/create")
    public String createActivity(@RequestParam(required = false) Long accountId,
                                 @RequestParam(required = false) Long leadId,
                                 @RequestParam(required = false) Long opportunityId,
                                 @RequestParam ActivityType type, @RequestParam String subject,
                                 @RequestParam(defaultValue = "") String details,
                                 @RequestParam(required = false) java.time.LocalDate dueDate,
                                 @RequestParam(required = false) java.time.LocalDate followUpDate,
                                 HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.recordActivity(actor(session), entityId(session), accountId, leadId,
                        opportunityId, type, subject, details, dueDate, followUpDate),
                "/crm/activities", "Activity recorded locally.", redirect);
    }

    /** Completes an open activity. */
    @PostMapping("/crm/activities/complete")
    public String completeActivity(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.completeActivity(actor(session), entityId(session), id),
                "/crm/activities", "Activity completed.", redirect);
    }

    /** Cancels an open activity. */
    @PostMapping("/crm/activities/cancel")
    public String cancelActivity(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.cancelActivity(actor(session), entityId(session), id),
                "/crm/activities", "Activity cancelled.", redirect);
    }

    /** Lists, creates, deactivates and assigns CRM territories. */
    @GetMapping("/crm/territories")
    public String territories(@RequestParam(defaultValue = "") String text,
                              @RequestParam(required = false) Boolean active,
                              @RequestParam(defaultValue = "0") int page,
                              HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("active", active);
            var territories = workflows.searchTerritories(actor, entityId, text, active, page, 20);
            model.addAttribute("territories", territories);
            model.addAttribute("territoryHistory", territories.entries().stream().collect(
                    java.util.stream.Collectors.toMap(territory -> territory.id(),
                            territory -> workflows.territoryHistory(actor, entityId, territory.id()))));
            model.addAttribute("accounts", platformAccounts(actor, entityId));
            model.addAttribute("page", page);
            return "crm/territories";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a territory. */
    @PostMapping("/crm/territories/create")
    public String createTerritory(@RequestParam String reference, @RequestParam String name,
                                  HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.createTerritory(actor(session), entityId(session), reference, name),
                "/crm/territories", "Territory created.", redirect);
    }

    /** Changes territory availability. */
    @PostMapping("/crm/territories/status")
    public String territoryStatus(@RequestParam long id, @RequestParam boolean active,
                                  HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.setTerritoryActive(actor(session), entityId(session), id, active),
                "/crm/territories", "Territory status updated.", redirect);
    }

    /** Assigns or clears an account territory. */
    @PostMapping("/crm/territories/assign")
    public String assignTerritory(@RequestParam long accountId,
                                  @RequestParam(defaultValue = "") String territoryId,
                                  HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.assignTerritory(actor(session), entityId(session), accountId,
                        optionalId(territoryId)),
                "/crm/accounts/" + accountId, "Account territory assignment updated.", redirect);
    }

    /** Lists and creates local campaign segment plans. */
    @GetMapping("/crm/campaigns")
    public String campaigns(@RequestParam(defaultValue = "") String text,
                            @RequestParam(required = false) CampaignStatus status,
                            @RequestParam(defaultValue = "0") int page,
                            HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("statuses", CampaignStatus.values());
            model.addAttribute("campaigns", workflows.searchCampaigns(actor, entityId, text, status, page, 20));
            model.addAttribute("accountTypes", AccountType.values());
            model.addAttribute("page", page);
            return "crm/campaigns";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a draft local campaign. */
    @PostMapping("/crm/campaigns/create")
    public String createCampaign(@RequestParam String reference, @RequestParam String name,
                                 @RequestParam(required = false) AccountType targetType,
                                 HttpSession session, RedirectAttributes redirect) {
        try {
            long id = workflows.createCampaign(actor(session), entityId(session), reference, name, targetType);
            redirect.addFlashAttribute("message", "Campaign draft created.");
            return "redirect:/crm/campaigns/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/crm/campaigns";
        }
    }

    /** Shows campaign criteria, preview/current snapshot and lifecycle history. */
    @GetMapping("/crm/campaigns/{id}")
    public String campaign(@PathVariable long id, @RequestParam(defaultValue = "") String text,
                           @RequestParam(defaultValue = "0") int page,
                           HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("campaign", workflows.campaign(actor, entityId, id));
            model.addAttribute("members", workflows.previewCampaignSegment(actor, entityId, id, text, page, 20));
            model.addAttribute("history", workflows.campaignHistory(actor, entityId, id));
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            return "crm/campaign";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Activates a consent-gated local campaign snapshot; no message is sent. */
    @PostMapping("/crm/campaigns/activate")
    public String activateCampaign(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.activateCampaign(actor(session), entityId(session), id),
                "/crm/campaigns/" + id, "Campaign segment activated locally; no communication was sent.", redirect);
    }

    /** Closes a campaign without deleting its membership snapshot. */
    @PostMapping("/crm/campaigns/close")
    public String closeCampaign(@RequestParam long id, HttpSession session, RedirectAttributes redirect) {
        return command(() -> workflows.closeCampaign(actor(session), entityId(session), id),
                "/crm/campaigns/" + id, "Campaign closed.", redirect);
    }

    private java.util.List<org.kitchensink.erp.crm.api.CrmAccount> platformAccounts(Actor actor, long entityId) {
        return crm.searchAccounts(actor, entityId, "", 0, 100).entries();
    }

    private String command(Runnable operation, String path, String success, RedirectAttributes redirect) {
        try {
            operation.run();
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:" + path;
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        try {
            return platform.localActor(selected instanceof String id ? id : "viewer");
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The selected local persona is unavailable.", ex);
        }
    }

    private long entityId(HttpSession session) {
        Object value = session.getAttribute("entityId");
        return value instanceof Number number ? number.longValue() : 1L;
    }

    private static Long optionalId(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid identifier.", ex);
        }
    }
}
