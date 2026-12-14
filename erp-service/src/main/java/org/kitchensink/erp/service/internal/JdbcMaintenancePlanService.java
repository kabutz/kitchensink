// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Types;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.MaintenancePlan;
import org.kitchensink.erp.service.api.MaintenancePlanCommandRequest;
import org.kitchensink.erp.service.api.MaintenancePlanCompletionRequest;
import org.kitchensink.erp.service.api.MaintenancePlanCreateRequest;
import org.kitchensink.erp.service.api.MaintenancePlanEventType;
import org.kitchensink.erp.service.api.MaintenancePlanHistoryEntry;
import org.kitchensink.erp.service.api.MaintenancePlanPage;
import org.kitchensink.erp.service.api.MaintenancePlanService;
import org.kitchensink.erp.service.api.MaintenancePlanSnapshot;
import org.kitchensink.erp.service.api.MaintenancePlanState;
import org.kitchensink.erp.service.api.MaintenanceSchedulePlanner;
import org.kitchensink.erp.service.api.MaintenanceSchedulePreview;
import org.kitchensink.erp.service.api.MaintenanceScheduleRequest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence for entity-owned maintenance plans, append-only history and schedule previews. */
public final class JdbcMaintenancePlanService implements MaintenancePlanService {
    private static final RowMapper<PlanHeader> PLAN_HEADER_MAPPER = (rs, row) -> new PlanHeader(
            rs.getLong("entity_id"), rs.getLong("id"), rs.getString("request_key"),
            rs.getString("plan_reference"), rs.getLong("asset_id"), rs.getString("asset_serial_code"),
            rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("sku_name"),
            rs.getInt("interval_days"), rs.getDate("first_due_on").toLocalDate(),
            localDate(rs.getDate("last_completed_on")), rs.getDate("next_due_on").toLocalDate(),
            MaintenancePlanState.valueOf(rs.getString("state")), rs.getString("evidence_reference"),
            rs.getString("created_by"), Instant.parse(rs.getString("created_at")));

