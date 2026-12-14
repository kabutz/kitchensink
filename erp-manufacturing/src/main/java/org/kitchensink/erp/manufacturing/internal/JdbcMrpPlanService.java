// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.MrpDemand;
import org.kitchensink.erp.manufacturing.api.MrpOrderSuggestion;
import org.kitchensink.erp.manufacturing.api.MrpPlan;
import org.kitchensink.erp.manufacturing.api.MrpPlanEventType;
import org.kitchensink.erp.manufacturing.api.MrpPlanHistoryEntry;
import org.kitchensink.erp.manufacturing.api.MrpPlanRequest;
import org.kitchensink.erp.manufacturing.api.MrpPlanRun;
import org.kitchensink.erp.manufacturing.api.MrpPlanRunPage;
import org.kitchensink.erp.manufacturing.api.MrpPlanRunRequest;
import org.kitchensink.erp.manufacturing.api.MrpPlanService;
import org.kitchensink.erp.manufacturing.api.MrpPlannedOrder;
import org.kitchensink.erp.manufacturing.api.MrpPlannedOrderState;
import org.kitchensink.erp.manufacturing.api.MrpPlanner;
import org.kitchensink.erp.manufacturing.api.MrpPolicy;
import org.kitchensink.erp.manufacturing.api.MrpSourcingMethod;
import org.kitchensink.erp.manufacturing.api.MrpSkuPlan;
import org.kitchensink.erp.manufacturing.api.MrpSupply;
import org.kitchensink.erp.manufacturing.api.MrpSupplyType;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for entity-scoped MRP snapshots and non-posting suggestions. */
public class JdbcMrpPlanService implements MrpPlanService {
    private static final String RUN_COLUMNS = "id, request_key, as_of, through_date, created_at";
    private static final Comparator<MrpDemand> DEMAND_ORDER = Comparator.comparingLong(MrpDemand::skuId)
            .thenComparing(MrpDemand::requiredOn).thenComparing(MrpDemand::sourceReference)
            .thenComparing(MrpDemand::unitCode).thenComparing(demand -> canonical(demand.quantity()));
    private static final Comparator<MrpSupply> SUPPLY_ORDER = Comparator.comparingLong(MrpSupply::skuId)
            .thenComparing(MrpSupply::availableOn).thenComparing(MrpSupply::sourceReference)
            .thenComparing(MrpSupply::type).thenComparing(MrpSupply::unitCode)
            .thenComparing(supply -> canonical(supply.quantity()));
    private static final Comparator<MrpPolicy> POLICY_ORDER = Comparator.comparingLong(MrpPolicy::skuId);

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final Clock clock;
    private final MrpPlanner planner;

