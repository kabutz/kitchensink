// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped product master, inventory identification and local catalog use cases. */
public interface CatalogService {
    /** Creates a product family with an entity-unique code. */
    long createFamily(Actor actor, long entityId, String code, String name);

    /** Searches families by literal code/name with bounded pagination. */
    CatalogPage<CatalogFamily> searchFamilies(Actor actor, long entityId, String text, int page, int size);

    /** Adds a family-specific attribute with optional comma-separated allowed values. */
    long createAttributeDefinition(Actor actor, long entityId, long familyId, String code, String name,
                                   boolean required, String allowedValues);

    /** Reads family attribute definitions in stable code order. */
    List<CatalogAttributeDefinition> attributeDefinitions(Actor actor, long entityId, long familyId);

    /** Creates a category below an optional same-entity parent. */
    long createCategory(Actor actor, long entityId, String code, String name, Long parentId);

    /** Reads the full category tree in parent/name order. */
    List<CatalogCategory> categories(Actor actor, long entityId);

    /** Creates a unit conversion where factor-to-base is positive and dimension-scoped. */
    long createUnit(Actor actor, long entityId, String code, String name, String dimension,
                    BigDecimal factorToBase);

    /** Reads an entity unit by code. */
    CatalogUnit unit(Actor actor, long entityId, String code);

    /**
     * Reads the immutable unit selected as a product's conversion base.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param productId entity-scoped product identifier
     * @return the configured product base unit, including its factor and dimension
     * @throws IllegalArgumentException if the entity or product is invalid or not found
     * @throws SecurityException if the actor cannot read Catalog in this entity
     */
    CatalogUnit productBaseUnit(Actor actor, long entityId, long productId);

    /** Searches units by literal code/name with bounded pagination. */
    CatalogPage<CatalogUnit> searchUnits(Actor actor, long entityId, String text, int page, int size);

    /**
     * Converts a quantity using source and target factors, rounded to six decimal places HALF_UP.
     * @return converted target-unit quantity
     */
    BigDecimal convertQuantity(Actor actor, long entityId, BigDecimal quantity, String fromCode, String toCode);

    /**
     * Creates a master product and its first sellable SKU in one transaction.
     * The initial SKU is always a draft.
     */
    long createProduct(Actor actor, long entityId, String sku, String name, String familyCode,
                       String categoryCode, String unitCode, TrackingPolicy trackingPolicy,
                       BigDecimal lengthMm, BigDecimal widthMm, BigDecimal heightMm,
                       BigDecimal weightGrams, String barcode, Map<String, String> attributes);

    /** Creates a unique sellable variant under an existing master product. */
    long createVariant(Actor actor, long entityId, long productId, String sku, String variantName,
                       String unitCode, TrackingPolicy trackingPolicy,
                       BigDecimal lengthMm, BigDecimal widthMm, BigDecimal heightMm,
                       BigDecimal weightGrams, String barcode, Map<String, String> attributes);

    /** Reads a SKU, retaining inactive/discontinued historical references. */
    CatalogSku sku(Actor actor, long entityId, long skuId);

    /** Searches the entity SKU master by literal text, family/category/lifecycle and optional catalog. */
    CatalogPage<CatalogSku> searchSkus(Actor actor, long entityId, String text, String familyCode,
                                       String categoryCode, CatalogLifecycle lifecycle,
                                       Long publicationId, int page, int size);

    /** Searches variants belonging to one product with bounded literal search and pagination. */
    CatalogPage<CatalogSku> searchProductVariants(Actor actor, long entityId, long productId,
                                                   String text, int page, int size);

    /** Reads one SKU's attribute values in stable code order. */
    Map<String, String> skuAttributes(Actor actor, long entityId, long skuId);

    /** Changes SKU lifecycle using the documented transitions and records history/audit. */
    void changeLifecycle(Actor actor, long entityId, long skuId, CatalogLifecycle target);

    /** Reads SKU lifecycle events oldest first. */
    List<CatalogLifecycleEvent> lifecycleHistory(Actor actor, long entityId, long skuId);

