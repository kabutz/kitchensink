// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.web;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetDisposalPreview;
import org.kitchensink.erp.assets.api.AssetEstimateRevision;
import org.kitchensink.erp.assets.api.AssetImpairmentPreview;
import org.kitchensink.erp.assets.api.AssetMaintenanceRecord;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.AssetTransfer;
import org.kitchensink.erp.assets.api.DepreciationMethod;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.NotificationReadStatus;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import jakarta.servlet.http.HttpSession;

/** Server-rendered fixed-asset register and non-posting calculation/close screens. */
@Controller
public class AssetsController {
    private final AssetService assets;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final AccountingService accounting;
    private final Clock clock;

    /** Creates the Assets MVC adapter. */
    public AssetsController(AssetService assets, PlatformService platform, CatalogService catalog,
                            AccountingService accounting, @Qualifier("assetsClock") Clock clock) {
        this.assets = assets;
        this.platform = platform;
        this.catalog = catalog;
        this.accounting = accounting;
        this.clock = clock;
    }

    /** Displays the register, source Catalog SKUs, previews and register-only summary. */
    @GetMapping("/assets")
    public String index(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page,
                        HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = selectedEntityId(session);
        addShell(actor, entityId, session, model);
        if (actor.role() != Actor.Role.ADMIN) {
            model.addAttribute("canManage", false);
            model.addAttribute("error", "Asset register and financial estimates require an administrator.");
            model.addAttribute("assetsPage", new org.kitchensink.erp.assets.api.AssetPage<>(List.of(), false));
            return "assets/index";
        }
        var assetsPage = assets.searchAssets(actor, entityId, q, null, page, 100);
        Map<Long, List<DepreciationPreview>> depreciation = new HashMap<>();
        Map<Long, List<AssetImpairmentPreview>> impairments = new HashMap<>();
        Map<Long, List<AssetEstimateRevision>> revisions = new HashMap<>();
        Map<Long, List<AssetTransfer>> transfers = new HashMap<>();
        Map<Long, List<AssetMaintenanceRecord>> maintenance = new HashMap<>();
        Map<Long, AssetDisposalPreview> disposals = new HashMap<>();
        for (Asset asset : assetsPage.entries()) {
            depreciation.put(asset.id(), assets.depreciationPreviews(actor, entityId, asset.id()));
            impairments.put(asset.id(), assets.impairmentPreviews(actor, entityId, asset.id()));
            revisions.put(asset.id(), assets.estimateRevisions(actor, entityId, asset.id()));
            transfers.put(asset.id(), assets.transfers(actor, entityId, asset.id()));
            maintenance.put(asset.id(), assets.maintenanceRecords(actor, entityId, asset.id()));
            disposals.put(asset.id(), assets.disposalPreview(actor, entityId, asset.id()));
        }
        model.addAttribute("canManage", true);
        model.addAttribute("assetsPage", assetsPage);
        model.addAttribute("query", q);
        model.addAttribute("page", page);
        model.addAttribute("catalogSkus", catalog.searchSkus(actor, entityId, "", null, null,
                CatalogLifecycle.ACTIVE, null, 0, 100).entries());
        var costCenters = accounting.costCenters(actor, entityId);
        Map<Long, String> costCenterLabels = new HashMap<>();
        for (var costCenter : costCenters) {
            costCenterLabels.put(costCenter.id(), costCenter.code() + " — " + costCenter.name());
        }
        model.addAttribute("costCenters", costCenters);
        model.addAttribute("costCenterLabels", costCenterLabels);
        model.addAttribute("costCenterReport", assets.costCenterReport(actor, entityId));
        model.addAttribute("depreciation", depreciation);
        model.addAttribute("impairments", impairments);
        model.addAttribute("revisions", revisions);
        model.addAttribute("transfers", transfers);
        model.addAttribute("maintenance", maintenance);
        model.addAttribute("disposals", disposals);
        model.addAttribute("summary", assets.registerSummary(actor, entityId));
        String nonce = UUID.randomUUID().toString();
        model.addAttribute("acquisitionKey", "asset-" + nonce);
        model.addAttribute("depreciationKey", "depreciation-" + nonce);
        model.addAttribute("revisionKey", "revision-" + nonce);
        model.addAttribute("transferKey", "transfer-" + nonce);
        model.addAttribute("impairmentKey", "impairment-" + nonce);
        model.addAttribute("maintenanceKey", "maintenance-" + nonce);
        model.addAttribute("disposalKey", "disposal-" + nonce);
        model.addAttribute("closeKey", "asset-close-" + nonce);
        LocalDate today = LocalDate.now(clock);
        model.addAttribute("today", today);
        model.addAttribute("monthStart", today.withDayOfMonth(1));
        model.addAttribute("monthEnd", today.with(java.time.temporal.TemporalAdjusters.lastDayOfMonth()));
        model.addAttribute("depreciationMethods", DepreciationMethod.values());
        model.addAttribute("assetStatuses", AssetStatus.values());
        return "assets/index";
    }