    /** Creates the adapter using public Platform/Catalog contracts and transaction-aware JDBC. */
    public JdbcMrpPlanService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.planner = new MrpPlanner();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public MrpPlanRun createPlan(Actor actor, long entityId, MrpPlanRunRequest request) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        Objects.requireNonNull(request, "request");
        validateInputSnapshot(request.planRequest(), actor);
        String fingerprint = fingerprint(request.planRequest());
        lockEntity(entityId);
        ExistingRun existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!existing.fingerprint().equals(fingerprint)) {
                throw new IllegalArgumentException("MRP request key was already used with different planning input");
            }
            return loadRun(entityId, existing.id());
        }

        MrpPlan plan = planner.plan(request.planRequest());
        validateCatalogReferences(actor, entityId, request.planRequest());
        validatePersistable(plan);
        Instant createdAt = clock.instant();
        long runId = insertRun(entityId, request, fingerprint, createdAt);
        insertInputs(entityId, runId, request.planRequest());
        insertSkuPlans(entityId, runId, plan.skuPlans());
        insertPlannedOrders(entityId, runId, plan.skuPlans());
        insertCreationEvent(actor, entityId, runId, plan, createdAt);
        platform.recordAuditEvent(actor, "Manufacturing MRP plan created: " + runId);
        return loadRun(entityId, runId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public MrpPlanRun plan(Actor actor, long entityId, long planRunId) {
        requireEntityAccess(actor, entityId);
        if (planRunId < 1) {
            throw new IllegalArgumentException("MRP plan run identifier must be positive");
        }
        return loadRun(entityId, planRunId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public MrpPlanRunPage searchPlans(Actor actor, long entityId, LocalDate fromAsOf,
                                     LocalDate throughAsOf, int page, int size) {
        requireEntityAccess(actor, entityId);
        if ((fromAsOf == null) != (throughAsOf == null)
                || (fromAsOf != null && throughAsOf.isBefore(fromAsOf))) {
            throw new IllegalArgumentException("MRP planning-date bounds must be a complete inclusive range");
        }
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("MRP plan page is outside its supported bounds");
        }
        StringBuilder sql = new StringBuilder("SELECT id FROM manufacturing_mrp_plan WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (fromAsOf != null) {
            sql.append(" AND as_of >= ? AND as_of <= ?");
            parameters.add(Date.valueOf(fromAsOf));
            parameters.add(Date.valueOf(throughAsOf));
        }
        sql.append(" ORDER BY as_of DESC, id DESC LIMIT ? OFFSET ?");
        parameters.add(size + 1);
        parameters.add((long) page * size);
        List<Long> ids = jdbc.query(sql.toString(), (rs, row) -> rs.getLong("id"), parameters.toArray());
        boolean hasNext = ids.size() > size && page < 1000;
        List<MrpPlanRun> runs = ids.stream().limit(size).map(id -> loadRun(entityId, id)).toList();
        return new MrpPlanRunPage(runs, page, size, hasNext);
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        platform.legalEntity(actor, entityId);
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may persist MRP plans");
        }
    }

    private void lockEntity(long entityId) {
        jdbc.update("MERGE INTO manufacturing_mrp_entity_write_lock (entity_id) KEY (entity_id) VALUES (?)", entityId);
        jdbc.queryForObject("SELECT entity_id FROM manufacturing_mrp_entity_write_lock WHERE entity_id = ? FOR UPDATE",
                Long.class, entityId);
    }

    private ExistingRun findByRequestKey(long entityId, String requestKey) {
        List<ExistingRun> rows = jdbc.query("SELECT id, request_fingerprint FROM manufacturing_mrp_plan"
                        + " WHERE entity_id = ? AND request_key = ? FOR UPDATE",
                (rs, row) -> new ExistingRun(rs.getLong("id"), rs.getString("request_fingerprint")),
                entityId, requestKey);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private long insertRun(long entityId, MrpPlanRunRequest request, String fingerprint, Instant createdAt) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_mrp_plan"
                    + " (entity_id, request_key, request_fingerprint, as_of, through_date, created_at)"
                    + " VALUES (?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, request.requestKey());
            statement.setString(3, fingerprint);
            statement.setDate(4, Date.valueOf(request.planRequest().asOf()));
            statement.setDate(5, Date.valueOf(request.planRequest().through()));
            statement.setString(6, createdAt.toString());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return an MRP plan run identifier");
        }
        return generatedId.longValue();
    }

    private void insertSkuPlans(long entityId, long runId, List<MrpSkuPlan> skuPlans) {
        for (MrpSkuPlan skuPlan : skuPlans) {
            jdbc.update("INSERT INTO manufacturing_mrp_plan_sku"
                            + " (entity_id, plan_run_id, sku_id, unit_code, opening_available,"
                            + " confirmed_horizon_supply, gross_demand, projected_ending)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, runId, skuPlan.skuId(), skuPlan.unitCode(), decimal(skuPlan.openingAvailable()),
                    decimal(skuPlan.confirmedHorizonSupply()), decimal(skuPlan.grossDemand()),
                    decimal(skuPlan.projectedEnding()));
        }
    }

    private void insertInputs(long entityId, long runId, MrpPlanRequest request) {
        for (int index = 0; index < request.demands().size(); index++) {
            MrpDemand demand = request.demands().get(index);
            jdbc.update("INSERT INTO manufacturing_mrp_plan_demand"
                            + " (entity_id, plan_run_id, line_number, sku_id, unit_code, quantity, required_on,"
                            + " source_reference) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, runId, index + 1, demand.skuId(), demand.unitCode(), decimal(demand.quantity()),
                    Date.valueOf(demand.requiredOn()), demand.sourceReference());
        }
        for (int index = 0; index < request.supplies().size(); index++) {
            MrpSupply supply = request.supplies().get(index);
            jdbc.update("INSERT INTO manufacturing_mrp_plan_supply"
                            + " (entity_id, plan_run_id, line_number, sku_id, unit_code, quantity, available_on,"
                            + " supply_type, source_reference) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, runId, index + 1, supply.skuId(), supply.unitCode(), decimal(supply.quantity()),
                    Date.valueOf(supply.availableOn()), supply.type().name(), supply.sourceReference());
        }
        for (int index = 0; index < request.policies().size(); index++) {
            MrpPolicy policy = request.policies().get(index);
            jdbc.update("INSERT INTO manufacturing_mrp_plan_policy"
                            + " (entity_id, plan_run_id, line_number, sku_id, unit_code, sourcing_method,"
                            + " lead_time_days, safety_stock, minimum_order_quantity, order_multiple)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, runId, index + 1, policy.skuId(), policy.unitCode(), policy.sourcingMethod().name(),
                    policy.leadTimeDays(), decimal(policy.safetyStock()), decimal(policy.minimumOrderQuantity()),
                    decimal(policy.orderMultiple()));
        }
    }

    private void insertPlannedOrders(long entityId, long runId, List<MrpSkuPlan> skuPlans) {
        int sequence = 0;
        for (MrpSkuPlan skuPlan : skuPlans) {
            for (MrpOrderSuggestion suggestion : skuPlan.suggestions()) {
                long orderId = insertPlannedOrder(entityId, runId, ++sequence, suggestion);
                for (int index = 0; index < suggestion.sourceReferences().size(); index++) {
                    jdbc.update("INSERT INTO manufacturing_mrp_order_source"
                                    + " (entity_id, plan_run_id, planned_order_id, source_number, source_reference)"
                                    + " VALUES (?, ?, ?, ?, ?)",
                            entityId, runId, orderId, index + 1, suggestion.sourceReferences().get(index));
                }
            }
        }
    }

    private long insertPlannedOrder(long entityId, long runId, int sequence, MrpOrderSuggestion suggestion) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_mrp_planned_order"
                    + " (entity_id, plan_run_id, sequence_number, sku_id, unit_code, sourcing_method, quantity,"
                    + " shortage_before_order, need_on, release_on, expedite, state)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, runId);
            statement.setInt(3, sequence);
            statement.setLong(4, suggestion.skuId());
            statement.setString(5, suggestion.unitCode());
            statement.setString(6, suggestion.sourcingMethod().name());
            statement.setString(7, decimal(suggestion.quantity()));
            statement.setString(8, decimal(suggestion.shortageBeforeOrder()));
            statement.setDate(9, Date.valueOf(suggestion.needOn()));
            statement.setDate(10, Date.valueOf(suggestion.releaseOn()));
            statement.setBoolean(11, suggestion.expedite());
            statement.setString(12, MrpPlannedOrderState.PLANNED.name());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return an MRP planned-order identifier");
        }
        return generatedId.longValue();
    }

    private void insertCreationEvent(Actor actor, long entityId, long runId, MrpPlan plan, Instant occurredAt) {
        String detail = "Persisted " + plan.skuPlans().stream().mapToInt(row -> row.suggestions().size()).sum()
                + " planning suggestions";
        jdbc.update("INSERT INTO manufacturing_mrp_plan_event"
                        + " (entity_id, plan_run_id, event_number, event_type, detail, actor_id, occurred_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, runId, 1, MrpPlanEventType.CREATED.name(), detail, actor.id(), occurredAt.toString());
    }

    private MrpPlanRun loadRun(long entityId, long runId) {
        RunHeader header;
        try {
            header = jdbc.queryForObject("SELECT " + RUN_COLUMNS + " FROM manufacturing_mrp_plan"
                            + " WHERE entity_id = ? AND id = ?",
                    (rs, row) -> new RunHeader(rs.getLong("id"), rs.getString("request_key"),
                            rs.getDate("as_of").toLocalDate(), rs.getDate("through_date").toLocalDate(),
                            Instant.parse(rs.getString("created_at"))),
                    entityId, runId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("MRP plan run does not exist for this legal entity", exception);
        }
        List<MrpPlannedOrder> orders = loadOrders(entityId, runId);
        MrpPlanRequest requestSnapshot = loadInputSnapshot(entityId, runId, header.asOf(), header.through());
        Map<Long, List<MrpOrderSuggestion>> suggestionsBySku = new LinkedHashMap<>();
        for (MrpPlannedOrder order : orders) {
            suggestionsBySku.computeIfAbsent(order.suggestion().skuId(), ignored -> new ArrayList<>())
                    .add(order.suggestion());
        }
        List<MrpSkuPlan> skuPlans = jdbc.query("SELECT sku_id, unit_code, opening_available,"
                        + " confirmed_horizon_supply, gross_demand, projected_ending"
                        + " FROM manufacturing_mrp_plan_sku WHERE entity_id = ? AND plan_run_id = ? ORDER BY sku_id",
                (rs, row) -> new MrpSkuPlan(rs.getLong("sku_id"), rs.getString("unit_code"),
                        new BigDecimal(rs.getString("opening_available")),
                        new BigDecimal(rs.getString("confirmed_horizon_supply")),
                        new BigDecimal(rs.getString("gross_demand")), new BigDecimal(rs.getString("projected_ending")),
                        suggestionsBySku.getOrDefault(rs.getLong("sku_id"), List.of())), entityId, runId);
        MrpPlan plan = new MrpPlan(header.asOf(), header.through(), skuPlans);
        List<MrpPlanHistoryEntry> history = jdbc.query("SELECT event_number, event_type, detail, actor_id, occurred_at"
                        + " FROM manufacturing_mrp_plan_event WHERE entity_id = ? AND plan_run_id = ?"
                        + " ORDER BY event_number",
                (rs, row) -> new MrpPlanHistoryEntry(rs.getInt("event_number"),
                        MrpPlanEventType.valueOf(rs.getString("event_type")), rs.getString("detail"),
                        rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at"))), entityId, runId);
        return new MrpPlanRun(header.id(), entityId, header.requestKey(), requestSnapshot, plan,
                header.createdAt(), history, orders);
    }

    private MrpPlanRequest loadInputSnapshot(long entityId, long runId, LocalDate asOf, LocalDate through) {
        List<MrpDemand> demands = jdbc.query("SELECT sku_id, unit_code, quantity, required_on, source_reference"
                        + " FROM manufacturing_mrp_plan_demand WHERE entity_id = ? AND plan_run_id = ?"
                        + " ORDER BY line_number",
                (rs, row) -> new MrpDemand(rs.getLong("sku_id"), rs.getString("unit_code"),
                        new BigDecimal(rs.getString("quantity")), rs.getDate("required_on").toLocalDate(),
                        rs.getString("source_reference")), entityId, runId);
        List<MrpSupply> supplies = jdbc.query("SELECT sku_id, unit_code, quantity, available_on, supply_type,"
                        + " source_reference FROM manufacturing_mrp_plan_supply"
                        + " WHERE entity_id = ? AND plan_run_id = ? ORDER BY line_number",
                (rs, row) -> new MrpSupply(rs.getLong("sku_id"), rs.getString("unit_code"),
                        new BigDecimal(rs.getString("quantity")), rs.getDate("available_on").toLocalDate(),
                        MrpSupplyType.valueOf(rs.getString("supply_type")), rs.getString("source_reference")),
                entityId, runId);
        List<MrpPolicy> policies = jdbc.query("SELECT sku_id, unit_code, sourcing_method, lead_time_days,"
                        + " safety_stock, minimum_order_quantity, order_multiple"
                        + " FROM manufacturing_mrp_plan_policy WHERE entity_id = ? AND plan_run_id = ? ORDER BY line_number",
                (rs, row) -> new MrpPolicy(rs.getLong("sku_id"), rs.getString("unit_code"),
                        MrpSourcingMethod.valueOf(rs.getString("sourcing_method")), rs.getInt("lead_time_days"),
                        new BigDecimal(rs.getString("safety_stock")),
                        new BigDecimal(rs.getString("minimum_order_quantity")),
                        new BigDecimal(rs.getString("order_multiple"))), entityId, runId);
        return new MrpPlanRequest(asOf, through, demands, supplies, policies);
    }

    private List<MrpPlannedOrder> loadOrders(long entityId, long runId) {
        Map<Long, List<String>> sourcesByOrder = new HashMap<>();
        List<SourceRow> sources = jdbc.query("SELECT planned_order_id, source_reference"
                        + " FROM manufacturing_mrp_order_source WHERE entity_id = ? AND plan_run_id = ?"
                        + " ORDER BY planned_order_id, source_number",
                (rs, row) -> new SourceRow(rs.getLong("planned_order_id"), rs.getString("source_reference")),
                entityId, runId);
        for (SourceRow source : sources) {
            sourcesByOrder.computeIfAbsent(source.plannedOrderId(), ignored -> new ArrayList<>())
                    .add(source.reference());
        }
        return jdbc.query("SELECT id, sequence_number, sku_id, unit_code, sourcing_method, quantity,"
                        + " shortage_before_order, need_on, release_on, expedite, state"
                        + " FROM manufacturing_mrp_planned_order WHERE entity_id = ? AND plan_run_id = ?"
                        + " ORDER BY sequence_number",
                (rs, row) -> {
                    long orderId = rs.getLong("id");
                    MrpOrderSuggestion suggestion = new MrpOrderSuggestion(rs.getLong("sku_id"),
                            rs.getString("unit_code"), MrpSourcingMethod.valueOf(rs.getString("sourcing_method")),
                            new BigDecimal(rs.getString("quantity")), new BigDecimal(rs.getString("shortage_before_order")),
                            rs.getDate("need_on").toLocalDate(), rs.getDate("release_on").toLocalDate(),
                            rs.getBoolean("expedite"), sourcesByOrder.getOrDefault(orderId, List.of()));
                    return new MrpPlannedOrder(orderId, runId, rs.getInt("sequence_number"),
                            MrpPlannedOrderState.valueOf(rs.getString("state")), suggestion);
                }, entityId, runId);
    }

    private void validateCatalogReferences(Actor actor, long entityId, MrpPlanRequest request) {
        Set<Long> referencedSkus = new LinkedHashSet<>();
        request.demands().forEach(demand -> referencedSkus.add(demand.skuId()));
        request.supplies().forEach(supply -> referencedSkus.add(supply.skuId()));
        request.policies().forEach(policy -> referencedSkus.add(policy.skuId()));
        Map<Long, CatalogSku> skus = new LinkedHashMap<>();
        for (long skuId : referencedSkus) {
            CatalogSku sku = catalog.sku(actor, entityId, skuId);
            if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
                throw new IllegalArgumentException("MRP planning requires active Catalog SKUs");
            }
            catalog.unit(actor, entityId, sku.unitCode());
            skus.put(skuId, sku);
        }
        request.demands().forEach(demand -> requireBaseUnit(skus.get(demand.skuId()), demand.unitCode()));
        request.supplies().forEach(supply -> requireBaseUnit(skus.get(supply.skuId()), supply.unitCode()));
        request.policies().forEach(policy -> requireBaseUnit(skus.get(policy.skuId()), policy.unitCode()));
    }

    private void requireBaseUnit(CatalogSku sku, String unitCode) {
        if (!sku.unitCode().equals(unitCode)) {
            throw new IllegalArgumentException("MRP quantities must use the Catalog SKU base unit");
        }
    }

    private void validateInputSnapshot(MrpPlanRequest request, Actor actor) {
        if (actor.id().length() > 80) {
            throw new IllegalArgumentException("MRP history actor identifier exceeds its storage bound");
        }
        request.demands().forEach(demand -> {
            validateDecimal(demand.quantity());
            validateSourceReference(demand.sourceReference());
        });
        request.supplies().forEach(supply -> {
            validateDecimal(supply.quantity());
            validateSourceReference(supply.sourceReference());
        });
        request.policies().forEach(policy -> {
            validateDecimal(policy.safetyStock());
            validateDecimal(policy.minimumOrderQuantity());
            validateDecimal(policy.orderMultiple());
        });
    }

    private void validatePersistable(MrpPlan plan) {
        for (MrpSkuPlan skuPlan : plan.skuPlans()) {
            validateDecimal(skuPlan.openingAvailable());
            validateDecimal(skuPlan.confirmedHorizonSupply());
            validateDecimal(skuPlan.grossDemand());
            validateDecimal(skuPlan.projectedEnding());
            for (MrpOrderSuggestion suggestion : skuPlan.suggestions()) {
                validateDecimal(suggestion.quantity());
                validateDecimal(suggestion.shortageBeforeOrder());
                suggestion.sourceReferences().forEach(this::validateSourceReference);
            }
        }
    }

    private void validateSourceReference(String reference) {
        if (reference.length() > 240 || reference.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("MRP source reference exceeds the printable storage bound");
        }
    }

    private void validateDecimal(BigDecimal value) {
        if (value.precision() > 120 || Math.abs((long) value.scale()) > 120 || decimal(value).length() > 240) {
            throw new IllegalArgumentException("MRP quantity exceeds the exact storage bounds");
        }
    }

    private String fingerprint(MrpPlanRequest request) {
        StringBuilder canonical = new StringBuilder();
        append(canonical, request.asOf().toString());
        append(canonical, request.through().toString());
        List<MrpDemand> demands = request.demands().stream().sorted(DEMAND_ORDER).toList();
        append(canonical, Integer.toString(demands.size()));
        for (MrpDemand demand : demands) {
            append(canonical, "D");
            append(canonical, Long.toString(demand.skuId()));
            append(canonical, demand.unitCode());
            append(canonical, canonical(demand.quantity()));
            append(canonical, demand.requiredOn().toString());
            append(canonical, demand.sourceReference());
        }
        List<MrpSupply> supplies = request.supplies().stream().sorted(SUPPLY_ORDER).toList();
        append(canonical, Integer.toString(supplies.size()));
        for (MrpSupply supply : supplies) {
            append(canonical, "S");
            append(canonical, Long.toString(supply.skuId()));
            append(canonical, supply.unitCode());
            append(canonical, canonical(supply.quantity()));
            append(canonical, supply.availableOn().toString());
            append(canonical, supply.type().name());
            append(canonical, supply.sourceReference());
        }
        List<MrpPolicy> policies = request.policies().stream().sorted(POLICY_ORDER).toList();
        append(canonical, Integer.toString(policies.size()));
        for (MrpPolicy policy : policies) {
            append(canonical, "P");
            append(canonical, Long.toString(policy.skuId()));
            append(canonical, policy.unitCode());
            append(canonical, policy.sourcingMethod().name());
            append(canonical, Integer.toString(policy.leadTimeDays()));
            append(canonical, canonical(policy.safetyStock()));
            append(canonical, canonical(policy.minimumOrderQuantity()));
            append(canonical, canonical(policy.orderMultiple()));
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for MRP retry fingerprints", exception);
        }
    }

    private static void append(StringBuilder target, String value) {
        target.append(value.length()).append(':').append(value);
    }

    private static String canonical(BigDecimal value) {
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private String decimal(BigDecimal value) {
        return value.toPlainString();
    }

    private record ExistingRun(long id, String fingerprint) {}

    private record SourceRow(long plannedOrderId, String reference) {}

    private record RunHeader(long id, String requestKey, LocalDate asOf, LocalDate through, Instant createdAt) {}
}