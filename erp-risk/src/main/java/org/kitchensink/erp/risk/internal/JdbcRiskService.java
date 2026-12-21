// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.internal;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.inventory.api.InventoryValuationRow;
import org.kitchensink.erp.payables.api.PayableInvoice;
import org.kitchensink.erp.payables.api.PayableInvoiceStatus;
import org.kitchensink.erp.payables.api.PayablesService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingFxRate;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseOrderLine;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.CustomerCreditExposure;
import org.kitchensink.erp.risk.api.FxSensitivity;
import org.kitchensink.erp.risk.api.ObsoleteInventoryAssessment;
import org.kitchensink.erp.risk.api.ObsoleteInventoryLine;
import org.kitchensink.erp.risk.api.OverdueBalance;
import org.kitchensink.erp.risk.api.RiskBand;
import org.kitchensink.erp.risk.api.RiskCreditLimit;
import org.kitchensink.erp.risk.api.RiskIncident;
import org.kitchensink.erp.risk.api.RiskIncidentSeverityCounts;
import org.kitchensink.erp.risk.api.RiskItem;
import org.kitchensink.erp.risk.api.RiskItemHistory;
import org.kitchensink.erp.risk.api.RiskItemStatus;
import org.kitchensink.erp.risk.api.RiskMitigation;
import org.kitchensink.erp.risk.api.RiskMitigationApproval;
import org.kitchensink.erp.risk.api.RiskMitigationApprovalHistory;
import org.kitchensink.erp.risk.api.RiskMitigationApprovalStatus;
import org.kitchensink.erp.risk.api.RiskPage;
import org.kitchensink.erp.risk.api.RiskScenarioComparison;
import org.kitchensink.erp.risk.api.RiskScenarioComparisonLine;
import org.kitchensink.erp.risk.api.RiskScoreComponents;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.risk.api.RiskSettings;
import org.kitchensink.erp.risk.api.StressScenarioInputs;
import org.kitchensink.erp.risk.api.StressScenarioLine;
import org.kitchensink.erp.risk.api.StressScenarioResult;
import org.kitchensink.erp.risk.api.SupplierConcentration;
import org.kitchensink.erp.risk.api.SupplierShare;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * JDBC risk register, exposures from public APIs, illustrative scoring and stress snapshots.
 */
public final class JdbcRiskService implements RiskService {
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal DEFAULT_W = new BigDecimal("0.250000");
    private static final int MAX_SIZE = 100;
    private static final String EXPOSURE_POLICY =
            "exposure = openAR + uninvoicedOrderNet; uninvoicedOrderNet = sum(max(0, ordered"
                    + " - cancelled - invoiced) * unitPrice); invoices never double-counted.";
    private static final Set<String> OPEN_PO_STATUSES = Set.of(
            "ACKNOWLEDGED", "PARTIALLY_RECEIVED", "APPROVED", "SUBMITTED");

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final SalesService sales;
    private final ReceivablesService receivables;
    private final PayablesService payables;
    private final ProcurementService procurement;
    private final InventoryService inventory;
    private final PricingService pricing;

