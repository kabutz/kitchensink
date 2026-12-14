// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.web;

import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetRegistrationRequest;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.WarrantyCoverageResult;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves the entity-scoped installed-asset workbench and non-posting warranty eligibility view. */
@Controller
public class ServiceController {
    private final InstalledAssetService assets;
    private final PlatformService platform;

    /** Creates Service pages using only public business-module contracts. */
    public ServiceController(InstalledAssetService assets, PlatformService platform) {
        this.assets = assets;
        this.platform = platform;
    }

    /** Shows entity-owned installed equipment and the administrator registration form. */
    @GetMapping("/service/assets")
    public String installedAssets(@RequestParam(defaultValue = "") String text,
                                  @RequestParam(defaultValue = "0") int page,
                                  HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("assets", assets.searchInstalledAssets(actor, entityId, text, page,
                    platform.entityPageSize(actor, entityId)));
            model.addAttribute("requestKey", UUID.randomUUID().toString());
            return "service/installed-assets";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Shows an entity-owned asset and, when requested, evaluates warranty without creating a ticket. */
    @GetMapping("/service/assets/{assetId}")
    public String installedAsset(@PathVariable long assetId,
                                 @RequestParam(required = false) String ticketOpenedOn,
                                 @RequestParam(required = false) String issueCode,
                                 HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        InstalledAsset asset;
        try {
            asset = assets.installedAsset(actor, entityId, assetId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
        model.addAttribute("actor", actor);
        model.addAttribute("asset", asset);
        if (ticketOpenedOn != null || issueCode != null) {
            if (ticketOpenedOn == null || issueCode == null || issueCode.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Both a ticket date and issue code are required for an eligibility preview");
            }
            try {
                WarrantyCoverageResult result = assets.evaluateWarranty(actor, entityId, assetId,
                        LocalDate.parse(ticketOpenedOn), issueCode);
                model.addAttribute("coverage", result);
            } catch (DateTimeParseException | IllegalArgumentException exception) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Warranty preview input is invalid", exception);
            } catch (SecurityException exception) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
            }
        }
        return "service/installed-asset-detail";
    }

    /** Registers the exact serial from a delivered shipment with operator-cited warranty evidence. */
    @PostMapping("/service/assets")
    public String registerInstalledAsset(@RequestParam String requestKey,
                                         @RequestParam long shipmentId,
                                         @RequestParam String serialCode,
                                         @RequestParam String coverageStartsOn,
                                         @RequestParam String coverageEndsOnInclusive,
                                         @RequestParam(defaultValue = "") String excludedIssueCodes,
                                         @RequestParam String warrantyEvidenceReference,
                                         HttpSession session, RedirectAttributes redirect) {
        try {
            Actor actor = actor(session);
            Set<String> exclusions = Arrays.stream(excludedIssueCodes.split(","))
                    .map(String::strip).filter(code -> !code.isEmpty()).collect(Collectors.toCollection(TreeSet::new));
            InstalledAssetRegistrationRequest request = new InstalledAssetRegistrationRequest(requestKey, shipmentId,
                    serialCode, LocalDate.parse(coverageStartsOn), LocalDate.parse(coverageEndsOnInclusive),
                    exclusions, warrantyEvidenceReference);
            InstalledAsset asset = assets.registerFromDeliveredShipment(actor, entityId(session), request);
            redirect.addFlashAttribute("message", "Installed asset " + asset.snapshot().serialCode() + " saved.");
            return "redirect:/service/assets/" + asset.id();
        } catch (DateTimeParseException exception) {
            redirect.addFlashAttribute("error", "Enter valid inclusive warranty coverage dates.");
            return "redirect:/service/assets";
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/service/assets";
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