    /** Records a Catalog-linked acquisition draft; no capitalization journal is created. */
    @PostMapping("/assets")
    public String registerAcquisition(@RequestParam String reference, @RequestParam long catalogSkuId,
                                      @RequestParam(defaultValue = "") String serialReference,
                                      @RequestParam String acquisitionReference, @RequestParam LocalDate acquiredOn,
                                      @RequestParam BigDecimal costAmount, @RequestParam BigDecimal residualValue,
                                      @RequestParam int usefulLifeMonths, @RequestParam DepreciationMethod method,
                                      @RequestParam(required = false) BigDecimal decliningAnnualRate,
                                      @RequestParam(required = false) Long costCenterId,
                                      @RequestParam String idempotencyKey, HttpSession session,
                                      RedirectAttributes redirect) {
        return action(session, redirect, "Asset register draft created; no capitalization was posted.",
                () -> assets.registerAcquisition(actor(session), selectedEntityId(session), reference,
                        catalogSkuId, serialReference, acquisitionReference, acquiredOn, costAmount,
                        residualValue, usefulLifeMonths, method, decliningAnnualRate, costCenterId, idempotencyKey));
    }

    /** Marks an operationally active asset; its ledger state remains NOT_POSTED. */
    @PostMapping("/assets/{assetId}/activate")
    public String activate(@PathVariable long assetId, @RequestParam LocalDate inServiceOn,
                           @RequestParam String activationNote, HttpSession session,
                           RedirectAttributes redirect) {
        return action(session, redirect, "Asset entered the operational register; ledger remains NOT_POSTED.",
                () -> assets.activateAsset(actor(session), selectedEntityId(session), assetId,
                        inServiceOn, activationNote));
    }

