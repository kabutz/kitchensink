// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryTraceCompleteness;
import org.kitchensink.erp.inventory.api.InventoryTracePage;
import org.kitchensink.erp.inventory.api.InventoryTraceSnapshot;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocation;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ProductionGenealogyCompleteness;
import org.kitchensink.erp.workflow.api.ProductionGenealogyLink;
import org.kitchensink.erp.workflow.api.ProductionGenealogyPage;
import org.kitchensink.erp.workflow.api.ProductionGenealogyService;
import org.kitchensink.erp.workflow.api.ProductionGenealogySnapshot;
import org.kitchensink.erp.workflow.api.ProductionLotIdentity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Materializes bounded production genealogy from Manufacturing, Workflow and Inventory public evidence. */
public final class JdbcProductionGenealogyService implements ProductionGenealogyService {
    private static final int MAX_REPORTS = 10_000;
    private static final int MAX_LINKS = 10_000;
    private static final int MAX_PAGE = 999;
    private static final Comparator<ProductionGenealogyLink> LINK_ORDER =
            Comparator.comparingLong(ProductionGenealogyLink::workOrderId)
                    .thenComparingLong(ProductionGenealogyLink::productionRunId)
                    .thenComparingLong(ProductionGenealogyLink::inputMovementId)
                    .thenComparingInt(ProductionGenealogyLink::inputMovementLineNumber)
                    .thenComparingLong(ProductionGenealogyLink::outputMovementId)
                    .thenComparingInt(ProductionGenealogyLink::outputMovementLineNumber)
                    .thenComparingLong(ProductionGenealogyLink::outputReportId)
                    .thenComparingInt(ProductionGenealogyLink::outputLineNumber);

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final InventoryService inventory;
    private final WorkOrderProductionService production;
    private final WorkOrderService workOrders;
    private final Clock clock;

