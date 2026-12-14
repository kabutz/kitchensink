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
import org.kitchensink.erp.manufacturing.api.CapacityPlan;
import org.kitchensink.erp.manufacturing.api.CapacityPlanRequest;
import org.kitchensink.erp.manufacturing.api.CapacityScheduler;
import org.kitchensink.erp.manufacturing.api.CapacityWorkOrder;
import org.kitchensink.erp.manufacturing.api.RoutingOperation;
import org.kitchensink.erp.manufacturing.api.RoutingRevision;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionPage;
import org.kitchensink.erp.manufacturing.api.RoutingRevisionRequest;
import org.kitchensink.erp.manufacturing.api.RoutingScheduleRequest;
import org.kitchensink.erp.manufacturing.api.RoutingService;
import org.kitchensink.erp.manufacturing.api.RoutingSnapshot;
import org.kitchensink.erp.manufacturing.api.RoutingWorkOrderRequest;
import org.kitchensink.erp.manufacturing.api.WorkCenter;
import org.kitchensink.erp.manufacturing.api.WorkCenterPage;
import org.kitchensink.erp.manufacturing.api.WorkCenterRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for entity-scoped work centers and effective-dated routing revisions. */
public class JdbcRoutingService implements RoutingService {
    private static final String REVISION_COLUMNS = "id, sku_id, revision_code, output_unit_code, "
            + "effective_from, effective_through";
    private static final RowMapper<RevisionHeader> REVISION_MAPPER = (rs, row) -> new RevisionHeader(
            rs.getLong("id"), rs.getLong("sku_id"), rs.getString("revision_code"),
            rs.getString("output_unit_code"), rs.getDate("effective_from").toLocalDate(),
            rs.getDate("effective_through") == null ? null : rs.getDate("effective_through").toLocalDate());

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final CapacityScheduler scheduler;