    /** Creates the JDBC service with public cross-module contracts. */
    public JdbcRiskService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                           SalesService sales, ReceivablesService receivables,
                           PayablesService payables, ProcurementService procurement,
                           InventoryService inventory, PricingService pricing) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.sales = sales;
        this.receivables = receivables;
        this.payables = payables;
        this.procurement = procurement;
        this.inventory = inventory;
        this.pricing = pricing;
    }

    @Override
    @Transactional(readOnly = true)
    public RiskSettings settings(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return loadSettings(entityId);
    }

    @Override
    @Transactional
    public void configureWeights(Actor actor, long entityId, BigDecimal wCredit, BigDecimal wSupplier,
                                 BigDecimal wOverdue, BigDecimal wFx, BigDecimal wInventory,
                                 BigDecimal wIncident) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        BigDecimal c = weight(wCredit, "wCredit");
        BigDecimal s = weight(wSupplier, "wSupplier");
        BigDecimal o = weight(wOverdue, "wOverdue");
        BigDecimal f = weight(wFx, "wFx");
        BigDecimal i = weight(wInventory, "wInventory");
        BigDecimal n = weight(wIncident, "wIncident");
        BigDecimal sum = c.add(s).add(o).add(f).add(i).add(n);
        if (sum.subtract(BigDecimal.ONE).abs().compareTo(new BigDecimal("0.000001")) > 0) {
            throw new IllegalArgumentException("Risk weights must sum to 1.000000.");
        }
        int updated = jdbc.update("UPDATE risk_settings SET w_credit = ?, w_supplier = ?, w_overdue = ?, "
                        + "w_fx = ?, w_inventory = ?, w_incident = ?, updated_by = ?, "
                        + "updated_at = CURRENT_TIMESTAMP WHERE entity_id = ?",
                c, s, o, f, i, n, actor.id(), entityId);
        if (updated == 0) {
            jdbc.update("INSERT INTO risk_settings (entity_id, w_credit, w_supplier, w_overdue, w_fx, "
                            + "w_inventory, w_incident, updated_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, c, s, o, f, i, n, actor.id());
        }
        audit(actor, "Risk weights updated for entity " + entityId);
    }

    @Override
    @Transactional
    public void setCreditLimit(Actor actor, long entityId, long crmAccountId, String currency,
                               BigDecimal creditLimit) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = crm.account(actor, entityId, crmAccountId);
        String curr = currencyCode(currency);
        BigDecimal limit = moneyExact(creditLimit, "credit limit");
        if (limit.signum() < 0) {
            throw new IllegalArgumentException("credit limit must be >= 0.");
        }
        int updated = jdbc.update("UPDATE risk_credit_limit SET currency = ?, credit_limit = ?, "
                        + "updated_by = ?, updated_at = CURRENT_TIMESTAMP "
                        + "WHERE entity_id = ? AND crm_account_id = ?",
                curr, limit, actor.id(), entityId, account.id());
        if (updated == 0) {
            jdbc.update("INSERT INTO risk_credit_limit (entity_id, crm_account_id, currency, "
                            + "credit_limit, updated_by) VALUES (?, ?, ?, ?, ?)",
                    entityId, account.id(), curr, limit, actor.id());
        }
        audit(actor, "Risk credit limit set for account " + account.reference());
    }

    @Override
    @Transactional(readOnly = true)
    public RiskCreditLimit creditLimit(Actor actor, long entityId, long crmAccountId) {
        authorizeRead(actor, entityId);
        List<RiskCreditLimit> rows = jdbc.query(
                "SELECT * FROM risk_credit_limit WHERE entity_id = ? AND crm_account_id = ?",
                (rs, row) -> mapCreditLimit(rs), entityId, crmAccountId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    @Override
    @Transactional
    public long createRiskItem(Actor actor, long entityId, String category, String title,
                               String description, int inherentLikelihood, int inherentImpact) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String cat = text(category, 40, "category");
        String ttl = text(title, 160, "title");
        String desc = text(description, 2000, "description");
        int likelihood = boundScore(inherentLikelihood, "inherentLikelihood");
        int impact = boundScore(inherentImpact, "inherentImpact");
        int score = inherentScore(likelihood, impact);
        long id = insertId("INSERT INTO risk_item (entity_id, category, title, description, status, "
                        + "inherent_likelihood, inherent_impact, inherent_score, created_by) "
                        + "VALUES (?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)",
                entityId, cat, ttl, desc, likelihood, impact, score, actor.id());
        appendHistory(entityId, id, null, RiskItemStatus.DRAFT, "Created", actor.id());
        audit(actor, "Risk item " + id + " created for entity " + entityId);
        return id;
    }

    @Override
    @Transactional
    public void updateRiskItem(Actor actor, long entityId, long riskItemId, String category,
                               String title, String description, int inherentLikelihood,
                               int inherentImpact) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskItem item = loadItem(entityId, riskItemId);
        if (item.status() != RiskItemStatus.DRAFT && item.status() != RiskItemStatus.REJECTED) {
            throw new IllegalArgumentException("Only DRAFT or REJECTED risk items may be updated.");
        }
        String cat = text(category, 40, "category");
        String ttl = text(title, 160, "title");
        String desc = text(description, 2000, "description");
        int likelihood = boundScore(inherentLikelihood, "inherentLikelihood");
        int impact = boundScore(inherentImpact, "inherentImpact");
        int score = inherentScore(likelihood, impact);
        jdbc.update("UPDATE risk_item SET category = ?, title = ?, description = ?, "
                        + "inherent_likelihood = ?, inherent_impact = ?, inherent_score = ?, "
                        + "updated_at = CURRENT_TIMESTAMP, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                cat, ttl, desc, likelihood, impact, score, entityId, riskItemId);
        audit(actor, "Risk item " + riskItemId + " updated");
    }

    @Override
    @Transactional(readOnly = true)
    public RiskItem riskItem(Actor actor, long entityId, long riskItemId) {
        authorizeRead(actor, entityId);
        return loadItem(entityId, riskItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskPage<RiskItem> searchRiskItems(Actor actor, long entityId, String text,
                                              RiskItemStatus status, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM risk_item WHERE entity_id = ? AND (LOWER(title) LIKE ? "
                        + "OR LOWER(category) LIKE ? OR CAST(id AS VARCHAR) LIKE ?)");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        args.add(needle);
        args.add(needle);
        args.add(needle);
        if (status != null) {
            sql.append(" AND status = ?");
            args.add(status.name());
        }
        sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<RiskItem> rows = jdbc.query(sql.toString(), (rs, row) -> mapItem(rs), args.toArray());
        boolean hasNext = rows.size() > pageSize;
        if (hasNext) {
            rows = rows.subList(0, pageSize);
        }
        return new RiskPage<>(rows, hasNext);
    }

    @Override
    @Transactional
    public void submitRiskItem(Actor actor, long entityId, long riskItemId) {
        transition(actor, entityId, riskItemId, Set.of(RiskItemStatus.DRAFT, RiskItemStatus.REJECTED),
                RiskItemStatus.SUBMITTED, "Submitted", null);
    }

    @Override
    @Transactional
    public void approveRiskItem(Actor actor, long entityId, long riskItemId, String note) {
        transition(actor, entityId, riskItemId, Set.of(RiskItemStatus.SUBMITTED),
                RiskItemStatus.APPROVED, note == null || note.isBlank() ? "Approved" : note, null);
    }

    @Override
    @Transactional
    public void acceptRiskItem(Actor actor, long entityId, long riskItemId, String note) {
        transition(actor, entityId, riskItemId, Set.of(RiskItemStatus.SUBMITTED),
                RiskItemStatus.ACCEPTED, note == null || note.isBlank() ? "Accepted" : note, null);
    }

    @Override
    @Transactional
    public void rejectRiskItem(Actor actor, long entityId, long riskItemId, String reason) {
        String note = text(reason, 400, "reject reason");
        transition(actor, entityId, riskItemId, Set.of(RiskItemStatus.SUBMITTED),
                RiskItemStatus.REJECTED, note, note);
    }

    @Override
    @Transactional
    public void startMitigating(Actor actor, long entityId, long riskItemId) {
        transition(actor, entityId, riskItemId,
                Set.of(RiskItemStatus.APPROVED, RiskItemStatus.ACCEPTED),
                RiskItemStatus.MITIGATING, "Mitigation started", null);
    }

    @Override
    @Transactional
    public void closeRiskItem(Actor actor, long entityId, long riskItemId, String note) {
        transition(actor, entityId, riskItemId,
                Set.of(RiskItemStatus.APPROVED, RiskItemStatus.ACCEPTED, RiskItemStatus.MITIGATING),
                RiskItemStatus.CLOSED, note == null || note.isBlank() ? "Closed" : note, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RiskItemHistory> riskItemHistory(Actor actor, long entityId, long riskItemId) {
        authorizeRead(actor, entityId);
        loadItem(entityId, riskItemId);
        return jdbc.query("SELECT * FROM risk_item_history WHERE entity_id = ? AND risk_item_id = ? "
                        + "ORDER BY id",
                (rs, row) -> mapHistory(rs), entityId, riskItemId);
    }

    @Override
    @Transactional
    public long createIncident(Actor actor, long entityId, Long riskItemId, String title,
                               String description, int severity, LocalDate occurredOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (riskItemId != null) {
            loadItem(entityId, riskItemId);
        }
        String ttl = text(title, 160, "title");
        String desc = text(description, 2000, "description");
        int sev = boundScore(severity, "severity");
        LocalDate on = requiredDate(occurredOn, "occurredOn");
        long id = insertId("INSERT INTO risk_incident (entity_id, risk_item_id, title, description, "
                        + "severity, occurred_on, status, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?)",
                entityId, riskItemId, ttl, desc, sev, on, actor.id());
        audit(actor, "Risk incident " + id + " created");
        return id;
    }

    @Override
    @Transactional
    public void closeIncident(Actor actor, long entityId, long incidentId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskIncident incident = loadIncident(entityId, incidentId);
        if (!"OPEN".equals(incident.status())) {
            throw new IllegalArgumentException("Only OPEN incidents may be closed.");
        }
        jdbc.update("UPDATE risk_incident SET status = 'CLOSED', closed_at = CURRENT_TIMESTAMP "
                        + "WHERE entity_id = ? AND id = ?",
                entityId, incidentId);
        audit(actor, "Risk incident " + incidentId + " closed");
    }

    @Override
    @Transactional(readOnly = true)
    public RiskIncident incident(Actor actor, long entityId, long incidentId) {
        authorizeRead(actor, entityId);
        return loadIncident(entityId, incidentId);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskPage<RiskIncident> searchIncidents(Actor actor, long entityId, String text,
                                                  String status, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM risk_incident WHERE entity_id = ? AND (LOWER(title) LIKE ? "
                        + "OR CAST(id AS VARCHAR) LIKE ?)");
        List<Object> args = new ArrayList<>();
        args.add(entityId);
        args.add(needle);
        args.add(needle);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY occurred_on DESC, id DESC LIMIT ? OFFSET ?");
        args.add(pageSize + 1);
        args.add(offset);
        List<RiskIncident> rows = jdbc.query(sql.toString(), (rs, row) -> mapIncident(rs), args.toArray());
        boolean hasNext = rows.size() > pageSize;
        if (hasNext) {
            rows = rows.subList(0, pageSize);
        }
        return new RiskPage<>(rows, hasNext);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskIncidentSeverityCounts openIncidentCountsBySeverity(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return jdbc.queryForObject("SELECT COUNT(CASE WHEN severity BETWEEN 0 AND 29 THEN 1 END) AS low_count, "
                        + "COUNT(CASE WHEN severity BETWEEN 30 AND 59 THEN 1 END) AS medium_count, "
                        + "COUNT(CASE WHEN severity BETWEEN 60 AND 79 THEN 1 END) AS high_count, "
                        + "COUNT(CASE WHEN severity BETWEEN 80 AND 100 THEN 1 END) AS critical_count, "
                        + "COUNT(*) AS total_open FROM risk_incident WHERE entity_id = ? AND status = 'OPEN'",
                (rs, row) -> new RiskIncidentSeverityCounts(rs.getLong("low_count"),
                        rs.getLong("medium_count"), rs.getLong("high_count"),
                        rs.getLong("critical_count"), rs.getLong("total_open")), entityId);
    }

    @Override
    @Transactional
    public long createMitigation(Actor actor, long entityId, long riskItemId, String title,
                                 String description, String assignee, LocalDate dueOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskItem item = loadItem(entityId, riskItemId);
        if (item.status() != RiskItemStatus.APPROVED && item.status() != RiskItemStatus.ACCEPTED
                && item.status() != RiskItemStatus.MITIGATING) {
            throw new IllegalArgumentException(
                    "Mitigations require APPROVED, ACCEPTED or MITIGATING risk items.");
        }
        String ttl = text(title, 160, "title");
        String desc = text(description, 2000, "description");
        String who = assignee == null || assignee.isBlank() ? null : text(assignee, 40, "assignee");
        long id = insertId("INSERT INTO risk_mitigation (entity_id, risk_item_id, title, description, "
                        + "assignee, due_on, status, created_by) VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?)",
                entityId, riskItemId, ttl, desc, who, dueOn, actor.id());
        appendHistory(entityId, riskItemId, item.status(), item.status(),
                "Mitigation " + id + " created", actor.id());
        audit(actor, "Risk mitigation " + id + " created on item " + riskItemId);
        return id;
    }

    @Override
    @Transactional
    public void completeMitigation(Actor actor, long entityId, long mitigationId, String evidenceNote) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskMitigation mitigation = loadMitigation(entityId, mitigationId);
        if (!"OPEN".equals(mitigation.status())) {
            throw new IllegalArgumentException("Only OPEN mitigations may be completed.");
        }
        RiskMitigationApprovalStatus approvalStatus = loadMitigationApproval(entityId, mitigationId).status();
        if (approvalStatus == RiskMitigationApprovalStatus.PENDING
                || approvalStatus == RiskMitigationApprovalStatus.REJECTED) {
            throw new IllegalArgumentException("Pending or rejected mitigations cannot be completed.");
        }
        String evidence = text(evidenceNote, 2000, "evidence note");
        jdbc.update("UPDATE risk_mitigation SET status = 'COMPLETED', evidence_note = ?, "
                        + "completed_at = CURRENT_TIMESTAMP, completed_by = ? "
                        + "WHERE entity_id = ? AND id = ?",
                evidence, actor.id(), entityId, mitigationId);
        RiskItem item = loadItem(entityId, mitigation.riskItemId());
        appendHistory(entityId, mitigation.riskItemId(), item.status(), item.status(),
                "Mitigation " + mitigationId + " completed", actor.id());
        audit(actor, "Risk mitigation " + mitigationId + " completed");
    }

    @Override
    @Transactional
    public void requestMitigationApproval(Actor actor, long entityId, long mitigationId, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskMitigation mitigation = loadMitigation(entityId, mitigationId);
        if (!"OPEN".equals(mitigation.status())) {
            throw new IllegalArgumentException("Only OPEN mitigations may request approval.");
        }
        RiskMitigationApprovalStatus from = loadMitigationApproval(entityId, mitigationId).status();
        if (from != RiskMitigationApprovalStatus.NOT_REQUESTED
                && from != RiskMitigationApprovalStatus.REJECTED) {
            throw new IllegalArgumentException("Only unrequested or rejected mitigations may be resubmitted.");
        }
        String requestNote = note == null || note.isBlank()
                ? "Approval requested" : text(note, 400, "approval note");
        updateMitigationApproval(entityId, mitigationId, from, RiskMitigationApprovalStatus.PENDING,
                requestNote, actor);
    }

    @Override
    @Transactional
    public void approveMitigation(Actor actor, long entityId, long mitigationId, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskMitigation mitigation = loadMitigation(entityId, mitigationId);
        if (!"OPEN".equals(mitigation.status())) {
            throw new IllegalArgumentException("Only OPEN mitigations may be approved.");
        }
        RiskMitigationApprovalStatus from = loadMitigationApproval(entityId, mitigationId).status();
        if (from != RiskMitigationApprovalStatus.PENDING) {
            throw new IllegalArgumentException("Only PENDING mitigations may be approved.");
        }
        String approvalNote = note == null || note.isBlank() ? "Approved" : text(note, 400, "approval note");
        updateMitigationApproval(entityId, mitigationId, from, RiskMitigationApprovalStatus.APPROVED,
                approvalNote, actor);
    }

    @Override
    @Transactional
    public void rejectMitigation(Actor actor, long entityId, long mitigationId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskMitigation mitigation = loadMitigation(entityId, mitigationId);
        if (!"OPEN".equals(mitigation.status())) {
            throw new IllegalArgumentException("Only OPEN mitigations may be rejected.");
        }
        RiskMitigationApprovalStatus from = loadMitigationApproval(entityId, mitigationId).status();
        if (from != RiskMitigationApprovalStatus.PENDING) {
            throw new IllegalArgumentException("Only PENDING mitigations may be rejected.");
        }
        updateMitigationApproval(entityId, mitigationId, from, RiskMitigationApprovalStatus.REJECTED,
                text(reason, 400, "rejection reason"), actor);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskMitigation mitigation(Actor actor, long entityId, long mitigationId) {
        authorizeRead(actor, entityId);
        return loadMitigation(entityId, mitigationId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RiskMitigation> mitigations(Actor actor, long entityId, long riskItemId) {
        authorizeRead(actor, entityId);
        loadItem(entityId, riskItemId);
        return jdbc.query("SELECT * FROM risk_mitigation WHERE entity_id = ? AND risk_item_id = ? "
                        + "ORDER BY id",
                (rs, row) -> mapMitigation(rs), entityId, riskItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RiskMitigationApproval> mitigationApprovals(Actor actor, long entityId, long riskItemId) {
        authorizeRead(actor, entityId);
        loadItem(entityId, riskItemId);
        return jdbc.query("SELECT id, approval_status FROM risk_mitigation WHERE entity_id = ? "
                        + "AND risk_item_id = ? ORDER BY id",
                (rs, row) -> new RiskMitigationApproval(rs.getLong("id"),
                        RiskMitigationApprovalStatus.valueOf(rs.getString("approval_status"))),
                entityId, riskItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RiskMitigationApprovalHistory> mitigationApprovalHistory(Actor actor, long entityId,
                                                                         long mitigationId) {
        authorizeRead(actor, entityId);
        loadMitigation(entityId, mitigationId);
        return jdbc.query("SELECT * FROM risk_mitigation_approval_history WHERE entity_id = ? "
                        + "AND mitigation_id = ? ORDER BY id",
                (rs, row) -> mapMitigationApprovalHistory(rs), entityId, mitigationId);
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerCreditExposure exposure(Actor actor, long entityId, long crmAccountId,
                                           LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String functional = entity.currency();
        CrmAccount account = crm.account(actor, entityId, crmAccountId);
        FxAccumulator fx = new FxAccumulator();

        BigDecimal openAr = ZERO;
        for (ReceivableInvoice invoice : allPostedOpenAr(actor, entityId, account.id())) {
            Converted c = toFunctional(actor, entityId, invoice.currency(), functional,
                    invoice.openBalance(), date, fx);
            openAr = money(openAr.add(c.amount()));
        }

        BigDecimal uninvoiced = ZERO;
        for (SalesOrder order : allOrdersForAccount(actor, entityId, account.id())) {
            if (order.status() == SalesOrderStatus.CANCELLED || order.status() == SalesOrderStatus.DRAFT) {
                continue;
            }
            BigDecimal orderUninvoiced = ZERO;
            for (SalesOrderLine line : order.lines()) {
                BigDecimal uninvoicedQty = line.orderedQuantity()
                        .subtract(line.cancelledQuantity())
                        .subtract(line.invoicedQuantity());
                if (uninvoicedQty.signum() <= 0) {
                    continue;
                }
                orderUninvoiced = money(orderUninvoiced.add(
                        money(uninvoicedQty.multiply(line.unitPrice()))));
            }
            Converted c = toFunctional(actor, entityId, order.currency(), functional,
                    orderUninvoiced, date, fx);
            uninvoiced = money(uninvoiced.add(c.amount()));
        }

        BigDecimal exposure = money(openAr.add(uninvoiced));
        RiskCreditLimit limit = creditLimit(actor, entityId, account.id());
        BigDecimal limitFunctional = null;
        boolean overLimit = false;
        if (limit != null) {
            Converted lim = toFunctional(actor, entityId, limit.currency(), functional,
                    limit.creditLimit(), date, fx);
            limitFunctional = money(lim.amount());
            overLimit = exposure.compareTo(limitFunctional) > 0;
        }
        return new CustomerCreditExposure(entityId, account.id(), account.reference(), account.name(),
                account.creditStatus().name(), functional, date, openAr, uninvoiced, exposure,
                limitFunctional, overLimit, fx.missing(), fx.currencies(), EXPOSURE_POLICY);
    }

    @Override
    @Transactional(readOnly = true)
    public SupplierConcentration concentration(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String functional = entity.currency();
        FxAccumulator fx = new FxAccumulator();
        Map<Long, Agg> bySupplier = new LinkedHashMap<>();

        Map<PoLineKey, BigDecimal> billedQuantities = new HashMap<>();
        for (PayableInvoice invoice : allPostedAp(actor, entityId)) {
            // Settled/credited invoices still cover billed PO units: neither reopens the order.
            if (invoice.purchaseOrderId() != null) {
                for (var line : invoice.lines()) {
                    billedQuantities.merge(new PoLineKey(invoice.purchaseOrderId(),
                            line.purchaseOrderLineNumber()), line.quantity(), BigDecimal::add);
                }
            }
            if (invoice.openBalance().signum() <= 0) {
                continue;
            }
            Converted c = toFunctional(actor, entityId, invoice.currency(), functional,
                    invoice.openBalance(), date, fx);
            Agg agg = bySupplier.computeIfAbsent(invoice.supplierId(),
                    id -> new Agg(invoice.supplierId(), invoice.supplierReference(),
                            invoice.supplierName()));
            agg.openAp = money(agg.openAp.add(c.amount()));
        }

        for (PurchaseOrder order : allOpenPurchaseOrders(actor, entityId)) {
            BigDecimal openPo = ZERO;
            for (PurchaseOrderLine line : order.lines()) {
                BigDecimal billed = billedQuantities.getOrDefault(
                        new PoLineKey(order.id(), line.lineNumber()), BigDecimal.ZERO);
                BigDecimal outstanding = line.orderedQuantity().subtract(line.cancelledQuantity())
                        .subtract(line.receivedQuantity().max(billed)).max(BigDecimal.ZERO);
                if (outstanding.signum() <= 0) {
                    continue;
                }
                openPo = money(openPo.add(money(outstanding.multiply(line.unitPrice()))));
            }
            if (openPo.signum() <= 0) {
                continue;
            }
            Converted c = toFunctional(actor, entityId, order.currency(), functional, openPo, date, fx);
            Agg agg = bySupplier.computeIfAbsent(order.supplierId(),
                    id -> new Agg(order.supplierId(), null, order.supplierName()));
            if (agg.reference == null) {
                try {
                    CrmAccount supplier = crm.account(actor, entityId, order.supplierId());
                    agg.reference = supplier.reference();
                    agg.name = supplier.name();
                } catch (RuntimeException ignored) {
                    agg.reference = "SUP-" + order.supplierId();
                }
            }
            agg.openPo = money(agg.openPo.add(c.amount()));
        }

        BigDecimal total = ZERO;
        for (Agg agg : bySupplier.values()) {
            agg.total = money(agg.openAp.add(agg.openPo));
            total = money(total.add(agg.total));
        }
        List<SupplierShare> shares = new ArrayList<>();
        BigDecimal hhi = BigDecimal.ZERO;
        for (Agg agg : bySupplier.values().stream()
                .sorted(Comparator.comparing((Agg a) -> a.total).reversed())
                .toList()) {
            BigDecimal pct = total.signum() == 0 ? ZERO
                    : pct(agg.total, total);
            shares.add(new SupplierShare(agg.supplierId, agg.reference, agg.name,
                    agg.openAp, agg.openPo, agg.total, pct));
            if (total.signum() > 0) {
                BigDecimal fraction = agg.total.divide(total, MathContext.DECIMAL64);
                hhi = hhi.add(fraction.multiply(fraction));
            }
        }
        hhi = hhi.multiply(new BigDecimal("10000")).setScale(4, RoundingMode.HALF_UP);
        BigDecimal top3 = ZERO;
        for (int i = 0; i < Math.min(3, shares.size()); i++) {
            top3 = money(top3.add(shares.get(i).sharePercent()));
        }
        return new SupplierConcentration(entityId, date, functional, total, hhi, top3,
                fx.missing(), fx.currencies(), shares);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OverdueBalance> overdue(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        List<OverdueBalance> result = new ArrayList<>();
        for (var bucket : receivables.aging(actor, entityId, date)) {
            result.add(new OverdueBalance("AR", bucket.code().name(), money(bucket.amount()),
                    bucket.invoiceCount()));
        }
        for (var bucket : payables.aging(actor, entityId, date)) {
            result.add(new OverdueBalance("AP", bucket.code().name(), money(bucket.amount()),
                    bucket.invoiceCount()));
        }
        return List.copyOf(result);
    }

    @Override
    @Transactional(readOnly = true)
    public FxSensitivity fxSensitivity(Actor actor, long entityId, LocalDate asOf,
                                       BigDecimal shockPercent) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        if (shockPercent == null) {
            throw new IllegalArgumentException("shockPercent is required.");
        }
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String functional = entity.currency();
        FxAccumulator fx = new FxAccumulator();
        BigDecimal foreignAr = ZERO;
        BigDecimal foreignAp = ZERO;
        for (ReceivableInvoice invoice : allPostedOpenAr(actor, entityId, null)) {
            if (functional.equals(invoice.currency())) {
                continue;
            }
            Converted c = toFunctional(actor, entityId, invoice.currency(), functional,
                    invoice.openBalance(), date, fx);
            foreignAr = money(foreignAr.add(c.amount()));
        }
        for (PayableInvoice invoice : allPostedOpenAp(actor, entityId)) {
            if (functional.equals(invoice.currency())) {
                continue;
            }
            Converted c = toFunctional(actor, entityId, invoice.currency(), functional,
                    invoice.openBalance(), date, fx);
            foreignAp = money(foreignAp.add(c.amount()));
        }
        BigDecimal net = money(foreignAr.subtract(foreignAp));
        BigDecimal shock = shockPercent.divide(HUNDRED, MathContext.DECIMAL64);
        BigDecimal pnl = money(net.multiply(shock));
        return new FxSensitivity(entityId, date, functional, shockPercent.setScale(4, RoundingMode.HALF_UP),
                foreignAr, foreignAp, pnl, fx.missing(), fx.currencies(),
                "Illustrative P&L sensitivity = shockPercent/100 * (foreignAR - foreignAP) "
                        + "in functional currency; not a hedge accounting result.");
    }

    @Override
    @Transactional(readOnly = true)
    public ObsoleteInventoryAssessment obsoleteInventory(Actor actor, long entityId, LocalDate asOf,
                                                         int daysSinceReceipt) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        if (daysSinceReceipt < 0) {
            throw new IllegalArgumentException("daysSinceReceipt must be >= 0.");
        }
        InventoryValuation valuation = inventory.valuation(actor, entityId, null);
        Map<Long, LocalDate> lastMovement = lastMovementBySku(actor, entityId);
        List<ObsoleteInventoryLine> lines = new ArrayList<>();
        BigDecimal obsolete = ZERO;
        boolean ageGap = false;
        Map<Long, InventoryValuationRow> bySku = new LinkedHashMap<>();
        for (InventoryValuationRow row : valuation.rows()) {
            bySku.merge(row.skuId(), row, (a, b) -> new InventoryValuationRow(a.skuId(), a.sku(),
                    a.productName(), a.warehouseCode(), a.binCode(),
                    a.quantity().add(b.quantity()), a.value().add(b.value())));
        }
        for (InventoryValuationRow row : bySku.values()) {
            LocalDate last = lastMovement.get(row.skuId());
            Integer days = null;
            boolean isObsolete = false;
            if (last == null) {
                ageGap = true;
            } else {
                days = (int) java.time.temporal.ChronoUnit.DAYS.between(last, date);
                isObsolete = days >= daysSinceReceipt;
            }
            if (isObsolete) {
                obsolete = money(obsolete.add(money(row.value())));
            }
            lines.add(new ObsoleteInventoryLine(row.skuId(), row.sku(), row.productName(),
                    row.quantity(), money(row.value()), last, days, isObsolete));
        }
        String limitation = ageGap
                ? "Some SKUs lack movement history; age-based obsolescence could not be determined "
                + "for those lines (obsolete=false). Valuation totals still include all FIFO layers."
                : "Obsolescence uses last Inventory movement date vs asOf; receipt-layer age is "
                + "approximated by movement history when available.";
        return new ObsoleteInventoryAssessment(entityId, date, daysSinceReceipt,
                money(valuation.totalValue()), obsolete, limitation, lines);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskScoreComponents score(Actor actor, long entityId, LocalDate asOf) {
        authorizeRead(actor, entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        return computeScore(actor, entityId, date, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    @Override
    @Transactional
    public StressScenarioResult runStress(Actor actor, long entityId, String name, LocalDate asOf,
                                          BigDecimal fxShock, BigDecimal overdueHaircut,
                                          BigDecimal obsoleteHaircut) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        LocalDate date = requiredDate(asOf, "asOf");
        String scenarioName = text(name, 120, "scenario name");
        BigDecimal fx = haircut(fxShock, "fxShock");
        BigDecimal overdue = haircut(overdueHaircut, "overdueHaircut");
        BigDecimal obsolete = haircut(obsoleteHaircut, "obsoleteHaircut");
        RiskScoreComponents base = computeScore(actor, entityId, date, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO);
        RiskScoreComponents stressed = computeScore(actor, entityId, date, fx, overdue, obsolete);
        List<StressScenarioLine> lines = List.of(
                new StressScenarioLine("CREDIT", base.creditComponent(), stressed.creditComponent(),
                        "FX shock applied to foreign AR portion of credit component"),
                new StressScenarioLine("SUPPLIER", base.supplierComponent(),
                        stressed.supplierComponent(), "Unchanged by haircuts"),
                new StressScenarioLine("OVERDUE", base.overdueComponent(),
                        stressed.overdueComponent(), "Overdue haircut raises overdue component"),
                new StressScenarioLine("FX", base.fxComponent(), stressed.fxComponent(),
                        "FX shock raises FX component"),
                new StressScenarioLine("INVENTORY", base.inventoryComponent(),
                        stressed.inventoryComponent(), "Obsolete haircut raises inventory component"),
                new StressScenarioLine("INCIDENT", base.incidentComponent(),
                        stressed.incidentComponent(), "Unchanged by haircuts"));
        long id = insertId("INSERT INTO risk_scenario_snapshot (entity_id, name, as_of, fx_shock, "
                        + "overdue_haircut, obsolete_haircut, base_score, stressed_score, band, "
                        + "created_by, base_missing_input, base_missing_input_note, stressed_missing_input, "
                        + "stressed_missing_input_note) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, scenarioName, date, fx, overdue, obsolete, base.weightedScore(),
                stressed.weightedScore(), stressed.band().name(), actor.id(), base.missingInput(),
                base.missingInputNote(), stressed.missingInput(), stressed.missingInputNote());
        for (StressScenarioLine line : lines) {
            jdbc.update("INSERT INTO risk_scenario_line (entity_id, scenario_id, component_code, "
                            + "base_value, stressed_value, note) VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, id, line.componentCode(), line.baseValue(), line.stressedValue(),
                    line.note());
        }
        audit(actor, "Risk stress scenario " + scenarioName + " persisted");
        return new StressScenarioResult(id, entityId, scenarioName, date, fx, overdue, obsolete,
                base.weightedScore(), stressed.weightedScore(), stressed.band(), actor.id(),
                java.time.Instant.now(), lines);
    }

    @Override
    @Transactional(readOnly = true)
    public StressScenarioResult scenario(Actor actor, long entityId, long scenarioId) {
        authorizeRead(actor, entityId);
        return loadScenario(entityId, scenarioId);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskPage<StressScenarioResult> searchScenarios(Actor actor, long entityId, String text,
                                                          int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        List<Long> ids = jdbc.query("SELECT id FROM risk_scenario_snapshot WHERE entity_id = ? "
                        + "AND LOWER(name) LIKE ? ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, needle, pageSize + 1, offset);
        boolean hasNext = ids.size() > pageSize;
        if (hasNext) {
            ids = ids.subList(0, pageSize);
        }
        List<StressScenarioResult> rows = new ArrayList<>();
        for (Long id : ids) {
            rows.add(loadScenario(entityId, id));
        }
        return new RiskPage<>(rows, hasNext);
    }

    @Override
    @Transactional
    public RiskScenarioComparison compareScenarios(Actor actor, long entityId, long baselineScenarioId,
                                                    long comparedScenarioId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (baselineScenarioId == comparedScenarioId) {
            throw new IllegalArgumentException("Choose two different scenarios to compare.");
        }
        loadScenario(entityId, baselineScenarioId);
        loadScenario(entityId, comparedScenarioId);
        List<Long> existing = jdbc.query("SELECT id FROM risk_scenario_comparison WHERE entity_id = ? "
                        + "AND baseline_scenario_id = ? AND compared_scenario_id = ?",
                (rs, row) -> rs.getLong(1), entityId, baselineScenarioId, comparedScenarioId);
        if (!existing.isEmpty()) {
            return loadScenarioComparison(entityId, existing.getFirst());
        }
        long id = insertId("INSERT INTO risk_scenario_comparison (entity_id, baseline_scenario_id, "
                        + "compared_scenario_id, created_by) VALUES (?, ?, ?, ?)",
                entityId, baselineScenarioId, comparedScenarioId, actor.id());
        audit(actor, "Risk scenario comparison " + id + " created");
        return loadScenarioComparison(entityId, id);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskScenarioComparison scenarioComparison(Actor actor, long entityId, long comparisonId) {
        authorizeRead(actor, entityId);
        return loadScenarioComparison(entityId, comparisonId);
    }

    @Override
    @Transactional(readOnly = true)
    public RiskPage<RiskScenarioComparison> searchScenarioComparisons(Actor actor, long entityId,
                                                                      String text, int page, int size) {
        authorizeRead(actor, entityId);
        int pageSize = boundSize(size);
        int offset = boundPage(page) * pageSize;
        String needle = like(text);
        List<Long> ids = jdbc.query("SELECT c.id FROM risk_scenario_comparison c "
                        + "JOIN risk_scenario_snapshot baseline ON baseline.entity_id = c.entity_id "
                        + "AND baseline.id = c.baseline_scenario_id "
                        + "JOIN risk_scenario_snapshot compared ON compared.entity_id = c.entity_id "
                        + "AND compared.id = c.compared_scenario_id "
                        + "WHERE c.entity_id = ? AND (LOWER(baseline.name) LIKE ? "
                        + "OR LOWER(compared.name) LIKE ? OR CAST(c.id AS VARCHAR) LIKE ?) "
                        + "ORDER BY c.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, needle, needle, needle, pageSize + 1, offset);
        boolean hasNext = ids.size() > pageSize;
        if (hasNext) {
            ids = ids.subList(0, pageSize);
        }
        List<RiskScenarioComparison> rows = new ArrayList<>();
        for (Long id : ids) {
            rows.add(loadScenarioComparison(entityId, id));
        }
        return new RiskPage<>(rows, hasNext);
    }

    @Override
    @Transactional(readOnly = true)
    public StressScenarioInputs scenarioInputs(Actor actor, long entityId, long scenarioId) {
        authorizeRead(actor, entityId);
        List<StressScenarioInputs> rows = jdbc.query(
                "SELECT id, base_missing_input, base_missing_input_note, stressed_missing_input, "
                        + "stressed_missing_input_note FROM risk_scenario_snapshot "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> new StressScenarioInputs(rs.getLong("id"),
                        rs.getObject("base_missing_input", Boolean.class),
                        rs.getString("base_missing_input_note"),
                        rs.getObject("stressed_missing_input", Boolean.class),
                        rs.getString("stressed_missing_input_note")), entityId, scenarioId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Stress scenario not found.");
        }
        return rows.getFirst();
    }

    private RiskScoreComponents computeScore(Actor actor, long entityId, LocalDate asOf,
                                             BigDecimal fxShock, BigDecimal overdueHaircut,
                                             BigDecimal obsoleteHaircut) {
        RiskSettings weights = loadSettings(entityId);
        LegalEntity entity = platform.legalEntity(actor, entityId);
        String functional = entity.currency();
        Set<String> missing = new TreeSet<>();

        // Credit: max exposure/limit ratio across accounts with limits; else open AR intensity.
        BigDecimal credit = ZERO_COMP;
        BigDecimal worst = ZERO_COMP;
        boolean any = false;
        for (CrmAccount account : allCustomerAccounts(actor, entityId)) {
            if (account.customerIdentifier() == null || account.customerIdentifier().isBlank()) {
                continue;
            }
            CustomerCreditExposure exp = exposure(actor, entityId, account.id(), asOf);
            if (exp.missingFx()) {
                if (exp.missingFxCurrencies().isEmpty()) {
                    missing.add("creditFx:" + account.reference());
                } else {
                    exp.missingFxCurrencies().forEach(pair ->
                            missing.add("creditFx:" + account.reference() + ":" + pair));
                }
            }
            BigDecimal component;
            if (exp.creditLimitFunctional() != null
                    && exp.creditLimitFunctional().signum() > 0) {
                BigDecimal ratio = exp.exposureFunctional()
                        .divide(exp.creditLimitFunctional(), MathContext.DECIMAL64)
                        .multiply(HUNDRED);
                component = clip(ratio);
            } else {
                component = clip(exp.exposureFunctional().divide(new BigDecimal("10000"),
                        MathContext.DECIMAL64).multiply(HUNDRED));
            }
            if (fxShock.signum() != 0) {
                FxSensitivity sens = fxSensitivity(actor, entityId, asOf, fxShock);
                BigDecimal bump = sens.pnlSensitivity().abs()
                        .divide(new BigDecimal("1000"), MathContext.DECIMAL64)
                        .multiply(HUNDRED);
                component = clip(component.add(bump));
            }
            worst = worst.max(component);
            any = true;
        }
        credit = any ? worst : ZERO_COMP;
        if (!any) {
            missing.add("credit:noCustomerAccounts");
        }

        BigDecimal supplier = ZERO_COMP;
        SupplierConcentration conc = concentration(actor, entityId, asOf);
        if (conc.missingFx()) {
            if (conc.missingFxCurrencies().isEmpty()) {
                missing.add("supplierFx");
            } else {
                conc.missingFxCurrencies().forEach(pair -> missing.add("supplierFx:" + pair));
            }
        }
        // Top-1 share as concentration risk; HHI/100 as alternate floor.
        BigDecimal top1 = conc.shares().isEmpty() ? ZERO : conc.shares().getFirst().sharePercent();
        BigDecimal fromHhi = conc.herfindahlIndex().divide(new BigDecimal("100"),
                MathContext.DECIMAL64);
        supplier = clip(top1.max(fromHhi));
        if (conc.totalOpenFunctional().signum() == 0) {
            missing.add("supplier:noOpenApOrPo");
        }

        BigDecimal overdueComp = ZERO_COMP;
        BigDecimal overdueAmt = ZERO;
        for (OverdueBalance bal : overdue(actor, entityId, asOf)) {
            if ("CURRENT".equals(bal.bucketCode())) {
                continue;
            }
            overdueAmt = money(overdueAmt.add(bal.amount()));
        }
        overdueComp = clip(overdueAmt.divide(new BigDecimal("5000"), MathContext.DECIMAL64)
                .multiply(HUNDRED));
        if (overdueHaircut.signum() > 0) {
            overdueComp = clip(overdueComp.multiply(BigDecimal.ONE.add(
                    overdueHaircut.divide(HUNDRED, MathContext.DECIMAL64))));
        }

        BigDecimal fxComp = ZERO_COMP;
        BigDecimal shock = fxShock.signum() == 0 ? new BigDecimal("10") : fxShock;
        FxSensitivity sens = fxSensitivity(actor, entityId, asOf, shock);
        if (sens.missingFx()) {
            if (sens.missingFxCurrencies().isEmpty()) {
                missing.add("fxRates");
            } else {
                sens.missingFxCurrencies().forEach(pair -> missing.add("fxRates:" + pair));
            }
        }
        fxComp = clip(sens.pnlSensitivity().abs()
                .divide(new BigDecimal("1000"), MathContext.DECIMAL64).multiply(HUNDRED));
        if (!sens.missingFx() && sens.openForeignArFunctional().signum() == 0
                && sens.openForeignApFunctional().signum() == 0) {
            missing.add("fx:noForeignBalances");
        }

        BigDecimal inventoryComp = ZERO_COMP;
        ObsoleteInventoryAssessment obs = obsoleteInventory(actor, entityId, asOf, 180);
        BigDecimal obsoleteValue = obs.obsoleteValue();
        if (obsoleteHaircut.signum() > 0) {
            obsoleteValue = money(obs.totalValuation().multiply(
                    obsoleteHaircut.divide(HUNDRED, MathContext.DECIMAL64)));
        }
        if (obs.totalValuation().signum() > 0) {
            inventoryComp = clip(obsoleteValue.divide(obs.totalValuation(), MathContext.DECIMAL64)
                    .multiply(HUNDRED));
        } else {
            missing.add("inventory:empty");
        }
        if (obs.lines().stream().anyMatch(line -> line.daysSinceMovement() == null)) {
            missing.add("inventory:movementHistory");
        }

        BigDecimal incidentComp = ZERO_COMP;
        List<RiskIncident> open = jdbc.query(
                "SELECT * FROM risk_incident WHERE entity_id = ? AND status = 'OPEN'",
                (rs, row) -> mapIncident(rs), entityId);
        if (open.isEmpty()) {
            missing.add("incident:noneOpen");
            incidentComp = ZERO_COMP;
        } else {
            int maxSev = open.stream().mapToInt(RiskIncident::severity).max().orElse(0);
            incidentComp = clip(new BigDecimal(maxSev));
        }

        BigDecimal weighted = weights.wCredit().multiply(credit)
                .add(weights.wSupplier().multiply(supplier))
                .add(weights.wOverdue().multiply(overdueComp))
                .add(weights.wFx().multiply(fxComp))
                .add(weights.wInventory().multiply(inventoryComp))
                .add(weights.wIncident().multiply(incidentComp))
                .setScale(4, RoundingMode.HALF_UP);
        RiskBand band = bandFor(weighted);
        boolean missingInput = !missing.isEmpty();
        String note = missingInput
                ? "Missing inputs (zero or excluded as documented): " + String.join("; ", missing)
                : "All components computed from live public APIs.";
        // Suppress unused warning for functional currency documentation path.
        if (functional == null) {
            throw new IllegalStateException("functional currency required");
        }
        return new RiskScoreComponents(scale4(credit), scale4(supplier), scale4(overdueComp),
                scale4(fxComp), scale4(inventoryComp), scale4(incidentComp), weighted, band,
                missingInput, note);
    }

    /** Reads every CRM page so later customer accounts participate in credit scoring.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @return all accounts, with customer identifiers filtered by the scoring rule
     */
    private List<CrmAccount> allCustomerAccounts(Actor actor, long entityId) {
        List<CrmAccount> result = new ArrayList<>();
        int page = 0;
        while (true) {
            var batch = crm.searchAccounts(actor, entityId, "", page, 100);
            result.addAll(batch.entries());
            if (!batch.hasNext()) {
                break;
            }
            page++;
        }
        return result;
    }

    private static final BigDecimal ZERO_COMP = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

    private List<ReceivableInvoice> allPostedOpenAr(Actor actor, long entityId, Long accountId) {
        List<ReceivableInvoice> result = new ArrayList<>();
        int page = 0;
        while (true) {
            var batch = receivables.searchInvoices(actor, entityId, "", ReceivableInvoiceStatus.POSTED,
                    page, 100);
            for (ReceivableInvoice invoice : batch.entries()) {
                if (invoice.openBalance().signum() <= 0) {
                    continue;
                }
                if (accountId != null && invoice.accountId() != accountId) {
                    continue;
                }
                result.add(invoice);
            }
            if (!batch.hasNext()) {
                break;
            }
            page++;
        }
        return result;
    }

    private List<PayableInvoice> allPostedOpenAp(Actor actor, long entityId) {
        return allPostedAp(actor, entityId).stream()
                .filter(invoice -> invoice.openBalance().signum() > 0).toList();
    }

    /**
     * Reads posted AP including settled invoices so billed PO quantities remain covered.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @return posted invoice snapshots across every page
     */
    private List<PayableInvoice> allPostedAp(Actor actor, long entityId) {
        List<PayableInvoice> result = new ArrayList<>();
        int page = 0;
        while (true) {
            var batch = payables.searchInvoices(actor, entityId, "", PayableInvoiceStatus.POSTED,
                    page, 100);
            result.addAll(batch.entries());
            if (!batch.hasNext()) {
                break;
            }
            page++;
        }
        return result;
    }

    private List<SalesOrder> allOrdersForAccount(Actor actor, long entityId, long accountId) {
        List<SalesOrder> result = new ArrayList<>();
        int page = 0;
        while (true) {
            var batch = sales.searchOrders(actor, entityId, "", null, page, 100);
            for (SalesOrder order : batch.entries()) {
                if (order.accountId() == accountId) {
                    result.add(order);
                }
            }
            if (!batch.hasNext()) {
                break;
            }
            page++;
        }
        return result;
    }

    private List<PurchaseOrder> allOpenPurchaseOrders(Actor actor, long entityId) {
        List<PurchaseOrder> result = new ArrayList<>();
        for (String status : OPEN_PO_STATUSES) {
            int page = 0;
            while (true) {
                var batch = procurement.searchPurchaseOrders(actor, entityId, "", status, page, 100);
                result.addAll(batch.entries());
                if (!batch.hasNext()) {
                    break;
                }
                page++;
            }
        }
        // Also include PARTIALLY_RECEIVED already in set; RECEIVED with returns may still have AP.
        return result;
    }

    private Map<Long, LocalDate> lastMovementBySku(Actor actor, long entityId) {
        Map<Long, LocalDate> last = new HashMap<>();
        int page = 0;
        while (true) {
            var batch = inventory.searchMovements(actor, entityId, "", page, 100);
            for (InventoryMovement movement : batch.entries()) {
                for (var line : movement.lines()) {
                    last.merge(line.skuId(), movement.movementDate(),
                            (a, b) -> a.isAfter(b) ? a : b);
                }
            }
            if (!batch.hasNext()) {
                break;
            }
            page++;
            if (page > 50) {
                break;
            }
        }
        return last;
    }

    private Converted toFunctional(Actor actor, long entityId, String sourceCurrency,
                                   String functional, BigDecimal amount, LocalDate asOf,
                                   FxAccumulator fx) {
        if (amount == null || amount.signum() == 0) {
            return new Converted(ZERO, false);
        }
        if (sourceCurrency.equals(functional)) {
            return new Converted(money(amount), false);
        }
        BigDecimal rate = lookupFx(actor, entityId, sourceCurrency, functional, asOf);
        if (rate == null) {
            fx.mark(sourceCurrency + "/" + functional);
            return new Converted(ZERO, true);
        }
        return new Converted(money(amount.multiply(rate)), false);
    }

    private BigDecimal lookupFx(Actor actor, long entityId, String source, String target,
                                LocalDate asOf) {
        if (source.equals(target)) {
            return BigDecimal.ONE;
        }
        BigDecimal direct = latestFxRateAtOrBefore(actor, entityId, source, target, asOf);
        if (direct != null) {
            return direct;
        }
        // Try inverse
        BigDecimal inverse = latestFxRateAtOrBefore(actor, entityId, target, source, asOf);
        if (inverse != null && inverse.signum() > 0) {
            return BigDecimal.ONE.divide(inverse, MathContext.DECIMAL64);
        }
        return null;
    }

    /** Finds the newest eligible observation while respecting Pricing's bounded page size. */
    private BigDecimal latestFxRateAtOrBefore(Actor actor, long entityId, String source, String target,
                                               LocalDate asOf) {
        int pageNumber = 0;
        while (true) {
            var page = pricing.searchFxRates(actor, entityId, source, target, pageNumber, MAX_SIZE);
            for (PricingFxRate rate : page.entries()) {
                if (!rate.asOf().isAfter(asOf)) {
                    return rate.rate();
                }
            }
            if (!page.hasNext()) {
                return null;
            }
            pageNumber++;
        }
    }

    private void transition(Actor actor, long entityId, long riskItemId,
                            Set<RiskItemStatus> from, RiskItemStatus to, String note,
                            String rejectReason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RiskItem item = loadItem(entityId, riskItemId);
        if (!from.contains(item.status())) {
            throw new IllegalArgumentException("Cannot transition risk item from " + item.status()
                    + " to " + to + ".");
        }
        String historyNote = text(note, 400, "note");
        jdbc.update("UPDATE risk_item SET status = ?, reject_reason = ?, "
                        + "updated_at = CURRENT_TIMESTAMP, version = version + 1 "
                        + "WHERE entity_id = ? AND id = ?",
                to.name(), rejectReason, entityId, riskItemId);
        appendHistory(entityId, riskItemId, item.status(), to, historyNote, actor.id());
        audit(actor, "Risk item " + riskItemId + " " + item.status() + " → " + to);
    }

    private void appendHistory(long entityId, long riskItemId, RiskItemStatus from,
                               RiskItemStatus to, String note, String actorId) {
        jdbc.update("INSERT INTO risk_item_history (entity_id, risk_item_id, from_status, to_status, "
                        + "note, actor_id) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, riskItemId, from == null ? null : from.name(), to.name(), note, actorId);
    }

    private void updateMitigationApproval(long entityId, long mitigationId,
                                          RiskMitigationApprovalStatus from,
                                          RiskMitigationApprovalStatus to, String note, Actor actor) {
        jdbc.update("UPDATE risk_mitigation SET approval_status = ? WHERE entity_id = ? AND id = ?",
                to.name(), entityId, mitigationId);
        jdbc.update("INSERT INTO risk_mitigation_approval_history (entity_id, mitigation_id, "
                        + "from_status, to_status, note, actor_id) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, mitigationId, from.name(), to.name(), note, actor.id());
        RiskMitigation mitigation = loadMitigation(entityId, mitigationId);
        RiskItem item = loadItem(entityId, mitigation.riskItemId());
        appendHistory(entityId, item.id(), item.status(), item.status(),
                "Mitigation " + mitigationId + " approval " + to.name(), actor.id());
        audit(actor, "Risk mitigation " + mitigationId + " approval " + to.name());
    }

    private RiskSettings loadSettings(long entityId) {
        List<RiskSettings> rows = jdbc.query("SELECT * FROM risk_settings WHERE entity_id = ?",
                (rs, row) -> new RiskSettings(entityId, rs.getBigDecimal("w_credit"),
                        rs.getBigDecimal("w_supplier"), rs.getBigDecimal("w_overdue"),
                        rs.getBigDecimal("w_fx"), rs.getBigDecimal("w_inventory"),
                        rs.getBigDecimal("w_incident")), entityId);
        if (!rows.isEmpty()) {
            return rows.getFirst();
        }
        return new RiskSettings(entityId, DEFAULT_W, new BigDecimal("0.200000"),
                new BigDecimal("0.200000"), new BigDecimal("0.150000"),
                new BigDecimal("0.100000"), new BigDecimal("0.100000"));
    }

    private RiskItem loadItem(long entityId, long riskItemId) {
        List<RiskItem> rows = jdbc.query("SELECT * FROM risk_item WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapItem(rs), entityId, riskItemId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Risk item not found.");
        }
        return rows.getFirst();
    }

    private RiskIncident loadIncident(long entityId, long incidentId) {
        List<RiskIncident> rows = jdbc.query(
                "SELECT * FROM risk_incident WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapIncident(rs), entityId, incidentId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Risk incident not found.");
        }
        return rows.getFirst();
    }

    private RiskMitigation loadMitigation(long entityId, long mitigationId) {
        List<RiskMitigation> rows = jdbc.query(
                "SELECT * FROM risk_mitigation WHERE entity_id = ? AND id = ?",
                (rs, row) -> mapMitigation(rs), entityId, mitigationId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Risk mitigation not found.");
        }
        return rows.getFirst();
    }

    private RiskMitigationApproval loadMitigationApproval(long entityId, long mitigationId) {
        List<RiskMitigationApproval> rows = jdbc.query(
                "SELECT id, approval_status FROM risk_mitigation WHERE entity_id = ? AND id = ?",
                (rs, row) -> new RiskMitigationApproval(rs.getLong("id"),
                        RiskMitigationApprovalStatus.valueOf(rs.getString("approval_status"))),
                entityId, mitigationId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Risk mitigation not found.");
        }
        return rows.getFirst();
    }

    private StressScenarioResult loadScenario(long entityId, long scenarioId) {
        List<StressScenarioResult> headers = jdbc.query(
                "SELECT * FROM risk_scenario_snapshot WHERE entity_id = ? AND id = ?",
                (rs, row) -> {
                    List<StressScenarioLine> lines = jdbc.query(
                            "SELECT * FROM risk_scenario_line WHERE entity_id = ? AND scenario_id = ? "
                                    + "ORDER BY component_code",
                            (lrs, lrow) -> new StressScenarioLine(lrs.getString("component_code"),
                                    lrs.getBigDecimal("base_value"),
                                    lrs.getBigDecimal("stressed_value"),
                                    lrs.getString("note")),
                            entityId, scenarioId);
                    return new StressScenarioResult(rs.getLong("id"), entityId,
                            rs.getString("name"), rs.getDate("as_of").toLocalDate(),
                            rs.getBigDecimal("fx_shock"), rs.getBigDecimal("overdue_haircut"),
                            rs.getBigDecimal("obsolete_haircut"), rs.getBigDecimal("base_score"),
                            rs.getBigDecimal("stressed_score"),
                            RiskBand.valueOf(rs.getString("band")), rs.getString("created_by"),
                            rs.getTimestamp("created_at").toInstant(), lines);
                }, entityId, scenarioId);
        if (headers.isEmpty()) {
            throw new IllegalArgumentException("Stress scenario not found.");
        }
        return headers.getFirst();
    }

    private RiskScenarioComparison loadScenarioComparison(long entityId, long comparisonId) {
        List<RiskScenarioComparison> rows = jdbc.query(
                "SELECT * FROM risk_scenario_comparison WHERE entity_id = ? AND id = ?",
                (rs, row) -> {
                    StressScenarioResult baseline = loadScenario(entityId, rs.getLong("baseline_scenario_id"));
                    StressScenarioResult compared = loadScenario(entityId, rs.getLong("compared_scenario_id"));
                    List<RiskScenarioComparisonLine> lines = new ArrayList<>();
                    for (StressScenarioLine baselineLine : baseline.lines()) {
                        StressScenarioLine comparedLine = compared.lines().stream()
                                .filter(line -> line.componentCode().equals(baselineLine.componentCode()))
                                .findFirst().orElseThrow(() -> new IllegalStateException(
                                        "Compared scenario is missing component "
                                                + baselineLine.componentCode() + "."));
                        lines.add(new RiskScenarioComparisonLine(baselineLine.componentCode(),
                                baselineLine.baseValue(), comparedLine.baseValue(),
                                scale4(comparedLine.baseValue().subtract(baselineLine.baseValue())),
                                baselineLine.stressedValue(), comparedLine.stressedValue(),
                                scale4(comparedLine.stressedValue().subtract(baselineLine.stressedValue()))));
                    }
                    return new RiskScenarioComparison(rs.getLong("id"), entityId, baseline, compared,
                            scale4(compared.baseScore().subtract(baseline.baseScore())),
                            scale4(compared.stressedScore().subtract(baseline.stressedScore())),
                            rs.getString("created_by"), rs.getTimestamp("created_at").toInstant(), lines);
                }, entityId, comparisonId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Risk scenario comparison not found.");
        }
        return rows.getFirst();
    }

    private RiskItem mapItem(ResultSet rs) throws SQLException {
        Integer residual = rs.getObject("residual_score") == null ? null : rs.getInt("residual_score");
        return new RiskItem(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("category"),
                rs.getString("title"), rs.getString("description"),
                RiskItemStatus.valueOf(rs.getString("status")),
                rs.getInt("inherent_likelihood"), rs.getInt("inherent_impact"),
                rs.getInt("inherent_score"), residual, rs.getString("owner_persona"),
                rs.getString("reject_reason"), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant());
    }

    private RiskItemHistory mapHistory(ResultSet rs) throws SQLException {
        String from = rs.getString("from_status");
        return new RiskItemHistory(rs.getLong("id"), rs.getLong("risk_item_id"),
                from == null ? null : RiskItemStatus.valueOf(from),
                RiskItemStatus.valueOf(rs.getString("to_status")), rs.getString("note"),
                rs.getString("actor_id"), rs.getTimestamp("occurred_at").toInstant());
    }

    private RiskIncident mapIncident(ResultSet rs) throws SQLException {
        Long itemId = rs.getObject("risk_item_id") == null ? null : rs.getLong("risk_item_id");
        var closed = rs.getTimestamp("closed_at");
        return new RiskIncident(rs.getLong("id"), rs.getLong("entity_id"), itemId,
                rs.getString("title"), rs.getString("description"), rs.getInt("severity"),
                rs.getDate("occurred_on").toLocalDate(), rs.getString("status"),
                rs.getString("created_by"), rs.getTimestamp("created_at").toInstant(),
                closed == null ? null : closed.toInstant());
    }

    private RiskMitigation mapMitigation(ResultSet rs) throws SQLException {
        var completed = rs.getTimestamp("completed_at");
        var due = rs.getDate("due_on");
        return new RiskMitigation(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("risk_item_id"), rs.getString("title"), rs.getString("description"),
                rs.getString("assignee"), due == null ? null : due.toLocalDate(),
                rs.getString("status"), rs.getString("evidence_note"), rs.getString("created_by"),
                rs.getTimestamp("created_at").toInstant(),
                completed == null ? null : completed.toInstant(), rs.getString("completed_by"));
    }

    private RiskMitigationApprovalHistory mapMitigationApprovalHistory(ResultSet rs) throws SQLException {
        String from = rs.getString("from_status");
        return new RiskMitigationApprovalHistory(rs.getLong("id"), rs.getLong("mitigation_id"),
                from == null ? null : RiskMitigationApprovalStatus.valueOf(from),
                RiskMitigationApprovalStatus.valueOf(rs.getString("to_status")), rs.getString("note"),
                rs.getString("actor_id"), rs.getTimestamp("occurred_at").toInstant());
    }

    private RiskCreditLimit mapCreditLimit(ResultSet rs) throws SQLException {
        return new RiskCreditLimit(rs.getLong("id"), rs.getLong("entity_id"),
                rs.getLong("crm_account_id"), rs.getString("currency"),
                money(rs.getBigDecimal("credit_limit")), rs.getString("updated_by"),
                rs.getTimestamp("updated_at").toInstant());
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (actor == null || entityId < 1) {
            throw new IllegalArgumentException("Actor and legal entity are required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null) {
            throw new IllegalArgumentException("Actor is required.");
        }
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may change risk records.");
        }
        authorizeRead(actor, entityId);
    }

    private void lockEntity(long entityId) {
        List<Long> ids = jdbc.query("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Legal entity not found.");
        }
    }

    private void audit(Actor actor, String description) {
        platform.recordAuditEvent(actor, description);
    }

    private long insertId(String sql, Object... values) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, new String[]{"id"});
            for (int index = 0; index < values.length; index++) {
                statement.setObject(index + 1, values[index]);
            }
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("Insert did not return a generated identifier.");
        }
        return key.longValue();
    }

    private static int inherentScore(int likelihood, int impact) {
        return BigDecimal.valueOf(likelihood).multiply(BigDecimal.valueOf(impact))
                .divide(HUNDRED, 0, RoundingMode.HALF_UP).intValue();
    }

    private static RiskBand bandFor(BigDecimal score) {
        if (score.compareTo(new BigDecimal("30")) < 0) {
            return RiskBand.LOW;
        }
        if (score.compareTo(new BigDecimal("60")) < 0) {
            return RiskBand.MEDIUM;
        }
        if (score.compareTo(new BigDecimal("80")) < 0) {
            return RiskBand.HIGH;
        }
        return RiskBand.CRITICAL;
    }

    private static BigDecimal clip(BigDecimal value) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            return ZERO_COMP;
        }
        if (value.compareTo(HUNDRED) > 0) {
            return HUNDRED.setScale(4, RoundingMode.HALF_UP);
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale4(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal pct(BigDecimal part, BigDecimal total) {
        return part.multiply(HUNDRED).divide(total, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal money(BigDecimal value) {
        return value == null ? ZERO : value.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal moneyExact(BigDecimal value, String label) {
        if (value == null || value.scale() > 2) {
            throw new IllegalArgumentException(label + " must have at most 2 decimals.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal weight(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must be >= 0.");
        }
        return value.setScale(6, RoundingMode.HALF_UP);
    }

    private static BigDecimal haircut(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException(label + " must be >= 0.");
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private static int boundScore(int value, String label) {
        if (value < 0 || value > 100) {
            throw new IllegalArgumentException(label + " must be between 0 and 100.");
        }
        return value;
    }

    private static int boundPage(int page) {
        if (page < 0 || page > 1000) {
            throw new IllegalArgumentException("page must be 0–1000.");
        }
        return page;
    }

    private static int boundSize(int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new IllegalArgumentException("size must be 1–" + MAX_SIZE + ".");
        }
        return size;
    }

    private static String like(String text) {
        if (text == null || text.isBlank()) {
            return "%";
        }
        if (text.length() > 100) {
            throw new IllegalArgumentException("search text max 100 characters.");
        }
        return "%" + text.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static String text(String value, int max, String label) {
        if (value == null || value.isBlank() || value.length() > max) {
            throw new IllegalArgumentException(label + " is required (max " + max + ").");
        }
        return value.trim();
    }

    private static String currencyCode(String currency) {
        if (currency == null || !currency.matches("[A-Z]{3}")) {
            throw new IllegalArgumentException("Currency must be a 3-letter ISO code.");
        }
        return currency;
    }

    private static LocalDate requiredDate(LocalDate date, String label) {
        if (date == null) {
            throw new IllegalArgumentException(label + " is required.");
        }
        return date;
    }

    /**
     * Identifies a PO line within this query's selected legal entity.
     * @param orderId public Procurement order identifier
     * @param lineNumber line number within that order
     */
    private record PoLineKey(long orderId, int lineNumber) {}

    private record Converted(BigDecimal amount, boolean missing) {}

    private static final class FxAccumulator {
        private final Set<String> currencies = new TreeSet<>();

        void mark(String pair) {
            currencies.add(pair);
        }

        boolean missing() {
            return !currencies.isEmpty();
        }

        List<String> currencies() {
            return List.copyOf(currencies);
        }
    }

    private static final class Agg {
        final long supplierId;
        String reference;
        String name;
        BigDecimal openAp = ZERO;
        BigDecimal openPo = ZERO;
        BigDecimal total = ZERO;

        Agg(long supplierId, String reference, String name) {
            this.supplierId = supplierId;
            this.reference = reference;
            this.name = name;
        }
    }
}
