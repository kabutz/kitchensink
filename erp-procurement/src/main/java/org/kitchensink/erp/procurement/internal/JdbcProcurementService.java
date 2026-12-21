// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingFxRate;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.procurement.api.ProcurementPage;
import org.kitchensink.erp.procurement.api.ProcurementHistory;
import org.kitchensink.erp.procurement.api.PurchaseOrderAmendment;
import org.kitchensink.erp.procurement.api.PurchasePipelineLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptSummary;
import org.kitchensink.erp.procurement.api.PurchaseReceiptSummaryGroup;
import org.kitchensink.erp.procurement.api.ProcurementRequestLine;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrder;
import org.kitchensink.erp.procurement.api.PurchaseOrderLine;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceipt;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptLineRequest;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshot;
import org.kitchensink.erp.procurement.api.PurchaseReceiptMatchingSnapshotLine;
import org.kitchensink.erp.procurement.api.PurchaseReceiptValuationStatus;
import org.kitchensink.erp.procurement.api.PurchaseRequisition;
import org.kitchensink.erp.procurement.api.PurchaseRequisitionLine;
import org.kitchensink.erp.procurement.api.RequestForQuote;
import org.kitchensink.erp.procurement.api.SourcingDecision;
import org.kitchensink.erp.procurement.api.SupplierBid;
import org.kitchensink.erp.procurement.api.SupplierBidLine;
import org.kitchensink.erp.procurement.api.SupplierCatalogItem;
import org.kitchensink.erp.procurement.api.SupplierContract;
import org.kitchensink.erp.procurement.api.SupplierOfferLine;
import org.kitchensink.erp.procurement.api.SupplierRating;
import org.kitchensink.erp.procurement.api.SupplierReturn;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entity-serialized procurement service. Supplier and SKU identity is read
 * through public module APIs; procurement owns every persisted document here.
 */
public class JdbcProcurementService implements ProcurementService {
    private static final Set<String> CURRENCIES = Set.of("EUR", "USD", "GBP");
    private static final Set<String> CONTRACT_STATES = Set.of("DRAFT", "ACTIVE", "CLOSED");
    private static final Set<String> REQUISITION_STATES = Set.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED", "CANCELLED");
    private static final Set<String> RFQ_STATES = Set.of("DRAFT", "OPEN", "AWARDED", "CLOSED");
    private static final Set<String> ORDER_STATES = Set.of(
            "DRAFT", "SUBMITTED", "APPROVED", "REJECTED", "ACKNOWLEDGED",
            "PARTIALLY_RECEIVED", "RECEIVED", "CANCELLED");
    private static final RowMapper<SupplierContract> CONTRACT_ROW = (rs, row) ->
            new SupplierContract(rs.getLong("id"), rs.getLong("supplier_id"), rs.getString("supplier_name"),
                    rs.getString("reference"), rs.getString("currency"), rs.getDate("starts_on").toLocalDate(),
                    rs.getDate("ends_on").toLocalDate(), rs.getString("status"));
    private static final RowMapper<PurchaseRequisitionLine> REQUISITION_LINE_ROW = (rs, row) ->
            new PurchaseRequisitionLine(rs.getInt("line_number"), rs.getLong("sku_id"), rs.getString("sku_code"),
                    rs.getString("description"), rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                    rs.getBigDecimal("estimated_unit_price"), rs.getBigDecimal("approved_quantity"));
    private static final RowMapper<PurchaseOrderLine> ORDER_LINE_ROW = (rs, row) ->
            new PurchaseOrderLine(rs.getInt("line_number"), rs.getLong("sku_id"), rs.getString("sku_code"),
                    rs.getString("description"), rs.getBigDecimal("ordered_quantity"),
                    rs.getBigDecimal("received_quantity"), rs.getBigDecimal("returned_quantity"),
                    rs.getBigDecimal("cancelled_quantity"), rs.getString("unit_code"),
                    rs.getBigDecimal("unit_price"), rs.getBigDecimal("landed_cost_estimate"));
    private static final RowMapper<SupplierReturn> SUPPLIER_RETURN_ROW = (rs, row) ->
            new SupplierReturn(rs.getLong("id"), rs.getString("reference"), rs.getLong("receipt_id"),
                    rs.getInt("line_number"), rs.getBigDecimal("quantity"),
                    rs.getDate("returned_on").toLocalDate(), rs.getString("reason"), rs.getString("status"),
                    rs.getBoolean("financially_posted"));
    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CrmService crm;
    private final CatalogService catalog;
    private final PricingService pricing;
    private final Clock clock;

