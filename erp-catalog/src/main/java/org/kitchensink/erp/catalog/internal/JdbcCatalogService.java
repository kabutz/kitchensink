// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.internal;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.kitchensink.erp.catalog.api.CatalogAttributeDefinition;
import org.kitchensink.erp.catalog.api.CatalogChannel;
import org.kitchensink.erp.catalog.api.CatalogCategory;
import org.kitchensink.erp.catalog.api.CatalogFamily;
import org.kitchensink.erp.catalog.api.CatalogImage;
import org.kitchensink.erp.catalog.api.CatalogImportResult;
import org.kitchensink.erp.catalog.api.CatalogImportRow;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogLifecycleEvent;
import org.kitchensink.erp.catalog.api.CatalogPage;
import org.kitchensink.erp.catalog.api.CatalogPackaging;
import org.kitchensink.erp.catalog.api.CatalogPublication;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.CatalogUnit;
import org.kitchensink.erp.catalog.api.CatalogRelationship;
import org.kitchensink.erp.catalog.api.PublicationStatus;
import org.kitchensink.erp.catalog.api.RelationshipType;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entity-scoped catalog use cases using explicit SQL and local transactions.
 * The service is stateless and safe for concurrent calls; each mutation locks its legal entity.
 */
public class JdbcCatalogService implements CatalogService {
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,29}");
    private static final Pattern SKU_CODE = Pattern.compile("[A-Z0-9][A-Z0-9._-]{0,39}");
    private static final Pattern BARCODE = Pattern.compile("[A-Za-z0-9_-]{4,80}");
    private static final Pattern UNIT_CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,19}");
    private static final RowMapper<CatalogSku> SKU_ROW = JdbcCatalogService::skuRow;
    private static final RowMapper<CatalogUnit> UNIT_ROW = (rs, row) -> new CatalogUnit(rs.getLong("id"),
            rs.getLong("entity_id"), rs.getString("code"), rs.getString("name"),
            rs.getString("dimension"), rs.getBigDecimal("factor_to_base"));
    private static final RowMapper<CatalogPackaging> PACKAGING_ROW = (rs, row) -> new CatalogPackaging(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("sku_id"), rs.getString("code"),
            rs.getString("name"), rs.getBigDecimal("units_per_package"), rs.getString("barcode"),
            rs.getBigDecimal("length_mm"), rs.getBigDecimal("width_mm"), rs.getBigDecimal("height_mm"),
            rs.getBigDecimal("weight_grams"));
    private static final RowMapper<CatalogRelationship> RELATIONSHIP_ROW = (rs, row) ->
            new CatalogRelationship(rs.getLong("id"), rs.getLong("entity_id"),
                    rs.getLong("source_sku_id"), rs.getLong("target_sku_id"),
                    RelationshipType.valueOf(rs.getString("relationship_type")),
                    rs.getBigDecimal("component_quantity"), rs.getString("note"));
    private static final RowMapper<CatalogPublication> PUBLICATION_ROW = (rs, row) ->
            new CatalogPublication(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"),
                    rs.getString("name"), CatalogChannel.valueOf(rs.getString("channel")),
                    PublicationStatus.valueOf(rs.getString("status")), rs.getInt("eligible_sku_count"),
                    rs.getTimestamp("created_at").toInstant());
    private static final RowMapper<CatalogLifecycleEvent> EVENT_ROW = (rs, row) ->
            new CatalogLifecycleEvent(rs.getString("from_status"), rs.getString("to_status"),
                    rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant());
    private static final String SKU_SELECT = "SELECT s.*, p.name AS product_name, f.code AS family_code, "
            + "c.code AS category_code, u.code AS unit_code FROM catalog_sku s "
            + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
            + "JOIN catalog_family f ON f.entity_id = p.entity_id AND f.id = p.family_id "
            + "JOIN catalog_category c ON c.entity_id = p.entity_id AND c.id = p.category_id "
            + "JOIN catalog_unit u ON u.entity_id = s.entity_id AND u.id = s.unit_id ";
    private static final String CSV_HEADER =
            "sku,name,familyCode,categoryCode,unitCode,trackingPolicy,barcode,attributes";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;

    /**
     * Creates the catalog use-case service.
     * @param jdbc transaction-aware JDBC access
     * @param platform entity membership and append-only audit contract
     */
    public JdbcCatalogService(JdbcTemplate jdbc, PlatformService platform) {
        this.jdbc = jdbc;
        this.platform = platform;
    }

    @Override
    @Transactional
    public long createFamily(Actor actor, long entityId, String code, String name) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeCode(code, "family code");
        String normalizedName = requiredText(name, 120, "family name");
        try {
            long id = insertId("INSERT INTO catalog_family (entity_id, code, name) VALUES (?, ?, ?)",
                    entityId, normalizedCode, normalizedName);
            audit(actor, "Catalog family created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Family code already exists in this entity.", ex);
        }
    }

    @Override
    public CatalogPage<CatalogFamily> searchFamilies(Actor actor, long entityId, String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        List<CatalogFamily> rows = jdbc.query("SELECT * FROM catalog_family WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0) "
                        + "ORDER BY code, id LIMIT ? OFFSET ?",
                (rs, row) -> new CatalogFamily(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("code"), rs.getString("name")),
                entityId, text, text, size + 1, page * size);
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public long createAttributeDefinition(Actor actor, long entityId, long familyId, String code, String name,
                                          boolean required, String allowedValues) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireFamily(entityId, familyId);
        String normalizedCode = normalizeCode(code, "attribute code");
        String normalizedName = requiredText(name, 80, "attribute name");
        String normalizedAllowed = optionalText(allowedValues, 1000, "allowed values");
        if (!normalizedAllowed.isEmpty()) {
            Set<String> choices = new HashSet<>();
            for (String value : normalizedAllowed.split(",", -1)) {
                String choice = value.strip();
                if (choice.isEmpty() || !choices.add(choice.toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("Allowed values must be nonblank and unique.");
                }
            }
        }
        try {
            long id = insertId("INSERT INTO catalog_attribute_definition "
                            + "(entity_id, family_id, code, name, required, allowed_values) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, familyId, normalizedCode, normalizedName, required, normalizedAllowed);
            audit(actor, "Catalog attribute defined: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Attribute code already exists in this family.", ex);
        }
    }

    @Override
    public List<CatalogAttributeDefinition> attributeDefinitions(Actor actor, long entityId, long familyId) {
        authorizeRead(actor, entityId);
        requireFamily(entityId, familyId);
        return List.copyOf(jdbc.query("SELECT * FROM catalog_attribute_definition "
                        + "WHERE entity_id = ? AND family_id = ? ORDER BY code",
                (rs, row) -> new CatalogAttributeDefinition(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getLong("family_id"), rs.getString("code"), rs.getString("name"),
                        rs.getBoolean("required"), rs.getString("allowed_values")), entityId, familyId));
    }

    @Override
    @Transactional
    public long createCategory(Actor actor, long entityId, String code, String name, Long parentId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (parentId != null) {
            requireCategory(entityId, parentId);
        }
        String normalizedCode = normalizeCode(code, "category code");
        String normalizedName = requiredText(name, 120, "category name");
        try {
            long id = insertId("INSERT INTO catalog_category (entity_id, code, name, parent_id) "
                            + "VALUES (?, ?, ?, ?)", entityId, normalizedCode, normalizedName, parentId);
            audit(actor, "Catalog category created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Category code already exists in this entity.", ex);
        }
    }

    @Override
    public List<CatalogCategory> categories(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT * FROM catalog_category WHERE entity_id = ? "
                        + "ORDER BY COALESCE(parent_id, 0), name, id",
                (rs, row) -> new CatalogCategory(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("code"), rs.getString("name"), rs.getObject("parent_id", Long.class)),
                entityId));
    }

    @Override
    @Transactional
    public long createUnit(Actor actor, long entityId, String code, String name, String dimension,
                           BigDecimal factorToBase) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeUnitCode(code);
        String normalizedName = requiredText(name, 80, "unit name");
        String normalizedDimension = normalizeDimension(dimension);
        BigDecimal factor = positiveDecimal(factorToBase, 8, "unit conversion factor");
        try {
            long id = insertId("INSERT INTO catalog_unit (entity_id, code, name, dimension, factor_to_base) "
                            + "VALUES (?, ?, ?, ?, ?)", entityId, normalizedCode, normalizedName,
                    normalizedDimension, factor);
            audit(actor, "Catalog unit created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Unit code already exists in this entity.", ex);
        }
    }

    @Override
    public CatalogUnit unit(Actor actor, long entityId, String code) {
        authorizeRead(actor, entityId);
        String normalizedCode = normalizeUnitCode(code);
        return jdbc.query("SELECT * FROM catalog_unit WHERE entity_id = ? AND code = ?",
                        UNIT_ROW, entityId, normalizedCode).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unit not found in this entity."));
    }

    @Override
    public CatalogUnit productBaseUnit(Actor actor, long entityId, long productId) {
        authorizeRead(actor, entityId);
        if (productId < 1) {
            throw new IllegalArgumentException("Invalid product.");
        }
        return jdbc.query("SELECT u.* FROM catalog_product p JOIN catalog_unit u "
                                + "ON u.entity_id = p.entity_id AND u.id = p.base_unit_id "
                                + "WHERE p.entity_id = ? AND p.id = ?",
                        UNIT_ROW, entityId, productId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product not found in this entity."));
    }

    @Override
    public CatalogPage<CatalogUnit> searchUnits(Actor actor, long entityId, String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        List<CatalogUnit> rows = jdbc.query("SELECT * FROM catalog_unit WHERE entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(code)) > 0 OR LOCATE(LOWER(?), LOWER(name)) > 0) "
                        + "ORDER BY code, id LIMIT ? OFFSET ?",
                UNIT_ROW, entityId, text, text, size + 1, page * size);
        return page(rows, page, size);
    }

    @Override
    public BigDecimal convertQuantity(Actor actor, long entityId, BigDecimal quantity,
                                      String fromCode, String toCode) {
        authorizeRead(actor, entityId);
        if (quantity == null) {
            throw new IllegalArgumentException("Quantity is required.");
        }
        CatalogUnit from = unit(actor, entityId, fromCode);
        CatalogUnit to = unit(actor, entityId, toCode);
        if (!from.dimension().equals(to.dimension())) {
            throw new IllegalArgumentException("Units must share a dimension.");
        }
        return quantity.multiply(from.factorToBase())
                .divide(to.factorToBase(), 6, RoundingMode.HALF_UP);
    }

    @Override
    @Transactional
    public long createProduct(Actor actor, long entityId, String sku, String name, String familyCode,
                              String categoryCode, String unitCode, TrackingPolicy trackingPolicy,
                              BigDecimal lengthMm, BigDecimal widthMm, BigDecimal heightMm,
                              BigDecimal weightGrams, String barcode, Map<String, String> attributes) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedSku = normalizeSku(sku);
        String normalizedName = requiredText(name, 160, "product name");
        long familyId = familyId(entityId, normalizeCode(familyCode, "family code"));
        long categoryId = categoryId(entityId, normalizeCode(categoryCode, "category code"));
        long unitId = unitId(entityId, normalizeUnitCode(unitCode));
        TrackingPolicy tracking = requireTracking(trackingPolicy);
        BigDecimal length = dimension(lengthMm, "length");
        BigDecimal width = dimension(widthMm, "width");
        BigDecimal height = dimension(heightMm, "height");
        BigDecimal weight = dimension(weightGrams, "weight");
        String normalizedBarcode = optionalBarcode(barcode);
        Map<Long, String> normalizedAttributes = validateAttributes(entityId, familyId, attributes);
        String variantKey = variantKey(normalizedAttributes);
        try {
            long productId = insertId("INSERT INTO catalog_product "
                            + "(entity_id, family_id, category_id, base_unit_id, name, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, familyId, categoryId, unitId, normalizedName, actor.id());
            long skuId = insertId("INSERT INTO catalog_sku "
                            + "(entity_id, product_id, sku, variant_key, unit_id, tracking_policy, "
                            + "length_mm, width_mm, height_mm, weight_grams) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, productId, normalizedSku, variantKey, unitId, tracking.name(),
                    length, width, height, weight);
            insertAttributes(entityId, skuId, normalizedAttributes);
            insertId("INSERT INTO catalog_packaging (entity_id, sku_id, code, name, units_per_package, barcode) "
                            + "VALUES (?, ?, 'EA', 'Each', 1, ?)", entityId, skuId, normalizedBarcode);
            recordSkuLifecycle(entityId, skuId, null, CatalogLifecycle.DRAFT, actor.id());
            audit(actor, "Catalog SKU created: " + normalizedSku + " for entity " + entityId);
            return skuId;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("SKU or barcode already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public long createVariant(Actor actor, long entityId, long productId, String sku, String variantName,
                              String unitCode, TrackingPolicy trackingPolicy, BigDecimal lengthMm,
                              BigDecimal widthMm, BigDecimal heightMm, BigDecimal weightGrams,
                              String barcode, Map<String, String> attributes) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        Product product = requireProduct(entityId, productId);
        String normalizedSku = normalizeSku(sku);
        String normalizedName = optionalText(variantName, 160, "variant name");
        long unitId = unitId(entityId, normalizeUnitCode(unitCode));
        ensureSameDimension(entityId, productId, unitId);
        TrackingPolicy tracking = requireTracking(trackingPolicy);
        BigDecimal length = dimension(lengthMm, "length");
        BigDecimal width = dimension(widthMm, "width");
        BigDecimal height = dimension(heightMm, "height");
        BigDecimal weight = dimension(weightGrams, "weight");
        String normalizedBarcode = optionalBarcode(barcode);
        Map<Long, String> normalizedAttributes = validateAttributes(entityId, product.familyId(), attributes);
        if (normalizedAttributes.isEmpty()) {
            throw new IllegalArgumentException("A variant requires at least one family attribute.");
        }
        String variantKey = variantKey(normalizedAttributes);
        try {
            long skuId = insertId("INSERT INTO catalog_sku "
                            + "(entity_id, product_id, sku, variant_key, variant_name, unit_id, tracking_policy, "
                            + "length_mm, width_mm, height_mm, weight_grams) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, productId, normalizedSku, variantKey, normalizedName, unitId,
                    tracking.name(), length, width, height, weight);
            insertAttributes(entityId, skuId, normalizedAttributes);
            insertId("INSERT INTO catalog_packaging (entity_id, sku_id, code, name, units_per_package, barcode) "
                            + "VALUES (?, ?, 'EA', 'Each', 1, ?)", entityId, skuId, normalizedBarcode);
            recordSkuLifecycle(entityId, skuId, null, CatalogLifecycle.DRAFT, actor.id());
            audit(actor, "Catalog variant created: " + normalizedSku + " for entity " + entityId);
            return skuId;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("SKU, variant attributes or barcode already exist.", ex);
        }
    }

    @Override
    public CatalogSku sku(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        return requireSku(entityId, skuId);
    }

    @Override
    public CatalogPage<CatalogSku> searchSkus(Actor actor, long entityId, String text, String familyCode,
                                              String categoryCode, CatalogLifecycle lifecycle,
                                              Long publicationId, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        String familyFilter = familyCode == null || familyCode.isBlank() ? "" : " AND f.code = ?";
        String categoryFilter = categoryCode == null || categoryCode.isBlank() ? "" : " AND c.code = ?";
        String lifecycleFilter = lifecycle == null ? "" : " AND s.lifecycle = ?";
        String publicationFilter = publicationId == null ? "" : " AND EXISTS (SELECT 1 FROM catalog_publication_sku ps "
                + "WHERE ps.entity_id = s.entity_id AND ps.sku_id = s.id AND ps.publication_id = ?)";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text, text));
        if (!familyFilter.isEmpty()) {
            args.add(normalizeCode(familyCode, "family code"));
        }
        if (!categoryFilter.isEmpty()) {
            args.add(normalizeCode(categoryCode, "category code"));
        }
        if (lifecycle != null) {
            args.add(lifecycle.name());
        }
        if (publicationId != null) {
            requirePublication(entityId, publicationId);
            args.add(publicationId);
        }
        args.add(size + 1);
        args.add(page * size);
        List<CatalogSku> rows = jdbc.query(SKU_SELECT + "WHERE s.entity_id = ? AND "
                        + "(LOCATE(LOWER(?), LOWER(s.sku)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(CASE WHEN s.variant_name = '' THEN p.name ELSE s.variant_name END)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(p.description)) > 0)"
                        + familyFilter + categoryFilter + lifecycleFilter + publicationFilter
                        + " ORDER BY s.sku, s.id LIMIT ? OFFSET ?", SKU_ROW, args.toArray());
        return page(rows, page, size);
    }

    @Override
    public CatalogPage<CatalogSku> searchProductVariants(Actor actor, long entityId, long productId,
                                                          String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        requireProduct(entityId, productId);
        List<CatalogSku> rows = jdbc.query(SKU_SELECT + "WHERE s.entity_id = ? AND s.product_id = ? "
                        + "AND (LOCATE(LOWER(?), LOWER(s.sku)) > 0 OR "
                        + "LOCATE(LOWER(?), LOWER(CASE WHEN s.variant_name = '' THEN p.name ELSE s.variant_name END)) > 0) "
                        + "ORDER BY s.sku, s.id LIMIT ? OFFSET ?",
                SKU_ROW, entityId, productId, text, text, size + 1, page * size);
        return page(rows, page, size);
    }

    @Override
    public Map<String, String> skuAttributes(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        requireSku(entityId, skuId);
        Map<String, String> result = new LinkedHashMap<>();
        jdbc.query("SELECT d.code, a.attribute_value FROM catalog_sku_attribute a "
                        + "JOIN catalog_attribute_definition d ON d.entity_id = a.entity_id AND d.id = a.attribute_id "
                        + "WHERE a.entity_id = ? AND a.sku_id = ? ORDER BY d.code",
                rs -> {
                    result.put(rs.getString(1), rs.getString(2));
                }, entityId, skuId);
        return Map.copyOf(result);
    }

    @Override
    @Transactional
    public void changeLifecycle(Actor actor, long entityId, long skuId, CatalogLifecycle target) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CatalogSku current = lockSku(entityId, skuId);
        if (target == null) {
            throw new IllegalArgumentException("SKU lifecycle is required.");
        }
        if (current.lifecycle() == target) {
            return;
        }
        if (!skuTransitionAllowed(current.lifecycle(), target)) {
            throw new IllegalArgumentException("SKU lifecycle transition is not allowed.");
        }
        jdbc.update("UPDATE catalog_sku SET lifecycle = ? WHERE entity_id = ? AND id = ?",
                target.name(), entityId, skuId);
        recordSkuLifecycle(entityId, skuId, current.lifecycle(), target, actor.id());
        audit(actor, "Catalog SKU lifecycle changed: " + current.sku() + " to " + target
                + " for entity " + entityId);
    }

    @Override
    public List<CatalogLifecycleEvent> lifecycleHistory(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        requireSku(entityId, skuId);
        return List.copyOf(jdbc.query("SELECT from_status, to_status, changed_by, changed_at "
                        + "FROM catalog_sku_lifecycle_history WHERE entity_id = ? AND sku_id = ? ORDER BY revision",
                EVENT_ROW, entityId, skuId));
    }

    @Override
    @Transactional
    public long addPackaging(Actor actor, long entityId, long skuId, String code, String name,
                             BigDecimal unitsPerPackage, String barcode, BigDecimal lengthMm,
                             BigDecimal widthMm, BigDecimal heightMm, BigDecimal weightGrams) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireSku(entityId, skuId);
        String normalizedCode = normalizeCode(code, "packaging code");
        String normalizedName = requiredText(name, 100, "packaging name");
        BigDecimal quantity = positiveDecimal(unitsPerPackage, 6, "package quantity");
        String normalizedBarcode = optionalBarcode(barcode);
        try {
            long id = insertId("INSERT INTO catalog_packaging "
                            + "(entity_id, sku_id, code, name, units_per_package, barcode, "
                            + "length_mm, width_mm, height_mm, weight_grams) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, skuId, normalizedCode, normalizedName, quantity, normalizedBarcode,
                    dimension(lengthMm, "length"), dimension(widthMm, "width"),
                    dimension(heightMm, "height"), dimension(weightGrams, "weight"));
            audit(actor, "Catalog packaging created: " + normalizedCode + " for SKU " + skuId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Packaging code or barcode already exists.", ex);
        }
    }

    @Override
    public List<CatalogPackaging> packaging(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        requireSku(entityId, skuId);
        return List.copyOf(jdbc.query("SELECT * FROM catalog_packaging WHERE entity_id = ? AND sku_id = ? "
                        + "ORDER BY code", PACKAGING_ROW, entityId, skuId));
    }

    @Override
    @Transactional
    public long addRelationship(Actor actor, long entityId, long sourceSkuId, long targetSkuId,
                                RelationshipType type, BigDecimal componentQuantity, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireSku(entityId, sourceSkuId);
        requireSku(entityId, targetSkuId);
        if (sourceSkuId == targetSkuId || type == null) {
            throw new IllegalArgumentException("A product relation needs two distinct SKUs and a type.");
        }
        BigDecimal quantity = null;
        if (type == RelationshipType.BUNDLE_COMPONENT) {
            quantity = positiveDecimal(componentQuantity, 6, "bundle component quantity");
        } else if (componentQuantity != null) {
            throw new IllegalArgumentException("Only a bundle component has a component quantity.");
        }
        String normalizedNote = optionalText(note, 500, "relationship note");
        if ((type == RelationshipType.BUNDLE_COMPONENT || type == RelationshipType.SUPERSEDES)
                && reaches(entityId, type, targetSkuId, sourceSkuId)) {
            throw new IllegalArgumentException("Bundle and supersession relationships cannot form a cycle.");
        }
        try {
            long id = insertId("INSERT INTO catalog_relationship "
                            + "(entity_id, source_sku_id, target_sku_id, relationship_type, "
                            + "component_quantity, note, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, sourceSkuId, targetSkuId, type.name(), quantity, normalizedNote, actor.id());
            audit(actor, "Catalog relation added: SKU " + sourceSkuId + " " + type
                    + " SKU " + targetSkuId + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("This product relationship already exists.", ex);
        }
    }

    @Override
    public List<CatalogRelationship> relationships(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        requireSku(entityId, skuId);
        return List.copyOf(jdbc.query("SELECT * FROM catalog_relationship WHERE entity_id = ? "
                        + "AND (source_sku_id = ? OR target_sku_id = ?) ORDER BY relationship_type, id",
                RELATIONSHIP_ROW, entityId, skuId, skuId));
    }

    @Override
    @Transactional
    public long createPublication(Actor actor, long entityId, String code, String name, CatalogChannel channel) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = normalizeCode(code, "catalog code");
        String normalizedName = requiredText(name, 120, "catalog name");
        if (channel == null) {
            throw new IllegalArgumentException("Catalog channel is required.");
        }
        try {
            long id = insertId("INSERT INTO catalog_publication "
                            + "(entity_id, code, name, channel, created_by) VALUES (?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, channel.name(), actor.id());
            recordPublicationStatus(entityId, id, null, PublicationStatus.DRAFT, actor.id());
            audit(actor, "Catalog publication created: " + normalizedCode + " for entity " + entityId);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Catalog code already exists in this entity.", ex);
        }
    }

    @Override
    @Transactional
    public void includeSku(Actor actor, long entityId, long publicationId, long skuId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CatalogPublication publication = lockPublication(entityId, publicationId);
        CatalogSku sku = requireSku(entityId, skuId);
        if (publication.status() != PublicationStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft catalogs can be edited.");
        }
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Only active SKUs can be included in a catalog.");
        }
        try {
            jdbc.update("INSERT INTO catalog_publication_sku (entity_id, publication_id, sku_id, included_by) "
                            + "VALUES (?, ?, ?, ?)", entityId, publicationId, skuId, actor.id());
            audit(actor, "Catalog SKU included: " + sku.sku() + " in " + publication.code());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("SKU is already included in this catalog.", ex);
        }
    }

    @Override
    @Transactional
    public void excludeSku(Actor actor, long entityId, long publicationId, long skuId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CatalogPublication publication = lockPublication(entityId, publicationId);
        requireSku(entityId, skuId);
        if (publication.status() != PublicationStatus.DRAFT) {
            throw new IllegalArgumentException("Only draft catalogs can be edited.");
        }
        if (jdbc.update("DELETE FROM catalog_publication_sku WHERE entity_id = ? AND publication_id = ? AND sku_id = ?",
                entityId, publicationId, skuId) == 0) {
            throw new IllegalArgumentException("SKU is not included in this catalog.");
        }
        audit(actor, "Catalog SKU excluded: " + skuId + " from " + publication.code());
    }

    @Override
    @Transactional
    public void changePublicationStatus(Actor actor, long entityId, long publicationId, PublicationStatus target) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CatalogPublication current = lockPublication(entityId, publicationId);
        if (target == null) {
            throw new IllegalArgumentException("Catalog publication status is required.");
        }
        if (current.status() == target) {
            return;
        }
        if (!publicationTransitionAllowed(current.status(), target)) {
            throw new IllegalArgumentException("Catalog publication transition is not allowed.");
        }
        if (target == PublicationStatus.ACTIVE && current.eligibleSkuCount() == 0) {
            throw new IllegalArgumentException("A catalog needs at least one eligible SKU before activation.");
        }
        jdbc.update("UPDATE catalog_publication SET status = ? WHERE entity_id = ? AND id = ?",
                target.name(), entityId, publicationId);
        recordPublicationStatus(entityId, publicationId, current.status(), target, actor.id());
        audit(actor, "Catalog publication status changed: " + current.code() + " to " + target);
    }

    @Override
    public CatalogPage<CatalogPublication> searchPublications(Actor actor, long entityId, String text,
                                                               CatalogChannel channel, PublicationStatus status,
                                                               int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        String channelFilter = channel == null ? "" : " AND p.channel = ?";
        String statusFilter = status == null ? "" : " AND p.status = ?";
        List<Object> args = new ArrayList<>(List.of(entityId, text, text));
        if (channel != null) {
            args.add(channel.name());
        }
        if (status != null) {
            args.add(status.name());
        }
        args.add(size + 1);
        args.add(page * size);
        List<CatalogPublication> rows = jdbc.query("SELECT p.*, (SELECT COUNT(*) FROM catalog_publication_sku ps "
                        + "JOIN catalog_sku s ON s.entity_id = ps.entity_id AND s.id = ps.sku_id "
                        + "WHERE ps.entity_id = p.entity_id AND ps.publication_id = p.id "
                        + "AND s.lifecycle = 'ACTIVE') AS eligible_sku_count FROM catalog_publication p "
                        + "WHERE p.entity_id = ? AND (LOCATE(LOWER(?), LOWER(p.code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(p.name)) > 0)" + channelFilter + statusFilter
                        + " ORDER BY p.code, p.id LIMIT ? OFFSET ?", PUBLICATION_ROW, args.toArray());
        return page(rows, page, size);
    }

    @Override
    public CatalogPublication publication(Actor actor, long entityId, long publicationId) {
        authorizeRead(actor, entityId);
        return requirePublication(entityId, publicationId);
    }

    @Override
    public CatalogPage<CatalogSku> searchPublicationSkus(Actor actor, long entityId, long publicationId,
                                                          String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        requirePublication(entityId, publicationId);
        String query = SKU_SELECT + "JOIN catalog_publication_sku ps ON ps.entity_id = s.entity_id "
                + "AND ps.sku_id = s.id WHERE s.entity_id = ? AND ps.publication_id = ? "
                + "AND (LOCATE(LOWER(?), LOWER(s.sku)) > 0 OR "
                + "LOCATE(LOWER(?), LOWER(CASE WHEN s.variant_name = '' THEN p.name ELSE s.variant_name END)) > 0) "
                + "ORDER BY s.sku LIMIT ? OFFSET ?";
        List<CatalogSku> rows = jdbc.query(query, SKU_ROW, entityId, publicationId, text, text, size + 1, page * size);
        return page(rows, page, size);
    }

    @Override
    public CatalogPage<CatalogSku> searchChannelSkus(Actor actor, long entityId, CatalogChannel channel,
                                                      String text, int page, int size) {
        return searchChannelSkus(actor, entityId, channel, text, "", "", page, size);
    }

    @Override
    public CatalogPage<CatalogSku> searchChannelSkus(Actor actor, long entityId, CatalogChannel channel,
                                                      String text, String familyCode, String categoryCode,
                                                      int page, int size) {
        authorizeRead(actor, entityId);
        validateSearchPage(text, page, size);
        if (channel == null) {
            throw new IllegalArgumentException("Catalog channel is required.");
        }
        String family = optionalCode(familyCode, "family code");
        String category = optionalCode(categoryCode, "category code");
        List<CatalogSku> rows = jdbc.query(SKU_SELECT + "JOIN catalog_publication_sku ps "
                        + "ON ps.entity_id = s.entity_id AND ps.sku_id = s.id "
                        + "JOIN catalog_publication pub ON pub.entity_id = ps.entity_id AND pub.id = ps.publication_id "
                        + "WHERE s.entity_id = ? AND pub.channel = ? AND pub.status = 'ACTIVE' "
                        + "AND s.lifecycle = 'ACTIVE' AND (LOCATE(LOWER(?), LOWER(s.sku)) > 0 OR "
                        + "LOCATE(LOWER(?), LOWER(CASE WHEN s.variant_name = '' THEN p.name ELSE s.variant_name END)) > 0) "
                        + "AND (? = '' OR f.code = ?) AND (? = '' OR c.code = ?) "
                        + "GROUP BY s.id, s.entity_id, s.product_id, s.sku, s.variant_key, s.variant_name, "
                        + "s.unit_id, s.tracking_policy, s.lifecycle, s.length_mm, s.width_mm, s.height_mm, "
                        + "s.weight_grams, s.created_at, p.name, f.code, c.code, u.code "
                        + "ORDER BY s.sku LIMIT ? OFFSET ?",
                SKU_ROW, entityId, channel.name(), text, text, family, family, category, category,
                size + 1, page * size);
        return page(rows, page, size);
    }

    @Override
    public List<CatalogSku> compareSkus(Actor actor, long entityId, List<Long> skuIds) {
        authorizeRead(actor, entityId);
        if (skuIds == null || skuIds.size() < 2 || skuIds.size() > 4
                || skuIds.stream().anyMatch(Objects::isNull)
                || skuIds.stream().distinct().count() != skuIds.size()) {
            throw new IllegalArgumentException("Compare two to four distinct SKUs.");
        }
        List<CatalogSku> result = new ArrayList<>();
        for (Long id : skuIds) {
            result.add(requireSku(entityId, id));
        }
        return List.copyOf(result);
    }

    @Override
    @Transactional
    public void saveImage(Actor actor, long entityId, long skuId, String filename, String mediaType, byte[] content) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        requireSku(entityId, skuId);
        String normalizedFilename = requiredText(filename, 120, "image filename");
        if (normalizedFilename.contains("/") || normalizedFilename.contains("\\")
                || !normalizedFilename.matches("[A-Za-z0-9][A-Za-z0-9._ -]{0,119}")) {
            throw new IllegalArgumentException("Invalid image filename.");
        }
        Set<String> mediaTypes = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");
        if (mediaType == null || !mediaTypes.contains(mediaType)) {
            throw new IllegalArgumentException("Unsupported local image format.");
        }
        if (content == null || content.length < 1 || content.length > 1_048_576) {
            throw new IllegalArgumentException("Image content must be between 1 byte and 1 MiB.");
        }
        jdbc.update("MERGE INTO catalog_sku_image (entity_id, sku_id, filename, media_type, content, "
                        + "byte_count, changed_by, changed_at) KEY (entity_id, sku_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP)",
                entityId, skuId, normalizedFilename, mediaType, content, content.length, actor.id());
        audit(actor, "Catalog local image saved for SKU " + skuId + " for entity " + entityId);
    }

    @Override
    public CatalogImage image(Actor actor, long entityId, long skuId) {
        authorizeRead(actor, entityId);
        requireSku(entityId, skuId);
        return jdbc.query("SELECT filename, media_type, content FROM catalog_sku_image "
                        + "WHERE entity_id = ? AND sku_id = ?",
                (rs, row) -> new CatalogImage(skuId, rs.getString("filename"),
                        rs.getString("media_type"), rs.getBytes("content")),
                entityId, skuId).stream().findFirst().orElse(null);
    }

    @Override
    @Transactional
    public CatalogImportResult importCsv(Actor actor, long entityId, String csv, boolean dryRun) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        List<List<String>> records = parseCsv(csv);
        if (records.isEmpty() || !records.getFirst().equals(List.of(CSV_HEADER.split(",", -1)))) {
            throw new IllegalArgumentException("CSV header must be " + CSV_HEADER + ".");
        }
        List<CatalogImportRow> rows = new ArrayList<>();
        Set<String> seenSkus = new HashSet<>();
        List<ImportData> validRows = new ArrayList<>();
        for (int i = 1; i < records.size(); i++) {
            List<String> fields = records.get(i);
            List<String> issues = new ArrayList<>();
            if (fields.size() != 8) {
                rows.add(new CatalogImportRow(i + 1, "", "", false, List.of("Expected eight CSV columns.")));
                continue;
            }
            String sku = safeField(fields.get(0));
            String name = safeField(fields.get(1));
            String familyCode = safeField(fields.get(2));
            String categoryCode = safeField(fields.get(3));
            String unitCode = safeField(fields.get(4));
            String trackingValue = safeField(fields.get(5));
            String barcode = safeField(fields.get(6));
            Map<String, String> attributes;
            try {
                attributes = parseAttributes(safeField(fields.get(7)));
            } catch (IllegalArgumentException ex) {
                attributes = Map.of();
                issues.add(ex.getMessage());
            }
            validateImportRow(entityId, sku, name, familyCode, categoryCode, unitCode, trackingValue,
                    barcode, attributes, seenSkus, issues);
            boolean valid = issues.isEmpty();
            rows.add(new CatalogImportRow(i + 1, sku, name, valid, issues));
            if (valid) {
                validRows.add(new ImportData(sku, name, familyCode, categoryCode,
                        unitCode, TrackingPolicy.valueOf(trackingValue), barcode, attributes));
            }
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("CSV must contain at least one product row.");
        }
        boolean valid = rows.stream().allMatch(CatalogImportRow::valid);
        if (dryRun || !valid) {
            return new CatalogImportResult(dryRun, 0, rows);
        }
        for (ImportData row : validRows) {
            createProduct(actor, entityId, row.sku(), row.name(), row.familyCode(), row.categoryCode(),
                    row.unitCode(), row.trackingPolicy(), BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, row.barcode(), row.attributes());
        }
        audit(actor, "Catalog CSV import created " + validRows.size() + " SKUs for entity " + entityId);
        return new CatalogImportResult(false, validRows.size(), rows);
    }

    private void validateImportRow(long entityId, String sku, String name, String familyCode,
                                   String categoryCode, String unitCode, String trackingValue,
                                   String barcode, Map<String, String> attributes,
                                   Set<String> seenSkus, List<String> issues) {
        try {
            String normalizedSku = normalizeSku(sku);
            if (!seenSkus.add(normalizedSku)) {
                issues.add("Duplicate SKU in CSV.");
            }
            if (jdbc.queryForObject("SELECT COUNT(*) FROM catalog_sku WHERE entity_id = ? AND sku = ?",
                    Integer.class, entityId, normalizedSku) > 0) {
                issues.add("SKU already exists.");
            }
        } catch (IllegalArgumentException ex) {
            issues.add(ex.getMessage());
        }
        try {
            requiredText(name, 160, "product name");
        } catch (IllegalArgumentException ex) {
            issues.add(ex.getMessage());
        }
        try {
            long familyId = familyId(entityId, normalizeCode(familyCode, "family code"));
            validateAttributes(entityId, familyId, attributes);
        } catch (IllegalArgumentException ex) {
            issues.add(ex.getMessage());
        }
        try {
            categoryId(entityId, normalizeCode(categoryCode, "category code"));
        } catch (IllegalArgumentException ex) {
            issues.add("Unknown or invalid product category.");
        }
        try {
            unitId(entityId, normalizeUnitCode(unitCode));
        } catch (IllegalArgumentException ex) {
            issues.add("Unknown or invalid unit.");
        }
        try {
            if (trackingValue == null || trackingValue.isBlank()) {
                throw new IllegalArgumentException();
            }
            TrackingPolicy.valueOf(trackingValue);
        } catch (IllegalArgumentException ex) {
            issues.add("Tracking policy must be BULK, LOT or SERIAL.");
        }
        try {
            optionalBarcode(barcode);
        } catch (IllegalArgumentException ex) {
            issues.add(ex.getMessage());
        }
    }

    private Product requireProduct(long entityId, long productId) {
        if (productId < 1) {
            throw new IllegalArgumentException("Invalid product.");
        }
        return jdbc.query("SELECT id, family_id, category_id FROM catalog_product "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> new Product(rs.getLong("id"), rs.getLong("family_id"), rs.getLong("category_id")),
                entityId, productId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product not found in this entity."));
    }

    private CatalogSku requireSku(long entityId, long skuId) {
        if (skuId < 1) {
            throw new IllegalArgumentException("Invalid SKU.");
        }
        return jdbc.query(SKU_SELECT + "WHERE s.entity_id = ? AND s.id = ?", SKU_ROW, entityId, skuId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("SKU not found in this entity."));
    }

    private CatalogSku lockSku(long entityId, long skuId) {
        if (skuId < 1) {
            throw new IllegalArgumentException("Invalid SKU.");
        }
        return jdbc.query(SKU_SELECT + "WHERE s.entity_id = ? AND s.id = ? FOR UPDATE",
                        SKU_ROW, entityId, skuId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("SKU not found in this entity."));
    }

    private CatalogPublication requirePublication(long entityId, long publicationId) {
        if (publicationId < 1) {
            throw new IllegalArgumentException("Invalid catalog publication.");
        }
        return publicationQuery(entityId, publicationId, false).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Catalog publication not found in this entity."));
    }

    private CatalogPublication lockPublication(long entityId, long publicationId) {
        if (publicationId < 1) {
            throw new IllegalArgumentException("Invalid catalog publication.");
        }
        return publicationQuery(entityId, publicationId, true).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Catalog publication not found in this entity."));
    }

    private List<CatalogPublication> publicationQuery(long entityId, long publicationId, boolean lock) {
        return jdbc.query("SELECT p.*, (SELECT COUNT(*) FROM catalog_publication_sku ps "
                        + "JOIN catalog_sku s ON s.entity_id = ps.entity_id AND s.id = ps.sku_id "
                        + "WHERE ps.entity_id = p.entity_id AND ps.publication_id = p.id "
                        + "AND s.lifecycle = 'ACTIVE') AS eligible_sku_count FROM catalog_publication p "
                        + "WHERE p.entity_id = ? AND p.id = ?" + (lock ? " FOR UPDATE" : ""),
                PUBLICATION_ROW, entityId, publicationId);
    }

    private boolean reaches(long entityId, RelationshipType type, long start, long goal) {
        ArrayDeque<Long> pending = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        pending.add(start);
        while (!pending.isEmpty()) {
            long current = pending.removeFirst();
            if (!visited.add(current)) {
                continue;
            }
            if (current == goal) {
                return true;
            }
            pending.addAll(jdbc.query("SELECT target_sku_id FROM catalog_relationship WHERE entity_id = ? "
                            + "AND relationship_type = ? AND source_sku_id = ?",
                    (rs, row) -> rs.getLong(1), entityId, type.name(), current));
        }
        return false;
    }

    private Map<Long, String> validateAttributes(long entityId, long familyId, Map<String, String> values) {
        if (values == null) {
            throw new IllegalArgumentException("Variant attributes are required.");
        }
        List<CatalogAttributeDefinition> definitions = definitionsForFamily(entityId, familyId);
        Map<String, CatalogAttributeDefinition> byCode = new HashMap<>();
        Map<Long, String> normalized = new LinkedHashMap<>();
        for (CatalogAttributeDefinition definition : definitions) {
            byCode.put(definition.code(), definition);
        }
        for (var entry : values.entrySet()) {
            String code = normalizeCode(entry.getKey(), "attribute code");
            CatalogAttributeDefinition definition = byCode.get(code);
            if (definition == null) {
                throw new IllegalArgumentException("Attribute is not defined for this product family: " + code);
            }
            String value = requiredText(entry.getValue(), 500, "attribute value");
            if (!definition.allowedValues().isBlank()) {
                boolean allowed = List.of(definition.allowedValues().split(",", -1)).stream()
                        .map(String::strip).anyMatch(candidate -> candidate.equalsIgnoreCase(value));
                if (!allowed) {
                    throw new IllegalArgumentException("Value is not allowed for attribute " + code + ".");
                }
            }
            normalized.put(definition.id(), value);
        }
        for (CatalogAttributeDefinition definition : definitions) {
            if (definition.required() && !normalized.containsKey(definition.id())) {
                throw new IllegalArgumentException("Required variant attribute is missing: " + definition.code());
            }
        }
        return normalized;
    }

    private List<CatalogAttributeDefinition> definitionsForFamily(long entityId, long familyId) {
        return List.copyOf(jdbc.query("SELECT * FROM catalog_attribute_definition "
                        + "WHERE entity_id = ? AND family_id = ? ORDER BY code",
                (rs, row) -> new CatalogAttributeDefinition(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getLong("family_id"), rs.getString("code"), rs.getString("name"),
                        rs.getBoolean("required"), rs.getString("allowed_values")), entityId, familyId));
    }

    private void ensureSameDimension(long entityId, long productId, long unitId) {
        String productUnitDimension = jdbc.queryForObject("SELECT dimension FROM catalog_unit "
                + "WHERE entity_id = ? AND id = ?", String.class, entityId, unitId);
        String baseDimension = jdbc.queryForObject("SELECT u.dimension FROM catalog_product p "
                        + "JOIN catalog_unit u ON u.entity_id = p.entity_id AND u.id = p.base_unit_id "
                        + "WHERE p.entity_id = ? AND p.id = ?",
                String.class, entityId, productId);
        if (!baseDimension.equals(productUnitDimension)) {
            throw new IllegalArgumentException("Variant unit must share the product's base dimension.");
        }
    }

    private void insertAttributes(long entityId, long skuId, Map<Long, String> values) {
        for (var entry : values.entrySet()) {
            jdbc.update("INSERT INTO catalog_sku_attribute (entity_id, sku_id, attribute_id, attribute_value) "
                            + "VALUES (?, ?, ?, ?)", entityId, skuId, entry.getKey(), entry.getValue());
        }
    }

    private static String variantKey(Map<Long, String> values) {
        return values.isEmpty() ? "DEFAULT" : values.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + entry.getValue().toLowerCase(Locale.ROOT))
                .reduce((first, next) -> first + ";" + next).orElseThrow();
    }

    private long familyId(long entityId, String code) {
        return jdbc.query("SELECT id FROM catalog_family WHERE entity_id = ? AND code = ?",
                        (rs, row) -> rs.getLong(1), entityId, code).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product family not found in this entity."));
    }

    private long categoryId(long entityId, String code) {
        return jdbc.query("SELECT id FROM catalog_category WHERE entity_id = ? AND code = ?",
                        (rs, row) -> rs.getLong(1), entityId, code).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Product category not found in this entity."));
    }

    private long unitId(long entityId, String code) {
        return jdbc.query("SELECT id FROM catalog_unit WHERE entity_id = ? AND code = ?",
                        (rs, row) -> rs.getLong(1), entityId, code).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unit not found in this entity."));
    }

    private void requireFamily(long entityId, long familyId) {
        if (familyId < 1 || jdbc.queryForObject("SELECT COUNT(*) FROM catalog_family "
                + "WHERE entity_id = ? AND id = ?", Integer.class, entityId, familyId) == 0) {
            throw new IllegalArgumentException("Product family not found in this entity.");
        }
    }

    private void requireCategory(long entityId, long categoryId) {
        if (categoryId < 1 || jdbc.queryForObject("SELECT COUNT(*) FROM catalog_category "
                + "WHERE entity_id = ? AND id = ?", Integer.class, entityId, categoryId) == 0) {
            throw new IllegalArgumentException("Category not found in this entity.");
        }
    }

    private void recordSkuLifecycle(long entityId, long skuId, CatalogLifecycle from,
                                    CatalogLifecycle to, String actorId) {
        int revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM catalog_sku_lifecycle_history WHERE entity_id = ? AND sku_id = ?",
                Integer.class, entityId, skuId);
        jdbc.update("INSERT INTO catalog_sku_lifecycle_history "
                        + "(entity_id, sku_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, skuId, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private void recordPublicationStatus(long entityId, long publicationId, PublicationStatus from,
                                         PublicationStatus to, String actorId) {
        int revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM catalog_publication_history WHERE entity_id = ? AND publication_id = ?",
                Integer.class, entityId, publicationId);
        jdbc.update("INSERT INTO catalog_publication_history "
                        + "(entity_id, publication_id, revision, from_status, to_status, changed_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, publicationId, revision, from == null ? null : from.name(), to.name(), actorId);
    }

    private long insertId(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keyHolder);
        Object keyValue = keyHolder.getKeyList().stream().findFirst().map(keys -> keys.get("ID")).orElse(null);
        if (!(keyValue instanceof Number key)) {
            throw new IllegalStateException("The database did not return a generated catalog identifier.");
        }
        return key.longValue();
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change catalog records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private static CatalogSku skuRow(ResultSet rs, int row) throws SQLException {
        String variantName = rs.getString("variant_name");
        return new CatalogSku(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("product_id"),
                rs.getString("sku"), rs.getString("variant_key"),
                variantName.isBlank() ? rs.getString("product_name") : variantName,
                rs.getString("family_code"), rs.getString("category_code"), rs.getString("unit_code"),
                TrackingPolicy.valueOf(rs.getString("tracking_policy")),
                CatalogLifecycle.valueOf(rs.getString("lifecycle")), rs.getBigDecimal("length_mm"),
                rs.getBigDecimal("width_mm"), rs.getBigDecimal("height_mm"), rs.getBigDecimal("weight_grams"));
    }

    private static boolean skuTransitionAllowed(CatalogLifecycle from, CatalogLifecycle to) {
        return switch (from) {
            case DRAFT -> to == CatalogLifecycle.ACTIVE || to == CatalogLifecycle.INACTIVE;
            case ACTIVE -> to == CatalogLifecycle.INACTIVE || to == CatalogLifecycle.DISCONTINUED;
            case INACTIVE -> to == CatalogLifecycle.ACTIVE || to == CatalogLifecycle.DISCONTINUED;
            case DISCONTINUED -> false;
        };
    }

    private static boolean publicationTransitionAllowed(PublicationStatus from, PublicationStatus to) {
        return (from == PublicationStatus.DRAFT && (to == PublicationStatus.ACTIVE || to == PublicationStatus.CLOSED))
                || (from == PublicationStatus.ACTIVE && to == PublicationStatus.CLOSED);
    }

    private static String normalizeCode(String value, String label) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String optionalCode(String value, String label) {
        return value == null || value.isBlank() ? "" : normalizeCode(value, label);
    }

    private static String normalizeSku(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!SKU_CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid SKU.");
        }
        return normalized;
    }

    private static String normalizeUnitCode(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!UNIT_CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid unit code.");
        }
        return normalized;
    }

    private static String normalizeDimension(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid unit dimension.");
        }
        return normalized;
    }

    private static String requiredText(String value, int maximum, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String optionalText(String value, int maximum, String label) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > maximum) {
            throw new IllegalArgumentException("Invalid " + label + ".");
        }
        return normalized;
    }

    private static String optionalBarcode(String value) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty()) {
            return null;
        }
        if (!BARCODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid barcode.");
        }
        return normalized;
    }

    private static TrackingPolicy requireTracking(TrackingPolicy trackingPolicy) {
        if (trackingPolicy == null) {
            throw new IllegalArgumentException("Tracking policy is required.");
        }
        return trackingPolicy;
    }

    private static BigDecimal dimension(BigDecimal value, String label) {
        BigDecimal normalized = value == null ? BigDecimal.ZERO : value;
        if (normalized.signum() < 0) {
            throw new IllegalArgumentException(label + " must not be negative.");
        }
        try {
            BigDecimal scaled = normalized.setScale(3, RoundingMode.UNNECESSARY);
            if (scaled.precision() > 12) {
                throw new IllegalArgumentException(label + " exceeds the supported dimension.");
            }
            return scaled;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " allows at most three decimal places.", ex);
        }
    }

    private static BigDecimal positiveDecimal(BigDecimal value, int scale, String label) {
        if (value == null || value.signum() <= 0) {
            throw new IllegalArgumentException(label + " must be positive.");
        }
        try {
            BigDecimal normalized = value.setScale(scale, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new IllegalArgumentException(label + " exceeds the supported precision.");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException(label + " has too many decimal places.", ex);
        }
    }

    private static void validateSearchPage(String text, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid catalog search text or page.");
        }
    }

    private static <T> CatalogPage<T> page(List<T> rows, int page, int size) {
        boolean hasNext = rows.size() > size && page < 1000;
        return new CatalogPage<>(hasNext ? rows.subList(0, size) : rows, hasNext);
    }

    private static List<List<String>> parseCsv(String csv) {
        if (csv == null || csv.isBlank() || csv.length() > 1_000_000) {
            throw new IllegalArgumentException("CSV is required and must be at most one megabyte.");
        }
        List<List<String>> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < csv.length(); i++) {
            char current = csv.charAt(i);
            if (quoted) {
                if (current == '"') {
                    if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    field.append(current);
                }
            } else if (current == '"' && field.isEmpty()) {
                quoted = true;
            } else if (current == ',') {
                row.add(field.toString().strip());
                field.setLength(0);
            } else if (current == '\n' || current == '\r') {
                row.add(field.toString().strip());
                field.setLength(0);
                if (!row.stream().allMatch(String::isEmpty)) {
                    records.add(List.copyOf(row));
                }
                row.clear();
                if (current == '\r' && i + 1 < csv.length() && csv.charAt(i + 1) == '\n') {
                    i++;
                }
            } else {
                field.append(current);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV contains an unterminated quoted field.");
        }
        if (!field.isEmpty() || !row.isEmpty()) {
            row.add(field.toString().strip());
            records.add(List.copyOf(row));
        }
        return records;
    }

    private static String safeField(String field) {
        if (field.indexOf('\u0000') >= 0) {
            throw new IllegalArgumentException("CSV values cannot contain NUL.");
        }
        return field;
    }

    private static Map<String, String> parseAttributes(String field) {
        if (field == null || field.isBlank()) {
            return Map.of();
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String part : field.split(";", -1)) {
            int separator = part.indexOf('=');
            if (separator <= 0 || separator == part.length() - 1) {
                throw new IllegalArgumentException("CSV attributes use CODE=value pairs separated by semicolons.");
            }
            String code = normalizeCode(part.substring(0, separator), "attribute code");
            if (values.put(code, part.substring(separator + 1).strip()) != null) {
                throw new IllegalArgumentException("CSV contains a duplicate attribute code.");
            }
        }
        return Map.copyOf(values);
    }

    private record Product(long id, long familyId, long categoryId) {}

    private record ImportData(String sku, String name, String familyCode, String categoryCode,
                              String unitCode, TrackingPolicy trackingPolicy, String barcode,
                              Map<String, String> attributes) {}
}
