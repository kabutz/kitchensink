// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.web;

import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomRevision;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves Catalog-backed BOM revision editing and non-posting multilevel explosion previews. */
@Controller
public class BomRevisionController {
    private static final int MAX_COMPONENT_LINES = 100;
    private static final int MAX_COMPONENT_TEXT_LENGTH = 16_000;

    private final BomRevisionService bomRevisions;
    private final CatalogService catalog;
    private final PlatformService platform;

    /** Creates BOM pages using only the public Manufacturing, Catalog and Platform APIs. */
    public BomRevisionController(BomRevisionService bomRevisions, CatalogService catalog, PlatformService platform) {
        this.bomRevisions = bomRevisions;
        this.catalog = catalog;
        this.platform = platform;
    }

    /** Lists entity-owned revisions and active Catalog SKUs for the revision editor. */
    @GetMapping("/manufacturing/boms")
    public String revisions(@RequestParam(required = false) Long parentSkuId,
                            @RequestParam(defaultValue = "") String text,
                            @RequestParam(defaultValue = "0") int page,
                            HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            model.addAttribute("actor", actor);
            model.addAttribute("parentSkuId", parentSkuId);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("revisions", bomRevisions.searchRevisions(actor, entityId, parentSkuId, text,
                    page, platform.entityPageSize(actor, entityId)));
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, "", null, null,
                    CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            model.addAttribute("requestKey", UUID.randomUUID().toString());
            return "manufacturing/bom-revisions";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    /** Creates one immutable effective-dated revision from validated Catalog IDs and component rows. */
    @PostMapping("/manufacturing/boms")
    public String createRevision(@RequestParam String requestKey, @RequestParam String parentSkuId,
                                 @RequestParam String revisionCode, @RequestParam String effectiveFrom,
                                 @RequestParam(defaultValue = "") String effectiveThrough,
                                 @RequestParam String components, HttpSession session,
                                 RedirectAttributes redirect) {
        try {
            BomRevision revision = bomRevisions.createRevision(actor(session), entityId(session),
                    new BomRevisionRequest(requestKey, Long.parseLong(parentSkuId), revisionCode,
                            LocalDate.parse(effectiveFrom), parseOptionalDate(effectiveThrough),
                            parseComponents(components)));
            redirect.addFlashAttribute("message", "BOM revision " + revision.revisionCode() + " is available.");
            return "redirect:/manufacturing/boms?parentSkuId=" + revision.parentSkuId();
        } catch (IllegalArgumentException | SecurityException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
            return "redirect:/manufacturing/boms";
        }
    }

    /** Shows a deterministic persisted-BOM explosion without reserving or changing stock. */
    @GetMapping("/manufacturing/boms/explosion")
    public String explosion(@RequestParam String rootSkuId, @RequestParam String quantity,
                            @RequestParam String requiredOn, HttpSession session, Model model) {
        try {
            Actor actor = actor(session);
            long entityId = entityId(session);
            long skuId = Long.parseLong(rootSkuId);
            model.addAttribute("actor", actor);
            model.addAttribute("rootSku", catalog.sku(actor, entityId, skuId));
            model.addAttribute("explosion", bomRevisions.explode(actor, entityId, skuId,
                    new BigDecimal(quantity), LocalDate.parse(requiredOn)));
            return "manufacturing/bom-explosion";
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (SecurityException exception) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
        }
    }

    private List<BomComponent> parseComponents(String componentText) {
        if (componentText.length() > MAX_COMPONENT_TEXT_LENGTH) {
            throw new IllegalArgumentException("Component details exceed the supported form limit");
        }
        List<BomComponent> components = new ArrayList<>();
        for (String line : componentText.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (components.size() >= MAX_COMPONENT_LINES) {
                throw new IllegalArgumentException("A BOM revision supports at most 100 component lines in this form");
            }
            String[] columns = trimmed.split(",", -1);
            if (columns.length != 5) {
                throw new IllegalArgumentException(
                        "Each component line must contain line number, SKU ID, unit, quantity and scrap fraction");
            }
            components.add(new BomComponent(Integer.parseInt(columns[0].trim()),
                    Long.parseLong(columns[1].trim()), columns[2].trim(),
                    new BigDecimal(columns[3].trim()), new BigDecimal(columns[4].trim())));
        }
        return components;
    }

    private LocalDate parseOptionalDate(String date) {
        return date.isBlank() ? null : LocalDate.parse(date);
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
