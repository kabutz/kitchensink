// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.web;

import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogUnit;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.RelationshipType;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Provides product editor, tree, compatibility, catalog, comparison and import routes. */
@Controller
public class CatalogController {
    private final CatalogService catalog;
    private final PlatformService platform;

    /**
     * Creates local catalog routes.
     * @param catalog public catalog use cases
     * @param platform local persona and entity authorization
     */
    public CatalogController(CatalogService catalog, PlatformService platform) {
        this.catalog = catalog;
        this.platform = platform;
    }

    /** Displays available units and, when requested, a dimension-checked conversion result. */
    @GetMapping("/catalog/convert")
    public String convert(@RequestParam(required = false) BigDecimal quantity,
                          @RequestParam(required = false) String fromCode,
                          @RequestParam(required = false) String toCode,
                          HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        model.addAttribute("actor", actor);
        model.addAttribute("units", availableUnits(actor, entityId));
        model.addAttribute("quantity", quantity);
        model.addAttribute("fromCode", fromCode);
        model.addAttribute("toCode", toCode);
        if (quantity != null || fromCode != null || toCode != null) {
            try {
                model.addAttribute("converted", catalog.convertQuantity(actor, entityId,
                        quantity, fromCode, toCode));
            } catch (IllegalArgumentException ex) {
                model.addAttribute("error", ex.getMessage());
            } catch (SecurityException ex) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
            }
        }
        return "catalog/convert";
    }

    /** Searches SKUs and renders family, category and unit editors. */
    @GetMapping("/catalog")
    public String home(@RequestParam(defaultValue = "") String text,
                       @RequestParam(required = false) String familyCode,
                       @RequestParam(required = false) String categoryCode,
                       @RequestParam(required = false) CatalogLifecycle lifecycle,
                       @RequestParam(defaultValue = "0") int page,
                       HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("familyCode", familyCode);
            model.addAttribute("categoryCode", categoryCode);
            model.addAttribute("lifecycle", lifecycle);
            model.addAttribute("lifecycles", CatalogLifecycle.values());
            model.addAttribute("trackingPolicies", TrackingPolicy.values());
            model.addAttribute("families", catalog.searchFamilies(actor, entityId, "", 0, 100).entries());
            model.addAttribute("categories", catalog.categories(actor, entityId));
            model.addAttribute("units", availableUnits(actor, entityId));
            model.addAttribute("skus", catalog.searchSkus(actor, entityId, text, familyCode,
                    categoryCode, lifecycle, null, page, 20));
            model.addAttribute("page", page);
            return "catalog/index";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Shows a SKU, its variants, dimensions, packaging, attributes and compatibility history. */
    @GetMapping("/catalog/sku/{id}")
    public String sku(@PathVariable long id, @RequestParam(defaultValue = "0") int variantPage,
                      HttpSession session, Model model) {
        Actor actor = actor(session);
        long entityId = entityId(session);
        try {
            var sku = catalog.sku(actor, entityId, id);
            model.addAttribute("actor", actor);
            model.addAttribute("sku", sku);
            model.addAttribute("attributes", catalog.skuAttributes(actor, entityId, id));
            model.addAttribute("variants", catalog.searchProductVariants(actor, entityId, sku.productId(),
                    "", variantPage, 20));
            model.addAttribute("variantPage", variantPage);
            model.addAttribute("packaging", catalog.packaging(actor, entityId, id));
            var relationships = catalog.relationships(actor, entityId, id);
            model.addAttribute("relationships", relationships);
            Map<Long, org.kitchensink.erp.catalog.api.CatalogSku> relatedSkus = new LinkedHashMap<>();
            for (var relation : relationships) {
                long relatedId = relation.sourceSkuId() == id ? relation.targetSkuId() : relation.sourceSkuId();
                relatedSkus.put(relatedId, catalog.sku(actor, entityId, relatedId));
            }
            model.addAttribute("relatedSkus", relatedSkus);
            model.addAttribute("history", catalog.lifecycleHistory(actor, entityId, id));
            model.addAttribute("lifecycles", CatalogLifecycle.values());
            model.addAttribute("trackingPolicies", TrackingPolicy.values());
            model.addAttribute("relationshipTypes", RelationshipType.values());
            model.addAttribute("units", availableUnits(actor, entityId));
            model.addAttribute("families", catalog.searchFamilies(actor, entityId, "", 0, 100).entries());
            model.addAttribute("catalogs", catalog.searchPublications(actor, entityId, "", null,
                    PublicationStatus.DRAFT, 0, 100).entries());
            model.addAttribute("hasImage", catalog.image(actor, entityId, id) != null);
            return "catalog/sku";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Streams stored image bytes from the local database without using a filename as a path. */
    @GetMapping("/catalog/sku/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable long id, HttpSession session) {
        try {
            var image = catalog.image(actor(session), entityId(session), id);
            if (image == null) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"" + image.filename().replace("\"", "") + "\"")
                    .contentType(MediaType.parseMediaType(image.mediaType())).body(image.content());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a family and returns to the product tree. */
    @PostMapping("/catalog/families")
    public String createFamily(@RequestParam String code, @RequestParam String name,
                               HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.createFamily(actor(session), entityId(session), code, name),
                "/catalog", "Product family created.", redirect);
    }

    /** Adds a family-specific attribute definition. */
    @PostMapping("/catalog/attributes")
    public String createAttribute(@RequestParam long familyId, @RequestParam String code,
                                  @RequestParam String name, @RequestParam(defaultValue = "false") boolean required,
                                  @RequestParam(defaultValue = "") String allowedValues,
                                  HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.createAttributeDefinition(actor(session), entityId(session), familyId,
                        code, name, required, allowedValues),
                "/catalog", "Family attribute created.", redirect);
    }

    /** Creates a category node beneath an optional parent. */
    @PostMapping("/catalog/categories")
    public String createCategory(@RequestParam String code, @RequestParam String name,
                                 @RequestParam(defaultValue = "") String parentId,
                                 HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.createCategory(actor(session), entityId(session), code, name,
                        optionalId(parentId)),
                "/catalog", "Product category created.", redirect);
    }

    /** Creates a dimensional unit used by product quantities and packaging. */
    @PostMapping("/catalog/units")
    public String createUnit(@RequestParam String code, @RequestParam String name,
                             @RequestParam String dimension, @RequestParam BigDecimal factorToBase,
                             HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.createUnit(actor(session), entityId(session), code, name,
                        dimension, factorToBase),
                "/catalog", "Unit of measure created.", redirect);
    }

    /** Creates a product master and its first draft SKU. */
    @PostMapping("/catalog/products")
    public String createProduct(@RequestParam String sku, @RequestParam String name,
                                @RequestParam String familyCode, @RequestParam String categoryCode,
                                @RequestParam String unitCode, @RequestParam TrackingPolicy trackingPolicy,
                                @RequestParam(defaultValue = "0") BigDecimal lengthMm,
                                @RequestParam(defaultValue = "0") BigDecimal widthMm,
                                @RequestParam(defaultValue = "0") BigDecimal heightMm,
                                @RequestParam(defaultValue = "0") BigDecimal weightGrams,
                                @RequestParam(defaultValue = "") String barcode,
                                @RequestParam(defaultValue = "") String attributes,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            long skuId = catalog.createProduct(actor(session), entityId(session), sku, name, familyCode,
                    categoryCode, unitCode, trackingPolicy, lengthMm, widthMm, heightMm, weightGrams,
                    barcode, parseAttributes(attributes));
            redirect.addFlashAttribute("message", "Product and draft SKU created.");
            return "redirect:/catalog/sku/" + skuId;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/catalog";
        }
    }

    /** Creates a SKU variant with attribute values. */
    @PostMapping("/catalog/sku/{id}/variants")
    public String createVariant(@PathVariable long id, @RequestParam String sku,
                                @RequestParam(defaultValue = "") String variantName,
                                @RequestParam String unitCode, @RequestParam TrackingPolicy trackingPolicy,
                                @RequestParam(defaultValue = "0") BigDecimal lengthMm,
                                @RequestParam(defaultValue = "0") BigDecimal widthMm,
                                @RequestParam(defaultValue = "0") BigDecimal heightMm,
                                @RequestParam(defaultValue = "0") BigDecimal weightGrams,
                                @RequestParam(defaultValue = "") String barcode,
                                @RequestParam(defaultValue = "") String attributes,
                                HttpSession session, RedirectAttributes redirect) {
        try {
            catalog.createVariant(actor(session), entityId(session), catalog.sku(actor(session), entityId(session), id)
                            .productId(), sku, variantName, unitCode, trackingPolicy,
                    lengthMm, widthMm, heightMm, weightGrams, barcode, parseAttributes(attributes));
            redirect.addFlashAttribute("message", "Product variant created as a draft SKU.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/catalog/sku/" + id;
    }

    /** Changes a SKU lifecycle state. */
    @PostMapping("/catalog/sku/lifecycle")
    public String lifecycle(@RequestParam long id, @RequestParam CatalogLifecycle status,
                            HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.changeLifecycle(actor(session), entityId(session), id, status),
                "/catalog/sku/" + id, "SKU lifecycle updated.", redirect);
    }

    /** Adds a packaging conversion and optional unique barcode. */
    @PostMapping("/catalog/sku/packaging")
    public String addPackaging(@RequestParam long skuId, @RequestParam String code, @RequestParam String name,
                               @RequestParam BigDecimal unitsPerPackage, @RequestParam(defaultValue = "") String barcode,
                               @RequestParam(defaultValue = "0") BigDecimal lengthMm,
                               @RequestParam(defaultValue = "0") BigDecimal widthMm,
                               @RequestParam(defaultValue = "0") BigDecimal heightMm,
                               @RequestParam(defaultValue = "0") BigDecimal weightGrams,
                               HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.addPackaging(actor(session), entityId(session), skuId, code, name,
                        unitsPerPackage, barcode, lengthMm, widthMm, heightMm, weightGrams),
                "/catalog/sku/" + skuId, "Packaging option created.", redirect);
    }

    /** Adds a bundle, supersession, compatibility or alternate relation. */
    @PostMapping("/catalog/relationships")
    public String relationship(@RequestParam long sourceSkuId, @RequestParam long targetSkuId,
                               @RequestParam RelationshipType type,
                               @RequestParam(required = false) BigDecimal componentQuantity,
                               @RequestParam(defaultValue = "") String note,
                               HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.addRelationship(actor(session), entityId(session), sourceSkuId,
                        targetSkuId, type, componentQuantity, note),
                "/catalog/sku/" + sourceSkuId, "Product relationship recorded.", redirect);
    }

    /** Uploads one bounded local image for a SKU. */
    @PostMapping("/catalog/sku/image")
    public String uploadImage(@RequestParam long skuId, @RequestParam MultipartFile image,
                              HttpSession session, RedirectAttributes redirect) {
        try {
            catalog.saveImage(actor(session), entityId(session), skuId, image.getOriginalFilename(),
                    image.getContentType(), image.getBytes());
            redirect.addFlashAttribute("message", "Local product image saved.");
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        } catch (IOException ex) {
            redirect.addFlashAttribute("error", "Could not read the uploaded image.");
        }
        return "redirect:/catalog/sku/" + skuId;
    }

    /** Shows and creates channel-specific publication records. */
    @GetMapping("/catalog/publications")
    public String publications(@RequestParam(defaultValue = "") String text,
                               @RequestParam(required = false) CatalogChannel channel,
                               @RequestParam(required = false) PublicationStatus status,
                               @RequestParam(defaultValue = "0") int page,
                               HttpSession session, Model model) {
        Actor actor = actor(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("text", text);
            model.addAttribute("channel", channel);
            model.addAttribute("status", status);
            model.addAttribute("channels", CatalogChannel.values());
            model.addAttribute("statuses", PublicationStatus.values());
            model.addAttribute("publications", catalog.searchPublications(actor, entityId(session), text,
                    channel, status, page, 20));
            model.addAttribute("page", page);
            return "catalog/publications";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Creates a draft channel publication. */
    @PostMapping("/catalog/publications")
    public String createPublication(@RequestParam String code, @RequestParam String name,
                                   @RequestParam CatalogChannel channel,
                                   HttpSession session, RedirectAttributes redirect) {
        try {
            long id = catalog.createPublication(actor(session), entityId(session), code, name, channel);
            redirect.addFlashAttribute("message", "Draft catalog created.");
            return "redirect:/catalog/publications/" + id;
        } catch (IllegalArgumentException | SecurityException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/catalog/publications";
        }
    }

    /** Shows a publication's eligible products and lifecycle actions. */
    @GetMapping("/catalog/publications/{id}")
    public String publication(@PathVariable long id, @RequestParam(defaultValue = "") String text,
                              @RequestParam(defaultValue = "0") int page,
                              HttpSession session, Model model) {
        Actor actor = actor(session);
        try {
            var publication = catalog.publication(actor, entityId(session), id);
            model.addAttribute("actor", actor);
            model.addAttribute("publication", publication);
            model.addAttribute("text", text);
            model.addAttribute("page", page);
            model.addAttribute("eligibleSkus",
                    catalog.searchPublicationSkus(actor, entityId(session), id, text, page, 20));
            model.addAttribute("searchableSkus",
                    catalog.searchSkus(actor, entityId(session), "", null, null,
                            CatalogLifecycle.ACTIVE, null, 0, 100).entries());
            return "catalog/publication";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Includes a SKU in a draft publication. */
    @PostMapping("/catalog/publications/include")
    public String includeSku(@RequestParam long publicationId, @RequestParam long skuId,
                             HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.includeSku(actor(session), entityId(session), publicationId, skuId),
                "/catalog/publications/" + publicationId, "SKU added to draft catalog.", redirect);
    }

    /** Excludes a SKU from a draft publication. */
    @PostMapping("/catalog/publications/exclude")
    public String excludeSku(@RequestParam long publicationId, @RequestParam long skuId,
                             HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.excludeSku(actor(session), entityId(session), publicationId, skuId),
                "/catalog/publications/" + publicationId, "SKU removed from draft catalog.", redirect);
    }

    /** Activates or closes a publication using its server-validated lifecycle. */
    @PostMapping("/catalog/publications/status")
    public String publicationStatus(@RequestParam long publicationId, @RequestParam PublicationStatus status,
                                    HttpSession session, RedirectAttributes redirect) {
        return command(() -> catalog.changePublicationStatus(actor(session), entityId(session), publicationId, status),
                "/catalog/publications/" + publicationId, "Catalog publication status updated.", redirect);
    }

    /** Searches active channel catalog contents. */
    @GetMapping("/catalog/channel")
    public String channel(@RequestParam CatalogChannel channel, @RequestParam(defaultValue = "") String text,
                          @RequestParam(defaultValue = "0") int page,
                          HttpSession session, Model model) {
        Actor actor = actor(session);
        try {
            model.addAttribute("actor", actor);
            model.addAttribute("channel", channel);
            model.addAttribute("text", text);
            model.addAttribute("skus", catalog.searchChannelSkus(actor, entityId(session), channel, text, page, 20));
            model.addAttribute("page", page);
            return "catalog/channel";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Compares two to four requested SKUs side-by-side. */
    @GetMapping("/catalog/compare")
    public String compare(@RequestParam String ids, HttpSession session, Model model) {
        Actor actor = actor(session);
        try {
            List<Long> skuIds = List.of(ids.split(",", -1)).stream().map(Long::valueOf).toList();
            var skus = catalog.compareSkus(actor, entityId(session), skuIds);
            Map<Long, Map<String, String>> attributes = new LinkedHashMap<>();
            for (var item : skus) {
                attributes.put(item.id(), catalog.skuAttributes(actor, entityId(session), item.id()));
            }
            model.addAttribute("actor", actor);
            model.addAttribute("skus", skus);
            model.addAttribute("attributesBySku", attributes);
            model.addAttribute("attributeCodes", attributes.values().stream()
                    .flatMap(values -> values.keySet().stream()).distinct().sorted().toList());
            return "catalog/compare";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        } catch (SecurityException ex) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ex.getMessage(), ex);
        }
    }

    /** Renders the CSV dry-run and import report. */
    @GetMapping("/catalog/import")
    public String importPage(HttpSession session, Model model) {
        model.addAttribute("actor", actor(session));
        model.addAttribute("csvHeader", "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes");
        return "catalog/import";
    }

    /** Validates a CSV dry-run or imports all rows only if all validate. */
    @PostMapping("/catalog/import")
    public String importCsv(@RequestParam String csv, @RequestParam(defaultValue = "true") boolean dryRun,
                            HttpSession session, Model model) {
        Actor actor = actor(session);
        try {
            var result = catalog.importCsv(actor, entityId(session), csv, dryRun);
            model.addAttribute("actor", actor);
            model.addAttribute("csvHeader", "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes");
            model.addAttribute("result", result);
            model.addAttribute("csv", csv);
            model.addAttribute("message", dryRun ? "Dry run completed; no products were written."
                    : result.createdCount() + " products imported atomically.");
            return "catalog/import";
        } catch (IllegalArgumentException | SecurityException ex) {
            model.addAttribute("actor", actor);
            model.addAttribute("csvHeader", "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes");
            model.addAttribute("csv", csv);
            model.addAttribute("error", ex.getMessage());
            return "catalog/import";
        }
    }

    private List<CatalogUnit> availableUnits(Actor actor, long entityId) {
        return catalog.searchUnits(actor, entityId, "", 0, 100).entries();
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
            throw new IllegalArgumentException("Invalid category identifier.", ex);
        }
    }

    private static Map<String, String> parseAttributes(String value) {
        if (value == null || value.isBlank()) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (String entry : value.split(";", -1)) {
            int equals = entry.indexOf('=');
            if (equals < 1 || equals == entry.length() - 1
                    || result.put(entry.substring(0, equals).strip(), entry.substring(equals + 1).strip()) != null) {
                throw new IllegalArgumentException("Attributes must use unique CODE=value pairs separated by semicolons.");
            }
        }
        return Map.copyOf(result);
    }
}
