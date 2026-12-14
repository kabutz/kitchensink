// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.NotificationReadStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.projects.api.Project;
import org.kitchensink.erp.projects.api.ProjectMilestone;
import org.kitchensink.erp.projects.api.ProjectMilestoneStatus;
import org.kitchensink.erp.projects.api.ProjectPage;
import org.kitchensink.erp.projects.api.ProjectStatus;
import org.kitchensink.erp.projects.api.ProjectTask;
import org.kitchensink.erp.projects.api.ProjectTaskStatus;
import org.kitchensink.erp.projects.api.ProjectsService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpSession;

/** Server-rendered project portfolio and work-breakdown operations. */
@Controller
public class ProjectsController {
    private static final int PAGE_SIZE = 20;

    private final ProjectsService projects;
    private final PlatformService platform;
    private final CrmService crm;

    /** Creates the web adapter. */
    public ProjectsController(ProjectsService projects, PlatformService platform, CrmService crm) {
        this.projects = projects;
        this.platform = platform;
        this.crm = crm;
    }

    /** Lists searchable projects and customer accounts available for a new project. */
    @GetMapping("/projects")
    public String portfolio(@RequestParam(defaultValue = "") String q,
                            @RequestParam(defaultValue = "0") int page,
                            HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        addShell(actor, entityId, session, model);
        model.addAttribute("projectsPage", projects.searchProjects(actor, entityId, q, ProjectStatus.ACTIVE,
                page, PAGE_SIZE));
        model.addAttribute("query", q);
        model.addAttribute("page", page);
        List<CrmAccount> customers = crm.searchAccounts(actor, entityId, "", 0, 100).entries().stream()
                .filter(account -> account.customerIdentifier() != null
                        && !account.customerIdentifier().isBlank() && account.mergedIntoAccountId() == null)
                .toList();
        model.addAttribute("customerAccounts", customers);
        return "projects/index";
    }

    /** Shows a project work breakdown and its dependency graph. */
    @GetMapping("/projects/{projectId}")
    public String detail(@PathVariable long projectId,
                         @RequestParam(defaultValue = "") String q,
                         @RequestParam(defaultValue = "0") int page,
                         HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        addShell(actor, entityId, session, model);
        Project project = projects.project(actor, entityId, projectId);
        ProjectPage<ProjectTask> tasksPage = projects.searchTasks(actor, entityId, projectId, q, page, 100);
        List<ProjectTask> tasks = tasksPage.entries();
        List<ProjectMilestone> milestones = projects.searchMilestones(actor, entityId, projectId, "", 0, 100).entries();
        List<ProjectMilestone> plannedMilestones = milestones.stream()
                .filter(milestone -> milestone.status() == ProjectMilestoneStatus.PLANNED).toList();
        Map<Long, List<ProjectTask>> milestoneTasks = new HashMap<>();
        for (ProjectMilestone milestone : milestones) {
            milestoneTasks.put(milestone.id(), projects.milestoneTasks(actor, entityId, projectId, milestone.id()));
        }
        model.addAttribute("project", project);
        model.addAttribute("tasksPage", tasksPage);
        model.addAttribute("resourceAllocationsPage",
                projects.searchResourceAllocations(actor, entityId, projectId, "", 0, 100));
        model.addAttribute("changeRequestsPage",
                projects.searchChangeRequests(actor, entityId, projectId, "", 0, 100));
        model.addAttribute("dependencies", projects.taskDependencies(actor, entityId, projectId));
        model.addAttribute("milestonesPage", milestones);
        model.addAttribute("plannedMilestones", plannedMilestones);
        model.addAttribute("milestoneTasks", milestoneTasks);
        model.addAttribute("billingPreviewsPage", projects.billingPreviews(actor, entityId, projectId, 0, 100));
        if (actor.role() == Actor.Role.ADMIN) {
            model.addAttribute("costSummary", projects.costSummary(actor, entityId, projectId));
            model.addAttribute("costSnapshotsPage", projects.searchCostSnapshots(actor, entityId, projectId, 0, 100));
        }
        model.addAttribute("query", q);
        model.addAttribute("page", page);
        return "projects/detail";
    }

