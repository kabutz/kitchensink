// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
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
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.AcceptedOutputValue;
import org.kitchensink.erp.manufacturing.api.ComponentIssueRunRequest;
import org.kitchensink.erp.manufacturing.api.ComponentIssueSelection;
import org.kitchensink.erp.manufacturing.api.CostKind;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldSnapshot;
import org.kitchensink.erp.manufacturing.api.OperationConfirmation;
import org.kitchensink.erp.manufacturing.api.OperationConfirmationRequest;
import org.kitchensink.erp.manufacturing.api.OperationReversal;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputMaterialDispositionEvidence;
import org.kitchensink.erp.manufacturing.api.OutputMaterialDispositionEvidenceRef;
import org.kitchensink.erp.manufacturing.api.OutputOperationCostShare;
import org.kitchensink.erp.manufacturing.api.OutputOperationCostShareRequest;
import org.kitchensink.erp.manufacturing.api.OutputReport;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocation;
import org.kitchensink.erp.manufacturing.api.OutputReportInputAllocationRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportLine;
import org.kitchensink.erp.manufacturing.api.OutputReportLineRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportReceiptLink;
import org.kitchensink.erp.manufacturing.api.OutputReportReceiptRequest;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;
import org.kitchensink.erp.manufacturing.api.OutputTrackingEvidence;
import org.kitchensink.erp.manufacturing.api.OutputTrackingIdentityRequest;
import org.kitchensink.erp.manufacturing.api.OutputValueAvailability;
import org.kitchensink.erp.manufacturing.api.ProductionCostAllocation;
import org.kitchensink.erp.manufacturing.api.ProductionIssueEvidence;
import org.kitchensink.erp.manufacturing.api.ProductionIssueLineSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionIssueSnapshot;
import org.kitchensink.erp.manufacturing.api.ProductionRun;
import org.kitchensink.erp.manufacturing.api.ProductionRunLine;
import org.kitchensink.erp.manufacturing.api.ProductionRunPage;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionKind;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionOutcome;
import org.kitchensink.erp.manufacturing.api.ProductionWipDispositionSnapshot;
import org.kitchensink.erp.manufacturing.api.WorkCenterRate;
import org.kitchensink.erp.manufacturing.api.WorkCenterRateService;
import org.kitchensink.erp.manufacturing.api.WorkOrder;
import org.kitchensink.erp.manufacturing.api.WorkOrderHistoryEntry;
import org.kitchensink.erp.manufacturing.api.WorkOrderMaterial;
import org.kitchensink.erp.manufacturing.api.WorkOrderOperation;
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

