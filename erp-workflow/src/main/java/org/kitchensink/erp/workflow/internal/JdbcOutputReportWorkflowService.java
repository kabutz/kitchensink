// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputMaterialDispositionEvidenceRef;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.manufacturing.api.WorkOrderService;
import org.kitchensink.erp.manufacturing.api.WorkOrderState;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FinishedOutputPostingResult;
import org.kitchensink.erp.workflow.api.OutputReportWorkflowService;
import org.kitchensink.erp.workflow.api.WorkflowFinishedOutputService;
import org.kitchensink.erp.workflow.api.WorkflowOutputReportResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Coordinates Inventory WIP dispositions, a Manufacturing output report, and its optional finished receipt. */
public final class JdbcOutputReportWorkflowService implements OutputReportWorkflowService {
    private static final String COST_REFERENCE_PREFIX = "OUTPUT-REPORT-";

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final WorkOrderService workOrders;
    private final WorkOrderProductionService production;
    private final InventoryService inventory;
    private final JdbcInventoryWipSourceVerifier wipSources;
    private final WorkflowFinishedOutputService finishedOutputs;
    private final JdbcProductionWipAccountingPostingService postings;

    /** Creates the public-contract-only output-report coordinator.
     * @param jdbc transaction-aware access to Workflow-owned idempotency links
     * @param platform entity authorization and audit trail
     * @param workOrders owner of frozen work-order reads
     * @param production owner of output reports and operation-cost allocations
     * @param inventory owner of physical WIP source dispositions
     * @param wipSources Workflow event store and Inventory authorization port
     * @param finishedOutputs accepted-output receipt coordinator
     * @param postings Workflow-owned Accounting postings for consumed operation costs and output dispositions
     */
    public JdbcOutputReportWorkflowService(JdbcTemplate jdbc, PlatformService platform, WorkOrderService workOrders,
                                           WorkOrderProductionService production, InventoryService inventory,
                                           JdbcInventoryWipSourceVerifier wipSources,
                                           WorkflowFinishedOutputService finishedOutputs,
                                           JdbcProductionWipAccountingPostingService postings) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.workOrders = Objects.requireNonNull(workOrders);
        this.production = Objects.requireNonNull(production);
        this.inventory = Objects.requireNonNull(inventory);
        this.wipSources = Objects.requireNonNull(wipSources);
        this.finishedOutputs = Objects.requireNonNull(finishedOutputs);
        this.postings = Objects.requireNonNull(postings);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public WorkflowOutputReportResult recordOutputReport(Actor actor, long entityId, long workOrderId,
                                                         OutputReportRequest request, long destinationBinId,
                                                         LocalDate receiptDate) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(workOrderId, "Work order");
        requirePositive(destinationBinId, "Destination bin");
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(receiptDate, "receiptDate");
        if (receiptDate.isBefore(request.businessDate())) {
            throw new IllegalArgumentException("Finished-output receipt date cannot precede the report business date.");
        }
        if (request.lines().stream().anyMatch(line -> !line.receipts().isEmpty())) {
            throw new IllegalArgumentException("Workflow output reports cannot adopt existing Inventory receipts.");
        }

        String reportFingerprint = production.outputReportRequestFingerprint(actor, entityId, workOrderId, request);
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        ExistingOutputReport existing = existingOutputReport(entityId, request.requestKey());
        if (existing != null) {
            requireMatchingRetry(existing, workOrderId, reportFingerprint, destinationBinId, receiptDate);
            OutputReport report = production.outputReport(actor, entityId, existing.outputReportId());
            validateReport(report, entityId, workOrderId, request, reportFingerprint);
            String costReference = COST_REFERENCE_PREFIX + report.id();
            List<ProductionCostAllocation> marked = production.markAllocationsPosted(actor, entityId, workOrderId,
                    report.operationAllocationIds(), costReference);
            verifyCostMarks(marked, report, entityId, workOrderId, costReference);
            postings.postOperationAllocations(actor, report, marked);
            postings.postOutputReport(actor, report);
            return result(actor, report, destinationBinId, receiptDate);
        }

