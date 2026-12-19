// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.BomExplosion;
import org.kitchensink.erp.manufacturing.api.BomRevisionService;
import org.kitchensink.erp.manufacturing.api.ExplodedComponent;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderDraftRequest;
import org.kitchensink.erp.manufacturing.api.WorkOrderHistoryEntry;
import org.kitchensink.erp.manufacturing.api.WorkOrderMaterial;
import org.kitchensink.erp.manufacturing.api.WorkOrderOperation;
import org.kitchensink.erp.manufacturing.api.WorkOrderPage;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for entity-scoped draft production orders and immutable BOM lineage. */
public class JdbcWorkOrderService implements WorkOrderService {
    private static final String HEADER_COLUMNS = "id, entity_id, reference, sku_id, sku_code, sku_name, quantity, "
            + "unit_code, required_on, state, created_at";
    private static final RowMapper<Header> HEADER_MAPPER = (rs, row) -> new Header(rs.getLong("id"),
            rs.getLong("entity_id"), rs.getString("reference"), rs.getLong("sku_id"), rs.getString("sku_code"),
            rs.getString("sku_name"), new BigDecimal(rs.getString("quantity")), rs.getString("unit_code"),
            rs.getDate("required_on").toLocalDate(), WorkOrderState.valueOf(rs.getString("state")),
            Instant.parse(rs.getString("created_at")));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final BomRevisionService bomRevisions;
    private final Clock clock;

    /** Creates the adapter using public business contracts and a deterministic UTC clock. */
    public JdbcWorkOrderService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                BomRevisionService bomRevisions, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.bomRevisions = Objects.requireNonNull(bomRevisions, "bomRevisions");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public WorkOrder createDraft(Actor actor, long entityId, WorkOrderDraftRequest request) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Objects.requireNonNull(request, "request");