    /** Creates the adapter using public Platform/Catalog contracts and transaction-aware JDBC. */
    public JdbcRoutingService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.scheduler = new CapacityScheduler();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public WorkCenter createWorkCenter(Actor actor, long entityId, WorkCenterRequest request) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Objects.requireNonNull(request, "request");
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_work_center"
                        + " WHERE entity_id = ? AND code = ?", Integer.class, entityId, request.code());
        if (count != null && count > 0) {
            throw new IllegalArgumentException("Work-center code already exists in this legal entity");
        }
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_work_center"
                    + " (entity_id, code, name) VALUES (?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, request.code());
            statement.setString(3, request.name());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a work-center identifier");
        }
        WorkCenter workCenter = new WorkCenter(generatedId.longValue(), request.code(), request.name());
        platform.recordAuditEvent(actor, "Manufacturing work center created: " + workCenter.id()
                + " (" + workCenter.code() + ")");
        return workCenter;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public WorkCenter workCenter(Actor actor, long entityId, long workCenterId) {
        requireEntityAccess(actor, entityId);
        if (workCenterId < 1) {
            throw new IllegalArgumentException("Work-center identifier must be positive");
        }
        return loadWorkCenter(entityId, workCenterId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public WorkCenterPage searchWorkCenters(Actor actor, long entityId, String text, int page, int size) {
        requireEntityAccess(actor, entityId);
        validatePage(page, size);
        String filter = normalizeSearch(text, "Work-center search text");
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (!filter.isEmpty()) {
            where.append(" AND (UPPER(code) LIKE ? ESCAPE '!' OR UPPER(name) LIKE ? ESCAPE '!')");
            String pattern = "%" + escapeLike(filter.toUpperCase(Locale.ROOT)) + "%";
            parameters.add(pattern);
            parameters.add(pattern);
        }
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_work_center" + where
                        + " ORDER BY code, id LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), withPage(parameters, size, page).toArray());
        boolean hasNext = ids.size() > size;
        List<WorkCenter> entries = ids.stream().limit(size).map(id -> loadWorkCenter(entityId, id)).toList();
        return new WorkCenterPage(entries, page, size, hasNext);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public RoutingRevision createRoutingRevision(Actor actor, long entityId, RoutingRevisionRequest request) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Objects.requireNonNull(request, "request");

        RoutingRevision existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!matches(existing, request)) {
                throw new IllegalArgumentException("Routing request key was already used with different content");
            }
            return existing;
        }

        CatalogSku sku = requireActiveSku(actor, entityId, request.skuId());
        catalog.unit(actor, entityId, sku.unitCode());
        for (var operation : request.operations()) {
            loadWorkCenter(entityId, operation.workCenterId());
        }
        ensureRevisionCodeAvailable(entityId, request.skuId(), request.revisionCode());
        ensureNoEffectiveDateOverlap(entityId, request);
        long revisionId = insertRevisionHeader(entityId, request, sku.unitCode());
        insertOperations(entityId, revisionId, request.operations());
        platform.recordAuditEvent(actor, "Manufacturing routing revision created: " + revisionId
                + " (" + request.revisionCode() + ")");
        return new RoutingRevision(revisionId, request.skuId(), sku.unitCode(), request.revisionCode(),
                request.effectiveFrom(), request.effectiveThrough(), request.operations());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public RoutingRevision routingRevision(Actor actor, long entityId, long routingRevisionId) {
        requireEntityAccess(actor, entityId);
        if (routingRevisionId < 1) {
            throw new IllegalArgumentException("Routing revision identifier must be positive");
        }
        return loadRevision(entityId, routingRevisionId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public RoutingRevisionPage searchRoutingRevisions(Actor actor, long entityId, Long skuId, String text,
                                                      int page, int size) {
        requireEntityAccess(actor, entityId);
        validatePage(page, size);
        if (skuId != null && skuId < 1) {
            throw new IllegalArgumentException("Catalog SKU filter must be positive");
        }
        String filter = normalizeSearch(text, "Routing revision search text");
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (skuId != null) {
            where.append(" AND sku_id = ?");
            parameters.add(skuId);
        }
        if (!filter.isEmpty()) {
            where.append(" AND UPPER(revision_code) LIKE ? ESCAPE '!'");
            parameters.add("%" + escapeLike(filter.toUpperCase(Locale.ROOT)) + "%");
        }
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_routing_revision" + where
                        + " ORDER BY sku_id, effective_from DESC, revision_code, id LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), withPage(parameters, size, page).toArray());
        boolean hasNext = ids.size() > size;
        List<RoutingRevision> entries = ids.stream().limit(size)
                .map(id -> loadRevision(entityId, id)).toList();
        return new RoutingRevisionPage(entries, page, size, hasNext);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public RoutingSnapshot effectiveRouting(Actor actor, long entityId, long skuId, LocalDate effectiveOn) {
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(effectiveOn, "effectiveOn");
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        catalog.unit(actor, entityId, sku.unitCode());
        RoutingRevision revision = loadEffectiveRevision(entityId, skuId, effectiveOn);
        if (!revision.outputUnitCode().equals(sku.unitCode())) {
            throw new IllegalArgumentException("Routing revision output unit no longer matches the Catalog base unit");
        }
        return revision.snapshot();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public CapacityPlan previewSchedule(Actor actor, long entityId, RoutingScheduleRequest request) {
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(request, "request");
        List<CapacityWorkOrder> workOrders = new ArrayList<>();
        for (RoutingWorkOrderRequest planned : request.workOrders()) {
            CatalogSku sku = requireActiveSku(actor, entityId, planned.skuId());
            catalog.unit(actor, entityId, sku.unitCode());
            RoutingRevision revision = loadEffectiveRevision(entityId, planned.skuId(),
                    planned.routingEffectiveOn());
            if (!revision.outputUnitCode().equals(sku.unitCode())) {
                throw new IllegalArgumentException("Routing revision output unit does not match the Catalog base unit");
            }
            for (var operation : revision.operations()) {
                loadWorkCenter(entityId, operation.workCenterId());
            }
            RoutingSnapshot routing = revision.snapshot();
            CapacityWorkOrder workOrder = planned.releaseOn()
                    .map(releaseOn -> new CapacityWorkOrder(planned.workOrderReference(), planned.skuId(),
                            sku.unitCode(), planned.quantity(), planned.dueDate(), releaseOn, routing))
                    .orElseGet(() -> new CapacityWorkOrder(planned.workOrderReference(), planned.skuId(),
                            sku.unitCode(), planned.quantity(), planned.dueDate(), routing));
            workOrders.add(workOrder);
        }
        for (var capacity : request.capacities()) {
            loadWorkCenter(entityId, capacity.workCenterId());
        }
        return scheduler.schedule(new CapacityPlanRequest(request.asOf(), workOrders, request.capacities()));
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        platform.legalEntity(actor, entityId);
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may change routing or work-center data");
        }
    }

    private CatalogSku requireActiveSku(Actor actor, long entityId, long skuId) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Routing revisions require active Catalog SKUs");
        }
        return sku;
    }

    private WorkCenter loadWorkCenter(long entityId, long workCenterId) {
        try {
            return jdbc.queryForObject("SELECT id, code, name FROM manufacturing_work_center"
                            + " WHERE entity_id = ? AND id = ?",
                    (rs, row) -> new WorkCenter(rs.getLong("id"), rs.getString("code"), rs.getString("name")),
                    entityId, workCenterId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Work center does not exist for this legal entity", exception);
        }
    }

    private RoutingRevision loadRevision(long entityId, long revisionId) {
        RevisionHeader header;
        try {
            header = jdbc.queryForObject("SELECT " + REVISION_COLUMNS + " FROM manufacturing_routing_revision"
                            + " WHERE entity_id = ? AND id = ?",
                    REVISION_MAPPER, entityId, revisionId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Routing revision does not exist for this legal entity", exception);
        }
        List<RoutingOperation> operations = jdbc.query(
                "SELECT sequence, work_center_id, setup_minutes, run_minutes_per_unit"
                        + " FROM manufacturing_routing_operation WHERE entity_id = ? AND revision_id = ?"
                        + " ORDER BY sequence",
                (rs, row) -> new RoutingOperation(rs.getInt("sequence"),
                        rs.getLong("work_center_id"), new BigDecimal(rs.getString("setup_minutes")),
                        new BigDecimal(rs.getString("run_minutes_per_unit"))), entityId, revisionId);
        return new RoutingRevision(header.id(), header.skuId(), header.outputUnitCode(), header.revisionCode(),
                header.effectiveFrom(), header.effectiveThrough(), operations);
    }

    private RoutingRevision findByRequestKey(long entityId, String requestKey) {
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_routing_revision"
                        + " WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> rs.getLong("id"), entityId, requestKey);
        return ids.isEmpty() ? null : loadRevision(entityId, ids.getFirst());
    }

    private RoutingRevision loadEffectiveRevision(long entityId, long skuId, LocalDate effectiveOn) {
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_routing_revision"
                        + " WHERE entity_id = ? AND sku_id = ? AND effective_from <= ?"
                        + " AND (effective_through IS NULL OR effective_through >= ?) ORDER BY id",
                (rs, row) -> rs.getLong("id"), entityId, skuId, Date.valueOf(effectiveOn), Date.valueOf(effectiveOn));
        if (ids.size() != 1) {
            throw new IllegalArgumentException("SKU must have exactly one effective routing revision on the requested date");
        }
        return loadRevision(entityId, ids.getFirst());
    }

    private boolean matches(RoutingRevision existing, RoutingRevisionRequest request) {
        return existing.skuId() == request.skuId()
                && existing.revisionCode().equals(request.revisionCode())
                && existing.effectiveFrom().equals(request.effectiveFrom())
                && Objects.equals(existing.effectiveThrough(), request.effectiveThrough())
                && existing.operations().equals(request.operations());
    }

    private void ensureRevisionCodeAvailable(long entityId, long skuId, String revisionCode) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_routing_revision"
                        + " WHERE entity_id = ? AND sku_id = ? AND revision_code = ?",
                Integer.class, entityId, skuId, revisionCode);
        if (count != null && count > 0) {
            throw new IllegalArgumentException("Routing revision code already exists for this Catalog SKU");
        }
    }

    private void ensureNoEffectiveDateOverlap(long entityId, RoutingRevisionRequest request) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM manufacturing_routing_revision"
                + " WHERE entity_id = ? AND sku_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId, request.skuId()));
        if (request.effectiveThrough() != null) {
            sql.append(" AND effective_from <= ?");
            parameters.add(Date.valueOf(request.effectiveThrough()));
        }
        sql.append(" AND (effective_through IS NULL OR effective_through >= ?)");
        parameters.add(Date.valueOf(request.effectiveFrom()));
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, parameters.toArray());
        if (count != null && count > 0) {
            throw new IllegalArgumentException("Routing revision effective dates overlap an existing revision");
        }
    }

    private long insertRevisionHeader(long entityId, RoutingRevisionRequest request, String outputUnitCode) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_routing_revision"
                    + " (entity_id, sku_id, request_key, revision_code, output_unit_code, effective_from, effective_through)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, request.skuId());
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
            throw new IllegalStateException("Database did not return a routing revision identifier");
        }
        return generatedId.longValue();
    }

    private void insertOperations(long entityId, long revisionId,
                                  List<RoutingOperation> operations) {
        for (var operation : operations) {
            jdbc.update("INSERT INTO manufacturing_routing_operation"
                            + " (entity_id, revision_id, sequence, work_center_id, setup_minutes, run_minutes_per_unit)"
                            + " VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, revisionId, operation.sequence(), operation.workCenterId(),
                    operation.setupMinutes().toPlainString(), operation.runMinutesPerUnit().toPlainString());
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Search is outside its supported page bounds");
        }
    }

    private String normalizeSearch(String text, String field) {
        String filter = text == null ? "" : text.trim();
        if (filter.length() > 100) {
            throw new IllegalArgumentException(field + " must not exceed 100 characters");
        }
        return filter;
    }

    private List<Object> withPage(List<Object> parameters, int size, int page) {
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size + 1);
        pageParameters.add((long) page * size);
        return pageParameters;
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record RevisionHeader(long id, long skuId, String revisionCode, String outputUnitCode,
                                  LocalDate effectiveFrom, LocalDate effectiveThrough) {}
}