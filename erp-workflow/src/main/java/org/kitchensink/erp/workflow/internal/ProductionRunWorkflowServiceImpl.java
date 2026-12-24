// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.manufacturing.api.ComponentIssueRunRequest;
import org.kitchensink.erp.manufacturing.api.ComponentIssueSelection;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderMaterial;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ProductionIssueCommand;
import org.kitchensink.erp.workflow.api.ProductionIssueLine;
import org.kitchensink.erp.workflow.api.ProductionRunWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues work-order components through Inventory, records the run through Manufacturing, then persists and links
 * Workflow source events in one transaction. Inventory replays an identical {@code (entity, reference)} issue and
 * Manufacturing replays an identical {@code (entity, requestKey)} run, so an exact retry reuses the same links.
 */
public class ProductionRunWorkflowServiceImpl implements ProductionRunWorkflowService {
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Z0-9][A-Z0-9-]{0,11}");
    /** Manufacturing derives the bin ordinal suffix as 1–99, which keeps references within Inventory's 20 characters. */
    private static final int MAX_BINS = 99;
    /** Inventory accepts at most one hundred lines per issue movement. */
    private static final int MAX_LINES_PER_BIN = 100;
    private static final String MEMO_PREFIX = "Work-order material line ";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final InventoryService inventory;
    private final WorkOrderService workOrders;
    private final WorkOrderProductionService production;
    private final JdbcInventoryWipSourceVerifier wipSources;
    private final JdbcProductionWipAccountingPostingService postings;

    /**
     * Creates the coordinator.
     *
     * @param jdbc shared transaction-aware JDBC access for the legal-entity lock
     * @param platform entity authorization
     * @param inventory owner of stock and issue movements
     * @param workOrders read access to the frozen work-order materials
     * @param production owner of production runs and their verification
     * @param wipSources Workflow-owned source events and Inventory provenance verifier
     * @param postings Workflow-owned Accounting postings for Inventory issue movements
     */
    public ProductionRunWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform, InventoryService inventory,
                                            WorkOrderService workOrders, WorkOrderProductionService production,
                                            JdbcInventoryWipSourceVerifier wipSources,
                                            JdbcProductionWipAccountingPostingService postings) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.inventory = Objects.requireNonNull(inventory);
        this.workOrders = Objects.requireNonNull(workOrders);
        this.production = Objects.requireNonNull(production);
        this.wipSources = Objects.requireNonNull(wipSources);
        this.postings = Objects.requireNonNull(postings);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public ProductionRun issueComponents(Actor actor, long entityId, long workOrderId,
                                         ProductionIssueCommand command) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators can issue production components.");
        }
        requirePositive(entityId, "Legal entity");
        requirePositive(workOrderId, "Work order");
        Objects.requireNonNull(command, "command");
        String key = requestKey(command.requestKey());
        Map<Long, List<ProductionIssueLine>> linesByBin = linesByBin(command.lines());
        platform.legalEntity(actor, entityId);
        // 1. The shared entity lock serializes every production command and Inventory write for the entity.
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);

        // 2. Advisory read; Manufacturing re-checks state under its work-order row lock in step 4.
        WorkOrder workOrder = workOrders.workOrder(actor, entityId, workOrderId);
        if (workOrder.state() != WorkOrderState.RELEASED && workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalArgumentException("Only a released or in-progress work order can issue components.");
        }
        Map<Integer, WorkOrderMaterial> materials = new HashMap<>();
        for (WorkOrderMaterial material : workOrder.materials()) {
            materials.put(material.lineNumber(), material);
        }
        for (ProductionIssueLine line : command.lines()) {
            if (!materials.containsKey(line.materialLineNumber())) {
                throw new IllegalArgumentException("Issue line references an unknown work-order material line.");
            }
        }

        // 3. One Inventory issue per bin, in ascending bin-ID order, with the deterministic run reference.
        List<ComponentIssueSelection> selections = new ArrayList<>();
        List<InventoryMovement> movements = new ArrayList<>();
        Set<Long> movementIds = new HashSet<>();
        int ordinal = 0;
        for (Map.Entry<Long, List<ProductionIssueLine>> bin : linesByBin.entrySet()) {
            String reference = "MFGI-" + key + "-" + ++ordinal;
            // Inventory's exact-retry check includes the description, so it derives only from stable request data.
            String description = "Production component issue " + key + " bin " + ordinal + " for work order "
                    + workOrderId;
            List<StockItemRequest> items = bin.getValue().stream().map(line -> {
                WorkOrderMaterial material = materials.get(line.materialLineNumber());
                return new StockItemRequest(material.component().skuId(), line.quantity(),
                        material.component().unitCode(), null, line.lotCode(), null, line.serialNumbers(),
                        MEMO_PREFIX + line.materialLineNumber());
            }).toList();
            InventoryMovement movement = inventory.issue(actor, entityId, reference, bin.getKey(),
                    command.issueDate(), description, items);
            movements.add(movement);
            selections.addAll(selections(entityId, reference, bin.getKey(), command.issueDate(), bin.getValue(),
                    materials, movement));
            movementIds.add(movement.id());
        }

        Set<Long> selectedMovements = new HashSet<>();
        selections.forEach(selection -> selectedMovements.add(selection.issueMovementId()));
        if (movementIds.size() != linesByBin.size() || !selectedMovements.equals(movementIds)) {
            throw new IllegalStateException("Every created Inventory issue movement must be represented exactly once.");
        }

        // 4. Manufacturing locks the work-order row, verifies every movement through the evidence port and records.
        ProductionRun run = production.recordComponentIssueRun(actor, entityId, workOrderId,
                new ComponentIssueRunRequest(key, command.issueDate(), selections));
        if (run.entityId() != entityId || run.workOrderId() != workOrderId || !run.requestKey().equals(key)
                || !run.issueDate().equals(command.issueDate()) || run.lines().size() != selections.size()) {
            throw new IllegalStateException("Manufacturing returned a production run that does not match the issue.");
        }
        List<ProductionRunLine> sourceLines = sourceLines(run, selections);
        wipSources.recordSourceEvents(actor, entityId, workOrderId, run.id(), sourceLines);
        for (ProductionRunLine line : sourceLines) {
            inventory.establishWipSourceLink(actor, entityId, line.movementId(), line.movementLineNumber());
        }
        for (InventoryMovement movement : movements) {
            postings.postMaterialMovement(actor, entityId, workOrderId, run.id(), movement);
        }
        return run;
    }

    /** Orders source lines by Inventory key and verifies each run line maps to one requested issue selection. */
    private static List<ProductionRunLine> sourceLines(ProductionRun run, List<ComponentIssueSelection> selections) {
        Map<SourceLineKey, Integer> expected = new HashMap<>();
        for (ComponentIssueSelection selection : selections) {
            SourceLineKey key = new SourceLineKey(selection.issueMovementId(), selection.issueMovementLineNumber());
            if (expected.putIfAbsent(key, selection.materialLineNumber()) != null) {
                throw new IllegalStateException("An Inventory issue line was selected more than once.");
            }
        }
        List<ProductionRunLine> lines = run.lines().stream()
                .sorted(Comparator.comparingLong(ProductionRunLine::movementId)
                        .thenComparingInt(ProductionRunLine::movementLineNumber)).toList();
        for (ProductionRunLine line : lines) {
            Integer materialLineNumber = expected.remove(new SourceLineKey(line.movementId(),
                    line.movementLineNumber()));
            if (materialLineNumber == null || materialLineNumber != line.materialLineNumber()) {
                throw new IllegalStateException("Manufacturing returned a production line with different source mapping.");
            }
        }
        if (!expected.isEmpty()) {
            throw new IllegalStateException("Manufacturing omitted one or more requested Inventory issue lines.");
        }
        return lines;
    }

    /**
     * Maps every created movement line to exactly one material line, using the per-item memo Inventory copies to
     * each FIFO split, and requires each material line's issued total in this bin to equal its requested total.
     */
    private static List<ComponentIssueSelection> selections(long entityId, String reference, long binId,
                                                            LocalDate issueDate,
                                                            List<ProductionIssueLine> requested,
                                                            Map<Integer, WorkOrderMaterial> materials,
                                                            InventoryMovement movement) {
        if (movement == null || movement.entityId() != entityId || !reference.equals(movement.reference())
                || !"ISSUE".equals(movement.sourceType()) || !issueDate.equals(movement.movementDate())
                || movement.lines().isEmpty()) {
            throw new IllegalStateException("Inventory returned an issue movement that does not match " + reference + ".");
        }
        Map<String, Integer> materialByMemo = new HashMap<>();
        Map<Integer, BigDecimal> expected = new LinkedHashMap<>();
        for (ProductionIssueLine line : requested) {
            materialByMemo.put(MEMO_PREFIX + line.materialLineNumber(), line.materialLineNumber());
            expected.merge(line.materialLineNumber(), line.quantity(), BigDecimal::add);
        }
        Map<Integer, BigDecimal> issued = new HashMap<>();
        List<ComponentIssueSelection> selections = new ArrayList<>();
        for (InventoryMovementLine line : movement.lines()) {
            Integer materialLine = materialByMemo.get(line.memo());
            if (materialLine == null || !Objects.equals(line.fromBinId(), binId) || line.toBinId() != null
                    || line.skuId() != materials.get(materialLine).component().skuId()) {
                throw new IllegalStateException("Inventory issue line " + line.lineNumber() + " of " + reference
                        + " cannot be matched to a requested material line.");
            }
            issued.merge(materialLine, line.quantity(), BigDecimal::add);
            selections.add(new ComponentIssueSelection(materialLine, movement.id(), line.lineNumber()));
        }
        for (Map.Entry<Integer, BigDecimal> entry : expected.entrySet()) {
            BigDecimal actual = issued.get(entry.getKey());
            if (actual == null || actual.compareTo(entry.getValue()) != 0) {
                throw new IllegalStateException("Inventory issued a different quantity for material line "
                        + entry.getKey() + " in " + reference + ".");
            }
        }
        return selections;
    }

    /** Validates every line and groups them by bin in ascending bin-ID order, before any participant call. */
    private static Map<Long, List<ProductionIssueLine>> linesByBin(List<ProductionIssueLine> lines) {
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("A production issue needs at least one line.");
        }
        Map<Long, List<ProductionIssueLine>> byBin = new TreeMap<>();
        for (ProductionIssueLine line : lines) {
            if (line == null) {
                throw new IllegalArgumentException("Production issue lines cannot be null.");
            }
            requirePositive(line.materialLineNumber(), "Material line");
            requirePositive(line.binId(), "Bin");
            if (line.quantity().signum() <= 0) {
                throw new IllegalArgumentException("Issue quantity must be positive.");
            }
            byBin.computeIfAbsent(line.binId(), ignored -> new ArrayList<>()).add(line);
        }
        if (byBin.size() > MAX_BINS) {
            throw new IllegalArgumentException("A production run cannot issue from more than " + MAX_BINS + " bins.");
        }
        if (byBin.values().stream().anyMatch(binLines -> binLines.size() > MAX_LINES_PER_BIN)) {
            throw new IllegalArgumentException("A production run allows at most " + MAX_LINES_PER_BIN
                    + " lines per bin.");
        }
        return byBin;
    }

    /** Trims and upper-cases the key once, as Inventory does for references, then enforces Manufacturing's form. */
    private static String requestKey(String value) {
        String key = value.strip().toUpperCase(Locale.ROOT);
        if (!REQUEST_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException(
                    "Request key must be 1–12 characters of A–Z, 0–9 or '-', starting with a letter or digit.");
        }
        return key;
    }

    private static void requirePositive(long value, String label) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private record SourceLineKey(long movementId, int lineNumber) {}
}