        Header existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!matches(existing, request)) {
                throw new IllegalArgumentException("Work-order request key was already used with different content");
            }
            return loadWorkOrder(entityId, existing.id());
        }
        ensureReferenceAvailable(entityId, request.reference());

        CatalogSku sku = requireActiveSku(actor, entityId, request.skuId());
        BomExplosion explosion = bomRevisions.explode(actor, entityId, sku.id(), request.quantity(), request.requiredOn());
        if (!explosion.rootUnitCode().equals(sku.unitCode())) {
            throw new IllegalArgumentException("BOM output unit must match the Catalog finished SKU base unit");
        }
        validatePersistableExplosion(explosion);

        Instant createdAt = clock.instant();
        long workOrderId = insertHeader(entityId, request, sku, createdAt);
        insertMaterials(entityId, workOrderId, explosion.components());
        insertEvent(entityId, workOrderId, 1, null, WorkOrderState.DRAFT, null, actor.id(), createdAt);
        platform.recordAuditEvent(actor, "Manufacturing work-order draft created: " + request.reference());
        return loadWorkOrder(entityId, workOrderId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public WorkOrder workOrder(Actor actor, long entityId, long workOrderId) {
        requireEntityAccess(actor, entityId);
        if (workOrderId < 1) {
            throw new IllegalArgumentException("Work-order identifier must be positive");
        }
        return loadWorkOrder(entityId, workOrderId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public WorkOrderPage searchWorkOrders(Actor actor, long entityId, String text, String state, int page, int size) {
        requireEntityAccess(actor, entityId);
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Work-order search is outside its supported page bounds");
        }
        String filter = text == null ? "" : text.trim();
        if (filter.length() > 100) {
            throw new IllegalArgumentException("Work-order search text must not exceed 100 characters");
        }
        WorkOrderState requestedState = parseState(state);
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (requestedState != null) {
            where.append(" AND state = ?");
            parameters.add(requestedState.name());
        }
        if (!filter.isEmpty()) {
            String pattern = "%" + escapeLike(filter.toUpperCase(Locale.ROOT)) + "%";
            where.append(" AND (UPPER(reference) LIKE ? ESCAPE '!' OR UPPER(sku_code) LIKE ? ESCAPE '!'"
                    + " OR UPPER(sku_name) LIKE ? ESCAPE '!')");
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
        }
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size + 1);
        pageParameters.add((long) page * size);
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_work_order" + where
                        + " ORDER BY required_on, reference, id LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), pageParameters.toArray());
        boolean hasNext = ids.size() > size;
        List<WorkOrder> entries = ids.stream().limit(size).map(id -> loadWorkOrder(entityId, id)).toList();
        return new WorkOrderPage(entries, page, size, hasNext);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public WorkOrder cancelDraft(Actor actor, long entityId, long workOrderId, String reason) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        if (workOrderId < 1) {
            throw new IllegalArgumentException("Work-order identifier must be positive");
        }
        String normalizedReason = normalizeReason(reason);
        Header header = findHeader(entityId, workOrderId, true);
        List<WorkOrderHistoryEntry> history = loadHistory(entityId, workOrderId);
        if (header.state() == WorkOrderState.CANCELLED) {
            WorkOrderHistoryEntry last = history.getLast();
            if (normalizedReason.equals(last.reason())) {
                return loadWorkOrder(entityId, workOrderId);
            }
            throw new IllegalArgumentException("A cancelled work order cannot be retried with a different reason");
        }
        if (header.state() != WorkOrderState.DRAFT) {
            throw new IllegalArgumentException("Only a draft work order can be cancelled");
        }
        int changed = jdbc.update("UPDATE manufacturing_work_order SET state = ? WHERE entity_id = ? AND id = ?"
                        + " AND state = ?",
                WorkOrderState.CANCELLED.name(), entityId, workOrderId, WorkOrderState.DRAFT.name());
        if (changed != 1) {
            throw new IllegalStateException("Work-order state changed while cancelling the draft");
        }
        Instant occurredAt = clock.instant();
        int eventNumber = history.size() + 1;
        insertEvent(entityId, workOrderId, eventNumber, WorkOrderState.DRAFT, WorkOrderState.CANCELLED,
                normalizedReason, actor.id(), occurredAt);
        platform.recordAuditEvent(actor, "Manufacturing work-order draft cancelled: " + header.reference());
        return loadWorkOrder(entityId, workOrderId);
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        platform.legalEntity(actor, entityId);
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may change work-order drafts");
        }
    }

    private CatalogSku requireActiveSku(Actor actor, long entityId, long skuId) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Work-order drafts require an active Catalog finished SKU");
        }
        return sku;
    }

    private Header findByRequestKey(long entityId, String requestKey) {
        List<Header> headers = jdbc.query("SELECT " + HEADER_COLUMNS + " FROM manufacturing_work_order"
                        + " WHERE entity_id = ? AND request_key = ? FOR UPDATE",
                HEADER_MAPPER, entityId, requestKey);
        return headers.isEmpty() ? null : headers.getFirst();
    }

    private void ensureReferenceAvailable(long entityId, String reference) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_order"
                        + " WHERE entity_id = ? AND reference = ?",
                Integer.class, entityId, reference);
        if (count != null && count > 0) {
            throw new IllegalArgumentException("Work-order reference already exists in this legal entity");
        }
    }

    private boolean matches(Header existing, WorkOrderDraftRequest request) {
        return existing.reference().equals(request.reference()) && existing.skuId() == request.skuId()
                && existing.quantity().compareTo(request.quantity()) == 0
                && existing.requiredOn().equals(request.requiredOn());
    }

    private long insertHeader(long entityId, WorkOrderDraftRequest request, CatalogSku sku, Instant createdAt) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_work_order"
                    + " (entity_id, request_key, reference, sku_id, sku_code, sku_name, quantity, unit_code,"
                    + " required_on, state, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, request.requestKey());
            statement.setString(3, request.reference());
            statement.setLong(4, sku.id());
            statement.setString(5, sku.sku());
            statement.setString(6, sku.name());
            statement.setString(7, request.quantity().toPlainString());
            statement.setString(8, sku.unitCode());
            statement.setDate(9, Date.valueOf(request.requiredOn()));
            statement.setString(10, WorkOrderState.DRAFT.name());
            statement.setString(11, createdAt.toString());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a work-order identifier");
        }
        return generatedId.longValue();
    }

    private void insertMaterials(long entityId, long workOrderId, List<ExplodedComponent> components) {
        int lineNumber = 0;
        for (ExplodedComponent component : components) {
            lineNumber++;
            jdbc.update("INSERT INTO manufacturing_work_order_material"
                            + " (entity_id, work_order_id, line_number, sku_id, unit_code, required_quantity, level)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, workOrderId, lineNumber, component.skuId(), component.unitCode(),
                    component.requiredQuantity().toPlainString(), component.level());
            insertMaterialPath(entityId, workOrderId, lineNumber, component);
        }
    }

    private void insertMaterialPath(long entityId, long workOrderId, int materialLineNumber,
                                    ExplodedComponent component) {
        int level = component.level();
        if (component.skuPath().size() != level + 1 || component.revisionPath().size() != level
                || component.linePath().size() != level || component.skuPath().getLast() != component.skuId()) {
            throw new IllegalArgumentException("Exploded component has inconsistent persisted lineage paths");
        }
        for (int depth = 0; depth <= level; depth++) {
            Long revisionId = depth < level ? component.revisionPath().get(depth) : null;
            Integer componentLine = depth < level ? component.linePath().get(depth) : null;
            jdbc.update("INSERT INTO manufacturing_work_order_material_path"
                            + " (entity_id, work_order_id, material_line_number, path_depth, sku_id,"
                            + " bom_revision_id, component_line_number) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, workOrderId, materialLineNumber, depth, component.skuPath().get(depth),
                    revisionId, componentLine);
        }
    }

    private void insertEvent(long entityId, long workOrderId, int eventNumber, WorkOrderState fromState,
                             WorkOrderState toState, String reason, String actorId, Instant occurredAt) {
        jdbc.update("INSERT INTO manufacturing_work_order_event"
                        + " (entity_id, work_order_id, event_number, from_state, to_state, reason, actor_id, occurred_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, workOrderId, eventNumber, fromState == null ? null : fromState.name(), toState.name(), reason,
                actorId, occurredAt.toString());
    }

    private Header findHeader(long entityId, long workOrderId, boolean forUpdate) {
        String sql = "SELECT " + HEADER_COLUMNS + " FROM manufacturing_work_order WHERE entity_id = ? AND id = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        try {
            return jdbc.queryForObject(sql, HEADER_MAPPER, entityId, workOrderId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Work order does not exist for this legal entity", exception);
        }
    }

    private WorkOrder loadWorkOrder(long entityId, long workOrderId) {
        Header header = findHeader(entityId, workOrderId, false);
        List<MaterialHeader> materials = jdbc.query("SELECT line_number, sku_id, unit_code, required_quantity, level"
                        + " FROM manufacturing_work_order_material WHERE entity_id = ? AND work_order_id = ?"
                        + " ORDER BY line_number",
                (rs, row) -> new MaterialHeader(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("unit_code"), new BigDecimal(rs.getString("required_quantity")),
                        rs.getInt("level")), entityId, workOrderId);
        Map<Integer, List<PathEntry>> paths = new HashMap<>();
        jdbc.query("SELECT material_line_number, path_depth, sku_id, bom_revision_id, component_line_number"
                        + " FROM manufacturing_work_order_material_path WHERE entity_id = ? AND work_order_id = ?"
                        + " ORDER BY material_line_number, path_depth",
                rs -> {
                    long revision = rs.getLong("bom_revision_id");
                    Long revisionId = rs.wasNull() ? null : revision;
                    int component = rs.getInt("component_line_number");
                    Integer componentLine = rs.wasNull() ? null : component;
                    paths.computeIfAbsent(rs.getInt("material_line_number"), ignored -> new ArrayList<>())
                            .add(new PathEntry(rs.getInt("path_depth"), rs.getLong("sku_id"), revisionId,
                                    componentLine));
                }, entityId, workOrderId);
        List<WorkOrderMaterial> materialSnapshots = materials.stream()
                .map(material -> toMaterial(material, paths.get(material.lineNumber()))).toList();
        List<WorkOrderOperation> operations = jdbc.query("SELECT id, entity_id, work_order_id, operation_sequence,"
                        + " work_center_id, operation_name, routing_revision_id"
                        + " FROM manufacturing_work_order_operation WHERE entity_id = ? AND work_order_id = ?"
                        + " ORDER BY operation_sequence",
                (rs, row) -> new WorkOrderOperation(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getLong("work_order_id"), rs.getInt("operation_sequence"),
                        rs.getLong("work_center_id"), rs.getString("operation_name"),
                        rs.getLong("routing_revision_id")), entityId, workOrderId);
        List<WorkOrderHistoryEntry> history = loadHistory(entityId, workOrderId);
        return new WorkOrder(header.id(), header.entityId(), header.reference(), header.skuId(), header.skuCode(),
                header.skuName(), header.quantity(), header.unitCode(), header.requiredOn(), header.state(),
                header.createdAt(), materialSnapshots, operations, history);
    }

    private WorkOrderMaterial toMaterial(MaterialHeader material, List<PathEntry> path) {
        if (path == null || path.size() != material.level() + 1) {
            throw new IllegalStateException("Persisted work-order material lineage is incomplete");
        }
        List<Long> skuPath = path.stream().map(PathEntry::skuId).toList();
        List<Long> revisionPath = path.stream().map(PathEntry::revisionId).filter(Objects::nonNull).toList();
        List<Integer> linePath = path.stream().map(PathEntry::componentLine).filter(Objects::nonNull).toList();
        ExplodedComponent component = new ExplodedComponent(material.skuId(), material.unitCode(),
                material.requiredQuantity(), material.level(), skuPath, revisionPath, linePath);
        return new WorkOrderMaterial(material.lineNumber(), component);
    }

    private List<WorkOrderHistoryEntry> loadHistory(long entityId, long workOrderId) {
        return jdbc.query("SELECT event_number, from_state, to_state, reason, actor_id, occurred_at"
                        + " FROM manufacturing_work_order_event WHERE entity_id = ? AND work_order_id = ?"
                        + " ORDER BY event_number",
                (rs, row) -> {
                    String fromState = rs.getString("from_state");
                    return new WorkOrderHistoryEntry(rs.getInt("event_number"),
                            fromState == null ? null : WorkOrderState.valueOf(fromState),
                            WorkOrderState.valueOf(rs.getString("to_state")), rs.getString("reason"),
                            rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at")));
                }, entityId, workOrderId);
    }

    private void validatePersistableExplosion(BomExplosion explosion) {
        for (ExplodedComponent component : explosion.components()) {
            BigDecimal quantity = component.requiredQuantity();
            if (quantity.precision() > 120 || Math.abs((long) quantity.scale()) > 120
                    || quantity.toPlainString().length() > 240) {
                throw new IllegalArgumentException("Exploded material quantity exceeds work-order storage bounds");
            }
        }
    }

    private WorkOrderState parseState(String state) {
        if (state == null || state.isBlank()) {
            return null;
        }
        WorkOrderState parsed;
        try {
            parsed = WorkOrderState.valueOf(state.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unknown work-order state", exception);
        }
        if (parsed != WorkOrderState.DRAFT && parsed != WorkOrderState.RELEASED
                && parsed != WorkOrderState.IN_PROGRESS && parsed != WorkOrderState.CANCELLED) {
            throw new IllegalArgumentException("Work-order state is not persisted by this production slice");
        }
        return parsed;
    }

    private String normalizeReason(String reason) {
        Objects.requireNonNull(reason, "reason");
        String normalized = reason.trim();
        if (normalized.isEmpty() || normalized.length() > 240
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Cancellation reason must contain 1–240 printable characters");
        }
        return normalized;
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record Header(long id, long entityId, String reference, long skuId, String skuCode, String skuName,
                          BigDecimal quantity, String unitCode, LocalDate requiredOn, WorkOrderState state,
                          Instant createdAt) {}

    private record MaterialHeader(int lineNumber, long skuId, String unitCode, BigDecimal requiredQuantity,
                                  int level) {}

    private record PathEntry(int pathDepth, long skuId, Long revisionId, Integer componentLine) {}
}