    /** Creates the Workflow-owned cross-module genealogy reader.
     * @param jdbc transaction-aware access to Workflow-owned report/posting links and snapshots
     * @param platform entity authorization
     * @param catalog source of current entity-owned SKU tracking policy
     * @param inventory owner of immutable movement and trace-snapshot reads
     * @param production owner of immutable production runs and output reports
     * @param workOrders owner of current work-order lifecycle state
     * @param clock controlled source time for validating snapshot cutoffs
     */
    public JdbcProductionGenealogyService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                          InventoryService inventory, WorkOrderProductionService production,
                                          WorkOrderService workOrders, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.catalog = Objects.requireNonNull(catalog);
        this.inventory = Objects.requireNonNull(inventory);
        this.production = Objects.requireNonNull(production);
        this.workOrders = Objects.requireNonNull(workOrders);
        this.clock = Objects.requireNonNull(clock);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ProductionGenealogySnapshot beginForwardTrace(Actor actor, long entityId, ProductionLotIdentity source,
                                                         Instant asOf) {
        if (entityId < 1 || source == null || asOf == null) {
            throw new IllegalArgumentException("An entity, exact source identity, and as-of cutoff are required.");
        }
        platform.legalEntity(actor, entityId);
        Instant capturedAt = clock.instant();
        if (asOf.isAfter(capturedAt)) {
            throw new IllegalArgumentException("The production genealogy cutoff cannot be in the future.");
        }
        requireSku(actor, entityId, source.skuId(), source.trackingPolicy());
        InventoryTraceSnapshot inventorySnapshot = inventory.openTraceSnapshot(actor, entityId, asOf);
        if (inventorySnapshot.entityId() != entityId || !inventorySnapshot.asOf().equals(asOf)) {
            throw new IllegalStateException("Inventory returned an inconsistent genealogy cutoff.");
        }

        BuildState state = new BuildState();
        List<ProductionGenealogyLink> links = List.of();
        if (!source.traceable()) {
            state.untraceable = true;
        } else {
            RootEvidence root = rootEvidence(actor, entityId, source, inventorySnapshot.snapshotToken());
            if (!root.found()) {
                if (root.incomplete()) {
                    state.incomplete = true;
                } else {
                    state.completeness = ProductionGenealogyCompleteness.UNAVAILABLE;
                }
            } else {
                if (root.incomplete()) {
                    state.incomplete = true;
                }
                links = collectReachableLinks(actor, entityId, source, asOf,
                        inventorySnapshot.movementHighWatermark(), state);
            }
        }

        String token = UUID.randomUUID().toString();
        ProductionGenealogyCompleteness completeness = state.result(links);
        persistSnapshot(actor, entityId, source, asOf, capturedAt, inventorySnapshot.movementHighWatermark(),
                token, completeness, links);
        return new ProductionGenealogySnapshot(entityId, source, asOf, capturedAt, token, links.size(), completeness);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ProductionGenealogyPage tracePage(Actor actor, long entityId, String snapshotToken, int page, int size) {
        if (entityId < 1 || snapshotToken == null || snapshotToken.isBlank()
                || page < 0 || page > MAX_PAGE || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid production genealogy page request.");
        }
        platform.legalEntity(actor, entityId);
        SnapshotRow snapshot = jdbc.query("SELECT id, evidence_as_of, source_sku_id, source_tracking_policy, "
                        + "source_batch_code, source_serial_code, captured_at, completeness, link_count "
                        + "FROM workflow_production_genealogy_snapshot WHERE entity_id = ? AND snapshot_token = ?",
                (rs, row) -> new SnapshotRow(rs.getLong("id"), rs.getTimestamp("evidence_as_of").toInstant(),
                        new ProductionLotIdentity(rs.getLong("source_sku_id"),
                                TrackingPolicy.valueOf(rs.getString("source_tracking_policy")),
                                rs.getString("source_batch_code"), rs.getString("source_serial_code")),
                        rs.getTimestamp("captured_at").toInstant(),
                        ProductionGenealogyCompleteness.valueOf(rs.getString("completeness")),
                        rs.getLong("link_count")), entityId, snapshotToken).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Production genealogy snapshot is unavailable."));
        long offset = (long) page * size;
        List<ProductionGenealogyLink> entries = jdbc.query("SELECT * FROM workflow_production_genealogy_snapshot_link "
                        + "WHERE entity_id = ? AND snapshot_id = ? ORDER BY link_number LIMIT ? OFFSET ?",
                (rs, row) -> link(rs), entityId, snapshot.id(), size, offset);
        boolean withinPageBound = snapshot.total() <= (long) (MAX_PAGE + 1) * size;
        boolean hasNext = page < MAX_PAGE && offset + entries.size() < snapshot.total();
        ProductionGenealogyCompleteness completeness = snapshot.completeness();
        if (!withinPageBound && completeness == ProductionGenealogyCompleteness.COMPLETE) {
            completeness = ProductionGenealogyCompleteness.INCOMPLETE;
        }
        return new ProductionGenealogyPage(entityId, snapshot.asOf(), snapshotToken, page, size, snapshot.total(),
                hasNext, completeness, entries);
    }

    private RootEvidence rootEvidence(Actor actor, long entityId, ProductionLotIdentity source, String token) {
        String code = source.batchCode() == null ? source.serialCode() : source.batchCode();
        boolean truncated = false;
        try {
            for (int pageNumber = 0; pageNumber <= MAX_PAGE; pageNumber++) {
                InventoryTracePage page = inventory.traceBatch(actor, entityId, source.skuId(), code, token,
                        pageNumber, 100);
                if (page.total() == 0) {
                    return new RootEvidence(false, false);
                }
                boolean found = page.entries().stream().anyMatch(entry -> sameIdentity(source, entry.line()));
                if (found) {
                    return new RootEvidence(true, truncated);
                }
                if (!page.hasNext()) {
                    return new RootEvidence(false, truncated
                            || page.completeness() == InventoryTraceCompleteness.INCOMPLETE);
                }
                if (pageNumber == MAX_PAGE) {
                    truncated = true;
                }
            }
        } catch (IllegalArgumentException exception) {
            return new RootEvidence(false, false);
        } catch (IllegalStateException exception) {
            return new RootEvidence(false, true);
        }
        return new RootEvidence(false, true);
    }

    private List<ProductionGenealogyLink> collectReachableLinks(Actor actor, long entityId,
                                                                 ProductionLotIdentity root, Instant asOf,
                                                                 long movementHighWatermark, BuildState state) {
        List<ReportCandidate> candidates = jdbc.query("SELECT output_report_id, work_order_id FROM "
                        + "workflow_output_report_link WHERE entity_id = ? AND created_at <= ? "
                        + "ORDER BY output_report_id LIMIT ?",
                (rs, row) -> new ReportCandidate(rs.getLong("output_report_id"), rs.getLong("work_order_id")),
                entityId, Timestamp.from(asOf), MAX_REPORTS + 1);
        if (candidates.size() > MAX_REPORTS) {
            state.incomplete = true;
            candidates = candidates.subList(0, MAX_REPORTS);
        }

        Set<ProductionGenealogyLink> allLinks = new LinkedHashSet<>();
        Map<Long, InventoryMovement> movements = new HashMap<>();
        Map<Long, ProductionRun> runs = new HashMap<>();
        Map<Long, WorkOrder> orders = new HashMap<>();
        Map<Long, CatalogSku> skus = new HashMap<>();
        for (ReportCandidate candidate : candidates) {
            if (allLinks.size() >= MAX_LINKS) {
                state.incomplete = true;
                break;
            }
            collectReportLinks(actor, entityId, candidate, asOf, movementHighWatermark, state, allLinks,
                    movements, runs, orders, skus);
        }

        Map<ProductionLotIdentity, List<ProductionGenealogyLink>> outgoing = new HashMap<>();
        allLinks.forEach(link -> outgoing.computeIfAbsent(genealogyKey(link.inputIdentity()),
                ignored -> new ArrayList<>()).add(link));
        outgoing.values().forEach(rows -> rows.sort(LINK_ORDER));
        Set<ProductionGenealogyLink> reachable = new LinkedHashSet<>();
        Set<ProductionLotIdentity> visited = new HashSet<>();
        ArrayDeque<ProductionLotIdentity> pending = new ArrayDeque<>();
        ProductionLotIdentity rootKey = genealogyKey(root);
        visited.add(rootKey);
        pending.add(rootKey);
        while (!pending.isEmpty() && reachable.size() < MAX_LINKS) {
            ProductionLotIdentity source = pending.removeFirst();
            for (ProductionGenealogyLink link : outgoing.getOrDefault(source, List.of())) {
                if (reachable.add(link)) {
                    if (link.outputIdentity().traceable()) {
                        ProductionLotIdentity outputKey = genealogyKey(link.outputIdentity());
                        if (visited.add(outputKey)) {
                            pending.addLast(outputKey);
                        }
                    } else {
                        state.untraceable = true;
                    }
                    if (reachable.size() == MAX_LINKS) {
                        state.incomplete = true;
                        break;
                    }
                }
            }
        }
        if (!pending.isEmpty()) {
            state.incomplete = true;
        }
        return reachable.stream().sorted(LINK_ORDER).toList();
    }

    private void collectReportLinks(Actor actor, long entityId, ReportCandidate candidate, Instant asOf,
                                    long movementHighWatermark, BuildState state,
                                    Set<ProductionGenealogyLink> links, Map<Long, InventoryMovement> movements,
                                    Map<Long, ProductionRun> runs, Map<Long, WorkOrder> orders,
                                    Map<Long, CatalogSku> skus) {
        try {
            OutputReport report = production.outputReport(actor, entityId, candidate.reportId());
            if (report.id() != candidate.reportId() || report.entityId() != entityId
                    || report.workOrderId() != candidate.workOrderId()) {
                state.incomplete = true;
                return;
            }
            if (report.recordedAt().isAfter(asOf)) {
                return;
            }
            WorkOrder order = orders.computeIfAbsent(report.workOrderId(), id -> workOrders.workOrder(actor,
                    entityId, id));
            if (order.entityId() != entityId || order.id() != report.workOrderId()) {
                state.incomplete = true;
                return;
            }
            List<PostedLine> postings = postedLines(actor, entityId, report, asOf, state);
            Map<Integer, List<PostedLine>> byOutputLine = new HashMap<>();
            postings.forEach(posting -> byOutputLine.computeIfAbsent(posting.outputLineNumber(),
                    ignored -> new ArrayList<>()).add(posting));
            Set<Integer> goodLineNumbers = new HashSet<>();
            for (OutputReportLine outputLine : report.lines()) {
                if (outputLine.disposition() != OutputDisposition.GOOD) {
                    continue;
                }
                goodLineNumbers.add(outputLine.lineNumber());
                List<PostedLine> outputPostings = byOutputLine.getOrDefault(outputLine.lineNumber(), List.of());
                if (outputPostings.isEmpty() || outputLine.inputAllocations().isEmpty()) {
                    state.incomplete = true;
                    continue;
                }
                if (outputPostings.size() > 1) {
                    state.incomplete = true;
                }
                for (PostedLine outputPosting : outputPostings) {
                    InventoryMovement outputMovement = movement(actor, entityId, outputPosting.movementId(),
                            movementHighWatermark, movements, state);
                    InventoryMovementLine outputMovementLine = line(outputMovement,
                            outputPosting.movementLineNumber(), state);
                    if (outputMovementLine == null || outputMovementLine.skuId() != outputLine.skuId()
                            || outputMovementLine.skuId() != outputPosting.skuId()
                            || outputMovementLine.quantity().compareTo(outputPosting.quantity()) != 0
                            || !Objects.equals(outputMovementLine.batchCode(), outputPosting.batchCode())
                            && outputPosting.batchCode() != null
                            || !Objects.equals(outputMovementLine.serialCode(), outputPosting.serialCode())) {
                        state.incomplete = true;
                        continue;
                    }
                    ProductionLotIdentity outputIdentity = identity(actor, entityId, outputMovementLine, skus);
                    for (OutputReportInputAllocation allocation : outputLine.inputAllocations()) {
                        ProductionRun run = run(actor, entityId, allocation.productionRunId(), runs, state);
                        if (run == null || run.workOrderId() != report.workOrderId()
                                || run.recordedAt().isAfter(asOf)) {
                            state.incomplete = true;
                            continue;
                        }
                        ProductionRunLine runLine = run.lines().stream()
                                .filter(candidateLine -> candidateLine.lineNumber()
                                        == allocation.productionRunLineNumber())
                                .findFirst().orElse(null);
                        if (runLine == null || runLine.movementId() != allocation.movementId()
                                || runLine.movementLineNumber() != allocation.movementLineNumber()
                                || allocation.quantity().compareTo(runLine.quantity()) > 0) {
                            state.incomplete = true;
                            continue;
                        }
                        InventoryMovement inputMovement = movement(actor, entityId, allocation.movementId(),
                                movementHighWatermark, movements, state);
                        InventoryMovementLine inputMovementLine = line(inputMovement,
                                allocation.movementLineNumber(), state);
                        if (inputMovementLine == null || !matchesRunLine(runLine, inputMovementLine)) {
                            state.incomplete = true;
                            continue;
                        }
                        if (run.recordedAt().isAfter(report.recordedAt())) {
                            state.incomplete = true;
                            continue;
                        }
                        ProductionLotIdentity inputIdentity = identity(actor, entityId, inputMovementLine, skus);
                        links.add(new ProductionGenealogyLink(entityId, report.workOrderId(), order.state(), run.id(),
                                run.sequenceNumber(), runLine.lineNumber(), report.id(), outputLine.lineNumber(),
                                allocation.movementId(), allocation.movementLineNumber(), inputIdentity,
                                allocation.quantity(), inputMovementLine.unitCode(), outputPosting.movementId(),
                                outputPosting.movementLineNumber(), outputIdentity, outputMovementLine.quantity(),
                                outputMovementLine.unitCode(), run.recordedAt(), report.recordedAt()));
                        if (links.size() > MAX_LINKS) {
                            state.incomplete = true;
                            return;
                        }
                    }
                }
            }
            if (byOutputLine.keySet().stream().anyMatch(lineNumber -> !goodLineNumbers.contains(lineNumber))) {
                state.incomplete = true;
            }
        } catch (IllegalArgumentException | IllegalStateException exception) {
            state.incomplete = true;
        }
    }

    private List<PostedLine> postedLines(Actor actor, long entityId, OutputReport report, Instant asOf,
                                         BuildState state) {
        List<PostedLine> lines = jdbc.query("SELECT p.report_request_fingerprint, p.inventory_movement_id, "
                        + "l.output_line_number, l.inventory_movement_line_number, l.sku_id, l.base_quantity, "
                        + "l.lot_code, l.serial_code FROM workflow_finished_output_posting p "
                        + "JOIN workflow_finished_output_posting_line l ON l.entity_id = p.entity_id "
                        + "AND l.output_event_id = p.output_event_id WHERE p.entity_id = ? AND p.output_event_id = ? "
                        + "AND p.created_at <= ? ORDER BY l.output_line_number, l.inventory_movement_line_number",
                (rs, row) -> new PostedLine(rs.getString("report_request_fingerprint"),
                        rs.getLong("inventory_movement_id"), rs.getInt("output_line_number"),
                        rs.getInt("inventory_movement_line_number"), rs.getLong("sku_id"),
                        rs.getBigDecimal("base_quantity"), rs.getString("lot_code"),
                        rs.getString("serial_code")), entityId, report.id(), Timestamp.from(asOf));
        if (!lines.isEmpty() && lines.stream().anyMatch(line -> !line.reportFingerprint()
                .equals(report.requestFingerprint()))) {
            state.incomplete = true;
            return List.of();
        }
        if (lines.isEmpty() && report.lines().stream().anyMatch(line -> line.disposition() == OutputDisposition.GOOD)) {
            state.incomplete = true;
        }
        return lines;
    }

    private InventoryMovement movement(Actor actor, long entityId, long movementId, long highWatermark,
                                       Map<Long, InventoryMovement> cache, BuildState state) {
        if (movementId > highWatermark) {
            state.incomplete = true;
            return null;
        }
        try {
            InventoryMovement movement = cache.computeIfAbsent(movementId,
                    id -> inventory.movement(actor, entityId, id));
            if (movement.entityId() != entityId || movement.id() != movementId
                    || !"POSTED".equals(movement.status())) {
                state.incomplete = true;
                return null;
            }
            return movement;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            state.incomplete = true;
            return null;
        }
    }

    private ProductionRun run(Actor actor, long entityId, long runId, Map<Long, ProductionRun> cache,
                              BuildState state) {
        try {
            ProductionRun run = cache.computeIfAbsent(runId, id -> production.productionRun(actor, entityId, id));
            if (run.entityId() != entityId || run.id() != runId) {
                state.incomplete = true;
                return null;
            }
            return run;
        } catch (IllegalArgumentException | IllegalStateException exception) {
            state.incomplete = true;
            return null;
        }
    }

    private void requireSku(Actor actor, long entityId, long skuId, TrackingPolicy expectedPolicy) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.id() != skuId || sku.entityId() != entityId || sku.trackingPolicy() != expectedPolicy) {
            throw new IllegalArgumentException("The requested tracking identity does not match the entity SKU.");
        }
    }

    private CatalogSku sku(Actor actor, long entityId, long skuId, Map<Long, CatalogSku> cache) {
        return cache.computeIfAbsent(skuId, id -> catalog.sku(actor, entityId, id));
    }

    private ProductionLotIdentity identity(Actor actor, long entityId, InventoryMovementLine line,
                                           Map<Long, CatalogSku> skus) {
        CatalogSku sku = sku(actor, entityId, line.skuId(), skus);
        if (sku.id() != line.skuId() || sku.entityId() != entityId) {
            throw new IllegalStateException("Inventory returned a movement line for a foreign Catalog SKU.");
        }
        return switch (sku.trackingPolicy()) {
            case LOT -> new ProductionLotIdentity(sku.id(), sku.trackingPolicy(), line.batchCode(), null);
            case SERIAL -> new ProductionLotIdentity(sku.id(), sku.trackingPolicy(), line.batchCode(),
                    line.serialCode());
            case BULK -> new ProductionLotIdentity(sku.id(), sku.trackingPolicy(), null, null);
        };
    }

    private static boolean sameIdentity(ProductionLotIdentity identity, InventoryMovementLine line) {
        if (identity.skuId() != line.skuId()) {
            return false;
        }
        return switch (identity.trackingPolicy()) {
            case LOT -> Objects.equals(identity.batchCode(), line.batchCode()) && line.serialCode() == null;
            case SERIAL -> Objects.equals(identity.serialCode(), line.serialCode())
                    && (identity.batchCode() == null || Objects.equals(identity.batchCode(), line.batchCode()));
            case BULK -> false;
        };
    }

    private static ProductionLotIdentity genealogyKey(ProductionLotIdentity identity) {
        if (identity.trackingPolicy() == TrackingPolicy.SERIAL) {
            return new ProductionLotIdentity(identity.skuId(), identity.trackingPolicy(), null, identity.serialCode());
        }
        return identity;
    }

    private static boolean matchesRunLine(ProductionRunLine runLine, InventoryMovementLine movementLine) {
        return runLine.skuId() == movementLine.skuId()
                && runLine.quantity().compareTo(movementLine.quantity()) == 0
                && runLine.unitCode().equals(movementLine.unitCode())
                && Objects.equals(runLine.batchCode(), movementLine.batchCode())
                && Objects.equals(runLine.serialCode(), movementLine.serialCode());
    }

    private static InventoryMovementLine line(InventoryMovement movement, int lineNumber, BuildState state) {
        if (movement == null) {
            return null;
        }
        InventoryMovementLine found = movement.lines().stream()
                .filter(candidate -> candidate.lineNumber() == lineNumber).findFirst().orElse(null);
        if (found == null) {
            state.incomplete = true;
        }
        return found;
    }

    private void persistSnapshot(Actor actor, long entityId, ProductionLotIdentity source, Instant asOf,
                                 Instant capturedAt, long movementHighWatermark, String token,
                                 ProductionGenealogyCompleteness completeness,
                                 List<ProductionGenealogyLink> links) {
        jdbc.update("INSERT INTO workflow_production_genealogy_snapshot (entity_id, snapshot_token, source_sku_id, "
                        + "source_tracking_policy, source_batch_code, source_serial_code, evidence_as_of, captured_at, "
                        + "inventory_movement_high_watermark, completeness, link_count, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, token, source.skuId(), source.trackingPolicy().name(), source.batchCode(),
                source.serialCode(), Timestamp.from(asOf), Timestamp.from(capturedAt), movementHighWatermark,
                completeness.name(), links.size(), actor.id());
        long snapshotId = jdbc.queryForObject("SELECT id FROM workflow_production_genealogy_snapshot "
                + "WHERE entity_id = ? AND snapshot_token = ?", Long.class, entityId, token);
        int index = 0;
        for (ProductionGenealogyLink link : links) {
            index++;
            insertLink(snapshotId, index, link);
        }
    }

    private void insertLink(long snapshotId, int linkNumber, ProductionGenealogyLink link) {
        jdbc.update("INSERT INTO workflow_production_genealogy_snapshot_link (entity_id, snapshot_id, link_number, "
                        + "work_order_id, work_order_state, production_run_id, production_run_sequence_number, "
                        + "production_run_line_number, output_report_id, output_line_number, input_movement_id, "
                        + "input_movement_line_number, input_sku_id, input_tracking_policy, input_batch_code, "
                        + "input_serial_code, input_quantity, input_unit_code, output_movement_id, "
                        + "output_movement_line_number, output_sku_id, output_tracking_policy, output_batch_code, "
                        + "output_serial_code, output_quantity, output_unit_code, production_run_recorded_at, "
                        + "report_recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                link.entityId(), snapshotId, linkNumber, link.workOrderId(), link.workOrderState().name(),
                link.productionRunId(), link.productionRunSequenceNumber(), link.productionRunLineNumber(),
                link.outputReportId(), link.outputLineNumber(), link.inputMovementId(),
                link.inputMovementLineNumber(), link.inputIdentity().skuId(), link.inputIdentity().trackingPolicy().name(),
                link.inputIdentity().batchCode(), link.inputIdentity().serialCode(), link.inputQuantity(),
                link.inputUnitCode(), link.outputMovementId(), link.outputMovementLineNumber(),
                link.outputIdentity().skuId(), link.outputIdentity().trackingPolicy().name(),
                link.outputIdentity().batchCode(), link.outputIdentity().serialCode(), link.outputQuantity(),
                link.outputUnitCode(), Timestamp.from(link.productionRunRecordedAt()),
                Timestamp.from(link.reportRecordedAt()));
    }

    private static ProductionGenealogyLink link(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ProductionGenealogyLink(rs.getLong("entity_id"), rs.getLong("work_order_id"),
                WorkOrderState.valueOf(rs.getString("work_order_state")),
                rs.getLong("production_run_id"), rs.getInt("production_run_sequence_number"),
                rs.getInt("production_run_line_number"), rs.getLong("output_report_id"),
                rs.getInt("output_line_number"), rs.getLong("input_movement_id"),
                rs.getInt("input_movement_line_number"), new ProductionLotIdentity(rs.getLong("input_sku_id"),
                        TrackingPolicy.valueOf(rs.getString("input_tracking_policy")),
                        rs.getString("input_batch_code"), rs.getString("input_serial_code")),
                rs.getBigDecimal("input_quantity"), rs.getString("input_unit_code"),
                rs.getLong("output_movement_id"), rs.getInt("output_movement_line_number"),
                new ProductionLotIdentity(rs.getLong("output_sku_id"),
                        TrackingPolicy.valueOf(rs.getString("output_tracking_policy")),
                        rs.getString("output_batch_code"), rs.getString("output_serial_code")),
                rs.getBigDecimal("output_quantity"), rs.getString("output_unit_code"),
                rs.getTimestamp("production_run_recorded_at").toInstant(),
                rs.getTimestamp("report_recorded_at").toInstant());
    }

    private record RootEvidence(boolean found, boolean incomplete) {}
    private record ReportCandidate(long reportId, long workOrderId) {}
    private record PostedLine(String reportFingerprint, long movementId, int outputLineNumber,
                              int movementLineNumber, long skuId, java.math.BigDecimal quantity,
                              String batchCode, String serialCode) {}
    private record SnapshotRow(long id, Instant asOf, ProductionLotIdentity source, Instant capturedAt,
                               ProductionGenealogyCompleteness completeness, long total) {}

    private static final class BuildState {
        private boolean incomplete;
        private boolean untraceable;
        private ProductionGenealogyCompleteness completeness = ProductionGenealogyCompleteness.COMPLETE;

        private ProductionGenealogyCompleteness result(List<ProductionGenealogyLink> links) {
            if (completeness == ProductionGenealogyCompleteness.UNAVAILABLE) {
                return completeness;
            }
            if (incomplete) {
                return ProductionGenealogyCompleteness.INCOMPLETE;
            }
            if (untraceable || links.stream().anyMatch(link -> !link.outputIdentity().traceable())) {
                return ProductionGenealogyCompleteness.UNTRACEABLE;
            }
            return ProductionGenealogyCompleteness.COMPLETE;
        }
    }
}