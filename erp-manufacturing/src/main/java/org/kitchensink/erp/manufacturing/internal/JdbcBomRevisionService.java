// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomComponent;
import org.kitchensink.erp.manufacturing.api.BomExplosion;
import org.kitchensink.erp.manufacturing.api.BomExplosionCalculator;
import org.kitchensink.erp.manufacturing.api.BomExplosionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevision;
import org.kitchensink.erp.manufacturing.api.BomRevisionPage;
import org.kitchensink.erp.manufacturing.api.BomRevisionRequest;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for immutable, entity-scoped BOM revisions. */
public class JdbcBomRevisionService implements BomRevisionService {
    private static final String HEADER_COLUMNS = "id, parent_sku_id, revision_code, output_unit_code, "
            + "effective_from, effective_through";
    private static final RowMapper<Header> HEADER_MAPPER = (rs, row) -> new Header(rs.getLong("id"),
            rs.getLong("parent_sku_id"), rs.getString("revision_code"), rs.getString("output_unit_code"),
            rs.getDate("effective_from").toLocalDate(),
            rs.getDate("effective_through") == null ? null : rs.getDate("effective_through").toLocalDate());

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final BomExplosionCalculator calculator;

    /** Creates the adapter using public Platform/Catalog contracts and transaction-aware JDBC. */
    public JdbcBomRevisionService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.calculator = new BomExplosionCalculator();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public BomRevision createRevision(Actor actor, long entityId, BomRevisionRequest request) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Objects.requireNonNull(request, "request");