    /** Creates the procurement service with public Platform, CRM, Catalog and Pricing contracts. */
    public JdbcProcurementService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                  CatalogService catalog, PricingService pricing) {
        this(jdbc, platform, crm, catalog, pricing, Clock.systemUTC());
    }

    /** Creates the service with an explicit business clock for repeatable date decisions. */
    public JdbcProcurementService(JdbcTemplate jdbc, PlatformService platform, CrmService crm,
                                  CatalogService catalog, PricingService pricing, Clock clock) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.crm = crm;
        this.catalog = catalog;
        this.pricing = pricing;
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    @Transactional
    public void configure(Actor actor, long entityId, BigDecimal approvalLimit, BigDecimal overReceiptPercent) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        BigDecimal limit = nonnegativeMoney(approvalLimit, "Approval limit");
        BigDecimal tolerance = nonnegativePercent(overReceiptPercent, "Over-receipt tolerance");
        if (tolerance.compareTo(new BigDecimal("100.00")) > 0) {
            throw new IllegalArgumentException("Over-receipt tolerance must not exceed 100%.");
        }
        jdbc.update("MERGE INTO procurement_settings (entity_id, approval_limit, over_receipt_percent, updated_by) "
                        + "KEY(entity_id) VALUES (?, ?, ?, ?)",
                entityId, limit, tolerance, actor.id());
        audit(actor, "Procurement settings updated for entity " + entityId);
    }

    @Override
    @Transactional
    public void setSupplierBlocked(Actor actor, long entityId, long supplierId, boolean blocked, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        supplier(actor, entityId, supplierId);
        boolean current = supplierBlocked(actor, entityId, supplierId);
        if (current == blocked) {
            return;
        }
        String note = required(reason, 240, "Supplier control reason");
        jdbc.update("MERGE INTO procurement_supplier_control "
                        + "(entity_id, supplier_id, blocked, reason, updated_by) KEY(entity_id, supplier_id) "
                        + "VALUES (?, ?, ?, ?, ?)",
                entityId, supplierId, blocked, note, actor.id());
        String status = blocked ? "BLOCKED" : "ACTIVE";
        history(actor, entityId, "SUPPLIER", supplierId, status, note);
        audit(actor, "Procurement supplier " + supplierId + " changed to " + status + ": " + note);
    }

    @Override
    public boolean supplierBlocked(Actor actor, long entityId, long supplierId) {
        authorizeRead(actor, entityId);
        supplier(actor, entityId, supplierId);
        return count("SELECT COUNT(*) FROM procurement_supplier_control "
                + "WHERE entity_id = ? AND supplier_id = ? AND blocked = TRUE", entityId, supplierId) > 0;
    }

    @Override
    public List<ProcurementHistory> history(Actor actor, long entityId, String documentType, long documentId) {
        authorizeRead(actor, entityId);
        String type = state(documentType, Set.of("SUPPLIER", "CONTRACT", "REQUISITION", "RFQ", "BID",
                "ORDER", "RECEIPT", "RETURN"),
                "document type");
        String table = switch (type) {
            case "SUPPLIER" -> "procurement_supplier_control";
            case "CONTRACT" -> "procurement_supplier_contract";
            case "REQUISITION" -> "procurement_requisition";
            case "RFQ" -> "procurement_rfq";
            case "BID" -> "procurement_bid";
            case "ORDER" -> "procurement_purchase_order";
            case "RECEIPT" -> "procurement_receipt";
            case "RETURN" -> "procurement_supplier_return";
            default -> throw new IllegalArgumentException("Invalid procurement document type.");
        };
        String exists = type.equals("SUPPLIER")
                ? "SELECT COUNT(*) FROM " + table + " WHERE entity_id = ? AND supplier_id = ?"
                : "SELECT COUNT(*) FROM " + table + " WHERE entity_id = ? AND id = ?";
        if (count(exists, entityId, documentId) == 0) {
            throw new IllegalArgumentException("Procurement document not found.");
        }
        return List.copyOf(jdbc.query("SELECT id, document_type, document_id, status, note, changed_by, changed_at "
                        + "FROM procurement_history WHERE entity_id = ? AND document_type = ? AND document_id = ? "
                        + "ORDER BY id",
                (rs, row) -> new ProcurementHistory(rs.getLong("id"), rs.getString("document_type"),
                        rs.getLong("document_id"), rs.getString("status"), rs.getString("note"),
                        rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()),
                entityId, type, documentId));
    }

    @Override
    @Transactional
    public long createSupplierContract(Actor actor, long entityId, long supplierId, String reference,
                                       String currency, LocalDate startsOn, LocalDate endsOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount supplier = supplier(actor, entityId, supplierId);
        requireUnblockedSupplier(actor, entityId, supplierId);
        String ref = code(reference, "Supplier contract reference", 40);
        String moneyCode = currency(currency);
        LocalDate start = date(startsOn, "Contract start date");
        LocalDate end = date(endsOn, "Contract end date");
        if (end.isBefore(start)) {
            throw new IllegalArgumentException("Contract end date must not precede its start date.");
        }
        try {
            long id = insertId("INSERT INTO procurement_supplier_contract "
                            + "(entity_id, supplier_id, supplier_name, reference, currency, starts_on, ends_on, "
                            + "status, created_by) VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?)",
                    entityId, supplierId, supplier.name(), ref, moneyCode, start, end, actor.id());
            history(actor, entityId, "CONTRACT", id, "DRAFT", "Created");
            audit(actor, "Supplier contract created: " + ref + " for " + supplier.reference());
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Supplier contract reference already exists in this entity.", ex);
        }
    }

    @Override
    public ProcurementPage<SupplierContract> searchSupplierContracts(Actor actor, long entityId, String text,
                                                                      String status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, status, CONTRACT_STATES, page, size);
        String filter = status == null || status.isBlank() ? null : status.strip().toUpperCase(Locale.ROOT);
        String query = "SELECT c.id FROM procurement_supplier_contract c WHERE c.entity_id = ? "
                + "AND (? IS NULL OR c.status = ?) AND (? = '' OR LOCATE(LOWER(?), LOWER(c.reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(c.supplier_name)) > 0) "
                + "ORDER BY c.starts_on DESC, c.id DESC LIMIT ? OFFSET ?";
        List<Long> ids = jdbc.query(query, (rs, row) -> rs.getLong(1), entityId, filter, filter,
                text, text, text, size, (long) page * size);
        long total = count("SELECT COUNT(*) FROM procurement_supplier_contract c WHERE c.entity_id = ? "
                + "AND (? IS NULL OR c.status = ?) AND (? = '' OR LOCATE(LOWER(?), LOWER(c.reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(c.supplier_name)) > 0)",
                entityId, filter, filter, text, text, text);
        return page(ids, total, page, size, id -> contract(actor, entityId, id));
    }

    @Override
    @Transactional
    public void changeSupplierContractStatus(Actor actor, long entityId, long contractId, String status) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String target = state(status, CONTRACT_STATES, "supplier contract");
        String current = requiredRow("SELECT status FROM procurement_supplier_contract WHERE entity_id = ? AND id = ?",
                String.class, "Supplier contract not found.", entityId, contractId);
        if (current.equals(target)) {
            return;
        }
        if (!(current.equals("DRAFT") && (target.equals("ACTIVE") || target.equals("CLOSED")))
                && !(current.equals("ACTIVE") && target.equals("CLOSED"))) {
            throw new IllegalArgumentException("Supplier contract transition is not allowed.");
        }
        jdbc.update("UPDATE procurement_supplier_contract SET status = ? WHERE entity_id = ? AND id = ?",
                target, entityId, contractId);
        history(actor, entityId, "CONTRACT", contractId, target, "Status changed");
        audit(actor, "Supplier contract " + contractId + " changed to " + target);
    }

    @Override
    @Transactional
    public long setSupplierCatalogItem(Actor actor, long entityId, long supplierId, long skuId,
                                       String supplierItemCode, String unitCode, BigDecimal unitPrice,
                                       String currency, int leadDays) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount supplier = supplier(actor, entityId, supplierId);
        requireUnblockedSupplier(actor, entityId, supplierId);
        CatalogSku sku = activeSku(actor, entityId, skuId);
        String supplierCode = code(supplierItemCode, "Supplier item code", 60);
        String unit = unit(unitCode);
        requireSkuUnit(actor, entityId, sku, unit);
        BigDecimal price = nonnegativePrice(unitPrice, "Supplier item price");
        String moneyCode = currency(currency);
        if (leadDays < 0 || leadDays > 3650) {
            throw new IllegalArgumentException("Supplier lead time must be between 0 and 3650 days.");
        }
        List<Long> existing = jdbc.query("SELECT id FROM procurement_supplier_catalog "
                + "WHERE entity_id = ? AND supplier_id = ? AND sku_id = ?",
                (rs, row) -> rs.getLong(1), entityId, supplierId, skuId);
        long id;
        try {
            if (existing.isEmpty()) {
                id = insertId("INSERT INTO procurement_supplier_catalog "
                                    + "(entity_id, supplier_id, supplier_name, sku_id, sku_code, description, "
                                    + "supplier_item_code, unit_code, unit_price, currency, lead_days, created_by) "
                                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            entityId, supplierId, supplier.name(), skuId, sku.sku(), sku.name(),
                            supplierCode, unit, price, moneyCode, leadDays, actor.id());
            } else {
                id = existing.getFirst();
                jdbc.update("UPDATE procurement_supplier_catalog SET supplier_name = ?, sku_code = ?, "
                            + "description = ?, supplier_item_code = ?, unit_code = ?, unit_price = ?, "
                            + "currency = ?, lead_days = ?, created_by = ? "
                            + "WHERE entity_id = ? AND id = ?",
                        supplier.name(), sku.sku(), sku.name(), supplierCode, unit, price, moneyCode,
                        leadDays, actor.id(), entityId, id);
            }
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Supplier item code is already in use.", ex);
        }
        audit(actor, "Supplier catalog item saved for " + sku.sku() + " at " + supplier.reference());
        return id;
    }

    @Override
    public ProcurementPage<SupplierCatalogItem> searchSupplierCatalog(Actor actor, long entityId,
                                                                       String text, Long supplierId,
                                                                       int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, null, Set.of(), page, size);
        if (supplierId != null) {
            supplier(actor, entityId, supplierId);
        }
        List<CatalogEntry> entries = jdbc.query("SELECT id, supplier_id, sku_id, supplier_item_code, unit_code, "
                        + "supplier_name, sku_code, description, unit_price, currency, lead_days "
                        + "FROM procurement_supplier_catalog "
                        + "WHERE entity_id = ? AND (? IS NULL OR supplier_id = ?) "
                        + "AND (? = '' OR LOCATE(LOWER(?), LOWER(supplier_item_code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(sku_code)) > 0 OR LOCATE(LOWER(?), LOWER(description)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(supplier_name)) > 0) ORDER BY supplier_item_code "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> new CatalogEntry(rs.getLong("id"), rs.getLong("supplier_id"), rs.getLong("sku_id"),
                        rs.getString("supplier_item_code"), rs.getString("unit_code"),
                        rs.getBigDecimal("unit_price"), rs.getString("currency"), rs.getInt("lead_days"),
                        rs.getString("supplier_name"), rs.getString("sku_code"), rs.getString("description")),
                entityId, supplierId, supplierId, text, text, text, text, text, size, (long) page * size);
        long total = count("SELECT COUNT(*) FROM procurement_supplier_catalog WHERE entity_id = ? "
                        + "AND (? IS NULL OR supplier_id = ?) AND (? = '' "
                        + "OR LOCATE(LOWER(?), LOWER(supplier_item_code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(sku_code)) > 0 OR LOCATE(LOWER(?), LOWER(description)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(supplier_name)) > 0)",
                entityId, supplierId, supplierId, text, text, text, text, text);
        List<SupplierCatalogItem> rows = entries.stream().map(this::catalogItem).toList();
        return new ProcurementPage<>(rows, total, page, size, (long) (page + 1) * size < total);
    }

    @Override
    @Transactional
    public long createRequisition(Actor actor, long entityId, String reference, LocalDate requiredBy,
                                  String currency, List<ProcurementRequestLine> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, "Requisition reference", 40);
        LocalDate requiredDate = date(requiredBy, "Required-by date");
        String moneyCode = currency(currency);
        List<RequisitionInput> input = requisitionLines(actor, entityId, lines);
        try {
            long id = insertId("INSERT INTO procurement_requisition "
                            + "(entity_id, reference, required_by, currency, functional_currency, status, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, 'DRAFT', ?)",
                    entityId, ref, requiredDate, moneyCode, entity(actor, entityId).currency(), actor.id());
            insertRequisitionLines(entityId, id, input);
            history(actor, entityId, "REQUISITION", id, "DRAFT", "Created");
            audit(actor, "Purchase requisition created: " + ref);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Requisition reference already exists in this entity.", ex);
        }
    }

    @Override
    public PurchaseRequisition requisition(Actor actor, long entityId, long requisitionId) {
        authorizeRead(actor, entityId);
        var header = jdbc.query("SELECT * FROM procurement_requisition WHERE entity_id = ? AND id = ?",
                (rs, row) -> new RequisitionHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getDate("required_by").toLocalDate(), rs.getString("currency"),
                        rs.getString("status"), rs.getString("decision_note")),
                entityId, requisitionId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Purchase requisition not found."));
        List<PurchaseRequisitionLine> lines = jdbc.query("SELECT * FROM procurement_requisition_line "
                        + "WHERE entity_id = ? AND requisition_id = ? ORDER BY line_number",
                REQUISITION_LINE_ROW, entityId, requisitionId);
        return new PurchaseRequisition(header.id(), entityId, header.reference(), header.requiredBy(),
                header.currency(), header.status(), header.decisionNote(), lines);
    }

    @Override
    public ProcurementPage<PurchaseRequisition> searchRequisitions(Actor actor, long entityId, String text,
                                                                    String status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, status, REQUISITION_STATES, page, size);
        String state = normalizedFilter(status);
        String filter = text.toLowerCase(Locale.ROOT);
        String from = " FROM procurement_requisition r WHERE r.entity_id = ? "
                + "AND (? IS NULL OR r.status = ?) AND (? = '' OR LOCATE(?, LOWER(r.reference)) > 0 "
                + "OR EXISTS (SELECT 1 FROM procurement_requisition_line l WHERE l.entity_id = r.entity_id "
                + "AND l.requisition_id = r.id AND (LOCATE(?, LOWER(l.sku_code)) > 0 "
                + "OR LOCATE(?, LOWER(l.description)) > 0)))";
        List<Long> ids = jdbc.query("SELECT r.id" + from + " ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, filter, filter, filter, filter,
                size, (long) page * size);
        long total = count("SELECT COUNT(*)" + from, entityId, state, state, filter, filter, filter, filter);
        return page(ids, total, page, size, id -> requisition(actor, entityId, id));
    }

    @Override
    @Transactional
    public void submitRequisition(Actor actor, long entityId, long requisitionId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseRequisition req = requisition(actor, entityId, requisitionId);
        transition(req.status(), "DRAFT", "SUBMITTED", "Requisition");
        BigDecimal total = req.lines().stream()
                .map(line -> line.quantity().multiply(line.estimatedUnitPrice()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal fx = fxRate(actor, entityId, req.currency(), entity(actor, entityId).currency(), today());
        jdbc.update("UPDATE procurement_requisition SET status = 'SUBMITTED', functional_amount = ?, "
                        + "approval_fx_rate = ? WHERE entity_id = ? AND id = ?",
                money(total.multiply(fx)), fx, entityId, requisitionId);
        history(actor, entityId, "REQUISITION", requisitionId, "SUBMITTED", "Submitted for approval");
        audit(actor, "Purchase requisition submitted: " + req.reference());
    }

    @Override
    @Transactional
    public void approveRequisition(Actor actor, long entityId, long requisitionId, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseRequisition req = requisition(actor, entityId, requisitionId);
        transition(req.status(), "SUBMITTED", "APPROVED", "Requisition");
        BigDecimal limit = approvalLimit(entityId);
        BigDecimal amount = jdbc.queryForObject("SELECT functional_amount FROM procurement_requisition "
                + "WHERE entity_id = ? AND id = ?", BigDecimal.class, entityId, requisitionId);
        if (amount.compareTo(limit) > 0) {
            throw new IllegalArgumentException("Requisition exceeds the configured administrator approval limit.");
        }
        String creatorId = jdbc.queryForObject("SELECT created_by FROM procurement_requisition "
                + "WHERE entity_id = ? AND id = ?", String.class, entityId, requisitionId);
        requireDistinctApprover(actor, creatorId, submittedBy(entityId, "REQUISITION", requisitionId));
        String decision = text(note, 240, "Approval note", false);
        jdbc.update("UPDATE procurement_requisition SET status = 'APPROVED', decision_note = ? "
                + "WHERE entity_id = ? AND id = ?", decision, entityId, requisitionId);
        jdbc.update("UPDATE procurement_requisition_line SET approved_quantity = quantity "
                + "WHERE entity_id = ? AND requisition_id = ?", entityId, requisitionId);
        history(actor, entityId, "REQUISITION", requisitionId, "APPROVED", decision);
        audit(actor, "Purchase requisition approved: " + req.reference());
    }

    @Override
    @Transactional
    public void rejectRequisition(Actor actor, long entityId, long requisitionId, String reason) {
        decideRequisition(actor, entityId, requisitionId, "REJECTED", reason);
    }

    @Override
    @Transactional
    public void cancelRequisition(Actor actor, long entityId, long requisitionId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseRequisition req = requisition(actor, entityId, requisitionId);
        if (!(req.status().equals("DRAFT") || req.status().equals("SUBMITTED"))) {
            throw new IllegalArgumentException("Only a draft or submitted requisition can be cancelled.");
        }
        String note = required(reason, 240, "Cancellation reason");
        jdbc.update("UPDATE procurement_requisition SET status = 'CANCELLED', decision_note = ? "
                + "WHERE entity_id = ? AND id = ?", note, entityId, requisitionId);
        history(actor, entityId, "REQUISITION", requisitionId, "CANCELLED", note);
        audit(actor, "Purchase requisition cancelled: " + req.reference());
    }

    private void decideRequisition(Actor actor, long entityId, long requisitionId, String target, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseRequisition req = requisition(actor, entityId, requisitionId);
        transition(req.status(), "SUBMITTED", target, "Requisition");
        String note = required(reason, 240, "Decision reason");
        jdbc.update("UPDATE procurement_requisition SET status = ?, decision_note = ? WHERE entity_id = ? AND id = ?",
                target, note, entityId, requisitionId);
        history(actor, entityId, "REQUISITION", requisitionId, target, note);
        audit(actor, "Purchase requisition " + target.toLowerCase(Locale.ROOT) + ": " + req.reference());
    }

    private void insertRequisitionLines(long entityId, long requisitionId, List<RequisitionInput> lines) {
        int index = 1;
        for (RequisitionInput line : lines) {
            jdbc.update("INSERT INTO procurement_requisition_line "
                            + "(entity_id, requisition_id, line_number, sku_id, sku_code, description, quantity, "
                            + "unit_code, estimated_unit_price, approved_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0)",
                    entityId, requisitionId, index++, line.sku().id(), line.sku().sku(), line.sku().name(),
                    line.quantity(), line.unitCode(), line.unitPrice());
        }
    }

    private List<RequisitionInput> requisitionLines(Actor actor, long entityId,
                                                    List<ProcurementRequestLine> requested) {
        if (requested == null || requested.isEmpty() || requested.size() > 100) {
            throw new IllegalArgumentException("A requisition must contain between 1 and 100 lines.");
        }
        List<RequisitionInput> lines = new ArrayList<>();
        for (ProcurementRequestLine line : requested) {
            if (line == null) {
                throw new IllegalArgumentException("Requisition line is required.");
            }
            CatalogSku sku = activeSku(actor, entityId, line.skuId());
            lines.add(new RequisitionInput(sku, positiveQuantity(line.quantity()), unit(line.unitCode()),
                    nonnegativePrice(line.estimatedUnitPrice(), "Estimated unit price")));
            requireSkuUnit(actor, entityId, sku, unit(line.unitCode()));
        }
        return List.copyOf(lines);
    }

    @Override
    @Transactional
    public long createRequestForQuote(Actor actor, long entityId, String reference, long requisitionId,
                                      LocalDate closesOn, List<Long> supplierIds) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseRequisition req = requisition(actor, entityId, requisitionId);
        if (!req.status().equals("APPROVED")) {
            throw new IllegalArgumentException("Only an approved requisition can be sourced by RFQ.");
        }
        String ref = code(reference, "RFQ reference", 40);
        LocalDate closeDate = date(closesOn, "RFQ closing date");
        if (supplierIds == null || supplierIds.size() < 2 || supplierIds.size() > 20
                || supplierIds.stream().distinct().count() != supplierIds.size()) {
            throw new IllegalArgumentException("An RFQ requires 2–20 distinct invited suppliers.");
        }
        List<CrmAccount> suppliers = supplierIds.stream().map(id -> {
            CrmAccount account = supplier(actor, entityId, id);
            requireUnblockedSupplier(actor, entityId, id);
            return account;
        }).toList();
        try {
            long id = insertId("INSERT INTO procurement_rfq "
                            + "(entity_id, reference, requisition_id, closes_on, status, created_by) "
                            + "VALUES (?, ?, ?, ?, 'DRAFT', ?)",
                    entityId, ref, requisitionId, closeDate, actor.id());
            for (CrmAccount supplier : suppliers) {
                jdbc.update("INSERT INTO procurement_rfq_supplier "
                                + "(entity_id, rfq_id, supplier_id, supplier_name) VALUES (?, ?, ?, ?)",
                        entityId, id, supplier.id(), supplier.name());
            }
            history(actor, entityId, "RFQ", id, "DRAFT", "Created with " + suppliers.size() + " suppliers");
            audit(actor, "Request for quote created: " + ref);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("RFQ reference already exists in this entity.", ex);
        }
    }

    @Override
    public RequestForQuote requestForQuote(Actor actor, long entityId, long rfqId) {
        authorizeRead(actor, entityId);
        RfqHeader header = jdbc.query("SELECT id, reference, requisition_id, closes_on, status FROM procurement_rfq "
                        + "WHERE entity_id = ? AND id = ?",
                (rs, row) -> new RfqHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getLong("requisition_id"), rs.getDate("closes_on").toLocalDate(), rs.getString("status")),
                entityId, rfqId).stream().findFirst().orElseThrow(() -> new IllegalArgumentException("RFQ not found."));
        List<Long> invited = jdbc.query("SELECT supplier_id FROM procurement_rfq_supplier "
                + "WHERE entity_id = ? AND rfq_id = ? ORDER BY supplier_id",
                (rs, row) -> rs.getLong(1), entityId, rfqId);
        return new RequestForQuote(header.id(), header.reference(), header.requisitionId(), header.closesOn(),
                header.status(), requisition(actor, entityId, header.requisitionId()).lines(), invited);
    }

    @Override
    public ProcurementPage<RequestForQuote> searchRequestsForQuote(Actor actor, long entityId, String text,
                                                                   String status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, status, RFQ_STATES, page, size);
        String state = normalizedFilter(status);
        String filter = text.toLowerCase(Locale.ROOT);
        String from = " FROM procurement_rfq r WHERE r.entity_id = ? AND (? IS NULL OR r.status = ?) "
                + "AND (? = '' OR LOCATE(?, LOWER(r.reference)) > 0 OR EXISTS "
                + "(SELECT 1 FROM procurement_rfq_supplier i WHERE i.entity_id = r.entity_id "
                + "AND i.rfq_id = r.id AND LOCATE(?, LOWER(i.supplier_name)) > 0))";
        List<Long> ids = jdbc.query("SELECT r.id" + from + " ORDER BY r.closes_on, r.id LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, filter, filter, filter,
                size, (long) page * size);
        long total = count("SELECT COUNT(*)" + from, entityId, state, state, filter, filter, filter);
        return page(ids, total, page, size, id -> requestForQuote(actor, entityId, id));
    }

    @Override
    @Transactional
    public void openRequestForQuote(Actor actor, long entityId, long rfqId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RequestForQuote rfq = requestForQuote(actor, entityId, rfqId);
        transition(rfq.status(), "DRAFT", "OPEN", "RFQ");
        if (rfq.closesOn().isBefore(today())) {
            throw new IllegalArgumentException("An RFQ cannot open after its closing date.");
        }
        jdbc.update("UPDATE procurement_rfq SET status = 'OPEN' WHERE entity_id = ? AND id = ?", entityId, rfqId);
        history(actor, entityId, "RFQ", rfqId, "OPEN", "Bids invited");
        audit(actor, "Request for quote opened: " + rfq.reference());
    }

    @Override
    @Transactional
    public void closeRequestForQuote(Actor actor, long entityId, long rfqId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RequestForQuote rfq = requestForQuote(actor, entityId, rfqId);
        if (rfq.status().equals("CLOSED")) {
            return;
        }
        if (!(rfq.status().equals("DRAFT") || rfq.status().equals("OPEN"))) {
            throw new IllegalArgumentException("Only a draft or open RFQ can be closed.");
        }
        String note = required(reason, 240, "RFQ closure reason");
        List<Long> submitted = jdbc.query("SELECT id FROM procurement_bid WHERE entity_id = ? AND rfq_id = ? "
                        + "AND status = 'SUBMITTED' ORDER BY id",
                (rs, row) -> rs.getLong(1), entityId, rfqId);
        jdbc.update("UPDATE procurement_bid SET status = 'NOT_SELECTED' WHERE entity_id = ? AND rfq_id = ? "
                        + "AND status = 'SUBMITTED'",
                entityId, rfqId);
        for (long bidId : submitted) {
            history(actor, entityId, "BID", bidId, "NOT_SELECTED", note);
        }
        jdbc.update("UPDATE procurement_rfq SET status = 'CLOSED' WHERE entity_id = ? AND id = ?",
                entityId, rfqId);
        history(actor, entityId, "RFQ", rfqId, "CLOSED", note);
        audit(actor, "Request for quote closed: " + rfq.reference() + " — " + note);
    }

    @Override
    @Transactional
    public long submitBid(Actor actor, long entityId, long rfqId, long supplierId, String currency,
                          LocalDate validThrough, List<SupplierOfferLine> offerLines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RequestForQuote rfq = requestForQuote(actor, entityId, rfqId);
        if (!rfq.status().equals("OPEN")) {
            throw new IllegalArgumentException("Bids can only be recorded on an open RFQ.");
        }
        CrmAccount supplier = supplier(actor, entityId, supplierId);
        requireUnblockedSupplier(actor, entityId, supplierId);
        boolean invited = rfq.invitedSupplierIds().contains(supplierId);
        if (!invited) {
            throw new IllegalArgumentException("Supplier was not invited to this RFQ.");
        }
        String moneyCode = currency(currency);
        if (!moneyCode.equals(requisition(actor, entityId, rfq.requisitionId()).currency())) {
            throw new IllegalArgumentException("Bid currency must match the requisition currency.");
        }
        LocalDate validity = date(validThrough, "Bid validity date");
        if (validity.isBefore(today())) {
            throw new IllegalArgumentException("Bid validity date cannot be in the past.");
        }
        List<SupplierOfferLine> offers = validateOffers(rfq.lines(), offerLines);
        BigDecimal total = offers.stream().map(line -> money(line.quantity().multiply(line.unitPrice())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        try {
            long id = insertId("INSERT INTO procurement_bid "
                            + "(entity_id, rfq_id, supplier_id, supplier_name, currency, valid_through, status, total, "
                            + "submitted_by) VALUES (?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?)",
                    entityId, rfqId, supplierId, supplier.name(), moneyCode, validity, money(total), actor.id());
            for (int i = 0; i < offers.size(); i++) {
                SupplierOfferLine offer = offers.get(i);
                PurchaseRequisitionLine requested = rfq.lines().get(i);
                BigDecimal lineTotal = money(offer.quantity().multiply(offer.unitPrice()));
                jdbc.update("INSERT INTO procurement_bid_line "
                                + "(entity_id, bid_id, line_number, sku_id, sku_code, quantity, unit_code, unit_price, "
                                + "line_total) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, id, i + 1, requested.skuId(), requested.skuCode(), offer.quantity(),
                        offer.unitCode(), offer.unitPrice(), lineTotal);
            }
            history(actor, entityId, "BID", id, "SUBMITTED", "Submitted for RFQ " + rfq.reference());
            audit(actor, "Supplier bid submitted for RFQ " + rfq.reference());
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("This supplier already submitted a bid for the RFQ.", ex);
        }
    }

    @Override
    @Transactional
    public void withdrawBid(Actor actor, long entityId, long rfqId, long bidId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RequestForQuote rfq = requestForQuote(actor, entityId, rfqId);
        SupplierBid bid = bid(actor, entityId, bidId);
        if (bid.rfqId() != rfqId || !rfq.status().equals("OPEN") || !bid.status().equals("SUBMITTED")) {
            throw new IllegalArgumentException("Only a submitted bid on an open RFQ can be withdrawn.");
        }
        String note = required(reason, 240, "Bid withdrawal reason");
        jdbc.update("UPDATE procurement_bid SET status = 'WITHDRAWN' WHERE entity_id = ? AND id = ?",
                entityId, bidId);
        history(actor, entityId, "BID", bidId, "WITHDRAWN", note);
        audit(actor, "Supplier bid withdrawn from RFQ " + rfq.reference() + ": " + note);
    }

    @Override
    public List<SupplierBid> bids(Actor actor, long entityId, long rfqId) {
        authorizeRead(actor, entityId);
        requestForQuote(actor, entityId, rfqId);
        List<Long> ids = jdbc.query("SELECT id FROM procurement_bid WHERE entity_id = ? AND rfq_id = ? "
                + "ORDER BY total, supplier_id, id", (rs, row) -> rs.getLong(1), entityId, rfqId);
        return ids.stream().map(id -> bid(actor, entityId, id)).toList();
    }

    @Override
    @Transactional
    public SourcingDecision selectBid(Actor actor, long entityId, long rfqId, long bidId, String rationale) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RequestForQuote rfq = requestForQuote(actor, entityId, rfqId);
        if (!rfq.status().equals("OPEN")) {
            throw new IllegalArgumentException("A bid can only be selected while the RFQ is open.");
        }
        SupplierBid selected = bid(actor, entityId, bidId);
        if (selected.rfqId() != rfqId || !selected.status().equals("SUBMITTED")
                || selected.validThrough().isBefore(today())) {
            throw new IllegalArgumentException("Selected bid is missing, expired or not eligible.");
        }
        requireUnblockedSupplier(actor, entityId, selected.supplierId());
        String note = required(rationale, 240, "Sourcing rationale");
        long id = insertId("INSERT INTO procurement_sourcing_decision "
                        + "(entity_id, rfq_id, bid_id, supplier_id, supplier_name, quoted_total, rationale, decided_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, rfqId, bidId, selected.supplierId(), selected.supplierName(),
                selected.total(), note, actor.id());
        List<Long> submitted = jdbc.query("SELECT id FROM procurement_bid WHERE entity_id = ? AND rfq_id = ? "
                        + "AND status = 'SUBMITTED' ORDER BY id",
                (rs, row) -> rs.getLong(1), entityId, rfqId);
        jdbc.update("UPDATE procurement_bid SET status = CASE WHEN id = ? THEN 'SELECTED' ELSE 'NOT_SELECTED' END "
                + "WHERE entity_id = ? AND rfq_id = ? AND status = 'SUBMITTED'", bidId, entityId, rfqId);
        for (long submittedBidId : submitted) {
            String bidStatus = submittedBidId == bidId ? "SELECTED" : "NOT_SELECTED";
            history(actor, entityId, "BID", submittedBidId, bidStatus,
                    submittedBidId == bidId ? note : "Another bid was selected");
        }
        jdbc.update("UPDATE procurement_rfq SET status = 'AWARDED' WHERE entity_id = ? AND id = ?", entityId, rfqId);
        history(actor, entityId, "RFQ", rfqId, "AWARDED", note);
        audit(actor, "Sourcing award selected for RFQ " + rfq.reference());
        return sourcingDecision(actor, entityId, id);
    }

    private List<SupplierOfferLine> validateOffers(List<PurchaseRequisitionLine> requested,
                                                    List<SupplierOfferLine> offers) {
        if (offers == null || offers.size() != requested.size()) {
            throw new IllegalArgumentException("A bid must quote every RFQ line exactly once.");
        }
        List<SupplierOfferLine> bySku = new ArrayList<>();
        for (PurchaseRequisitionLine line : requested) {
            List<SupplierOfferLine> match = offers.stream().filter(offer -> offer != null && offer.skuId() == line.skuId())
                    .toList();
            if (match.size() != 1) {
                throw new IllegalArgumentException("Bid lines must match each requested SKU exactly once.");
            }
            SupplierOfferLine offer = match.getFirst();
            if (positiveQuantity(offer.quantity()).compareTo(line.quantity()) != 0
                    || !unit(offer.unitCode()).equals(line.unitCode())) {
                throw new IllegalArgumentException("Bid quantity and unit must match the RFQ line.");
            }
            bySku.add(new SupplierOfferLine(offer.skuId(), offer.quantity(), offer.unitCode(),
                    nonnegativePrice(offer.unitPrice(), "Bid unit price")));
        }
        return List.copyOf(bySku);
    }

    @Override
    @Transactional
    public long createPurchaseOrder(Actor actor, long entityId, String reference, long supplierId,
                                   String currency, LocalDate orderDate, List<PurchaseOrderLineRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        supplier(actor, entityId, supplierId);
        return createOrder(actor, entityId, reference, supplierId, currency, orderDate, lines, null, null, null);
    }

    @Override
    @Transactional
    public long createPurchaseOrderFromAward(Actor actor, long entityId, long rfqId, String reference,
                                             LocalDate orderDate) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        RequestForQuote rfq = requestForQuote(actor, entityId, rfqId);
        if (!rfq.status().equals("AWARDED")) {
            throw new IllegalArgumentException("Only an awarded RFQ can create a purchase order.");
        }
        SourcingDecision decision = sourcingDecisionForRfq(actor, entityId, rfqId);
        SupplierBid selected = bid(actor, entityId, decision.selectedBidId());
        String ref = code(reference, "Purchase order reference", 40);
        LocalDate date = date(orderDate, "Purchase order date");
        List<Long> existingIds = jdbc.query("SELECT id FROM procurement_purchase_order "
                        + "WHERE entity_id = ? AND rfq_id = ?",
                (rs, row) -> rs.getLong(1), entityId, rfqId);
        if (!existingIds.isEmpty()) {
            long existingId = existingIds.getFirst();
            PurchaseOrder existing = purchaseOrder(actor, entityId, existingId);
            long existingBidId = jdbc.queryForObject("SELECT bid_id FROM procurement_purchase_order "
                    + "WHERE entity_id = ? AND id = ?", Long.class, entityId, existingId);
            if (existing.reference().equals(ref) && existing.orderDate().equals(date)
                    && existingBidId == selected.id()) {
                return existingId;
            }
            throw new IllegalArgumentException("The selected award already has a purchase order.");
        }
        List<PurchaseOrderLineRequest> lines = selected.lines().stream()
                .map(line -> new PurchaseOrderLineRequest(line.skuId(), line.quantity(), line.unitCode(),
                        line.unitPrice(), line.skuCode())).toList();
        return createOrder(actor, entityId, ref, selected.supplierId(), selected.currency(), date,
                lines, requisitionIdForRfq(entityId, rfqId), rfqId, selected.id());
    }

    private long createOrder(Actor actor, long entityId, String reference, long supplierId, String currency,
                             LocalDate orderDate, List<PurchaseOrderLineRequest> requested,
                             Long requisitionId, Long rfqId, Long bidId) {
        String ref = code(reference, "Purchase order reference", 40);
        String moneyCode = currency(currency);
        LocalDate date = date(orderDate, "Purchase order date");
        List<OrderInput> lines = orderLines(actor, entityId, requested);
        LegalEntity entity = entity(actor, entityId);
        try {
            CrmAccount supplier = supplier(actor, entityId, supplierId);
            requireUnblockedSupplier(actor, entityId, supplierId);
            long id = insertId("INSERT INTO procurement_purchase_order "
                            + "(entity_id, reference, supplier_id, supplier_name, currency, order_date, requisition_id, "
                            + "rfq_id, bid_id, functional_currency, status, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?)",
                    entityId, ref, supplierId, supplier.name(), moneyCode, date, requisitionId, rfqId, bidId,
                    entity.currency(), actor.id());
            for (int i = 0; i < lines.size(); i++) {
                OrderInput line = lines.get(i);
                jdbc.update("INSERT INTO procurement_purchase_order_line "
                                + "(entity_id, purchase_order_id, line_number, sku_id, sku_code, description, "
                                + "ordered_quantity, unit_code, unit_price) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, id, i + 1, line.sku().id(), line.sku().sku(), line.description(),
                        line.quantity(), line.unitCode(), line.unitPrice());
            }
            history(actor, entityId, "ORDER", id, "DRAFT", "Created");
            audit(actor, "Purchase order created: " + ref);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Purchase order reference already exists in this entity.", ex);
        }
    }

    @Override
    public PurchaseOrder purchaseOrder(Actor actor, long entityId, long purchaseOrderId) {
        authorizeRead(actor, entityId);
        OrderHeader header = jdbc.query("SELECT o.* FROM procurement_purchase_order o "
                        + "WHERE o.entity_id = ? AND o.id = ?",
                (rs, row) -> new OrderHeader(rs.getLong("id"), rs.getString("reference"),
                        rs.getLong("supplier_id"), rs.getString("supplier_name"), rs.getString("currency"),
                        rs.getDate("order_date").toLocalDate(), rs.getString("status")),
                entityId, purchaseOrderId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Purchase order not found."));
        List<PurchaseOrderLine> lines = jdbc.query("SELECT * FROM procurement_purchase_order_line "
                        + "WHERE entity_id = ? AND purchase_order_id = ? ORDER BY line_number",
                ORDER_LINE_ROW, entityId, purchaseOrderId);
        BigDecimal total = lines.stream().map(line -> line.orderedQuantity().multiply(line.unitPrice()))
                .map(JdbcProcurementService::money).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PurchaseOrder(header.id(), entityId, header.reference(), header.supplierId(),
                header.supplierName(), header.currency(), header.orderDate(), header.status(), total, lines);
    }

    @Override
    public List<PurchaseOrderAmendment> purchaseOrderAmendments(Actor actor, long entityId, long purchaseOrderId) {
        authorizeRead(actor, entityId);
        purchaseOrder(actor, entityId, purchaseOrderId);
        return List.copyOf(jdbc.query("SELECT id, line_number, old_quantity, old_unit_price, new_quantity, "
                        + "new_unit_price, reason, changed_by, changed_at FROM procurement_order_amendment "
                        + "WHERE entity_id = ? AND purchase_order_id = ? ORDER BY id",
                (rs, row) -> new PurchaseOrderAmendment(rs.getLong("id"), rs.getInt("line_number"),
                        rs.getBigDecimal("old_quantity"), rs.getBigDecimal("old_unit_price"),
                        rs.getBigDecimal("new_quantity"), rs.getBigDecimal("new_unit_price"),
                        rs.getString("reason"), rs.getString("changed_by"), rs.getTimestamp("changed_at").toInstant()),
                entityId, purchaseOrderId));
    }

    @Override
    public ProcurementPage<PurchaseOrder> searchPurchaseOrders(Actor actor, long entityId, String text,
                                                               String status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, status, ORDER_STATES, page, size);
        String state = normalizedFilter(status);
        String filter = text.toLowerCase(Locale.ROOT);
        String from = " FROM procurement_purchase_order o WHERE o.entity_id = ? "
                + "AND (? IS NULL OR o.status = ?) AND (? = '' OR LOCATE(?, LOWER(o.reference)) > 0 "
                + "OR LOCATE(?, LOWER(o.supplier_name)) > 0 OR EXISTS (SELECT 1 FROM procurement_purchase_order_line l "
                + "WHERE l.entity_id = o.entity_id AND l.purchase_order_id = o.id "
                + "AND LOCATE(?, LOWER(l.sku_code)) > 0))";
        List<Long> ids = jdbc.query("SELECT o.id" + from + " ORDER BY o.order_date DESC, o.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, state, state, filter, filter, filter, filter,
                size, (long) page * size);
        long total = count("SELECT COUNT(*)" + from, entityId, state, state, filter, filter, filter, filter);
        return page(ids, total, page, size, id -> purchaseOrder(actor, entityId, id));
    }

    @Override
    public List<PurchasePipelineLine> purchasePipeline(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT o.currency, COUNT(DISTINCT o.id) AS order_count, "
                        + "SUM(ROUND(l.unit_price * (l.ordered_quantity - l.received_quantity "
                        + "- l.cancelled_quantity), 2)) "
                        + "AS remaining_net FROM procurement_purchase_order o "
                        + "JOIN procurement_purchase_order_line l ON l.entity_id = o.entity_id "
                        + "AND l.purchase_order_id = o.id WHERE o.entity_id = ? "
                        + "AND o.status IN ('APPROVED', 'ACKNOWLEDGED', 'PARTIALLY_RECEIVED') "
                        + "AND l.ordered_quantity > l.received_quantity + l.cancelled_quantity "
                        + "GROUP BY o.currency ORDER BY o.currency",
                (rs, row) -> new PurchasePipelineLine(rs.getString("currency"),
                        rs.getLong("order_count"), rs.getBigDecimal("remaining_net")), entityId));
    }

    @Override
    @Transactional
    public void submitPurchaseOrder(Actor actor, long entityId, long purchaseOrderId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        transition(order.status(), "DRAFT", "SUBMITTED", "Purchase order");
        requireUnblockedSupplier(actor, entityId, order.supplierId());
        BigDecimal sourceTotal = order.total();
        BigDecimal fx = fxRate(actor, entityId, order.currency(), entity(actor, entityId).currency(), order.orderDate());
        jdbc.update("UPDATE procurement_purchase_order SET status = 'SUBMITTED', functional_amount = ?, "
                        + "approval_fx_rate = ? WHERE entity_id = ? AND id = ?",
                money(sourceTotal.multiply(fx)), fx, entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, "SUBMITTED", "Submitted for approval");
        audit(actor, "Purchase order submitted: " + order.reference());
    }

    @Override
    @Transactional
    public void approvePurchaseOrder(Actor actor, long entityId, long purchaseOrderId, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        transition(order.status(), "SUBMITTED", "APPROVED", "Purchase order");
        requireUnblockedSupplier(actor, entityId, order.supplierId());
        BigDecimal amount = jdbc.queryForObject("SELECT functional_amount FROM procurement_purchase_order "
                + "WHERE entity_id = ? AND id = ?", BigDecimal.class, entityId, purchaseOrderId);
        if (amount.compareTo(approvalLimit(entityId)) > 0) {
            throw new IllegalArgumentException("Purchase order exceeds the configured administrator approval limit.");
        }
        String creatorId = jdbc.queryForObject("SELECT created_by FROM procurement_purchase_order "
                + "WHERE entity_id = ? AND id = ?", String.class, entityId, purchaseOrderId);
        requireDistinctApprover(actor, creatorId, submittedBy(entityId, "ORDER", purchaseOrderId));
        String decision = text(note, 240, "Approval note", false);
        jdbc.update("UPDATE procurement_purchase_order SET status = 'APPROVED' WHERE entity_id = ? AND id = ?",
                entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, "APPROVED", decision);
        audit(actor, "Purchase order approved: " + order.reference());
    }

    @Override
    @Transactional
    public void rejectPurchaseOrder(Actor actor, long entityId, long purchaseOrderId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        transition(order.status(), "SUBMITTED", "REJECTED", "Purchase order");
        String note = required(reason, 240, "Rejection reason");
        jdbc.update("UPDATE procurement_purchase_order SET status = 'REJECTED' WHERE entity_id = ? AND id = ?",
                entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, "REJECTED", note);
        audit(actor, "Purchase order rejected: " + order.reference());
    }

    @Override
    @Transactional
    public void acknowledgePurchaseOrder(Actor actor, long entityId, long purchaseOrderId,
                                        String supplierReference, LocalDate acknowledgedOn) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        transition(order.status(), "APPROVED", "ACKNOWLEDGED", "Purchase order");
        requireUnblockedSupplier(actor, entityId, order.supplierId());
        String ackReference = code(supplierReference, "Supplier acknowledgment reference", 60);
        LocalDate date = date(acknowledgedOn, "Acknowledgment date");
        jdbc.update("INSERT INTO procurement_supplier_acknowledgment "
                        + "(entity_id, purchase_order_id, supplier_reference, acknowledged_on, acknowledged_by) "
                        + "VALUES (?, ?, ?, ?, ?)",
                entityId, purchaseOrderId, ackReference, date, actor.id());
        jdbc.update("UPDATE procurement_purchase_order SET status = 'ACKNOWLEDGED' "
                + "WHERE entity_id = ? AND id = ?", entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, "ACKNOWLEDGED", ackReference);
        audit(actor, "Supplier acknowledgment recorded for order " + order.reference());
    }

    @Override
    @Transactional
    public void amendPurchaseOrderLine(Actor actor, long entityId, long purchaseOrderId, int lineNumber,
                                      BigDecimal newQuantity, BigDecimal newUnitPrice, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        if (!(order.status().equals("ACKNOWLEDGED") || order.status().equals("PARTIALLY_RECEIVED"))) {
            throw new IllegalArgumentException("Only an acknowledged open order can be amended.");
        }
        PurchaseOrderLine line = orderLine(order, lineNumber);
        BigDecimal quantity = positiveQuantity(newQuantity);
        BigDecimal price = nonnegativePrice(newUnitPrice, "Amended unit price");
        if (quantity.compareTo(line.receivedQuantity().add(line.cancelledQuantity())) < 0) {
            throw new IllegalArgumentException("Amended ordered quantity cannot be below received plus cancelled.");
        }
        BigDecimal amendedTotal = order.lines().stream()
                .map(item -> item.lineNumber() == lineNumber
                        ? quantity.multiply(price)
                        : item.orderedQuantity().multiply(item.unitPrice()))
                .map(JdbcProcurementService::money).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal approvalRate = jdbc.queryForObject("SELECT approval_fx_rate FROM procurement_purchase_order "
                + "WHERE entity_id = ? AND id = ?", BigDecimal.class, entityId, purchaseOrderId);
        if (money(amendedTotal.multiply(approvalRate)).compareTo(approvalLimit(entityId)) > 0) {
            throw new IllegalArgumentException("Amendment would exceed the configured administrator approval limit.");
        }
        String note = required(reason, 240, "Amendment reason");
        jdbc.update("INSERT INTO procurement_order_amendment "
                        + "(entity_id, purchase_order_id, line_number, old_quantity, old_unit_price, new_quantity, "
                        + "new_unit_price, reason, changed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, purchaseOrderId, lineNumber, line.orderedQuantity(), line.unitPrice(),
                quantity, price, note, actor.id());
        jdbc.update("UPDATE procurement_purchase_order_line SET ordered_quantity = ?, unit_price = ? "
                + "WHERE entity_id = ? AND purchase_order_id = ? AND line_number = ?",
                quantity, price, entityId, purchaseOrderId, lineNumber);
        jdbc.update("UPDATE procurement_purchase_order SET functional_amount = ? "
                        + "WHERE entity_id = ? AND id = ?",
                money(amendedTotal.multiply(approvalRate)), entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, order.status(), note);
        audit(actor, "Purchase order line amended: " + order.reference() + "/" + lineNumber);
    }

    @Override
    @Transactional
    public void cancelPurchaseOrderOpenQuantity(Actor actor, long entityId, long purchaseOrderId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        if (!(order.status().equals("ACKNOWLEDGED") || order.status().equals("PARTIALLY_RECEIVED"))) {
            throw new IllegalArgumentException("Only an acknowledged open order can be cancelled.");
        }
        String note = required(reason, 240, "Cancellation reason");
        List<PurchaseOrderLine> lines = order.lines();
        for (PurchaseOrderLine line : lines) {
            BigDecimal remaining = line.outstandingQuantity();
            if (remaining.signum() > 0) {
                jdbc.update("UPDATE procurement_purchase_order_line SET cancelled_quantity = cancelled_quantity + ? "
                                + "WHERE entity_id = ? AND purchase_order_id = ? AND line_number = ?",
                        remaining, entityId, purchaseOrderId, line.lineNumber());
            }
        }
        String target = lines.stream().allMatch(line -> line.receivedQuantity().signum() == 0)
                ? "CANCELLED" : "RECEIVED";
        jdbc.update("UPDATE procurement_purchase_order SET status = ? WHERE entity_id = ? AND id = ?",
                target, entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, target, note);
        audit(actor, "Open purchase-order quantities cancelled: " + order.reference());
    }

    private List<OrderInput> orderLines(Actor actor, long entityId, List<PurchaseOrderLineRequest> requested) {
        if (requested == null || requested.isEmpty() || requested.size() > 100) {
            throw new IllegalArgumentException("A purchase order must contain between 1 and 100 lines.");
        }
        List<OrderInput> lines = new ArrayList<>();
        for (PurchaseOrderLineRequest line : requested) {
            if (line == null) {
                throw new IllegalArgumentException("Purchase-order line is required.");
            }
            CatalogSku sku = activeSku(actor, entityId, line.skuId());
            String unitCode = unit(line.unitCode());
            requireSkuUnit(actor, entityId, sku, unitCode);
            lines.add(new OrderInput(sku, line.description() == null || line.description().isBlank()
                    ? sku.name() : required(line.description(), 160, "Order line description"),
                    positiveQuantity(line.quantity()), unitCode,
                    nonnegativePrice(line.unitPrice(), "Purchase-order unit price")));
        }
        return List.copyOf(lines);
    }

    @Override
    @Transactional
    public long recordReceipt(Actor actor, long entityId, long purchaseOrderId, String sourceKey,
                             String reference, LocalDate receivedOn, List<PurchaseReceiptLineRequest> requested) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String key = required(sourceKey, 80, "Receipt source key");
        String ref = code(reference, "Supplier receipt reference", 40);
        LocalDate date = date(receivedOn, "Receipt date");
        List<ReceiptRequestLine> normalizedLines = normalizeReceiptLines(requested);
        List<Long> priorIds = jdbc.query("SELECT id FROM procurement_receipt WHERE entity_id = ? AND source_key = ?",
                (rs, row) -> rs.getLong(1), entityId, key);
        if (!priorIds.isEmpty()) {
            PurchaseReceipt prior = receipt(actor, entityId, priorIds.getFirst());
            verifyReceiptRetry(prior, purchaseOrderId, ref, date, normalizedLines);
            return prior.id();
        }
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        if (!(order.status().equals("ACKNOWLEDGED") || order.status().equals("PARTIALLY_RECEIVED"))) {
            throw new IllegalArgumentException("Only an acknowledged open purchase order can be received.");
        }
        String functionalCurrency = entity(actor, entityId).currency();
        List<ReceiptInput> lines = receiptLines(actor, entityId, order, normalizedLines, functionalCurrency);
        BigDecimal tolerance = overReceiptPercent(entityId).movePointLeft(2);
        long receiptId = insertId("INSERT INTO procurement_receipt "
                        + "(entity_id, purchase_order_id, source_key, reference, received_on, status, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, 'RECORDED', ?)",
                entityId, purchaseOrderId, key, ref, date, actor.id());
        int lineNo = 1;
        for (ReceiptInput line : lines) {
            PurchaseOrderLine orderLine = line.orderLine();
            BigDecimal newTotal = orderLine.receivedQuantity().add(line.quantity());
            BigDecimal maxReceipt = orderLine.orderedQuantity().multiply(BigDecimal.ONE.add(tolerance))
                    .setScale(6, RoundingMode.HALF_UP);
            if (newTotal.compareTo(maxReceipt) > 0) {
                throw new IllegalArgumentException("Receipt exceeds the configured over-receipt tolerance for line "
                        + orderLine.lineNumber() + ".");
            }
            jdbc.update("INSERT INTO procurement_receipt_line "
                            + "(entity_id, receipt_id, purchase_order_id, line_number, order_line_number, sku_id, "
                            + "sku_code, quantity, unit_code, base_quantity, lot_code, supplier_serial, source_currency, "
                            + "source_unit_price, source_extension, valuation_status) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, receiptId, purchaseOrderId, lineNo++, orderLine.lineNumber(), orderLine.skuId(),
                    orderLine.skuCode(), line.quantity(), line.unitCode(), line.baseQuantity(),
                    line.lotCode(), line.serial(),
                    line.sourceCurrency(), line.sourceUnitPrice(), line.sourceExtension(), line.valuationStatus().name());
            jdbc.update("UPDATE procurement_purchase_order_line SET received_quantity = received_quantity + ? "
                            + "WHERE entity_id = ? AND purchase_order_id = ? AND line_number = ?",
                    line.quantity(), entityId, purchaseOrderId, orderLine.lineNumber());
        }
        PurchaseOrder after = purchaseOrder(actor, entityId, purchaseOrderId);
        String next = after.lines().stream().allMatch(line ->
                line.receivedQuantity().add(line.cancelledQuantity()).compareTo(line.orderedQuantity()) >= 0)
                ? "RECEIVED" : "PARTIALLY_RECEIVED";
        jdbc.update("UPDATE procurement_purchase_order SET status = ? WHERE entity_id = ? AND id = ?",
                next, entityId, purchaseOrderId);
        history(actor, entityId, "ORDER", purchaseOrderId, next, "Supplier receipt " + ref);
        history(actor, entityId, "RECEIPT", receiptId, "RECORDED", "Inventory posting deferred to Workflow");
        audit(actor, "Supplier receipt recorded: " + ref + " (inventory posting is pending Workflow integration)");
        return receiptId;
    }

    @Override
    public PurchaseReceipt receipt(Actor actor, long entityId, long receiptId) {
        authorizeRead(actor, entityId);
        ReceiptHeader header = jdbc.query("SELECT id, purchase_order_id, reference, source_key, received_on, status "
                        + "FROM procurement_receipt WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReceiptHeader(rs.getLong("id"), rs.getLong("purchase_order_id"),
                        rs.getString("reference"), rs.getString("source_key"),
                        rs.getDate("received_on").toLocalDate(), rs.getString("status")),
                entityId, receiptId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Purchase receipt not found."));
        List<PurchaseReceiptLine> lines = jdbc.query("SELECT line_number, order_line_number, sku_id, sku_code, "
                        + "quantity, unit_code, lot_code, supplier_serial FROM procurement_receipt_line "
                        + "WHERE entity_id = ? AND receipt_id = ? ORDER BY line_number",
                (rs, row) -> new PurchaseReceiptLine(rs.getInt("line_number"), rs.getInt("order_line_number"),
                        rs.getLong("sku_id"), rs.getString("sku_code"), rs.getBigDecimal("quantity"),
                        rs.getString("unit_code"), rs.getString("lot_code"), rs.getString("supplier_serial")),
                entityId, receiptId);
        return new PurchaseReceipt(header.id(), header.purchaseOrderId(), header.reference(), header.sourceKey(),
                header.receivedOn(), header.status(), lines);
    }

    @Override
    public PurchaseReceiptMatchingSnapshot receiptMatchingSnapshot(Actor actor, long entityId, long receiptId) {
        authorizeReceiptMatchingRead(actor, entityId);
        ReceiptMatchingHeader header = jdbc.query("SELECT r.id, r.purchase_order_id, r.source_key, r.reference, "
                        + "r.received_on, p.reference AS purchase_order_reference, p.supplier_id, p.supplier_name "
                        + "FROM procurement_receipt r JOIN procurement_purchase_order p "
                        + "ON p.entity_id = r.entity_id AND p.id = r.purchase_order_id "
                        + "WHERE r.entity_id = ? AND r.id = ?",
                (rs, row) -> new ReceiptMatchingHeader(rs.getLong("id"), rs.getLong("purchase_order_id"),
                        rs.getString("purchase_order_reference"), rs.getLong("supplier_id"),
                        rs.getString("supplier_name"), rs.getString("source_key"), rs.getString("reference"),
                        rs.getDate("received_on").toLocalDate()), entityId, receiptId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Purchase receipt not found."));
        List<PurchaseReceiptMatchingSnapshotLine> lines = jdbc.query("SELECT line_number, order_line_number, "
                        + "sku_id, sku_code, quantity, unit_code, base_quantity, source_unit_price, source_extension, "
                        + "source_currency, valuation_status, lot_code, supplier_serial "
                        + "FROM procurement_receipt_line WHERE entity_id = ? AND receipt_id = ? ORDER BY line_number",
                (rs, row) -> new PurchaseReceiptMatchingSnapshotLine(rs.getInt("line_number"),
                        rs.getInt("order_line_number"), rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                        rs.getBigDecimal("base_quantity"),
                        rs.getBigDecimal("source_unit_price"), rs.getBigDecimal("source_extension"),
                        rs.getString("source_currency"),
                        PurchaseReceiptValuationStatus.valueOf(rs.getString("valuation_status")),
                        rs.getString("lot_code"), rs.getString("supplier_serial")), entityId, receiptId);
        String sourceCurrency = lines.stream().map(PurchaseReceiptMatchingSnapshotLine::currency)
                .filter(value -> value != null).findFirst().orElse(null);
        return new PurchaseReceiptMatchingSnapshot(entityId, header.id(), header.purchaseOrderId(),
                header.purchaseOrderReference(), header.supplierId(), header.supplierName(), header.sourceKey(),
                header.reference(), header.receivedOn(), sourceCurrency, lines);
    }

    @Override
    public PurchaseReceiptSummary purchaseReceiptSummary(Actor actor, long entityId,
                                                          LocalDate fromDate, LocalDate toDate) {
        authorizeReceiptMatchingRead(actor, entityId);
        if (fromDate == null || toDate == null || fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("A valid inclusive receipt-date interval is required.");
        }
        String from = " FROM procurement_receipt r JOIN procurement_purchase_order p "
                + "ON p.entity_id = r.entity_id AND p.id = r.purchase_order_id "
                + "JOIN procurement_receipt_line l ON l.entity_id = r.entity_id AND l.receipt_id = r.id "
                + "WHERE r.entity_id = ? AND r.received_on BETWEEN ? AND ?";
        List<PurchaseReceiptSummaryGroup> groups = jdbc.query("SELECT p.supplier_id, p.supplier_name, p.id "
                        + "AS purchase_order_id, p.reference AS purchase_order_reference, l.source_currency, "
                        + "l.valuation_status, COUNT(DISTINCT r.id) AS receipt_count, COUNT(*) AS line_count, "
                        + "SUM(l.source_extension) AS source_extension" + from
                        + " GROUP BY p.supplier_id, p.supplier_name, p.id, p.reference, l.source_currency, "
                        + "l.valuation_status ORDER BY p.supplier_name, p.supplier_id, p.reference, "
                        + "l.source_currency NULLS FIRST, l.valuation_status",
                (rs, row) -> new PurchaseReceiptSummaryGroup(rs.getLong("supplier_id"),
                        rs.getString("supplier_name"), rs.getLong("purchase_order_id"),
                        rs.getString("purchase_order_reference"), rs.getString("source_currency"),
                        PurchaseReceiptValuationStatus.valueOf(rs.getString("valuation_status")),
                        rs.getLong("receipt_count"), rs.getLong("line_count"),
                        rs.getBigDecimal("source_extension"), List.of()), entityId, fromDate, toDate);
        Map<ReceiptSummaryGroupKey, List<PurchaseReceiptSummaryGroup.SupplierReturnEvidence>> returnsByGroup =
                new HashMap<>();
        Set<ReceiptSummaryGroupKey> groupKeys = groups.stream().map(ReceiptSummaryGroupKey::from)
                .collect(java.util.stream.Collectors.toSet());
        jdbc.query("SELECT p.supplier_id, p.id AS purchase_order_id, l.source_currency, l.valuation_status, "
                        + "sr.id AS supplier_return_id, sr.reference AS return_reference, r.id AS receipt_id, "
                        + "r.reference AS receipt_reference, sr.line_number, sr.quantity, sr.returned_on, "
                        + "CASE WHEN x.id IS NOT NULL THEN 'REVERSED' ELSE sr.status END AS status, "
                        + "sr.financially_posted, x.id AS reversal_id, x.reference AS reversal_reference, "
                        + "x.reversed_on FROM procurement_receipt r JOIN procurement_purchase_order p "
                        + "ON p.entity_id = r.entity_id AND p.id = r.purchase_order_id "
                        + "JOIN procurement_receipt_line l ON l.entity_id = r.entity_id AND l.receipt_id = r.id "
                        + "JOIN procurement_supplier_return sr ON sr.entity_id = l.entity_id "
                        + "AND sr.receipt_id = l.receipt_id AND sr.line_number = l.line_number "
                        + "LEFT JOIN procurement_supplier_return_reversal x ON x.entity_id = sr.entity_id "
                        + "AND x.supplier_return_id = sr.id WHERE r.entity_id = ? AND r.received_on BETWEEN ? AND ? "
                        + "ORDER BY r.received_on, r.id, sr.id",
                (rs, row) -> {
                    ReceiptSummaryGroupKey key = new ReceiptSummaryGroupKey(rs.getLong("supplier_id"),
                            rs.getLong("purchase_order_id"), rs.getString("source_currency"),
                            PurchaseReceiptValuationStatus.valueOf(rs.getString("valuation_status")));
                    java.sql.Date reversedOn = rs.getDate("reversed_on");
                    var evidence = new PurchaseReceiptSummaryGroup.SupplierReturnEvidence(
                            rs.getLong("supplier_return_id"), rs.getString("return_reference"),
                            rs.getLong("receipt_id"), rs.getString("receipt_reference"),
                            rs.getInt("line_number"), rs.getBigDecimal("quantity"),
                            rs.getDate("returned_on").toLocalDate(), rs.getString("status"),
                            rs.getBoolean("financially_posted"), rs.getObject("reversal_id", Long.class),
                            rs.getString("reversal_reference"), reversedOn == null ? null : reversedOn.toLocalDate());
                    if (!groupKeys.contains(key)) {
                        throw new IllegalStateException("Supplier return is not linked to a receipt summary group.");
                    }
                    returnsByGroup.computeIfAbsent(key, ignored -> new ArrayList<>()).add(evidence);
                    return key;
                }, entityId, fromDate, toDate);
        List<PurchaseReceiptSummaryGroup> groupsWithReturns = groups.stream().map(group -> {
            ReceiptSummaryGroupKey key = ReceiptSummaryGroupKey.from(group);
            return new PurchaseReceiptSummaryGroup(group.supplierId(), group.supplierName(), group.purchaseOrderId(),
                    group.purchaseOrderReference(), group.sourceCurrency(), group.valuationStatus(),
                    group.receiptCount(), group.lineCount(), group.sourceExtension(),
                    returnsByGroup.getOrDefault(key, List.of()));
        }).toList();
        long receiptCount = count("SELECT COUNT(DISTINCT r.id)" + from, entityId, fromDate, toDate);
        return new PurchaseReceiptSummary(entityId, fromDate, toDate, receiptCount, groupsWithReturns);
    }

    @Override
    public ProcurementPage<PurchaseReceipt> searchReceipts(Actor actor, long entityId, String text,
                                                            int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, null, Set.of(), page, size);
        String filter = text.toLowerCase(Locale.ROOT);
        String from = " FROM procurement_receipt r WHERE r.entity_id = ? AND (? = '' "
                + "OR LOCATE(?, LOWER(r.reference)) > 0 OR LOCATE(?, LOWER(r.source_key)) > 0 "
                + "OR EXISTS (SELECT 1 FROM procurement_purchase_order o WHERE o.entity_id = r.entity_id "
                + "AND o.id = r.purchase_order_id AND LOCATE(?, LOWER(o.supplier_name)) > 0) "
                + "OR EXISTS (SELECT 1 FROM procurement_receipt_line l WHERE l.entity_id = r.entity_id "
                + "AND l.receipt_id = r.id AND LOCATE(?, LOWER(l.sku_code)) > 0))";
        List<Long> ids = jdbc.query("SELECT r.id" + from + " ORDER BY r.received_on DESC, r.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, filter, filter, filter, filter, filter,
                size, (long) page * size);
        long total = count("SELECT COUNT(*)" + from, entityId, filter, filter, filter, filter, filter);
        return page(ids, total, page, size, id -> receipt(actor, entityId, id));
    }

    @Override
    @Transactional
    public long returnToSupplier(Actor actor, long entityId, long receiptId, int lineNumber,
                                 String reference, BigDecimal quantity, LocalDate returnedOn, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseReceipt receipt = receipt(actor, entityId, receiptId);
        PurchaseReceiptLine receivedLine = receipt.lines().stream().filter(line -> line.lineNumber() == lineNumber)
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Receipt line not found."));
        PurchaseOrder order = purchaseOrder(actor, entityId, receipt.purchaseOrderId());
        PurchaseOrderLine orderLine = orderLine(order, receivedLine.orderLineNumber());
        BigDecimal qty = positiveQuantity(quantity);
        String ref = code(reference, "Vendor return reference", 40);
        LocalDate date = date(returnedOn, "Return date");
        String note = required(reason, 240, "Return reason");
        List<SupplierReturn> previous = jdbc.query("SELECT id, reference, receipt_id, line_number, quantity, "
                        + "returned_on, reason, status, financially_posted FROM procurement_supplier_return "
                        + "WHERE entity_id = ? AND reference = ?", SUPPLIER_RETURN_ROW,
                entityId, ref);
        if (!previous.isEmpty()) {
            SupplierReturn prior = previous.getFirst();
            if (prior.receiptId() != receiptId || prior.lineNumber() != lineNumber
                    || prior.quantity().compareTo(qty) != 0 || !prior.returnedOn().equals(date)
                    || !prior.reason().equals(note)) {
                throw new IllegalArgumentException("Vendor return reference already belongs to a different request.");
            }
            return prior.id();
        }
        if (date.isBefore(receipt.receivedOn())) {
            throw new IllegalArgumentException("Vendor return date cannot precede receipt.");
        }
        BigDecimal returned = jdbc.queryForObject("SELECT COALESCE(SUM(r.quantity), 0) "
                        + "FROM procurement_supplier_return r WHERE r.entity_id = ? AND r.receipt_id = ? "
                        + "AND r.line_number = ? AND NOT EXISTS (SELECT 1 FROM procurement_supplier_return_reversal x "
                        + "WHERE x.entity_id = r.entity_id AND x.supplier_return_id = r.id)",
                BigDecimal.class, entityId, receiptId, lineNumber);
        if (returned.add(qty).compareTo(receivedLine.quantity()) > 0) {
            throw new IllegalArgumentException("Vendor return quantity exceeds received quantity for this receipt line.");
        }
        long id = insertId("INSERT INTO procurement_supplier_return "
                        + "(entity_id, reference, receipt_id, line_number, quantity, returned_on, reason, status, "
                        + "created_by) VALUES (?, ?, ?, ?, ?, ?, ?, 'RECORDED', ?)",
                entityId, ref, receiptId, lineNumber, qty, date, note, actor.id());
        BigDecimal cumulative = orderLine.returnedQuantity().add(qty);
        jdbc.update("UPDATE procurement_purchase_order_line SET returned_quantity = ? "
                + "WHERE entity_id = ? AND purchase_order_id = ? AND line_number = ?",
                cumulative, entityId, order.id(), orderLine.lineNumber());
        history(actor, entityId, "RETURN", id, "RECORDED", note);
        audit(actor, "Vendor return recorded: " + ref + " (inventory reversal is pending Workflow integration)");
        return id;
    }

    @Override
    public SupplierReturn supplierReturn(Actor actor, long entityId, long supplierReturnId) {
        authorizeRead(actor, entityId);
        return jdbc.query("SELECT r.id, r.reference, r.receipt_id, r.line_number, r.quantity, r.returned_on, "
                        + "r.reason, CASE WHEN EXISTS (SELECT 1 FROM procurement_supplier_return_reversal x "
                        + "WHERE x.entity_id = r.entity_id AND x.supplier_return_id = r.id) "
                        + "THEN 'REVERSED' ELSE r.status END AS status, r.financially_posted "
                        + "FROM procurement_supplier_return r WHERE r.entity_id = ? AND r.id = ?",
                SUPPLIER_RETURN_ROW, entityId, supplierReturnId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Vendor return not found."));
    }

    @Override
    @Transactional
    public void markSupplierReturnFinanciallyPosted(Actor actor, long entityId, long supplierReturnId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        SupplierReturn supplierReturn = supplierReturn(actor, entityId, supplierReturnId);
        if (supplierReturn.status().equals("REVERSED")) {
            throw new IllegalArgumentException("A reversed vendor return cannot be financially posted.");
        }
        if (supplierReturn.financiallyPosted()) {
            return;
        }
        int updated = jdbc.update("UPDATE procurement_supplier_return SET financially_posted = TRUE "
                        + "WHERE entity_id = ? AND id = ? AND financially_posted = FALSE",
                entityId, supplierReturnId);
        if (updated != 1) {
            throw new IllegalStateException("Vendor return changed while marking it financially posted.");
        }
        history(actor, entityId, "RETURN", supplierReturnId, "FINANCIALLY_POSTED",
                "Workflow financial posting recorded");
        audit(actor, "Vendor return financially posted by Workflow: " + supplierReturn.reference());
    }

    @Override
    @Transactional
    public long reverseSupplierReturn(Actor actor, long entityId, long supplierReturnId, String reference,
                                      LocalDate reversedOn, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, "Vendor return reversal reference", 40);
        LocalDate date = date(reversedOn, "Return reversal date");
        String note = required(reason, 240, "Return reversal reason");
        List<ReturnReversalSnapshot> previous = jdbc.query("SELECT id, supplier_return_id, reversed_on, reason "
                        + "FROM procurement_supplier_return_reversal WHERE entity_id = ? AND reference = ?",
                (rs, row) -> new ReturnReversalSnapshot(rs.getLong("id"), rs.getLong("supplier_return_id"),
                        rs.getDate("reversed_on").toLocalDate(), rs.getString("reason")),
                entityId, ref);
        if (!previous.isEmpty()) {
            ReturnReversalSnapshot prior = previous.getFirst();
            if (prior.supplierReturnId() != supplierReturnId || !prior.reversedOn().equals(date)
                    || !prior.reason().equals(note)) {
                throw new IllegalArgumentException("Vendor return reversal reference already belongs to a different request.");
            }
            return prior.id();
        }
        ReturnForReversal original = jdbc.query("SELECT receipt_id, line_number, quantity, returned_on, "
                        + "financially_posted "
                        + "FROM procurement_supplier_return WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReturnForReversal(rs.getLong("receipt_id"), rs.getInt("line_number"),
                        rs.getBigDecimal("quantity"), rs.getDate("returned_on").toLocalDate(),
                        rs.getBoolean("financially_posted")),
                entityId, supplierReturnId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Vendor return not found."));
        if (original.financiallyPosted()) {
            throw new IllegalArgumentException("A financially posted vendor return cannot be reversed.");
        }
        if (date.isBefore(original.returnedOn())) {
            throw new IllegalArgumentException("Return reversal date cannot precede the vendor return.");
        }
        if (count("SELECT COUNT(*) FROM procurement_supplier_return_reversal "
                + "WHERE entity_id = ? AND supplier_return_id = ?", entityId, supplierReturnId) > 0) {
            throw new IllegalArgumentException("Vendor return has already been reversed.");
        }
        PurchaseReceipt receipt = receipt(actor, entityId, original.receiptId());
        PurchaseReceiptLine receivedLine = receipt.lines().stream()
                .filter(line -> line.lineNumber() == original.lineNumber()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Receipt line not found."));
        PurchaseOrder order = purchaseOrder(actor, entityId, receipt.purchaseOrderId());
        PurchaseOrderLine orderLine = orderLine(order, receivedLine.orderLineNumber());
        if (orderLine.returnedQuantity().compareTo(original.quantity()) < 0) {
            throw new IllegalArgumentException("Purchase-order returned quantity is inconsistent with vendor return.");
        }
        long id = insertId("INSERT INTO procurement_supplier_return_reversal "
                        + "(entity_id, supplier_return_id, reference, reversed_on, reason, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                entityId, supplierReturnId, ref, date, note, actor.id());
        int updated = jdbc.update("UPDATE procurement_purchase_order_line "
                        + "SET returned_quantity = returned_quantity - ? "
                        + "WHERE entity_id = ? AND purchase_order_id = ? AND line_number = ? "
                        + "AND returned_quantity >= ?",
                original.quantity(), entityId, order.id(), orderLine.lineNumber(), original.quantity());
        if (updated != 1) {
            throw new IllegalArgumentException("Purchase-order returned quantity is inconsistent with vendor return.");
        }
        history(actor, entityId, "RETURN", supplierReturnId, "REVERSED", note);
        audit(actor, "Vendor return reversal recorded: " + ref + " (physical and journal effects remain with Workflow)");
        return id;
    }

    @Override
    public ProcurementPage<SupplierReturn> searchSupplierReturns(Actor actor, long entityId, String text,
                                                                  int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, null, Set.of(), page, size);
        String filter = text.toLowerCase(Locale.ROOT);
        String from = " FROM procurement_supplier_return r WHERE r.entity_id = ? AND (? = '' "
                        + "OR LOCATE(?, LOWER(r.reference)) > 0 OR LOCATE(?, LOWER(r.reason)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM procurement_receipt p WHERE p.entity_id = r.entity_id "
                        + "AND p.id = r.receipt_id AND LOCATE(?, LOWER(p.reference)) > 0) "
                        + "OR EXISTS (SELECT 1 FROM procurement_supplier_return_reversal x "
                        + "WHERE x.entity_id = r.entity_id AND x.supplier_return_id = r.id "
                        + "AND (LOCATE(?, LOWER(x.reference)) > 0 OR LOCATE(?, LOWER(x.reason)) > 0)))";
        List<SupplierReturn> records = jdbc.query("SELECT r.id, r.reference, r.receipt_id, r.line_number, "
                        + "r.quantity, r.returned_on, r.reason, CASE WHEN EXISTS (SELECT 1 "
                        + "FROM procurement_supplier_return_reversal x WHERE x.entity_id = r.entity_id "
                        + "AND x.supplier_return_id = r.id) THEN 'REVERSED' ELSE r.status END AS status, "
                        + "r.financially_posted" + from
                        + " ORDER BY r.returned_on DESC, r.id DESC LIMIT ? OFFSET ?",
                SUPPLIER_RETURN_ROW,
                entityId, filter, filter, filter, filter, filter, filter, size, (long) page * size);
        long total = count("SELECT COUNT(*)" + from, entityId, filter, filter, filter, filter, filter, filter);
        return new ProcurementPage<>(records, total, page, size, (long) (page + 1) * size < total);
    }

    private List<ReceiptRequestLine> normalizeReceiptLines(List<PurchaseReceiptLineRequest> requested) {
        if (requested == null || requested.isEmpty() || requested.size() > 100) {
            throw new IllegalArgumentException("A receipt must contain between 1 and 100 lines.");
        }
        List<ReceiptRequestLine> lines = new ArrayList<>();
        Set<Integer> seen = new java.util.HashSet<>();
        for (PurchaseReceiptLineRequest request : requested) {
            if (request == null || request.orderLineNumber() < 1 || !seen.add(request.orderLineNumber())) {
                throw new IllegalArgumentException("Receipt lines must reference distinct purchase-order lines.");
            }
            BigDecimal qty = positiveQuantity(request.quantity());
            String unitCode = unit(request.unitCode());
            String lot = optionalIdentifier(request.lotCode(), "Lot code");
            String serial = optionalIdentifier(request.supplierSerial(), "Supplier serial");
            lines.add(new ReceiptRequestLine(request.orderLineNumber(), qty, unitCode, lot, serial));
        }
        return List.copyOf(lines);
    }

    private List<ReceiptInput> receiptLines(Actor actor, long entityId, PurchaseOrder order,
                                            List<ReceiptRequestLine> requested, String functionalCurrency) {
        List<ReceiptInput> lines = new ArrayList<>();
        for (ReceiptRequestLine request : requested) {
            PurchaseOrderLine line = orderLine(order, request.orderLineNumber());
            CatalogSku sku = activeSku(actor, entityId, line.skuId());
            requireSkuUnit(actor, entityId, sku, request.unitCode());
            if (!request.unitCode().equals(line.unitCode())) {
                throw new IllegalArgumentException("Receipt unit must match the purchase-order line unit.");
            }
            BigDecimal baseQuantity = positiveBaseQuantity(catalog.convertQuantity(actor, entityId,
                    request.quantity(), request.unitCode(), sku.unitCode()));
            BigDecimal sourceUnitPrice = line.unitPrice();
            BigDecimal sourceExtension = money(request.quantity().multiply(sourceUnitPrice));
            String sourceCurrency = currency(order.currency());
            PurchaseReceiptValuationStatus valuationStatus = sourceCurrency.equals(functionalCurrency)
                    ? PurchaseReceiptValuationStatus.AVAILABLE : PurchaseReceiptValuationStatus.HELD;
            lines.add(new ReceiptInput(line, request.quantity(), request.unitCode(), baseQuantity,
                    request.lotCode(), request.serial(), sourceCurrency, sourceUnitPrice, sourceExtension,
                    valuationStatus));
        }
        return List.copyOf(lines);
    }

    private void verifyReceiptRetry(PurchaseReceipt prior, long orderId, String reference, LocalDate receivedOn,
                                    List<ReceiptRequestLine> requested) {
        if (prior.purchaseOrderId() != orderId || !prior.reference().equals(reference)
                || !prior.receivedOn().equals(receivedOn) || prior.lines().size() != requested.size()) {
            throw new IllegalArgumentException("Receipt source key was already used for a different request.");
        }
        for (int i = 0; i < requested.size(); i++) {
            ReceiptRequestLine input = requested.get(i);
            PurchaseReceiptLine priorLine = prior.lines().get(i);
            if (input.orderLineNumber() != priorLine.orderLineNumber()
                    || input.quantity().compareTo(priorLine.quantity()) != 0
                    || !input.unitCode().equals(priorLine.unitCode())
                    || !input.lotCode().equals(priorLine.lotCode())
                    || !input.serial().equals(priorLine.supplierSerial())) {
                throw new IllegalArgumentException("Receipt source key was already used for a different request.");
            }
        }
    }

    @Override
    @Transactional
    public void setLandedCostEstimate(Actor actor, long entityId, long purchaseOrderId, int lineNumber,
                                      BigDecimal amount, String basis) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        PurchaseOrder order = purchaseOrder(actor, entityId, purchaseOrderId);
        if (order.status().equals("RECEIVED") || order.status().equals("CANCELLED")) {
            throw new IllegalArgumentException("Landed-cost estimates cannot be changed on a closed order.");
        }
        orderLine(order, lineNumber);
        BigDecimal estimate = nonnegativeMoney(amount, "Landed-cost estimate");
        String note = required(basis, 120, "Landed-cost basis");
        jdbc.update("UPDATE procurement_purchase_order_line SET landed_cost_estimate = ?, landed_cost_basis = ? "
                        + "WHERE entity_id = ? AND purchase_order_id = ? AND line_number = ?",
                estimate, note, entityId, purchaseOrderId, lineNumber);
        history(actor, entityId, "ORDER", purchaseOrderId, order.status(),
                "Landed-cost estimate for line " + lineNumber + ": " + note);
        audit(actor, "Landed-cost estimate updated for order " + order.reference());
    }

    @Override
    @Transactional
    public long rateSupplier(Actor actor, long entityId, long supplierId, LocalDate ratedOn,
                             int deliveryScore, int qualityScore, int serviceScore, String note) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        CrmAccount account = supplier(actor, entityId, supplierId);
        LocalDate date = date(ratedOn, "Supplier rating date");
        validateScore(deliveryScore);
        validateScore(qualityScore);
        validateScore(serviceScore);
        String explanation = text(note, 240, "Supplier rating note", true);
        BigDecimal weighted = BigDecimal.valueOf(deliveryScore).multiply(new BigDecimal("0.40"))
                .add(BigDecimal.valueOf(qualityScore).multiply(new BigDecimal("0.40")))
                .add(BigDecimal.valueOf(serviceScore).multiply(new BigDecimal("0.20")))
                .setScale(2, RoundingMode.HALF_UP);
        long id = insertId("INSERT INTO procurement_supplier_rating "
                        + "(entity_id, supplier_id, rated_on, delivery_score, quality_score, service_score, "
                        + "weighted_score, note, rated_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, supplierId, date, deliveryScore, qualityScore, serviceScore, weighted,
                explanation, actor.id());
        audit(actor, "Supplier rating recorded: " + account.reference() + " scored " + weighted);
        return id;
    }

    @Override
    public SupplierRating supplierRating(Actor actor, long entityId, long supplierId) {
        authorizeRead(actor, entityId);
        CrmAccount account = supplier(actor, entityId, supplierId);
        long observations = count("SELECT COUNT(*) FROM procurement_supplier_rating "
                + "WHERE entity_id = ? AND supplier_id = ?", entityId, supplierId);
        if (observations == 0) {
            throw new IllegalArgumentException("No supplier ratings have been recorded.");
        }
        List<SupplierRating> ratings = jdbc.query("SELECT MAX(id) AS id, MAX(rated_on) AS rated_on, "
                        + "AVG(delivery_score) AS delivery_score, AVG(quality_score) AS quality_score, "
                        + "AVG(service_score) AS service_score, AVG(weighted_score) AS weighted_score, "
                        + "COUNT(*) AS observation_count FROM procurement_supplier_rating "
                        + "WHERE entity_id = ? AND supplier_id = ?",
                (rs, row) -> new SupplierRating(rs.getLong("id"), supplierId, account.name(),
                        rs.getDate("rated_on") == null ? null : rs.getDate("rated_on").toLocalDate(),
                        rs.getBigDecimal("delivery_score").setScale(0, RoundingMode.HALF_UP).intValue(),
                        rs.getBigDecimal("quality_score").setScale(0, RoundingMode.HALF_UP).intValue(),
                        rs.getBigDecimal("service_score").setScale(0, RoundingMode.HALF_UP).intValue(),
                        rs.getBigDecimal("weighted_score").setScale(2, RoundingMode.HALF_UP),
                        "Average supplier score", rs.getLong("observation_count")),
                entityId, supplierId);
        return ratings.getFirst();
    }

    private SupplierContract contract(Actor actor, long entityId, long id) {
        SupplierContract contract = jdbc.query("SELECT c.id, c.supplier_id, c.reference, c.currency, c.starts_on, "
                        + "c.supplier_name, c.ends_on, c.status FROM procurement_supplier_contract c "
                        + "WHERE c.entity_id = ? AND c.id = ?",
                (rs, row) -> new SupplierContract(rs.getLong("id"), rs.getLong("supplier_id"),
                        rs.getString("supplier_name"),
                        rs.getString("reference"), rs.getString("currency"),
                        rs.getDate("starts_on").toLocalDate(), rs.getDate("ends_on").toLocalDate(),
                        rs.getString("status")), entityId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Supplier contract not found."));
        return contract;
    }

    private SupplierCatalogItem catalogItem(CatalogEntry entry) {
        return new SupplierCatalogItem(entry.id(), entry.supplierId(), entry.supplierName(),
                entry.skuId(), entry.skuCode(), entry.description(), entry.supplierItemCode(),
                entry.unitCode(), entry.unitPrice(),
                entry.currency(), entry.leadDays());
    }

    private SupplierBid bid(Actor actor, long entityId, long bidId) {
        BidHeader header = jdbc.query("SELECT b.id, b.rfq_id, b.supplier_id, b.supplier_name, b.currency, "
                        + "b.valid_through, b.status, b.total FROM procurement_bid b "
                        + "WHERE b.entity_id = ? AND b.id = ?",
                (rs, row) -> new BidHeader(rs.getLong("id"), rs.getLong("rfq_id"), rs.getLong("supplier_id"),
                        rs.getString("supplier_name"), rs.getString("currency"),
                        rs.getDate("valid_through").toLocalDate(), rs.getString("status"),
                        rs.getBigDecimal("total")), entityId, bidId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Supplier bid not found."));
        List<SupplierBidLine> lines = jdbc.query("SELECT * FROM procurement_bid_line "
                        + "WHERE entity_id = ? AND bid_id = ? ORDER BY line_number",
                (rs, row) -> new SupplierBidLine(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("sku_code"), rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                        rs.getBigDecimal("unit_price"), rs.getBigDecimal("line_total")),
                entityId, bidId);
        return new SupplierBid(header.id(), header.rfqId(), header.supplierId(), header.supplierName(),
                header.currency(), header.validThrough(), header.status(), header.total(), lines);
    }

    private SourcingDecision sourcingDecision(Actor actor, long entityId, long decisionId) {
        SourcingDecision decision = jdbc.query("SELECT d.id, d.rfq_id, d.bid_id, d.supplier_id, d.supplier_name, "
                        + "d.quoted_total, d.rationale, d.decided_at FROM procurement_sourcing_decision d "
                        + "WHERE d.entity_id = ? AND d.id = ?",
                (rs, row) -> new SourcingDecision(rs.getLong("id"), rs.getLong("rfq_id"), rs.getLong("bid_id"),
                        rs.getLong("supplier_id"), rs.getString("supplier_name"),
                        rs.getBigDecimal("quoted_total"), rs.getString("rationale"),
                        rs.getTimestamp("decided_at").toInstant()),
                entityId, decisionId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Sourcing decision not found."));
        return decision;
    }

    private SourcingDecision sourcingDecisionForRfq(Actor actor, long entityId, long rfqId) {
        List<Long> ids = jdbc.query("SELECT id FROM procurement_sourcing_decision "
                + "WHERE entity_id = ? AND rfq_id = ?", (rs, row) -> rs.getLong(1), entityId, rfqId);
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("RFQ has no sourcing decision.");
        }
        return sourcingDecision(actor, entityId, ids.getFirst());
    }

    private long requisitionIdForRfq(long entityId, long rfqId) {
        return jdbc.queryForObject("SELECT requisition_id FROM procurement_rfq WHERE entity_id = ? AND id = ?",
                Long.class, entityId, rfqId);
    }

    private PurchaseOrderLine orderLine(PurchaseOrder order, int lineNumber) {
        return order.lines().stream().filter(line -> line.lineNumber() == lineNumber).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Purchase-order line not found."));
    }

    private CrmAccount supplier(Actor actor, long entityId, long supplierId) {
        CrmAccount account = crm.account(actor, entityId, supplierId);
        if (account.supplierIdentifier() == null || account.mergedIntoAccountId() != null) {
            throw new IllegalArgumentException("An active, unmerged CRM supplier account is required.");
        }
        return account;
    }

    private void requireUnblockedSupplier(Actor actor, long entityId, long supplierId) {
        if (supplierBlocked(actor, entityId, supplierId)) {
            throw new IllegalArgumentException("The selected CRM supplier is blocked from new procurement commitments.");
        }
    }

    private CatalogSku activeSku(Actor actor, long entityId, long skuId) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Only an active Catalog SKU can be procured.");
        }
        return sku;
    }

    private LegalEntity entity(Actor actor, long entityId) {
        return platform.legalEntity(actor, entityId);
    }

    private void requireSkuUnit(Actor actor, long entityId, CatalogSku sku, String unitCode) {
        catalog.convertQuantity(actor, entityId, BigDecimal.ONE, unitCode, sku.unitCode());
    }

    /** Selects dated approval FX across Pricing's supported public result pages. */
    private BigDecimal fxRate(Actor actor, long entityId, String source, String target, LocalDate asOf) {
        if (source.equals(target)) {
            return BigDecimal.ONE.setScale(8);
        }
        PricingFxRate selected = null;
        for (int page = 0; ; page++) {
            var observations = pricing.searchFxRates(actor, entityId, source, target, page, 100);
            for (PricingFxRate rate : observations.entries()) {
                if (!rate.asOf().isAfter(asOf) && (selected == null || rate.asOf().isAfter(selected.asOf()))) {
                    selected = rate;
                }
            }
            if (!observations.hasNext()) {
                break;
            }
        }
        if (selected == null) {
            throw new IllegalArgumentException(
                    "No explicit " + source + " to " + target + " FX observation exists on or before " + asOf + ".");
        }
        return selected.rate();
    }

    private BigDecimal approvalLimit(long entityId) {
        return jdbc.query("SELECT approval_limit FROM procurement_settings WHERE entity_id = ?",
                (rs, row) -> rs.getBigDecimal(1), entityId).stream().findFirst()
                .orElse(new BigDecimal("1000.00"));
    }

    private BigDecimal overReceiptPercent(long entityId) {
        return jdbc.query("SELECT over_receipt_percent FROM procurement_settings WHERE entity_id = ?",
                (rs, row) -> rs.getBigDecimal(1), entityId).stream().findFirst()
                .orElse(new BigDecimal("5.00"));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private void authorizeRead(Actor actor, long entityId) {
        platform.legalEntity(actor, entityId);
    }

    private void authorizeReceiptMatchingRead(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may read receipt matching evidence.");
        }
        authorizeRead(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may change procurement records.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private long insertId(String sql, Object... args) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, key);
        Object value = key.getKeyList().stream().findFirst().map(values -> values.get("ID")).orElse(null);
        if (!(value instanceof Number id)) {
            throw new IllegalStateException("Database did not return a procurement identifier.");
        }
        return id.longValue();
    }

    private void history(Actor actor, long entityId, String type, long id, String state, String note) {
        jdbc.update("INSERT INTO procurement_history "
                        + "(entity_id, document_type, document_id, status, note, changed_by) VALUES (?, ?, ?, ?, ?, ?)",
                entityId, type, id, state, text(note, 240, "History note", true), actor.id());
    }

    private String submittedBy(long entityId, String documentType, long documentId) {
        return jdbc.query("SELECT changed_by FROM procurement_history WHERE entity_id = ? AND document_type = ? "
                        + "AND document_id = ? AND status = 'SUBMITTED' ORDER BY id DESC LIMIT 1",
                (rs, row) -> rs.getString("changed_by"), entityId, documentType, documentId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Submitted procurement document has no submission history."));
    }

    private void requireDistinctApprover(Actor actor, String creatorId, String submitterId) {
        if (actor.id().equals(creatorId) || actor.id().equals(submitterId)) {
            throw new IllegalArgumentException("The document creator or submitter cannot approve it.");
        }
    }

    private void audit(Actor actor, String message) {
        platform.recordAuditEvent(actor, message);
    }

    private long count(String sql, Object... args) {
        Long result = jdbc.queryForObject(sql, Long.class, args);
        return result == null ? 0 : result;
    }

    private <T> ProcurementPage<T> page(List<Long> ids, long total, int page, int size, Function<Long, T> lookup) {
        List<T> entries = ids.stream().map(lookup).toList();
        return new ProcurementPage<>(entries, total, page, size, (long) (page + 1) * size < total);
    }

    private <T> T requiredRow(String sql, Class<T> type, String missing, Object... args) {
        return jdbc.query(sql, (rs, row) -> rs.getObject(1, type), args).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException(missing));
    }

    private static BigDecimal positiveQuantity(BigDecimal value) {
        if (value == null || value.signum() <= 0 || value.scale() > 6) {
            throw new IllegalArgumentException("Quantity must be positive with at most six decimal places.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    /** Validates that a captured Catalog conversion fits the persisted base-quantity column. */
    private static BigDecimal positiveBaseQuantity(BigDecimal value) {
        BigDecimal quantity = positiveQuantity(value);
        if (quantity.precision() > 19) {
            throw new IllegalArgumentException("Catalog base quantity exceeds supported precision.");
        }
        return quantity;
    }

    private static BigDecimal nonnegativePrice(BigDecimal value, String field) {
        if (value == null || value.signum() < 0 || value.scale() > 4) {
            throw new IllegalArgumentException(field + " must be nonnegative with at most four decimal places.");
        }
        return value.setScale(4, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal nonnegativeMoney(BigDecimal value, String field) {
        if (value == null || value.signum() < 0 || value.scale() > 2) {
            throw new IllegalArgumentException(field + " must be nonnegative with at most two decimal places.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal nonnegativePercent(BigDecimal value, String field) {
        if (value == null || value.signum() < 0 || value.scale() > 2) {
            throw new IllegalArgumentException(field + " must be nonnegative with at most two decimal places.");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    private static String code(String value, String field, int maximum) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (normalized.length() > maximum || !normalized.matches("[A-Z0-9][A-Z0-9_-]*")) {
            throw new IllegalArgumentException(field + " must use 1–" + maximum
                    + " uppercase letters, digits, '_' or '-'.");
        }
        return normalized;
    }

    private static String unit(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9][A-Z0-9_-]{0,19}")) {
            throw new IllegalArgumentException("A valid Catalog unit code is required.");
        }
        return normalized;
    }

    private static String currency(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CURRENCIES.contains(normalized)) {
            throw new IllegalArgumentException("Currency must be EUR, USD or GBP.");
        }
        return normalized;
    }

    private static String required(String value, int maximum, String field) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException(field + " is required and must be at most " + maximum + " characters.");
        }
        return normalized;
    }

    private static String text(String value, int maximum, String field, boolean allowEmpty) {
        String normalized = value == null ? "" : value.strip();
        if ((!allowEmpty && normalized.isEmpty()) || normalized.length() > maximum) {
            throw new IllegalArgumentException(field + (allowEmpty ? " must be at most " : " is required and must be at most ")
                    + maximum + " characters.");
        }
        return normalized;
    }

    private static String optionalIdentifier(String value, String field) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > 60 || (!normalized.isEmpty()
                && !normalized.matches("[A-Za-z0-9][A-Za-z0-9._-]*"))) {
            throw new IllegalArgumentException(field + " must be at most 60 letters, digits, '.', '_' or '-'.");
        }
        return normalized;
    }

    private static LocalDate date(LocalDate value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required.");
        }
        return value;
    }

    private static String state(String value, Set<String> allowed, String label) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new IllegalArgumentException("Invalid " + label + " status.");
        }
        return normalized;
    }

    private static String normalizedFilter(String value) {
        return value == null || value.isBlank() ? null : value.strip().toUpperCase(Locale.ROOT);
    }

    private static void validateSearch(String text, String status, Set<String> statuses, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid procurement search filters.");
        }
        if (status != null && !status.isBlank()) {
            state(status, statuses, "procurement");
        }
    }

    private static void transition(String current, String expected, String target, String label) {
        if (!current.equals(expected)) {
            throw new IllegalArgumentException(label + " must be " + expected + " before it can become " + target + ".");
        }
    }

    private static void validateScore(int score) {
        if (score < 1 || score > 5) {
            throw new IllegalArgumentException("Supplier performance scores must be between 1 and 5.");
        }
    }

    private static boolean contains(String candidate, String text) {
        return candidate.toLowerCase(Locale.ROOT).contains(text.toLowerCase(Locale.ROOT));
    }

    private record RequisitionInput(CatalogSku sku, BigDecimal quantity, String unitCode, BigDecimal unitPrice) {}
    private record OrderInput(CatalogSku sku, String description, BigDecimal quantity, String unitCode,
                              BigDecimal unitPrice) {}
    private record CatalogEntry(long id, long supplierId, long skuId, String supplierItemCode, String unitCode,
                                BigDecimal unitPrice, String currency, int leadDays, String supplierName,
                                String skuCode, String description) {}
    private record RequisitionHeader(long id, String reference, LocalDate requiredBy, String currency,
                                     String status, String decisionNote) {}
    private record RfqHeader(long id, String reference, long requisitionId, LocalDate closesOn, String status) {}
    private record BidHeader(long id, long rfqId, long supplierId, String supplierName, String currency,
                             LocalDate validThrough, String status, BigDecimal total) {}
    private record OrderHeader(long id, String reference, long supplierId, String supplierName, String currency,
                               LocalDate orderDate, String status) {}
    private record ReceiptHeader(long id, long purchaseOrderId, String reference, String sourceKey,
                                  LocalDate receivedOn, String status) {}
    /** Normalized caller-controlled line values used before any mutable PO lookup. */
    private record ReceiptRequestLine(int orderLineNumber, BigDecimal quantity, String unitCode,
                                      String lotCode, String serial) {}
    /** Immutable PO and supplier identity for one receipt-matching snapshot read. */
    private record ReceiptMatchingHeader(long id, long purchaseOrderId, String purchaseOrderReference,
                                         long supplierId, String supplierName, String sourceKey,
                                         String reference, LocalDate receivedOn) {}
    /** Identifies one source-currency and valuation-status group for a supplier and purchase order. */
    private record ReceiptSummaryGroupKey(long supplierId, long purchaseOrderId, String sourceCurrency,
                                          PurchaseReceiptValuationStatus valuationStatus) {
        private static ReceiptSummaryGroupKey from(PurchaseReceiptSummaryGroup group) {
            return new ReceiptSummaryGroupKey(group.supplierId(), group.purchaseOrderId(),
                    group.sourceCurrency(), group.valuationStatus());
        }
    }
    private record ReturnReversalSnapshot(long id, long supplierReturnId, LocalDate reversedOn, String reason) {}
    private record ReturnForReversal(long receiptId, int lineNumber, BigDecimal quantity, LocalDate returnedOn,
                                    boolean financiallyPosted) {}
    private record ReceiptInput(PurchaseOrderLine orderLine, BigDecimal quantity, String unitCode,
                                BigDecimal baseQuantity,
                                String lotCode, String serial, String sourceCurrency,
                                BigDecimal sourceUnitPrice, BigDecimal sourceExtension,
                                PurchaseReceiptValuationStatus valuationStatus) {}
}
