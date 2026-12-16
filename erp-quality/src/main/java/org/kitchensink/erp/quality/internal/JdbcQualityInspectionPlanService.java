// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.InspectionFinding;
import org.kitchensink.erp.quality.api.InspectionSampleRequest;
import org.kitchensink.erp.quality.api.InspectionSampleStatus;
import org.kitchensink.erp.quality.api.InspectionSamplingCalculator;
import org.kitchensink.erp.quality.api.InspectionSamplingPolicy;
import org.kitchensink.erp.quality.api.QualityInspectionPlan;
import org.kitchensink.erp.quality.api.QualityInspectionPlanPage;
import org.kitchensink.erp.quality.api.QualityInspectionPlanRequest;
import org.kitchensink.erp.quality.api.QualityInspectionPlanService;
import org.kitchensink.erp.quality.api.QualityInspectionPlanStatus;
import org.kitchensink.erp.quality.api.QualityInspectionResult;
import org.kitchensink.erp.quality.api.QualityInspectionResultRequest;
import org.kitchensink.erp.quality.api.QualityReceiptLineSnapshot;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** JDBC-backed receipt-line inspection plans and findings; Inventory remains the only stock owner. */
public class JdbcQualityInspectionPlanService implements QualityInspectionPlanService {
    private static final String PLAN_COLUMNS = "id, entity_id, request_key, reference, receipt_id, "
            + "receipt_reference, receipt_line_number, sku_id, sku_code, product_name, unit_code, source_quantity, "
            + "base_quantity, lot_code, expires_on, lot_unit_count, sample_units, acceptance_number, "
            + "rejection_number, plan_evidence_reference, note, state, inspected_units, observed_defects, "
            + "created_by, created_at, updated_at";
    private static final RowMapper<PlanRow> PLAN_ROW = (rs, row) -> new PlanRow(rs.getLong("id"),
            rs.getLong("entity_id"), rs.getString("request_key"), rs.getString("reference"),
            rs.getLong("receipt_id"), rs.getString("receipt_reference"), rs.getInt("receipt_line_number"),
            rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("product_name"),
            rs.getString("unit_code"), decimal(rs.getString("source_quantity")),
            decimal(rs.getString("base_quantity")), rs.getString("lot_code"),
            rs.getDate("expires_on") == null ? null : rs.getDate("expires_on").toLocalDate(),
            rs.getLong("lot_unit_count"), rs.getInt("sample_units"), rs.getInt("acceptance_number"),
            rs.getInt("rejection_number"), rs.getString("plan_evidence_reference"), rs.getString("note"),
            QualityInspectionPlanStatus.valueOf(rs.getString("state")), rs.getInt("inspected_units"),
            rs.getInt("observed_defects"), rs.getString("created_by"),
            Instant.parse(rs.getString("created_at")), Instant.parse(rs.getString("updated_at")));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final InventoryService inventory;
    private final Clock clock;
    private final InspectionSamplingCalculator calculator = new InspectionSamplingCalculator();

