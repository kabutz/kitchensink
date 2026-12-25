// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceCompleteness;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceProvider;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.DeliveredShipment;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.GenealogyLink;
import org.kitchensink.erp.quality.api.QualityRecallEvidenceSnapshot.InventoryMovement;
import org.kitchensink.erp.quality.api.QualityRecallIdentityType;
import org.kitchensink.erp.quality.api.QualityRecallReport;
import org.kitchensink.erp.quality.api.QualityRecallReportPage;
import org.kitchensink.erp.quality.api.QualityRecallReportService;
import org.kitchensink.erp.quality.api.QualityRecallReportStatus;
import org.kitchensink.erp.quality.api.QualityRecallRequest;
import org.kitchensink.erp.quality.api.QualityRecallSource;
import org.kitchensink.erp.quality.api.QualityRecallSourceIdentity;
import org.kitchensink.erp.quality.api.QualityRecallSourceSnapshot;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Transactional;

/** JDBC-backed immutable Quality recall reports and owner-source evidence snapshots. */
public class JdbcQualityRecallReportService implements QualityRecallReportService {
    private static final String HEADER_COLUMNS = "id, entity_id, request_key, source_sku_id, source_tracking_type, "
            + "source_batch_code, source_serial_code, reason, report_status, captured_at";
    private static final int MAX_REPORTS = 1000;
    private static final int MAX_GENEALOGY = 10_000;
    private static final int MAX_INVENTORY = 100_000;
    private static final int MAX_DELIVERIES = 50_000;
    private static final RowMapper<ReportHeader> HEADER_ROW = JdbcQualityRecallReportService::readHeader;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ObjectProvider<QualityRecallEvidenceProvider> providers;
    private final Clock clock;

