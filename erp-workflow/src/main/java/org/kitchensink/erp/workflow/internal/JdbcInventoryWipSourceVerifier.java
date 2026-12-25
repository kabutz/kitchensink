// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionAuthorization;
import org.kitchensink.erp.inventory.api.InventoryWipSourceClassification;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocationRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportLineRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.WipMaterialReturnRequest;
import org.kitchensink.erp.workflow.api.WipMaterialReturnResult;
import org.springframework.jdbc.core.JdbcTemplate;

/** Persists Workflow-owned WIP source events and supplies Inventory's fail-closed provenance verifier. */
public final class JdbcInventoryWipSourceVerifier implements InventoryWipSourceVerifier {
    private static final Pattern SHA_256 = Pattern.compile("[0-9a-f]{64}");
    private static final Comparator<WipOutputAllocationPayload> ALLOCATION_ORDER =
            Comparator.comparingLong(WipOutputAllocationPayload::issueMovementId)
                    .thenComparingInt(WipOutputAllocationPayload::issueLineNumber)
                    .thenComparingInt(WipOutputAllocationPayload::outputLineNumber)
                    .thenComparingLong(WipOutputAllocationPayload::productionRunId)
                    .thenComparingInt(WipOutputAllocationPayload::productionRunLineNumber);
    private final JdbcTemplate jdbc;
    private final PlatformService platform;

