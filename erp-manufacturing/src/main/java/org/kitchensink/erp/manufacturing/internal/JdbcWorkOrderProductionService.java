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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.ComponentIssueRunRequest;
import org.kitchensink.erp.manufacturing.api.ComponentIssueSelection;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.ProductionIssueLineSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionIssueSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.ProductionRunPage;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderHistoryEntry;
import org.kitchensink.erp.manufacturing.api.WorkOrderMaterial;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for work-order release and verified component-issue run genealogy. */
public class JdbcWorkOrderProductionService implements WorkOrderProductionService {
    private static final String RUN_COLUMNS = "id, entity_id, work_order_id, sequence_number, request_key, issue_date, "
            + "recorded_at, recorded_by";
    private static final Comparator<ComponentIssueSelection> SELECTION_ORDER = Comparator
            .comparingInt(ComponentIssueSelection::materialLineNumber)
            .thenComparingLong(ComponentIssueSelection::issueMovementId)
            .thenComparingInt(ComponentIssueSelection::issueMovementLineNumber);
    private static final RowMapper<RunHeader> RUN_HEADER_MAPPER = (rs, row) -> new RunHeader(rs.getLong("id"),
            rs.getLong("entity_id"), rs.getLong("work_order_id"), rs.getInt("sequence_number"),
            rs.getString("request_key"), rs.getDate("issue_date").toLocalDate(),
            Instant.parse(rs.getString("recorded_at")), rs.getString("recorded_by"));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final WorkOrderService workOrders;
    private final ObjectProvider<ProductionIssueEvidence> evidenceProvider;
    private final Clock clock;

    /** Creates the production service with local persistence and the optional Workflow-supplied evidence port.
     * @param jdbc transaction-aware Manufacturing persistence
     * @param platform entity access and shared audit
     * @param workOrders public immutable work-order snapshots
     * @param evidenceProvider optional Inventory evidence port, bound by Workflow in a later slice
     * @param clock deterministic UTC timestamp source
     */
    public JdbcWorkOrderProductionService(JdbcTemplate jdbc, PlatformService platform, WorkOrderService workOrders,
                                          ObjectProvider<ProductionIssueEvidence> evidenceProvider, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.workOrders = Objects.requireNonNull(workOrders, "workOrders");
        this.evidenceProvider = Objects.requireNonNull(evidenceProvider, "evidenceProvider");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public WorkOrder release(Actor actor, long entityId, long workOrderId, String reason) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        String normalizedReason = normalizeReason(reason);
        WorkOrder current = lockWorkOrder(actor, entityId, workOrderId);
        if (current.state() == WorkOrderState.RELEASED) {
            WorkOrderHistoryEntry latest = current.history().getLast();
            if (normalizedReason.equals(latest.reason())) {
                return current;
            }
            throw new IllegalArgumentException("A released work order cannot be retried with a different reason");
        }
        if (current.state() != WorkOrderState.DRAFT) {
            throw new IllegalArgumentException("Only a draft work order can be released");
        }

        Instant occurredAt = clock.instant();
        List<RouteOperationSnapshot> operations = effectiveRoutingOperations(entityId, current,
                LocalDate.ofInstant(occurredAt, ZoneOffset.UTC));
        int changed = jdbc.update("UPDATE manufacturing_work_order SET state = ? WHERE entity_id = ? AND id = ?"
                        + " AND state = ?", WorkOrderState.RELEASED.name(), entityId, workOrderId,
                WorkOrderState.DRAFT.name());
        if (changed != 1) {
            throw new IllegalStateException("Work-order state changed while releasing the draft");
        }
        insertWorkOrderOperations(entityId, workOrderId, operations);
        insertWorkOrderEvent(entityId, workOrderId, current.history().size() + 1, WorkOrderState.DRAFT,
                WorkOrderState.RELEASED, normalizedReason, actor.id(), occurredAt);
        platform.recordAuditEvent(actor, "Manufacturing work order released entity " + entityId
                + " work order " + workOrderId);
        return workOrders.workOrder(actor, entityId, workOrderId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public ProductionRun recordComponentIssueRun(Actor actor, long entityId, long workOrderId,
                                                 ComponentIssueRunRequest request) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        Objects.requireNonNull(request, "request");
        WorkOrder workOrder = lockWorkOrder(actor, entityId, workOrderId);

        ProductionRun existing = findRunByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!matchesRetry(existing, workOrderId, request)) {
                throw new IllegalArgumentException("Production-run request key was already used with different content");
            }
            return existing;
        }
        if (workOrder.state() != WorkOrderState.RELEASED && workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalArgumentException("Only a released or in-progress work order can issue components");
        }
        ProductionIssueEvidence evidence = evidenceProvider.getIfAvailable();
        if (evidence == null) {
            throw new IllegalStateException("Production issue evidence is unavailable");
        }