        WorkOrder workOrder = workOrders.workOrder(actor, entityId, workOrderId);
        if (workOrder.id() != workOrderId || workOrder.entityId() != entityId
                || workOrder.state() != WorkOrderState.IN_PROGRESS || workOrder.operations().isEmpty()) {
            throw new IllegalArgumentException("Output reports require an in-progress routed work order.");
        }

        List<JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent> events =
                wipSources.recordOutputAllocationEvents(actor, entityId, request, reportFingerprint);
        int requestedAllocations = request.lines().stream().mapToInt(line -> line.inputAllocations().size()).sum();
        if (events.size() != requestedAllocations) {
            throw new IllegalStateException("Workflow did not persist every explicit output material allocation.");
        }
        List<OutputMaterialDispositionEvidenceRef> evidence = new ArrayList<>(events.size());
        for (JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent event : events) {
            InventoryWipDispositionEvent disposition = inventory.recordWipProductionDisposition(actor, entityId,
                    event.workflowEventId(), event.issueMovementId(), event.issueLineNumber(), event.baseQuantity(),
                    event.requestHash());
            verifyDisposition(event, disposition);
            evidence.add(new OutputMaterialDispositionEvidenceRef(event.outputLineNumber(), event.workflowEventId(),
                    event.issueMovementId(), event.issueLineNumber(), event.baseQuantity(), event.requestHash()));
        }

        OutputReport report = production.recordOutputReport(actor, entityId, workOrderId, request,
                reportFingerprint, evidence);
        validateReport(report, entityId, workOrderId, request, reportFingerprint);
        String costReference = COST_REFERENCE_PREFIX + report.id();
        List<ProductionCostAllocation> marked = production.markAllocationsPosted(actor, entityId, workOrderId,
                report.operationAllocationIds(), costReference);
        verifyCostMarks(marked, report, entityId, workOrderId, costReference);
        postings.postOperationAllocations(actor, report, marked);
        postings.postOutputReport(actor, report);