        BomRevision existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!matches(existing, request)) {
                throw new IllegalArgumentException("BOM request key was already used with different revision content");
            }
            return existing;
        }

        CatalogSku parent = requireActiveSku(actor, entityId, request.parentSkuId());
        catalog.unit(actor, entityId, parent.unitCode());
        for (BomComponent component : request.components()) {
            CatalogSku componentSku = requireActiveSku(actor, entityId, component.skuId());
            catalog.unit(actor, entityId, component.unitCode());
            if (!componentSku.unitCode().equals(component.unitCode())) {
                throw new IllegalArgumentException("BOM line unit must match its Catalog component base unit");
            }
        }

        ensureRevisionCodeAvailable(entityId, request.parentSkuId(), request.revisionCode());
        ensureNoEffectiveDateOverlap(entityId, request);
        long revisionId = insertHeader(actor, entityId, request, parent.unitCode());
        insertComponents(entityId, revisionId, request.components());
        platform.recordAuditEvent(actor, "Manufacturing BOM revision created: " + revisionId
                + " (" + request.revisionCode() + ")");
        return new BomRevision(revisionId, request.parentSkuId(), request.revisionCode(), parent.unitCode(),
                request.effectiveFrom(), request.effectiveThrough(), request.components());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public BomRevision revision(Actor actor, long entityId, long revisionId) {
        requireEntityAccess(actor, entityId);
        if (revisionId < 1) {
            throw new IllegalArgumentException("BOM revision identifier must be positive");
        }
        return loadRevision(entityId, revisionId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public BomRevisionPage searchRevisions(Actor actor, long entityId, Long parentSkuId,
                                           String text, int page, int size) {
        requireEntityAccess(actor, entityId);
        if (page < 0 || page > 1000 || size < 1 || size > 100 || (parentSkuId != null && parentSkuId < 1)) {
            throw new IllegalArgumentException("BOM revision search is outside its supported bounds");
        }
        String filter = text == null ? "" : text.trim();
        if (filter.length() > 100) {
            throw new IllegalArgumentException("BOM revision search text must not exceed 100 characters");
        }
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (parentSkuId != null) {
            where.append(" AND parent_sku_id = ?");
            parameters.add(parentSkuId);
        }
        if (!filter.isEmpty()) {
            where.append(" AND UPPER(revision_code) LIKE ? ESCAPE '!'");
            parameters.add("%" + escapeLike(filter.toUpperCase(Locale.ROOT)) + "%");
        }

        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_bom_revision" + where,
                Integer.class, parameters.toArray());
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size + 1);
        pageParameters.add((long) page * size);
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_bom_revision" + where
                        + " ORDER BY parent_sku_id, effective_from DESC, revision_code, id LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), pageParameters.toArray());
        boolean hasNext = ids.size() > size;
        List<BomRevision> revisions = ids.stream().limit(size)
                .map(id -> loadRevision(entityId, id)).toList();
        return new BomRevisionPage(revisions, page, size, hasNext);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public BomExplosion explode(Actor actor, long entityId, long rootSkuId, BigDecimal quantity,
                                LocalDate requiredOn) {
        requireEntityAccess(actor, entityId);
        CatalogSku root = requireActiveSku(actor, entityId, rootSkuId);
        List<BomRevision> revisions = jdbc.query("SELECT id FROM manufacturing_bom_revision WHERE entity_id = ? ORDER BY id",
                        (rs, row) -> rs.getLong("id"), entityId)
                .stream().map(id -> loadRevision(entityId, id)).toList();
        return calculator.explode(new BomExplosionRequest(rootSkuId, root.unitCode(), quantity, requiredOn, revisions));
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        platform.legalEntity(actor, entityId);
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may create a BOM revision");
        }
    }

    private CatalogSku requireActiveSku(Actor actor, long entityId, long skuId) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("BOM revisions require active Catalog SKUs");
        }
        return sku;
    }

    private BomRevision findByRequestKey(long entityId, String requestKey) {
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_bom_revision WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> rs.getLong("id"), entityId, requestKey);
        return ids.isEmpty() ? null : loadRevision(entityId, ids.getFirst());
    }

    private boolean matches(BomRevision existing, BomRevisionRequest request) {
        return existing.parentSkuId() == request.parentSkuId()
                && existing.revisionCode().equals(request.revisionCode())
                && existing.effectiveFrom().equals(request.effectiveFrom())
                && Objects.equals(existing.effectiveThrough(), request.effectiveThrough())
                && existing.components().equals(request.components());
    }

    private void ensureRevisionCodeAvailable(long entityId, long parentSkuId, String revisionCode) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_bom_revision"
                        + " WHERE entity_id = ? AND parent_sku_id = ? AND revision_code = ?",
                Integer.class, entityId, parentSkuId, revisionCode);
        if (count != null && count > 0) {
            throw new IllegalArgumentException("BOM revision code already exists for this parent SKU");
        }
    }

    private void ensureNoEffectiveDateOverlap(long entityId, BomRevisionRequest request) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM manufacturing_bom_revision"
                + " WHERE entity_id = ? AND parent_sku_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId, request.parentSkuId()));
        if (request.effectiveThrough() != null) {
            sql.append(" AND effective_from <= ?");
            parameters.add(Date.valueOf(request.effectiveThrough()));
        }
        sql.append(" AND (effective_through IS NULL OR effective_through >= ?)");
        parameters.add(Date.valueOf(request.effectiveFrom()));
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, parameters.toArray());
        if (count != null && count > 0) {
            throw new IllegalArgumentException("BOM revision effective dates overlap an existing revision");
        }
    }

    private long insertHeader(Actor actor, long entityId, BomRevisionRequest request, String outputUnitCode) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_bom_revision"
                    + " (entity_id, parent_sku_id, request_key, revision_code, output_unit_code, effective_from, effective_through)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, request.parentSkuId());
            statement.setString(3, request.requestKey());
            statement.setString(4, request.revisionCode());
            statement.setString(5, outputUnitCode);
            statement.setDate(6, Date.valueOf(request.effectiveFrom()));
            if (request.effectiveThrough() == null) {
                statement.setNull(7, java.sql.Types.DATE);
            } else {
                statement.setDate(7, Date.valueOf(request.effectiveThrough()));
            }
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a BOM revision identifier");
        }
        return generatedId.longValue();
    }

    private void insertComponents(long entityId, long revisionId, List<BomComponent> components) {
        for (BomComponent component : components) {
            jdbc.update("INSERT INTO manufacturing_bom_component"
                            + " (entity_id, revision_id, line_number, sku_id, unit_code, quantity_per, expected_scrap_fraction)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, revisionId, component.lineNumber(), component.skuId(), component.unitCode(),
                    component.quantityPer().toPlainString(), component.expectedScrapFraction().toPlainString());
        }
    }

    private BomRevision loadRevision(long entityId, long revisionId) {
        Header header;
        try {
            header = jdbc.queryForObject("SELECT " + HEADER_COLUMNS + " FROM manufacturing_bom_revision"
                            + " WHERE entity_id = ? AND id = ?",
                    HEADER_MAPPER, entityId, revisionId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("BOM revision does not exist for this legal entity", exception);
        }
        List<BomComponent> components = jdbc.query("SELECT line_number, sku_id, unit_code, quantity_per,"
                        + " expected_scrap_fraction FROM manufacturing_bom_component"
                        + " WHERE entity_id = ? AND revision_id = ? ORDER BY line_number",
                (rs, row) -> new BomComponent(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("unit_code"), new BigDecimal(rs.getString("quantity_per")),
                        new BigDecimal(rs.getString("expected_scrap_fraction"))), entityId, revisionId);
        return new BomRevision(header.id(), header.parentSkuId(), header.revisionCode(), header.outputUnitCode(),
                header.effectiveFrom(), header.effectiveThrough(), components);
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record Header(long id, long parentSkuId, String revisionCode, String outputUnitCode,
                          LocalDate effectiveFrom, LocalDate effectiveThrough) {}
}