    /** Creates the Workflow-owned WIP source event store and Inventory verifier. */
    public JdbcInventoryWipSourceVerifier(JdbcTemplate jdbc, PlatformService platform) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
    }

    /** Records one immutable source event per verified run line using the shared global WIP event-ID stream. */
    void recordSourceEvents(Actor actor, long entityId, long workOrderId, long productionRunId,
                            List<ProductionRunLine> lines) {
        requireAdministrator(actor);
        platform.legalEntity(actor, entityId);
        requirePositive(workOrderId, "Work order");
        requirePositive(productionRunId, "Production run");
        Objects.requireNonNull(lines, "lines");
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("A production run must have at least one WIP source line.");
        }
        lockEntity(entityId);
        Set<SourceLineKey> seen = new HashSet<>();
        for (ProductionRunLine line : lines) {
            Objects.requireNonNull(line, "production run line");
            SourceLineKey key = new SourceLineKey(line.movementId(), line.movementLineNumber());
            if (!seen.add(key)) {
                throw new IllegalArgumentException("A production run cannot link one Inventory line more than once.");
            }
            SourceEvent existing = sourceEvent(entityId, key.movementId(), key.lineNumber());
            if (existing != null) {
                if (!existing.matches(workOrderId, productionRunId, line.materialLineNumber())) {
                    throw new IllegalStateException("An Inventory issue line already has different Workflow provenance.");
                }
                continue;
            }
            jdbc.update("INSERT INTO workflow_wip_source_event (id, entity_id, issue_movement_id, "
                            + "issue_line_number, work_order_id, production_run_id, material_line_number, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    nextWorkflowEventId(), entityId, key.movementId(), key.lineNumber(), workOrderId,
                    productionRunId, line.materialLineNumber(), actor.id());
        }
    }

    /**
     * Persists one stable Workflow event for every explicit material allocation in a report request. The caller must
     * include this operation in the report's shared transaction; the event IDs and request hashes are returned in
     * canonical Inventory source-line order for later disposition calls.
     *
     * @param actor administrator authorizing the report allocation
     * @param entityId owning legal entity
     * @param request complete immutable Manufacturing output-report request
     * @param reportRequestFingerprint Manufacturing's canonical v2 parent fingerprint
     * @return immutable persisted per-allocation Workflow events
     * @throws IllegalArgumentException for malformed fingerprint, missing source evidence, duplicate allocation, or
     *         changed payload under a previously used report request key
     * @throws SecurityException if the actor is not an administrator with access to the entity
     */
    List<WipOutputAllocationEvent> recordOutputAllocationEvents(Actor actor, long entityId,
                                                                  OutputReportRequest request,
                                                                  String reportRequestFingerprint) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        Objects.requireNonNull(request, "request");
        requireFingerprint(reportRequestFingerprint, "Report request fingerprint");
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        List<WipOutputAllocationPayload> payloads = allocationPayloads(entityId, request,
                reportRequestFingerprint);
        List<WipOutputAllocationEvent> existing = outputAllocationEvents(entityId, request.requestKey());
        if (!existing.isEmpty()) {
            if (!samePayloads(existing, payloads)) {
                throw new IllegalArgumentException("Output-report request key already has different WIP allocations.");
            }
            return existing;
        }
        if (payloads.isEmpty()) {
            return List.of();
        }

        for (WipOutputAllocationPayload payload : payloads) {
            jdbc.update("INSERT INTO workflow_wip_output_allocation_event (entity_id, id, "
                            + "source_workflow_event_id, report_request_key, report_request_fingerprint, "
                            + "output_line_number, disposition, production_run_id, production_run_line_number, "
                            + "issue_movement_id, issue_line_number, base_quantity, request_hash, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, nextWorkflowEventId(), payload.sourceWorkflowEventId(),
                    payload.reportRequestKey(), payload.reportRequestFingerprint(), payload.outputLineNumber(),
                    payload.disposition().name(), payload.productionRunId(), payload.productionRunLineNumber(),
                    payload.issueMovementId(), payload.issueLineNumber(), payload.baseQuantity(),
                    payload.requestHash(), actor.id());
        }
        List<WipOutputAllocationEvent> saved = outputAllocationEvents(entityId, request.requestKey());
        if (!samePayloads(saved, payloads)) {
            throw new IllegalStateException("Persisted WIP allocation events do not match the authorized request.");
        }
        return saved;
    }

    /** {@inheritDoc} */
    @Override
    public InventoryWipSourceResolution resolveWipSourceLink(Actor actor, long entityId,
                                                              long issueMovementId, int issueLineNumber) {
        authorize(actor, entityId, issueMovementId, issueLineNumber);
        SourceEvent event = sourceEvent(entityId, issueMovementId, issueLineNumber);
        if (event == null) {
            return new InventoryWipSourceResolution(InventoryWipSourceClassification.UNKNOWN,
                    null, null, null, null);
        }
        return new InventoryWipSourceResolution(InventoryWipSourceClassification.LINKED,
                event.workOrderId(), event.productionRunId(), event.materialLineNumber(), event.id());
    }

    /** {@inheritDoc} */
    @Override
    public InventoryWipDispositionAuthorization authorizeWipDisposition(Actor actor, long entityId,
                                                                         long workflowEventId,
                                                                         long issueMovementId,
                                                                         int issueLineNumber,
                                                                         String kind, String requestHash) {
        authorize(actor, entityId, issueMovementId, issueLineNumber);
        requirePositive(workflowEventId, "Workflow event");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(requestHash, "requestHash");
        SourceEvent event = sourceEvent(entityId, issueMovementId, issueLineNumber);
        if ("RETURN".equals(kind)) {
            WipMaterialReturnEvent materialReturn = wipMaterialReturnEvent(entityId, workflowEventId);
            if (materialReturn == null || event == null
                    || !WipMaterialReturnResult.EVENT_KIND.equals(materialReturn.eventKind())
                    || materialReturn.sourceWorkflowEventId() != event.id()
                    || materialReturn.request().issueMovementId() != issueMovementId
                    || materialReturn.request().issueLineNumber() != issueLineNumber
                    || !materialReturn.requestHash().equals(requestHash)) {
                throw new IllegalArgumentException("Workflow event does not authorize this WIP material return.");
            }
            return new InventoryWipDispositionAuthorization(InventoryWipSourceClassification.LINKED,
                    workflowEventId, issueMovementId, issueLineNumber, kind, requestHash);
        }
        if (!"PRODUCTION".equals(kind)) {
            throw new IllegalArgumentException("Workflow event has an unsupported WIP disposition kind.");
        }
        WipOutputAllocationEvent allocation = outputAllocationEvent(entityId, workflowEventId);
        if (allocation != null) {
            if (event == null || allocation.sourceWorkflowEventId() != event.id()
                    || allocation.issueMovementId() != issueMovementId
                    || allocation.issueLineNumber() != issueLineNumber
                    || !"PRODUCTION".equals(kind) || !allocation.requestHash().equals(requestHash)) {
                throw new IllegalArgumentException("Workflow event does not authorize this WIP source disposition.");
            }
            return new InventoryWipDispositionAuthorization(InventoryWipSourceClassification.LINKED,
                    workflowEventId, issueMovementId, issueLineNumber, kind, requestHash);
        }
        if (event == null || event.id() != workflowEventId) {
            throw new IllegalArgumentException("Workflow event does not authorize this WIP source line.");
        }
        return new InventoryWipDispositionAuthorization(InventoryWipSourceClassification.LINKED,
                event.id(), issueMovementId, issueLineNumber, kind, requestHash);
    }

    private SourceEvent sourceEvent(long entityId, long issueMovementId, int issueLineNumber) {
        return jdbc.query("SELECT id, work_order_id, production_run_id, material_line_number "
                        + "FROM workflow_wip_source_event WHERE entity_id = ? AND issue_movement_id = ? "
                        + "AND issue_line_number = ?",
                (rs, row) -> new SourceEvent(rs.getLong("id"), rs.getLong("work_order_id"),
                        rs.getLong("production_run_id"), rs.getInt("material_line_number")),
                entityId, issueMovementId, issueLineNumber).stream().findFirst().orElse(null);
    }

    /** Resolves the Manufacturing owner for one exact source line before a new return is authorized. */
    long sourceWorkOrderId(long entityId, long issueMovementId, int issueLineNumber) {
        SourceEvent source = sourceEvent(entityId, issueMovementId, issueLineNumber);
        if (source == null) {
            throw new IllegalArgumentException("Inventory issue line is not linked to Workflow WIP provenance.");
        }
        return source.workOrderId();
    }

    /** Reads this work order's own persisted WIP source links in Inventory lock order. */
    List<WipSourceEvent> sourceEvents(long entityId, long workOrderId) {
        return jdbc.query("SELECT id, issue_movement_id, issue_line_number, production_run_id, material_line_number "
                        + "FROM workflow_wip_source_event WHERE entity_id = ? AND work_order_id = ? "
                        + "ORDER BY issue_movement_id, issue_line_number",
                (rs, row) -> new WipSourceEvent(rs.getLong("id"), entityId, workOrderId,
                        rs.getLong("production_run_id"), rs.getInt("material_line_number"),
                        rs.getLong("issue_movement_id"), rs.getInt("issue_line_number")), entityId, workOrderId);
    }

    /** Reads all Workflow output allocations whose immutable source belongs to this work order. */
    List<WipOutputAllocationEvent> outputAllocationEvents(long entityId, long workOrderId) {
        return jdbc.query("SELECT a.id, a.source_workflow_event_id, a.report_request_key, "
                        + "a.report_request_fingerprint, a.output_line_number, a.disposition, a.production_run_id, "
                        + "a.production_run_line_number, a.issue_movement_id, a.issue_line_number, "
                        + "a.base_quantity, a.request_hash, a.created_by, a.created_at "
                        + "FROM workflow_wip_output_allocation_event a JOIN workflow_wip_source_event s "
                        + "ON s.entity_id = a.entity_id AND s.id = a.source_workflow_event_id "
                        + "WHERE a.entity_id = ? AND s.work_order_id = ? "
                        + "ORDER BY a.issue_movement_id, a.issue_line_number, a.id",
                (rs, row) -> new WipOutputAllocationEvent(entityId, rs.getLong("id"),
                        rs.getLong("source_workflow_event_id"), rs.getString("report_request_key"),
                        rs.getString("report_request_fingerprint"), rs.getInt("output_line_number"),
                        OutputDisposition.valueOf(rs.getString("disposition")), rs.getLong("production_run_id"),
                        rs.getInt("production_run_line_number"), rs.getLong("issue_movement_id"),
                        rs.getInt("issue_line_number"), rs.getBigDecimal("base_quantity"),
                        rs.getString("request_hash"), rs.getString("created_by"),
                        rs.getTimestamp("created_at").toInstant()), entityId, workOrderId);
    }

    /** Reads canonical return authorizations whose immutable source belongs to this work order. */
    List<WipMaterialReturnEvent> wipMaterialReturnEvents(long entityId, long workOrderId) {
        String sql = "SELECT e.entity_id, e.id, e.event_kind, e.source_workflow_event_id, s.work_order_id, "
                + "s.production_run_id, s.material_line_number, e.return_reference, e.issue_movement_id, "
                + "e.issue_line_number, e.base_quantity, e.destination_bin_id, e.return_date, e.restockable, "
                + "e.reason, e.request_hash, e.created_by, e.created_at "
                + "FROM workflow_wip_material_return_event e JOIN workflow_wip_source_event s "
                + "ON s.entity_id = e.entity_id AND s.id = e.source_workflow_event_id "
                + "WHERE e.entity_id = ? AND s.work_order_id = ? "
                + "ORDER BY e.issue_movement_id, e.issue_line_number, e.id";
        return jdbc.query(sql, (rs, row) -> new WipMaterialReturnEvent(rs.getLong("entity_id"),
                rs.getLong("id"), rs.getString("event_kind"), rs.getLong("source_workflow_event_id"),
                rs.getLong("work_order_id"), rs.getLong("production_run_id"), rs.getInt("material_line_number"),
                new WipMaterialReturnRequest(rs.getString("return_reference"), rs.getLong("issue_movement_id"),
                        rs.getInt("issue_line_number"), rs.getBigDecimal("base_quantity"),
                        rs.getLong("destination_bin_id"), rs.getDate("return_date").toLocalDate(),
                        rs.getBoolean("restockable"), rs.getString("reason")), rs.getString("request_hash"),
                rs.getString("created_by"), rs.getTimestamp("created_at").toInstant()), entityId, workOrderId);
    }

    /** Resolves report allocations to their immutable source events and computes canonical hashes. */
    private List<WipOutputAllocationPayload> allocationPayloads(long entityId, OutputReportRequest request,
                                                                  String reportRequestFingerprint) {
        List<WipOutputAllocationPayload> payloads = new ArrayList<>();
        Set<OutputAllocationIdentity> seen = new HashSet<>();
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            OutputReportLineRequest outputLine = request.lines().get(lineIndex);
            int outputLineNumber = lineIndex + 1;
            for (OutputReportInputAllocationRequest allocation : outputLine.inputAllocations()) {
                OutputAllocationIdentity identity = new OutputAllocationIdentity(outputLineNumber,
                        allocation.productionRunId(), allocation.productionRunLineNumber());
                if (!seen.add(identity)) {
                    throw new IllegalArgumentException("A report cannot repeat one production-run line per output line.");
                }
                SourceEvent source = sourceEvent(entityId, allocation.movementId(), allocation.movementLineNumber());
                if (source == null || source.productionRunId() != allocation.productionRunId()) {
                    throw new IllegalArgumentException("WIP allocation does not match its verified production-run source.");
                }
                BigDecimal quantity = persistedQuantity(allocation.quantity());
                String requestHash = allocationRequestHash(reportRequestFingerprint, outputLineNumber,
                        outputLine.disposition(), allocation);
                payloads.add(new WipOutputAllocationPayload(request.requestKey(), reportRequestFingerprint,
                        outputLineNumber, outputLine.disposition(), allocation.productionRunId(),
                        allocation.productionRunLineNumber(), allocation.movementId(), allocation.movementLineNumber(),
                        quantity, source.id(), requestHash));
            }
        }
        return payloads.stream().sorted(ALLOCATION_ORDER).toList();
    }

    /** Reads one request's saved events in the same source-line order used by Inventory. */
    private List<WipOutputAllocationEvent> outputAllocationEvents(long entityId, String requestKey) {
        return jdbc.query("SELECT id, source_workflow_event_id, report_request_key, report_request_fingerprint, "
                        + "output_line_number, disposition, production_run_id, production_run_line_number, "
                        + "issue_movement_id, issue_line_number, base_quantity, request_hash, created_by, created_at "
                        + "FROM workflow_wip_output_allocation_event WHERE entity_id = ? AND report_request_key = ? "
                        + "ORDER BY issue_movement_id, issue_line_number, output_line_number, production_run_id, "
                        + "production_run_line_number",
                (rs, row) -> new WipOutputAllocationEvent(entityId, rs.getLong("id"),
                        rs.getLong("source_workflow_event_id"), rs.getString("report_request_key"),
                        rs.getString("report_request_fingerprint"), rs.getInt("output_line_number"),
                        OutputDisposition.valueOf(rs.getString("disposition")), rs.getLong("production_run_id"),
                        rs.getInt("production_run_line_number"), rs.getLong("issue_movement_id"),
                        rs.getInt("issue_line_number"), new BigDecimal(rs.getString("base_quantity")),
                        rs.getString("request_hash"), rs.getString("created_by"),
                        rs.getTimestamp("created_at").toInstant()), entityId, requestKey);
    }

    /** Reads one entity-owned allocation event by its stable Workflow identifier. */
    private WipOutputAllocationEvent outputAllocationEvent(long entityId, long eventId) {
        return jdbc.query("SELECT id, source_workflow_event_id, report_request_key, report_request_fingerprint, "
                        + "output_line_number, disposition, production_run_id, production_run_line_number, "
                        + "issue_movement_id, issue_line_number, base_quantity, request_hash, created_by, created_at "
                        + "FROM workflow_wip_output_allocation_event WHERE entity_id = ? AND id = ?",
                (rs, row) -> new WipOutputAllocationEvent(entityId, rs.getLong("id"),
                        rs.getLong("source_workflow_event_id"), rs.getString("report_request_key"),
                        rs.getString("report_request_fingerprint"), rs.getInt("output_line_number"),
                        OutputDisposition.valueOf(rs.getString("disposition")), rs.getLong("production_run_id"),
                        rs.getInt("production_run_line_number"), rs.getLong("issue_movement_id"),
                        rs.getInt("issue_line_number"), new BigDecimal(rs.getString("base_quantity")),
                        rs.getString("request_hash"), rs.getString("created_by"),
                        rs.getTimestamp("created_at").toInstant()), entityId, eventId).stream().findFirst().orElse(null);
    }

    /** Persists one canonical return authorization using the shared Workflow WIP event-ID stream. */
    WipMaterialReturnEvent recordWipMaterialReturnEvent(Actor actor, long entityId,
                                                         WipMaterialReturnRequest request, String requestHash) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        Objects.requireNonNull(request, "request");
        requireFingerprint(requestHash, "WIP material return request hash");
        requirePositive(request.issueMovementId(), "Inventory movement");
        requirePositive(request.issueLineNumber(), "Inventory movement line");
        requirePositive(request.destinationBinId(), "Destination bin");
        Objects.requireNonNull(request.returnDate(), "returnDate");
        BigDecimal quantity = persistedQuantity(request.baseQuantity());
        if (request.returnReference() == null
                || !Pattern.matches("[A-Z0-9][A-Z0-9_-]{0,19}", request.returnReference())
                || request.reason() == null || request.reason().isBlank()
                || !request.reason().equals(request.reason().strip()) || request.reason().length() > 240) {
            throw new IllegalArgumentException("WIP material return event requires canonical reference and reason.");
        }
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);
        SourceEvent source = sourceEvent(entityId, request.issueMovementId(), request.issueLineNumber());
        if (source == null) {
            throw new IllegalArgumentException("Inventory issue line is not linked to Workflow WIP provenance.");
        }

        WipMaterialReturnEvent existing = wipMaterialReturnEvent(entityId, request.returnReference());
        if (existing != null) {
            if (!existing.matches(source.id(), request, quantity, requestHash)) {
                throw new IllegalArgumentException("WIP material return reference already belongs to another request.");
            }
            return existing;
        }

        jdbc.update("INSERT INTO workflow_wip_material_return_event (entity_id, id, event_kind, "
                        + "source_workflow_event_id, "
                        + "issue_movement_id, issue_line_number, return_reference, base_quantity, destination_bin_id, "
                        + "return_date, restockable, reason, request_hash, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, nextWorkflowEventId(), WipMaterialReturnResult.EVENT_KIND, source.id(),
                request.issueMovementId(), request.issueLineNumber(),
                request.returnReference(), quantity, request.destinationBinId(), request.returnDate(),
                request.restockable(), request.reason(), requestHash, actor.id());
        WipMaterialReturnEvent saved = wipMaterialReturnEvent(entityId, request.returnReference());
        if (saved == null || !saved.matches(source.id(), request, quantity, requestHash)) {
            throw new IllegalStateException("Persisted WIP material return event does not match its authorization.");
        }
        return saved;
    }

    /** Reads one entity-owned return event by its canonical idempotency reference. */
    WipMaterialReturnEvent wipMaterialReturnEvent(long entityId, String returnReference) {
        return wipMaterialReturnEvent("e.entity_id = ? AND e.return_reference = ?", entityId, returnReference);
    }

    private WipMaterialReturnEvent wipMaterialReturnEvent(long entityId, long eventId) {
        return wipMaterialReturnEvent("e.entity_id = ? AND e.id = ?", entityId, eventId);
    }

    private WipMaterialReturnEvent wipMaterialReturnEvent(String predicate, Object... args) {
        String sql = "SELECT e.entity_id, e.id, e.event_kind, e.source_workflow_event_id, s.work_order_id, s.production_run_id, "
                + "s.material_line_number, e.return_reference, e.issue_movement_id, e.issue_line_number, "
                + "e.base_quantity, e.destination_bin_id, e.return_date, e.restockable, e.reason, e.request_hash, "
                + "e.created_by, e.created_at FROM workflow_wip_material_return_event e "
                + "JOIN workflow_wip_source_event s ON s.entity_id = e.entity_id AND s.id = e.source_workflow_event_id "
                + "WHERE " + predicate;
        return jdbc.query(sql, (rs, row) -> new WipMaterialReturnEvent(rs.getLong("entity_id"),
                rs.getLong("id"), rs.getString("event_kind"), rs.getLong("source_workflow_event_id"),
                rs.getLong("work_order_id"),
                rs.getLong("production_run_id"), rs.getInt("material_line_number"),
                new WipMaterialReturnRequest(rs.getString("return_reference"), rs.getLong("issue_movement_id"),
                        rs.getInt("issue_line_number"), rs.getBigDecimal("base_quantity"),
                        rs.getLong("destination_bin_id"), rs.getDate("return_date").toLocalDate(),
                        rs.getBoolean("restockable"), rs.getString("reason")), rs.getString("request_hash"),
                rs.getString("created_by"), rs.getTimestamp("created_at").toInstant()), args)
                .stream().findFirst().orElse(null);
    }

    /** Compares the complete requested event set with persisted immutable event payloads. */
    private static boolean samePayloads(List<WipOutputAllocationEvent> existing,
                                        List<WipOutputAllocationPayload> requested) {
        if (existing.size() != requested.size()) {
            return false;
        }
        for (int index = 0; index < existing.size(); index++) {
            if (!requested.get(index).matches(existing.get(index))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Computes the allocation hash using the accepted fixed-order UTF-8 records and LF terminators.
     *
     * @param reportRequestFingerprint lowercase v2 parent request digest
     * @param outputLineNumber one-based output-line destination
     * @param disposition accepted output disposition
     * @param allocation exact source run and Inventory-line allocation
     * @return lowercase SHA-256 digest of the canonical allocation preimage
     * @throws IllegalArgumentException if the parent digest or output-line number is invalid
     * @throws NullPointerException if the disposition or allocation is {@code null}
     */
    static String allocationRequestHash(String reportRequestFingerprint, int outputLineNumber,
                                         OutputDisposition disposition,
                                         OutputReportInputAllocationRequest allocation) {
        requireFingerprint(reportRequestFingerprint, "Report request fingerprint");
        if (outputLineNumber < 1) {
            throw new IllegalArgumentException("Output line number must be positive.");
        }
        Objects.requireNonNull(disposition, "disposition");
        Objects.requireNonNull(allocation, "allocation");
        String preimage = "schemaVersion=1\n"
                + "reportRequestFingerprint=" + reportRequestFingerprint + "\n"
                + "outputLineNumber=" + outputLineNumber + "\n"
                + "disposition=" + disposition.name() + "\n"
                + "productionRunId=" + allocation.productionRunId() + "\n"
                + "productionRunLineNumber=" + allocation.productionRunLineNumber() + "\n"
                + "issueMovementId=" + allocation.movementId() + "\n"
                + "issueLineNumber=" + allocation.movementLineNumber() + "\n"
                + "baseQuantity=" + allocation.quantity().stripTrailingZeros().toPlainString() + "\n";
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(preimage.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable.", exception);
        }
    }

    /** Normalizes a positive Inventory base quantity to its six-decimal persistence scale. */
    private static BigDecimal persistedQuantity(BigDecimal quantity) {
        if (quantity == null || quantity.signum() <= 0 || quantity.scale() > 6) {
            throw new IllegalArgumentException("WIP allocation quantity must be positive with at most six decimals.");
        }
        BigDecimal normalized = quantity.setScale(6, RoundingMode.UNNECESSARY);
        if (normalized.precision() > 19) {
            throw new IllegalArgumentException("WIP allocation quantity exceeds the Inventory source limit.");
        }
        return normalized;
    }

    /** Allocates a globally unique ID shared by original source and output-allocation Workflow events. */
    private long nextWorkflowEventId() {
        long nextEventId = jdbc.queryForObject("SELECT next_event_id FROM workflow_wip_event_id_generator "
                + "WHERE generator_id = 1 FOR UPDATE", Long.class);
        try {
            int updated = jdbc.update("UPDATE workflow_wip_event_id_generator SET next_event_id = ? "
                    + "WHERE generator_id = 1", Math.addExact(nextEventId, 1L));
            if (updated != 1) {
                throw new IllegalStateException("Workflow WIP event identifier generator is unavailable.");
            }
            return nextEventId;
        } catch (ArithmeticException exception) {
            throw new IllegalStateException("Workflow WIP event identifiers are exhausted.", exception);
        }
    }

    /** Serializes Workflow WIP event-ID allocation with other entity-owned production commands. */
    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    /** Requires a canonical lowercase SHA-256 digest before persisting or hashing an event. */
    private static void requireFingerprint(String fingerprint, String label) {
        if (fingerprint == null || !SHA_256.matcher(fingerprint).matches()) {
            throw new IllegalArgumentException(label + " must be a lowercase SHA-256 digest.");
        }
    }

    private static void authorize(Actor actor, long entityId, long issueMovementId, int issueLineNumber) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(issueMovementId, "Inventory movement");
        requirePositive(issueLineNumber, "Inventory movement line");
    }

    private static void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators can verify Workflow WIP source links.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    record WipSourceEvent(long id, long entityId, long workOrderId, long productionRunId,
                          int materialLineNumber, long issueMovementId, int issueLineNumber) {}

    private record SourceEvent(long id, long workOrderId, long productionRunId, int materialLineNumber) {
        boolean matches(long expectedWorkOrderId, long expectedProductionRunId, int expectedMaterialLineNumber) {
            return workOrderId == expectedWorkOrderId && productionRunId == expectedProductionRunId
                    && materialLineNumber == expectedMaterialLineNumber;
        }
    }

    /** One persisted Workflow event authorizing a specific output allocation from an original WIP source event.
     *
     * @param entityId owning legal entity
     * @param workflowEventId stable globally unique allocation event identifier
     * @param sourceWorkflowEventId original source event retaining work-order and run provenance
     * @param reportRequestKey parent report idempotency key
     * @param reportRequestFingerprint canonical parent request fingerprint
     * @param outputLineNumber one-based output-line destination
     * @param disposition requested output disposition
     * @param productionRunId source Manufacturing production run
     * @param productionRunLineNumber one-based source line within the run
     * @param issueMovementId Inventory issue movement
     * @param issueLineNumber one-based Inventory issue line
     * @param baseQuantity exact source base quantity allocated
     * @param requestHash canonical hash authorized for Inventory
     * @param createdBy actor that first persisted the immutable event
     * @param recordedAt persistence instant
     */
    record WipOutputAllocationEvent(long entityId, long workflowEventId, long sourceWorkflowEventId,
                                    String reportRequestKey, String reportRequestFingerprint,
                                    int outputLineNumber, OutputDisposition disposition, long productionRunId,
                                    int productionRunLineNumber, long issueMovementId, int issueLineNumber,
                                    BigDecimal baseQuantity, String requestHash, String createdBy, Instant recordedAt) {}

    /** Persisted canonical return request and its original Manufacturing provenance. */
    record WipMaterialReturnEvent(long entityId, long workflowEventId, String eventKind, long sourceWorkflowEventId,
                                  long workOrderId, long productionRunId, int materialLineNumber,
                                  WipMaterialReturnRequest request, String requestHash,
                                  String createdBy, Instant recordedAt) {
        boolean matches(long expectedSourceEventId, WipMaterialReturnRequest expected,
                        BigDecimal expectedQuantity, String expectedHash) {
            return WipMaterialReturnResult.EVENT_KIND.equals(eventKind)
                    && sourceWorkflowEventId == expectedSourceEventId
                    && request.returnReference().equals(expected.returnReference())
                    && request.issueMovementId() == expected.issueMovementId()
                    && request.issueLineNumber() == expected.issueLineNumber()
                    && request.baseQuantity().compareTo(expectedQuantity) == 0
                    && request.destinationBinId() == expected.destinationBinId()
                    && request.returnDate().equals(expected.returnDate())
                    && request.restockable() == expected.restockable()
                    && request.reason().equals(expected.reason()) && requestHash.equals(expectedHash);
        }
    }

    /** Canonical allocation payload used for persistence and exact retry comparison.
     *
     * @param reportRequestKey parent report idempotency key
     * @param reportRequestFingerprint canonical parent report digest
     * @param outputLineNumber one-based output-line destination
     * @param disposition output-line disposition
     * @param productionRunId source production run
     * @param productionRunLineNumber source production-run line
     * @param issueMovementId Inventory issue movement
     * @param issueLineNumber Inventory issue line
     * @param baseQuantity normalized source base quantity
     * @param sourceWorkflowEventId original run-provenance event
     * @param requestHash canonical hash authorized for Inventory
     */
    private record WipOutputAllocationPayload(String reportRequestKey, String reportRequestFingerprint,
                                              int outputLineNumber, OutputDisposition disposition,
                                              long productionRunId, int productionRunLineNumber,
                                              long issueMovementId, int issueLineNumber,
                                              BigDecimal baseQuantity, long sourceWorkflowEventId,
                                              String requestHash) {
        /** Checks whether this complete request payload is identical to its persisted event.
         *
         * @param event persisted event to compare
         * @return {@code true} if every immutable field matches
         */
        boolean matches(WipOutputAllocationEvent event) {
            return reportRequestKey.equals(event.reportRequestKey())
                    && reportRequestFingerprint.equals(event.reportRequestFingerprint())
                    && outputLineNumber == event.outputLineNumber() && disposition == event.disposition()
                    && productionRunId == event.productionRunId()
                    && productionRunLineNumber == event.productionRunLineNumber()
                    && issueMovementId == event.issueMovementId() && issueLineNumber == event.issueLineNumber()
                    && baseQuantity.compareTo(event.baseQuantity()) == 0
                    && sourceWorkflowEventId == event.sourceWorkflowEventId()
                    && requestHash.equals(event.requestHash());
        }
    }

    /** Identity of one source run line within one output-line target.
     *
     * @param outputLineNumber one-based output-line destination
     * @param productionRunId source production run
     * @param productionRunLineNumber source production-run line
     */
    private record OutputAllocationIdentity(int outputLineNumber, long productionRunId,
                                            int productionRunLineNumber) {}

    private record SourceLineKey(long movementId, int lineNumber) {}
}