    private static final RowMapper<MaintenancePlanHistoryEntry> EVENT_MAPPER = (rs, row) ->
            new MaintenancePlanHistoryEntry(rs.getInt("event_number"), rs.getString("request_key"),
                    MaintenancePlanEventType.valueOf(rs.getString("event_type")),
                    Optional.ofNullable(rs.getString("from_state")).map(MaintenancePlanState::valueOf),
                    MaintenancePlanState.valueOf(rs.getString("to_state")),
                    Optional.ofNullable(localDate(rs.getDate("completed_on"))), rs.getString("detail"),
                    rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at")));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final InstalledAssetService installedAssets;
    private final ServiceEntityWriteLock entityWriteLock;
    private final Clock clock;
    private final MaintenanceSchedulePlanner planner = new MaintenanceSchedulePlanner();

    /** Creates maintenance-plan use cases over Service-owned JDBC persistence.
     * @param jdbc transaction-aware JDBC template
     * @param platform entity access and shared audit trail
     * @param installedAssets public read contract for registered Service assets
     * @param entityWriteLock shared same-entity Service transaction lock
     * @param clock deterministic UTC timestamp source
     */
    public JdbcMaintenancePlanService(JdbcTemplate jdbc, PlatformService platform,
                                      InstalledAssetService installedAssets,
                                      ServiceEntityWriteLock entityWriteLock,
                                      @Qualifier("serviceClock") Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.installedAssets = Objects.requireNonNull(installedAssets, "installedAssets");
        this.entityWriteLock = Objects.requireNonNull(entityWriteLock, "entityWriteLock");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MaintenancePlan createPlan(Actor actor, long entityId, MaintenancePlanCreateRequest request) {
        Objects.requireNonNull(request, "request");
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        entityWriteLock.lock(entityId);

        PlanHeader retry = findByRequestKey(entityId, request.requestKey());
        if (retry != null) {
            if (!matchesCreateRequest(retry, request)) {
                throw new IllegalArgumentException("Maintenance plan request key was reused with changed content");
            }
            return loadPlan(retry);
        }

        InstalledAsset asset = installedAssets.installedAsset(actor, entityId, request.installedAssetId());
        if (asset.snapshot().entityId() != entityId || asset.id() != request.installedAssetId()) {
            throw new IllegalArgumentException("Maintenance plan asset does not belong to this legal entity");
        }
        Instant now = clock.instant();
        long planId = insertPlan(actor, entityId, request, asset, now);
        appendEvent(entityId, planId, 1, request.requestKey(), MaintenancePlanEventType.CREATED,
                null, MaintenancePlanState.ACTIVE, null, request.evidenceReference(), actor.id(), now);
        platform.recordAuditEvent(actor, "Created preventive maintenance plan " + request.planReference()
                + " for installed asset " + request.installedAssetId());
        return loadPlan(requirePlanHeader(entityId, planId));
    }

    @Override
    @Transactional(readOnly = true)
    public MaintenancePlan plan(Actor actor, long entityId, long planId) {
        requireEntityAccess(actor, entityId);
        if (planId < 1) {
            throw new IllegalArgumentException("Maintenance plan identifier must be positive");
        }
        return loadPlan(requirePlanHeader(entityId, planId));
    }

    @Override
    @Transactional(readOnly = true)
    public MaintenancePlanPage searchPlans(Actor actor, long entityId, String text, MaintenancePlanState state,
                                           int page, int size) {
        requireEntityAccess(actor, entityId);
        String searchText = text == null ? "" : text.trim();
        if (searchText.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Maintenance plan search is outside its supported bounds");
        }
        StringBuilder sql = new StringBuilder("SELECT * FROM service_maintenance_plan WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>();
        parameters.add(entityId);
        if (state != null) {
            sql.append(" AND state = ?");
            parameters.add(state.name());
        }
        if (!searchText.isEmpty()) {
            String pattern = "%" + escapeLike(searchText.toUpperCase(Locale.ROOT)) + "%";
            sql.append(" AND (UPPER(plan_reference) LIKE ? ESCAPE '!'"
                    + " OR UPPER(asset_serial_code) LIKE ? ESCAPE '!'"
                    + " OR UPPER(sku_code) LIKE ? ESCAPE '!' OR UPPER(sku_name) LIKE ? ESCAPE '!')");
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
            parameters.add(pattern);
        }
        sql.append(" ORDER BY next_due_on, id LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add(page * size);
        List<PlanHeader> headers = jdbc.query(sql.toString(), PLAN_HEADER_MAPPER, parameters.toArray());
        boolean hasNext = headers.size() > size;
        List<MaintenancePlan> entries = headers.stream().limit(size).map(this::loadPlan).toList();
        return new MaintenancePlanPage(entries, page, size, hasNext);
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MaintenancePlan recordCompletion(Actor actor, long entityId, long planId,
                                            MaintenancePlanCompletionRequest request) {
        Objects.requireNonNull(request, "request");
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePlanId(planId);
        entityWriteLock.lock(entityId);
        MaintenancePlan current = loadPlan(requirePlanHeader(entityId, planId));
        MaintenancePlanHistoryEntry retry = eventForRequest(current, request.requestKey());
        if (retry != null) {
            if (retry.eventType() != MaintenancePlanEventType.COMPLETED
                    || !retry.completedOn().orElseThrow().equals(request.completedOn())
                    || !retry.detail().equals(request.evidenceReference())) {
                throw new IllegalArgumentException("Maintenance plan command key was reused with changed content");
            }
            return current;
        }
        if (current.state() != MaintenancePlanState.ACTIVE) {
            throw new IllegalArgumentException("Only active maintenance plans can record completion");
        }
        LocalDate completedOn = request.completedOn();
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        LocalDate createdOn = current.createdAt().atZone(ZoneOffset.UTC).toLocalDate();
        if (completedOn.isAfter(today) || completedOn.isBefore(createdOn)
                || current.lastCompletedOn().filter(previous -> !completedOn.isAfter(previous)).isPresent()) {
            throw new IllegalArgumentException("Maintenance completion date is outside the plan's valid history");
        }
        LocalDate nextDueOn;
        try {
            nextDueOn = completedOn.plusDays(current.intervalDays());
        } catch (DateTimeException exception) {
            throw new IllegalArgumentException("Maintenance completion date cannot advance the schedule", exception);
        }
        Instant now = clock.instant();
        int updated = jdbc.update("UPDATE service_maintenance_plan SET last_completed_on = ?, next_due_on = ?"
                        + " WHERE entity_id = ? AND id = ? AND state = 'ACTIVE'",
                Date.valueOf(completedOn), Date.valueOf(nextDueOn), entityId, planId);
        if (updated != 1) {
            throw new IllegalStateException("Maintenance plan changed before completion was recorded");
        }
        appendEvent(entityId, planId, current.history().size() + 1, request.requestKey(),
                MaintenancePlanEventType.COMPLETED, MaintenancePlanState.ACTIVE, MaintenancePlanState.ACTIVE,
                completedOn, request.evidenceReference(), actor.id(), now);
        platform.recordAuditEvent(actor, "Recorded preventive maintenance completion for plan "
                + current.planReference() + " on " + completedOn);
        return loadPlan(requirePlanHeader(entityId, planId));
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MaintenancePlan cancelPlan(Actor actor, long entityId, long planId,
                                      MaintenancePlanCommandRequest request) {
        Objects.requireNonNull(request, "request");
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePlanId(planId);
        entityWriteLock.lock(entityId);
        MaintenancePlan current = loadPlan(requirePlanHeader(entityId, planId));
        MaintenancePlanHistoryEntry retry = eventForRequest(current, request.requestKey());
        if (retry != null) {
            if (retry.eventType() != MaintenancePlanEventType.CANCELLED || !retry.detail().equals(request.reason())) {
                throw new IllegalArgumentException("Maintenance plan command key was reused with changed content");
            }
            return current;
        }
        if (current.state() != MaintenancePlanState.ACTIVE) {
            throw new IllegalArgumentException("Only active maintenance plans can be cancelled");
        }
        Instant now = clock.instant();
        int updated = jdbc.update("UPDATE service_maintenance_plan SET state = 'CANCELLED'"
                        + " WHERE entity_id = ? AND id = ? AND state = 'ACTIVE'", entityId, planId);
        if (updated != 1) {
            throw new IllegalStateException("Maintenance plan changed before cancellation was recorded");
        }
        appendEvent(entityId, planId, current.history().size() + 1, request.requestKey(),
                MaintenancePlanEventType.CANCELLED, MaintenancePlanState.ACTIVE, MaintenancePlanState.CANCELLED,
                null, request.reason(), actor.id(), now);
        platform.recordAuditEvent(actor, "Cancelled preventive maintenance plan " + current.planReference());
        return loadPlan(requirePlanHeader(entityId, planId));
    }

    @Override
    @Transactional(readOnly = true)
    public MaintenanceSchedulePreview previewSchedule(Actor actor, long entityId,
                                                       LocalDate asOf, LocalDate throughDate) {
        requireEntityAccess(actor, entityId);
        List<PlanHeader> headers = jdbc.query("SELECT * FROM service_maintenance_plan"
                        + " WHERE entity_id = ? AND state = 'ACTIVE' ORDER BY plan_reference LIMIT ?",
                PLAN_HEADER_MAPPER, entityId, MaintenanceScheduleRequest.MAX_PLANS + 1);
        if (headers.size() > MaintenanceScheduleRequest.MAX_PLANS) {
            throw new IllegalArgumentException("Maintenance schedule contains too many active plans");
        }
        List<MaintenancePlanSnapshot> snapshots = headers.stream()
                .map(header -> new MaintenancePlanSnapshot(entityId, header.planReference(), header.assetId(),
                        header.nextDueOn(), header.intervalDays()))
                .toList();
        return planner.preview(new MaintenanceScheduleRequest(entityId, asOf, throughDate, snapshots));
    }

    private long insertPlan(Actor actor, long entityId, MaintenancePlanCreateRequest request,
                            InstalledAsset asset, Instant createdAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        try {
            jdbc.update(connection -> {
                PreparedStatement statement = connection.prepareStatement("INSERT INTO service_maintenance_plan"
                        + " (entity_id, request_key, plan_reference, asset_id, asset_serial_code, sku_id, sku_code,"
                        + " sku_name, interval_days, first_due_on, next_due_on, state, evidence_reference,"
                        + " created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS);
                statement.setLong(1, entityId);
                statement.setString(2, request.requestKey());
                statement.setString(3, request.planReference());
                statement.setLong(4, asset.id());
                statement.setString(5, asset.snapshot().serialCode());
                statement.setLong(6, asset.snapshot().skuId());
                statement.setString(7, asset.skuCode());
                statement.setString(8, asset.skuName());
                statement.setInt(9, request.intervalDays());
                statement.setDate(10, Date.valueOf(request.firstDueOn()));
                statement.setDate(11, Date.valueOf(request.firstDueOn()));
                statement.setString(12, request.evidenceReference());
                statement.setString(13, actor.id());
                statement.setString(14, createdAt.toString());
                return statement;
            }, keyHolder);
        } catch (DuplicateKeyException exception) {
            throw new IllegalArgumentException("Maintenance plan reference or request key already exists", exception);
        }
        Object generatedId = keyHolder.getKeys().entrySet().stream()
                .filter(entry -> "id".equalsIgnoreCase(entry.getKey()))
                .map(java.util.Map.Entry::getValue).findFirst().orElse(null);
        if (!(generatedId instanceof Number key) || key.longValue() < 1) {
            throw new IllegalStateException("Maintenance plan identifier was not generated");
        }
        return key.longValue();
    }

    private void appendEvent(long entityId, long planId, int eventNumber, String requestKey,
                             MaintenancePlanEventType eventType, MaintenancePlanState fromState,
                             MaintenancePlanState toState, LocalDate completedOn, String detail,
                             String actorId, Instant occurredAt) {
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO service_maintenance_plan_event"
                    + " (entity_id, plan_id, event_number, request_key, event_type, from_state, to_state,"
                    + " completed_on, detail, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            statement.setLong(1, entityId);
            statement.setLong(2, planId);
            statement.setInt(3, eventNumber);
            statement.setString(4, requestKey);
            statement.setString(5, eventType.name());
            if (fromState == null) {
                statement.setNull(6, Types.VARCHAR);
            } else {
                statement.setString(6, fromState.name());
            }
            statement.setString(7, toState.name());
            if (completedOn == null) {
                statement.setNull(8, Types.DATE);
            } else {
                statement.setDate(8, Date.valueOf(completedOn));
            }
            statement.setString(9, detail);
            statement.setString(10, actorId);
            statement.setString(11, occurredAt.toString());
            return statement;
        });
    }

    private PlanHeader findByRequestKey(long entityId, String requestKey) {
        List<PlanHeader> headers = jdbc.query("SELECT * FROM service_maintenance_plan"
                        + " WHERE entity_id = ? AND request_key = ?", PLAN_HEADER_MAPPER, entityId, requestKey);
        return headers.isEmpty() ? null : headers.getFirst();
    }

    private PlanHeader requirePlanHeader(long entityId, long planId) {
        try {
            return jdbc.queryForObject("SELECT * FROM service_maintenance_plan WHERE entity_id = ? AND id = ?",
                    PLAN_HEADER_MAPPER, entityId, planId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Maintenance plan does not exist for this legal entity", exception);
        }
    }

    private MaintenancePlan loadPlan(PlanHeader header) {
        List<MaintenancePlanHistoryEntry> history = jdbc.query("SELECT * FROM service_maintenance_plan_event"
                        + " WHERE entity_id = ? AND plan_id = ? ORDER BY event_number",
                EVENT_MAPPER, header.entityId(), header.id());
        return new MaintenancePlan(header.id(), header.entityId(), header.planReference(), header.assetId(),
                header.assetSerialCode(), header.skuId(), header.skuCode(), header.skuName(), header.intervalDays(),
                header.firstDueOn(), Optional.ofNullable(header.lastCompletedOn()), header.nextDueOn(), header.state(),
                header.createdAt(), history);
    }

    private MaintenancePlanHistoryEntry eventForRequest(MaintenancePlan plan, String requestKey) {
        return plan.history().stream().filter(event -> event.requestKey().equals(requestKey)).findFirst().orElse(null);
    }

    private boolean matchesCreateRequest(PlanHeader header, MaintenancePlanCreateRequest request) {
        return header.planReference().equals(request.planReference())
                && header.assetId() == request.installedAssetId()
                && header.intervalDays() == request.intervalDays()
                && header.firstDueOn().equals(request.firstDueOn())
                && header.evidenceReference().equals(request.evidenceReference());
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may change preventive maintenance plans");
        }
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        if (entityId < 1 || platform.legalEntity(actor, entityId).id() != entityId) {
            throw new IllegalArgumentException("Legal entity does not exist");
        }
    }

    private void requirePlanId(long planId) {
        if (planId < 1) {
            throw new IllegalArgumentException("Maintenance plan identifier must be positive");
        }
    }

    private static LocalDate localDate(Date value) {
        return value == null ? null : value.toLocalDate();
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record PlanHeader(long entityId, long id, String requestKey, String planReference,
                              long assetId, String assetSerialCode, long skuId, String skuCode, String skuName,
                              int intervalDays, LocalDate firstDueOn, LocalDate lastCompletedOn,
                              LocalDate nextDueOn, MaintenancePlanState state, String evidenceReference,
                              String createdBy, Instant createdAt) {}
}