    /** Creates the persisted report service. */
    public JdbcQualityRecallReportService(JdbcTemplate jdbc, PlatformService platform,
                                          ObjectProvider<QualityRecallEvidenceProvider> providers, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.providers = Objects.requireNonNull(providers, "providers");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public QualityRecallReport createReport(Actor actor, long entityId, String requestKey, QualityRecallRequest request) {
        Objects.requireNonNull(request, "request");
        authorizeWrite(actor, entityId);
        String key = requestKey(requestKey);
        lockEntity(entityId);
        ReportHeader existing = findByRequestKey(entityId, key);
        if (existing != null) {
            if (!existing.sourceIdentity().equals(request.sourceIdentity()) || !existing.reason().equals(request.reason())) {
                throw new IllegalArgumentException("Quality recall request key was reused with different details.");
            }
            return loadReport(existing);
        }

        QualityRecallEvidenceProvider provider = providers.getIfAvailable();
        if (provider == null) {
            throw new IllegalStateException("No Quality recall evidence provider is installed.");
        }
        Instant asOf = clock.instant();
        QualityRecallEvidenceSnapshot evidence;
        try {
            evidence = Objects.requireNonNull(provider.capture(actor, entityId, request.sourceIdentity(), asOf),
                    "Recall evidence provider returned no snapshot.");
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IllegalStateException("Quality recall evidence provider returned inconsistent evidence.",
                    exception);
        }
        evidence = validateEvidence(entityId, asOf, evidence);
        Instant capturedAt = clock.instant();
        QualityRecallReportStatus status = evidence.complete()
                ? QualityRecallReportStatus.COMPLETE : QualityRecallReportStatus.INCOMPLETE;
        jdbc.update("INSERT INTO quality_recall_report (entity_id, request_key, source_sku_id, source_tracking_type, "
                        + "source_batch_code, source_serial_code, reason, report_status, captured_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, key, request.sourceIdentity().skuId(), request.sourceIdentity().trackingType().name(),
                request.sourceIdentity().batchCode(), request.sourceIdentity().serialCode(), request.reason(),
                status.name(), capturedAt.toString());
        long reportId = jdbc.queryForObject("SELECT id FROM quality_recall_report WHERE entity_id = ? AND request_key = ?",
                Long.class, entityId, key);
        persistEvidence(entityId, reportId, evidence);
        platform.recordAuditEvent(actor, "Quality recall report " + reportId + " created");
        return new QualityRecallReport(reportId, entityId, key, request, status, capturedAt, evidence);
    }

    /** {@inheritDoc} */
    @Override
    public QualityRecallReport report(Actor actor, long entityId, long reportId) {
        authorizeRead(actor, entityId);
        if (reportId < 1) {
            throw new IllegalArgumentException("A positive Quality recall report identifier is required.");
        }
        ReportHeader header = jdbc.query("SELECT " + HEADER_COLUMNS + " FROM quality_recall_report "
                        + "WHERE entity_id = ? AND id = ?", HEADER_ROW, entityId, reportId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("Quality recall report not found."));
        return loadReport(header);
    }

    /** {@inheritDoc} */
    @Override
    public QualityRecallReportPage searchReports(Actor actor, long entityId, String text,
                                                  QualityRecallReportStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        String queryText = text == null ? "" : text.strip();
        if (queryText.length() > 100 || page < 0 || page > MAX_REPORTS || size < 1 || size > 100) {
            throw new IllegalArgumentException("Quality recall report search text or page bounds are invalid.");
        }
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> arguments = new ArrayList<>();
        arguments.add(entityId);
        if (status != null) {
            where.append(" AND report_status = ?");
            arguments.add(status.name());
        }
        if (!queryText.isEmpty()) {
            where.append(" AND (LOCATE(LOWER(?), LOWER(request_key)) > 0 "
                    + "OR LOCATE(LOWER(?), LOWER(reason)) > 0 "
                    + "OR LOCATE(LOWER(?), LOWER(source_batch_code)) > 0 "
                    + "OR LOCATE(LOWER(?), LOWER(source_serial_code)) > 0 "
                    + "OR LOCATE(LOWER(?), CAST(source_sku_id AS VARCHAR)) > 0)");
            for (int index = 0; index < 5; index++) {
                arguments.add(queryText);
            }
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM quality_recall_report" + where,
                Long.class, arguments.toArray());
        List<Object> pageArguments = new ArrayList<>(arguments);
        pageArguments.add(size + 1);
        pageArguments.add(page * size);
        List<ReportHeader> headers = jdbc.query("SELECT " + HEADER_COLUMNS + " FROM quality_recall_report" + where
                        + " ORDER BY id LIMIT ? OFFSET ?", HEADER_ROW, pageArguments.toArray());
        boolean hasNext = headers.size() > size;
        List<QualityRecallReport> reports = headers.stream().limit(size).map(this::loadReport).toList();
        return new QualityRecallReportPage(reports, total == null ? 0 : total, page, size, hasNext);
    }

    private QualityRecallEvidenceSnapshot validateEvidence(long entityId, Instant requestedAsOf,
                                                            QualityRecallEvidenceSnapshot evidence) {
        if (evidence.entityId() != entityId || evidence.sources().stream()
                .anyMatch(source -> source.asOf().isAfter(requestedAsOf))
                || evidence.genealogy().size() > MAX_GENEALOGY
                || evidence.inventory().size() > MAX_INVENTORY
                || evidence.deliveries().size() > MAX_DELIVERIES) {
            throw new IllegalStateException("Quality recall evidence does not match the requested entity, cutoff, or bounds.");
        }
        return evidence;
    }

    private void persistEvidence(long entityId, long reportId, QualityRecallEvidenceSnapshot evidence) {
        for (QualityRecallSourceSnapshot source : evidence.sources()) {
            jdbc.update("INSERT INTO quality_recall_report_source (entity_id, report_id, source_type, snapshot_token, "
                            + "as_of, source_captured_at, high_water_mark, evidence_total, completeness) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, reportId, source.source().name(), source.snapshotToken(), source.asOf().toString(),
                    source.capturedAt().toString(), source.highWaterMark(), source.total(), source.completeness().name());
        }
        for (GenealogyLink link : evidence.genealogy()) {
            jdbc.update("INSERT INTO quality_recall_report_genealogy (entity_id, report_id, "
                            + "work_order_id, production_run_id, input_movement_id, input_line_number, "
                            + "input_sku_id, input_tracking_type, "
                            + "input_batch_code, input_serial_code, input_quantity, input_unit_code, "
                            + "output_movement_id, output_line_number, output_sku_id, output_tracking_type, "
                            + "output_batch_code, output_serial_code, output_quantity, output_unit_code, "
                            + "run_recorded_at, report_recorded_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, reportId, link.workOrderId(), link.productionRunId(),
                    link.inputMovementId(), link.inputLineNumber(), link.inputIdentity().skuId(),
                    link.inputIdentity().trackingType().name(),
                    link.inputIdentity().batchCode(), link.inputIdentity().serialCode(),
                    link.inputQuantity().toPlainString(), link.inputUnitCode(), link.outputMovementId(),
                    link.outputLineNumber(), link.outputIdentity().skuId(), link.outputIdentity().trackingType().name(),
                    link.outputIdentity().batchCode(), link.outputIdentity().serialCode(),
                    link.outputQuantity().toPlainString(), link.outputUnitCode(), link.runRecordedAt().toString(),
                    link.reportRecordedAt().toString());
        }
        for (InventoryMovement line : evidence.inventory()) {
            jdbc.update("INSERT INTO quality_recall_report_inventory (entity_id, report_id, "
                            + "movement_id, movement_reference, source_type, source_reference, movement_date, "
                            + "line_number, sku_id, tracking_type, batch_code, serial_code, unit_code, quantity, "
                            + "restockable, source_issue_movement_id, source_issue_line_number) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, reportId, line.movementId(), line.movementReference(), line.sourceType(),
                    line.sourceReference(), Date.valueOf(line.movementDate()), line.lineNumber(),
                    line.identity().skuId(), line.identity().trackingType().name(), line.identity().batchCode(),
                    line.identity().serialCode(), line.unitCode(), line.quantity().toPlainString(),
                    line.restockable(), line.sourceIssueMovementId(), line.sourceIssueMovementLineNumber());
        }
        for (DeliveredShipment line : evidence.deliveries()) {
            jdbc.update("INSERT INTO quality_recall_report_delivery (entity_id, report_id, "
                            + "shipment_id, shipment_reference, shipment_line_number, sales_order_id, "
                            + "sales_order_reference, sales_line_number, customer_account_id, customer_account_name, "
                            + "inventory_movement_id, inventory_movement_line_number, sku_id, tracking_type, "
                            + "batch_code, serial_code, sku_code, product_name, unit_code, quantity, movement_date, "
                            + "delivery_event_id, delivered_at, evidence_recorded_at, recipient_name, proof_reference, "
                            + "delivery_detail) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, "
                            + "?, ?, ?, ?, ?, ?)",
                    entityId, reportId, line.shipmentId(), line.shipmentReference(),
                    line.shipmentLineNumber(), line.salesOrderId(), line.salesOrderReference(), line.salesLineNumber(),
                    line.customerAccountId(), line.customerAccountName(), line.inventoryMovementId(),
                    line.inventoryMovementLineNumber(), line.identity().skuId(), line.identity().trackingType().name(),
                    line.identity().batchCode(), line.identity().serialCode(), line.skuCode(), line.productName(),
                    line.unitCode(), line.quantity().toPlainString(), Date.valueOf(line.movementDate()),
                    line.deliveryEventId(), line.deliveredAt().toString(), line.evidenceRecordedAt().toString(),
                    line.recipientName(), line.proofReference(), line.deliveryDetail());
        }
    }

    private QualityRecallReport loadReport(ReportHeader header) {
        QualityRecallEvidenceSnapshot evidence = new QualityRecallEvidenceSnapshot(header.entityId(),
                loadSources(header.entityId(), header.id()),
                loadGenealogy(header.entityId(), header.id()), loadInventory(header.entityId(), header.id()),
                loadDeliveries(header.entityId(), header.id()));
        QualityRecallReportStatus calculatedStatus = evidence.complete()
                ? QualityRecallReportStatus.COMPLETE : QualityRecallReportStatus.INCOMPLETE;
        if (calculatedStatus != header.status()) {
            throw new IllegalStateException("Stored Quality recall report completeness does not match its evidence.");
        }
        try {
            return new QualityRecallReport(header.id(), header.entityId(), header.requestKey(),
                    new QualityRecallRequest(header.sourceIdentity(), header.reason()), header.status(),
                    header.capturedAt(), evidence);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("Stored Quality recall report is inconsistent.", exception);
        }
    }

    private List<QualityRecallSourceSnapshot> loadSources(long entityId, long reportId) {
        return jdbc.query("SELECT source_type, snapshot_token, as_of, source_captured_at, high_water_mark, "
                        + "evidence_total, completeness FROM quality_recall_report_source "
                        + "WHERE entity_id = ? AND report_id = ? ORDER BY source_type",
                (rs, row) -> new QualityRecallSourceSnapshot(QualityRecallSource.valueOf(rs.getString("source_type")),
                        rs.getString("snapshot_token"), parseInstant(rs.getString("as_of")),
                        parseInstant(rs.getString("source_captured_at")), rs.getObject("high_water_mark", Long.class),
                        rs.getLong("evidence_total"), QualityRecallEvidenceCompleteness.valueOf(
                        rs.getString("completeness"))), entityId, reportId);
    }

    private List<GenealogyLink> loadGenealogy(long entityId, long reportId) {
        return jdbc.query("SELECT * FROM quality_recall_report_genealogy WHERE entity_id = ? AND report_id = ? "
                        + "ORDER BY work_order_id, production_run_id, input_movement_id, input_line_number, "
                        + "output_movement_id, output_line_number",
                (rs, row) -> new GenealogyLink(rs.getLong("entity_id"), rs.getLong("work_order_id"),
                        rs.getLong("production_run_id"), rs.getLong("input_movement_id"),
                        rs.getInt("input_line_number"), readIdentity(rs, "input_"),
                        new BigDecimal(rs.getString("input_quantity")), rs.getString("input_unit_code"),
                        rs.getLong("output_movement_id"), rs.getInt("output_line_number"),
                        readIdentity(rs, "output_"), new BigDecimal(rs.getString("output_quantity")),
                        rs.getString("output_unit_code"), parseInstant(rs.getString("run_recorded_at")),
                        parseInstant(rs.getString("report_recorded_at"))), entityId, reportId);
    }

    private List<InventoryMovement> loadInventory(long entityId, long reportId) {
        return jdbc.query("SELECT * FROM quality_recall_report_inventory WHERE entity_id = ? AND report_id = ? "
                        + "ORDER BY movement_id, line_number",
                (rs, row) -> new InventoryMovement(rs.getLong("entity_id"), rs.getLong("movement_id"),
                        rs.getString("movement_reference"), rs.getString("source_type"),
                        rs.getString("source_reference"), rs.getDate("movement_date").toLocalDate(),
                        rs.getInt("line_number"), readIdentity(rs, ""), rs.getString("unit_code"),
                        new BigDecimal(rs.getString("quantity")), rs.getObject("restockable", Boolean.class),
                        rs.getObject("source_issue_movement_id", Long.class),
                        rs.getObject("source_issue_line_number", Integer.class)), entityId, reportId);
    }

    private List<DeliveredShipment> loadDeliveries(long entityId, long reportId) {
        return jdbc.query("SELECT * FROM quality_recall_report_delivery WHERE entity_id = ? AND report_id = ? "
                        + "ORDER BY shipment_id, shipment_line_number, delivery_event_id",
                (rs, row) -> new DeliveredShipment(rs.getLong("entity_id"), rs.getLong("shipment_id"),
                        rs.getString("shipment_reference"), rs.getInt("shipment_line_number"),
                        rs.getLong("sales_order_id"), rs.getString("sales_order_reference"),
                        rs.getInt("sales_line_number"), rs.getLong("customer_account_id"),
                        rs.getString("customer_account_name"), rs.getLong("inventory_movement_id"),
                        rs.getInt("inventory_movement_line_number"), readIdentity(rs, ""), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("unit_code"),
                        new BigDecimal(rs.getString("quantity")), rs.getDate("movement_date").toLocalDate(),
                        rs.getLong("delivery_event_id"), parseInstant(rs.getString("delivered_at")),
                        parseInstant(rs.getString("evidence_recorded_at")), rs.getString("recipient_name"),
                        rs.getString("proof_reference"), rs.getString("delivery_detail")), entityId, reportId);
    }

    private ReportHeader findByRequestKey(long entityId, String requestKey) {
        return jdbc.query("SELECT " + HEADER_COLUMNS + " FROM quality_recall_report "
                        + "WHERE entity_id = ? AND request_key = ?", HEADER_ROW, entityId, requestKey)
                .stream().findFirst().orElse(null);
    }

    private static ReportHeader readHeader(ResultSet rs, int row) throws SQLException {
        return new ReportHeader(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("request_key"),
                readIdentity(rs, "source_"), rs.getString("reason"),
                QualityRecallReportStatus.valueOf(rs.getString("report_status")),
                parseInstant(rs.getString("captured_at")));
    }

    private static QualityRecallSourceIdentity readIdentity(ResultSet rs, String prefix) throws SQLException {
        return new QualityRecallSourceIdentity(rs.getLong(prefix + "sku_id"),
                QualityRecallIdentityType.valueOf(rs.getString(prefix + "tracking_type")),
                rs.getString(prefix + "batch_code"), rs.getString(prefix + "serial_code"));
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive legal entity identifier is required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may create Quality recall reports.");
        }
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive legal entity identifier is required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private static String requestKey(String value) {
        if (value == null || !value.equals(value.strip())
                || !value.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,35}")) {
            throw new IllegalArgumentException("A request key of 1–36 letters, digits, dot, underscore or hyphen is required.");
        }
        return value;
    }

    private static Instant parseInstant(String value) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException exception) {
            throw new IllegalStateException("Stored Quality recall timestamp is malformed.", exception);
        }
    }

    private record ReportHeader(long id, long entityId, String requestKey, QualityRecallSourceIdentity sourceIdentity,
                                String reason, QualityRecallReportStatus status, Instant capturedAt) {}

}