        List<ProductionRunLine> lines = verifiedRunLines(actor, entityId, workOrder, request, evidence);
        validateCumulativeQuantities(entityId, workOrder, lines);
        int sequenceNumber = nextSequenceNumber(entityId, workOrderId);
        Instant recordedAt = clock.instant();
        long runId;
        try {
            runId = insertRun(entityId, workOrderId, sequenceNumber, request.requestKey(), request.issueDate(),
                    recordedAt, actor.id());
            insertRunLines(entityId, workOrderId, runId, lines);
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalArgumentException("Production run conflicts with an existing key or movement line",
                    exception);
        }

        if (workOrder.state() == WorkOrderState.RELEASED) {
            int changed = jdbc.update("UPDATE manufacturing_work_order SET state = ? WHERE entity_id = ? AND id = ?"
                            + " AND state = ?", WorkOrderState.IN_PROGRESS.name(), entityId, workOrderId,
                    WorkOrderState.RELEASED.name());
            if (changed != 1) {
                throw new IllegalStateException("Work-order state changed while recording its first issue run");
            }
            insertWorkOrderEvent(entityId, workOrderId, workOrder.history().size() + 1, WorkOrderState.RELEASED,
                    WorkOrderState.IN_PROGRESS, "First component issue run " + runId, actor.id(), recordedAt);
        }
        platform.recordAuditEvent(actor, "Manufacturing component issue run entity " + entityId + " work order "
                + workOrderId + " run " + runId + " lines " + lines.size());
        return loadRun(entityId, runId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public ProductionRun productionRun(Actor actor, long entityId, long productionRunId) {
        requireEntityAccess(actor, entityId);
        if (productionRunId < 1) {
            throw new IllegalArgumentException("Production-run identifier must be positive");
        }
        return loadRun(entityId, productionRunId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public ProductionRunPage searchProductionRuns(Actor actor, long entityId, long workOrderId, int page, int size) {
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Production-run search bounds are invalid");
        }
        workOrders.workOrder(actor, entityId, workOrderId);
        List<Long> runIds = jdbc.query("SELECT id FROM manufacturing_production_run"
                        + " WHERE entity_id = ? AND work_order_id = ? ORDER BY sequence_number LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), entityId, workOrderId, size + 1, (long) page * size);
        boolean hasNext = runIds.size() > size;
        List<ProductionRun> runs = runIds.stream().limit(size).map(id -> loadRun(entityId, id)).toList();
        return new ProductionRunPage(runs, page, size, hasNext);
    }

    /** Locks the authoritative work-order row before lifecycle, idempotency and quantity checks. */
    private WorkOrder lockWorkOrder(Actor actor, long entityId, long workOrderId) {
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_work_order WHERE entity_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> rs.getLong("id"), entityId, workOrderId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Work order does not exist for this legal entity");
        }
        return workOrders.workOrder(actor, entityId, workOrderId);
    }

    /** Resolves each selected movement, validates its deterministic reference and exact line coverage, then snapshots it. */
    private List<ProductionRunLine> verifiedRunLines(Actor actor, long entityId, WorkOrder workOrder,
                                                     ComponentIssueRunRequest request,
                                                     ProductionIssueEvidence evidence) {
        Map<Integer, WorkOrderMaterial> materials = new HashMap<>();
        for (WorkOrderMaterial material : workOrder.materials()) {
            materials.put(material.lineNumber(), material);
        }
        Map<Long, List<ComponentIssueSelection>> selectionsByMovement = new TreeMap<>();
        for (ComponentIssueSelection selection : request.selections()) {
            if (!materials.containsKey(selection.materialLineNumber())) {
                throw new IllegalArgumentException("Selection references an unknown work-order material line");
            }
            selectionsByMovement.computeIfAbsent(selection.issueMovementId(), ignored -> new ArrayList<>())
                    .add(selection);
        }
        if (selectionsByMovement.size() > 99) {
            throw new IllegalArgumentException("A production run cannot issue to more than 99 bins");
        }

        Map<Long, ProductionIssueSnapshot> snapshotsByMovement = new TreeMap<>();
        Map<Long, Long> binByMovement = new HashMap<>();
        Set<Long> distinctBins = new TreeSet<>();
        for (long movementId : selectionsByMovement.keySet()) {
            Optional<ProductionIssueSnapshot> optionalSnapshot = Objects.requireNonNull(
                    evidence.issueMovement(actor, entityId, movementId), "Inventory evidence result");
            ProductionIssueSnapshot snapshot = optionalSnapshot.orElseThrow(() ->
                    new IllegalArgumentException("Inventory issue movement does not exist for this legal entity"));
            validateMovementHeader(snapshot, entityId, movementId, request.issueDate());
            Long binId = null;
            String binCode = null;
            for (ProductionIssueLineSnapshot line : snapshot.lines()) {
                if (line.fromBinId() == null || line.toBinId() != null || line.toBinCode() != null) {
                    throw new IllegalArgumentException("Inventory issue lines must identify one source bin only");
                }
                if (binId == null) {
                    binId = line.fromBinId();
                    binCode = line.fromBinCode();
                } else if (!binId.equals(line.fromBinId()) || !binCode.equals(line.fromBinCode())) {
                    throw new IllegalArgumentException("One Inventory issue movement cannot span multiple bins");
                }
            }
            if (!distinctBins.add(Objects.requireNonNull(binId, "source bin"))) {
                throw new IllegalArgumentException("A production run must use at most one issue movement per bin");
            }
            snapshotsByMovement.put(movementId, snapshot);
            binByMovement.put(movementId, binId);
            requireCompleteMovementLineSelection(snapshot, selectionsByMovement.get(movementId));
        }

        Map<Long, Integer> ordinalByBin = new HashMap<>();
        int ordinal = 0;
        for (long binId : distinctBins) {
            ordinalByBin.put(binId, ++ordinal);
        }
        for (Map.Entry<Long, ProductionIssueSnapshot> entry : snapshotsByMovement.entrySet()) {
            int binOrdinal = ordinalByBin.get(binByMovement.get(entry.getKey()));
            String expectedReference = "MFGI-" + request.requestKey() + "-" + binOrdinal;
            if (!entry.getValue().reference().equals(expectedReference)) {
                throw new IllegalArgumentException("Inventory movement reference does not match the production run");
            }
        }

        List<ResolvedSelection> resolved = new ArrayList<>();
        for (Map.Entry<Long, List<ComponentIssueSelection>> entry : selectionsByMovement.entrySet()) {
            ProductionIssueSnapshot snapshot = snapshotsByMovement.get(entry.getKey());
            for (ComponentIssueSelection selection : entry.getValue()) {
                ProductionIssueLineSnapshot line = snapshot.lines().get(selection.issueMovementLineNumber() - 1);
                WorkOrderMaterial material = materials.get(selection.materialLineNumber());
                if (line.skuId() != material.component().skuId()
                        || !line.unitCode().equals(material.component().unitCode())) {
                    throw new IllegalArgumentException("Inventory issue SKU or unit does not match the work order");
                }
                resolved.add(new ResolvedSelection(selection.materialLineNumber(), entry.getKey(), line));
            }
        }
        resolved.sort(Comparator.comparingInt(ResolvedSelection::materialLineNumber)
                .thenComparingLong(selection -> selection.line().fromBinId())
                .thenComparingLong(ResolvedSelection::movementId)
                .thenComparingInt(selection -> selection.line().lineNumber()));
        List<ProductionRunLine> lines = new ArrayList<>();
        for (int index = 0; index < resolved.size(); index++) {
            ResolvedSelection selection = resolved.get(index);
            ProductionIssueLineSnapshot line = selection.line();
            lines.add(new ProductionRunLine(index + 1, selection.materialLineNumber(), selection.movementId(),
                    line.lineNumber(), line.skuId(), line.skuCode(), line.unitCode(), line.fromBinId(),
                    line.fromBinCode(), line.batchCode(), line.serialCode(), line.quantity(), line.unitCost(),
                    line.extendedCost()));
        }
        return List.copyOf(lines);
    }

    /** Validates entity, source, status, business date and Inventory-issued identity. */
    private void validateMovementHeader(ProductionIssueSnapshot snapshot, long entityId, long movementId,
                                        LocalDate issueDate) {
        if (snapshot.id() != movementId || snapshot.entityId() != entityId) {
            throw new IllegalArgumentException("Inventory movement does not belong to this legal entity");
        }
        if (!"ISSUE".equals(snapshot.sourceType()) || !"POSTED".equals(snapshot.status())) {
            throw new IllegalArgumentException("Movement is not a posted Inventory issue");
        }
        if (!snapshot.movementDate().equals(issueDate)) {
            throw new IllegalArgumentException("Inventory issue date does not match the production run");
        }
    }

    /** Requires a one-to-one selection of every line in each movement referenced by the run. */
    private void requireCompleteMovementLineSelection(ProductionIssueSnapshot snapshot,
                                                      List<ComponentIssueSelection> selections) {
        Set<Integer> selectedLines = new HashSet<>();
        for (ComponentIssueSelection selection : selections) {
            selectedLines.add(selection.issueMovementLineNumber());
        }
        Set<Integer> movementLines = snapshot.lines().stream().map(ProductionIssueLineSnapshot::lineNumber)
                .collect(Collectors.toSet());
        if (!selectedLines.equals(movementLines)) {
            throw new IllegalArgumentException("Every Inventory movement line must be selected exactly once");
        }
    }

    /** Prevents cumulative issue quantity from exceeding each frozen material requirement. */
    private void validateCumulativeQuantities(long entityId, WorkOrder workOrder, List<ProductionRunLine> lines) {
        Map<Integer, BigDecimal> requiredByMaterial = new HashMap<>();
        for (WorkOrderMaterial material : workOrder.materials()) {
            requiredByMaterial.put(material.lineNumber(), material.component().requiredQuantity());
        }
        Map<Integer, BigDecimal> consumedByMaterial = new HashMap<>();
        jdbc.query("SELECT material_line_number, quantity FROM manufacturing_production_run_line"
                        + " WHERE entity_id = ? AND work_order_id = ?",
                rs -> {
                    int materialLineNumber = rs.getInt("material_line_number");
                    BigDecimal quantity = new BigDecimal(rs.getString("quantity"));
                    consumedByMaterial.merge(materialLineNumber, quantity, BigDecimal::add);
                }, entityId, workOrder.id());
        Map<Integer, BigDecimal> requestedByMaterial = new HashMap<>();
        for (ProductionRunLine line : lines) {
            requestedByMaterial.merge(line.materialLineNumber(), line.quantity(), BigDecimal::add);
        }
        for (Map.Entry<Integer, BigDecimal> request : requestedByMaterial.entrySet()) {
            BigDecimal required = requiredByMaterial.get(request.getKey());
            BigDecimal consumed = consumedByMaterial.getOrDefault(request.getKey(), BigDecimal.ZERO);
            if (consumed.add(request.getValue()).compareTo(required) > 0) {
                throw new IllegalArgumentException("Production issue exceeds the remaining work-order quantity");
            }
        }
    }

    /** Compares a retry with its stored order, date and canonical selections. */
    private boolean matchesRetry(ProductionRun existing, long workOrderId, ComponentIssueRunRequest request) {
        if (existing.workOrderId() != workOrderId || !existing.issueDate().equals(request.issueDate())) {
            return false;
        }
        List<ComponentIssueSelection> storedSelections = existing.lines().stream()
                .map(line -> new ComponentIssueSelection(line.materialLineNumber(), line.movementId(),
                        line.movementLineNumber()))
                .sorted(SELECTION_ORDER).toList();
        return storedSelections.equals(request.selections());
    }

    /** Reads the entity-wide request key so reuse by a different work order fails closed. */
    private ProductionRun findRunByRequestKey(long entityId, String requestKey) {
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_production_run"
                        + " WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> rs.getLong("id"), entityId, requestKey);
        return ids.isEmpty() ? null : loadRun(entityId, ids.getFirst());
    }

    /** Allocates the next per-work-order run sequence while that work-order row is locked. */
    private int nextSequenceNumber(long entityId, long workOrderId) {
        Integer sequence = jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number), 0) + 1"
                + " FROM manufacturing_production_run WHERE entity_id = ? AND work_order_id = ?",
                Integer.class, entityId, workOrderId);
        if (sequence == null || sequence < 1) {
            throw new IllegalStateException("Production-run sequence cannot be allocated");
        }
        return sequence;
    }

    /** Inserts a run header and returns its generated database identifier. */
    private long insertRun(long entityId, long workOrderId, int sequenceNumber, String requestKey,
                           LocalDate issueDate, Instant recordedAt, String recordedBy) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_production_run"
                    + " (entity_id, work_order_id, sequence_number, request_key, issue_date, recorded_at, recorded_by)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, workOrderId);
            statement.setInt(3, sequenceNumber);
            statement.setString(4, requestKey);
            statement.setDate(5, Date.valueOf(issueDate));
            statement.setString(6, recordedAt.toString());
            statement.setString(7, recordedBy);
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a production-run identifier");
        }
        return generatedId.longValue();
    }

    /** Persists the exact selected Inventory facts without deriving or rounding their costs. */
    private void insertRunLines(long entityId, long workOrderId, long runId, List<ProductionRunLine> lines) {
        for (ProductionRunLine line : lines) {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_production_run_line"
                            + " WHERE entity_id = ? AND movement_id = ? AND movement_line_number = ?",
                    Integer.class, entityId, line.movementId(), line.movementLineNumber());
            if (count != null && count > 0) {
                throw new IllegalArgumentException("Inventory movement line is already linked to a production run");
            }
            jdbc.update("INSERT INTO manufacturing_production_run_line"
                            + " (entity_id, work_order_id, production_run_id, line_number, material_line_number,"
                            + " movement_id, movement_line_number, sku_id, sku_code, unit_code, from_bin_id,"
                            + " from_bin_code, batch_code, serial_code, quantity, unit_cost, extended_cost)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, workOrderId, runId, line.lineNumber(), line.materialLineNumber(), line.movementId(),
                    line.movementLineNumber(), line.skuId(), line.skuCode(), line.unitCode(), line.fromBinId(),
                    line.fromBinCode(), line.batchCode(), line.serialCode(), line.quantity().toPlainString(),
                    line.unitCost().toPlainString(), line.extendedCost().toPlainString());
        }
    }

    /** Appends one work-order lifecycle event in the caller's transaction. */
    private void insertWorkOrderEvent(long entityId, long workOrderId, int eventNumber, WorkOrderState fromState,
                                      WorkOrderState toState, String reason, String actorId, Instant occurredAt) {
        jdbc.update("INSERT INTO manufacturing_work_order_event"
                        + " (entity_id, work_order_id, event_number, from_state, to_state, reason, actor_id, occurred_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, workOrderId, eventNumber, fromState == null ? null : fromState.name(), toState.name(),
                reason, actorId, occurredAt.toString());
    }

    /** Selects and snapshots the unique route effective on the UTC release date; no route yields no operations. */
    private List<RouteOperationSnapshot> effectiveRoutingOperations(long entityId, WorkOrder workOrder,
                                                                     LocalDate releaseDate) {
        List<Long> revisionIds = jdbc.query("SELECT id FROM manufacturing_routing_revision"
                        + " WHERE entity_id = ? AND sku_id = ? AND effective_from <= ?"
                        + " AND (effective_through IS NULL OR effective_through >= ?) ORDER BY id",
                (rs, row) -> rs.getLong("id"), entityId, workOrder.skuId(), Date.valueOf(releaseDate),
                Date.valueOf(releaseDate));
        if (revisionIds.isEmpty()) {
            return List.of();
        }
        if (revisionIds.size() != 1) {
            throw new IllegalStateException("Work-order SKU has multiple effective routing revisions at release");
        }
        long revisionId = revisionIds.getFirst();
        List<RouteOperationSnapshot> operations = jdbc.query("SELECT operation.sequence, operation.work_center_id,"
                        + " center.name FROM manufacturing_routing_operation operation"
                        + " JOIN manufacturing_work_center center ON center.id = operation.work_center_id"
                        + " AND center.entity_id = operation.entity_id"
                        + " WHERE operation.entity_id = ? AND operation.revision_id = ? ORDER BY operation.sequence",
                (rs, row) -> new RouteOperationSnapshot(rs.getInt("sequence"), rs.getLong("work_center_id"),
                        rs.getString("name"), revisionId), entityId, revisionId);
        if (operations.isEmpty()) {
            throw new IllegalStateException("Effective routing revision has no persisted operations");
        }
        return operations;
    }

    /** Copies selected route steps into the order within the release transaction. */
    private void insertWorkOrderOperations(long entityId, long workOrderId,
                                           List<RouteOperationSnapshot> operations) {
        for (RouteOperationSnapshot operation : operations) {
            jdbc.update("INSERT INTO manufacturing_work_order_operation"
                            + " (entity_id, work_order_id, operation_sequence, work_center_id, operation_name,"
                            + " routing_revision_id) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, workOrderId, operation.sequence(), operation.workCenterId(), operation.name(),
                    operation.routingRevisionId());
        }
    }

    /** Loads an entity-owned run and its immutable line snapshots. */
    private ProductionRun loadRun(long entityId, long runId) {
        RunHeader header;
        try {
            header = jdbc.queryForObject("SELECT " + RUN_COLUMNS + " FROM manufacturing_production_run"
                    + " WHERE entity_id = ? AND id = ?", RUN_HEADER_MAPPER, entityId, runId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Production run does not exist for this legal entity", exception);
        }
        List<ProductionRunLine> lines = jdbc.query("SELECT line_number, material_line_number, movement_id,"
                        + " movement_line_number, sku_id, sku_code, unit_code, from_bin_id, from_bin_code,"
                        + " batch_code, serial_code, quantity, unit_cost, extended_cost"
                        + " FROM manufacturing_production_run_line WHERE entity_id = ? AND production_run_id = ?"
                        + " ORDER BY line_number",
                (rs, row) -> new ProductionRunLine(rs.getInt("line_number"), rs.getInt("material_line_number"),
                        rs.getLong("movement_id"), rs.getInt("movement_line_number"), rs.getLong("sku_id"),
                        rs.getString("sku_code"), rs.getString("unit_code"), rs.getLong("from_bin_id"),
                        rs.getString("from_bin_code"), rs.getString("batch_code"), rs.getString("serial_code"),
                        new BigDecimal(rs.getString("quantity")), new BigDecimal(rs.getString("unit_cost")),
                        new BigDecimal(rs.getString("extended_cost"))), entityId, runId);
        return new ProductionRun(header.id(), header.entityId(), header.workOrderId(), header.sequenceNumber(),
                header.requestKey(), header.issueDate(), header.recordedAt(), header.recordedBy(), lines);
    }

    /** Requires an authenticated administrator before a state-changing command. */
    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may change work-order production state");
        }
    }

    /** Verifies the selected legal entity through the public Platform API. */
    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        if (entityId < 1 || platform.legalEntity(actor, entityId).id() != entityId) {
            throw new IllegalArgumentException("Legal entity does not exist");
        }
    }

    /** Validates a positive work-order identifier before querying its composite entity key. */
    private void requirePositiveWorkOrderId(long workOrderId) {
        if (workOrderId < 1) {
            throw new IllegalArgumentException("Work-order identifier must be positive");
        }
    }

    /** Trims and bounds an operator reason shared by release and first-run history events. */
    private String normalizeReason(String reason) {
        Objects.requireNonNull(reason, "reason");
        String normalized = reason.trim();
        if (normalized.isEmpty() || normalized.length() > 240
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Work-order reason must contain 1–240 printable characters");
        }
        return normalized;
    }

    /** Header values persisted once per production run. */
    private record RunHeader(long id, long entityId, long workOrderId, int sequenceNumber, String requestKey,
                             LocalDate issueDate, Instant recordedAt, String recordedBy) {}

    /** Effective route step and its captured work-center display name before the database assigns an operation ID. */
    private record RouteOperationSnapshot(int sequence, long workCenterId, String name, long routingRevisionId) {}

    /** A selected material line paired with its verified Inventory line. */
    private record ResolvedSelection(int materialLineNumber, long movementId, ProductionIssueLineSnapshot line) {}
}