    /** Adds packaging with a positive base-unit quantity and entity-unique optional barcode. */
    long addPackaging(Actor actor, long entityId, long skuId, String code, String name,
                      BigDecimal unitsPerPackage, String barcode, BigDecimal lengthMm,
                      BigDecimal widthMm, BigDecimal heightMm, BigDecimal weightGrams);

    /** Lists packaging options in stable code order. */
    List<CatalogPackaging> packaging(Actor actor, long entityId, long skuId);

    /** Adds a bundle, compatibility, supersession or alternate relation. */
    long addRelationship(Actor actor, long entityId, long sourceSkuId, long targetSkuId,
                         RelationshipType type, BigDecimal componentQuantity, String note);

    /** Reads outgoing and incoming product relations for a SKU. */
    List<CatalogRelationship> relationships(Actor actor, long entityId, long skuId);

    /** Creates a draft channel catalog. */
    long createPublication(Actor actor, long entityId, String code, String name, CatalogChannel channel);

    /** Adds an active SKU to a draft catalog; closed catalogs cannot be edited. */
    void includeSku(Actor actor, long entityId, long publicationId, long skuId);

    /** Removes a SKU from a draft catalog. */
    void excludeSku(Actor actor, long entityId, long publicationId, long skuId);

    /** Activates a non-empty draft catalog. */
    void changePublicationStatus(Actor actor, long entityId, long publicationId, PublicationStatus status);

    /** Searches channel publications by literal text and optional status. */
    CatalogPage<CatalogPublication> searchPublications(Actor actor, long entityId, String text,
                                                        CatalogChannel channel, PublicationStatus status,
                                                        int page, int size);

    /** Reads one publication by its entity-scoped identifier. */
    CatalogPublication publication(Actor actor, long entityId, long publicationId);

    /** Reads the SKUs included in a publication, including drafts and closed historical catalogs. */
    CatalogPage<CatalogSku> searchPublicationSkus(Actor actor, long entityId, long publicationId,
                                                   String text, int page, int size);

    /** Reads eligible SKUs for an active channel, excluding inactive/discontinued items. */
    CatalogPage<CatalogSku> searchChannelSkus(Actor actor, long entityId, CatalogChannel channel,
                                               String text, int page, int size);

    /**
     * Searches eligible SKUs for an active channel with exact family and category facets.
     * Blank family/category codes do not filter; nonblank codes are case-insensitive.
     * Facets are applied before bounded pagination.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param channel publication channel
     * @param text optional literal SKU/name search
     * @param familyCode optional family code
     * @param categoryCode optional category code
     * @param page zero-based page, 0–1000
     * @param size page size, 1–100
     * @return matching active published SKUs
     */
    CatalogPage<CatalogSku> searchChannelSkus(Actor actor, long entityId, CatalogChannel channel,
                                               String text, String familyCode, String categoryCode,
                                               int page, int size);

    /** Returns selected SKU details in request order for a comparison screen. */
    List<CatalogSku> compareSkus(Actor actor, long entityId, List<Long> skuIds);

    /** Stores a bounded local image for the SKU; replaces the current image atomically. */
    void saveImage(Actor actor, long entityId, long skuId, String filename, String mediaType, byte[] content);

    /** Reads the stored local image, or null when none is present. */
    CatalogImage image(Actor actor, long entityId, long skuId);

    /**
     * Validates CSV rows or imports all valid rows atomically. Required header:
     * sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes.
     * Invalid imports never create any products. A failure during any row write rolls back the entire batch,
     * including its audit effects.
     *
     * @param actor persona invoking the import
     * @param entityId legal entity that owns the imported products
     * @param csv CSV header and product rows to validate or import
     * @param dryRun true to validate without persisting products
     * @return row validation results and the number of created SKUs; the count is zero for dry runs or invalid rows
     * @throws IllegalArgumentException if the CSV is malformed or a duplicate SKU or barcode prevents persistence
     * @throws SecurityException if the actor is not authorized to write to the entity
     */
    CatalogImportResult importCsv(Actor actor, long entityId, String csv, boolean dryRun);
}
