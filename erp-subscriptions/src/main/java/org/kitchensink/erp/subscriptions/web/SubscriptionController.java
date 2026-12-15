// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.web;

import jakarta.servlet.http.HttpSession;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionContractStatus;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Serves the local subscription plan, contract, usage and renewal workbench.
 */
@Controller
public class SubscriptionController {
    private final SubscriptionService subscriptions;
    private final PlatformService platform;

    /**
     * Creates the workbench controller.
     *
     * @param subscriptions public subscription operations
     * @param platform      selected persona and entity access
     */
    public SubscriptionController(SubscriptionService subscriptions, PlatformService platform) {
        this.subscriptions = subscriptions;
        this.platform = platform;
    }

    /**
     * Displays searchable plans, contracts, expected due periods and non-posting renewal previews.
     *
     * @param text    literal search text
     * @param planText literal plan search text
     * @param status  optional contract lifecycle filter
     * @param page    zero-based page index
     * @param planPage zero-based plan page index
     * @param previewPage zero-based persisted-preview page index
     * @param dueAsOf inclusive expected-period cutoff, defaulting to today
     * @param dueText literal due-contract reference search text
     * @param duePage zero-based due-contract page index
     * @param session current local demo session
     * @param model   view model
     * @return subscription workbench view
     */
    @GetMapping("/subscriptions")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(defaultValue = "") String planText,
                       @RequestParam(required = false) SubscriptionContractStatus status,
                       @RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "0") int planPage,
                       @RequestParam(defaultValue = "0") int previewPage,
                       @RequestParam(required = false) LocalDate dueAsOf,
                       @RequestParam(defaultValue = "") String dueText,
                       @RequestParam(defaultValue = "0") int duePage,
                       HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            int size = platform.entityPageSize(actor, entityId);
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            LocalDate dueThrough = dueAsOf == null ? today : dueAsOf;
            model.addAttribute("actor", actor);
            model.addAttribute("entityId", entityId);
            model.addAttribute("text", text);
            model.addAttribute("planText", planText);
            model.addAttribute("status", status);
            model.addAttribute("statuses", SubscriptionContractStatus.values());
            model.addAttribute("page", page);
            model.addAttribute("planPage", planPage);
            model.addAttribute("previewPage", previewPage);
            model.addAttribute("dueAsOf", dueThrough);
            model.addAttribute("dueText", dueText);
            model.addAttribute("duePage", duePage);
            var plans = subscriptions.searchPlans(actor, entityId, planText, planPage, size);
            model.addAttribute("plans", plans.entries());
            model.addAttribute("plansPage", plans);
            model.addAttribute("contracts",
                    subscriptions.searchContracts(actor, entityId, text, status, page, size));
            model.addAttribute("previews",
                    subscriptions.searchBillingPreviews(actor, entityId, text, previewPage, size));
            model.addAttribute("dueContracts",
                    subscriptions.searchDueContracts(actor, entityId, dueThrough, dueText, duePage, size));
            model.addAttribute("notifications", platform.inbox(actor, entityId));
            model.addAttribute("today", today);
            model.addAttribute("entityCurrency", platform.legalEntity(actor, entityId)
                    .currency());
            return "subscriptions/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /**
     * Displays a contract's immutable rates, usage readings and lifecycle timeline.
     *
     * @param contractId  contract identifier
     * @param periodStart selected usage period, defaulting to contract start
     * @param session     current local demo session
     * @param model       view model
     * @return contract timeline
     */
    @GetMapping("/subscriptions/contracts/{contractId}")
    public String contract(@org.springframework.web.bind.annotation.PathVariable long contractId,
                           @RequestParam(required = false) LocalDate periodStart,
                           HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            var contract = subscriptions.contract(actor, entityId, contractId);
            LocalDate selectedPeriod = periodStart == null ? contract.startsOn() : periodStart;
            LocalDate currentPeriod = subscriptions.currentPeriodStart(actor, entityId, contractId);
            model.addAttribute("actor", actor);
            model.addAttribute("contract", contract);
            model.addAttribute("currentPeriodStart", currentPeriod);
            model.addAttribute("periodStart", selectedPeriod);
            model.addAttribute("usage", subscriptions.usage(actor, entityId, contractId, selectedPeriod));
            model.addAttribute("rates", subscriptions.rateHistory(actor, entityId, contractId));
            model.addAttribute("history", subscriptions.history(actor, entityId, contractId));
            return "subscriptions/contract";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /**
     * Creates an immutable plan.
     *
     * @param code              plan code
     * @param name              display name
     * @param monthlyFee        recurring fee
     * @param currency          currency code
     * @param includedUnits     included monthly usage
     * @param feePerUnit        usage overage rate
     * @param minimumCommitment minimum charge
     * @param session           current local session
     * @param redirect          flash-message target
     * @return redirect to workbench
     */
    @PostMapping("/subscriptions/plans")
    public String createPlan(@RequestParam String code, @RequestParam String name,
                             @RequestParam BigDecimal monthlyFee, @RequestParam String currency,
                             @RequestParam BigDecimal includedUnits, @RequestParam BigDecimal feePerUnit,
                             @RequestParam BigDecimal minimumCommitment, HttpSession session,
                             RedirectAttributes redirect) {
        return perform(session, redirect, "Plan created.",
                actor -> subscriptions.createPlan(actor, entityId(session), code, name, monthlyFee,
                        currency, includedUnits, feePerUnit, minimumCommitment));
    }

    /**
     * Starts a customer contract.
     *
     * @param reference contract reference
     * @param accountId CRM account identifier
     * @param planId    selected subscription plan
     * @param startsOn  first service date
     * @param session   current local session
     * @param redirect  flash-message target
     * @return redirect to workbench
     */
    @PostMapping("/subscriptions/contracts")
    public String createContract(@RequestParam String reference, @RequestParam long accountId,
                                 @RequestParam long planId, @RequestParam LocalDate startsOn,
                                 HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Contract created.",
                actor -> subscriptions.createContract(actor, entityId(session), reference, accountId,
                        planId, startsOn));
    }

    /**
     * Enters a usage reading with a stable retry key.
     *
     * @param contractId  contract identifier
     * @param periodStart exact service period start
     * @param sourceKey   unique usage source key
     * @param quantity    measured quantity
     * @param recordedOn  entry date
     * @param session     current local session
     * @param redirect    flash-message target
     * @return redirect to workbench
     */
    @PostMapping("/subscriptions/usage")
    public String recordUsage(@RequestParam long contractId, @RequestParam LocalDate periodStart,
                              @RequestParam String sourceKey, @RequestParam BigDecimal quantity,
                              @RequestParam LocalDate recordedOn, HttpSession session,
                              RedirectAttributes redirect) {
        return perform(session, redirect, "Usage reading recorded.",
                actor -> subscriptions.recordUsage(actor, entityId(session), contractId, periodStart,
                        sourceKey, quantity, recordedOn));
    }

    /**
     * Generates due renewal and cancellation previews without posting invoices.
     *
     * @param throughDate inclusive catch-up date
     * @param session     current local session
     * @param redirect    flash-message target
     * @return redirect to workbench
     */
    @PostMapping("/subscriptions/renewals/preview")
    public String previewRenewals(@RequestParam LocalDate throughDate, HttpSession session,
                                  RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            int count = subscriptions.previewRenewals(actor, entityId(session), throughDate);
            redirect.addFlashAttribute("message", count + " new renewal preview(s) created. No invoice was posted.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/subscriptions";
    }

    /**
     * Schedules a non-retroactive plan change.
     *
     * @param contractId  contract identifier
     * @param planId      new plan identifier
     * @param effectiveOn plan effective date
     * @param reason      decision reason
     * @param session     current local session
     * @param redirect    flash-message target
     * @return redirect to workbench
     */
    @PostMapping("/subscriptions/contracts/plan")
    public String changePlan(@RequestParam long contractId, @RequestParam long planId,
                             @RequestParam LocalDate effectiveOn, @RequestParam String reason,
                             HttpSession session, RedirectAttributes redirect) {
        return perform(session, redirect, "Plan change scheduled.",
                actor -> subscriptions.changePlan(actor, entityId(session), contractId, planId, effectiveOn, reason));
    }

    /**
     * Cancels an active contract at a future or current effective date.
     *
     * @param contractId  contract identifier
     * @param effectiveOn cancellation date
     * @param reason      cancellation reason
     * @param session     current local session
     * @param redirect    flash-message target
     * @return redirect to workbench
     */
    @PostMapping("/subscriptions/contracts/cancel")
    public String cancelContract(@RequestParam long contractId, @RequestParam LocalDate effectiveOn,
                                 @RequestParam String reason, HttpSession session,
                                 RedirectAttributes redirect) {
        return perform(session, redirect, "Contract cancellation recorded.",
                actor -> subscriptions.cancelContract(actor, entityId(session), contractId, effectiveOn, reason));
    }

    private String perform(HttpSession session, RedirectAttributes redirect, String success,
                           ActorCommand command) {
        try {
            command.run(actor(session));
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/subscriptions";
    }

    private Actor actor(HttpSession session) {
        Object persona = session.getAttribute("persona");
        return platform.localActor(persona instanceof String id ? id : "viewer");
    }

    private long entityId(HttpSession session) {
        Object entity = session.getAttribute("entityId");
        return entity instanceof Long id ? id : 1L;
    }

    @FunctionalInterface
    private interface ActorCommand {
        void run(Actor actor);
    }
}
