// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.quality.api.InspectionFinding;
import org.kitchensink.erp.quality.api.InspectionSampleRequest;
import org.kitchensink.erp.quality.api.InspectionSamplingCalculator;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityDefectSnapshot;
import org.kitchensink.erp.quality.api.QualityHistoryEvent;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityRecord;
import org.kitchensink.erp.quality.api.QualityRecordDraft;
import org.kitchensink.erp.quality.api.QualityRecordPage;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityRecordType;
import org.kitchensink.erp.quality.api.QualityService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC-backed entity-scoped quality records and append-only lifecycle history. */
public class JdbcQualityService implements QualityService {
    private static final String RECORD_COLUMNS = "id, entity_id, record_type, reference, description, "
            + "source_reference, parent_nonconformance_id, supplier_id, assigned_to, due_on, status, created_at, updated_at";
    private static final RowMapper<QualityRecord> RECORD_ROW = (rs, row) -> new QualityRecord(
            rs.getLong("id"), rs.getLong("entity_id"), QualityRecordType.valueOf(rs.getString("record_type")),
            rs.getString("reference"), rs.getString("description"), rs.getString("source_reference"),
            rs.getObject("parent_nonconformance_id", Long.class), rs.getObject("supplier_id", Long.class),
            rs.getString("assigned_to"), rs.getDate("due_on") == null ? null : rs.getDate("due_on").toLocalDate(),
            QualityRecordStatus.valueOf(rs.getString("status")), rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("updated_at").toInstant());
    private static final RowMapper<QualityHistoryEvent> HISTORY_ROW = (rs, row) -> new QualityHistoryEvent(
            rs.getLong("id"), rs.getLong("entity_id"), QualityRecordType.valueOf(rs.getString("record_type")),
            rs.getLong("record_id"), status(rs.getString("from_status")),
            QualityRecordStatus.valueOf(rs.getString("to_status")), rs.getString("note"),
            rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant());
    private static final RowMapper<StatusCount> STATUS_COUNT_ROW = (rs, row) ->
            new StatusCount(rs.getString("status"), rs.getLong("status_count"));
    private static final RowMapper<InspectionSnapshotRow> INSPECTION_SNAPSHOT_ROW = (rs, row) ->
            new InspectionSnapshotRow(rs.getLong("plan_id"), rs.getString("receipt_reference"),
                    rs.getInt("receipt_line_number"), rs.getLong("lot_unit_count"), rs.getInt("sample_units"),
                    rs.getInt("acceptance_number"), rs.getInt("rejection_number"), rs.getString("plan_state"),
                    rs.getInt("plan_inspected_units"), rs.getInt("plan_observed_defects"),
                    rs.getObject("result_number", Integer.class), rs.getString("from_state"),
                    rs.getString("to_state"), rs.getObject("result_inspected_units", Integer.class),
                    rs.getObject("result_observed_defects", Integer.class), rs.getString("evidence_reference"),
                    rs.getString("result_note"), rs.getString("recorded_by"), rs.getString("recorded_at"));
    private static final InspectionSamplingCalculator SAMPLING_CALCULATOR = new InspectionSamplingCalculator();

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ProcurementService procurement;
    private final Clock clock;

