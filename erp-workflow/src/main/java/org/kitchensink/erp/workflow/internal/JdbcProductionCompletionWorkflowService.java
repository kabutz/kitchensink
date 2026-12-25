// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputMaterialDispositionEvidence;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocation;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.ProductionRunPage;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.ProductionCompletionRequest;
import org.kitchensink.erp.workflow.api.ProductionCompletionResult;
import org.kitchensink.erp.workflow.api.ProductionCompletionWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Reconciles immutable Workflow, Manufacturing and Inventory evidence before completing a work order. */
public final class JdbcProductionCompletionWorkflowService implements ProductionCompletionWorkflowService {
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private static final String MATERIAL = "MFG-WIP-MATERIAL";
    private static final String LABOR = "MFG-WIP-LABOR";
    private static final String OVERHEAD = "MFG-WIP-OVERHEAD";
    private static final String OUTPUT = "MFG-WIP-OUTPUT";
    private static final int RUN_PAGE_SIZE = 100;
    private static final int MAX_RUN_PAGES = 100;
    private static final int MAX_REPORTS = 10_000;
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,19}");
    private static final Comparator<SourceLineKey> SOURCE_ORDER = Comparator.comparingLong(SourceLineKey::movementId)
            .thenComparingInt(SourceLineKey::lineNumber);

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final WorkOrderService workOrders;
    private final WorkOrderProductionService production;
    private final InventoryService inventory;
    private final JdbcInventoryWipSourceVerifier wipSources;

    /** Creates the Workflow-owned cross-module terminal-close coordinator.
     * @param jdbc transaction-aware access to Workflow-owned source, report, return and close records
     * @param platform entity authorization, serialization boundary and audit trail
     * @param workOrders owner of current work-order lifecycle state
     * @param production owner of immutable runs, reports, operation allocations and completion
     * @param inventory owner of physical WIP movement and disposition evidence
     * @param wipSources Workflow owner of source, output-allocation and return links
     */
    public JdbcProductionCompletionWorkflowService(JdbcTemplate jdbc, PlatformService platform,
            WorkOrderService workOrders, WorkOrderProductionService production, InventoryService inventory,
            JdbcInventoryWipSourceVerifier wipSources) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.workOrders = Objects.requireNonNull(workOrders);
        this.production = Objects.requireNonNull(production);
        this.inventory = Objects.requireNonNull(inventory);
        this.wipSources = Objects.requireNonNull(wipSources);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public ProductionCompletionResult completeWorkOrder(Actor actor, long entityId, long workOrderId,
                                                         ProductionCompletionRequest request) {
        requireAdministrator(actor);
        if (entityId < 1 || workOrderId < 1) {
            throw new IllegalArgumentException("Positive entity and work-order identifiers are required.");
        }
        String requestKey = canonicalRequestKey(Objects.requireNonNull(request, "request").requestKey());
        String requestHash = fingerprint(entityId, workOrderId);
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        SavedCompletion saved = savedCompletion(entityId, requestKey);
        if (saved != null) {
            if (!saved.requestHash().equals(requestHash) || saved.workOrderId() != workOrderId) {
                throw new IllegalArgumentException("Production completion key already belongs to another request.");
            }
            WorkOrder completed = workOrders.workOrder(actor, entityId, workOrderId);
            if (completed.state() != WorkOrderState.COMPLETED) {
                throw new IllegalStateException("Persisted Workflow completion has no completed Manufacturing order.");
            }
            return saved.result(completed);
        }
        if (count("SELECT COUNT(*) FROM workflow_production_completion WHERE entity_id = ? AND work_order_id = ?",
                entityId, workOrderId) != 0) {
            throw new IllegalArgumentException("Work order already has a completion result under another key.");
        }

        WorkOrder workOrder = workOrders.workOrder(actor, entityId, workOrderId);
        if (workOrder.entityId() != entityId || workOrder.id() != workOrderId
                || workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalStateException("Only an in-progress work order can be completed through Workflow.");
        }
        if (workOrder.operations().isEmpty()) {
            throw new IllegalStateException("A routed work order is required for Workflow completion.");
        }

        Reconciliation reconciliation = reconcile(actor, entityId, workOrder);
        WorkOrder completed = production.complete(actor, entityId, workOrderId);
        if (completed.state() != WorkOrderState.COMPLETED || completed.id() != workOrderId) {
            throw new IllegalStateException("Manufacturing did not complete the reconciled work order.");
        }
        Instant completedAt = completed.history().getLast().occurredAt();
        persistCompletion(actor, entityId, workOrderId, requestKey, requestHash, completedAt, reconciliation);
        platform.recordAuditEvent(actor, "Workflow completed production work order " + workOrder.reference()
                + " with reconciled final WIP " + reconciliation.finalWipCost() + ".");
        return savedCompletion(entityId, requestKey).result(completed);
    }

    private Reconciliation reconcile(Actor actor, long entityId, WorkOrder workOrder) {
        List<ProductionRun> runs = productionRuns(actor, entityId, workOrder.id());
        if (runs.isEmpty()) {
            throw new IllegalStateException("A work order without verified production runs cannot be completed.");
        }
        Map<Long, ProductionRun> runsById = new HashMap<>();
        Map<SourceLineKey, SourceLine> sourceLines = new LinkedHashMap<>();
        for (ProductionRun run : runs) {
            if (run.entityId() != entityId || run.workOrderId() != workOrder.id()
                    || runsById.putIfAbsent(run.id(), run) != null) {
                throw new IllegalStateException("Manufacturing returned duplicate or foreign production-run evidence.");
            }
        }
        for (JdbcInventoryWipSourceVerifier.WipSourceEvent source :
                wipSources.sourceEvents(entityId, workOrder.id())) {
            SourceLineKey key = new SourceLineKey(source.issueMovementId(), source.issueLineNumber());
            if (source.entityId() != entityId || source.workOrderId() != workOrder.id()
                    || sourceLines.containsKey(key)) {
                throw new IllegalStateException("Workflow returned duplicate or foreign WIP source links.");
            }
            ProductionRun run = runsById.get(source.productionRunId());
            ProductionRunLine runLine = run == null ? null : run.lines().stream()
                    .filter(line -> line.materialLineNumber() == source.materialLineNumber()
                            && line.movementId() == source.issueMovementId()
                            && line.movementLineNumber() == source.issueLineNumber())
                    .findFirst().orElse(null);
            if (runLine == null) {
                throw new IllegalStateException("Workflow WIP source does not match an immutable Manufacturing run line.");
            }
            sourceLines.put(key, loadSourceLine(actor, entityId, source, runLine));
        }
        int runLineCount = runs.stream().mapToInt(run -> run.lines().size()).sum();
        if (sourceLines.isEmpty() || sourceLines.size() != runLineCount) {
            throw new IllegalStateException("Workflow WIP links do not cover every verified production-run line.");
        }
        sourceLines.entrySet().stream().sorted(Map.Entry.comparingByKey(SOURCE_ORDER)).forEach(entry -> {
            List<InventoryWipDispositionEvent> events = inventory.lockWipDispositionSourceLine(actor, entityId,
                    entry.getKey().movementId(), entry.getKey().lineNumber());
            entry.setValue(entry.getValue().withEvents(events));
        });

        List<ReportLink> reportLinks = reportLinks(entityId, workOrder.id());
        if (reportLinks.isEmpty()) {
            throw new IllegalStateException("A work order needs at least one consumed output report before completion.");
        }
        if (reportLinks.size() > MAX_REPORTS) {
            throw new IllegalStateException("Output-report evidence exceeds the supported completion bound.");
        }
        List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> outputEvents =
                wipSources.outputAllocationEvents(entityId, workOrder.id());
        List<JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent> returnEvents =
                wipSources.wipMaterialReturnEvents(entityId, workOrder.id());
        List<ProductionCostAllocation> allocations = production.costAllocations(actor, entityId, workOrder.id());

        MutableTotals totals = new MutableTotals();
        verifyReports(actor, entityId, workOrder, reportLinks, outputEvents, sourceLines, allocations, totals);
        verifyReturns(actor, entityId, workOrder.id(), returnEvents, sourceLines, totals);
        verifySourceDispositionStreams(entityId, outputEvents, returnEvents, sourceLines, totals);

        BigDecimal finalWip = money(totals.residualMaterial.add(totals.pendingRework)
                .add(totals.residualOperation), "Final work in progress");
        BigDecimal ledgerWip = workOrderWipBalance(entityId, workOrder.id());
        if (ledgerWip.compareTo(finalWip) != 0) {
            throw new IllegalStateException("Workflow's final WIP evidence does not reconcile to its posted balance.");
        }
        BigDecimal expectedWip = money(totals.sourceMaterial.add(totals.operationCost)
                .subtract(totals.returnMaterialCost)
                .subtract(totals.goodOutput).subtract(totals.scrapOutput), "Expected final work in progress");
        if (expectedWip.compareTo(finalWip) != 0) {
            throw new IllegalStateException("Production source costs do not reconcile across output, returns and WIP.");
        }
        return totals.toReconciliation(runs.size(), reportLinks.size(), finalWip);
    }

    private SourceLine loadSourceLine(Actor actor, long entityId,
                                      JdbcInventoryWipSourceVerifier.WipSourceEvent source,
                                      ProductionRunLine runLine) {
        InventoryMovement movement = inventory.movement(actor, entityId, source.issueMovementId());
        InventoryMovementLine movementLine = movement.lines().stream()
                .filter(line -> line.lineNumber() == source.issueLineNumber()).findFirst().orElse(null);
        if (movement.entityId() != entityId || movement.id() != source.issueMovementId()
                || !"POSTED".equals(movement.status()) || movementLine == null
                || movementLine.skuId() != runLine.skuId()
                || !movementLine.unitCode().equals(runLine.unitCode())
                || movementLine.quantity().compareTo(runLine.quantity()) != 0
                || movementLine.extendedCost().compareTo(runLine.extendedCost()) != 0
                || !Objects.equals(movementLine.fromBinId(), runLine.fromBinId())) {
            throw new IllegalStateException("Manufacturing source-line snapshot differs from its Inventory movement.");
        }
        return new SourceLine(source, movementLine, List.of());
    }

    private List<ProductionRun> productionRuns(Actor actor, long entityId, long workOrderId) {
        List<ProductionRun> runs = new ArrayList<>();
        for (int pageNumber = 0; pageNumber < MAX_RUN_PAGES; pageNumber++) {
            ProductionRunPage page = production.searchProductionRuns(actor, entityId, workOrderId,
                    pageNumber, RUN_PAGE_SIZE);
            if (page.page() != pageNumber || page.size() != RUN_PAGE_SIZE) {
                throw new IllegalStateException("Manufacturing returned an inconsistent production-run page.");
            }
            runs.addAll(page.entries());
            if (runs.size() > MAX_RUN_PAGES * RUN_PAGE_SIZE) {
                throw new IllegalStateException("Production-run evidence exceeds the supported completion bound.");
            }
            if (!page.hasNext()) {
                return List.copyOf(runs);
            }
        }
        throw new IllegalStateException("Production-run evidence exceeds the supported completion page count.");
    }

    private List<ReportLink> reportLinks(long entityId, long workOrderId) {
        return jdbc.query("SELECT request_key, report_request_fingerprint, output_report_id "
                        + "FROM workflow_output_report_link WHERE entity_id = ? AND work_order_id = ? "
                        + "ORDER BY output_report_id LIMIT ?",
                (rs, row) -> new ReportLink(rs.getString("request_key"),
                        rs.getString("report_request_fingerprint"), rs.getLong("output_report_id")),
                entityId, workOrderId, MAX_REPORTS + 1);
    }

    private void verifyReports(Actor actor, long entityId, WorkOrder workOrder, List<ReportLink> reportLinks,
            List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> outputEvents,
            Map<SourceLineKey, SourceLine> sourceLines, List<ProductionCostAllocation> allocations,
            MutableTotals totals) {
        Map<Long, ProductionCostAllocation> allocationsById = new HashMap<>();
        for (ProductionCostAllocation allocation : allocations) {
            if (allocation.entityId() != entityId || allocation.workOrderId() != workOrder.id()
                    || allocationsById.putIfAbsent(allocation.allocationId(), allocation) != null) {
                throw new IllegalStateException("Manufacturing returned duplicate or foreign operation-cost evidence.");
            }
        }
        Map<String, List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent>> eventsByReport = new HashMap<>();
        for (var event : outputEvents) {
            if (event.entityId() != entityId) {
                throw new IllegalStateException("Workflow returned a foreign output-allocation event.");
            }
            eventsByReport.computeIfAbsent(event.reportRequestKey(), ignored -> new ArrayList<>()).add(event);
        }

        Set<Long> consumedOutputEvents = new HashSet<>();
        Set<Long> consumedAllocations = new HashSet<>();
        for (ReportLink link : reportLinks) {
            OutputReport report = production.outputReport(actor, entityId, link.outputReportId());
            if (report.entityId() != entityId || report.workOrderId() != workOrder.id()
                    || !report.requestKey().equals(link.requestKey())
                    || !report.requestFingerprint().equals(link.requestFingerprint())
                    || report.id() != link.outputReportId()) {
                throw new IllegalStateException("Workflow output link differs from its immutable Manufacturing report.");
            }
            List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> reportEvents =
                    eventsByReport.getOrDefault(link.requestKey(), List.of());
            Map<ReportAllocationKey, JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> reportEventsByLine =
                    new HashMap<>();
            for (var event : reportEvents) {
                if (!event.reportRequestFingerprint().equals(report.requestFingerprint())
                        || reportEventsByLine.putIfAbsent(new ReportAllocationKey(event.outputLineNumber(),
                                event.productionRunId(), event.productionRunLineNumber()), event) != null) {
                    throw new IllegalStateException("Workflow report allocation evidence is duplicated or inconsistent.");
                }
            }

            Map<Long, BigDecimal> operationShares = new HashMap<>();
            BigDecimal goodValue = ZERO;
            BigDecimal scrapValue = ZERO;
            BigDecimal residualOperation = ZERO;
            for (OutputReportLine line : report.lines()) {
                BigDecimal materialValue = verifyReportLine(line, reportEventsByLine, sourceLines,
                        consumedOutputEvents);
                BigDecimal operationValue = ZERO;
                for (var share : line.operationCostShares()) {
                    operationValue = operationValue.add(share.amount());
                    operationShares.merge(share.allocationId(), share.amount(), BigDecimal::add);
                }
                BigDecimal lineValue = money(materialValue.add(operationValue), "Output disposition value");
                switch (line.disposition()) {
                    case GOOD -> {
                        if (line.acceptedValue().isEmpty()
                                || line.acceptedValue().orElseThrow().amount().compareTo(lineValue) != 0) {
                            throw new IllegalStateException("Good output value differs from verified source costs.");
                        }
                        goodValue = goodValue.add(lineValue);
                    }
                    case SCRAP -> {
                        scrapValue = scrapValue.add(lineValue);
                    }
                    case REWORK -> {
                        totals.pendingRework = totals.pendingRework.add(lineValue);
                    }
                }
            }
            for (var share : report.residualWipOperationCostShares()) {
                operationShares.merge(share.allocationId(), share.amount(), BigDecimal::add);
                residualOperation = residualOperation.add(share.amount());
            }
            Set<Long> reportAllocationIds = new HashSet<>(report.operationAllocationIds());
            for (long allocationId : report.operationAllocationIds()) {
                ProductionCostAllocation allocation = allocationsById.get(allocationId);
                if (allocation == null || allocation.reversed()
                        || !allocation.workflowReference().equals(Optional.of("OUTPUT-REPORT-" + report.id()))
                        || allocation.postedAt().isEmpty() || !consumedAllocations.add(allocationId)
                        || operationShares.get(allocationId) == null
                        || operationShares.get(allocationId).compareTo(allocation.amount()) != 0) {
                    throw new IllegalStateException("Output report does not consume each active operation allocation exactly.");
                }
                totals.operationCost = totals.operationCost.add(allocation.amount());
            }
            if (!operationShares.keySet().equals(reportAllocationIds)) {
                throw new IllegalStateException("Output report operation shares differ from its allocation links.");
            }
            totals.residualOperation = totals.residualOperation.add(residualOperation);
            BigDecimal reportGood = money(goodValue, "Good output value");
            BigDecimal reportScrap = money(scrapValue, "Scrap output value");
            totals.goodOutput = totals.goodOutput.add(reportGood);
            totals.scrapOutput = totals.scrapOutput.add(reportScrap);
        }
        if (consumedOutputEvents.size() != outputEvents.size()) {
            throw new IllegalStateException("Workflow contains an output allocation without a linked report line.");
        }
        for (ProductionCostAllocation allocation : allocations) {
            if (!allocation.reversed() && !consumedAllocations.contains(allocation.allocationId())) {
                throw new IllegalStateException("Every active operation allocation must be consumed by an output report.");
            }
            if (allocation.reversed() && (allocation.workflowReference().isPresent()
                    || consumedAllocations.contains(allocation.allocationId()))) {
                throw new IllegalStateException("A reversed operation allocation cannot be consumed by output.");
            }
        }
    }

    private BigDecimal verifyReportLine(OutputReportLine line,
            Map<ReportAllocationKey, JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> eventsByLine,
            Map<SourceLineKey, SourceLine> sourceLines, Set<Long> consumedOutputEvents) {
        Map<Long, OutputMaterialDispositionEvidence> evidenceByEvent = new HashMap<>();
        for (OutputMaterialDispositionEvidence evidence : line.materialDispositionEvidence()) {
            if (evidenceByEvent.putIfAbsent(evidence.workflowEventId(), evidence) != null) {
                throw new IllegalStateException("Output line repeats a Workflow material-disposition event.");
            }
        }
        BigDecimal materialValue = ZERO;
        for (OutputReportInputAllocation allocation : line.inputAllocations()) {
            ReportAllocationKey key = new ReportAllocationKey(line.lineNumber(), allocation.productionRunId(),
                    allocation.productionRunLineNumber());
            var event = eventsByLine.get(key);
            if (event == null || event.disposition() != line.disposition()
                    || event.issueMovementId() != allocation.movementId()
                    || event.issueLineNumber() != allocation.movementLineNumber()
                    || event.baseQuantity().compareTo(allocation.quantity()) != 0
                    || !consumedOutputEvents.add(event.workflowEventId())) {
                throw new IllegalStateException("Manufacturing output input differs from Workflow's source allocation.");
            }
            SourceLine source = sourceLines.get(new SourceLineKey(event.issueMovementId(), event.issueLineNumber()));
            if (source == null || source.workflowSource().id() != event.sourceWorkflowEventId()
                    || source.workflowSource().productionRunId() != event.productionRunId()) {
                throw new IllegalStateException("Output allocation does not match its original Workflow source.");
            }
            OutputMaterialDispositionEvidence evidence = evidenceByEvent.remove(event.workflowEventId());
            if (evidence == null || evidence.issueMovementId() != event.issueMovementId()
                    || evidence.issueLineNumber() != event.issueLineNumber()
                    || evidence.quantity().compareTo(event.baseQuantity()) != 0
                    || !evidence.requestHash().equals(event.requestHash())
                    || evidence.inventorySequence().isEmpty() || evidence.allocatedSourceCost().isEmpty()) {
                throw new IllegalStateException("Manufacturing output lacks complete Inventory source-cost evidence.");
            }
            InventoryWipDispositionEvent inventoryEvent = sourceEvent(source, event.workflowEventId());
            if (inventoryEvent.kind() != InventoryWipDispositionKind.PRODUCTION
                    || inventoryEvent.outcome() != InventoryWipDispositionOutcome.ALLOCATED
                    || inventoryEvent.sequence() != evidence.inventorySequence().orElseThrow()
                    || inventoryEvent.allocatedSourceCost().compareTo(evidence.allocatedSourceCost().orElseThrow()) != 0
                    || !inventoryEvent.requestHash().equals(event.requestHash())) {
                throw new IllegalStateException("Manufacturing and Inventory source-cost evidence disagree.");
            }
            materialValue = materialValue.add(inventoryEvent.allocatedSourceCost());
        }
        if (!evidenceByEvent.isEmpty()) {
            throw new IllegalStateException("Manufacturing output contains a material event without its input allocation.");
        }
        return money(materialValue, "Output-line material cost");
    }

    private void verifyReturns(Actor actor, long entityId, long workOrderId,
            List<JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent> returnEvents,
            Map<SourceLineKey, SourceLine> sourceLines, MutableTotals totals) {
        Set<Long> returnEventIds = new HashSet<>();
        for (var workflowEvent : returnEvents) {
            var request = workflowEvent.request();
            SourceLine source = sourceLines.get(new SourceLineKey(request.issueMovementId(), request.issueLineNumber()));
            if (workflowEvent.entityId() != entityId || workflowEvent.workOrderId() != workOrderId
                    || source == null || workflowEvent.sourceWorkflowEventId() != source.workflowSource().id()
                    || !returnEventIds.add(workflowEvent.workflowEventId())) {
                throw new IllegalStateException("Workflow return event does not match its original work-order source.");
            }
            InventoryWipDispositionEvent disposition = sourceEvent(source, workflowEvent.workflowEventId());
            InventoryWipDispositionOutcome expectedOutcome = request.restockable()
                    ? InventoryWipDispositionOutcome.RESTOCKED : InventoryWipDispositionOutcome.SCRAPPED;
            if (disposition.kind() != InventoryWipDispositionKind.RETURN || disposition.outcome() != expectedOutcome
                    || !disposition.requestHash().equals(workflowEvent.requestHash())
                    || disposition.quantity().compareTo(request.baseQuantity()) != 0 || disposition.movementId() == null) {
                throw new IllegalStateException("Workflow return does not match its physical Inventory disposition.");
            }
            InventoryMovement returnMovement = inventory.movement(actor, entityId, disposition.movementId());
            verifyReturnMovement(source, returnMovement, disposition);
            totals.returnCount++;
            totals.returnMaterialCost = totals.returnMaterialCost.add(disposition.allocatedSourceCost());
        }
    }

    private void verifySourceDispositionStreams(long entityId,
            List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> outputEvents,
            List<JdbcInventoryWipSourceVerifier.WipMaterialReturnEvent> returnEvents,
            Map<SourceLineKey, SourceLine> sourceLines, MutableTotals totals) {
        Map<Long, ExpectedDisposition> expected = new HashMap<>();
        for (var event : outputEvents) {
            ExpectedDisposition disposition = new ExpectedDisposition(event.entityId(), event.issueMovementId(),
                    event.issueLineNumber(), InventoryWipDispositionKind.PRODUCTION, event.baseQuantity(),
                    event.requestHash(), InventoryWipDispositionOutcome.ALLOCATED);
            if (expected.putIfAbsent(event.workflowEventId(), disposition) != null) {
                throw new IllegalStateException("Workflow output event identity is duplicated.");
            }
        }
        for (var event : returnEvents) {
            var request = event.request();
            ExpectedDisposition disposition = new ExpectedDisposition(event.entityId(), request.issueMovementId(),
                    request.issueLineNumber(), InventoryWipDispositionKind.RETURN, request.baseQuantity(),
                    event.requestHash(), request.restockable()
                    ? InventoryWipDispositionOutcome.RESTOCKED : InventoryWipDispositionOutcome.SCRAPPED);
            if (expected.putIfAbsent(event.workflowEventId(), disposition) != null) {
                throw new IllegalStateException("Workflow output and return event identities overlap.");
            }
        }

        for (SourceLine source : sourceLines.values()) {
            BigDecimal cumulativeQuantity = BigDecimal.ZERO;
            BigDecimal cumulativeCost = ZERO;
            Set<Long> seen = new HashSet<>();
            for (InventoryWipDispositionEvent event : source.events()) {
                ExpectedDisposition wanted = expected.remove(event.workflowEventId());
                if (wanted == null || !seen.add(event.workflowEventId()) || event.entityId() != entityId
                        || event.issueMovementId() != source.workflowSource().issueMovementId()
                        || event.issueLineNumber() != source.workflowSource().issueLineNumber()
                        || event.sequence() != seen.size() || wanted.kind() != event.kind()
                        || wanted.outcome() != event.outcome() || wanted.entityId() != event.entityId()
                        || wanted.movement() != event.issueMovementId()
                        || wanted.lineNumber() != event.issueLineNumber()
                        || wanted.quantity().compareTo(event.quantity()) != 0
                        || !wanted.requestHash().equals(event.requestHash())) {
                    throw new IllegalStateException("Inventory WIP disposition stream has missing or conflicting evidence.");
                }
                cumulativeQuantity = cumulativeQuantity.add(event.quantity());
                BigDecimal expectedCumulativeCost = cumulativeCost(source.movementLine().extendedCost(),
                        cumulativeQuantity, source.movementLine().quantity());
                BigDecimal eventCost = money(expectedCumulativeCost.subtract(cumulativeCost),
                        "Inventory source-cost increment");
                if (event.cumulativeQuantity().compareTo(cumulativeQuantity) != 0
                        || event.cumulativeSourceCost().compareTo(expectedCumulativeCost) != 0
                        || event.allocatedSourceCost().compareTo(eventCost) != 0) {
                    throw new IllegalStateException("Inventory cumulative WIP source cost does not reconcile.");
                }
                cumulativeCost = expectedCumulativeCost;
                if (event.kind() == InventoryWipDispositionKind.PRODUCTION) {
                    totals.productionMaterial = totals.productionMaterial.add(event.allocatedSourceCost());
                }
            }
            if (cumulativeQuantity.compareTo(source.movementLine().quantity()) > 0) {
                throw new IllegalStateException("Inventory dispositions exceed the original WIP source quantity.");
            }
            totals.sourceMaterial = totals.sourceMaterial.add(money(source.movementLine().extendedCost(),
                    "Inventory source material cost"));
            totals.residualMaterial = totals.residualMaterial.add(money(
                    source.movementLine().extendedCost().subtract(cumulativeCost), "Residual WIP material cost"));
        }
        if (!expected.isEmpty()) {
            throw new IllegalStateException("Workflow contains a WIP event missing from Inventory's source stream.");
        }
    }

    private void verifyReturnMovement(SourceLine source, InventoryMovement movement,
                                      InventoryWipDispositionEvent disposition) {
        if (movement.entityId() != source.workflowSource().entityId() || movement.id() != disposition.movementId()
                || !"POSTED".equals(movement.status()) || movement.lines().size() != 1) {
            throw new IllegalStateException("WIP return event lacks one posted physical Inventory movement.");
        }
        InventoryMovementLine line = movement.lines().getFirst();
        BigDecimal expectedMovementCost = disposition.outcome() == InventoryWipDispositionOutcome.RESTOCKED
                ? disposition.allocatedSourceCost() : ZERO;
        if (line.skuId() != source.movementLine().skuId()
                || line.quantity().compareTo(disposition.quantity()) != 0
                || line.extendedCost().compareTo(expectedMovementCost) != 0) {
            throw new IllegalStateException("WIP return movement differs from its source-line quantity or cost.");
        }
    }

    private static InventoryWipDispositionEvent sourceEvent(SourceLine source, long workflowEventId) {
        return source.events().stream().filter(event -> event.workflowEventId() == workflowEventId)
                .findFirst().orElseThrow(() -> new IllegalStateException(
                        "Workflow disposition is absent from Inventory's locked source stream."));
    }

    private static BigDecimal cumulativeCost(BigDecimal sourceCost, BigDecimal cumulativeQuantity,
                                             BigDecimal sourceQuantity) {
        if (sourceQuantity.signum() <= 0 || cumulativeQuantity.signum() < 0
                || cumulativeQuantity.compareTo(sourceQuantity) > 0) {
            throw new IllegalStateException("Inventory WIP disposition quantity is outside its source line.");
        }
        return money(sourceCost.multiply(cumulativeQuantity).divide(sourceQuantity, 2, RoundingMode.HALF_UP),
                "Cumulative Inventory source cost");
    }

    private BigDecimal workOrderWipBalance(long entityId, long workOrderId) {
        BigDecimal debitsAndCredits = jdbc.queryForObject("SELECT COALESCE(SUM(CASE WHEN source_type = ? "
                        + "THEN -amount ELSE amount END), 0) FROM workflow_wip_accounting_posting "
                        + "WHERE entity_id = ? AND work_order_id = ? AND source_type IN (?, ?, ?, ?)",
                BigDecimal.class, OUTPUT, entityId, workOrderId, MATERIAL, LABOR, OVERHEAD, OUTPUT);
        BigDecimal returned = jdbc.queryForObject("SELECT COALESCE(SUM(amount), 0) "
                        + "FROM workflow_wip_material_return_posting WHERE entity_id = ? AND work_order_id = ?",
                BigDecimal.class, entityId, workOrderId);
        return money(debitsAndCredits.subtract(returned), "Posted work-in-progress balance");
    }

    private void persistCompletion(Actor actor, long entityId, long workOrderId, String requestKey,
                                   String requestHash, Instant completedAt, Reconciliation result) {
        jdbc.update("INSERT INTO workflow_production_completion (entity_id, request_key, work_order_id, request_hash, "
                        + "completed_at, production_run_count, output_report_count, "
                        + "return_count, source_material_cost, production_material_cost, return_material_cost, "
                        + "residual_material_cost, good_output_cost, scrap_output_cost, pending_rework_cost, "
                        + "residual_operation_cost, final_wip_cost, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, requestKey, workOrderId, requestHash, completedAt, result.productionRunCount(),
                result.outputReportCount(), result.returnCount(), result.sourceMaterialCost(),
                result.productionMaterialCost(), result.returnMaterialCost(),
                result.residualMaterialCost(), result.goodOutputCost(), result.scrapOutputCost(),
                result.pendingReworkCost(), result.residualOperationCost(), result.finalWipCost(), actor.id());
    }

    private SavedCompletion savedCompletion(long entityId, String requestKey) {
        return jdbc.query("SELECT work_order_id, request_hash, completed_at, production_run_count, "
                        + "output_report_count, return_count, source_material_cost, "
                        + "production_material_cost, return_material_cost, residual_material_cost, "
                        + "good_output_cost, scrap_output_cost, pending_rework_cost, residual_operation_cost, "
                        + "final_wip_cost FROM workflow_production_completion WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> new SavedCompletion(entityId, rs.getLong("work_order_id"), requestKey,
                        rs.getString("request_hash"), rs.getTimestamp("completed_at").toInstant(),
                        rs.getInt("production_run_count"), rs.getInt("output_report_count"),
                        rs.getInt("return_count"),
                        rs.getBigDecimal("source_material_cost"), rs.getBigDecimal("production_material_cost"),
                        rs.getBigDecimal("return_material_cost"), rs.getBigDecimal("residual_material_cost"),
                        rs.getBigDecimal("good_output_cost"), rs.getBigDecimal("scrap_output_cost"),
                        rs.getBigDecimal("pending_rework_cost"), rs.getBigDecimal("residual_operation_cost"),
                        rs.getBigDecimal("final_wip_cost")), entityId, requestKey).stream().findFirst().orElse(null);
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private void lockEntity(long entityId) {
        Long lockedId = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId).stream().findFirst().orElse(null);
        if (lockedId == null) {
            throw new IllegalArgumentException("Legal entity does not exist.");
        }
    }

    private static String canonicalRequestKey(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("A production completion request key is required.");
        }
        String key = raw.strip().toUpperCase(Locale.ROOT);
        if (!REQUEST_KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Production completion key must be canonicalizable and at most 20 characters.");
        }
        return key;
    }

    private static String fingerprint(long entityId, long workOrderId) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((entityId + "\n" + workOrderId + "\n").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required for Workflow completion identity.", exception);
        }
    }

    private static BigDecimal money(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalStateException(label + " must be nonnegative and present.");
        }
        try {
            BigDecimal normalized = value.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.precision() > 19) {
                throw new IllegalStateException(label + " exceeds supported precision.");
            }
            return normalized;
        } catch (ArithmeticException exception) {
            throw new IllegalStateException(label + " is not exact to cents.", exception);
        }
    }

    private static void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators can complete production through Workflow.");
        }
    }

    private record SourceLineKey(long movementId, int lineNumber) {}

    private record SourceLine(JdbcInventoryWipSourceVerifier.WipSourceEvent workflowSource,
                              InventoryMovementLine movementLine, List<InventoryWipDispositionEvent> events) {
        private SourceLine {
            events = List.copyOf(events);
        }

        private SourceLine withEvents(List<InventoryWipDispositionEvent> lockedEvents) {
            return new SourceLine(workflowSource, movementLine, lockedEvents);
        }
    }

    private record ReportLink(String requestKey, String requestFingerprint, long outputReportId) {}
    private record ReportAllocationKey(int outputLine, long productionRunId, int productionRunLine) {}
    private record ExpectedDisposition(long entityId, long movement, int lineNumber,
                                       InventoryWipDispositionKind kind, BigDecimal quantity, String requestHash,
                                       InventoryWipDispositionOutcome outcome) {}

    private static final class MutableTotals {
        private int returnCount;
        private BigDecimal sourceMaterial = ZERO;
        private BigDecimal productionMaterial = ZERO;
        private BigDecimal returnMaterialCost = ZERO;
        private BigDecimal residualMaterial = ZERO;
        private BigDecimal goodOutput = ZERO;
        private BigDecimal scrapOutput = ZERO;
        private BigDecimal pendingRework = ZERO;
        private BigDecimal residualOperation = ZERO;
        private BigDecimal operationCost = ZERO;

        private Reconciliation toReconciliation(int runCount, int reportCount, BigDecimal finalWip) {
            return new Reconciliation(runCount, reportCount, returnCount,
                    money(sourceMaterial, "Source material cost"), money(productionMaterial, "Production material cost"),
                    money(returnMaterialCost, "WIP return cost"),
                    money(residualMaterial, "Residual material cost"), money(goodOutput, "Good output cost"),
                    money(scrapOutput, "Scrap output cost"), money(pendingRework, "Pending rework cost"),
                    money(residualOperation, "Residual operation cost"), finalWip);
        }
    }

    private record Reconciliation(int productionRunCount, int outputReportCount, int returnCount,
                                  BigDecimal sourceMaterialCost, BigDecimal productionMaterialCost,
                                  BigDecimal returnMaterialCost,
                                  BigDecimal residualMaterialCost, BigDecimal goodOutputCost,
                                  BigDecimal scrapOutputCost, BigDecimal pendingReworkCost,
                                  BigDecimal residualOperationCost, BigDecimal finalWipCost) {}

    private record SavedCompletion(long entityId, long workOrderId, String requestKey, String requestHash,
                                   Instant completedAt, int productionRunCount, int outputReportCount,
                                   int returnCount, BigDecimal sourceMaterialCost,
                                   BigDecimal productionMaterialCost, BigDecimal returnMaterialCost,
                                   BigDecimal residualMaterialCost,
                                   BigDecimal goodOutputCost, BigDecimal scrapOutputCost,
                                   BigDecimal pendingReworkCost, BigDecimal residualOperationCost,
                                   BigDecimal finalWipCost) {
        private ProductionCompletionResult result(WorkOrder completedWorkOrder) {
            return new ProductionCompletionResult(entityId, workOrderId, requestKey, completedAt,
                    productionRunCount, outputReportCount, returnCount,
                    sourceMaterialCost, productionMaterialCost, returnMaterialCost, residualMaterialCost,
                    goodOutputCost, scrapOutputCost, pendingReworkCost, residualOperationCost,
                    finalWipCost, completedWorkOrder);
        }
    }
}