    /** Creates a project and redirects to its detail page. */
    @PostMapping("/projects")
    public String createProject(@RequestParam String reference, @RequestParam String name,
                                @RequestParam long customerAccountId, @RequestParam LocalDate startsOn,
                                @RequestParam LocalDate endsOn, @RequestParam BigDecimal budgetAmount,
                                @RequestParam String idempotencyKey, HttpSession session,
                                RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            long projectId = projects.createProject(actor, entityId, reference, name, customerAccountId,
                    startsOn, endsOn, budgetAmount, idempotencyKey);
            redirect.addFlashAttribute("message", "Project created.");
            return "redirect:/projects/" + projectId;
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/projects";
        }
    }

    /** Adds a planned task to an active project. */
    @PostMapping("/projects/{projectId}/tasks")
    public String addTask(@PathVariable long projectId, @RequestParam String reference,
                          @RequestParam String name, @RequestParam(required = false) Long parentTaskId,
                          @RequestParam LocalDate startsOn, @RequestParam LocalDate endsOn,
                          @RequestParam BigDecimal plannedHours, HttpSession session,
                          RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.addTask(actor, entityId, projectId, reference, name, parentTaskId,
                    startsOn, endsOn, plannedHours);
            redirect.addFlashAttribute("message", "Task added to the work breakdown.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Adds an immutable planning assignment without creating Workforce attendance. */
    @PostMapping("/projects/{projectId}/resource-allocations")
    public String createResourceAllocation(@PathVariable long projectId, @RequestParam long taskId,
                                           @RequestParam String reference,
                                           @RequestParam String resourceReference,
                                           @RequestParam LocalDate startsOn, @RequestParam LocalDate endsOn,
                                           @RequestParam BigDecimal allocatedHours,
                                           @RequestParam String idempotencyKey, HttpSession session,
                                           RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.createResourceAllocation(actor, entityId, projectId, taskId, reference,
                    resourceReference, startsOn, endsOn, allocatedHours, idempotencyKey);
            redirect.addFlashAttribute("message", "Task resource allocation recorded as a planning snapshot.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Submits a budget/schedule amendment request without changing the project until approved. */
    @PostMapping("/projects/{projectId}/change-requests")
    public String submitChangeRequest(@PathVariable long projectId, @RequestParam String reference,
                                      @RequestParam String reason, @RequestParam BigDecimal budgetDelta,
                                      @RequestParam LocalDate requestedEndsOn,
                                      @RequestParam String idempotencyKey, HttpSession session,
                                      RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.submitChangeRequest(actor, entityId, projectId, reference, reason,
                    budgetDelta, requestedEndsOn, idempotencyKey);
            redirect.addFlashAttribute("message", "Project change request submitted for approval.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Records approval or rejection of a submitted project change request. */
    @PostMapping("/projects/{projectId}/change-requests/{changeRequestId}/resolve")
    public String resolveChangeRequest(@PathVariable long projectId, @PathVariable long changeRequestId,
                                       @RequestParam boolean approve, @RequestParam String resolutionNote,
                                       @RequestParam String idempotencyKey, HttpSession session,
                                       RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.resolveChangeRequest(actor, entityId, projectId, changeRequestId,
                    approve, resolutionNote, idempotencyKey);
            redirect.addFlashAttribute("message", approve
                    ? "Project change request approved." : "Project change request rejected.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Adds a task dependency to an active project. */
    @PostMapping("/projects/{projectId}/dependencies")
    public String addDependency(@PathVariable long projectId,
                                @RequestParam long predecessorTaskId,
                                @RequestParam long successorTaskId,
                                HttpSession session, RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.addTaskDependency(actor, entityId, projectId, predecessorTaskId, successorTaskId);
            redirect.addFlashAttribute("message", "Task dependency recorded.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Changes a task through its allowed project execution lifecycle. */
    @PostMapping("/projects/{projectId}/tasks/{taskId}/status")
    public String changeTaskStatus(@PathVariable long projectId, @PathVariable long taskId,
                                   @RequestParam ProjectTaskStatus status, HttpSession session,
                                   RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.changeTaskStatus(actor, entityId, projectId, taskId, status);
            redirect.addFlashAttribute("message", "Task status updated.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Adds a fixed-contract-amount milestone to the project. */
    @PostMapping("/projects/{projectId}/milestones")
    public String createMilestone(@PathVariable long projectId, @RequestParam String reference,
                                  @RequestParam String name, @RequestParam LocalDate dueOn,
                                  @RequestParam BigDecimal billingAmount, HttpSession session,
                                  RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.createMilestone(actor, entityId, projectId, reference, name, dueOn, billingAmount);
            redirect.addFlashAttribute("message", "Project milestone added.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Links a task in the selected project to a planned milestone. */
    @PostMapping("/projects/{projectId}/milestone-tasks")
    public String linkMilestoneTask(@PathVariable long projectId, @RequestParam long milestoneId,
                                    @RequestParam long taskId, HttpSession session,
                                    RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.linkMilestoneTask(actor, entityId, projectId, milestoneId, taskId);
            redirect.addFlashAttribute("message", "Task linked to milestone.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Records milestone acceptance after linked tasks are complete. */
    @PostMapping("/projects/{projectId}/milestones/{milestoneId}/accept")
    public String acceptMilestone(@PathVariable long projectId, @PathVariable long milestoneId,
                                  @RequestParam LocalDate acceptedOn, @RequestParam String acceptanceNote,
                                  @RequestParam String idempotencyKey, HttpSession session,
                                  RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.acceptMilestone(actor, entityId, projectId, milestoneId,
                    acceptedOn, acceptanceNote, idempotencyKey);
            redirect.addFlashAttribute("message", "Milestone accepted.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    /** Captures a non-posting eligibility snapshot for an accepted milestone. */
    @PostMapping("/projects/{projectId}/milestones/{milestoneId}/billing-preview")
    public String createBillingPreview(@PathVariable long projectId, @PathVariable long milestoneId,
                                       @RequestParam String idempotencyKey, HttpSession session,
                                       RedirectAttributes redirect) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        try {
            projects.createMilestoneBillingPreview(actor, entityId, projectId, milestoneId, idempotencyKey);
            redirect.addFlashAttribute("message", "Non-posting billing eligibility preview captured.");
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/projects/" + projectId;
    }

    private void addShell(Actor actor, long entityId, HttpSession session, Model model) {
        LegalEntity selected;
        try {
            selected = platform.legalEntity(actor, entityId);
        } catch (SecurityException ex) {
            entityId = 1L;
            session.setAttribute("entityId", entityId);
            selected = platform.legalEntity(actor, entityId);
        }
        var entityPage = platform.searchLegalEntities(actor, "", 0, 10);
        List<LegalEntity> entities = new ArrayList<>(entityPage.entries());
        long selectedId = selected.id();
        if (entities.stream().noneMatch(entity -> entity.id() == selectedId)) {
            entities.add(selected);
        }
        var personaPage = platform.searchSelectablePersonas("", 0, 10);
        List<?> personaChoices = new ArrayList<>(personaPage.entries());
        model.addAttribute("actor", actor);
        model.addAttribute("currentPersona", platform.selectablePersona(actor.id()));
        model.addAttribute("personaChoices", personaChoices);
        model.addAttribute("selectedEntity", selected);
        model.addAttribute("entities", entities);
        model.addAttribute("unreadCount", platform.searchNotifications(actor, selected.id(), "",
                NotificationReadStatus.UNREAD, 0, 100).entries().size());
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        try {
            return platform.localActor(selected instanceof String id ? id : "viewer");
        } catch (IllegalArgumentException ex) {
            session.setAttribute("persona", "viewer");
            return platform.localActor("viewer");
        }
    }

    private long selectedEntityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        return selected instanceof Long id ? id : 1L;
    }
}