    /** Creates the quality service with shared authorization, audit and supplier contracts.
     *
     * @param jdbc transaction-aware database access
     * @param platform entity authorization and shared audit contract
     * @param procurement public same-entity supplier lookup contract
     * @param clock deterministic event clock
     * @throws NullPointerException if a required dependency is {@code null}
     */
    public JdbcQualityService(JdbcTemplate jdbc, PlatformService platform, ProcurementService procurement, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.procurement = Objects.requireNonNull(procurement, "procurement");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public long createRecord(Actor actor, long entityId, QualityRecordDraft draft) {
        Objects.requireNonNull(draft, "draft");
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        QualityRecord existing = jdbc.query("SELECT " + RECORD_COLUMNS + " FROM quality_record "
                        + "WHERE entity_id = ? AND record_type = ? AND reference = ?",
                RECORD_ROW, entityId, draft.type().name(), draft.reference()).stream().findFirst().orElse(null);
        if (existing != null) {
            if (matches(existing, draft)) {
                return existing.id();
            }
            throw new IllegalArgumentException("Quality record reference already exists with different details.");
        }
        if (draft.type() == QualityRecordType.CAPA) {
            loadRecord(entityId, QualityRecordType.NONCONFORMANCE, draft.parentNonconformanceId());
        } else if (draft.type() == QualityRecordType.SUPPLIER_COMPLAINT) {
            procurement.supplierBlocked(actor, entityId, draft.supplierId());
        }

        Timestamp now = Timestamp.from(clock.instant());
        long id = insertRecord(actor, entityId, draft, now);
        appendHistory(actor, entityId, draft.type(), id, null, QualityRecordStatus.OPEN, "Record opened", now);
        platform.recordAuditEvent(actor, "Quality " + draft.type() + " " + draft.reference() + " created");
        return id;
    }

    /** {@inheritDoc} */
    @Override
    public QualityRecord record(Actor actor, long entityId, QualityRecordType type, long recordId) {
        authorizeRead(actor, entityId);
        validateIdentity(type, recordId);
        return loadRecord(entityId, type, recordId);
    }

    /** {@inheritDoc} */
    @Override
    public QualityRecordPage search(Actor actor, long entityId, QualityRecordType type, String text,
                                    QualityRecordStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validateType(type);
        String queryText = text == null ? "" : text.strip();
        if (queryText.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Quality search text or page bounds are invalid.");
        }
        if (status != null && !statuses(type).contains(status)) {
            throw new IllegalArgumentException("Status does not apply to this quality record type.");
        }
        String filter = status == null ? null : status.name();
        String where = "FROM quality_record WHERE entity_id = ? AND record_type = ? "
                + "AND (? = '' OR LOCATE(LOWER(?), LOWER(reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(description)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(COALESCE(source_reference, ''))) > 0) "
                + "AND (? IS NULL OR status = ?)";
        long total = count("SELECT COUNT(*) " + where, entityId, type.name(), queryText, queryText, queryText,
                queryText, filter, filter);
        List<QualityRecord> entries = jdbc.query("SELECT " + RECORD_COLUMNS + " " + where
                        + " ORDER BY id LIMIT ? OFFSET ?",
                RECORD_ROW, entityId, type.name(), queryText, queryText, queryText, queryText, filter, filter,
                size, (long) page * size);
        return new QualityRecordPage(entries, total, page, size, (long) (page + 1) * size < total);
    }

    /** {@inheritDoc} */
    @Override
    public List<QualityHistoryEvent> history(Actor actor, long entityId, QualityRecordType type, long recordId) {
        authorizeRead(actor, entityId);
        validateIdentity(type, recordId);
        loadRecord(entityId, type, recordId);
        return List.copyOf(jdbc.query("SELECT id, entity_id, record_type, record_id, from_status, to_status, "
                        + "note, changed_by, changed_at FROM quality_record_history "
                        + "WHERE entity_id = ? AND record_type = ? AND record_id = ? ORDER BY id",
                HISTORY_ROW, entityId, type.name(), recordId));
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ, propagation = Propagation.REQUIRES_NEW)
    public QualityDefectSnapshot qualityDefectSnapshot(Actor actor, long entityId, Instant fromInclusive,
                                                       Instant beforeExclusive, Instant generatedAt) {
        if (actor == null) {
            throw new SecurityException("Only the local administrator may read the Quality defect snapshot.");
        }
        authorizeRead(actor, entityId);
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may read the Quality defect snapshot.");
        }
        if (fromInclusive == null || beforeExclusive == null || generatedAt == null
                || !fromInclusive.isBefore(beforeExclusive)) {
            throw new IllegalArgumentException("Quality defect snapshot requires a non-empty instant interval.");
        }

        Instant sourceSnapshotAt = clock.instant();
        EnumMap<QualityRecordStatus, Long> statusCounts = new EnumMap<>(QualityRecordStatus.class);
        for (QualityRecordStatus status : statuses(QualityRecordType.NONCONFORMANCE)) {
            statusCounts.put(status, 0L);
        }
        List<StatusCount> caseRows = jdbc.query("SELECT status, COUNT(*) AS status_count FROM quality_record "
                        + "WHERE entity_id = ? AND record_type = 'NONCONFORMANCE' AND created_at >= ? "
                        + "AND created_at < ? AND created_at <= ? GROUP BY status",
                STATUS_COUNT_ROW, entityId, Timestamp.from(fromInclusive), Timestamp.from(beforeExclusive),
                Timestamp.from(generatedAt));
        for (StatusCount caseRow : caseRows) {
            QualityRecordStatus status = recordStatus(caseRow.status());
            if (!statusCounts.containsKey(status) || caseRow.count() < 0) {
                throw new IllegalStateException("Stored nonconformance status evidence is inconsistent.");
            }
            statusCounts.put(status, caseRow.count());
        }
        long nonconformanceCases = statusCounts.values().stream().mapToLong(Long::longValue).reduce(0L,
                Math::addExact);

        List<InspectionSnapshotRow> resultRows = jdbc.query("SELECT p.id AS plan_id, p.receipt_reference, "
                        + "p.receipt_line_number, p.lot_unit_count, p.sample_units, p.acceptance_number, "
                        + "p.rejection_number, p.state AS plan_state, p.inspected_units AS plan_inspected_units, "
                        + "p.observed_defects AS plan_observed_defects, r.result_number, r.from_state, r.to_state, "
                        + "r.inspected_units AS result_inspected_units, r.observed_defects AS result_observed_defects, "
                        + "r.evidence_reference, r.note AS result_note, r.recorded_by, r.recorded_at "
                        + "FROM quality_inspection_plan p LEFT JOIN quality_inspection_result r "
                        + "ON r.entity_id = p.entity_id AND r.plan_id = p.id WHERE p.entity_id = ? "
                        + "ORDER BY p.id, r.result_number", INSPECTION_SNAPSHOT_ROW, entityId);
        Map<Long, InspectionPlanEvidence> plans = new LinkedHashMap<>();
        for (InspectionSnapshotRow row : resultRows) {
            plans.computeIfAbsent(row.planId(), ignored -> new InspectionPlanEvidence(entityId, row))
                    .add(row, fromInclusive, beforeExclusive, generatedAt);
        }
        long inspectedUnits = 0;
        long observedDefects = 0;
        long terminalPlans = 0;
        long rejectedPlans = 0;
        for (InspectionPlanEvidence plan : plans.values()) {
            plan.verify();
            inspectedUnits = Math.addExact(inspectedUnits, plan.inspectedDelta());
            observedDefects = Math.addExact(observedDefects, plan.defectDelta());
            if (plan.terminalResultInInterval(fromInclusive, beforeExclusive, generatedAt)) {
                terminalPlans = Math.addExact(terminalPlans, 1);
                if (plan.lastState() == QualityInspectionPlanStatus.SAMPLE_REJECTED) {
                    rejectedPlans = Math.addExact(rejectedPlans, 1);
                }
            }
        }
        return new QualityDefectSnapshot(entityId, fromInclusive, beforeExclusive, generatedAt, sourceSnapshotAt,
                nonconformanceCases, statusCounts, inspectedUnits, observedDefects, terminalPlans, rejectedPlans);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public void transition(Actor actor, long entityId, QualityRecordType type, long recordId,
                           QualityRecordStatus target, String note) {
        authorizeWrite(actor, entityId);
        validateIdentity(type, recordId);
        if (target == null || !statuses(type).contains(target)) {
            throw new IllegalArgumentException("Target status does not apply to this quality record type.");
        }
        String normalizedNote = note == null ? "" : note.strip();
        if (normalizedNote.isEmpty() || normalizedNote.length() > 240) {
            throw new IllegalArgumentException("Quality history note must contain 1 to 240 characters.");
        }
        lockEntity(entityId);
        QualityRecord current = loadRecordForUpdate(entityId, type, recordId);
        if (current.status() == target) {
            QualityHistoryEvent last = lastHistory(entityId, type, recordId);
            if (last.toStatus() == target && last.note().equals(normalizedNote)) {
                return;
            }
            throw new IllegalArgumentException("Quality record already has a different event in that status.");
        }
        if (!allowedTransition(type, current.status(), target)) {
            throw new IllegalArgumentException("Quality record transition is not allowed.");
        }

        Timestamp now = Timestamp.from(clock.instant());
        int updated = jdbc.update("UPDATE quality_record SET status = ?, updated_at = ? "
                        + "WHERE entity_id = ? AND record_type = ? AND id = ? AND status = ?",
                target.name(), now, entityId, type.name(), recordId, current.status().name());
        if (updated != 1) {
            throw new IllegalStateException("Quality record changed before its transition could be saved.");
        }
        appendHistory(actor, entityId, type, recordId, current.status(), target, normalizedNote, now);
        platform.recordAuditEvent(actor, "Quality " + type + " " + current.reference() + " changed from "
                + current.status() + " to " + target);
    }

    private long insertRecord(Actor actor, long entityId, QualityRecordDraft draft, Timestamp now) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO quality_record "
                    + "(entity_id, record_type, reference, description, source_reference, "
                    + "parent_nonconformance_id, supplier_id, assigned_to, due_on, status, created_by, created_at, "
                    + "updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, draft.type().name());
            statement.setString(3, draft.reference());
            statement.setString(4, draft.description());
            statement.setString(5, draft.sourceReference());
            statement.setObject(6, draft.parentNonconformanceId());
            statement.setObject(7, draft.supplierId());
            statement.setString(8, draft.assignedTo());
            statement.setObject(9, draft.dueOn());
            statement.setString(10, actor.id());
            statement.setTimestamp(11, now);
            statement.setTimestamp(12, now);
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a Quality record identifier.");
        }
        return generatedId.longValue();
    }

    private void appendHistory(Actor actor, long entityId, QualityRecordType type, long recordId,
                               QualityRecordStatus from, QualityRecordStatus to, String note, Timestamp changedAt) {
        jdbc.update("INSERT INTO quality_record_history "
                        + "(entity_id, record_type, record_id, from_status, to_status, note, changed_by, changed_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, type.name(), recordId, from == null ? null : from.name(), to.name(), note,
                actor.id(), changedAt);
    }

    private QualityRecord loadRecord(long entityId, QualityRecordType type, long recordId) {
        return jdbc.query("SELECT " + RECORD_COLUMNS + " FROM quality_record "
                        + "WHERE entity_id = ? AND record_type = ? AND id = ?",
                RECORD_ROW, entityId, type.name(), recordId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quality record not found."));
    }

    private QualityRecord loadRecordForUpdate(long entityId, QualityRecordType type, long recordId) {
        return jdbc.query("SELECT " + RECORD_COLUMNS + " FROM quality_record "
                        + "WHERE entity_id = ? AND record_type = ? AND id = ? FOR UPDATE",
                RECORD_ROW, entityId, type.name(), recordId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quality record not found."));
    }

    private QualityHistoryEvent lastHistory(long entityId, QualityRecordType type, long recordId) {
        return jdbc.query("SELECT id, entity_id, record_type, record_id, from_status, to_status, note, changed_by, "
                        + "changed_at FROM quality_record_history WHERE entity_id = ? AND record_type = ? "
                        + "AND record_id = ? ORDER BY id DESC LIMIT 1",
                HISTORY_ROW, entityId, type.name(), recordId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Quality record has no creation history."));
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive entity identifier is required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may change Quality records.");
        }
        authorizeRead(actor, entityId);
    }

    private static boolean matches(QualityRecord record, QualityRecordDraft draft) {
        return record.type() == draft.type() && record.reference().equals(draft.reference())
                && record.description().equals(draft.description())
                && Objects.equals(record.sourceReference(), draft.sourceReference())
                && Objects.equals(record.parentNonconformanceId(), draft.parentNonconformanceId())
                && Objects.equals(record.supplierId(), draft.supplierId())
                && Objects.equals(record.assignedTo(), draft.assignedTo())
                && Objects.equals(record.dueOn(), draft.dueOn());
    }

    private static boolean allowedTransition(QualityRecordType type, QualityRecordStatus from,
                                             QualityRecordStatus to) {
        return switch (type) {
            case NONCONFORMANCE -> (from == QualityRecordStatus.OPEN && to == QualityRecordStatus.UNDER_REVIEW)
                    || (from == QualityRecordStatus.UNDER_REVIEW
                    && (to == QualityRecordStatus.ACTION_REQUIRED || to == QualityRecordStatus.RESOLVED))
                    || (from == QualityRecordStatus.ACTION_REQUIRED && to == QualityRecordStatus.UNDER_REVIEW)
                    || (from == QualityRecordStatus.RESOLVED && to == QualityRecordStatus.CLOSED);
            case CAPA -> (from == QualityRecordStatus.OPEN && to == QualityRecordStatus.IN_PROGRESS)
                    || (from == QualityRecordStatus.IN_PROGRESS && to == QualityRecordStatus.COMPLETED)
                    || (from == QualityRecordStatus.COMPLETED && to == QualityRecordStatus.VERIFIED)
                    || (from == QualityRecordStatus.VERIFIED && to == QualityRecordStatus.CLOSED);
            case SUPPLIER_COMPLAINT -> (from == QualityRecordStatus.OPEN
                    && to == QualityRecordStatus.AWAITING_SUPPLIER)
                    || (from == QualityRecordStatus.AWAITING_SUPPLIER
                    && to == QualityRecordStatus.SUPPLIER_RESPONDED)
                    || (from == QualityRecordStatus.SUPPLIER_RESPONDED
                    && (to == QualityRecordStatus.AWAITING_SUPPLIER || to == QualityRecordStatus.RESOLVED))
                    || (from == QualityRecordStatus.RESOLVED && to == QualityRecordStatus.CLOSED);
        };
    }

    private static Set<QualityRecordStatus> statuses(QualityRecordType type) {
        validateType(type);
        return switch (type) {
            case NONCONFORMANCE -> Set.of(QualityRecordStatus.OPEN, QualityRecordStatus.UNDER_REVIEW,
                    QualityRecordStatus.ACTION_REQUIRED, QualityRecordStatus.RESOLVED, QualityRecordStatus.CLOSED);
            case CAPA -> Set.of(QualityRecordStatus.OPEN, QualityRecordStatus.IN_PROGRESS,
                    QualityRecordStatus.COMPLETED, QualityRecordStatus.VERIFIED, QualityRecordStatus.CLOSED);
            case SUPPLIER_COMPLAINT -> Set.of(QualityRecordStatus.OPEN, QualityRecordStatus.AWAITING_SUPPLIER,
                    QualityRecordStatus.SUPPLIER_RESPONDED, QualityRecordStatus.RESOLVED, QualityRecordStatus.CLOSED);
        };
    }

    private static void validateIdentity(QualityRecordType type, long recordId) {
        validateType(type);
        if (recordId < 1) {
            throw new IllegalArgumentException("A positive Quality record identifier is required.");
        }
    }

    private static void validateType(QualityRecordType type) {
        if (type == null) {
            throw new IllegalArgumentException("A Quality record type is required.");
        }
    }

    private long count(String sql, Object... args) {
        Long result = jdbc.queryForObject(sql, Long.class, args);
        return result == null ? 0 : result;
    }

    private static QualityRecordStatus status(String value) {
        return value == null ? null : QualityRecordStatus.valueOf(value);
    }

    /** Parses a stored nonconformance state and treats an unsupported value as corrupt source evidence.
     * @param value persisted status text
     * @return the corresponding Quality status
     * @throws IllegalStateException if the stored text is not a known status
     */
    private static QualityRecordStatus recordStatus(String value) {
        try {
            return QualityRecordStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Stored nonconformance status is malformed.", exception);
        }
    }

    /** One grouped count of nonconformance records in the report interval. */
    private record StatusCount(String status, long count) {}

    /** One plan/result join row used to validate and aggregate the complete plan history. */
    private record InspectionSnapshotRow(long planId, String receiptReference, int receiptLineNumber,
                                         long lotUnitCount, int sampleUnits, int acceptanceNumber,
                                         int rejectionNumber, String planState, int planInspectedUnits,
                                         int planObservedDefects, Integer resultNumber, String fromState,
                                         String toState, Integer resultInspectedUnits, Integer resultObservedDefects,
                                         String evidenceReference, String note, String recordedBy,
                                         String recordedAt) {}

    /** Validates one plan's immutable policy and ordered cumulative results before contributing totals. */
    private static final class InspectionPlanEvidence {
        private final long entityId;
        private final String sourceReference;
        private final long lotUnitCount;
        private final InspectionSamplingPolicy policy;
        private final QualityInspectionPlanStatus planState;
        private final int planInspectedUnits;
        private final int planObservedDefects;
        private QualityInspectionPlanStatus lastState = QualityInspectionPlanStatus.OPEN;
        private int lastResultNumber;
        private int lastInspectedUnits;
        private int lastObservedDefects;
        private Instant lastRecordedAt;
        private long inspectedDelta;
        private long defectDelta;

        /** Creates a plan evidence accumulator from its persisted plan snapshot.
         * @param entityId selected entity
         * @param row first row for this plan
         * @throws IllegalStateException if stored plan identity or policy is malformed
         */
        private InspectionPlanEvidence(long entityId, InspectionSnapshotRow row) {
            this.entityId = entityId;
            if (row.receiptReference() == null || row.receiptReference().isBlank() || row.receiptLineNumber() < 1
                    || row.lotUnitCount() < 1) {
                throw new IllegalStateException("Stored inspection plan source is malformed.");
            }
            sourceReference = row.receiptReference() + "/LINE-" + row.receiptLineNumber();
            lotUnitCount = row.lotUnitCount();
            try {
                policy = new InspectionSamplingPolicy(row.sampleUnits(), row.acceptanceNumber(), row.rejectionNumber());
                planState = QualityInspectionPlanStatus.valueOf(row.planState());
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("Stored inspection plan policy or state is malformed.", exception);
            }
            planInspectedUnits = row.planInspectedUnits();
            planObservedDefects = row.planObservedDefects();
        }

        /** Validates one ordered result and includes its deltas only when its event instant is in range.
         * @param row joined source row
         * @param fromInclusive inclusive interval start
         * @param beforeExclusive exclusive interval end
         * @param generatedAt report event cutoff
         * @throws IllegalStateException if result identity, sequence, finding or timestamp is malformed
         */
        private void add(InspectionSnapshotRow row, Instant fromInclusive, Instant beforeExclusive,
                         Instant generatedAt) {
            if (row.resultNumber() == null) {
                return;
            }
            if (row.resultNumber() != lastResultNumber + 1 || lastState != QualityInspectionPlanStatus.OPEN
                    && lastState != QualityInspectionPlanStatus.IN_PROGRESS
                    || row.fromState() == null || !row.fromState().equals(lastState.name())
                    || row.resultInspectedUnits() == null || row.resultObservedDefects() == null
                    || row.evidenceReference() == null || row.evidenceReference().isBlank()
                    || row.note() == null || row.note().isBlank() || row.recordedBy() == null
                    || row.recordedBy().isBlank()) {
                throw new IllegalStateException("Stored inspection result sequence or evidence is malformed.");
            }
            QualityInspectionPlanStatus resultState;
            try {
                resultState = QualityInspectionPlanStatus.valueOf(row.toState());
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("Stored inspection result state is malformed.", exception);
            }
            int inspected = row.resultInspectedUnits();
            int defects = row.resultObservedDefects();
            if (inspected <= lastInspectedUnits || defects < lastObservedDefects) {
                throw new IllegalStateException("Stored inspection cumulative counts do not advance.");
            }
            InspectionFinding finding;
            try {
                finding = SAMPLING_CALCULATOR.evaluate(new InspectionSampleRequest(entityId, sourceReference,
                        lotUnitCount, inspected, defects, policy));
            } catch (IllegalArgumentException exception) {
                throw new IllegalStateException("Stored inspection result counts are malformed.", exception);
            }
            if (!finding.status().name().equals(resultState.name())) {
                throw new IllegalStateException("Stored inspection result does not match its saved policy.");
            }
            Instant recordedAt = parseRecordedAt(row.recordedAt());
            if (inInterval(recordedAt, fromInclusive, beforeExclusive, generatedAt)) {
                inspectedDelta = Math.addExact(inspectedDelta, inspected - lastInspectedUnits);
                defectDelta = Math.addExact(defectDelta, defects - lastObservedDefects);
            }
            lastState = resultState;
            lastResultNumber = row.resultNumber();
            lastInspectedUnits = inspected;
            lastObservedDefects = defects;
            lastRecordedAt = recordedAt;
        }

        /** Ensures persisted plan totals and state match the complete ordered result history. */
        private void verify() {
            if (planState != lastState || planInspectedUnits != lastInspectedUnits
                    || planObservedDefects != lastObservedDefects) {
                throw new IllegalStateException("Stored inspection plan does not match its result history.");
            }
        }

        /** @return inspected units observed during the requested interval */
        private long inspectedDelta() {
            return inspectedDelta;
        }

        /** @return defective units observed during the requested interval */
        private long defectDelta() {
            return defectDelta;
        }

        /** @return state of the latest result, or OPEN when no results exist */
        private QualityInspectionPlanStatus lastState() {
            return lastState;
        }

        /** Checks whether the plan's unique terminal result falls within the report interval.
         * @param fromInclusive inclusive interval start
         * @param beforeExclusive exclusive interval end
         * @param generatedAt report event cutoff
         * @return whether the terminal result is in range
         */
        private boolean terminalResultInInterval(Instant fromInclusive, Instant beforeExclusive,
                                                 Instant generatedAt) {
            return lastRecordedAt != null && (lastState == QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE
                    || lastState == QualityInspectionPlanStatus.SAMPLE_REJECTED)
                    && inInterval(lastRecordedAt, fromInclusive, beforeExclusive, generatedAt);
        }

        /** Parses a stored result instant without silently discarding malformed source evidence.
         * @param recordedAt persisted ISO instant
         * @return parsed result instant
         * @throws IllegalStateException if the stored instant is malformed
         */
        private static Instant parseRecordedAt(String recordedAt) {
            try {
                if (recordedAt == null || recordedAt.isBlank()) {
                    throw new DateTimeParseException("Empty event instant", "", 0);
                }
                return Instant.parse(recordedAt);
            } catch (DateTimeParseException exception) {
                throw new IllegalStateException("Stored inspection result instant is malformed.", exception);
            }
        }
    }

    /** Applies the event interval and report-generation cutoffs.
     * @param instant event timestamp
     * @param fromInclusive inclusive interval start
     * @param beforeExclusive exclusive interval end
     * @param generatedAt report event cutoff
     * @return whether the event is included
     */
    private static boolean inInterval(Instant instant, Instant fromInclusive, Instant beforeExclusive,
                                      Instant generatedAt) {
        return !instant.isBefore(fromInclusive) && instant.isBefore(beforeExclusive) && !instant.isAfter(generatedAt);
    }
}