    /** Creates the receipt inspection service using Inventory's public receipt contract.
     *
     * @param jdbc transaction-aware Quality persistence
     * @param platform entity authorization and shared audit
     * @param inventory sole owner of receipt documents and stock
     * @param clock deterministic creation/result timestamp source
     */
    public JdbcQualityInspectionPlanService(JdbcTemplate jdbc, PlatformService platform,
                                            InventoryService inventory, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public QualityInspectionPlan openPlan(Actor actor, long entityId, QualityInspectionPlanRequest request) {
        Objects.requireNonNull(request, "request");
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        Long existingId = findPlanId(entityId, request.requestKey());
        if (existingId != null) {
            PlanRow existing = findPlanRow(entityId, existingId);
            if (matches(existing, request)) {
                return loadPlan(actor, existing);
            }
            throw new IllegalArgumentException("Quality inspection request key was reused with different details.");
        }

        SourceLine source = sourceLine(actor, entityId, request.receiptId(), request.receiptLineNumber());
        Instant now = clock.instant();
        long id = insertPlan(actor, entityId, request, source, now);
        platform.recordAuditEvent(actor, "Quality inspection plan QINSP-" + request.requestKey()
                + " opened for receipt " + source.snapshot().receiptReference());
        return plan(actor, entityId, id);
    }

    /** {@inheritDoc} */
    @Override
    public QualityInspectionPlan plan(Actor actor, long entityId, long planId) {
        authorizeRead(actor, entityId);
        validatePlanId(planId);
        return loadPlan(actor, findPlanRow(entityId, planId));
    }

    /** {@inheritDoc} */
    @Override
    public QualityInspectionPlanPage searchPlans(Actor actor, long entityId, String text,
                                                 QualityInspectionPlanStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        validatePage(page, size);
        String queryText = text == null ? "" : text.strip();
        if (queryText.length() > 100) {
            throw new IllegalArgumentException("Quality inspection search text cannot exceed 100 characters.");
        }
        String filter = status == null ? null : status.name();
        String where = "FROM quality_inspection_plan WHERE entity_id = ? AND (? = '' "
                + "OR LOCATE(LOWER(?), LOWER(reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(receipt_reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(sku_code)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(COALESCE(lot_code, ''))) > 0) "
                + "AND (? IS NULL OR state = ?)";
        Object[] filters = {entityId, queryText, queryText, queryText, queryText, queryText, filter, filter};
        long total = count("SELECT COUNT(*) " + where, filters);
        List<Long> ids = jdbc.query("SELECT id " + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), concat(filters, size, (long) page * size));
        List<QualityInspectionPlan> entries = ids.stream().map(id -> plan(actor, entityId, id)).toList();
        return new QualityInspectionPlanPage(entries, total, page, size, (long) (page + 1) * size < total);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public QualityInspectionPlan recordResult(Actor actor, long entityId, long planId,
                                              QualityInspectionResultRequest request) {
        Objects.requireNonNull(request, "request");
        authorizeWrite(actor, entityId);
        validatePlanId(planId);
        lockEntity(entityId);
        QualityInspectionPlan current = plan(actor, entityId, planId);
        QualityInspectionResult previous = current.results().stream()
                .filter(result -> result.requestKey().equals(request.requestKey())).findFirst().orElse(null);
        if (previous != null) {
            if (matches(previous, request)) {
                return current;
            }
            throw new IllegalArgumentException("Quality result key was reused with different evidence or counts.");
        }
        if (current.status() == QualityInspectionPlanStatus.SAMPLE_ACCEPTABLE
                || current.status() == QualityInspectionPlanStatus.SAMPLE_REJECTED) {
            throw new IllegalArgumentException("A completed inspection plan cannot accept another result.");
        }
        if (request.inspectedUnits() <= current.inspectedUnits()
                || request.observedDefects() < current.observedDefects()) {
            throw new IllegalArgumentException("Inspection observations must advance cumulatively.");
        }
        InspectionFinding finding = calculator.evaluate(new InspectionSampleRequest(entityId,
                current.sampleSourceReference(), current.lotUnitCount(), request.inspectedUnits(),
                request.observedDefects(), current.policy()));
        QualityInspectionPlanStatus target = QualityInspectionPlanStatus.valueOf(finding.status().name());
        Instant now = clock.instant();
        int resultNumber = current.results().size() + 1;
        insertResult(actor, entityId, planId, resultNumber, request, current.status(), finding.status(), now);
        int updated = jdbc.update("UPDATE quality_inspection_plan SET state = ?, inspected_units = ?, "
                        + "observed_defects = ?, updated_at = ? WHERE entity_id = ? AND id = ? AND state = ? "
                        + "AND inspected_units = ? AND observed_defects = ?",
                target.name(), finding.inspectedUnits(), finding.observedDefects(), now.toString(), entityId,
                planId, current.status().name(), current.inspectedUnits(), current.observedDefects());
        if (updated != 1) {
            throw new IllegalStateException("Quality inspection plan changed before its result could be recorded.");
        }
        platform.recordAuditEvent(actor, "Quality inspection plan " + current.reference()
                + " recorded finding " + finding.status());
        return plan(actor, entityId, planId);
    }

    private long insertPlan(Actor actor, long entityId, QualityInspectionPlanRequest request,
                            SourceLine source, Instant createdAt) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO quality_inspection_plan "
                    + "(entity_id, request_key, reference, receipt_id, receipt_reference, receipt_line_number, sku_id, "
                    + "sku_code, product_name, unit_code, source_quantity, base_quantity, lot_code, "
                    + "expires_on, lot_unit_count, sample_units, acceptance_number, rejection_number, "
                    + "plan_evidence_reference, note, state, inspected_units, observed_defects, created_by, created_at, "
                    + "updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', "
                    + "0, 0, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            QualityReceiptLineSnapshot line = source.snapshot();
            String reference = reference(request.requestKey());
            statement.setLong(1, entityId);
            statement.setString(2, request.requestKey());
            statement.setString(3, reference);
            statement.setLong(4, request.receiptId());
            statement.setString(5, line.receiptReference());
            statement.setInt(6, request.receiptLineNumber());
            statement.setLong(7, line.skuId());
            statement.setString(8, line.skuCode());
            statement.setString(9, line.productName());
            statement.setString(10, line.unitCode());
            statement.setString(11, line.quantity().toPlainString());
            statement.setString(12, line.baseQuantity().toPlainString());
            statement.setString(13, line.lotCode());
            statement.setDate(14, line.expiresOn() == null ? null : Date.valueOf(line.expiresOn()));
            statement.setLong(15, source.lotUnitCount());
            statement.setInt(16, request.policy().sampleUnits());
            statement.setInt(17, request.policy().acceptanceNumber());
            statement.setInt(18, request.policy().rejectionNumber());
            statement.setString(19, request.planEvidenceReference());
            statement.setString(20, request.note());
            statement.setString(21, actor.id());
            statement.setString(22, createdAt.toString());
            statement.setString(23, createdAt.toString());
            return statement;
        }, key);
        Object generatedId = key.getKeys().entrySet().stream()
                .filter(entry -> "id".equalsIgnoreCase(entry.getKey()))
                .map(java.util.Map.Entry::getValue).findFirst().orElse(null);
        if (!(generatedId instanceof Number number) || number.longValue() < 1) {
            throw new IllegalStateException("Database did not return a Quality inspection plan identifier.");
        }
        return number.longValue();
    }

    private void insertResult(Actor actor, long entityId, long planId, int resultNumber,
                              QualityInspectionResultRequest request, QualityInspectionPlanStatus from,
                              InspectionSampleStatus to, Instant recordedAt) {
        jdbc.update("INSERT INTO quality_inspection_result "
                        + "(entity_id, plan_id, result_number, request_key, from_state, to_state, inspected_units, "
                        + "observed_defects, evidence_reference, note, recorded_by, recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, planId, resultNumber, request.requestKey(), from.name(), to.name(),
                request.inspectedUnits(), request.observedDefects(), request.evidenceReference(), request.note(),
                actor.id(), recordedAt.toString());
    }

    private QualityInspectionPlan loadPlan(Actor actor, PlanRow row) {
        InventoryReceipt receipt = inventory.receipt(actor, row.entityId(), row.receiptId());
        QualityReceiptLineSnapshot sourceLine = validateStoredSource(actor, row);
        List<QualityInspectionResult> results = jdbc.query("SELECT id, entity_id, plan_id, result_number, "
                        + "request_key, from_state, to_state, inspected_units, observed_defects, evidence_reference, note, "
                        + "recorded_by, recorded_at FROM quality_inspection_result "
                        + "WHERE entity_id = ? AND plan_id = ? ORDER BY result_number",
                (rs, rowNumber) -> {
                    InspectionFinding finding = calculator.evaluate(new InspectionSampleRequest(row.entityId(),
                            sourceReference(sourceLine), row.lotUnitCount(),
                            rs.getInt("inspected_units"), rs.getInt("observed_defects"), policy(row)));
                    if (!finding.status().name().equals(rs.getString("to_state"))) {
                        throw new IllegalStateException("Stored inspection result does not match its sample policy.");
                    }
                    return new QualityInspectionResult(rs.getLong("id"), rs.getLong("entity_id"),
                            rs.getLong("plan_id"), rs.getInt("result_number"), rs.getString("request_key"),
                            QualityInspectionPlanStatus.valueOf(rs.getString("from_state")), finding,
                            rs.getString("evidence_reference"), rs.getString("note"),
                            rs.getString("recorded_by"), Instant.parse(rs.getString("recorded_at")));
                }, row.entityId(), row.id());
        return new QualityInspectionPlan(row.id(), row.entityId(), row.requestKey(), row.reference(), sourceLine,
                row.lotUnitCount(), policy(row), row.planEvidenceReference(), row.note(),
                row.status(), row.inspectedUnits(), row.observedDefects(), row.createdBy(), row.createdAt(),
                row.updatedAt(), results);
    }

    private SourceLine sourceLine(Actor actor, long entityId, long receiptId, int lineNumber) {
        InventoryReceipt receipt = inventory.receipt(actor, entityId, receiptId);
        if (receipt.entityId() != entityId || !"POSTED".equals(receipt.status())) {
            throw new IllegalArgumentException("Inspection plans require a posted receipt in the selected entity.");
        }
        InventoryReceiptLine line = sourceLine(receipt, lineNumber);
        if (line == null) {
            throw new IllegalArgumentException("Inventory receipt line not found.");
        }
        long lotUnitCount = wholeUnits(line.baseQuantity());
        if (!line.serialNumbers().isEmpty() && line.serialNumbers().size() != lotUnitCount) {
            throw new IllegalArgumentException("Serialized receipt quantity does not match its serial snapshot.");
        }
        return new SourceLine(receiptLineSnapshot(receipt, line), lotUnitCount);
    }

    private QualityReceiptLineSnapshot validateStoredSource(Actor actor, PlanRow row) {
        InventoryReceipt receipt = inventory.receipt(actor, row.entityId(), row.receiptId());
        InventoryReceiptLine line = sourceLine(receipt, row.receiptLineNumber());
        if (!"POSTED".equals(receipt.status()) || receipt.entityId() != row.entityId()
                || !receipt.reference().equals(row.receiptReference()) || line == null
                || line.skuId() != row.skuId() || !line.sku().equals(row.skuCode())
                || !line.productName().equals(row.productName()) || !line.unitCode().equals(row.unitCode())
                || line.quantity().compareTo(row.sourceQuantity()) != 0
                || line.baseQuantity().compareTo(row.baseQuantity()) != 0
                || !Objects.equals(line.lotCode(), row.lotCode())
                || !Objects.equals(line.expiresOn(), row.expiresOn())
                || wholeUnits(line.baseQuantity()) != row.lotUnitCount()) {
            throw new IllegalStateException("Inventory receipt no longer matches the inspection source snapshot.");
        }
        return receiptLineSnapshot(receipt, line);
    }

    private static boolean matches(PlanRow row, QualityInspectionPlanRequest request) {
        return row.receiptId() == request.receiptId() && row.receiptLineNumber() == request.receiptLineNumber()
                && row.sampleUnits() == request.policy().sampleUnits()
                && row.acceptanceNumber() == request.policy().acceptanceNumber()
                && row.rejectionNumber() == request.policy().rejectionNumber()
                && row.planEvidenceReference().equals(request.planEvidenceReference())
                && row.note().equals(request.note());
    }

    private static boolean matches(QualityInspectionResult existing, QualityInspectionResultRequest request) {
        return existing.finding().inspectedUnits() == request.inspectedUnits()
                && existing.finding().observedDefects() == request.observedDefects()
                && existing.evidenceReference().equals(request.evidenceReference())
                && existing.note().equals(request.note());
    }

    private PlanRow findPlanRow(long entityId, long planId) {
        return jdbc.query("SELECT " + PLAN_COLUMNS + " FROM quality_inspection_plan "
                        + "WHERE entity_id = ? AND id = ?", PLAN_ROW, entityId, planId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quality inspection plan not found."));
    }

    private Long findPlanId(long entityId, String requestKey) {
        return jdbc.query("SELECT id FROM quality_inspection_plan WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> rs.getLong("id"), entityId, requestKey).stream().findFirst().orElse(null);
    }

    private static InventoryReceiptLine sourceLine(InventoryReceipt receipt, int lineNumber) {
        return receipt.lines().stream().filter(line -> line.lineNumber() == lineNumber).findFirst().orElse(null);
    }

    private static String reference(String requestKey) {
        return "QINSP-" + requestKey.toUpperCase(java.util.Locale.ROOT);
    }

    private static String sourceReference(InventoryReceipt receipt, int lineNumber) {
        return receipt.reference() + "/LINE-" + lineNumber;
    }

    private static String sourceReference(QualityReceiptLineSnapshot sourceLine) {
        return sourceLine.receiptReference() + "/LINE-" + sourceLine.lineNumber();
    }

    private static QualityReceiptLineSnapshot receiptLineSnapshot(InventoryReceipt receipt,
                                                                   InventoryReceiptLine line) {
        return new QualityReceiptLineSnapshot(receipt.entityId(), receipt.id(), receipt.reference(),
                receipt.status(), line.lineNumber(), line.skuId(), line.sku(), line.productName(), line.unitCode(),
                line.quantity(), line.baseQuantity(), line.lotCode(), line.expiresOn(), line.serialNumbers());
    }

    private static long wholeUnits(BigDecimal quantity) {
        try {
            long units = quantity.toBigIntegerExact().longValueExact();
            if (units < 1) {
                throw new IllegalArgumentException("Inspection sample requires a positive whole base-unit quantity.");
            }
            return units;
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Inspection sampling requires whole discrete base units.", exception);
        }
    }

    private static InspectionSamplingPolicy policy(PlanRow row) {
        return new InspectionSamplingPolicy(row.sampleUnits(), row.acceptanceNumber(), row.rejectionNumber());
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
            throw new SecurityException("Only the local administrator may record Quality inspection plans/results.");
        }
        authorizeRead(actor, entityId);
    }

    private static void validatePlanId(long planId) {
        if (planId < 1) {
            throw new IllegalArgumentException("A positive Quality inspection plan identifier is required.");
        }
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Quality inspection page is outside its supported bounds.");
        }
    }

    private long count(String sql, Object... args) {
        Long total = jdbc.queryForObject(sql, Long.class, args);
        return total == null ? 0 : total;
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static Object[] concat(Object[] values, Object... suffix) {
        Object[] result = new Object[values.length + suffix.length];
        System.arraycopy(values, 0, result, 0, values.length);
        System.arraycopy(suffix, 0, result, values.length, suffix.length);
        return result;
    }

    private record SourceLine(QualityReceiptLineSnapshot snapshot, long lotUnitCount) {}

    private record PlanRow(long id, long entityId, String requestKey, String reference, long receiptId,
                           String receiptReference, int receiptLineNumber, long skuId, String skuCode,
                           String productName, String unitCode, BigDecimal sourceQuantity, BigDecimal baseQuantity,
                           String lotCode, java.time.LocalDate expiresOn, long lotUnitCount,
                           int sampleUnits, int acceptanceNumber, int rejectionNumber, String planEvidenceReference,
                           String note, QualityInspectionPlanStatus status, int inspectedUnits, int observedDefects,
                           String createdBy, Instant createdAt, Instant updatedAt) {}

}