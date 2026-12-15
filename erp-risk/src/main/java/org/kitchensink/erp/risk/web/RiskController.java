// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.stream.Collectors;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.risk.api.RiskItemStatus;
import org.kitchensink.erp.risk.api.RiskService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Risk heatmap, credit exposure, concentration, incidents, mitigations and scenarios. */
@Controller
public class RiskController {
    private final RiskService risk;
    private final PlatformService platform;
    private final Clock clock;

    /** Creates risk routes using public module APIs only. */
    public RiskController(RiskService risk, PlatformService platform) {
        this.risk = risk;
        this.platform = platform;
        this.clock = Clock.systemUTC();
    }

    /** Risk register heatmap/list and score summary. */
    @GetMapping("/risk")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) RiskItemStatus status,
                       @RequestParam(defaultValue = "0") int page,
                       HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            LocalDate asOf = LocalDate.now(clock.withZone(ZoneOffset.UTC));
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("items", risk.searchRiskItems(actor, entityId, text, status, page, size));
            model.addAttribute("score", risk.score(actor, entityId, asOf));
            model.addAttribute("settings", risk.settings(actor, entityId));
            model.addAttribute("asOf", asOf);
            model.addAttribute("statuses", RiskItemStatus.values());
            return "risk/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a DRAFT risk item. */
    @PostMapping("/risk/items")
    public String createItem(@RequestParam String category, @RequestParam String title,
                             @RequestParam String description,
                             @RequestParam int inherentLikelihood,
                             @RequestParam int inherentImpact,
                             HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = risk.createRiskItem(actor, entityId(session), category, title, description,
                    inherentLikelihood, inherentImpact);
            redirect.addFlashAttribute("message", "Risk item created.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Risk item detail with history and mitigations. */
    @GetMapping("/risk/items/{id}")
    public String itemDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("item", risk.riskItem(actor, entityId, id));
            model.addAttribute("history", risk.riskItemHistory(actor, entityId, id));
            var mitigations = risk.mitigations(actor, entityId, id);
            model.addAttribute("mitigations", mitigations);
            model.addAttribute("mitigationApprovals", risk.mitigationApprovals(actor, entityId, id).stream()
                    .collect(Collectors.toMap(approval -> approval.mitigationId(), approval -> approval.status())));
            model.addAttribute("mitigationApprovalHistory", mitigations.stream()
                    .flatMap(mitigation -> risk.mitigationApprovalHistory(actor, entityId, mitigation.id()).stream())
                    .toList());
            return "risk/item";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Submits a risk item. */
    @PostMapping("/risk/items/{id}/submit")
    public String submit(@PathVariable long id, HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.submitRiskItem(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Risk item submitted.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Approves a submitted risk item. */
    @PostMapping("/risk/items/{id}/approve")
    public String approve(@PathVariable long id, @RequestParam(defaultValue = "") String note,
                          HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.approveRiskItem(actor, entityId(session), id, note);
            redirect.addFlashAttribute("message", "Risk item approved.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Accepts a submitted risk item. */
    @PostMapping("/risk/items/{id}/accept")
    public String accept(@PathVariable long id, @RequestParam(defaultValue = "") String note,
                         HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.acceptRiskItem(actor, entityId(session), id, note);
            redirect.addFlashAttribute("message", "Risk item accepted.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Rejects a submitted risk item. */
    @PostMapping("/risk/items/{id}/reject")
    public String reject(@PathVariable long id, @RequestParam String reason,
                         HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.rejectRiskItem(actor, entityId(session), id, reason);
            redirect.addFlashAttribute("message", "Risk item rejected.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Starts mitigating. */
    @PostMapping("/risk/items/{id}/mitigate")
    public String startMitigating(@PathVariable long id, HttpSession session,
                                  RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.startMitigating(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Mitigation started.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Closes a risk item. */
    @PostMapping("/risk/items/{id}/close")
    public String close(@PathVariable long id, @RequestParam(defaultValue = "") String note,
                        HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.closeRiskItem(actor, entityId(session), id, note);
            redirect.addFlashAttribute("message", "Risk item closed.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Creates a mitigation task. */
    @PostMapping("/risk/items/{id}/mitigations")
    public String createMitigation(@PathVariable long id, @RequestParam String title,
                                   @RequestParam String description,
                                   @RequestParam(required = false) String assignee,
                                   @RequestParam(required = false) LocalDate dueOn,
                                   HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.createMitigation(actor, entityId(session), id, title, description, assignee, dueOn);
            redirect.addFlashAttribute("message", "Mitigation created.");
            return "redirect:/risk/items/" + id;
        });
    }

    /** Completes a mitigation. */
    @PostMapping("/risk/mitigations/{id}/complete")
    public String completeMitigation(@PathVariable long id, @RequestParam String evidenceNote,
                                     @RequestParam long riskItemId,
                                     HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.completeMitigation(actor, entityId(session), id, evidenceNote);
            redirect.addFlashAttribute("message", "Mitigation completed.");
            return "redirect:/risk/items/" + riskItemId;
        });
    }

    /** Requests approval for an existing mitigation. */
    @PostMapping("/risk/mitigations/{id}/request-approval")
    public String requestMitigationApproval(@PathVariable long id,
                                            @RequestParam(defaultValue = "") String note,
                                            @RequestParam long riskItemId,
                                            HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.requestMitigationApproval(actor, entityId(session), id, note);
            redirect.addFlashAttribute("message", "Mitigation approval requested.");
            return "redirect:/risk/items/" + riskItemId;
        });
    }

    /** Approves a pending mitigation. */
    @PostMapping("/risk/mitigations/{id}/approve")
    public String approveMitigation(@PathVariable long id, @RequestParam(defaultValue = "") String note,
                                    @RequestParam long riskItemId,
                                    HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.approveMitigation(actor, entityId(session), id, note);
            redirect.addFlashAttribute("message", "Mitigation approved.");
            return "redirect:/risk/items/" + riskItemId;
        });
    }

    /** Rejects a pending mitigation with a reason. */
    @PostMapping("/risk/mitigations/{id}/reject")
    public String rejectMitigation(@PathVariable long id, @RequestParam String reason,
                                   @RequestParam long riskItemId,
                                   HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.rejectMitigation(actor, entityId(session), id, reason);
            redirect.addFlashAttribute("message", "Mitigation rejected.");
            return "redirect:/risk/items/" + riskItemId;
        });
    }

    /** Credit exposure detail. */
    @GetMapping("/risk/exposure")
    public String exposure(@RequestParam long crmAccountId,
                           @RequestParam(required = false) LocalDate asOf,
                           HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("exposure", risk.exposure(actor, entityId, crmAccountId, date));
            model.addAttribute("asOf", date);
            return "risk/exposure";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Sets a credit limit. */
    @PostMapping("/risk/credit-limits")
    public String setCreditLimit(@RequestParam long crmAccountId, @RequestParam String currency,
                                 @RequestParam BigDecimal creditLimit,
                                 HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.setCreditLimit(actor, entityId(session), crmAccountId, currency, creditLimit);
            redirect.addFlashAttribute("message", "Credit limit saved.");
            return "redirect:/risk/exposure?crmAccountId=" + crmAccountId;
        });
    }

    /** Supplier concentration. */
    @GetMapping("/risk/concentration")
    public String concentration(@RequestParam(required = false) LocalDate asOf,
                                HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("concentration", risk.concentration(actor, entityId, date));
            model.addAttribute("asOf", date);
            return "risk/concentration";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Overdue AR/AP aging. */
    @GetMapping("/risk/overdue")
    public String overdue(@RequestParam(required = false) LocalDate asOf,
                          HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("overdue", risk.overdue(actor, entityId, date));
            model.addAttribute("asOf", date);
            return "risk/overdue";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** FX sensitivity of open foreign AR/AP. */
    @GetMapping("/risk/fx")
    public String fxSensitivity(@RequestParam(required = false) LocalDate asOf,
                                @RequestParam(defaultValue = "10") BigDecimal shockPercent,
                                HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("fx", risk.fxSensitivity(actor, entityId, date, shockPercent));
            model.addAttribute("asOf", date);
            model.addAttribute("shockPercent", shockPercent);
            return "risk/fx";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Obsolete inventory assessment. */
    @GetMapping("/risk/obsolete")
    public String obsoleteInventory(@RequestParam(required = false) LocalDate asOf,
                                    @RequestParam(defaultValue = "180") int daysSinceReceipt,
                                    HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            LocalDate date = asOf == null ? LocalDate.now(clock.withZone(ZoneOffset.UTC)) : asOf;
            model.addAttribute("actor", actor);
            model.addAttribute("obsolete",
                    risk.obsoleteInventory(actor, entityId, date, daysSinceReceipt));
            model.addAttribute("asOf", date);
            model.addAttribute("daysSinceReceipt", daysSinceReceipt);
            return "risk/obsolete";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Incident register. */
    @GetMapping("/risk/incidents")
    public String incidents(@RequestParam(defaultValue = "") String text,
                            @RequestParam(required = false) String status,
                            @RequestParam(defaultValue = "0") int page,
                            HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("status", status);
            model.addAttribute("page", page);
            model.addAttribute("incidents", risk.searchIncidents(actor, entityId, text, status,
                    page, size));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "risk/incidents";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates an incident. */
    @PostMapping("/risk/incidents")
    public String createIncident(@RequestParam String title, @RequestParam String description,
                                 @RequestParam int severity, @RequestParam LocalDate occurredOn,
                                 @RequestParam(required = false) Long riskItemId,
                                 HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            long id = risk.createIncident(actor, entityId(session), riskItemId, title, description,
                    severity, occurredOn);
            redirect.addFlashAttribute("message", "Incident " + id + " recorded.");
            return "redirect:/risk/incidents";
        });
    }

    /** Closes an incident. */
    @PostMapping("/risk/incidents/{id}/close")
    public String closeIncident(@PathVariable long id, HttpSession session,
                                RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            risk.closeIncident(actor, entityId(session), id);
            redirect.addFlashAttribute("message", "Incident closed.");
            return "redirect:/risk/incidents";
        });
    }

    /** Scenario compare / stress form. */
    @GetMapping("/risk/scenarios")
    public String scenarios(@RequestParam(defaultValue = "") String text,
                            @RequestParam(defaultValue = "0") int page,
                            HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("scenarios", risk.searchScenarios(actor, entityId, text, page, size));
            model.addAttribute("allScenarios", risk.searchScenarios(actor, entityId, "", 0, 100));
            model.addAttribute("businessDate", LocalDate.now(clock.withZone(ZoneOffset.UTC)));
            return "risk/scenarios";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Runs and persists a stress scenario. */
    @PostMapping("/risk/scenarios")
    public String runStress(@RequestParam String name, @RequestParam LocalDate asOf,
                            @RequestParam BigDecimal fxShock,
                            @RequestParam BigDecimal overdueHaircut,
                            @RequestParam BigDecimal obsoleteHaircut,
                            HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            var result = risk.runStress(actor, entityId(session), name, asOf, fxShock,
                    overdueHaircut, obsoleteHaircut);
            redirect.addFlashAttribute("message",
                    "Scenario saved. Stressed score " + result.stressedScore()
                            + " (" + result.band() + ").");
            return "redirect:/risk/scenarios/" + result.id();
        });
    }

    /** Persists an ordered comparison of existing scenario snapshots. */
    @PostMapping("/risk/scenarios/compare")
    public String compareScenarios(@RequestParam long baselineScenarioId,
                                   @RequestParam long comparedScenarioId,
                                   HttpSession session, RedirectAttributes redirect) {
        return mutate(session, redirect, actor -> {
            var comparison = risk.compareScenarios(actor, entityId(session), baselineScenarioId,
                    comparedScenarioId);
            redirect.addFlashAttribute("message", "Scenario comparison saved.");
            return "redirect:/risk/scenario-comparisons/" + comparison.id();
        });
    }

    /** Scenario detail. */
    @GetMapping("/risk/scenarios/{id}")
    public String scenarioDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("scenario", risk.scenario(actor, entityId, id));
            return "risk/scenario";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Search persisted scenario comparison history. */
    @GetMapping("/risk/scenario-comparisons")
    public String scenarioComparisons(@RequestParam(defaultValue = "") String text,
                                      @RequestParam(defaultValue = "0") int page,
                                      HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("comparisons",
                    risk.searchScenarioComparisons(actor, entityId, text, page, size));
            return "risk/scenario-comparisons";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Persisted comparison detail. */
    @GetMapping("/risk/scenario-comparisons/{id}")
    public String scenarioComparisonDetail(@PathVariable long id, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("comparison", risk.scenarioComparison(actor, entityId, id));
            return "risk/scenario-comparison";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    private String mutate(HttpSession session, RedirectAttributes redirect, Mutator mutator) {
        try {
            return mutator.run(actor(session));
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/risk";
        } catch (SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/risk";
        }
    }

    private Actor actor(HttpSession session) {
        Object selected = session.getAttribute("persona");
        return platform.localActor(selected instanceof String value ? value : "viewer");
    }

    private long entityId(HttpSession session) {
        Object selected = session.getAttribute("entityId");
        if (selected instanceof Number number) {
            return number.longValue();
        }
        return 1L;
    }

    @FunctionalInterface
    private interface Mutator {
        String run(Actor actor);
    }
}