/** JDBC persistence adapter for work-order production, operation cost evidence and gated completion. */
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
    private static final RowMapper<StoredConfirmation> CONFIRMATION_MAPPER = (rs, row) -> new StoredConfirmation(
            new ConfirmationHeader(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("work_order_id"),
                    rs.getInt("operation_sequence"), rs.getLong("work_center_id"), rs.getBigDecimal("actual_minutes"),
                    rs.getDate("confirmed_on").toLocalDate(), rs.getString("currency"),
                    rs.getBigDecimal("hourly_rate_applied"), rs.getBigDecimal("overhead_percent_applied"),
                    Instant.parse(rs.getString("confirmed_at")), rs.getString("confirmed_by"),
                    rs.getString("reversal_request_key"), rs.getString("reversal_fingerprint"),
                    Optional.ofNullable(rs.getString("reversed_at")).map(Instant::parse).orElse(null),
                    rs.getString("reversed_by"), rs.getString("reversal_reason")),
            rs.getString("request_fingerprint"));
    private static final String CONFIRMATION_COLUMNS = "id, entity_id, work_order_id, operation_sequence, "
            + "work_center_id, request_key, request_fingerprint, actual_minutes, confirmed_on, currency, "
            + "hourly_rate_applied, overhead_percent_applied, confirmed_at, confirmed_by, reversal_request_key, "
            + "reversal_fingerprint, reversed_at, reversed_by, reversal_reason";
    private static final RowMapper<ProductionCostAllocation> COST_ALLOCATION_MAPPER = (rs, row) -> {
        String workflowReference = rs.getString("workflow_reference");
        String postedAt = rs.getString("posted_at");
        return new ProductionCostAllocation(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("work_order_id"), rs.getLong("confirmation_id"), rs.getInt("operation_sequence"),
                CostKind.valueOf(rs.getString("kind")), rs.getString("currency"), rs.getBigDecimal("amount"),
                rs.getBoolean("reversed"), Optional.ofNullable(workflowReference),
                Optional.ofNullable(postedAt).map(Instant::parse));
    };
    private static final RowMapper<OutputReportHeader> OUTPUT_REPORT_HEADER_MAPPER = (rs, row) ->
            new OutputReportHeader(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("work_order_id"),
                    rs.getInt("sequence_number"), rs.getString("request_key"),
                    rs.getString("request_fingerprint"), rs.getDate("business_date").toLocalDate(),
                    Instant.parse(rs.getString("recorded_at")), rs.getString("recorded_by"));
    private static final RowMapper<YieldSourceRow> YIELD_SOURCE_ROW_MAPPER = (rs, row) -> {
        int lineNumber = rs.getInt("line_number");
        Integer nullableLineNumber = rs.wasNull() ? null : lineNumber;
        return new YieldSourceRow(rs.getLong("report_id"), rs.getDate("business_date").toLocalDate(),
                rs.getString("recorded_at"), nullableLineNumber, rs.getLong("sku_id"), rs.getString("sku_code"),
                rs.getString("unit_code"), rs.getString("quantity"), rs.getString("disposition"));
    };

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final WorkOrderService workOrders;
    private final WorkCenterRateService rates;
    private final ObjectProvider<ProductionIssueEvidence> evidenceProvider;
    private final Clock clock;

    /** Creates the production service with local persistence and the optional Workflow-supplied evidence port.
     * @param jdbc transaction-aware Manufacturing persistence
     * @param platform entity access and shared audit
     * @param catalog effective SKU tracking policy
     * @param workOrders public immutable work-order snapshots
     * @param rates effective-dated work-center cost rates
     * @param evidenceProvider optional Inventory evidence port, bound by Workflow in a later slice
     * @param clock deterministic UTC timestamp source
     */
    public JdbcWorkOrderProductionService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                          WorkOrderService workOrders, WorkCenterRateService rates,
                                          ObjectProvider<ProductionIssueEvidence> evidenceProvider, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.workOrders = Objects.requireNonNull(workOrders, "workOrders");
        this.rates = Objects.requireNonNull(rates, "rates");
        this.evidenceProvider = Objects.requireNonNull(evidenceProvider, "evidenceProvider");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public WorkOrder release(Actor actor, long entityId, long workOrderId, String reason) {
        return release(actor, entityId, workOrderId, reason, null, false);
    }

    WorkOrder releaseAsOf(Actor actor, long entityId, long workOrderId, String reason, LocalDate releaseDate) {
        return release(actor, entityId, workOrderId, reason, releaseDate, true);
    }

    private WorkOrder release(Actor actor, long entityId, long workOrderId, String reason,
                              LocalDate requestedReleaseDate, boolean historical) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        Instant requestedAt = null;
        if (historical) {
            Objects.requireNonNull(requestedReleaseDate, "releaseDate");
            requestedAt = clock.instant();
            if (requestedReleaseDate.isAfter(LocalDate.ofInstant(requestedAt, ZoneOffset.UTC))) {
                throw new IllegalArgumentException("Release date cannot be in the future");
            }
        }
        String normalizedReason = normalizeReason(reason);
        WorkOrder current = lockWorkOrder(actor, entityId, workOrderId);
        if (current.state() == WorkOrderState.RELEASED) {
            WorkOrderHistoryEntry latest = current.history().getLast();
            if (normalizedReason.equals(latest.reason())
                    && (!historical || requestedReleaseDate.equals(latest.releaseBusinessDate()))) {
                return current;
            }
            throw new IllegalArgumentException(historical
                    ? "A released work order cannot be retried with different release details"
                    : "A released work order cannot be retried with a different reason");
        }
        if (current.state() != WorkOrderState.DRAFT) {
            throw new IllegalArgumentException("Only a draft work order can be released");
        }

        Instant occurredAt = historical ? requestedAt : clock.instant();
        LocalDate today = LocalDate.ofInstant(occurredAt, ZoneOffset.UTC);
        LocalDate releaseBusinessDate = historical ? requestedReleaseDate : today;
        if (releaseBusinessDate.isAfter(today)) {
            throw new IllegalArgumentException("Release date cannot be in the future");
        }
        List<RouteOperationSnapshot> operations = effectiveRoutingOperations(entityId, current, releaseBusinessDate);
        int changed = jdbc.update("UPDATE manufacturing_work_order SET state = ? WHERE entity_id = ? AND id = ?"
                        + " AND state = ?", WorkOrderState.RELEASED.name(), entityId, workOrderId,
                WorkOrderState.DRAFT.name());
        if (changed != 1) {
            throw new IllegalStateException("Work-order state changed while releasing the draft");
        }
        insertWorkOrderOperations(entityId, workOrderId, operations);
        insertWorkOrderEvent(entityId, workOrderId, current.history().size() + 1, WorkOrderState.DRAFT,
                WorkOrderState.RELEASED, normalizedReason, actor.id(), occurredAt, releaseBusinessDate);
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
                    WorkOrderState.IN_PROGRESS, "First component issue run " + runId, actor.id(), recordedAt, null);
        }
        platform.recordAuditEvent(actor, "Manufacturing component issue run entity " + entityId + " work order "
                + workOrderId + " run " + runId + " lines " + lines.size());
        return loadRun(entityId, runId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public String outputReportRequestFingerprint(Actor actor, long entityId, long workOrderId,
                                                OutputReportRequest request) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        Objects.requireNonNull(request, "request");
        return outputReportFingerprintV2(entityId, workOrderId, request);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public OutputReport recordOutputReport(Actor actor, long entityId, long workOrderId,
                                           OutputReportRequest request) {
        return recordOutputReportInternal(actor, entityId, workOrderId, request, null, List.of(), false);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public OutputReport recordOutputReport(Actor actor, long entityId, long workOrderId,
                                           OutputReportRequest request, String expectedRequestFingerprint,
                                           List<OutputMaterialDispositionEvidenceRef> materialDispositionEvidence) {
        return recordOutputReportInternal(actor, entityId, workOrderId, request, expectedRequestFingerprint,
                materialDispositionEvidence, true);
    }

    /** Records a report after resolving Inventory evidence, then locks its work order and persists one snapshot. */
    private OutputReport recordOutputReportInternal(Actor actor, long entityId, long workOrderId,
                                                    OutputReportRequest request, String expectedRequestFingerprint,
                                                    List<OutputMaterialDispositionEvidenceRef> evidenceReferences,
                                                    boolean workflowEvidenceHandoff) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        Objects.requireNonNull(request, "request");
        String fingerprint = outputReportFingerprintV2(entityId, workOrderId, request);
        if (workflowEvidenceHandoff && (!fingerprint.equals(expectedRequestFingerprint)
                || expectedRequestFingerprint == null || !expectedRequestFingerprint.matches("[0-9a-f]{64}"))) {
            throw new IllegalArgumentException("Output-report parent fingerprint does not match the request");
        }
        if (workflowEvidenceHandoff) {
            evidenceReferences = List.copyOf(Objects.requireNonNull(evidenceReferences,
                    "materialDispositionEvidence"));
        }

        OutputReport existing = findOutputReportByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            OutputReport retry = requireMatchingOutputReportRetry(existing, entityId, workOrderId, fingerprint,
                    request);
            if (workflowEvidenceHandoff) {
                requireMatchingMaterialEvidenceRetry(retry, evidenceReferences);
            }
            return retry;
        }

        List<ResolvedReceipt> receipts = verifiedReceiptLinks(actor, entityId, request);
        List<ResolvedMaterialDisposition> materialEvidence = workflowEvidenceHandoff
                ? verifiedMaterialDispositionEvidence(actor, entityId, request, fingerprint, evidenceReferences)
                : List.of();
        WorkOrder workOrder = lockWorkOrder(actor, entityId, workOrderId);
        existing = findOutputReportByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            OutputReport retry = requireMatchingOutputReportRetry(existing, entityId, workOrderId, fingerprint,
                    request);
            if (workflowEvidenceHandoff) {
                requireMatchingMaterialEvidenceRetry(retry, evidenceReferences);
            }
            return retry;
        }
        if (workOrder.operations().isEmpty()) {
            throw new IllegalStateException("A work order without frozen operations cannot report production output");
        }
        if (workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalArgumentException("Only an in-progress work order can report production output");
        }

        List<OutputTrackingEvidence> trackingEvidence = validateOutputReportLines(actor, entityId, workOrder, request,
                receipts);
        validateInputAllocations(entityId, workOrder, request);
        String currency = platform.legalEntity(actor, entityId).currency();
        Map<Long, ProductionCostAllocation> operationAllocations = validateOperationAllocations(entityId,
                workOrderId, request.operationAllocationIds(), currency);
        boolean operationSharesComplete = validateOperationCostShares(request, operationAllocations,
                workflowEvidenceHandoff);
        List<OutputLineEvidence> outputLineEvidence = outputLineEvidence(request, materialEvidence, trackingEvidence,
                currency, operationSharesComplete, workflowEvidenceHandoff);
        List<OutputOperationCostShare> residualShares = request.residualWipOperationCostShares().stream()
                .map(this::persistedCostShare).toList();
        validateCumulativeOutputQuantity(entityId, workOrder, request);

        int sequenceNumber = nextOutputReportSequence(entityId, workOrderId);
        Instant recordedAt = clock.instant();
        long reportId;
        try {
            reportId = insertOutputReport(entityId, workOrderId, sequenceNumber, request, fingerprint,
                    recordedAt, actor.id());
            insertOutputReportOperationAllocations(entityId, workOrderId, reportId,
                    request.operationAllocationIds());
            insertOutputReportLines(entityId, workOrder, reportId, request, receipts, outputLineEvidence);
            insertOutputReportResidualOperationShares(entityId, workOrderId, reportId, residualShares);
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalArgumentException("Output report conflicts with an existing key or evidence link",
                    exception);
        }
        platform.recordAuditEvent(actor, "Manufacturing output report entity " + entityId + " work order "
                + workOrderId + " report " + reportId + " lines " + request.lines().size());
        return loadOutputReport(entityId, reportId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public OutputReport outputReport(Actor actor, long entityId, long reportId) {
        requireEntityAccess(actor, entityId);
        if (reportId < 1) {
            throw new IllegalArgumentException("Output-report identifier must be positive");
        }
        return loadOutputReport(entityId, reportId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ManufacturingYieldSnapshot yieldSnapshot(Actor actor, long entityId, LocalDate startsOn, LocalDate endsOn,
                                                    Instant generatedAt) {
        Instant sourceSnapshotAt = clock.instant();
        if (entityId < 1 || startsOn == null || endsOn == null || startsOn.isAfter(endsOn) || generatedAt == null
                || generatedAt.isAfter(sourceSnapshotAt)) {
            throw new IllegalArgumentException("Manufacturing yield snapshot scope or generation time is invalid");
        }
        requireEntityAccess(actor, entityId);
        ZoneId entityZone;
        try {
            entityZone = ZoneId.of(platform.entityTimeZone(actor, entityId));
        } catch (DateTimeException exception) {
            throw new IllegalStateException("Legal entity time zone is invalid", exception);
        }
        if (endsOn.isAfter(LocalDate.ofInstant(generatedAt, entityZone))) {
            throw new IllegalArgumentException("Manufacturing yield end date cannot be after its generation date");
        }

        Map<YieldGroupKey, YieldTotals> totals = new TreeMap<>(Comparator.comparingLong(YieldGroupKey::skuId)
                .thenComparing(YieldGroupKey::skuCode).thenComparing(YieldGroupKey::unitCode));
        long currentReportId = 0;
        int expectedLineNumber = 1;
        for (YieldSourceRow sourceLine : loadYieldSourceRows(entityId, startsOn, endsOn)) {
            if (sourceLine.reportId() < 1 || sourceLine.businessDate() == null) {
                throw new IllegalStateException("Persisted output-report header is inconsistent");
            }
            Instant recordedAt = parseYieldRecordedAt(sourceLine.recordedAt());
            if (recordedAt.isAfter(generatedAt)) {
                continue;
            }
            if (sourceLine.reportId() != currentReportId) {
                currentReportId = sourceLine.reportId();
                expectedLineNumber = 1;
            }
            if (sourceLine.lineNumber() == null || sourceLine.lineNumber() != expectedLineNumber) {
                throw new IllegalStateException("Persisted output-report lines are missing or out of order");
            }
            expectedLineNumber++;

            YieldGroupKey key = yieldGroupKey(sourceLine);
            BigDecimal quantity = parseYieldQuantity(sourceLine.quantity());
            OutputDisposition disposition = parseYieldDisposition(sourceLine.disposition());
            totals.computeIfAbsent(key, ignored -> new YieldTotals()).add(disposition, quantity);
        }

        List<ManufacturingYieldRow> rows = totals.entrySet().stream()
                .map(entry -> entry.getValue().toRow(entry.getKey())).toList();
        return new ManufacturingYieldSnapshot(entityId, startsOn, endsOn, generatedAt, sourceSnapshotAt, rows);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public OperationConfirmation confirmOperation(Actor actor, long entityId, long workOrderId,
                                                  OperationConfirmationRequest request) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        Objects.requireNonNull(request, "request");
        WorkOrder workOrder = lockWorkOrder(actor, entityId, workOrderId);
        String fingerprint = confirmationFingerprint(workOrderId, request);
        StoredConfirmation existing = findConfirmationByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            if (!existing.fingerprint().equals(fingerprint)) {
                throw new IllegalArgumentException("Operation confirmation key was reused with different content");
            }
            return loadConfirmation(entityId, existing.header().id());
        }
        if (workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalArgumentException("Only an in-progress work order can confirm operations");
        }
        WorkOrderOperation operation = workOrder.operations().stream()
                .filter(candidate -> candidate.operationSequence() == request.operationSequence())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Operation is not frozen on this work order"));
        Instant confirmedAt = clock.instant();
        LocalDate releaseDate = workOrder.history().stream()
                .filter(event -> event.toState() == WorkOrderState.RELEASED)
                .map(event -> event.releaseBusinessDate() == null
                        ? LocalDate.ofInstant(event.occurredAt(), ZoneOffset.UTC) : event.releaseBusinessDate())
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Work order has no release date"));
        LocalDate today = LocalDate.ofInstant(confirmedAt, ZoneOffset.UTC);
        if (request.confirmedOn().isBefore(releaseDate) || request.confirmedOn().isAfter(today)) {
            throw new IllegalArgumentException("Confirmation date must be on or after release and not in the future");
        }
        Integer activeCount = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_confirmation"
                        + " WHERE entity_id = ? AND work_order_id = ? AND operation_sequence = ? AND active_marker = 1",
                Integer.class, entityId, workOrderId, request.operationSequence());
        if (activeCount != null && activeCount > 0) {
            throw new IllegalArgumentException("Operation already has an active confirmation");
        }

        WorkCenterRate rate = rates.rateInForce(actor, entityId, operation.workCenterId(), request.confirmedOn());
        BigDecimal laborAmount = request.actualMinutes().multiply(rate.hourlyRate())
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        BigDecimal overheadAmount = laborAmount.multiply(rate.overheadPercent())
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        try {
            long confirmationId = insertConfirmation(entityId, workOrderId, operation, request, fingerprint, rate,
                    confirmedAt, actor.id());
            insertAllocation(entityId, workOrderId, confirmationId, request.operationSequence(), CostKind.LABOR,
                    rate.currency(), laborAmount);
            insertAllocation(entityId, workOrderId, confirmationId, request.operationSequence(), CostKind.OVERHEAD,
                    rate.currency(), overheadAmount);
            platform.recordAuditEvent(actor, "Manufacturing operation confirmed entity " + entityId
                    + " work order " + workOrderId + " operation " + request.operationSequence()
                    + " confirmation " + confirmationId);
            return loadConfirmation(entityId, confirmationId);
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalArgumentException("Operation confirmation conflicts with existing evidence", exception);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public OperationConfirmation reverseConfirmation(Actor actor, long entityId, long confirmationId,
                                                     String requestKey, String reason) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        if (confirmationId < 1) {
            throw new IllegalArgumentException("Confirmation identifier must be positive");
        }
        String normalizedKey = normalizeRequestKey(requestKey);
        String normalizedReason = normalizeReversalReason(reason);
        String fingerprint = reversalFingerprint(confirmationId, normalizedReason);
        ConfirmationHeader initial = loadConfirmationHeader(entityId, confirmationId);
        WorkOrder workOrder = lockWorkOrder(actor, entityId, initial.workOrderId());

        StoredConfirmation existing = findConfirmationByReversalRequestKey(entityId, normalizedKey);
        if (existing != null) {
            if (!fingerprint.equals(existing.header().reversalFingerprint())) {
                throw new IllegalArgumentException("Operation reversal key was reused with different content");
            }
            return loadConfirmation(entityId, existing.header().id());
        }
        ConfirmationHeader confirmation = loadConfirmationHeader(entityId, confirmationId);
        if (confirmation.reversalRequestKey() != null) {
            throw new IllegalArgumentException("Operation confirmation has already been reversed");
        }
        if (workOrder.state() == WorkOrderState.COMPLETED) {
            throw new IllegalStateException("A completed work order cannot reverse an operation confirmation");
        }
        Integer markedCount = jdbc.queryForObject("SELECT COUNT(*) FROM manufacturing_operation_cost_allocation"
                        + " WHERE entity_id = ? AND confirmation_id = ? AND workflow_reference IS NOT NULL",
                Integer.class, entityId, confirmationId);
        if (markedCount != null && markedCount > 0) {
            throw new IllegalStateException("A consumed operation confirmation cannot be reversed");
        }
        Instant reversedAt = clock.instant();
        try {
            int changed = jdbc.update("UPDATE manufacturing_operation_confirmation SET active_marker = NULL,"
                            + " reversal_request_key = ?, reversal_fingerprint = ?, reversed_at = ?, reversed_by = ?,"
                            + " reversal_reason = ? WHERE entity_id = ? AND id = ? AND active_marker = 1"
                            + " AND reversal_request_key IS NULL",
                    normalizedKey, fingerprint, reversedAt.toString(), actor.id(), normalizedReason,
                    entityId, confirmationId);
            if (changed != 1) {
                throw new IllegalStateException("Operation confirmation changed while reversing");
            }
            int allocationsChanged = jdbc.update("UPDATE manufacturing_operation_cost_allocation SET reversed = TRUE"
                            + " WHERE entity_id = ? AND confirmation_id = ? AND reversed = FALSE"
                            + " AND workflow_reference IS NULL",
                    entityId, confirmationId);
            if (allocationsChanged != 2) {
                throw new IllegalStateException("Operation confirmation must retain two unconsumed allocations");
            }
            platform.recordAuditEvent(actor, "Manufacturing operation confirmation reversed entity " + entityId
                    + " work order " + workOrder.id() + " confirmation " + confirmationId);
            return loadConfirmation(entityId, confirmationId);
        } catch (DataIntegrityViolationException exception) {
            throw new IllegalArgumentException("Operation reversal conflicts with existing evidence", exception);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public List<ProductionCostAllocation> markAllocationsPosted(Actor actor, long entityId, long workOrderId,
                                                                List<Long> allocationIds,
                                                                String workflowReference) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        Objects.requireNonNull(allocationIds, "allocationIds");
        String reference = normalizeWorkflowReference(workflowReference);
        if (allocationIds.isEmpty()) {
            throw new IllegalArgumentException("At least one production cost allocation must be marked");
        }
        TreeSet<Long> sortedIds = new TreeSet<>();
        for (Long allocationId : allocationIds) {
            if (allocationId == null || allocationId < 1) {
                throw new IllegalArgumentException("Production cost allocation identifiers must be positive");
            }
            if (!sortedIds.add(allocationId)) {
                throw new IllegalArgumentException("Production cost allocation identifiers must be distinct");
            }
        }
        lockWorkOrder(actor, entityId, workOrderId);
        Instant postedAt = clock.instant();
        boolean changedAny = false;
        for (long allocationId : sortedIds) {
            ProductionCostAllocation allocation = loadAllocation(entityId, workOrderId, allocationId);
            if (allocation.reversed()) {
                throw new IllegalArgumentException("Production cost allocation " + allocationId + " is reversed");
            }
            if (allocation.workflowReference().isPresent()) {
                if (!allocation.workflowReference().orElseThrow().equals(reference)) {
                    throw new IllegalArgumentException("Production cost allocation " + allocationId
                            + " is already marked by another Workflow reference");
                }
                continue;
            }
            int updated = jdbc.update("UPDATE manufacturing_operation_cost_allocation SET workflow_reference = ?,"
                            + " posted_at = ?, posted_by = ? WHERE entity_id = ? AND work_order_id = ? AND id = ?"
                            + " AND reversed = FALSE AND workflow_reference IS NULL AND posted_at IS NULL"
                            + " AND posted_by IS NULL",
                    reference, postedAt.toString(), actor.id(), entityId, workOrderId, allocationId);
            if (updated != 1) {
                throw new IllegalStateException("Production cost allocation changed while marking " + allocationId);
            }
            changedAny = true;
        }
        if (changedAny) {
            platform.recordAuditEvent(actor, "Manufacturing cost allocations consumed entity " + entityId
                    + " work order " + workOrderId + " reference " + reference + " ids " + sortedIds);
        }
        return sortedIds.stream().map(id -> loadAllocation(entityId, workOrderId, id)).toList();
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRED)
    public WorkOrder complete(Actor actor, long entityId, long workOrderId) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        WorkOrder workOrder = lockWorkOrder(actor, entityId, workOrderId);
        if (workOrder.state() != WorkOrderState.IN_PROGRESS) {
            throw new IllegalStateException("Only an in-progress work order can be completed");
        }
        if (workOrder.operations().isEmpty()) {
            throw new IllegalStateException("A work order without frozen operations cannot be completed");
        }
        Integer activeConfirmationCount = jdbc.queryForObject("SELECT COUNT(*)"
                        + " FROM manufacturing_operation_confirmation WHERE entity_id = ? AND work_order_id = ?"
                        + " AND active_marker = 1",
                Integer.class, entityId, workOrderId);
        if (activeConfirmationCount == null || activeConfirmationCount != workOrder.operations().size()) {
            throw new IllegalStateException("Every frozen operation must have an active confirmation");
        }
        Integer unconsumedCount = jdbc.queryForObject("SELECT COUNT(*)"
                        + " FROM manufacturing_operation_cost_allocation WHERE entity_id = ? AND work_order_id = ?"
                        + " AND reversed = FALSE AND workflow_reference IS NULL",
                Integer.class, entityId, workOrderId);
        if (unconsumedCount != null && unconsumedCount > 0) {
            throw new IllegalStateException("Every active production cost allocation must be consumed");
        }
        Integer consumedCount = jdbc.queryForObject("SELECT COUNT(*)"
                        + " FROM manufacturing_operation_cost_allocation WHERE entity_id = ? AND work_order_id = ?"
                        + " AND reversed = FALSE AND workflow_reference IS NOT NULL",
                Integer.class, entityId, workOrderId);
        if (consumedCount == null || consumedCount < 1) {
            throw new IllegalStateException("A completed work order requires a consumed output report");
        }
        int changed = jdbc.update("UPDATE manufacturing_work_order SET state = ? WHERE entity_id = ? AND id = ?"
                        + " AND state = ?",
                WorkOrderState.COMPLETED.name(), entityId, workOrderId, WorkOrderState.IN_PROGRESS.name());
        if (changed != 1) {
            throw new IllegalStateException("Work-order state changed while completing production");
        }
        Instant completedAt = clock.instant();
        insertWorkOrderEvent(entityId, workOrderId, workOrder.history().size() + 1, WorkOrderState.IN_PROGRESS,
                WorkOrderState.COMPLETED, null, actor.id(), completedAt, null);
        platform.recordAuditEvent(actor, "Manufacturing work order completed entity " + entityId
                + " work order " + workOrderId);
        return workOrders.workOrder(actor, entityId, workOrderId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public OperationConfirmation confirmation(Actor actor, long entityId, long confirmationId) {
        requireEntityAccess(actor, entityId);
        if (confirmationId < 1) {
            throw new IllegalArgumentException("Confirmation identifier must be positive");
        }
        return loadConfirmation(entityId, confirmationId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, propagation = Propagation.REQUIRED)
    public List<ProductionCostAllocation> costAllocations(Actor actor, long entityId, long workOrderId) {
        requireEntityAccess(actor, entityId);
        requirePositiveWorkOrderId(workOrderId);
        workOrders.workOrder(actor, entityId, workOrderId);
        return loadAllocations(entityId, workOrderId);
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
                                      WorkOrderState toState, String reason, String actorId, Instant occurredAt,
                                      LocalDate releaseBusinessDate) {
        jdbc.update("INSERT INTO manufacturing_work_order_event"
                        + " (entity_id, work_order_id, event_number, from_state, to_state, reason, actor_id, occurred_at,"
                        + " release_business_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, workOrderId, eventNumber, fromState == null ? null : fromState.name(), toState.name(),
                reason, actorId, occurredAt.toString(),
                releaseBusinessDate == null ? null : Date.valueOf(releaseBusinessDate));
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

    /** Finds the immutable confirmation stored under an entity-local request key. */
    private StoredConfirmation findConfirmationByRequestKey(long entityId, String requestKey) {
        List<StoredConfirmation> matches = jdbc.query("SELECT " + CONFIRMATION_COLUMNS
                        + " FROM manufacturing_operation_confirmation WHERE entity_id = ? AND request_key = ?",
                CONFIRMATION_MAPPER, entityId, requestKey);
        return matches.isEmpty() ? null : matches.getFirst();
    }

    /** Finds the immutable confirmation stored under an entity-local reversal key. */
    private StoredConfirmation findConfirmationByReversalRequestKey(long entityId, String requestKey) {
        List<StoredConfirmation> matches = jdbc.query("SELECT " + CONFIRMATION_COLUMNS
                        + " FROM manufacturing_operation_confirmation WHERE entity_id = ? AND reversal_request_key = ?",
                CONFIRMATION_MAPPER, entityId, requestKey);
        return matches.isEmpty() ? null : matches.getFirst();
    }

    /** Loads one entity-owned confirmation header before locking its work order. */
    private ConfirmationHeader loadConfirmationHeader(long entityId, long confirmationId) {
        List<StoredConfirmation> matches = jdbc.query("SELECT " + CONFIRMATION_COLUMNS
                        + " FROM manufacturing_operation_confirmation WHERE entity_id = ? AND id = ?",
                CONFIRMATION_MAPPER, entityId, confirmationId);
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Operation confirmation does not exist for this legal entity");
        }
        return matches.getFirst().header();
    }

    /** Inserts the confirmation header and returns its database-generated identifier. */
    private long insertConfirmation(long entityId, long workOrderId, WorkOrderOperation operation,
                                    OperationConfirmationRequest request, String fingerprint, WorkCenterRate rate,
                                    Instant confirmedAt, String confirmedBy) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_operation_confirmation"
                    + " (entity_id, work_order_id, operation_sequence, work_center_id, request_key,"
                    + " request_fingerprint, actual_minutes, confirmed_on, currency, hourly_rate_applied,"
                    + " overhead_percent_applied, confirmed_at, confirmed_by, active_marker)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, workOrderId);
            statement.setInt(3, request.operationSequence());
            statement.setLong(4, operation.workCenterId());
            statement.setString(5, request.requestKey());
            statement.setString(6, fingerprint);
            statement.setBigDecimal(7, request.actualMinutes());
            statement.setDate(8, Date.valueOf(request.confirmedOn()));
            statement.setString(9, rate.currency());
            statement.setBigDecimal(10, rate.hourlyRate());
            statement.setBigDecimal(11, rate.overheadPercent());
            statement.setString(12, confirmedAt.toString());
            statement.setString(13, confirmedBy);
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null || generatedId.longValue() < 1) {
            throw new IllegalStateException("Database did not return an operation confirmation identifier");
        }
        return generatedId.longValue();
    }

    /** Inserts one generated entity-unique allocation row. */
    private void insertAllocation(long entityId, long workOrderId, long confirmationId, int operationSequence,
                                  CostKind kind, String currency, BigDecimal amount) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_operation_cost_allocation"
                    + " (entity_id, work_order_id, confirmation_id, operation_sequence, kind, currency, amount)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, workOrderId);
            statement.setLong(3, confirmationId);
            statement.setInt(4, operationSequence);
            statement.setString(5, kind.name());
            statement.setString(6, currency);
            statement.setBigDecimal(7, amount);
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null || generatedId.longValue() < 1) {
            throw new IllegalStateException("Database did not return a production cost allocation identifier");
        }
    }

    /** Loads the confirmation with both authoritative allocation rows for its immutable result. */
    private OperationConfirmation loadConfirmation(long entityId, long confirmationId) {
        List<StoredConfirmation> matches = jdbc.query("SELECT " + CONFIRMATION_COLUMNS
                        + " FROM manufacturing_operation_confirmation WHERE entity_id = ? AND id = ?",
                CONFIRMATION_MAPPER, entityId, confirmationId);
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Operation confirmation does not exist for this legal entity");
        }
        ConfirmationHeader header = matches.getFirst().header();
        List<ProductionCostAllocation> allocations = jdbc.query("SELECT id, entity_id, work_order_id,"
                        + " confirmation_id, operation_sequence, kind, currency, amount, reversed,"
                        + " workflow_reference, posted_at FROM manufacturing_operation_cost_allocation"
                        + " WHERE entity_id = ? AND confirmation_id = ? ORDER BY id",
                COST_ALLOCATION_MAPPER, entityId, confirmationId);
        if (allocations.size() != 2) {
            throw new IllegalStateException("Operation confirmation must retain exactly two cost allocations");
        }
        ProductionCostAllocation labor = allocations.stream().filter(allocation -> allocation.kind() == CostKind.LABOR)
                .findFirst().orElseThrow(() -> new IllegalStateException("Labor allocation is missing"));
        ProductionCostAllocation overhead = allocations.stream()
                .filter(allocation -> allocation.kind() == CostKind.OVERHEAD)
                .findFirst().orElseThrow(() -> new IllegalStateException("Overhead allocation is missing"));
        Optional<OperationReversal> reversal = Optional.ofNullable(header.reversalRequestKey())
                .map(requestKey -> new OperationReversal(requestKey, header.reversalReason(), header.reversedAt(),
                        header.reversedBy()));
        return new OperationConfirmation(header.id(), header.entityId(), header.workOrderId(),
                header.operationSequence(), header.workCenterId(), header.actualMinutes(), header.confirmedOn(),
                header.currency(), header.hourlyRateApplied(), header.overheadPercentApplied(), labor.allocationId(),
                labor.amount(), overhead.allocationId(), overhead.amount(), header.confirmedAt(), header.confirmedBy(),
                reversal);
    }

    /** Loads one entity/order-owned allocation so marking cannot cross order or entity boundaries. */
    private ProductionCostAllocation loadAllocation(long entityId, long workOrderId, long allocationId) {
        List<ProductionCostAllocation> matches = jdbc.query("SELECT id, entity_id, work_order_id, confirmation_id,"
                        + " operation_sequence, kind, currency, amount, reversed, workflow_reference, posted_at"
                        + " FROM manufacturing_operation_cost_allocation WHERE entity_id = ? AND work_order_id = ?"
                        + " AND id = ?",
                COST_ALLOCATION_MAPPER, entityId, workOrderId, allocationId);
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Production cost allocation " + allocationId
                    + " does not exist for this work order and legal entity");
        }
        return matches.getFirst();
    }

    /** Reads all stored cost rows for a work order in stable allocation-id order. */
    private List<ProductionCostAllocation> loadAllocations(long entityId, long workOrderId) {
        return List.copyOf(jdbc.query("SELECT id, entity_id, work_order_id, confirmation_id, operation_sequence,"
                        + " kind, currency, amount, reversed, workflow_reference, posted_at"
                        + " FROM manufacturing_operation_cost_allocation WHERE entity_id = ? AND work_order_id = ?"
                        + " ORDER BY id", COST_ALLOCATION_MAPPER, entityId, workOrderId));
    }

    /** Hashes canonical confirmation content without including the replaying actor. */
    private String confirmationFingerprint(long workOrderId, OperationConfirmationRequest request) {
        String content = workOrderId + "\n" + request.operationSequence() + "\n"
                + request.actualMinutes().stripTrailingZeros().toPlainString() + "\n" + request.confirmedOn();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /** Hashes canonical reversal content without including the replaying actor or request key. */
    private String reversalFingerprint(long confirmationId, String reason) {
        String content = confirmationId + "\n" + reason;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /** Trims and validates an entity-local operation reversal key. */
    private String normalizeRequestKey(String requestKey) {
        Objects.requireNonNull(requestKey, "requestKey");
        String normalized = requestKey.trim();
        if (!normalized.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}")) {
            throw new IllegalArgumentException("Operation reversal key must contain 1–80 safe characters");
        }
        return normalized;
    }

    /** Trims and bounds an operator explanation for reversing a confirmation. */
    private String normalizeReversalReason(String reason) {
        Objects.requireNonNull(reason, "reason");
        String normalized = reason.trim();
        if (normalized.isBlank() || normalized.length() > 200
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Operation reversal reason must contain 1–200 printable characters");
        }
        return normalized;
    }

    /** Trims and validates an opaque Workflow output-report reference. */
    private String normalizeWorkflowReference(String workflowReference) {
        Objects.requireNonNull(workflowReference, "workflowReference");
        String normalized = workflowReference.trim();
        if (normalized.isBlank() || normalized.length() > 100
                || normalized.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Workflow reference must contain 1–100 printable characters");
        }
        return normalized;
    }

    /** Reads any previously accepted report before resolving optional Inventory receipt evidence. */
    private OutputReport findOutputReportByRequestKey(long entityId, String requestKey) {
        List<Long> ids = jdbc.query("SELECT id FROM manufacturing_output_report"
                        + " WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> rs.getLong("id"), entityId, requestKey);
        return ids.isEmpty() ? null : loadOutputReport(entityId, ids.getFirst());
    }

    /** Rejects changed payloads while retaining replay support for immutable reports written with v1 fingerprints. */
    private OutputReport requireMatchingOutputReportRetry(OutputReport existing, long entityId, long workOrderId,
                                                          String fingerprint, OutputReportRequest request) {
        if (existing.workOrderId() != workOrderId) {
            throw new IllegalArgumentException("Output-report request key was already used with different content");
        }
        if (existing.requestFingerprint().equals(fingerprint)) {
            return existing;
        }
        if (hasNoAcceptedOutputEvidence(request)
                && existing.requestFingerprint().equals(outputReportFingerprintV1(entityId, workOrderId, request))) {
            return existing;
        }
        throw new IllegalArgumentException("Output-report request key was already used with different content");
    }

    /** Requires a Workflow retry to present the exact event/source/hash references already stored on the report. */
    private void requireMatchingMaterialEvidenceRetry(OutputReport report,
                                                      List<OutputMaterialDispositionEvidenceRef> references) {
        Comparator<OutputMaterialDispositionEvidenceRef> order = Comparator
                .comparingInt(OutputMaterialDispositionEvidenceRef::outputLineNumber)
                .thenComparingLong(OutputMaterialDispositionEvidenceRef::issueMovementId)
                .thenComparingInt(OutputMaterialDispositionEvidenceRef::issueLineNumber)
                .thenComparing(OutputMaterialDispositionEvidenceRef::requestHash)
                .thenComparingLong(OutputMaterialDispositionEvidenceRef::workflowEventId);
        List<OutputMaterialDispositionEvidenceRef> expected = references.stream().sorted(order).toList();
        List<OutputMaterialDispositionEvidenceRef> persisted = new ArrayList<>();
        for (OutputReportLine line : report.lines()) {
            for (OutputMaterialDispositionEvidence evidence : line.materialDispositionEvidence()) {
                persisted.add(new OutputMaterialDispositionEvidenceRef(line.lineNumber(), evidence.workflowEventId(),
                        evidence.issueMovementId(), evidence.issueLineNumber(), evidence.quantity(),
                        evidence.requestHash()));
            }
        }
        persisted.sort(order);
        if (persisted.size() != expected.size()) {
            throw new IllegalArgumentException("Output-report retry changes its Workflow material evidence");
        }
        for (int index = 0; index < persisted.size(); index++) {
            OutputMaterialDispositionEvidenceRef saved = persisted.get(index);
            OutputMaterialDispositionEvidenceRef requested = expected.get(index);
            if (saved.outputLineNumber() != requested.outputLineNumber()
                    || saved.workflowEventId() != requested.workflowEventId()
                    || saved.issueMovementId() != requested.issueMovementId()
                    || saved.issueLineNumber() != requested.issueLineNumber()
                    || saved.baseQuantity().compareTo(requested.baseQuantity()) != 0
                    || !saved.requestHash().equals(requested.requestHash())) {
                throw new IllegalArgumentException("Output-report retry changes its Workflow material evidence");
            }
        }
    }

    /** Resolves receipt facts through the Workflow-supplied Inventory evidence port before locking the work order. */
    private List<ResolvedReceipt> verifiedReceiptLinks(Actor actor, long entityId, OutputReportRequest request) {
        TreeSet<Long> movementIds = new TreeSet<>();
        for (OutputReportLineRequest line : request.lines()) {
            line.receipts().forEach(receipt -> movementIds.add(receipt.movementId()));
        }
        if (movementIds.isEmpty()) {
            return List.of();
        }
        ProductionIssueEvidence evidence = evidenceProvider.getIfAvailable();
        if (evidence == null) {
            throw new IllegalStateException("Inventory receipt evidence is unavailable");
        }
        Map<Long, ProductionIssueSnapshot> movements = new TreeMap<>();
        for (long movementId : movementIds) {
            Optional<ProductionIssueSnapshot> result = Objects.requireNonNull(
                    evidence.issueMovement(actor, entityId, movementId), "Inventory evidence result");
            ProductionIssueSnapshot movement = result.orElseThrow(() ->
                    new IllegalArgumentException("Inventory receipt movement does not exist for this legal entity"));
            if (movement.id() != movementId || movement.entityId() != entityId
                    || !"RECEIPT".equals(movement.sourceType()) || !"POSTED".equals(movement.status())) {
                throw new IllegalArgumentException("Movement is not a posted receipt for this legal entity");
            }
            movements.put(movementId, movement);
        }

        String currency = platform.legalEntity(actor, entityId).currency();
        List<ResolvedReceipt> resolved = new ArrayList<>();
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            OutputReportLineRequest outputLine = request.lines().get(lineIndex);
            if (!outputLine.receipts().isEmpty() && outputLine.disposition() != OutputDisposition.GOOD) {
                throw new IllegalArgumentException("Only good output can link a finished Inventory receipt");
            }
            ProductionIssueLineSnapshot[] receiptLines = new ProductionIssueLineSnapshot[outputLine.receipts().size()];
            for (int receiptIndex = 0; receiptIndex < outputLine.receipts().size(); receiptIndex++) {
                OutputReportReceiptRequest receiptRequest = outputLine.receipts().get(receiptIndex);
                ProductionIssueSnapshot movement = movements.get(receiptRequest.movementId());
                ProductionIssueLineSnapshot receiptLine = movement.lines().stream()
                        .filter(line -> line.lineNumber() == receiptRequest.movementLineNumber())
                        .findFirst().orElseThrow(() -> new IllegalArgumentException(
                                "Inventory receipt line does not exist in the selected movement"));
                if (receiptLine.fromBinId() != null || receiptLine.toBinId() == null
                        || receiptLine.toBinCode() == null || receiptLine.skuId() != outputLine.skuId()
                        || !receiptLine.unitCode().equals(outputLine.unitCode())) {
                    throw new IllegalArgumentException("Inventory receipt line does not match the reported output");
                }
                receiptLines[receiptIndex] = receiptLine;
            }
            for (int receiptIndex = 0; receiptIndex < outputLine.receipts().size(); receiptIndex++) {
                OutputReportReceiptRequest receiptRequest = outputLine.receipts().get(receiptIndex);
                ProductionIssueSnapshot movement = movements.get(receiptRequest.movementId());
                ProductionIssueLineSnapshot receiptLine = receiptLines[receiptIndex];
                resolved.add(new ResolvedReceipt(lineIndex + 1, new OutputReportReceiptLink(movement.id(),
                        receiptLine.lineNumber(), receiptLine.skuId(), receiptLine.skuCode(), receiptLine.unitCode(),
                        receiptLine.quantity(), currency, receiptLine.unitCost(), receiptLine.extendedCost(),
                        movement.movementDate(), receiptLine.toBinId(), receiptLine.toBinCode(),
                        receiptLine.batchCode(), receiptLine.serialCode())));
            }
        }
        return List.copyOf(resolved);
    }

    /** Reads and verifies each Workflow reference against its exact Inventory production disposition before locking. */
    private List<ResolvedMaterialDisposition> verifiedMaterialDispositionEvidence(
            Actor actor, long entityId, OutputReportRequest request, String parentFingerprint,
            List<OutputMaterialDispositionEvidenceRef> evidenceReferences) {
        List<MaterialAllocationTarget> targets = new ArrayList<>();
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            int reportLineNumber = lineIndex + 1;
            for (OutputReportInputAllocationRequest allocation : request.lines().get(lineIndex).inputAllocations()) {
                targets.add(new MaterialAllocationTarget(reportLineNumber,
                        request.lines().get(lineIndex).disposition(), allocation));
            }
        }
        if (evidenceReferences.size() != targets.size()) {
            throw new IllegalArgumentException("Workflow material evidence must match every input allocation exactly");
        }
        if (evidenceReferences.isEmpty()) {
            return List.of();
        }
        ProductionIssueEvidence evidence = evidenceProvider.getIfAvailable();
        if (evidence == null) {
            throw new IllegalStateException("Inventory material-disposition evidence is unavailable");
        }

        List<OutputMaterialDispositionEvidenceRef> orderedReferences = evidenceReferences.stream()
                .sorted(Comparator.comparingInt(OutputMaterialDispositionEvidenceRef::outputLineNumber)
                        .thenComparingLong(OutputMaterialDispositionEvidenceRef::issueMovementId)
                        .thenComparingInt(OutputMaterialDispositionEvidenceRef::issueLineNumber)
                        .thenComparing(OutputMaterialDispositionEvidenceRef::requestHash)
                        .thenComparingLong(OutputMaterialDispositionEvidenceRef::workflowEventId))
                .toList();
        Set<Long> workflowEventIds = new HashSet<>();
        List<ResolvedMaterialDisposition> resolved = new ArrayList<>(orderedReferences.size());
        for (OutputMaterialDispositionEvidenceRef reference : orderedReferences) {
            List<MaterialAllocationTarget> matches = targets.stream()
                    .filter(target -> target.outputLineNumber() == reference.outputLineNumber()
                            && target.allocation().movementId() == reference.issueMovementId()
                            && target.allocation().movementLineNumber() == reference.issueLineNumber()
                            && target.allocation().quantity().compareTo(reference.baseQuantity()) == 0)
                    .filter(target -> outputMaterialDispositionHash(parentFingerprint, target.outputLineNumber(),
                            target.disposition(), target.allocation()).equals(reference.requestHash()))
                    .toList();
            if (matches.size() != 1 || !workflowEventIds.add(reference.workflowEventId())) {
                throw new IllegalArgumentException("Workflow material evidence does not match an input allocation");
            }
            MaterialAllocationTarget target = matches.getFirst();
            targets.remove(target);
            String expectedHash = reference.requestHash();
            Optional<ProductionWipDispositionSnapshot> inventoryEvent = Objects.requireNonNull(
                    evidence.wipDispositionEvent(actor, entityId, reference.workflowEventId(),
                            reference.issueMovementId(), reference.issueLineNumber()), "Inventory evidence result");
            if (inventoryEvent.isEmpty()) {
                resolved.add(new ResolvedMaterialDisposition(reference.outputLineNumber(),
                        new OutputMaterialDispositionEvidence(reference.workflowEventId(), reference.issueMovementId(),
                                reference.issueLineNumber(), Optional.empty(), reference.baseQuantity(),
                                reference.requestHash(), Optional.empty())));
                continue;
            }
            ProductionWipDispositionSnapshot event = inventoryEvent.get();
            if (event.entityId() != entityId || event.workflowEventId() != reference.workflowEventId()
                    || event.issueMovementId() != reference.issueMovementId()
                    || event.issueLineNumber() != reference.issueLineNumber()
                    || event.kind() != ProductionWipDispositionKind.PRODUCTION
                    || event.outcome() != ProductionWipDispositionOutcome.ALLOCATED || event.movementId() != null
                    || event.quantity().compareTo(reference.baseQuantity()) != 0
                    || !event.requestHash().equals(expectedHash)) {
                throw new IllegalStateException("Inventory material-disposition event does not match Workflow evidence");
            }
            OutputMaterialDispositionEvidence persisted = new OutputMaterialDispositionEvidence(
                    event.workflowEventId(), event.issueMovementId(), event.issueLineNumber(),
                    Optional.of(event.sequence()), event.quantity(), event.requestHash(),
                    Optional.of(event.allocatedSourceCost()));
            resolved.add(new ResolvedMaterialDisposition(reference.outputLineNumber(), persisted));
        }
        if (!targets.isEmpty()) {
            throw new IllegalArgumentException("Workflow material evidence omits an input allocation");
        }
        return List.copyOf(resolved);
    }

    /** Hashes one fixed ASCII per-allocation preimage bound to the complete canonical report request. */
    private String outputMaterialDispositionHash(String parentFingerprint, int outputLineNumber,
                                                 OutputDisposition disposition,
                                                 OutputReportInputAllocationRequest allocation) {
        StringBuilder content = new StringBuilder();
        appendFingerprintRecord(content, "schemaVersion", "1");
        appendFingerprintRecord(content, "reportRequestFingerprint", parentFingerprint);
        appendFingerprintRecord(content, "outputLineNumber", Integer.toString(outputLineNumber));
        appendFingerprintRecord(content, "disposition", disposition.name());
        appendFingerprintRecord(content, "productionRunId", Long.toString(allocation.productionRunId()));
        appendFingerprintRecord(content, "productionRunLineNumber",
                Integer.toString(allocation.productionRunLineNumber()));
        appendFingerprintRecord(content, "issueMovementId", Long.toString(allocation.movementId()));
        appendFingerprintRecord(content, "issueLineNumber", Integer.toString(allocation.movementLineNumber()));
        appendFingerprintRecord(content, "baseQuantity", canonicalQuantity(allocation.quantity()));
        return sha256Fingerprint(content.toString());
    }

    /** Verifies frozen SKU identity and returns the effective Catalog policy with each pre-receipt identity. */
    private List<OutputTrackingEvidence> validateOutputReportLines(Actor actor, long entityId, WorkOrder workOrder,
                                                                    OutputReportRequest request,
                                                                    List<ResolvedReceipt> receipts) {
        Map<Integer, BigDecimal> receivedByLine = new HashMap<>();
        for (ResolvedReceipt receipt : receipts) {
            receivedByLine.merge(receipt.reportLineNumber(), receipt.link().quantity(), BigDecimal::add);
        }
        Set<String> reportSerialCodes = new HashSet<>();
        List<OutputTrackingEvidence> trackingEvidence = new ArrayList<>(request.lines().size());
        for (int index = 0; index < request.lines().size(); index++) {
            OutputReportLineRequest line = request.lines().get(index);
            if (line.skuId() != workOrder.skuId() || !line.unitCode().equals(workOrder.unitCode())) {
                throw new IllegalArgumentException("Output SKU or base unit does not match the frozen work order");
            }
            BigDecimal received = receivedByLine.getOrDefault(index + 1, BigDecimal.ZERO);
            if (received.compareTo(line.quantity()) > 0) {
                throw new IllegalArgumentException("Linked receipt quantity exceeds reported good output");
            }
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            OutputTrackingIdentityRequest identity = line.producedIdentity();
            OutputTrackingEvidence tracking = new OutputTrackingEvidence(sku.trackingPolicy(), identity.lotCode(),
                    identity.expiryDate(), identity.serialCodes());
            if (sku.trackingPolicy() == TrackingPolicy.SERIAL) {
                int serialCount;
                try {
                    serialCount = line.quantity().intValueExact();
                } catch (ArithmeticException exception) {
                    throw new IllegalArgumentException("Serial-tracked output quantity must be a whole number", exception);
                }
                if (tracking.serialCodes().size() != serialCount) {
                    throw new IllegalArgumentException("Every serial-tracked output unit requires one serial identity");
                }
                for (String serialCode : tracking.serialCodes()) {
                    if (!reportSerialCodes.add(serialCode)) {
                        throw new IllegalArgumentException("A produced serial identity can appear only once per report");
                    }
                }
            }
            validateReceiptTracking(index + 1, tracking, receipts);
            trackingEvidence.add(tracking);
        }
        return List.copyOf(trackingEvidence);
    }

    /** Prevents already-posted receipt links from contradicting the captured produced identity. */
    private void validateReceiptTracking(int reportLineNumber, OutputTrackingEvidence tracking,
                                         List<ResolvedReceipt> receipts) {
        Set<String> expectedSerials = new HashSet<>(tracking.serialCodes());
        Set<String> linkedSerials = new HashSet<>();
        for (ResolvedReceipt receipt : receipts) {
            if (receipt.reportLineNumber() != reportLineNumber) {
                continue;
            }
            OutputReportReceiptLink link = receipt.link();
            if (tracking.policy() == TrackingPolicy.BULK
                    && (!"@BULK".equals(link.batchCode()) || link.serialCode() != null)) {
                throw new IllegalArgumentException("Bulk receipt identity does not match the output SKU policy");
            }
            if (tracking.policy() == TrackingPolicy.LOT
                    && (!tracking.lotCode().orElseThrow().equals(link.batchCode()) || link.serialCode() != null)) {
                throw new IllegalArgumentException("Lot receipt identity does not match the produced output lot");
            }
            if (tracking.policy() == TrackingPolicy.SERIAL
                    && (link.serialCode() == null || !expectedSerials.contains(link.serialCode())
                    || !link.serialCode().equals(link.batchCode())
                    || !linkedSerials.add(link.serialCode()) || link.quantity().compareTo(BigDecimal.ONE) != 0)) {
                throw new IllegalArgumentException("Serial receipt identity does not match the produced output serials");
            }
        }
    }

    /** Checks every source allocation against the immutable run-line snapshot and remaining allocated quantity. */
    private void validateInputAllocations(long entityId, WorkOrder workOrder, OutputReportRequest request) {
        Map<SourceLineKey, SourceRunLine> sourceLines = new TreeMap<>(Comparator
                .comparingLong(SourceLineKey::productionRunId)
                .thenComparingInt(SourceLineKey::lineNumber));
        Map<SourceLineKey, BigDecimal> requestedBySource = new HashMap<>();
        for (OutputReportLineRequest outputLine : request.lines()) {
            for (OutputReportInputAllocationRequest allocation : outputLine.inputAllocations()) {
                SourceLineKey key = new SourceLineKey(allocation.productionRunId(),
                        allocation.productionRunLineNumber());
                SourceRunLine source = sourceLines.computeIfAbsent(key,
                        ignored -> loadSourceRunLine(entityId, workOrder.id(), key));
                if (source.movementId() != allocation.movementId()
                        || source.movementLineNumber() != allocation.movementLineNumber()) {
                    throw new IllegalArgumentException("Input allocation movement line does not match its run line");
                }
                requestedBySource.merge(key, allocation.quantity(), BigDecimal::add);
            }
        }
        for (Map.Entry<SourceLineKey, BigDecimal> requested : requestedBySource.entrySet()) {
            SourceLineKey key = requested.getKey();
            List<BigDecimal> priorQuantities = jdbc.query("SELECT quantity"
                            + " FROM manufacturing_output_report_input_allocation WHERE entity_id = ?"
                            + " AND work_order_id = ? AND production_run_id = ? AND production_run_line_number = ?",
                    (rs, row) -> new BigDecimal(rs.getString("quantity")), entityId, workOrder.id(),
                    key.productionRunId(), key.lineNumber());
            BigDecimal prior = priorQuantities.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
            if (prior.add(requested.getValue()).compareTo(sourceLines.get(key).quantity()) > 0) {
                throw new IllegalArgumentException("Output reports exceed the available source run-line quantity");
            }
        }
    }

    /** Reads a run line only when its immutable run belongs to the requested work order and entity. */
    private SourceRunLine loadSourceRunLine(long entityId, long workOrderId, SourceLineKey key) {
        List<SourceRunLine> matches = jdbc.query("SELECT l.movement_id, l.movement_line_number, l.quantity"
                        + " FROM manufacturing_production_run_line l JOIN manufacturing_production_run r"
                        + " ON r.id = l.production_run_id AND r.entity_id = l.entity_id"
                        + " AND r.work_order_id = l.work_order_id WHERE r.entity_id = ? AND r.work_order_id = ?"
                        + " AND r.id = ? AND l.line_number = ?",
                (rs, row) -> new SourceRunLine(rs.getLong("movement_id"), rs.getInt("movement_line_number"),
                        new BigDecimal(rs.getString("quantity"))), entityId, workOrderId,
                key.productionRunId(), key.lineNumber());
        if (matches.isEmpty()) {
            throw new IllegalArgumentException("Input allocation must reference a run line from this work order");
        }
        return matches.getFirst();
    }

    /** Requires distinct, active, same-currency operation allocations not referenced by an earlier report. */
    private Map<Long, ProductionCostAllocation> validateOperationAllocations(long entityId, long workOrderId,
                                                                             List<Long> allocationIds,
                                                                             String functionalCurrency) {
        Map<Long, ProductionCostAllocation> allocations = new HashMap<>();
        for (long allocationId : allocationIds) {
            ProductionCostAllocation allocation = loadAllocation(entityId, workOrderId, allocationId);
            if (allocation.reversed() || allocation.workflowReference().isPresent()
                    || !allocation.currency().equals(functionalCurrency)) {
                throw new IllegalArgumentException("Output report must reference active, unconsumed operation costs");
            }
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM"
                            + " manufacturing_output_report_operation_allocation"
                            + " WHERE entity_id = ? AND operation_allocation_id = ?",
                    Integer.class, entityId, allocationId);
            if (count != null && count > 0) {
                throw new IllegalArgumentException("Operation allocation is already linked to an output report");
            }
            allocations.put(allocationId, allocation);
        }
        return Map.copyOf(allocations);
    }

    /** Conserves every referenced operation allocation across output lines and residual WIP exactly. */
    private boolean validateOperationCostShares(OutputReportRequest request,
                                                Map<Long, ProductionCostAllocation> allocations,
                                                boolean workflowEvidenceHandoff) {
        boolean hasShares = !request.residualWipOperationCostShares().isEmpty()
                || request.lines().stream().anyMatch(line -> !line.operationCostShares().isEmpty());
        if (!hasShares && !workflowEvidenceHandoff) {
            return request.operationAllocationIds().isEmpty();
        }
        Map<Long, BigDecimal> amountsByAllocation = new HashMap<>();
        Set<Long> referencedIds = new HashSet<>();
        for (OutputReportLineRequest line : request.lines()) {
            for (OutputOperationCostShareRequest share : line.operationCostShares()) {
                referencedIds.add(share.allocationId());
                amountsByAllocation.merge(share.allocationId(), share.amount(), BigDecimal::add);
            }
        }
        for (OutputOperationCostShareRequest share : request.residualWipOperationCostShares()) {
            referencedIds.add(share.allocationId());
            amountsByAllocation.merge(share.allocationId(), share.amount(), BigDecimal::add);
        }
        if (!referencedIds.equals(new HashSet<>(request.operationAllocationIds()))) {
            throw new IllegalArgumentException("Operation-allocation IDs must exactly match all cost-share references");
        }
        for (long allocationId : request.operationAllocationIds()) {
            ProductionCostAllocation allocation = allocations.get(allocationId);
            BigDecimal allocated = amountsByAllocation.get(allocationId);
            if (allocation == null || allocated == null || allocated.compareTo(allocation.amount()) != 0) {
                throw new IllegalArgumentException("Operation-cost shares must conserve the authoritative allocation");
            }
        }
        return true;
    }

    /** Builds immutable per-line values from only verified source costs and validated operation shares. */
    private List<OutputLineEvidence> outputLineEvidence(OutputReportRequest request,
                                                        List<ResolvedMaterialDisposition> materialEvidence,
                                                        List<OutputTrackingEvidence> trackingEvidence,
                                                        String functionalCurrency, boolean operationSharesComplete,
                                                        boolean workflowEvidenceHandoff) {
        List<OutputLineEvidence> results = new ArrayList<>(request.lines().size());
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            OutputReportLineRequest line = request.lines().get(lineIndex);
            int reportLineNumber = lineIndex + 1;
            List<OutputMaterialDispositionEvidence> lineMaterialEvidence = materialEvidence.stream()
                    .filter(evidence -> evidence.reportLineNumber() == reportLineNumber)
                    .map(ResolvedMaterialDisposition::evidence).toList();
            boolean materialEvidenceComplete = line.inputAllocations().isEmpty()
                    || workflowEvidenceHandoff && lineMaterialEvidence.size() == line.inputAllocations().size();
            boolean materialCostComplete = lineMaterialEvidence.stream()
                    .allMatch(evidence -> evidence.allocatedSourceCost().isPresent());
            boolean available = line.disposition() == OutputDisposition.GOOD && materialEvidenceComplete
                    && materialCostComplete && operationSharesComplete;
            BigDecimal acceptedAmount = lineMaterialEvidence.stream()
                    .flatMap(evidence -> evidence.allocatedSourceCost().stream())
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            List<OutputOperationCostShare> operationShares = line.operationCostShares().stream()
                    .map(this::persistedCostShare).toList();
            for (OutputOperationCostShare share : operationShares) {
                acceptedAmount = acceptedAmount.add(share.amount());
            }
            Optional<AcceptedOutputValue> acceptedValue = available
                    ? Optional.of(new AcceptedOutputValue(functionalCurrency, acceptedAmount.setScale(2)))
                    : Optional.empty();
            results.add(new OutputLineEvidence(available ? OutputValueAvailability.AVAILABLE
                    : OutputValueAvailability.UNAVAILABLE, acceptedValue, trackingEvidence.get(lineIndex),
                    lineMaterialEvidence, operationShares));
        }
        return List.copyOf(results);
    }

    /** Converts a validated exact-cent request share to its canonical two-decimal persisted value. */
    private OutputOperationCostShare persistedCostShare(OutputOperationCostShareRequest share) {
        return new OutputOperationCostShare(share.allocationId(), share.amount().setScale(2));
    }

    /** Counts good, scrap, and rework once against the planned output quantity. */
    private void validateCumulativeOutputQuantity(long entityId, WorkOrder workOrder, OutputReportRequest request) {
        List<BigDecimal> priorQuantities = jdbc.query("SELECT quantity FROM manufacturing_output_report_line"
                        + " WHERE entity_id = ? AND work_order_id = ?",
                (rs, row) -> new BigDecimal(rs.getString("quantity")), entityId, workOrder.id());
        BigDecimal cumulative = priorQuantities.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        for (OutputReportLineRequest line : request.lines()) {
            cumulative = cumulative.add(line.quantity());
        }
        if (cumulative.compareTo(workOrder.quantity()) > 0) {
            throw new IllegalArgumentException("Cumulative good, scrap, and rework output exceeds the work order");
        }
    }

    /** Allocates the next per-work-order output-report sequence under the work-order row lock. */
    private int nextOutputReportSequence(long entityId, long workOrderId) {
        Integer sequence = jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number), 0) + 1"
                + " FROM manufacturing_output_report WHERE entity_id = ? AND work_order_id = ?",
                Integer.class, entityId, workOrderId);
        if (sequence == null || sequence < 1) {
            throw new IllegalStateException("Output-report sequence cannot be allocated");
        }
        return sequence;
    }

    /** Inserts the immutable output-report header and returns its generated identifier. */
    private long insertOutputReport(long entityId, long workOrderId, int sequenceNumber, OutputReportRequest request,
                                    String fingerprint, Instant recordedAt, String recordedBy) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO manufacturing_output_report"
                    + " (entity_id, work_order_id, sequence_number, request_key, request_fingerprint, business_date,"
                    + " recorded_at, recorded_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, workOrderId);
            statement.setInt(3, sequenceNumber);
            statement.setString(4, request.requestKey());
            statement.setString(5, fingerprint);
            statement.setDate(6, Date.valueOf(request.businessDate()));
            statement.setString(7, recordedAt.toString());
            statement.setString(8, recordedBy);
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return an output-report identifier");
        }
        return generatedId.longValue();
    }

    /** Persists report lines and immutable source, value, tracking and optional receipt evidence. */
    private void insertOutputReportLines(long entityId, WorkOrder workOrder, long reportId,
                                         OutputReportRequest request, List<ResolvedReceipt> receipts,
                                         List<OutputLineEvidence> outputLineEvidence) {
        for (int index = 0; index < request.lines().size(); index++) {
            int reportLineNumber = index + 1;
            OutputReportLineRequest line = request.lines().get(index);
            OutputLineEvidence lineEvidence = outputLineEvidence.get(index);
            OutputTrackingEvidence tracking = lineEvidence.trackingEvidence();
            AcceptedOutputValue acceptedValue = lineEvidence.acceptedValue().orElse(null);
            jdbc.update("INSERT INTO manufacturing_output_report_line"
                            + " (entity_id, work_order_id, output_report_id, line_number, sku_id, sku_code, unit_code,"
                            + " quantity, disposition, value_availability, accepted_value_currency,"
                            + " accepted_value_amount, tracking_policy, tracking_lot_code, tracking_expiry_date)"
                            + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, workOrder.id(), reportId, reportLineNumber, workOrder.skuId(), workOrder.skuCode(),
                    workOrder.unitCode(), line.quantity().toPlainString(), line.disposition().name(),
                    lineEvidence.valueAvailability().name(), acceptedValue == null ? null
                            : acceptedValue.functionalCurrency(), acceptedValue == null ? null
                            : acceptedValue.amount().toPlainString(), tracking.policy().name(),
                    tracking.lotCode().orElse(null), tracking.expiryDate().map(Date::valueOf).orElse(null));
            for (int allocationIndex = 0; allocationIndex < line.inputAllocations().size(); allocationIndex++) {
                OutputReportInputAllocationRequest allocation = line.inputAllocations().get(allocationIndex);
                jdbc.update("INSERT INTO manufacturing_output_report_input_allocation"
                                + " (entity_id, work_order_id, output_report_id, report_line_number, allocation_number,"
                                + " production_run_id, production_run_line_number, movement_id, movement_line_number,"
                                + " quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, workOrder.id(), reportId, reportLineNumber, allocationIndex + 1,
                        allocation.productionRunId(), allocation.productionRunLineNumber(), allocation.movementId(),
                        allocation.movementLineNumber(), allocation.quantity().toPlainString());
            }
            for (int evidenceIndex = 0; evidenceIndex < lineEvidence.materialDispositionEvidence().size();
                 evidenceIndex++) {
                OutputMaterialDispositionEvidence evidence = lineEvidence.materialDispositionEvidence()
                        .get(evidenceIndex);
                jdbc.update("INSERT INTO manufacturing_output_report_material_evidence"
                                + " (entity_id, work_order_id, output_report_id, report_line_number, evidence_number,"
                                + " workflow_event_id, issue_movement_id, issue_line_number, inventory_sequence,"
                                + " quantity, request_hash, allocated_source_cost)"
                                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, workOrder.id(), reportId, reportLineNumber, evidenceIndex + 1,
                        evidence.workflowEventId(), evidence.issueMovementId(), evidence.issueLineNumber(),
                        evidence.inventorySequence().orElse(null), evidence.quantity().toPlainString(),
                        evidence.requestHash(),
                        evidence.allocatedSourceCost().map(BigDecimal::toPlainString).orElse(null));
            }
            for (OutputOperationCostShare share : lineEvidence.operationCostShares()) {
                jdbc.update("INSERT INTO manufacturing_output_report_operation_cost_share"
                                + " (entity_id, work_order_id, output_report_id, report_line_number,"
                                + " operation_allocation_id, amount) VALUES (?, ?, ?, ?, ?, ?)",
                        entityId, workOrder.id(), reportId, reportLineNumber, share.allocationId(),
                        share.amount().toPlainString());
            }
            for (int serialIndex = 0; serialIndex < tracking.serialCodes().size(); serialIndex++) {
                jdbc.update("INSERT INTO manufacturing_output_report_serial_identity"
                                + " (entity_id, work_order_id, output_report_id, report_line_number, serial_number,"
                                + " sku_id, serial_code) VALUES (?, ?, ?, ?, ?, ?, ?)",
                        entityId, workOrder.id(), reportId, reportLineNumber, serialIndex + 1,
                        workOrder.skuId(), tracking.serialCodes().get(serialIndex));
            }
        }
        for (ResolvedReceipt receipt : receipts) {
            OutputReportReceiptLink link = receipt.link();
            jdbc.update("INSERT INTO manufacturing_output_report_receipt_link"
                            + " (entity_id, work_order_id, output_report_id, report_line_number, movement_id,"
                            + " movement_line_number, sku_id, sku_code, unit_code, quantity, currency, unit_cost,"
                            + " extended_cost, movement_date, destination_bin_id, destination_bin_code, batch_code,"
                            + " serial_code) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, workOrder.id(), reportId, receipt.reportLineNumber(), link.movementId(),
                    link.movementLineNumber(), link.skuId(), link.skuCode(), link.unitCode(),
                    link.quantity().toPlainString(), link.currency(), link.unitCost().toPlainString(),
                    link.extendedCost().toPlainString(), Date.valueOf(link.movementDate()), link.destinationBinId(),
                    link.destinationBinCode(), link.batchCode(), link.serialCode());
        }
    }

    /** Persists immutable references without recalculating operation labor or overhead amounts. */
    private void insertOutputReportOperationAllocations(long entityId, long workOrderId, long reportId,
                                                        List<Long> allocationIds) {
        for (long allocationId : allocationIds) {
            jdbc.update("INSERT INTO manufacturing_output_report_operation_allocation"
                            + " (entity_id, work_order_id, output_report_id, operation_allocation_id)"
                            + " VALUES (?, ?, ?, ?)", entityId, workOrderId, reportId, allocationId);
        }
    }

    /** Persists exact operation-cost amounts that remain in residual WIP after this output report. */
    private void insertOutputReportResidualOperationShares(long entityId, long workOrderId, long reportId,
                                                           List<OutputOperationCostShare> residualShares) {
        for (OutputOperationCostShare share : residualShares) {
            jdbc.update("INSERT INTO manufacturing_output_report_residual_operation_cost_share"
                            + " (entity_id, work_order_id, output_report_id, operation_allocation_id, amount)"
                            + " VALUES (?, ?, ?, ?, ?)",
                    entityId, workOrderId, reportId, share.allocationId(), share.amount().toPlainString());
        }
    }

    /** Reads one entity/date cohort and each report's lines without exposing source-line details to callers. */
    private List<YieldSourceRow> loadYieldSourceRows(long entityId, LocalDate startsOn, LocalDate endsOn) {
        return jdbc.query("SELECT r.id AS report_id, r.business_date, r.recorded_at, l.line_number, l.sku_id,"
                        + " l.sku_code, l.unit_code, l.quantity, l.disposition FROM manufacturing_output_report r"
                        + " LEFT JOIN manufacturing_output_report_line l ON l.output_report_id = r.id"
                        + " AND l.entity_id = r.entity_id AND l.work_order_id = r.work_order_id"
                        + " WHERE r.entity_id = ? AND r.business_date BETWEEN ? AND ?"
                        + " ORDER BY r.id, l.line_number",
                YIELD_SOURCE_ROW_MAPPER, entityId, Date.valueOf(startsOn), Date.valueOf(endsOn));
    }

    /** Parses the immutable report timestamp, failing closed rather than silently dropping malformed evidence. */
    private Instant parseYieldRecordedAt(String recordedAt) {
        if (recordedAt == null) {
            throw new IllegalStateException("Persisted output report has no recording time");
        }
        try {
            return Instant.parse(recordedAt);
        } catch (DateTimeParseException exception) {
            throw new IllegalStateException("Persisted output report has an invalid recording time", exception);
        }
    }

    /** Validates and parses one persisted exact quantity. */
    private BigDecimal parseYieldQuantity(String quantity) {
        if (quantity == null) {
            throw new IllegalStateException("Persisted output-report line has no quantity");
        }
        BigDecimal value;
        try {
            value = new BigDecimal(quantity);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("Persisted output-report line has an invalid quantity", exception);
        }
        if (value.signum() <= 0) {
            throw new IllegalStateException("Persisted output-report line quantity must be positive");
        }
        return value;
    }

    /** Validates a captured finished-SKU grouping key from one persisted output line. */
    private YieldGroupKey yieldGroupKey(YieldSourceRow sourceLine) {
        String skuCode = sourceLine.skuCode();
        if (sourceLine.skuId() < 1 || skuCode == null || skuCode.isBlank() || skuCode.length() > 40) {
            throw new IllegalStateException("Persisted output-report SKU snapshot is inconsistent");
        }
        String unitCode = sourceLine.unitCode();
        if (unitCode == null || !unitCode.matches("[A-Z0-9][A-Z0-9._-]{0,11}")) {
            throw new IllegalStateException("Persisted output-report unit snapshot is inconsistent");
        }
        return new YieldGroupKey(sourceLine.skuId(), skuCode, unitCode);
    }

    /** Parses the immutable Manufacturing disposition, failing closed for unknown persisted values. */
    private OutputDisposition parseYieldDisposition(String disposition) {
        if (disposition == null) {
            throw new IllegalStateException("Persisted output-report line has no disposition");
        }
        try {
            return OutputDisposition.valueOf(disposition);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Persisted output-report line has an invalid disposition", exception);
        }
    }

    /** Loads the immutable entity-owned report and every persisted genealogy link. */
    private OutputReport loadOutputReport(long entityId, long reportId) {
        OutputReportHeader header;
        try {
            header = jdbc.queryForObject("SELECT id, entity_id, work_order_id, sequence_number, request_key,"
                    + " request_fingerprint, business_date, recorded_at, recorded_by"
                    + " FROM manufacturing_output_report WHERE entity_id = ? AND id = ?",
                    OUTPUT_REPORT_HEADER_MAPPER, entityId, reportId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Output report does not exist for this legal entity", exception);
        }
        List<Long> operationAllocationIds = jdbc.query("SELECT operation_allocation_id"
                        + " FROM manufacturing_output_report_operation_allocation"
                        + " WHERE entity_id = ? AND output_report_id = ? ORDER BY operation_allocation_id",
                (rs, row) -> rs.getLong("operation_allocation_id"), entityId, reportId);
        List<OutputReportLine> lines = jdbc.query("SELECT line_number, sku_id, sku_code, unit_code, quantity,"
                        + " disposition, value_availability, accepted_value_currency, accepted_value_amount,"
                        + " tracking_policy, tracking_lot_code, tracking_expiry_date"
                        + " FROM manufacturing_output_report_line WHERE entity_id = ?"
                        + " AND output_report_id = ? ORDER BY line_number",
                (rs, row) -> {
                    int lineNumber = rs.getInt("line_number");
                    List<OutputReportInputAllocation> inputAllocations = jdbc.query("SELECT production_run_id,"
                                    + " production_run_line_number, movement_id, movement_line_number, quantity"
                                    + " FROM manufacturing_output_report_input_allocation WHERE entity_id = ?"
                                    + " AND output_report_id = ? AND report_line_number = ? ORDER BY allocation_number",
                            (allocationRs, allocationRow) -> new OutputReportInputAllocation(
                                    allocationRs.getLong("production_run_id"),
                                    allocationRs.getInt("production_run_line_number"),
                                    allocationRs.getLong("movement_id"), allocationRs.getInt("movement_line_number"),
                                    new BigDecimal(allocationRs.getString("quantity"))),
                            entityId, reportId, lineNumber);
                    List<OutputReportReceiptLink> receiptLinks = jdbc.query("SELECT movement_id,"
                                    + " movement_line_number, sku_id, sku_code, unit_code, quantity, currency,"
                                    + " unit_cost, extended_cost, movement_date, destination_bin_id,"
                                    + " destination_bin_code, batch_code, serial_code"
                                    + " FROM manufacturing_output_report_receipt_link WHERE entity_id = ?"
                                    + " AND output_report_id = ? AND report_line_number = ?"
                                    + " ORDER BY movement_id, movement_line_number",
                            (receiptRs, receiptRow) -> new OutputReportReceiptLink(receiptRs.getLong("movement_id"),
                                    receiptRs.getInt("movement_line_number"), receiptRs.getLong("sku_id"),
                                    receiptRs.getString("sku_code"), receiptRs.getString("unit_code"),
                                    new BigDecimal(receiptRs.getString("quantity")), receiptRs.getString("currency"),
                                    new BigDecimal(receiptRs.getString("unit_cost")),
                                    new BigDecimal(receiptRs.getString("extended_cost")),
                                    receiptRs.getDate("movement_date").toLocalDate(),
                                    receiptRs.getLong("destination_bin_id"),
                                    receiptRs.getString("destination_bin_code"), receiptRs.getString("batch_code"),
                                    receiptRs.getString("serial_code")), entityId, reportId, lineNumber);
                    List<OutputMaterialDispositionEvidence> materialEvidence = jdbc.query(
                            "SELECT workflow_event_id, issue_movement_id, issue_line_number, inventory_sequence,"
                                    + " quantity, request_hash,"
                                    + " allocated_source_cost FROM manufacturing_output_report_material_evidence"
                                    + " WHERE entity_id = ? AND output_report_id = ? AND report_line_number = ?"
                                    + " ORDER BY evidence_number",
                            (evidenceRs, evidenceRow) -> new OutputMaterialDispositionEvidence(
                                    evidenceRs.getLong("workflow_event_id"),
                                    evidenceRs.getLong("issue_movement_id"), evidenceRs.getInt("issue_line_number"),
                                    Optional.ofNullable(evidenceRs.getObject("inventory_sequence", Integer.class)),
                                    new BigDecimal(evidenceRs.getString("quantity")),
                                    evidenceRs.getString("request_hash"),
                                    Optional.ofNullable(evidenceRs.getString("allocated_source_cost"))
                                            .map(BigDecimal::new)),
                            entityId, reportId, lineNumber);
                    List<OutputOperationCostShare> operationShares = jdbc.query(
                            "SELECT operation_allocation_id, amount"
                                    + " FROM manufacturing_output_report_operation_cost_share"
                                    + " WHERE entity_id = ? AND output_report_id = ? AND report_line_number = ?"
                                    + " ORDER BY operation_allocation_id",
                            (shareRs, shareRow) -> new OutputOperationCostShare(
                                    shareRs.getLong("operation_allocation_id"),
                                    new BigDecimal(shareRs.getString("amount"))), entityId, reportId, lineNumber);
                    List<String> serialCodes = jdbc.query("SELECT serial_code"
                                    + " FROM manufacturing_output_report_serial_identity"
                                    + " WHERE entity_id = ? AND output_report_id = ? AND report_line_number = ?"
                                    + " ORDER BY serial_number",
                            (serialRs, serialRow) -> serialRs.getString("serial_code"), entityId, reportId, lineNumber);
                    OutputValueAvailability valueAvailability;
                    try {
                        valueAvailability = OutputValueAvailability.valueOf(rs.getString("value_availability"));
                    } catch (IllegalArgumentException exception) {
                        throw new IllegalStateException("Persisted output value availability is invalid", exception);
                    }
                    String acceptedCurrency = rs.getString("accepted_value_currency");
                    String acceptedAmount = rs.getString("accepted_value_amount");
                    Optional<AcceptedOutputValue> acceptedValue = valueAvailability == OutputValueAvailability.AVAILABLE
                            ? Optional.of(new AcceptedOutputValue(acceptedCurrency, new BigDecimal(acceptedAmount)))
                            : Optional.empty();
                    Optional<OutputTrackingEvidence> tracking = loadOutputTrackingEvidence(
                            rs.getString("tracking_policy"), rs.getString("tracking_lot_code"),
                            rs.getDate("tracking_expiry_date"), serialCodes);
                    return new OutputReportLine(lineNumber, rs.getLong("sku_id"), rs.getString("sku_code"),
                            rs.getString("unit_code"), new BigDecimal(rs.getString("quantity")),
                            OutputDisposition.valueOf(rs.getString("disposition")), inputAllocations, receiptLinks,
                            valueAvailability, acceptedValue, tracking, materialEvidence, operationShares);
                }, entityId, reportId);
        List<OutputOperationCostShare> residualShares = jdbc.query("SELECT operation_allocation_id, amount"
                        + " FROM manufacturing_output_report_residual_operation_cost_share"
                        + " WHERE entity_id = ? AND output_report_id = ? ORDER BY operation_allocation_id",
                (shareRs, shareRow) -> new OutputOperationCostShare(shareRs.getLong("operation_allocation_id"),
                        new BigDecimal(shareRs.getString("amount"))), entityId, reportId);
        return new OutputReport(header.id(), header.entityId(), header.workOrderId(), header.sequenceNumber(),
                header.requestKey(), header.requestFingerprint(), header.businessDate(), header.recordedAt(),
                header.recordedBy(), operationAllocationIds, lines, residualShares);
    }

    /** Rehydrates a saved policy-specific identity, leaving only pre-migration rows without tracking evidence. */
    private Optional<OutputTrackingEvidence> loadOutputTrackingEvidence(String policyName, String lotCode,
                                                                       Date expiryDate, List<String> serialCodes) {
        if (policyName == null) {
            if (lotCode != null || expiryDate != null || !serialCodes.isEmpty()) {
                throw new IllegalStateException("Legacy output line contains partial tracking evidence");
            }
            return Optional.empty();
        }
        try {
            TrackingPolicy policy = TrackingPolicy.valueOf(policyName);
            return Optional.of(new OutputTrackingEvidence(policy, Optional.ofNullable(lotCode),
                    Optional.ofNullable(expiryDate).map(Date::toLocalDate), serialCodes));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Persisted output tracking evidence is invalid", exception);
        }
    }

    /** Hashes the complete canonical v2 request payload without idempotency or generated values. */
    private String outputReportFingerprintV2(long entityId, long workOrderId, OutputReportRequest request) {
        StringBuilder content = new StringBuilder();
        appendFingerprintRecord(content, "schemaVersion", "2");
        appendFingerprintRecord(content, "entityId", Long.toString(entityId));
        appendFingerprintRecord(content, "workOrderId", Long.toString(workOrderId));
        appendFingerprintRecord(content, "businessDate", request.businessDate().toString());
        appendFingerprintRecord(content, "lineCount", Integer.toString(request.lines().size()));
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            OutputReportLineRequest line = request.lines().get(lineIndex);
            String prefix = "line[" + (lineIndex + 1) + "].";
            appendFingerprintRecord(content, prefix + "skuId", Long.toString(line.skuId()));
            appendFingerprintStringRecord(content, prefix + "unitCode", line.unitCode());
            appendFingerprintRecord(content, prefix + "quantity", canonicalQuantity(line.quantity()));
            appendFingerprintRecord(content, prefix + "disposition", line.disposition().name());
            appendFingerprintRecord(content, prefix + "inputCount", Integer.toString(line.inputAllocations().size()));
            for (int inputIndex = 0; inputIndex < line.inputAllocations().size(); inputIndex++) {
                OutputReportInputAllocationRequest allocation = line.inputAllocations().get(inputIndex);
                String inputPrefix = prefix + "input[" + (inputIndex + 1) + "].";
                appendFingerprintRecord(content, inputPrefix + "issueMovementId", Long.toString(allocation.movementId()));
                appendFingerprintRecord(content, inputPrefix + "issueLineNumber",
                        Integer.toString(allocation.movementLineNumber()));
                appendFingerprintRecord(content, inputPrefix + "productionRunId",
                        Long.toString(allocation.productionRunId()));
                appendFingerprintRecord(content, inputPrefix + "productionRunLineNumber",
                        Integer.toString(allocation.productionRunLineNumber()));
                appendFingerprintRecord(content, inputPrefix + "quantity", canonicalQuantity(allocation.quantity()));
            }
            appendFingerprintRecord(content, prefix + "receiptCount", Integer.toString(line.receipts().size()));
            for (int receiptIndex = 0; receiptIndex < line.receipts().size(); receiptIndex++) {
                OutputReportReceiptRequest receipt = line.receipts().get(receiptIndex);
                String receiptPrefix = prefix + "receipt[" + (receiptIndex + 1) + "].";
                appendFingerprintRecord(content, receiptPrefix + "movementId", Long.toString(receipt.movementId()));
                appendFingerprintRecord(content, receiptPrefix + "movementLineNumber",
                        Integer.toString(receipt.movementLineNumber()));
            }
            appendFingerprintRecord(content, prefix + "operationCostShareCount",
                    Integer.toString(line.operationCostShares().size()));
            for (int shareIndex = 0; shareIndex < line.operationCostShares().size(); shareIndex++) {
                OutputOperationCostShareRequest share = line.operationCostShares().get(shareIndex);
                appendFingerprintOperationCostShare(content,
                        prefix + "operationCostShare[" + (shareIndex + 1) + "].", share);
            }
            appendFingerprintIdentity(content, prefix + "producedIdentity.", line.producedIdentity());
        }
        appendFingerprintRecord(content, "operationAllocationCount",
                Integer.toString(request.operationAllocationIds().size()));
        for (int allocationIndex = 0; allocationIndex < request.operationAllocationIds().size(); allocationIndex++) {
            appendFingerprintRecord(content, "operationAllocation[" + (allocationIndex + 1) + "].id",
                    Long.toString(request.operationAllocationIds().get(allocationIndex)));
        }
        appendFingerprintRecord(content, "residualWipOperationCostShareCount",
                Integer.toString(request.residualWipOperationCostShares().size()));
        for (int shareIndex = 0; shareIndex < request.residualWipOperationCostShares().size(); shareIndex++) {
            OutputOperationCostShareRequest share = request.residualWipOperationCostShares().get(shareIndex);
            appendFingerprintOperationCostShare(content,
                    "residualWipOperationCostShare[" + (shareIndex + 1) + "].", share);
        }
        return sha256Fingerprint(content.toString());
    }

    /** Appends the canonical produced-identity presence and value records. */
    private void appendFingerprintIdentity(StringBuilder content, String prefix,
                                           OutputTrackingIdentityRequest identity) {
        appendFingerprintRecord(content, prefix + "lotCode.present", identity.lotCode().isPresent() ? "1" : "0");
        identity.lotCode().ifPresent(value -> appendFingerprintStringRecord(content, prefix + "lotCode", value));
        appendFingerprintRecord(content, prefix + "expiryDate.present", identity.expiryDate().isPresent() ? "1" : "0");
        identity.expiryDate().ifPresent(value -> appendFingerprintRecord(content, prefix + "expiryDate", value.toString()));
        appendFingerprintRecord(content, prefix + "serialCount", Integer.toString(identity.serialCodes().size()));
        for (int serialIndex = 0; serialIndex < identity.serialCodes().size(); serialIndex++) {
            appendFingerprintStringRecord(content, prefix + "serialCode[" + (serialIndex + 1) + "]",
                    identity.serialCodes().get(serialIndex));
        }
    }

    /** Appends one operation-cost share using its exact integer-cent representation. */
    private void appendFingerprintOperationCostShare(StringBuilder content, String prefix,
                                                     OutputOperationCostShareRequest share) {
        appendFingerprintRecord(content, prefix + "allocationId", Long.toString(share.allocationId()));
        appendFingerprintRecord(content, prefix + "amountCents",
                share.amount().movePointRight(2).toBigIntegerExact().toString());
    }

    /** Appends one fixed-name, single-line record terminated by exactly one LF byte. */
    private void appendFingerprintRecord(StringBuilder content, String name, String value) {
        content.append(name).append('=').append(value).append('\n');
    }

    /** Percent-encodes UTF-8 bytes except the canonical unreserved ASCII characters. */
    private void appendFingerprintStringRecord(StringBuilder content, String name, String value) {
        ByteBuffer encoded;
        try {
            encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(value));
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException("Fingerprint string contains malformed Unicode", exception);
        }
        StringBuilder escaped = new StringBuilder(encoded.remaining());
        while (encoded.hasRemaining()) {
            int octet = encoded.get() & 0xff;
            if (octet >= 'A' && octet <= 'Z' || octet >= 'a' && octet <= 'z'
                    || octet >= '0' && octet <= '9' || octet == '-' || octet == '.' || octet == '_' || octet == '~') {
                escaped.append((char) octet);
            } else {
                escaped.append('%').append("0123456789ABCDEF".charAt(octet >>> 4))
                        .append("0123456789ABCDEF".charAt(octet & 0x0f));
            }
        }
        appendFingerprintRecord(content, name, escaped.toString());
    }

    /** Hashes canonical bytes as lowercase hexadecimal SHA-256. */
    private String sha256Fingerprint(String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    /** Determines whether a request contains only fields representable in the historical v1 encoding. */
    private boolean hasNoAcceptedOutputEvidence(OutputReportRequest request) {
        if (!request.residualWipOperationCostShares().isEmpty()) {
            return false;
        }
        for (OutputReportLineRequest line : request.lines()) {
            if (!line.operationCostShares().isEmpty()
                    || !line.producedIdentity().equals(OutputTrackingIdentityRequest.empty())) {
                return false;
            }
        }
        return true;
    }

    /** Preserves the original v1 bytes to recognize retries of immutable reports written before v2. */
    private String outputReportFingerprintV1(long entityId, long workOrderId, OutputReportRequest request) {
        StringBuilder content = new StringBuilder("schemaVersion=1\nentityId=").append(entityId)
                .append("\nworkOrderId=").append(workOrderId).append("\nbusinessDate=")
                .append(request.businessDate()).append('\n');
        for (int lineIndex = 0; lineIndex < request.lines().size(); lineIndex++) {
            OutputReportLineRequest line = request.lines().get(lineIndex);
            content.append("line=").append(lineIndex + 1).append('\n').append("skuId=").append(line.skuId())
                    .append('\n').append("unitCode=").append(line.unitCode()).append('\n').append("quantity=")
                    .append(canonicalQuantity(line.quantity())).append('\n').append("disposition=")
                    .append(line.disposition().name()).append('\n');
            for (OutputReportInputAllocationRequest allocation : line.inputAllocations()) {
                content.append("input=").append(allocation.movementId()).append(':')
                        .append(allocation.movementLineNumber()).append(':').append(allocation.productionRunId())
                        .append(':').append(allocation.productionRunLineNumber()).append(':')
                        .append(canonicalQuantity(allocation.quantity())).append('\n');
            }
            for (OutputReportReceiptRequest receipt : line.receipts()) {
                content.append("receipt=").append(lineIndex + 1).append(':').append(receipt.movementId())
                        .append(':').append(receipt.movementLineNumber()).append('\n');
            }
        }
        for (long allocationId : request.operationAllocationIds()) {
            content.append("operationAllocation=").append(allocationId).append('\n');
        }
        return sha256Fingerprint(content.toString());
    }

    /** Canonicalizes a decimal without exponent notation or insignificant trailing zeroes. */
    private String canonicalQuantity(BigDecimal quantity) {
        BigDecimal normalized = quantity.stripTrailingZeros();
        return normalized.signum() == 0 ? "0" : normalized.toPlainString();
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

    /** Immutable confirmation values read from the persisted operation-confirmation header. */
    private record ConfirmationHeader(long id, long entityId, long workOrderId, int operationSequence,
                                      long workCenterId, BigDecimal actualMinutes, LocalDate confirmedOn,
                                      String currency, BigDecimal hourlyRateApplied, BigDecimal overheadPercentApplied,
                                      Instant confirmedAt, String confirmedBy, String reversalRequestKey,
                                      String reversalFingerprint, Instant reversedAt, String reversedBy,
                                      String reversalReason) {}

    /** Confirmation header paired with its canonical idempotency fingerprint. */
    private record StoredConfirmation(ConfirmationHeader header, String fingerprint) {}

    /** Effective route step and its captured work-center display name before the database assigns an operation ID. */
    private record RouteOperationSnapshot(int sequence, long workCenterId, String name, long routingRevisionId) {}

    /** A selected material line paired with its verified Inventory line. */
    private record ResolvedSelection(int materialLineNumber, long movementId, ProductionIssueLineSnapshot line) {}

    /** Header values persisted once per output report. */
    private record OutputReportHeader(long id, long entityId, long workOrderId, int sequenceNumber, String requestKey,
                                      String requestFingerprint, LocalDate businessDate, Instant recordedAt,
                                      String recordedBy) {}

    /** One persisted report line selected for the entity/date yield snapshot. */
    private record YieldSourceRow(long reportId, LocalDate businessDate, String recordedAt, Integer lineNumber,
                                  long skuId, String skuCode, String unitCode, String quantity, String disposition) {}

    /** Captured finished-SKU identity used to group exact output totals. */
    private record YieldGroupKey(long skuId, String skuCode, String unitCode) {}

    /** Mutable quantities used only while aggregating one consistent report read. */
    private static final class YieldTotals {
        private BigDecimal good = BigDecimal.ZERO;
        private BigDecimal scrap = BigDecimal.ZERO;
        private BigDecimal rework = BigDecimal.ZERO;

        private void add(OutputDisposition disposition, BigDecimal quantity) {
            switch (disposition) {
                case GOOD -> good = good.add(quantity);
                case SCRAP -> scrap = scrap.add(quantity);
                case REWORK -> rework = rework.add(quantity);
            }
        }

        private ManufacturingYieldRow toRow(YieldGroupKey key) {
            return new ManufacturingYieldRow(key.skuId(), key.skuCode(), key.unitCode(), good, scrap, rework);
        }
    }

    /** Stable key for one line in a persisted component-issue run. */
    private record SourceLineKey(long productionRunId, int lineNumber) {}

    /** Quantity and Inventory movement identity for a validated source run line. */
    private record SourceRunLine(long movementId, int movementLineNumber, BigDecimal quantity) {}

    /** Verified receipt snapshot associated with one one-based output-report line. */
    private record ResolvedReceipt(int reportLineNumber, OutputReportReceiptLink link) {}

    /** Request allocation and disposition bound to one Workflow material-evidence reference. */
    private record MaterialAllocationTarget(int outputLineNumber, OutputDisposition disposition,
                                            OutputReportInputAllocationRequest allocation) {}

    /** Verified Inventory source-cost evidence associated with one report line. */
    private record ResolvedMaterialDisposition(int reportLineNumber,
                                               OutputMaterialDispositionEvidence evidence) {}

    /** Complete immutable evidence prepared for one output line before database insertion. */
    private record OutputLineEvidence(OutputValueAvailability valueAvailability,
                                      Optional<AcceptedOutputValue> acceptedValue,
                                      OutputTrackingEvidence trackingEvidence,
                                      List<OutputMaterialDispositionEvidence> materialDispositionEvidence,
                                      List<OutputOperationCostShare> operationCostShares) {
        private OutputLineEvidence {
            Objects.requireNonNull(valueAvailability, "valueAvailability");
            Objects.requireNonNull(acceptedValue, "acceptedValue");
            Objects.requireNonNull(trackingEvidence, "trackingEvidence");
            materialDispositionEvidence = List.copyOf(materialDispositionEvidence);
            operationCostShares = List.copyOf(operationCostShares);
        }
    }
}