        Optional<FinishedOutputPostingResult> posting = postGoodOutput(actor, entityId, report, destinationBinId,
                receiptDate);
        persistOutputReportLink(actor, entityId, workOrderId, request.requestKey(), reportFingerprint,
                report.id(), destinationBinId, receiptDate);
        platform.recordAuditEvent(actor, "Workflow recorded production output report " + report.id()
                + " for work order " + workOrderId + ".");
        return new WorkflowOutputReportResult(report, posting);
    }

    private WorkflowOutputReportResult result(Actor actor, OutputReport report, long destinationBinId,
                                              LocalDate receiptDate) {
        Optional<FinishedOutputPostingResult> posting = postGoodOutput(actor, report.entityId(), report,
                destinationBinId, receiptDate);
        return new WorkflowOutputReportResult(report, posting);
    }

    private Optional<FinishedOutputPostingResult> postGoodOutput(Actor actor, long entityId, OutputReport report,
                                                                 long destinationBinId, LocalDate receiptDate) {
        if (report.lines().stream().noneMatch(line -> line.disposition() == OutputDisposition.GOOD)) {
            return Optional.empty();
        }
        FinishedOutputPostingResult posting = finishedOutputs.postAcceptedOutput(actor, entityId, report.id(),
                destinationBinId, receiptDate);
        if (posting.entityId() != entityId || posting.outputEventId() != report.id()
                || posting.destinationBinId() != destinationBinId || !posting.receiptDate().equals(receiptDate)) {
            throw new IllegalStateException("Workflow received a finished-output receipt for a different request.");
        }
        return Optional.of(posting);
    }

    private static void validateReport(OutputReport report, long entityId, long workOrderId,
                                       OutputReportRequest request, String fingerprint) {
        Objects.requireNonNull(report, "Manufacturing output report");
        if (report.id() < 1 || report.entityId() != entityId || report.workOrderId() != workOrderId
                || !report.requestKey().equals(request.requestKey())
                || !report.requestFingerprint().equals(fingerprint)
                || !report.operationAllocationIds().equals(request.operationAllocationIds())
                || report.lines().size() != request.lines().size()) {
            throw new IllegalStateException("Manufacturing returned an output report that does not match the request.");
        }
    }

    private static void verifyDisposition(JdbcInventoryWipSourceVerifier.WipOutputAllocationEvent authorized,
                                          InventoryWipDispositionEvent disposition) {
        Objects.requireNonNull(disposition, "Inventory WIP disposition");
        if (disposition.entityId() != authorized.entityId()
                || disposition.workflowEventId() != authorized.workflowEventId()
                || disposition.issueMovementId() != authorized.issueMovementId()
                || disposition.issueLineNumber() != authorized.issueLineNumber()
                || disposition.kind() != InventoryWipDispositionKind.PRODUCTION
                || disposition.outcome() != InventoryWipDispositionOutcome.ALLOCATED
                || disposition.movementId() != null
                || disposition.quantity().compareTo(authorized.baseQuantity()) != 0
                || !disposition.requestHash().equals(authorized.requestHash())) {
            throw new IllegalStateException("Inventory returned a WIP disposition inconsistent with its authorization.");
        }
    }

    private static void verifyCostMarks(List<ProductionCostAllocation> marked, OutputReport report, long entityId,
                                        long workOrderId, String reference) {
        if (marked.size() != report.operationAllocationIds().size()) {
            throw new IllegalStateException("Manufacturing did not mark every output-report cost allocation.");
        }
        for (int index = 0; index < marked.size(); index++) {
            ProductionCostAllocation allocation = marked.get(index);
            if (allocation.allocationId() != report.operationAllocationIds().get(index)
                    || allocation.entityId() != entityId || allocation.workOrderId() != workOrderId
                    || allocation.reversed() || !allocation.workflowReference().equals(Optional.of(reference))
                    || allocation.postedAt().isEmpty()) {
                throw new IllegalStateException("Manufacturing returned an inconsistent output cost mark.");
            }
        }
    }

    private void requireMatchingRetry(ExistingOutputReport existing, long workOrderId, String fingerprint,
                                      long destinationBinId, LocalDate receiptDate) {
        if (existing.workOrderId() != workOrderId || !existing.requestFingerprint().equals(fingerprint)
                || existing.destinationBinId() != destinationBinId || !existing.receiptDate().equals(receiptDate)) {
            throw new IllegalArgumentException("Output-report request key already belongs to a different payload.");
        }
    }

    private ExistingOutputReport existingOutputReport(long entityId, String requestKey) {
        return jdbc.query("SELECT work_order_id, report_request_fingerprint, output_report_id, destination_bin_id, "
                        + "receipt_date FROM workflow_output_report_link WHERE entity_id = ? AND request_key = ? "
                        + "FOR UPDATE",
                (rs, row) -> new ExistingOutputReport(rs.getLong("work_order_id"),
                        rs.getString("report_request_fingerprint"), rs.getLong("output_report_id"),
                        rs.getLong("destination_bin_id"), rs.getDate("receipt_date").toLocalDate()),
                entityId, requestKey).stream().findFirst().orElse(null);
    }

    private void persistOutputReportLink(Actor actor, long entityId, long workOrderId, String requestKey,
                                         String fingerprint, long reportId, long destinationBinId,
                                         LocalDate receiptDate) {
        jdbc.update("INSERT INTO workflow_output_report_link (entity_id, request_key, work_order_id, "
                        + "report_request_fingerprint, output_report_id, destination_bin_id, receipt_date, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, requestKey, workOrderId, fingerprint, reportId, destinationBinId, receiptDate, actor.id());
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private static void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators can record Workflow output reports.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private record ExistingOutputReport(long workOrderId, String requestFingerprint, long outputReportId,
                                        long destinationBinId, LocalDate receiptDate) {}
}