    /** Creates a monthly depreciation calculation preview. */
    @PostMapping("/assets/{assetId}/depreciation")
    public String previewDepreciation(@PathVariable long assetId, @RequestParam LocalDate periodStartsOn,
                                      @RequestParam LocalDate periodEndsOn, @RequestParam String idempotencyKey,
                                      HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Depreciation PREVIEW created; no journal was posted.",
                () -> assets.previewDepreciation(actor(session), selectedEntityId(session), assetId,
                        periodStartsOn, periodEndsOn, idempotencyKey));
    }

    /** Accepts a depreciation calculation for register close without posting it. */
    @PostMapping("/assets/depreciation/{previewId}/approve")
    public String approveDepreciation(@PathVariable long previewId, HttpSession session,
                                      RedirectAttributes redirect) {
        return action(session, redirect, "Depreciation preview accepted for the register; no journal was posted.",
                () -> assets.approveDepreciationPreview(actor(session), selectedEntityId(session), previewId));
    }

    /** Adds a prospective depreciation estimate revision. */
    @PostMapping("/assets/{assetId}/estimate-revisions")
    public String reviseEstimates(@PathVariable long assetId, @RequestParam LocalDate effectiveOn,
                                  @RequestParam BigDecimal residualValue, @RequestParam int usefulLifeMonths,
                                  @RequestParam DepreciationMethod method,
                                  @RequestParam(required = false) BigDecimal decliningAnnualRate,
                                  @RequestParam String reason, @RequestParam String idempotencyKey,
                                  HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Prospective asset estimates revised.",
                () -> assets.reviseEstimates(actor(session), selectedEntityId(session), assetId,
                        effectiveOn, residualValue, usefulLifeMonths, method,
                        decliningAnnualRate, reason, idempotencyKey));
    }

    /** Transfers the asset to another same-entity cost center. */
    @PostMapping("/assets/{assetId}/transfers")
    public String transfer(@PathVariable long assetId, @RequestParam(required = false) Long targetCostCenterId,
                           @RequestParam LocalDate transferredOn, @RequestParam String reason,
                           @RequestParam String idempotencyKey, HttpSession session,
                           RedirectAttributes redirect) {
        return action(session, redirect, "Asset cost-center responsibility transferred; no journal was posted.",
                () -> assets.transferAsset(actor(session), selectedEntityId(session), assetId,
                        targetCostCenterId, transferredOn, reason, idempotencyKey));
    }

    /** Creates a bounded impairment preview. */
    @PostMapping("/assets/{assetId}/impairments")
    public String impair(@PathVariable long assetId, @RequestParam LocalDate effectiveOn,
                         @RequestParam BigDecimal amount, @RequestParam String reference,
                         @RequestParam String reason, @RequestParam String idempotencyKey,
                         HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Impairment PREVIEW created; no journal was posted.",
                () -> assets.recordImpairment(actor(session), selectedEntityId(session), assetId,
                        effectiveOn, amount, reference, reason, idempotencyKey));
    }

    /** Accepts an impairment estimate for register calculations, not the general ledger. */
    @PostMapping("/assets/impairments/{impairmentId}/approve")
    public String approveImpairment(@PathVariable long impairmentId, HttpSession session,
                                    RedirectAttributes redirect) {
        return action(session, redirect, "Impairment preview accepted for register use; no journal was posted.",
                () -> assets.approveImpairmentPreview(actor(session), selectedEntityId(session), impairmentId));
    }

    /** Adds a maintenance log that references the Payables source. */
    @PostMapping("/assets/{assetId}/maintenance")
    public String maintenance(@PathVariable long assetId, @RequestParam LocalDate servicedOn,
                              @RequestParam String category, @RequestParam String description,
                              @RequestParam String sourceReference, @RequestParam String idempotencyKey,
                              HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Asset maintenance log recorded; Payables remains the expense owner.",
                () -> assets.recordMaintenance(actor(session), selectedEntityId(session), assetId,
                        servicedOn, category, description, sourceReference, idempotencyKey));
    }

    /** Records a disposal and its non-posting gain/loss estimate. */
    @PostMapping("/assets/{assetId}/disposals")
    public String disposal(@PathVariable long assetId, @RequestParam LocalDate disposedOn,
                           @RequestParam BigDecimal proceeds, @RequestParam String reference,
                           @RequestParam String reason, @RequestParam String idempotencyKey,
                           HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Disposal estimate recorded; no derecognition journal was posted.",
                () -> assets.disposeAsset(actor(session), selectedEntityId(session), assetId,
                        disposedOn, proceeds, reference, reason, idempotencyKey));
    }

    /** Closes the asset register preview for the month, not the Accounting fiscal period. */
    @PostMapping("/assets/period-close")
    public String closePeriod(@RequestParam LocalDate periodStartsOn, @RequestParam LocalDate periodEndsOn,
                              @RequestParam String reason, @RequestParam String idempotencyKey,
                              HttpSession session, RedirectAttributes redirect) {
        return action(session, redirect, "Asset register preview period closed; Accounting period is unchanged.",
                () -> assets.closeAssetPeriod(actor(session), selectedEntityId(session),
                        periodStartsOn, periodEndsOn, reason, idempotencyKey));
    }

    private String action(HttpSession session, RedirectAttributes redirect, String success, Runnable operation) {
        try {
            operation.run();
            redirect.addFlashAttribute("message", success);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/assets";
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
        model.addAttribute("actor", actor);
        model.addAttribute("currentPersona", platform.selectablePersona(actor.id()));
        model.addAttribute("personaChoices", personaPage.entries());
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