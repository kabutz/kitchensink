// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.kitchensink.erp.catalog.api.CatalogCategory;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryBalance;
import org.kitchensink.erp.inventory.api.InventoryBin;
import org.kitchensink.erp.inventory.api.InventoryCategoryValue;
import org.kitchensink.erp.inventory.api.InventoryCount;
import org.kitchensink.erp.inventory.api.InventoryCountLine;
import org.kitchensink.erp.inventory.api.InventoryDocumentHistory;
import org.kitchensink.erp.inventory.api.InventoryDocumentType;
import org.kitchensink.erp.inventory.api.InventoryLot;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryPage;
import org.kitchensink.erp.inventory.api.InventoryQualityHold;
import org.kitchensink.erp.inventory.api.InventoryQualityHoldEvent;
import org.kitchensink.erp.inventory.api.InventoryReceipt;
import org.kitchensink.erp.inventory.api.InventoryReceiptLine;
import org.kitchensink.erp.inventory.api.InventoryReservation;
import org.kitchensink.erp.inventory.api.InventoryReservationAllocation;
import org.kitchensink.erp.inventory.api.InventorySerial;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnAllocation;
import org.kitchensink.erp.inventory.api.InventorySupplierReturnResult;
import org.kitchensink.erp.inventory.api.InventoryTraceCompleteness;
import org.kitchensink.erp.inventory.api.InventoryTraceEntry;
import org.kitchensink.erp.inventory.api.InventoryTracePage;
import org.kitchensink.erp.inventory.api.InventoryTraceSnapshot;
import org.kitchensink.erp.inventory.api.InventoryTransfer;
import org.kitchensink.erp.inventory.api.InventoryTransferLine;
import org.kitchensink.erp.inventory.api.InventoryValuation;
import org.kitchensink.erp.inventory.api.InventoryValuationCompleteness;
import org.kitchensink.erp.inventory.api.InventoryValuationDay;
import org.kitchensink.erp.inventory.api.InventoryValuationRow;
import org.kitchensink.erp.inventory.api.InventoryValuationSeries;
import org.kitchensink.erp.inventory.api.InventoryWarehouse;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionAuthorization;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionEvent;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionKind;
import org.kitchensink.erp.inventory.api.InventoryWipDispositionOutcome;
import org.kitchensink.erp.inventory.api.InventoryWipSourceClassification;
import org.kitchensink.erp.inventory.api.InventoryWipSourceResolution;
import org.kitchensink.erp.inventory.api.InventoryWipSourceVerifier;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.Location;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entity-serialized SQL inventory service. Posted movements and their FIFO
 * layer changes commit together; the entity row is the coarse-grained lock.
 */
public class JdbcInventoryService implements InventoryService {
    /** Largest stored quantity under the existing DECIMAL(19,6) columns. */
    private static final BigDecimal MAX_QUANTITY = new BigDecimal("9999999999999.999999");
    /** Largest stored base-unit cost under DECIMAL(19,6). */
    private static final BigDecimal MAX_UNIT_COST = new BigDecimal("9999999999999.999999");
    /** Largest stored layer or movement-line value under DECIMAL(19,2). */
    private static final BigDecimal MAX_LINE_VALUE = new BigDecimal("99999999999999999.99");
    private static final Pattern CODE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,19}");
    /** Derived event references include prefixes/suffixes and use the existing movement column bound. */
    private static final Pattern MOVEMENT_REFERENCE = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,39}");
    private static final Pattern LOT = Pattern.compile("[A-Z0-9][A-Z0-9._-]{0,59}");
    private static final Pattern SERIAL = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,59}");
    private static final String BULK_BATCH = "@BULK";
    private static final int MAX_TRACE_PAGE = 1000;
    /** Maximum supported inclusive daily valuation interval. */
    private static final int MAX_VALUATION_DAYS = 366;
    /** Signed on-hand effect of movement lines; bin-to-bin transfers net to zero entity-wide. */
    private static final String MOVEMENT_DIRECTION = "CASE "
            + "WHEN l.from_bin_id IS NULL AND l.to_bin_id IS NOT NULL THEN 1 "
            + "WHEN l.from_bin_id IS NOT NULL AND l.to_bin_id IS NULL THEN -1 ELSE 0 END";
    private static final RowMapper<InventoryWarehouse> WAREHOUSE_ROW = (rs, row) ->
            new InventoryWarehouse(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("code"),
                    rs.getString("name"), rs.getObject("platform_location_id", Long.class),
                    rs.getBoolean("active"));
    private static final RowMapper<InventoryBin> BIN_ROW = (rs, row) ->
            new InventoryBin(rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("warehouse_id"),
                    rs.getString("warehouse_code"), rs.getString("code"), rs.getString("name"),
                    rs.getBoolean("active"));
    private static final RowMapper<InventoryWipDispositionEvent> WIP_DISPOSITION_EVENT_ROW = (rs, row) ->
            new InventoryWipDispositionEvent(rs.getLong("entity_id"), rs.getLong("issue_movement_id"),
                    rs.getInt("issue_line_number"), rs.getLong("workflow_event_id"),
                    rs.getInt("sequence_number"), InventoryWipDispositionKind.valueOf(rs.getString("kind")),
                    rs.getBigDecimal("quantity"), rs.getBigDecimal("allocated_source_cost"),
                    rs.getBigDecimal("cumulative_quantity"), rs.getBigDecimal("cumulative_source_cost"),
                    InventoryWipDispositionOutcome.valueOf(rs.getString("outcome")),
                    rs.getObject("movement_id", Long.class), rs.getString("request_hash"),
                    rs.getString("actor_id"), rs.getTimestamp("recorded_at").toInstant());

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final InventoryWipSourceVerifier wipSourceVerifier;

    /** Creates the inventory service without an optional Workflow verifier.
     *
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit contract
     * @param catalog public product identity and unit-conversion contract
     */
    public JdbcInventoryService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog) {
        this(jdbc, platform, catalog, null);
    }

    /**
     * Creates the inventory service with its public Platform, Catalog and optional Workflow collaborators.
     *
     * @param jdbc transaction-aware database access
     * @param platform entity access and shared audit contract
     * @param catalog public product identity and unit-conversion contract
     * @param wipSourceVerifier optional trusted Workflow verifier; absent configuration fails closed for WIP links
     */
    public JdbcInventoryService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                InventoryWipSourceVerifier wipSourceVerifier) {
        this.jdbc = jdbc;
        this.platform = platform;
        this.catalog = catalog;
        this.wipSourceVerifier = wipSourceVerifier;
    }

    @Override
    @Transactional
    public long createWarehouse(Actor actor, long entityId, String code, String name, Long platformLocationId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String normalizedCode = code(code, "warehouse code");
        String normalizedName = required(name, 120, "warehouse name");
        if (platformLocationId != null) {
            Location location = platform.locations(actor, entityId).stream()
                    .filter(item -> item.id() == platformLocationId).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Platform location not found in this entity."));
            if (!location.active()) {
                throw new IllegalArgumentException("An inactive Platform location cannot host a warehouse.");
            }
        }
        try {
            long id = insertId("INSERT INTO inventory_warehouse "
                            + "(entity_id, code, name, platform_location_id, created_by) VALUES (?, ?, ?, ?, ?)",
                    entityId, normalizedCode, normalizedName, platformLocationId, actor.id());
            audit(actor, "Inventory warehouse created: " + normalizedCode);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Warehouse code already exists in this entity.", ex);
        }
    }

    @Override
    public List<InventoryWarehouse> warehouses(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT * FROM inventory_warehouse WHERE entity_id = ? ORDER BY code",
                WAREHOUSE_ROW, entityId));
    }

    @Override
    @Transactional
    public void setWarehouseActive(Actor actor, long entityId, long warehouseId, boolean active) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryWarehouse warehouse = warehouse(actor, entityId, warehouseId, false);
        if (warehouse.active() != active) {
            jdbc.update("UPDATE inventory_warehouse SET active = ? WHERE entity_id = ? AND id = ?",
                    active, entityId, warehouseId);
            audit(actor, "Inventory warehouse " + warehouse.code() + " active set to " + active);
        }
    }

    @Override
    @Transactional
    public long createBin(Actor actor, long entityId, long warehouseId, String code, String name) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryWarehouse warehouse = warehouse(actor, entityId, warehouseId, true);
        String normalizedCode = code(code, "bin code");
        String normalizedName = required(name, 120, "bin name");
        try {
            long id = insertId("INSERT INTO inventory_bin "
                            + "(entity_id, warehouse_id, code, name, created_by) VALUES (?, ?, ?, ?, ?)",
                    entityId, warehouseId, normalizedCode, normalizedName, actor.id());
            audit(actor, "Inventory bin created: " + warehouse.code() + "/" + normalizedCode);
            return id;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Bin code already exists in this warehouse.", ex);
        }
    }

    @Override
    public List<InventoryBin> bins(Actor actor, long entityId) {
        authorizeRead(actor, entityId);
        return List.copyOf(jdbc.query("SELECT b.*, w.code AS warehouse_code FROM inventory_bin b "
                        + "JOIN inventory_warehouse w ON w.entity_id = b.entity_id AND w.id = b.warehouse_id "
                        + "WHERE b.entity_id = ? ORDER BY w.code, b.code",
                BIN_ROW, entityId));
    }

    @Override
    @Transactional
    public void setBinActive(Actor actor, long entityId, long binId, boolean active) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryBin bin = bin(actor, entityId, binId, false);
        if (bin.active() != active) {
            jdbc.update("UPDATE inventory_bin SET active = ? WHERE entity_id = ? AND id = ?",
                    active, entityId, binId);
            audit(actor, "Inventory bin " + bin.code() + " active set to " + active);
        }
    }

    @Override
    @Transactional
    public long createReceipt(Actor actor, long entityId, String reference, long binId, LocalDate date,
                              String description, List<StockItemRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryBin bin = bin(actor, entityId, binId, true);
        String ref = code(reference, "receipt reference");
        LocalDate receiptDate = requiredDate(date, "receipt date");
        String note = required(description, 240, "receipt description");
        List<ReceiptItem> items = receiptItems(actor, entityId, lines);
        try {
            long receiptId = insertId("INSERT INTO inventory_receipt "
                            + "(entity_id, reference, bin_id, receipt_date, description, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, ref, binId, receiptDate, note, actor.id());
            int lineNumber = 0;
            for (ReceiptItem item : items) {
                int line = ++lineNumber;
                CatalogSku sku = item.sku();
                jdbc.update("INSERT INTO inventory_receipt_line (entity_id, receipt_id, line_number, sku_id, "
                                + "sku_code, product_name, unit_code, quantity, base_quantity, unit_cost, "
                                + "lot_code, expires_on, memo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, receiptId, line, sku.id(), sku.sku(), sku.name(), item.unitCode(),
                        item.quantity(), item.baseQuantity(), item.unitCost(), item.lotCode(), item.expiresOn(),
                        item.memo());
                for (String serial : item.serials()) {
                    jdbc.update("INSERT INTO inventory_receipt_serial "
                                    + "(entity_id, receipt_id, line_number, serial_code) VALUES (?, ?, ?, ?)",
                            entityId, receiptId, line, serial);
                }
                ensureSkuSnapshot(entityId, sku);
            }
            documentHistory(entityId, "RECEIPT", receiptId, null, "DRAFT", actor, "Receipt created");
            audit(actor, "Inventory receipt draft created: " + ref + " in " + bin.code());
            return receiptId;
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Receipt reference or serial number already exists.", ex);
        }
    }

    @Override
    public InventoryReceipt receipt(Actor actor, long entityId, long receiptId) {
        authorizeRead(actor, entityId);
        ReceiptHeader header = jdbc.query("SELECT r.*, b.code AS bin_code FROM inventory_receipt r "
                        + "JOIN inventory_bin b ON b.entity_id = r.entity_id AND b.id = r.bin_id "
                        + "WHERE r.entity_id = ? AND r.id = ?",
                (rs, row) -> new ReceiptHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("bin_id"), rs.getString("bin_code"),
                        rs.getDate("receipt_date").toLocalDate(), rs.getString("description"),
                        rs.getString("status")), entityId, receiptId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory receipt not found."));
        List<InventoryReceiptLine> lines = jdbc.query("SELECT * FROM inventory_receipt_line "
                        + "WHERE entity_id = ? AND receipt_id = ? ORDER BY line_number",
                (rs, row) -> {
                    int number = rs.getInt("line_number");
                    List<String> serials = jdbc.queryForList("SELECT serial_code FROM inventory_receipt_serial "
                                    + "WHERE entity_id = ? AND receipt_id = ? AND line_number = ? ORDER BY serial_code",
                            String.class, entityId, receiptId, number);
                    return new InventoryReceiptLine(number, rs.getLong("sku_id"), rs.getString("sku_code"),
                            rs.getString("product_name"), rs.getString("unit_code"),
                            rs.getBigDecimal("quantity"), rs.getBigDecimal("base_quantity"),
                            rs.getBigDecimal("unit_cost"), rs.getString("lot_code"),
                            rs.getDate("expires_on") == null ? null : rs.getDate("expires_on").toLocalDate(),
                            serials, rs.getString("memo"));
                }, entityId, receiptId);
        return new InventoryReceipt(header.id(), header.entityId(), header.reference(), header.binId(),
                header.binCode(), header.date(), header.description(), header.status(), lines);
    }

    @Override
    public InventoryPage<InventoryReceipt> searchReceipts(Actor actor, long entityId, String text, String status,
                                                           int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String filterStatus = optionalStatus(status, Set.of("DRAFT", "POSTED", "CANCELLED"));
        List<Long> ids = jdbc.queryForList("SELECT r.id FROM inventory_receipt r "
                        + "WHERE r.entity_id = ? AND (? IS NULL OR r.status = ?) "
                        + "AND (LOCATE(LOWER(?), LOWER(r.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(r.description)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM inventory_receipt_line l "
                        + "WHERE l.entity_id = r.entity_id AND l.receipt_id = r.id "
                        + "AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) "
                        + "ORDER BY r.created_at DESC, r.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, filterStatus, filterStatus, text, text, text,
                size + 1, (long) page * size);
        return documentPage(ids, size, page, id -> receipt(actor, entityId, id));
    }

    @Override
    @Transactional
    public long postReceipt(Actor actor, long entityId, long receiptId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryReceipt receipt = receipt(actor, entityId, receiptId);
        if ("POSTED".equals(receipt.status())) {
            InventoryMovement prior = findMovement(entityId, "RECEIPT", Long.toString(receiptId));
            if (prior == null) {
                throw new IllegalStateException("Posted receipt has no inventory movement.");
            }
            return prior.id();
        }
        if (!"DRAFT".equals(receipt.status())) {
            throw new IllegalArgumentException("Only a draft receipt can be posted.");
        }
        bin(actor, entityId, receipt.binId(), true);
        for (InventoryReceiptLine line : receipt.lines()) {
            for (String savedSerial : line.serialNumbers()) {
                if (!serial(savedSerial).equals(savedSerial)) {
                    throw new IllegalArgumentException("Saved receipt serial numbers must already be canonical.");
                }
            }
        }
        Map<Long, Set<String>> receiptSerials = new HashMap<>();
        for (InventoryReceiptLine line : receipt.lines()) {
            CatalogSku sku = requireSku(actor, entityId, line.skuId(), true);
            if (sku.trackingPolicy() == TrackingPolicy.SERIAL) {
                for (String serial : line.serialNumbers()) {
                    requireUniqueReceiptSerial(receiptSerials, sku.id(), serial);
                    if (jdbc.queryForObject("SELECT COUNT(*) FROM inventory_batch "
                                    + "WHERE entity_id = ? AND sku_id = ? AND serial_code = ?",
                            Integer.class, entityId, sku.id(), serial) > 0) {
                        throw new IllegalArgumentException("Serial number already exists for this SKU: " + serial);
                    }
                }
            }
        }
        long movementId = createMovement(actor, entityId, receipt.reference(), "RECEIPT",
                Long.toString(receiptId), receipt.receiptDate(), receipt.description());
        int movementLine = 0;
        for (InventoryReceiptLine line : receipt.lines()) {
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            List<String> batches = sku.trackingPolicy() == TrackingPolicy.SERIAL
                    ? line.serialNumbers() : List.of(batchCode(sku.trackingPolicy(), line.lotCode()));
            BigDecimal quantityPerBatch = sku.trackingPolicy() == TrackingPolicy.SERIAL
                    ? BigDecimal.ONE : line.baseQuantity();
            for (String batchCode : batches) {
                String serialCode = sku.trackingPolicy() == TrackingPolicy.SERIAL ? batchCode : null;
                long batchId = ensureBatch(entityId, sku, batchCode, line.expiresOn(), serialCode,
                        line.unitCost());
                addBalance(entityId, receipt.binId(), sku.id(), batchId, quantityPerBatch, BigDecimal.ZERO);
                int movementLineNumber = ++movementLine;
                long layerId = createLayer(entityId, receipt.binId(), sku.id(), batchId,
                        movementId, movementLineNumber, quantityPerBatch, line.unitCost());
                linkReceiptLayer(entityId, layerId, receiptId, line.lineNumber());
                BigDecimal value = money(quantityPerBatch.multiply(line.unitCost()));
                insertMovementLine(entityId, movementId, movementLineNumber, sku, sku.unitCode(),
                        null, receipt.binId(), batchId, batchCode, serialCode, quantityPerBatch,
                        line.unitCost(), value, line.memo(), null, null);
                setSerialState(entityId, sku.id(), batchId, serialCode, "AVAILABLE", receipt.binId(),
                        receipt.receiptDate(), receipt.reference());
                if (layerId < 1) {
                    throw new IllegalStateException("Inventory FIFO layer was not persisted.");
                }
            }
        }
        jdbc.update("UPDATE inventory_receipt SET status = 'POSTED' WHERE entity_id = ? AND id = ?",
                entityId, receiptId);
        documentHistory(entityId, "RECEIPT", receiptId, "DRAFT", "POSTED", actor, "Receipt posted");
        audit(actor, "Inventory receipt posted: " + receipt.reference());
        return movementId;
    }

    @Override
    @Transactional
    public void cancelReceipt(Actor actor, long entityId, long receiptId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryReceipt receipt = receipt(actor, entityId, receiptId);
        if (!"DRAFT".equals(receipt.status())) {
            throw new IllegalArgumentException("Only a draft receipt can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE inventory_receipt SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, receiptId);
        documentHistory(entityId, "RECEIPT", receiptId, "DRAFT", "CANCELLED", actor, note);
        audit(actor, "Inventory receipt cancelled: " + receipt.reference() + " (" + note + ")");
    }

    private record ReceiptHeader(long id, long entityId, String reference, long binId, String binCode,
                                 LocalDate date, String description, String status) {}

    private record ReceiptItem(CatalogSku sku, String unitCode, BigDecimal quantity,
                               BigDecimal baseQuantity, BigDecimal unitCost, String lotCode,
                               LocalDate expiresOn, List<String> serials, String memo) {}

    @Override
    @Transactional
    public InventoryMovement issue(Actor actor, long entityId, String reference, long binId, LocalDate date,
                                   String description, List<StockItemRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        bin(actor, entityId, binId, true);
        String ref = code(reference, "issue reference");
        LocalDate movementDate = requiredDate(date, "issue date");
        String note = required(description, 240, "issue description");
        List<ReceiptItem> items = stockItems(actor, entityId, lines, false);
        InventoryMovement prior = findMovement(entityId, "ISSUE", ref);
        if (prior != null) {
            verifyIssueRetry(prior, binId, movementDate, note, items);
            return prior;
        }
        long movementId = createMovement(actor, entityId, ref, "ISSUE", ref, movementDate, note);
        int movementLine = 0;
        for (ReceiptItem item : items) {
            List<BatchAllocation> allocations = allocateAvailable(actor, entityId, item.sku(), binId,
                    item.baseQuantity(), item.lotCode(), item.serials(), movementDate);
            for (BatchAllocation allocation : allocations) {
                CostResult cost = consumeBatch(entityId, allocation.binId(), item.sku().id(),
                        allocation.batchId(), allocation.quantity(), false);
                BatchHeader batch = batch(entityId, item.sku().id(), allocation.batchId());
                int movementLineNumber = ++movementLine;
                insertMovementLine(entityId, movementId, movementLineNumber, item.sku(), item.sku().unitCode(),
                        allocation.binId(), null, allocation.batchId(), batch.code(), batch.serialCode(),
                        allocation.quantity(), cost.unitCost(), cost.value(), item.memo(), null, null);
                recordVerifiedUnlinkedWipSource(entityId, movementId, movementLineNumber, actor);
                setSerialState(entityId, item.sku().id(), allocation.batchId(), batch.serialCode(),
                        "ISSUED", null, movementDate, ref);
            }
        }
        audit(actor, "Inventory issue posted: " + ref);
        return movement(actor, entityId, movementId);
    }

    @Override
    @Transactional
    public long reserve(Actor actor, long entityId, String reference, long skuId, BigDecimal quantity,
                        String unitCode, LocalDate date, String lotCode, String serialCode) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, "reservation reference");
        LocalDate reservedOn = requiredDate(date, "reservation date");
        CatalogSku sku = requireSku(actor, entityId, skuId, false);
        BigDecimal baseQuantity = convertQuantity(actor, entityId, sku, quantity, unitCode);
        String normalizedLot = optionalLotCode(lotCode);
        if (sku.trackingPolicy() != TrackingPolicy.LOT && normalizedLot != null) {
            throw new IllegalArgumentException("Only a lot-tracked SKU accepts a lot selection.");
        }
        List<String> serials = sku.trackingPolicy() == TrackingPolicy.SERIAL
                ? List.of(serial(serialCode)) : List.of();
        if (sku.trackingPolicy() != TrackingPolicy.SERIAL && serialCode != null && !serialCode.isBlank()) {
            throw new IllegalArgumentException("Only a serial-tracked SKU accepts a serial number.");
        }
        Long existingId = jdbc.query("SELECT id FROM inventory_reservation WHERE entity_id = ? AND reference = ?",
                (rs, row) -> rs.getLong(1), entityId, ref).stream().findFirst().orElse(null);
        if (existingId != null) {
            InventoryReservation existing = reservation(actor, entityId, existingId);
            if (existing.skuId() == skuId && existing.quantity().compareTo(baseQuantity) == 0
                    && existing.reservedOn().equals(reservedOn) && "ACTIVE".equals(existing.status())
                    && (normalizedLot == null || existing.allocations().stream()
                    .allMatch(allocation -> normalizedLot.equals(allocation.batchCode())))
                    && (serials.isEmpty() || existing.allocations().stream()
                    .anyMatch(allocation -> serials.contains(allocation.serialCode())))) {
                return existingId;
            }
            throw new IllegalArgumentException("Reservation reference already belongs to another request.");
        }
        List<BatchAllocation> allocations = allocateAvailable(actor, entityId, sku, null,
                baseQuantity, normalizedLot, serials, reservedOn);
        long reservationId = insertId("INSERT INTO inventory_reservation (entity_id, reference, sku_id, "
                        + "sku_code, product_name, quantity, unit_code, reserved_on, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, ref, sku.id(), sku.sku(), sku.name(), baseQuantity, sku.unitCode(), reservedOn, actor.id());
        int lineNumber = 0;
        for (BatchAllocation allocation : allocations) {
            jdbc.update("UPDATE inventory_balance SET reserved = reserved + ? WHERE entity_id = ? "
                            + "AND bin_id = ? AND sku_id = ? AND batch_id = ?",
                    allocation.quantity(), entityId, allocation.binId(), skuId, allocation.batchId());
            jdbc.update("INSERT INTO inventory_reservation_allocation (entity_id, reservation_id, line_number, "
                            + "bin_id, sku_id, batch_id, quantity) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, reservationId, ++lineNumber, allocation.binId(), skuId,
                    allocation.batchId(), allocation.quantity());
            BatchHeader batch = batch(entityId, skuId, allocation.batchId());
            setSerialState(entityId, skuId, allocation.batchId(), batch.serialCode(),
                    "RESERVED", allocation.binId(), reservedOn, ref);
        }
        ensureSkuSnapshot(entityId, sku);
        documentHistory(entityId, "RESERVATION", reservationId, null, "ACTIVE", actor, "Stock reserved");
        audit(actor, "Inventory stock reserved: " + ref);
        return reservationId;
    }

    @Override
    public InventoryReservation reservation(Actor actor, long entityId, long reservationId) {
        authorizeRead(actor, entityId);
        ReservationHeader header = jdbc.query("SELECT * FROM inventory_reservation WHERE entity_id = ? AND id = ?",
                (rs, row) -> new ReservationHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getBigDecimal("quantity"), rs.getString("unit_code"),
                        rs.getDate("reserved_on").toLocalDate(), rs.getString("status")),
                entityId, reservationId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory reservation not found."));
        List<InventoryReservationAllocation> allocations = jdbc.query("SELECT a.bin_id, b.code AS bin_code, "
                        + "bt.batch_code, bt.serial_code, a.quantity FROM inventory_reservation_allocation a "
                        + "JOIN inventory_bin b ON b.entity_id = a.entity_id AND b.id = a.bin_id "
                        + "JOIN inventory_batch bt ON bt.entity_id = a.entity_id AND bt.sku_id = a.sku_id "
                        + "AND bt.id = a.batch_id WHERE a.entity_id = ? AND a.reservation_id = ? "
                        + "ORDER BY a.line_number",
                (rs, row) -> new InventoryReservationAllocation(rs.getLong("bin_id"), rs.getString("bin_code"),
                        rs.getString("batch_code"), rs.getString("serial_code"), rs.getBigDecimal("quantity")),
                entityId, reservationId);
        return new InventoryReservation(header.id(), header.entityId(), header.reference(), header.skuId(),
                header.skuCode(), header.productName(), header.quantity(), header.unitCode(), header.date(),
                header.status(), allocations);
    }

    @Override
    public InventoryPage<InventoryReservation> searchReservations(Actor actor, long entityId, String text,
                                                                   String status, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String normalizedStatus = status == null || status.isBlank() ? null : status.toUpperCase(Locale.ROOT);
        if (normalizedStatus != null && !Set.of("ACTIVE", "RELEASED", "FULFILLED").contains(normalizedStatus)) {
            throw new IllegalArgumentException("Invalid reservation status filter.");
        }
        List<Long> ids = jdbc.queryForList("SELECT id FROM inventory_reservation WHERE entity_id = ? "
                        + "AND (? IS NULL OR status = ?) AND (LOCATE(LOWER(?), LOWER(reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(sku_code)) > 0 OR LOCATE(LOWER(?), LOWER(product_name)) > 0) "
                        + "ORDER BY reserved_on DESC, id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, normalizedStatus, normalizedStatus, text, text, text, size + 1,
                (long) page * size);
        boolean hasNext = ids.size() > size && page < 1000;
        List<InventoryReservation> results = ids.subList(0, Math.min(size, ids.size())).stream()
                .map(id -> reservation(actor, entityId, id)).toList();
        return new InventoryPage<>(results, hasNext);
    }

    @Override
    @Transactional
    public void releaseReservation(Actor actor, long entityId, long reservationId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryReservation reservation = reservation(actor, entityId, reservationId);
        String note = required(reason, 240, "release reason");
        if ("RELEASED".equals(reservation.status())) {
            String originalReason = jdbc.query("SELECT reason FROM inventory_document_history "
                            + "WHERE entity_id = ? AND document_type = 'RESERVATION' AND document_id = ? "
                            + "AND to_status = 'RELEASED' ORDER BY revision DESC LIMIT 1",
                    (rs, row) -> rs.getString("reason"), entityId, reservationId).stream().findFirst()
                    .orElseThrow(() -> new IllegalStateException("Released reservation has no release history."));
            if (!originalReason.equals(note)) {
                throw new IllegalArgumentException("Reservation was already released for a different reason.");
            }
            return;
        }
        if (!"ACTIVE".equals(reservation.status())) {
            throw new IllegalArgumentException("Only an active reservation can be released.");
        }
        for (InventoryReservationAllocation allocation : reservation.allocations()) {
            long batchId = batchId(entityId, reservation.skuId(), allocation.batchCode());
            jdbc.update("UPDATE inventory_balance SET reserved = reserved - ? WHERE entity_id = ? "
                            + "AND bin_id = ? AND sku_id = ? AND batch_id = ? AND reserved >= ?",
                    allocation.quantity(), entityId, allocation.binId(), reservation.skuId(), batchId,
                    allocation.quantity());
            if (allocation.serialCode() != null) {
                setSerialState(entityId, reservation.skuId(), batchId, allocation.serialCode(),
                        "AVAILABLE", allocation.binId(), reservation.reservedOn(), reservation.reference());
            }
        }
        jdbc.update("UPDATE inventory_reservation SET status = 'RELEASED' WHERE entity_id = ? AND id = ?",
                entityId, reservationId);
        documentHistory(entityId, "RESERVATION", reservationId, "ACTIVE", "RELEASED", actor, note);
        audit(actor, "Inventory reservation released: " + reservation.reference());
    }

    @Override
    @Transactional
    public long fulfillReservation(Actor actor, long entityId, long reservationId) {
        return fulfillReservation(actor, entityId, reservationId, null, false);
    }

    @Override
    @Transactional
    public long fulfillReservation(Actor actor, long entityId, long reservationId, LocalDate movementDate) {
        return fulfillReservation(actor, entityId, reservationId, movementDate, true);
    }

    private long fulfillReservation(Actor actor, long entityId, long reservationId,
                                    LocalDate requestedMovementDate, boolean dateAware) {
        authorizeWrite(actor, entityId);
        LocalDate movementDate = dateAware ? requiredDate(requestedMovementDate, "movement date") : null;
        lockEntity(entityId);
        InventoryReservation reservation = reservation(actor, entityId, reservationId);
        LocalDate effectiveMovementDate = dateAware ? movementDate : reservation.reservedOn();
        if ("FULFILLED".equals(reservation.status())) {
            InventoryMovement prior = findMovement(entityId, "RESERVATION", Long.toString(reservationId));
            if (prior == null) {
                throw new IllegalStateException("Fulfilled reservation has no issue movement.");
            }
            if (dateAware && !effectiveMovementDate.equals(prior.movementDate())) {
                throw new IllegalArgumentException("Reservation was already fulfilled on a different movement date.");
            }
            return prior.id();
        }
        if (!"ACTIVE".equals(reservation.status())) {
            throw new IllegalArgumentException("Only an active reservation can be fulfilled.");
        }
        String movementReference = "RSV-" + reservation.reference();
        long movementId = createMovement(actor, entityId, movementReference, "RESERVATION",
                Long.toString(reservationId), effectiveMovementDate,
                "Fulfil reservation " + reservation.reference());
        CatalogSku sku = catalog.sku(actor, entityId, reservation.skuId());
        int lineNumber = 0;
        for (InventoryReservationAllocation allocation : reservation.allocations()) {
            long batchId = batchId(entityId, sku.id(), allocation.batchCode());
            CostResult cost = consumeBatch(entityId, allocation.binId(), sku.id(), batchId,
                    allocation.quantity(), true);
            int movementLineNumber = ++lineNumber;
            insertMovementLine(entityId, movementId, movementLineNumber, sku, sku.unitCode(),
                    allocation.binId(), null, batchId, allocation.batchCode(), allocation.serialCode(),
                    allocation.quantity(), cost.unitCost(), cost.value(), "Reservation fulfilled", null, null);
            recordVerifiedUnlinkedWipSource(entityId, movementId, movementLineNumber, actor);
            setSerialState(entityId, sku.id(), batchId, allocation.serialCode(),
                    "ISSUED", null, effectiveMovementDate, movementReference);
        }
        jdbc.update("UPDATE inventory_reservation SET status = 'FULFILLED' WHERE entity_id = ? AND id = ?",
                entityId, reservationId);
        documentHistory(entityId, "RESERVATION", reservationId, "ACTIVE", "FULFILLED", actor, "Reservation issued");
        audit(actor, "Inventory reservation fulfilled: " + reservation.reference());
        return movementId;
    }

    private record ReservationHeader(long id, long entityId, String reference, long skuId, String skuCode,
                                     String productName, BigDecimal quantity, String unitCode,
                                     LocalDate date, String status) {}

    private record BatchAllocation(long binId, long batchId, BigDecimal quantity) {}

    private record BatchStock(long binId, long batchId, String batchCode, String serialCode,
                              BigDecimal available, LocalDate expiresOn) {}

    private record BatchHeader(long id, String code, String serialCode, LocalDate expiresOn,
                               BigDecimal lastUnitCost) {}

    private record CostResult(BigDecimal quantity, BigDecimal value, BigDecimal unitCost) {}

    @Override
    @Transactional
    public long createTransfer(Actor actor, long entityId, String reference, long sourceBinId,
                               long destinationBinId, LocalDate date, String description,
                               List<StockItemRequest> lines) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        bin(actor, entityId, sourceBinId, true);
        bin(actor, entityId, destinationBinId, true);
        if (sourceBinId == destinationBinId) {
            throw new IllegalArgumentException("A transfer must use two different bins.");
        }
        String ref = code(reference, "transfer reference");
        LocalDate transferDate = requiredDate(date, "transfer date");
        String note = required(description, 240, "transfer description");
        List<ReceiptItem> items = stockItems(actor, entityId, lines, false);
        long transferId;
        try {
            transferId = insertId("INSERT INTO inventory_transfer (entity_id, reference, source_bin_id, "
                            + "destination_bin_id, transfer_date, description, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, ref, sourceBinId, destinationBinId, transferDate, note, actor.id());
            int lineNumber = 0;
            for (ReceiptItem item : items) {
                if (item.sku().trackingPolicy() == TrackingPolicy.SERIAL) {
                    for (String serial : item.serials()) {
                        insertTransferLine(entityId, transferId, ++lineNumber, item, BigDecimal.ONE, serial);
                    }
                } else {
                    insertTransferLine(entityId, transferId, ++lineNumber, item, item.baseQuantity(), null);
                }
                ensureSkuSnapshot(entityId, item.sku());
            }
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Transfer reference already exists.", ex);
        }
        documentHistory(entityId, "TRANSFER", transferId, null, "DRAFT", actor, "Transfer created");
        audit(actor, "Inventory transfer draft created: " + ref);
        return transferId;
    }

    private void insertTransferLine(long entityId, long transferId, int lineNumber,
                                    ReceiptItem item, BigDecimal baseQuantity, String serialCode) {
        jdbc.update("INSERT INTO inventory_transfer_line (entity_id, transfer_id, line_number, sku_id, "
                        + "sku_code, product_name, unit_code, quantity, base_quantity, lot_code, serial_code) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, transferId, lineNumber, item.sku().id(), item.sku().sku(), item.sku().name(),
                item.sku().unitCode(), baseQuantity, baseQuantity, item.lotCode(), serialCode);
    }

    @Override
    public InventoryTransfer transfer(Actor actor, long entityId, long transferId) {
        authorizeRead(actor, entityId);
        TransferHeader header = jdbc.query("SELECT t.*, sb.code AS source_code, db.code AS destination_code "
                        + "FROM inventory_transfer t JOIN inventory_bin sb ON sb.entity_id = t.entity_id "
                        + "AND sb.id = t.source_bin_id JOIN inventory_bin db ON db.entity_id = t.entity_id "
                        + "AND db.id = t.destination_bin_id WHERE t.entity_id = ? AND t.id = ?",
                (rs, row) -> new TransferHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("source_bin_id"), rs.getString("source_code"),
                        rs.getLong("destination_bin_id"), rs.getString("destination_code"),
                        rs.getDate("transfer_date").toLocalDate(), rs.getString("description"),
                        rs.getString("status")), entityId, transferId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory transfer not found."));
        List<InventoryTransferLine> lines = jdbc.query("SELECT * FROM inventory_transfer_line "
                        + "WHERE entity_id = ? AND transfer_id = ? ORDER BY line_number",
                (rs, row) -> new InventoryTransferLine(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("sku_code"), rs.getString("product_name"), rs.getString("unit_code"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("base_quantity"),
                        rs.getString("lot_code"), rs.getString("serial_code")), entityId, transferId);
        return new InventoryTransfer(header.id(), header.entityId(), header.reference(), header.sourceBinId(),
                header.sourceBinCode(), header.destinationBinId(), header.destinationBinCode(), header.date(),
                header.description(), header.status(), lines);
    }

    @Override
    public InventoryPage<InventoryTransfer> searchTransfers(Actor actor, long entityId, String text, String status,
                                                             int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String filterStatus = optionalStatus(status, Set.of("DRAFT", "DISPATCHED", "RECEIVED", "CANCELLED"));
        List<Long> ids = jdbc.queryForList("SELECT t.id FROM inventory_transfer t "
                        + "WHERE t.entity_id = ? AND (? IS NULL OR t.status = ?) "
                        + "AND (LOCATE(LOWER(?), LOWER(t.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(t.description)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM inventory_transfer_line l "
                        + "WHERE l.entity_id = t.entity_id AND l.transfer_id = t.id "
                        + "AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) "
                        + "ORDER BY t.created_at DESC, t.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, filterStatus, filterStatus, text, text, text,
                size + 1, (long) page * size);
        return documentPage(ids, size, page, id -> transfer(actor, entityId, id));
    }

    @Override
    @Transactional
    public long dispatchTransfer(Actor actor, long entityId, long transferId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryTransfer transfer = transfer(actor, entityId, transferId);
        if ("DISPATCHED".equals(transfer.status()) || "RECEIVED".equals(transfer.status())) {
            InventoryMovement prior = findMovement(entityId, "TRANSFER_OUT", Long.toString(transferId));
            if (prior == null) {
                throw new IllegalStateException("Dispatched transfer has no outward movement.");
            }
            return prior.id();
        }
        if (!"DRAFT".equals(transfer.status())) {
            throw new IllegalArgumentException("Only a draft transfer can be dispatched.");
        }
        bin(actor, entityId, transfer.sourceBinId(), true);
        bin(actor, entityId, transfer.destinationBinId(), true);
        long movementId = createMovement(actor, entityId, transfer.reference() + "-OUT", "TRANSFER_OUT",
                Long.toString(transferId), transfer.transferDate(), transfer.description());
        int movementLine = 0;
        for (InventoryTransferLine line : transfer.lines()) {
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            List<String> serials = line.serialCode() == null ? List.of() : List.of(line.serialCode());
            List<BatchAllocation> allocations = allocateAvailable(actor, entityId, sku,
                    transfer.sourceBinId(), line.baseQuantity(), line.lotCode(), serials, transfer.transferDate());
            int allocationNumber = 0;
            for (BatchAllocation allocation : allocations) {
                CostResult cost = consumeBatch(entityId, allocation.binId(), sku.id(),
                        allocation.batchId(), allocation.quantity(), false);
                BatchHeader batch = batch(entityId, sku.id(), allocation.batchId());
                jdbc.update("INSERT INTO inventory_transfer_allocation (entity_id, transfer_id, line_number, "
                                + "allocation_number, sku_id, batch_id, quantity, unit_cost, extended_cost) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        entityId, transferId, line.lineNumber(), ++allocationNumber, sku.id(),
                        allocation.batchId(), allocation.quantity(), cost.unitCost(), cost.value());
                addBalance(entityId, transfer.destinationBinId(), sku.id(), allocation.batchId(),
                        BigDecimal.ZERO, BigDecimal.ZERO);
                insertMovementLine(entityId, movementId, ++movementLine, sku, sku.unitCode(),
                        transfer.sourceBinId(), null, allocation.batchId(), batch.code(), batch.serialCode(),
                        allocation.quantity(), cost.unitCost(), cost.value(), "Transfer dispatched", null, null);
                setSerialState(entityId, sku.id(), allocation.batchId(), batch.serialCode(),
                        "IN_TRANSIT", null, transfer.transferDate(), transfer.reference());
            }
        }
        jdbc.update("UPDATE inventory_transfer SET status = 'DISPATCHED' WHERE entity_id = ? AND id = ?",
                entityId, transferId);
        documentHistory(entityId, "TRANSFER", transferId, "DRAFT", "DISPATCHED", actor, "Transfer dispatched");
        audit(actor, "Inventory transfer dispatched: " + transfer.reference());
        return movementId;
    }

    @Override
    @Transactional
    public long receiveTransfer(Actor actor, long entityId, long transferId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryTransfer transfer = transfer(actor, entityId, transferId);
        if ("RECEIVED".equals(transfer.status())) {
            InventoryMovement prior = findMovement(entityId, "TRANSFER_IN", Long.toString(transferId));
            if (prior == null) {
                throw new IllegalStateException("Received transfer has no inward movement.");
            }
            return prior.id();
        }
        if (!"DISPATCHED".equals(transfer.status())) {
            throw new IllegalArgumentException("Only a dispatched transfer can be received.");
        }
        bin(actor, entityId, transfer.destinationBinId(), true);
        long movementId = createMovement(actor, entityId, transfer.reference() + "-IN", "TRANSFER_IN",
                Long.toString(transferId), transfer.transferDate(), transfer.description());
        List<TransferAllocation> allocations = jdbc.query("SELECT a.line_number, a.sku_id, a.batch_id, "
                        + "a.quantity, a.unit_cost, a.extended_cost FROM inventory_transfer_allocation a "
                        + "WHERE a.entity_id = ? AND a.transfer_id = ? ORDER BY a.line_number, a.allocation_number",
                (rs, row) -> new TransferAllocation(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getLong("batch_id"), rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_cost"),
                        rs.getBigDecimal("extended_cost")), entityId, transferId);
        int movementLine = 0;
        for (TransferAllocation allocation : allocations) {
            CatalogSku sku = catalog.sku(actor, entityId, allocation.skuId());
            BatchHeader batch = batch(entityId, sku.id(), allocation.batchId());
            addBalance(entityId, transfer.destinationBinId(), sku.id(), batch.id(),
                    allocation.quantity(), BigDecimal.ZERO);
            createLayerWithValue(entityId, transfer.destinationBinId(), sku.id(), batch.id(),
                    movementId, ++movementLine, allocation.quantity(), allocation.unitCost(),
                    allocation.value());
            insertMovementLine(entityId, movementId, movementLine, sku, sku.unitCode(), null,
                    transfer.destinationBinId(), batch.id(), batch.code(), batch.serialCode(),
                    allocation.quantity(), allocation.unitCost(), allocation.value(),
                    "Transfer received", null, null);
            setSerialState(entityId, sku.id(), batch.id(), batch.serialCode(),
                    "AVAILABLE", transfer.destinationBinId(), transfer.transferDate(), transfer.reference());
        }
        jdbc.update("UPDATE inventory_transfer SET status = 'RECEIVED' WHERE entity_id = ? AND id = ?",
                entityId, transferId);
        documentHistory(entityId, "TRANSFER", transferId, "DISPATCHED", "RECEIVED", actor, "Transfer received");
        audit(actor, "Inventory transfer received: " + transfer.reference());
        return movementId;
    }

    @Override
    @Transactional
    public long reverseDispatchedTransfer(Actor actor, long entityId, long transferId,
                                           LocalDate returnedOn, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryTransfer transfer = transfer(actor, entityId, transferId);
        LocalDate date = requiredDate(returnedOn, "physical return date");
        String note = required(reason, 240, "reversal reason");
        InventoryMovement prior = findMovement(entityId, "TRANSFER_REVERSAL", Long.toString(transferId));
        if (prior != null) {
            if (!prior.movementDate().equals(date) || !prior.description().equals(note)) {
                throw new IllegalArgumentException("Transfer reversal already belongs to a different request.");
            }
            return prior.id();
        }
        if (!"DISPATCHED".equals(transfer.status())) {
            throw new IllegalArgumentException("Only a dispatched transfer can be returned to its source.");
        }
        if (date.isBefore(transfer.transferDate())) {
            throw new IllegalArgumentException("Physical return date cannot precede dispatch.");
        }
        bin(actor, entityId, transfer.sourceBinId(), true);
        List<TransferAllocation> allocations = jdbc.query("SELECT line_number, sku_id, batch_id, "
                        + "quantity, unit_cost, extended_cost FROM inventory_transfer_allocation "
                        + "WHERE entity_id = ? AND transfer_id = ? ORDER BY line_number, allocation_number",
                (rs, row) -> new TransferAllocation(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getLong("batch_id"), rs.getBigDecimal("quantity"), rs.getBigDecimal("unit_cost"),
                        rs.getBigDecimal("extended_cost")), entityId, transferId);
        if (allocations.isEmpty()) {
            throw new IllegalStateException("Dispatched transfer has no captured allocations.");
        }
        long movementId;
        try {
            movementId = createMovement(actor, entityId, transfer.reference() + "-REV", "TRANSFER_REVERSAL",
                    Long.toString(transferId), date, note);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Transfer reversal movement reference already exists.", ex);
        }
        int lineNumber = 0;
        for (TransferAllocation allocation : allocations) {
            CatalogSku sku = catalog.sku(actor, entityId, allocation.skuId());
            BatchHeader batch = batch(entityId, sku.id(), allocation.batchId());
            addBalance(entityId, transfer.sourceBinId(), sku.id(), batch.id(),
                    allocation.quantity(), BigDecimal.ZERO);
            createLayerWithValue(entityId, transfer.sourceBinId(), sku.id(), batch.id(), movementId,
                    ++lineNumber, allocation.quantity(), allocation.unitCost(), allocation.value());
            insertMovementLine(entityId, movementId, lineNumber, sku, sku.unitCode(), null,
                    transfer.sourceBinId(), batch.id(), batch.code(), batch.serialCode(),
                    allocation.quantity(), allocation.unitCost(), allocation.value(), note, null, null);
            setSerialState(entityId, sku.id(), batch.id(), batch.serialCode(), "AVAILABLE",
                    transfer.sourceBinId(), date, transfer.reference());
        }
        jdbc.update("UPDATE inventory_transfer SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, transferId);
        documentHistory(entityId, "TRANSFER", transferId, "DISPATCHED", "CANCELLED", actor, note);
        audit(actor, "Inventory dispatched transfer returned to source: " + transfer.reference());
        return movementId;
    }

    @Override
    @Transactional
    public void cancelTransfer(Actor actor, long entityId, long transferId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryTransfer transfer = transfer(actor, entityId, transferId);
        if (!"DRAFT".equals(transfer.status())) {
            throw new IllegalArgumentException("Only an undispatched transfer can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE inventory_transfer SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, transferId);
        documentHistory(entityId, "TRANSFER", transferId, "DRAFT", "CANCELLED", actor, note);
        audit(actor, "Inventory transfer cancelled: " + transfer.reference());
    }

    private record TransferHeader(long id, long entityId, String reference, long sourceBinId, String sourceBinCode,
                                  long destinationBinId, String destinationBinCode, LocalDate date,
                                  String description, String status) {}

    private record TransferAllocation(int lineNumber, long skuId, long batchId, BigDecimal quantity,
                                      BigDecimal unitCost, BigDecimal value) {}

    @Override
    @Transactional
    public long createCount(Actor actor, long entityId, String reference, long binId, LocalDate date) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryBin bin = bin(actor, entityId, binId, true);
        String ref = code(reference, "count reference");
        LocalDate countDate = requiredDate(date, "count date");
        long countId;
        try {
            countId = insertId("INSERT INTO inventory_count (entity_id, reference, bin_id, count_date, created_by) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    entityId, ref, binId, countDate, actor.id());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Count reference already exists in this entity.", ex);
        }
        List<CountSnapshot> snapshots = jdbc.query("SELECT b.sku_id, b.batch_id, b.on_hand, s.sku_code, "
                        + "s.product_name, s.unit_code FROM inventory_balance b JOIN inventory_sku_snapshot s "
                        + "ON s.entity_id = b.entity_id AND s.sku_id = b.sku_id "
                        + "WHERE b.entity_id = ? AND b.bin_id = ? AND b.on_hand > 0 "
                        + "ORDER BY s.sku_code, b.batch_id",
                (rs, row) -> new CountSnapshot(rs.getLong("sku_id"), rs.getLong("batch_id"),
                        rs.getBigDecimal("on_hand"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("unit_code")), entityId, binId);
        int lineNumber = 0;
        for (CountSnapshot snapshot : snapshots) {
            jdbc.update("INSERT INTO inventory_count_line (entity_id, count_id, line_number, sku_id, sku_code, "
                            + "product_name, unit_code, batch_id, expected_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, countId, ++lineNumber, snapshot.skuId(), snapshot.skuCode(),
                    snapshot.productName(), snapshot.unitCode(), snapshot.batchId(), snapshot.quantity());
        }
        documentHistory(entityId, "COUNT", countId, null, "DRAFT", actor, "Count opened");
        audit(actor, "Inventory count sheet opened: " + ref + " in " + bin.code());
        return countId;
    }

    @Override
    public InventoryCount count(Actor actor, long entityId, long countId) {
        authorizeRead(actor, entityId);
        CountHeader header = jdbc.query("SELECT c.*, b.code AS bin_code FROM inventory_count c "
                        + "JOIN inventory_bin b ON b.entity_id = c.entity_id AND b.id = c.bin_id "
                        + "WHERE c.entity_id = ? AND c.id = ?",
                (rs, row) -> new CountHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getLong("bin_id"), rs.getString("bin_code"),
                        rs.getDate("count_date").toLocalDate(), rs.getString("status")),
                entityId, countId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory count not found."));
        List<InventoryCountLine> lines = jdbc.query("SELECT l.*, b.batch_code, b.serial_code "
                        + "FROM inventory_count_line l JOIN inventory_batch b ON b.entity_id = l.entity_id "
                        + "AND b.sku_id = l.sku_id AND b.id = l.batch_id WHERE l.entity_id = ? "
                        + "AND l.count_id = ? ORDER BY l.line_number",
                (rs, row) -> new InventoryCountLine(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("sku_code"), rs.getString("product_name"), rs.getString("unit_code"),
                        rs.getString("batch_code"), rs.getString("serial_code"),
                        rs.getBigDecimal("expected_quantity"), rs.getBigDecimal("counted_quantity")),
                entityId, countId);
        return new InventoryCount(header.id(), header.entityId(), header.reference(), header.binId(),
                header.binCode(), header.date(), header.status(), lines);
    }

    @Override
    public List<InventoryDocumentHistory> documentHistory(Actor actor, long entityId,
                                                           InventoryDocumentType documentType, long documentId) {
        authorizeRead(actor, entityId);
        if (documentType == null || documentId < 1) {
            throw new IllegalArgumentException("Inventory document identity is invalid.");
        }
        int documentExists = switch (documentType) {
            case RECEIPT -> jdbc.queryForObject("SELECT COUNT(*) FROM inventory_receipt "
                    + "WHERE entity_id = ? AND id = ?", Integer.class, entityId, documentId);
            case TRANSFER -> jdbc.queryForObject("SELECT COUNT(*) FROM inventory_transfer "
                    + "WHERE entity_id = ? AND id = ?", Integer.class, entityId, documentId);
            case COUNT -> jdbc.queryForObject("SELECT COUNT(*) FROM inventory_count "
                    + "WHERE entity_id = ? AND id = ?", Integer.class, entityId, documentId);
        };
        if (documentExists == 0) {
            throw new IllegalArgumentException("Inventory document not found.");
        }
        return List.copyOf(jdbc.query("SELECT entity_id, document_type, document_id, revision, from_status, "
                        + "to_status, changed_by, changed_at, reason FROM inventory_document_history "
                        + "WHERE entity_id = ? AND document_type = ? AND document_id = ? ORDER BY revision",
                (rs, row) -> new InventoryDocumentHistory(rs.getLong("entity_id"),
                        InventoryDocumentType.valueOf(rs.getString("document_type")),
                        rs.getLong("document_id"), rs.getInt("revision"), rs.getString("from_status"),
                        rs.getString("to_status"), rs.getString("changed_by"),
                        rs.getTimestamp("changed_at").toInstant(), rs.getString("reason")),
                entityId, documentType.name(), documentId));
    }

    @Override
    public InventoryPage<InventoryCount> searchCounts(Actor actor, long entityId, String text, String status,
                                                        int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        String filterStatus = optionalStatus(status, Set.of("DRAFT", "POSTED", "CANCELLED"));
        List<Long> ids = jdbc.queryForList("SELECT c.id FROM inventory_count c "
                        + "JOIN inventory_bin b ON b.entity_id = c.entity_id AND b.id = c.bin_id "
                        + "WHERE c.entity_id = ? AND (? IS NULL OR c.status = ?) "
                        + "AND (LOCATE(LOWER(?), LOWER(c.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(b.code)) > 0) "
                        + "ORDER BY c.created_at DESC, c.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, filterStatus, filterStatus, text, text,
                size + 1, (long) page * size);
        return documentPage(ids, size, page, id -> count(actor, entityId, id));
    }

    @Override
    @Transactional
    public void recordCount(Actor actor, long entityId, long countId, long skuId,
                            String batchCode, BigDecimal countedQuantity) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryCount count = count(actor, entityId, countId);
        if (!"DRAFT".equals(count.status())) {
            throw new IllegalArgumentException("Only a draft count accepts quantities.");
        }
        BigDecimal counted = nonnegativeQuantity(countedQuantity, "counted quantity");
        CatalogSku countedSku = catalog.sku(actor, entityId, skuId);
        if (countedSku.trackingPolicy() == TrackingPolicy.SERIAL
                && counted.compareTo(BigDecimal.ZERO) != 0 && counted.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("A serial count must be exactly zero or one.");
        }
        String batch = requiredBatchCode(batchCode);
        int changed = jdbc.update("UPDATE inventory_count_line SET counted_quantity = ? WHERE entity_id = ? "
                        + "AND count_id = ? AND sku_id = ? AND batch_id = (SELECT id FROM inventory_batch "
                        + "WHERE entity_id = ? AND sku_id = ? AND batch_code = ?)",
                counted, entityId, countId, skuId, entityId, skuId, batch);
        if (changed != 1) {
            throw new IllegalArgumentException("Count line does not belong to this count sheet.");
        }
    }

    @Override
    @Transactional
    public long postCount(Actor actor, long entityId, long countId) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryCount count = count(actor, entityId, countId);
        if ("POSTED".equals(count.status())) {
            InventoryMovement prior = findMovement(entityId, "CYCLE_COUNT", Long.toString(countId));
            if (prior == null) {
                throw new IllegalStateException("Posted count has no variance movement.");
            }
            return prior.id();
        }
        if (!"DRAFT".equals(count.status())) {
            throw new IllegalArgumentException("Only a draft count can be posted.");
        }
        if (count.lines().stream().anyMatch(line -> line.countedQuantity() == null)) {
            throw new IllegalArgumentException("Enter a counted quantity for every count-sheet line.");
        }
        Integer changed = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_count_line l "
                        + "LEFT JOIN inventory_balance b ON b.entity_id = l.entity_id AND b.bin_id = ? "
                        + "AND b.sku_id = l.sku_id AND b.batch_id = l.batch_id "
                        + "WHERE l.entity_id = ? AND l.count_id = ? AND COALESCE(b.on_hand, 0) <> l.expected_quantity",
                Integer.class, count.binId(), entityId, countId);
        Integer additional = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_balance b "
                        + "WHERE b.entity_id = ? AND b.bin_id = ? AND b.on_hand > 0 AND NOT EXISTS "
                        + "(SELECT 1 FROM inventory_count_line l WHERE l.entity_id = b.entity_id "
                        + "AND l.count_id = ? AND l.sku_id = b.sku_id AND l.batch_id = b.batch_id)",
                Integer.class, entityId, count.binId(), countId);
        if (changed > 0 || additional > 0) {
            throw new IllegalArgumentException("Stock changed since this count was opened; cancel and reopen the count.");
        }
        long movementId = createMovement(actor, entityId, count.reference() + "-VAR", "CYCLE_COUNT",
                Long.toString(countId), count.countDate(), "Cycle count variance " + count.reference());
        int movementLine = 0;
        for (InventoryCountLine line : count.lines()) {
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            if (sku.trackingPolicy() == TrackingPolicy.SERIAL && line.countedQuantity().compareTo(BigDecimal.ZERO) != 0
                    && line.countedQuantity().compareTo(BigDecimal.ONE) != 0) {
                throw new IllegalArgumentException("A serial count must be exactly zero or one.");
            }
            BigDecimal variance = line.countedQuantity().subtract(line.expectedQuantity());
            if (variance.signum() == 0) {
                continue;
            }
            if (sku.trackingPolicy() == TrackingPolicy.SERIAL
                    && variance.abs().compareTo(BigDecimal.ONE) > 0) {
                throw new IllegalArgumentException("A serial count variance cannot exceed one item per serial.");
            }
            long batchId = batchId(entityId, line.skuId(), line.batchCode());
            BatchHeader batch = batch(entityId, line.skuId(), batchId);
            if (variance.signum() > 0) {
                addBalance(entityId, count.binId(), sku.id(), batchId, variance, BigDecimal.ZERO);
                createLayer(entityId, count.binId(), sku.id(), batchId, movementId, movementLine + 1,
                        variance, batch.lastUnitCost());
                BigDecimal value = money(variance.multiply(batch.lastUnitCost()));
                insertMovementLine(entityId, movementId, ++movementLine, sku, sku.unitCode(), null,
                        count.binId(), batchId, batch.code(), batch.serialCode(), variance,
                        batch.lastUnitCost(), value, "Positive cycle-count variance", null, null);
                setSerialState(entityId, sku.id(), batchId, batch.serialCode(),
                        "AVAILABLE", count.binId(), count.countDate(), count.reference());
            } else {
                CostResult cost = consumeBatch(entityId, count.binId(), sku.id(), batchId,
                        variance.negate(), false);
                insertMovementLine(entityId, movementId, ++movementLine, sku, sku.unitCode(),
                        count.binId(), null, batchId, batch.code(), batch.serialCode(),
                        variance.negate(), cost.unitCost(), cost.value(),
                        "Negative cycle-count variance", null, null);
            }
            if (sku.trackingPolicy() == TrackingPolicy.SERIAL && variance.signum() < 0) {
                setSerialState(entityId, sku.id(), batchId, batch.serialCode(),
                        "MISSING", null, count.countDate(), count.reference());
            }
        }
        jdbc.update("UPDATE inventory_count SET status = 'POSTED' WHERE entity_id = ? AND id = ?",
                entityId, countId);
        documentHistory(entityId, "COUNT", countId, "DRAFT", "POSTED", actor, "Count posted");
        audit(actor, "Inventory count posted: " + count.reference());
        return movementId;
    }

    @Override
    @Transactional
    public void cancelCount(Actor actor, long entityId, long countId, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        InventoryCount count = count(actor, entityId, countId);
        if (!"DRAFT".equals(count.status())) {
            throw new IllegalArgumentException("Only a draft count can be cancelled.");
        }
        String note = required(reason, 240, "cancellation reason");
        jdbc.update("UPDATE inventory_count SET status = 'CANCELLED' WHERE entity_id = ? AND id = ?",
                entityId, countId);
        documentHistory(entityId, "COUNT", countId, "DRAFT", "CANCELLED", actor, note);
        audit(actor, "Inventory count cancelled: " + count.reference());
    }

    private record CountHeader(long id, long entityId, String reference, long binId, String binCode,
                               LocalDate date, String status) {}

    private record CountSnapshot(long skuId, long batchId, BigDecimal quantity,
                                 String skuCode, String productName, String unitCode) {}

    @Override
    @Transactional
    public long adjust(Actor actor, long entityId, String reference, long binId, long skuId,
                       BigDecimal signedQuantity, String unitCode, BigDecimal unitCost, LocalDate date,
                       String lotCode, LocalDate expiresOn, List<String> serialNumbers, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        bin(actor, entityId, binId, true);
        String ref = code(reference, "adjustment reference");
        LocalDate movementDate = requiredDate(date, "adjustment date");
        String note = required(reason, 240, "adjustment reason");
        CatalogSku sku = requireSku(actor, entityId, skuId, signedQuantity != null
                && signedQuantity.signum() > 0);
        if (signedQuantity == null || signedQuantity.signum() == 0) {
            throw new IllegalArgumentException("Adjustment quantity must be nonzero.");
        }
        BigDecimal absolute = convertQuantity(actor, entityId, sku, signedQuantity.abs(), unitCode);
        List<String> serials = normalizeSerials(serialNumbers);
        validateTracking(sku, lotCode, expiresOn, serials, signedQuantity.signum() > 0);
        if (sku.trackingPolicy() == TrackingPolicy.SERIAL
                && absolute.compareTo(BigDecimal.valueOf(serials.size())) != 0) {
            throw new IllegalArgumentException("Serialized adjustment quantity must match the supplied serial count.");
        }
        BigDecimal unitValue = signedQuantity.signum() > 0 ? nonnegativeCost(unitCost) : BigDecimal.ZERO;
        InventoryMovement prior = findMovement(entityId, "ADJUSTMENT", ref);
        if (prior != null) {
            verifyAdjustmentRetry(prior, entityId, binId, sku, absolute, signedQuantity.signum(),
                    unitValue, movementDate, optionalLotCode(lotCode), expiresOn, serials, note);
            return prior.id();
        }
        if (signedQuantity.signum() > 0 && sku.trackingPolicy() == TrackingPolicy.SERIAL) {
            for (String serial : serials) {
                List<SerialAdditionState> registered = jdbc.query("SELECT st.status, "
                                + "COALESCE((SELECT SUM(b.on_hand) FROM inventory_balance b WHERE b.entity_id = bt.entity_id "
                                + "AND b.sku_id = bt.sku_id AND b.batch_id = bt.id), 0) AS on_hand "
                                + "FROM inventory_batch bt LEFT JOIN inventory_serial_state st ON st.entity_id = bt.entity_id "
                                + "AND st.sku_id = bt.sku_id AND st.batch_id = bt.id "
                                + "WHERE bt.entity_id = ? AND bt.sku_id = ? AND bt.serial_code = ?",
                        (rs, row) -> new SerialAdditionState(rs.getString("status"), rs.getBigDecimal("on_hand")),
                        entityId, sku.id(), serial);
                if (!registered.isEmpty() && (!"MISSING".equals(registered.getFirst().status())
                        || registered.getFirst().onHand().signum() != 0)) {
                    throw new IllegalArgumentException("Serial already exists; use its bounded return or transfer workflow.");
                }
            }
        }
        ensureSkuSnapshot(entityId, sku);
        long movementId = createMovement(actor, entityId, ref, "ADJUSTMENT", ref, movementDate, note);
        int lineNumber = 0;
        if (signedQuantity.signum() > 0) {
            List<String> batches = sku.trackingPolicy() == TrackingPolicy.SERIAL
                    ? serials : List.of(batchCode(sku.trackingPolicy(), lotCode));
            BigDecimal qtyPerBatch = sku.trackingPolicy() == TrackingPolicy.SERIAL
                    ? BigDecimal.ONE : absolute;
            for (String code : batches) {
                String serialCode = sku.trackingPolicy() == TrackingPolicy.SERIAL ? code : null;
                long batchId = ensureBatch(entityId, sku, code, expiresOn, serialCode, unitValue);
                addBalance(entityId, binId, sku.id(), batchId, qtyPerBatch, BigDecimal.ZERO);
                createLayer(entityId, binId, sku.id(), batchId, movementId, lineNumber + 1,
                        qtyPerBatch, unitValue);
                insertMovementLine(entityId, movementId, ++lineNumber, sku, sku.unitCode(), null, binId,
                        batchId, code, serialCode, qtyPerBatch, unitValue,
                        money(qtyPerBatch.multiply(unitValue)), note, null, null);
                setSerialState(entityId, sku.id(), batchId, serialCode,
                        "AVAILABLE", binId, movementDate, ref);
            }
        } else {
            List<BatchAllocation> allocations = allocateAvailable(actor, entityId, sku, binId,
                    absolute, optionalLotCode(lotCode), serials, movementDate);
            for (BatchAllocation allocation : allocations) {
                CostResult cost = consumeBatch(entityId, binId, sku.id(), allocation.batchId(),
                        allocation.quantity(), false);
                BatchHeader batch = batch(entityId, sku.id(), allocation.batchId());
                insertMovementLine(entityId, movementId, ++lineNumber, sku, sku.unitCode(), binId, null,
                        batch.id(), batch.code(), batch.serialCode(), allocation.quantity(),
                        cost.unitCost(), cost.value(), note, null, null);
                setSerialState(entityId, sku.id(), batch.id(), batch.serialCode(),
                        "ISSUED", null, movementDate, ref);
            }
        }
        audit(actor, "Inventory stock adjusted: " + ref);
        return movementId;
    }

    @Override
    @Transactional
    public long receiveReturn(Actor actor, long entityId, String reference, long issueMovementId,
                              int issueLineNumber, long destinationBinId, BigDecimal quantity,
                              LocalDate date, boolean restockable, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = code(reference, "return reference");
        LocalDate returnDate = requiredDate(date, "return date");
        String note = required(reason, 240, "return reason");
        BigDecimal qty = positiveQuantity(quantity, "return quantity");
        lockIssueMovementLine(entityId, issueMovementId, issueLineNumber);
        ReturnSource source = returnSource(entityId, issueMovementId, issueLineNumber);
        requireReturnableSource(source);
        InventoryWipSourceResolution provenance = wipSourceResolution(entityId, issueMovementId, issueLineNumber);
        if (provenance.classification() != InventoryWipSourceClassification.VERIFIED_UNLINKED) {
            throw new IllegalArgumentException("Ordinary returns require a verified unlinked issue line.");
        }
        List<ReturnRetry> previous = jdbc.query("SELECT id, issue_movement_id, issue_line_number, quantity, restockable "
                        + "FROM inventory_return WHERE entity_id = ? AND reference = ?",
                (rs, row) -> new ReturnRetry(rs.getLong("id"), rs.getLong("issue_movement_id"),
                        rs.getInt("issue_line_number"), rs.getBigDecimal("quantity"), rs.getBoolean("restockable")),
                entityId, ref);
        if (!previous.isEmpty()) {
            ReturnRetry recorded = previous.getFirst();
            InventoryMovement prior = findMovement(entityId, "RETURN", Long.toString(recorded.id()));
            if (prior == null || prior.lines().size() != 1) {
                throw new IllegalStateException("Recorded return has no complete physical movement.");
            }
            InventoryMovementLine line = prior.lines().getFirst();
            if (recorded.issueMovementId() != issueMovementId || recorded.issueLineNumber() != issueLineNumber
                    || recorded.quantity().compareTo(qty) != 0 || recorded.restockable() != restockable
                    || !Objects.equals(line.toBinId(), destinationBinId) || !prior.movementDate().equals(returnDate)
                    || !line.memo().equals(note)) {
                throw new IllegalArgumentException("Return reference already belongs to a different request.");
            }
            return prior.id();
        }
        bin(actor, entityId, destinationBinId, true);
        if (returnDate.isBefore(source.issueDate())) {
            throw new IllegalArgumentException("Return date cannot precede the original issue.");
        }
        BigDecimal returnedBefore = jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM inventory_return "
                + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ? AND wip_linked = FALSE",
                BigDecimal.class, entityId, issueMovementId, issueLineNumber);
        if (qty.add(returnedBefore).compareTo(source.quantity()) > 0) {
            throw new IllegalArgumentException("Return quantity exceeds the unreturned issue quantity.");
        }
        if (source.serialCode() != null && qty.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("A serialized return must contain exactly one unit.");
        }
        long returnId;
        try {
            returnId = insertId("INSERT INTO inventory_return (entity_id, reference, issue_movement_id, "
                            + "issue_line_number, quantity, restockable, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, ref, issueMovementId, issueLineNumber, qty, restockable, actor.id());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Return reference already exists.", ex);
        }
        long movementId;
        try {
            movementId = createMovement(actor, entityId, ref, "RETURN", Long.toString(returnId), returnDate, note);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Return movement reference already exists.", ex);
        }
        CatalogSku sku = catalog.sku(actor, entityId, source.skuId());
        // Allocate cents cumulatively from the original extended value, including quantities
        // disposed as scrap. Independent unit-cost rounding could restore more than was issued.
        BigDecimal allocatedBefore = source.value().multiply(returnedBefore)
                .divide(source.quantity(), 2, RoundingMode.HALF_UP);
        BigDecimal allocatedAfter = source.value().multiply(returnedBefore.add(qty))
                .divide(source.quantity(), 2, RoundingMode.HALF_UP);
        BigDecimal value = restockable ? allocatedAfter.subtract(allocatedBefore)
                : BigDecimal.ZERO.setScale(2);
        if (restockable) {
            addBalance(entityId, destinationBinId, sku.id(), source.batchId(), qty, BigDecimal.ZERO);
            createLayerWithValue(entityId, destinationBinId, sku.id(), source.batchId(),
                    movementId, 1, qty, source.unitCost(), value);
        }
        insertMovementLine(entityId, movementId, 1, sku, source.unitCode(), null, destinationBinId,
                source.batchId(), source.batchCode(), source.serialCode(), qty,
                restockable ? source.unitCost() : BigDecimal.ZERO, value, note,
                issueMovementId, issueLineNumber);
        if (source.serialCode() != null) {
            setSerialState(entityId, sku.id(), source.batchId(), source.serialCode(),
                    restockable ? "AVAILABLE" : "SCRAPPED",
                    restockable ? destinationBinId : null, returnDate, ref);
        }
        audit(actor, "Inventory return recorded: " + ref);
        return movementId;
    }

    @Override
    @Transactional
    public InventorySupplierReturnResult issueSupplierReturn(Actor actor, long entityId, long supplierReturnId,
                                                               long inventoryReceiptId, int receiptLineNumber,
                                                               BigDecimal baseQuantity, List<String> serialNumbers,
                                                               LocalDate date, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        if (supplierReturnId < 1 || inventoryReceiptId < 1 || receiptLineNumber < 1) {
            throw new IllegalArgumentException("Supplier return and source receipt identifiers must be positive.");
        }
        BigDecimal quantity = positiveQuantity(baseQuantity, "supplier-return quantity");
        LocalDate returnedOn = requiredDate(date, "supplier-return date");
        String note = required(reason, 240, "supplier-return reason");
        List<String> serials = supplierReturnSerials(serialNumbers);
        SupplierReturnHeader prior = supplierReturnHeader(entityId, supplierReturnId);
        if (prior != null) {
            InventorySupplierReturnResult result = supplierReturnResult(entityId, prior);
            verifySupplierReturnRetry(prior, result, inventoryReceiptId, receiptLineNumber,
                    quantity, returnedOn, note, serials);
            return result;
        }

        InventoryReceipt receipt = receipt(actor, entityId, inventoryReceiptId);
        if (!"POSTED".equals(receipt.status())) {
            throw new IllegalArgumentException("Supplier return requires a posted Inventory receipt.");
        }
        if (returnedOn.isBefore(receipt.receiptDate())) {
            throw new IllegalArgumentException("Supplier-return date cannot precede the source receipt.");
        }
        InventoryReceiptLine sourceLine = receipt.lines().stream()
                .filter(line -> line.lineNumber() == receiptLineNumber).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Source receipt line not found."));
        List<SupplierReturnSourceLayer> sourceLayers = supplierReturnSourceLayers(
                entityId, inventoryReceiptId, receiptLineNumber);
        if (sourceLayers.isEmpty()) {
            throw new IllegalArgumentException("Source receipt line has no verified FIFO-layer lineage.");
        }
        InventoryMovement sourceMovement = findMovement(entityId, "RECEIPT", Long.toString(inventoryReceiptId));
        if (sourceMovement == null) {
            throw new IllegalStateException("Posted Inventory receipt has no source movement.");
        }
        validateSupplierReturnSourceLayers(receipt, sourceLine, sourceMovement, sourceLayers);
        List<SupplierReturnSourceLayer> selectedLayers = selectSupplierReturnLayers(
                sourceLine, quantity, serials, sourceLayers);
        bin(actor, entityId, receipt.binId(), true);
        for (SupplierReturnSourceLayer layer : selectedLayers) {
            BigDecimal layerQuantity = sourceLine.serialNumbers().isEmpty() ? quantity : BigDecimal.ONE;
            if (layer.binId() != receipt.binId() || layer.quantityRemaining().compareTo(layerQuantity) < 0) {
                throw new IllegalArgumentException("Requested quantity is no longer available on its original FIFO layer.");
            }
            validateSupplierReturnLayerAvailability(entityId, layer, layerQuantity);
        }

        String reference = "SUPRET-" + supplierReturnId;
        long movementId;
        try {
            movementId = createMovement(actor, entityId, reference, "SUPPLIER_RETURN",
                    Long.toString(supplierReturnId), returnedOn, note);
        } catch (DuplicateKeyException ex) {
            throw new IllegalStateException("Supplier-return movement exists without its source record.", ex);
        }
        jdbc.update("INSERT INTO inventory_supplier_return (entity_id, supplier_return_id, inventory_receipt_id, "
                        + "receipt_line_number, movement_id, quantity, returned_on, reason, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, supplierReturnId, inventoryReceiptId, receiptLineNumber, movementId,
                quantity, returnedOn, note, actor.id());
        CatalogSku sku = catalog.sku(actor, entityId, sourceLine.skuId());
        int movementLineNumber = 0;
        for (SupplierReturnSourceLayer layer : selectedLayers) {
            BigDecimal layerQuantity = sourceLine.serialNumbers().isEmpty() ? quantity : BigDecimal.ONE;
            CostResult cost = consumeSupplierReturnLayer(entityId, layer, layerQuantity);
            int currentMovementLine = ++movementLineNumber;
            insertMovementLine(entityId, movementId, currentMovementLine, sku, sourceLine.unitCode(),
                    layer.binId(), null, layer.batchId(), layer.batchCode(), layer.serialCode(),
                    layerQuantity, cost.unitCost(), cost.value(), note, null, null);
            setSerialState(entityId, sku.id(), layer.batchId(), layer.serialCode(), "ISSUED", null,
                    returnedOn, reference);
            jdbc.update("INSERT INTO inventory_supplier_return_allocation (entity_id, supplier_return_id, "
                            + "movement_id, movement_line_number, source_layer_id, quantity, unit_cost, "
                            + "extended_cost) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, supplierReturnId, movementId, currentMovementLine,
                    layer.id(), layerQuantity, cost.unitCost(), cost.value());
        }
        audit(actor, "Supplier stock issued from original receipt layer: " + reference);
        return supplierReturnResult(entityId, new SupplierReturnHeader(supplierReturnId, inventoryReceiptId,
                receiptLineNumber, movementId, quantity, returnedOn, note));
    }

    @Override
    @Transactional
    public void establishWipSourceLink(Actor actor, long entityId, long issueMovementId, int issueLineNumber) {
        authorizeWrite(actor, entityId);
        if (issueMovementId < 1 || issueLineNumber < 1) {
            throw new IllegalArgumentException("A positive issue movement and line number are required.");
        }
        lockEntity(entityId);
        lockIssueMovementLine(entityId, issueMovementId, issueLineNumber);
        ReturnSource source = returnSource(entityId, issueMovementId, issueLineNumber);
        requireReturnableSource(source);
        InventoryWipSourceResolution current = wipSourceResolution(entityId, issueMovementId,
                issueLineNumber, true);
        int existingReturns = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_return WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ? AND wip_linked = FALSE",
                Integer.class, entityId, issueMovementId, issueLineNumber);
        if (existingReturns > 0) {
            throw new IllegalArgumentException("An issue line with a committed ordinary return cannot be linked to WIP.");
        }
        if (wipSourceVerifier == null) {
            throw new IllegalStateException("Inventory WIP source verifier is not configured.");
        }
        InventoryWipSourceResolution resolved;
        try {
            resolved = wipSourceVerifier.resolveWipSourceLink(actor, entityId, issueMovementId, issueLineNumber);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Inventory WIP source verification failed.", ex);
        }
        if (resolved == null) {
            throw new IllegalStateException("Inventory WIP source verifier returned no evidence.");
        }
        if (resolved.classification() != InventoryWipSourceClassification.LINKED) {
            throw new IllegalArgumentException("Workflow did not verify a linked WIP source for this issue line.");
        }
        if (current.classification() == InventoryWipSourceClassification.LINKED) {
            if (current.equals(resolved)) {
                return;
            }
            throw new IllegalArgumentException("Issue line already has a different WIP source link.");
        }
        int changed = jdbc.update("UPDATE inventory_wip_disposition_state SET source_classification = 'LINKED', "
                        + "work_order_id = ?, production_run_id = ?, material_line_number = ?, workflow_event_id = ?, "
                        + "updated_by = ?, updated_at = CURRENT_TIMESTAMP WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ?",
                resolved.workOrderId(), resolved.productionRunId(), resolved.materialLineNumber(),
                resolved.workflowEventId(), actor.id(), entityId, issueMovementId, issueLineNumber);
        if (changed == 0) {
            jdbc.update("INSERT INTO inventory_wip_disposition_state (entity_id, issue_movement_id, "
                            + "issue_line_number, source_classification, work_order_id, production_run_id, "
                            + "material_line_number, workflow_event_id, created_by, updated_by) "
                            + "VALUES (?, ?, ?, 'LINKED', ?, ?, ?, ?, ?, ?)",
                    entityId, issueMovementId, issueLineNumber, resolved.workOrderId(), resolved.productionRunId(),
                    resolved.materialLineNumber(), resolved.workflowEventId(), actor.id(), actor.id());
        } else if (changed != 1) {
            throw new IllegalStateException("WIP source state changed unexpectedly while linking the issue line.");
        }
        audit(actor, "Inventory WIP source link established: " + issueMovementId + ":" + issueLineNumber);
    }

    @Override
    @Transactional
    public InventoryWipDispositionEvent recordWipProductionDisposition(Actor actor, long entityId,
                                                                        long workflowEventId,
                                                                        long issueMovementId,
                                                                        int issueLineNumber,
                                                                        BigDecimal baseQuantity,
                                                                        String requestHash) {
        authorizeWrite(actor, entityId);
        requirePositiveWipIdentity(workflowEventId, issueMovementId, issueLineNumber);
        BigDecimal quantity = positiveQuantity(baseQuantity, "production disposition quantity");
        String hash = required(requestHash, 128, "Workflow request hash");
        lockEntity(entityId);
        lockIssueMovementLine(entityId, issueMovementId, issueLineNumber);
        ReturnSource source = returnSource(entityId, issueMovementId, issueLineNumber);
        requireReturnableSource(source);
        if ("SERIAL".equals(source.trackingPolicy()) && quantity.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("A serialized production disposition must allocate exactly one unit.");
        }
        WipDispositionState state = wipDispositionState(entityId, issueMovementId, issueLineNumber, true);
        requireLinkedWipSource(state);
        verifyWipDisposition(actor, entityId, workflowEventId, issueMovementId, issueLineNumber,
                InventoryWipDispositionKind.PRODUCTION, hash);
        InventoryWipDispositionEvent previous = findWipDispositionEvent(entityId, issueMovementId,
                issueLineNumber, workflowEventId);
        if (previous != null) {
            return exactWipDispositionReplay(previous, InventoryWipDispositionKind.PRODUCTION,
                    quantity, hash, InventoryWipDispositionOutcome.ALLOCATED);
        }

        WipAllocation allocation = allocateWipSourceCost(source, state, quantity);
        return saveWipDisposition(actor, entityId, issueMovementId, issueLineNumber, workflowEventId,
                InventoryWipDispositionKind.PRODUCTION, quantity, hash, allocation,
                InventoryWipDispositionOutcome.ALLOCATED, null);
    }

    @Override
    @Transactional
    public InventoryWipDispositionEvent receiveWipLinkedReturn(Actor actor, long entityId, String reference,
                                                                long workflowEventId, long issueMovementId,
                                                                int issueLineNumber, long destinationBinId,
                                                                BigDecimal baseQuantity, LocalDate date,
                                                                boolean restockable, String reason,
                                                                String requestHash) {
        authorizeWrite(actor, entityId);
        requirePositiveWipIdentity(workflowEventId, issueMovementId, issueLineNumber);
        if (destinationBinId < 1) {
            throw new IllegalArgumentException("A positive destination bin is required.");
        }
        String ref = code(reference, "return reference");
        LocalDate returnDate = requiredDate(date, "return date");
        String note = required(reason, 240, "return reason");
        BigDecimal quantity = positiveQuantity(baseQuantity, "return quantity");
        String hash = required(requestHash, 128, "Workflow request hash");
        lockEntity(entityId);
        lockIssueMovementLine(entityId, issueMovementId, issueLineNumber);
        ReturnSource source = returnSource(entityId, issueMovementId, issueLineNumber);
        requireReturnableSource(source);
        WipDispositionState state = wipDispositionState(entityId, issueMovementId, issueLineNumber, true);
        requireLinkedWipSource(state);
        verifyWipDisposition(actor, entityId, workflowEventId, issueMovementId, issueLineNumber,
                InventoryWipDispositionKind.RETURN, hash);
        InventoryWipDispositionOutcome outcome = restockable
                ? InventoryWipDispositionOutcome.RESTOCKED : InventoryWipDispositionOutcome.SCRAPPED;
        InventoryWipDispositionEvent previous = findWipDispositionEvent(entityId, issueMovementId,
                issueLineNumber, workflowEventId);
        if (previous != null) {
            return exactWipDispositionReplay(previous, InventoryWipDispositionKind.RETURN,
                    quantity, hash, outcome);
        }
        if (returnDate.isBefore(source.issueDate())) {
            throw new IllegalArgumentException("Return date cannot precede the original issue.");
        }
        bin(actor, entityId, destinationBinId, true);
        if (source.serialCode() != null && quantity.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("A serialized return must contain exactly one unit.");
        }
        WipAllocation allocation = allocateWipSourceCost(source, state, quantity);
        long returnId;
        try {
            returnId = insertId("INSERT INTO inventory_return (entity_id, reference, issue_movement_id, "
                            + "issue_line_number, quantity, restockable, wip_linked, created_by) "
                            + "VALUES (?, ?, ?, ?, ?, ?, TRUE, ?)",
                    entityId, ref, issueMovementId, issueLineNumber, quantity, restockable, actor.id());
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Return reference already exists.", ex);
        }
        long movementId;
        try {
            movementId = createMovement(actor, entityId, ref, "RETURN", Long.toString(returnId), returnDate, note);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Return movement reference already exists.", ex);
        }
        CatalogSku sku = catalog.sku(actor, entityId, source.skuId());
        BigDecimal physicalValue = restockable ? allocation.eventCost() : BigDecimal.ZERO.setScale(2);
        if (restockable) {
            addBalance(entityId, destinationBinId, sku.id(), source.batchId(), quantity, BigDecimal.ZERO);
            createLayerWithValue(entityId, destinationBinId, sku.id(), source.batchId(),
                    movementId, 1, quantity, source.unitCost(), physicalValue);
        }
        insertMovementLine(entityId, movementId, 1, sku, source.unitCode(), null, destinationBinId,
                source.batchId(), source.batchCode(), source.serialCode(), quantity,
                restockable ? source.unitCost() : BigDecimal.ZERO, physicalValue, note,
                issueMovementId, issueLineNumber);
        if (source.serialCode() != null) {
            setSerialState(entityId, sku.id(), source.batchId(), source.serialCode(),
                    restockable ? "AVAILABLE" : "SCRAPPED",
                    restockable ? destinationBinId : null, returnDate, ref);
        }
        return saveWipDisposition(actor, entityId, issueMovementId, issueLineNumber, workflowEventId,
                InventoryWipDispositionKind.RETURN, quantity, hash, allocation, outcome, movementId);
    }

    @Override
    @Transactional
    public List<InventoryWipDispositionEvent> lockWipDispositionSourceLine(Actor actor, long entityId,
                                                                            long issueMovementId,
                                                                            int issueLineNumber) {
        authorizeRead(actor, entityId);
        lockEntity(entityId);
        lockIssueMovementLine(entityId, issueMovementId, issueLineNumber);
        WipDispositionState state = wipDispositionState(entityId, issueMovementId, issueLineNumber, true);
        requireLinkedWipSource(state);
        return jdbc.query("SELECT * FROM inventory_wip_disposition_event WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ? ORDER BY sequence_number",
                WIP_DISPOSITION_EVENT_ROW, entityId, issueMovementId, issueLineNumber);
    }

    @Override
    public InventoryWipDispositionEvent wipDispositionEvent(Actor actor, long entityId, long workflowEventId,
                                                              long issueMovementId, int issueLineNumber) {
        authorizeRead(actor, entityId);
        requirePositiveWipIdentity(workflowEventId, issueMovementId, issueLineNumber);
        InventoryWipDispositionEvent event = findWipDispositionEvent(entityId, issueMovementId,
                issueLineNumber, workflowEventId);
        if (event == null) {
            throw new IllegalArgumentException("WIP disposition event not found for this entity and source line.");
        }
        return event;
    }

    /** Historical physical return key; date/bin/reason are immutable movement snapshots. */
    private record ReturnRetry(long id, long issueMovementId, int issueLineNumber, BigDecimal quantity,
                               boolean restockable) {}

    /** Registered serial state and total physical stock used to validate a found-serial adjustment. */
    private record SerialAdditionState(String status, BigDecimal onHand) {}

    private record ReturnSource(long skuId, String skuCode, String productName, String unitCode, long batchId,
                                String batchCode, String serialCode, BigDecimal quantity, BigDecimal unitCost,
                                BigDecimal value, String sourceType, LocalDate issueDate, String trackingPolicy,
                                LocalDate expiresOn) {}

    /** Locked shared source-line totals used to serialize production and WIP-return allocations. */
    private record WipDispositionState(InventoryWipSourceResolution source, BigDecimal cumulativeQuantity,
                                       BigDecimal cumulativeSourceCost) {}

    /** Cumulative source values calculated for the next immutable WIP disposition event. */
    private record WipAllocation(BigDecimal cumulativeQuantity, BigDecimal cumulativeSourceCost,
                                 BigDecimal eventCost) {}

    private void lockIssueMovementLine(long entityId, long issueMovementId, int issueLineNumber) {
        if (issueMovementId < 1 || issueLineNumber < 1) {
            throw new IllegalArgumentException("A positive issue movement and line number are required.");
        }
        List<Long> lines = jdbc.query("SELECT movement_id FROM inventory_movement_line WHERE entity_id = ? "
                        + "AND movement_id = ? AND line_number = ? FOR UPDATE",
                (rs, row) -> rs.getLong(1), entityId, issueMovementId, issueLineNumber);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("Issue line not found in this entity.");
        }
    }

    private ReturnSource returnSource(long entityId, long issueMovementId, int issueLineNumber) {
        return jdbc.query("SELECT l.*, m.source_type, m.movement_date, s.tracking_policy, b.expires_on "
                        + "FROM inventory_movement_line l JOIN inventory_movement m "
                        + "ON m.entity_id = l.entity_id AND m.id = l.movement_id "
                        + "JOIN inventory_batch b ON b.entity_id = l.entity_id AND b.sku_id = l.sku_id "
                        + "AND b.id = l.batch_id JOIN inventory_sku_snapshot s "
                        + "ON s.entity_id = l.entity_id AND s.sku_id = l.sku_id "
                        + "WHERE l.entity_id = ? AND l.movement_id = ? AND l.line_number = ?",
                (rs, row) -> new ReturnSource(rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("unit_code"), rs.getLong("batch_id"),
                        rs.getString("batch_code"), rs.getString("serial_code"), rs.getBigDecimal("quantity"),
                        rs.getBigDecimal("unit_cost"), rs.getBigDecimal("extended_cost"),
                        rs.getString("source_type"), rs.getDate("movement_date").toLocalDate(),
                        rs.getString("tracking_policy"), rs.getDate("expires_on") == null
                                ? null : rs.getDate("expires_on").toLocalDate()),
                entityId, issueMovementId, issueLineNumber).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Issue line not found in this entity."));
    }

    private static void requireReturnableSource(ReturnSource source) {
        if (!"ISSUE".equals(source.sourceType()) && !"RESERVATION".equals(source.sourceType())) {
            throw new IllegalArgumentException("Returns must reference an earlier issued movement.");
        }
    }

    private InventoryWipSourceResolution wipSourceResolution(long entityId, long issueMovementId,
                                                              int issueLineNumber) {
        return wipSourceResolution(entityId, issueMovementId, issueLineNumber, false);
    }

    private InventoryWipSourceResolution wipSourceResolution(long entityId, long issueMovementId,
                                                              int issueLineNumber, boolean lock) {
        String lockClause = lock ? " FOR UPDATE" : "";
        return jdbc.query("SELECT source_classification, work_order_id, production_run_id, material_line_number, "
                        + "workflow_event_id FROM inventory_wip_disposition_state WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ?" + lockClause,
                (rs, row) -> new InventoryWipSourceResolution(
                        InventoryWipSourceClassification.valueOf(rs.getString("source_classification")),
                        rs.getObject("work_order_id", Long.class), rs.getObject("production_run_id", Long.class),
                        rs.getObject("material_line_number", Integer.class),
                        rs.getObject("workflow_event_id", Long.class)),
                entityId, issueMovementId, issueLineNumber).stream().findFirst()
                .orElseGet(() -> new InventoryWipSourceResolution(
                        InventoryWipSourceClassification.UNKNOWN, null, null, null, null));
    }

    private WipDispositionState wipDispositionState(long entityId, long issueMovementId,
                                                     int issueLineNumber, boolean lock) {
        String lockClause = lock ? " FOR UPDATE" : "";
        return jdbc.query("SELECT source_classification, work_order_id, production_run_id, material_line_number, "
                        + "workflow_event_id, cumulative_quantity, cumulative_source_cost "
                        + "FROM inventory_wip_disposition_state WHERE entity_id = ? AND issue_movement_id = ? "
                        + "AND issue_line_number = ?" + lockClause,
                (rs, row) -> new WipDispositionState(new InventoryWipSourceResolution(
                        InventoryWipSourceClassification.valueOf(rs.getString("source_classification")),
                        rs.getObject("work_order_id", Long.class), rs.getObject("production_run_id", Long.class),
                        rs.getObject("material_line_number", Integer.class),
                        rs.getObject("workflow_event_id", Long.class)), rs.getBigDecimal("cumulative_quantity"),
                        rs.getBigDecimal("cumulative_source_cost")),
                entityId, issueMovementId, issueLineNumber).stream().findFirst()
                .orElseGet(() -> new WipDispositionState(
                        new InventoryWipSourceResolution(InventoryWipSourceClassification.UNKNOWN,
                                null, null, null, null), BigDecimal.ZERO.setScale(6), BigDecimal.ZERO.setScale(2)));
    }

    private static void requireLinkedWipSource(WipDispositionState state) {
        if (state.source().classification() != InventoryWipSourceClassification.LINKED) {
            throw new IllegalArgumentException("WIP disposition requires a verified linked issue line.");
        }
    }

    private void verifyWipDisposition(Actor actor, long entityId, long workflowEventId,
                                      long issueMovementId, int issueLineNumber,
                                      InventoryWipDispositionKind kind, String requestHash) {
        if (wipSourceVerifier == null) {
            throw new IllegalStateException("Inventory WIP disposition verifier is not configured.");
        }
        InventoryWipDispositionAuthorization authorization;
        try {
            authorization = wipSourceVerifier.authorizeWipDisposition(actor, entityId, workflowEventId,
                    issueMovementId, issueLineNumber, kind.name(), requestHash);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Inventory WIP disposition verification failed.", ex);
        }
        if (authorization == null) {
            throw new IllegalStateException("Inventory WIP disposition verifier returned no evidence.");
        }
        if (authorization.classification() != InventoryWipSourceClassification.LINKED
                || authorization.workflowEventId() != workflowEventId
                || authorization.issueMovementId() != issueMovementId
                || authorization.issueLineNumber() != issueLineNumber
                || !authorization.kind().equals(kind.name())
                || !authorization.requestHash().equals(requestHash)) {
            throw new IllegalArgumentException("Workflow did not authorize this WIP disposition event.");
        }
    }

    private InventoryWipDispositionEvent findWipDispositionEvent(long entityId, long issueMovementId,
                                                                   int issueLineNumber, long workflowEventId) {
        return jdbc.query("SELECT * FROM inventory_wip_disposition_event WHERE entity_id = ? "
                        + "AND issue_movement_id = ? AND issue_line_number = ? AND workflow_event_id = ?",
                WIP_DISPOSITION_EVENT_ROW, entityId, issueMovementId, issueLineNumber, workflowEventId)
                .stream().findFirst().orElse(null);
    }

    private static InventoryWipDispositionEvent exactWipDispositionReplay(
            InventoryWipDispositionEvent previous, InventoryWipDispositionKind kind,
            BigDecimal quantity, String requestHash, InventoryWipDispositionOutcome outcome) {
        if (previous.kind() == kind && previous.quantity().compareTo(quantity) == 0
                && previous.requestHash().equals(requestHash) && previous.outcome() == outcome) {
            return previous;
        }
        throw new IllegalArgumentException("Workflow event already belongs to a different WIP disposition request.");
    }

    private static WipAllocation allocateWipSourceCost(ReturnSource source, WipDispositionState state,
                                                        BigDecimal quantity) {
        if (source.quantity() == null || source.quantity().signum() <= 0) {
            throw new IllegalStateException("WIP source line has no captured base quantity.");
        }
        if (source.value() == null || source.value().signum() < 0) {
            throw new IllegalStateException("WIP source line has no valid captured source cost.");
        }
        BigDecimal quantityBefore = state.cumulativeQuantity();
        BigDecimal sourceCostBefore = state.cumulativeSourceCost();
        if (quantityBefore == null || sourceCostBefore == null || quantityBefore.signum() < 0
                || quantityBefore.compareTo(source.quantity()) > 0) {
            throw new IllegalStateException("WIP disposition state has invalid cumulative totals.");
        }
        BigDecimal expectedCostBefore = money(source.value().multiply(quantityBefore)
                .divide(source.quantity(), 2, RoundingMode.HALF_UP));
        if (expectedCostBefore.compareTo(sourceCostBefore) != 0) {
            throw new IllegalStateException("WIP disposition quantity and source-cost totals are inconsistent.");
        }
        BigDecimal quantityAfter = nonnegativeQuantity(quantityBefore.add(quantity), "cumulative WIP quantity");
        if (quantityAfter.compareTo(source.quantity()) > 0) {
            throw new IllegalArgumentException("Disposition quantity exceeds the remaining WIP source quantity.");
        }
        BigDecimal sourceCostAfter = money(source.value().multiply(quantityAfter)
                .divide(source.quantity(), 2, RoundingMode.HALF_UP));
        BigDecimal eventCost = money(sourceCostAfter.subtract(expectedCostBefore));
        if (eventCost.signum() < 0) {
            throw new IllegalStateException("WIP disposition source-cost increment cannot be negative.");
        }
        return new WipAllocation(quantityAfter, sourceCostAfter, eventCost);
    }

    private InventoryWipDispositionEvent saveWipDisposition(Actor actor, long entityId,
                                                              long issueMovementId, int issueLineNumber,
                                                              long workflowEventId,
                                                              InventoryWipDispositionKind kind,
                                                              BigDecimal quantity, String requestHash,
                                                              WipAllocation allocation,
                                                              InventoryWipDispositionOutcome outcome,
                                                              Long movementId) {
        Integer sequence = jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number), 0) + 1 "
                        + "FROM inventory_wip_disposition_event WHERE entity_id = ? AND issue_movement_id = ? "
                        + "AND issue_line_number = ?",
                Integer.class, entityId, issueMovementId, issueLineNumber);
        if (sequence == null || sequence < 1) {
            throw new IllegalStateException("Inventory could not assign a WIP disposition sequence.");
        }
        jdbc.update("INSERT INTO inventory_wip_disposition_event (entity_id, issue_movement_id, issue_line_number, "
                        + "sequence_number, workflow_event_id, kind, request_hash, quantity, allocated_source_cost, "
                        + "cumulative_quantity, cumulative_source_cost, outcome, movement_id, actor_id) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, issueMovementId, issueLineNumber, sequence, workflowEventId, kind.name(), requestHash,
                quantity, allocation.eventCost(), allocation.cumulativeQuantity(),
                allocation.cumulativeSourceCost(), outcome.name(), movementId, actor.id());
        int changed = jdbc.update("UPDATE inventory_wip_disposition_state SET cumulative_quantity = ?, "
                        + "cumulative_source_cost = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP "
                        + "WHERE entity_id = ? AND issue_movement_id = ? AND issue_line_number = ? "
                        + "AND source_classification = 'LINKED'",
                allocation.cumulativeQuantity(), allocation.cumulativeSourceCost(), actor.id(), entityId,
                issueMovementId, issueLineNumber);
        if (changed != 1) {
            throw new IllegalStateException("Inventory WIP disposition state changed unexpectedly.");
        }
        audit(actor, "Inventory WIP " + kind.name().toLowerCase(Locale.ROOT)
                + " disposition recorded: " + workflowEventId);
        InventoryWipDispositionEvent saved = findWipDispositionEvent(entityId, issueMovementId,
                issueLineNumber, workflowEventId);
        if (saved == null) {
            throw new IllegalStateException("Inventory could not reload its saved WIP disposition event.");
        }
        return saved;
    }

    private static void requirePositiveWipIdentity(long workflowEventId, long issueMovementId,
                                                   int issueLineNumber) {
        if (workflowEventId < 1 || issueMovementId < 1 || issueLineNumber < 1) {
            throw new IllegalArgumentException("Positive Workflow event, issue movement and line identifiers are required.");
        }
    }

    private void recordVerifiedUnlinkedWipSource(long entityId, long issueMovementId, int issueLineNumber,
                                                  Actor actor) {
        jdbc.update("INSERT INTO inventory_wip_disposition_state (entity_id, issue_movement_id, issue_line_number, "
                        + "source_classification, created_by, updated_by) "
                        + "VALUES (?, ?, ?, 'VERIFIED_UNLINKED', ?, ?)",
                entityId, issueMovementId, issueLineNumber, actor.id(), actor.id());
    }

    @Override
    @Transactional
    public InventoryQualityHold placeQualityHold(Actor actor, long entityId, String holdReference,
                                                 long skuId, long binId, String batchCode,
                                                 BigDecimal quantity, String unitCode,
                                                 String sourceReference, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = required(holdReference, 40, "hold reference");
        String source = required(sourceReference, 80, "source reference");
        String why = required(reason, 240, "hold reason");
        CatalogSku sku = requireSku(actor, entityId, skuId, false);
        BigDecimal baseQuantity = convertQuantity(actor, entityId, sku, quantity, unitCode);
        String batchCodeValue = holdBatchCode(sku, batchCode);
        if (sku.trackingPolicy() == TrackingPolicy.SERIAL && baseQuantity.compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("A serial hold must be exactly one base unit.");
        }
        Long existingId = jdbc.query("SELECT id FROM inventory_quality_hold WHERE entity_id = ? AND hold_reference = ?",
                (rs, row) -> rs.getLong(1), entityId, ref).stream().findFirst().orElse(null);
        if (existingId != null) {
            HoldRow existing = holdRow(entityId, existingId);
            if (existing.skuId() == skuId && existing.binId() == binId
                    && existing.batchCode().equals(batchCodeValue)
                    && existing.originalQuantity().compareTo(baseQuantity) == 0
                    && existing.sourceReference().equals(source) && existing.reason().equals(why)) {
                return qualityHold(actor, entityId, existingId);
            }
            throw new IllegalArgumentException("Hold reference already belongs to another request.");
        }
        long batchId = batchId(entityId, skuId, batchCodeValue);
        Integer sourceUse = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_quality_hold WHERE entity_id = ? "
                        + "AND bin_id = ? AND sku_id = ? AND batch_id = ? AND source_reference = ?",
                Integer.class, entityId, binId, skuId, batchId, source);
        if (sourceUse != null && sourceUse > 0) {
            throw new IllegalArgumentException("Source reference already holds this stock under another hold reference.");
        }
        BalanceState balance = jdbc.query("SELECT on_hand, reserved, quality_held FROM inventory_balance "
                        + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ? AND batch_id = ? FOR UPDATE",
                (rs, row) -> new BalanceState(rs.getBigDecimal("on_hand"), rs.getBigDecimal("reserved"),
                        rs.getBigDecimal("quality_held")), entityId, binId, skuId, batchId)
                .stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No stock balance exists in this bin for the selected batch."));
        if (balance.onHand().subtract(balance.reserved()).subtract(balance.held()).compareTo(baseQuantity) < 0) {
            throw new IllegalArgumentException("Insufficient unreserved, unheld stock to hold " + baseQuantity.toPlainString()
                    + " " + sku.unitCode() + " of " + sku.sku() + ".");
        }
        long holdId = insertId("INSERT INTO inventory_quality_hold (entity_id, hold_reference, bin_id, sku_id, "
                        + "batch_id, original_quantity, source_reference, reason, created_by) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, ref, binId, skuId, batchId, baseQuantity, source, why, actor.id());
        jdbc.update("UPDATE inventory_balance SET quality_held = quality_held + ? WHERE entity_id = ? "
                        + "AND bin_id = ? AND sku_id = ? AND batch_id = ?",
                baseQuantity, entityId, binId, skuId, batchId);
        insertHoldEvent(entityId, holdId, 1, "HOLD", ref, baseQuantity, source, why, actor);
        ensureSkuSnapshot(entityId, sku);
        audit(actor, "Inventory quality hold placed: " + ref);
        return qualityHold(actor, entityId, holdId);
    }

    @Override
    @Transactional
    public InventoryQualityHold releaseQualityHold(Actor actor, long entityId, long holdId,
                                                   String releaseReference, BigDecimal quantity,
                                                   String unitCode, String sourceReference, String reason) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        String ref = required(releaseReference, 40, "release reference");
        String source = required(sourceReference, 80, "source reference");
        String why = required(reason, 240, "release reason");
        HoldRow hold = holdRow(entityId, holdId);
        CatalogSku sku = requireSku(actor, entityId, hold.skuId(), false);
        BigDecimal baseQuantity = convertQuantity(actor, entityId, sku, quantity, unitCode);
        InventoryQualityHoldEvent prior = holdEvents(entityId, holdId).stream()
                .filter(event -> "RELEASE".equals(event.eventType()) && event.reference().equals(ref))
                .findFirst().orElse(null);
        if (prior != null) {
            if (prior.quantity().compareTo(baseQuantity) == 0 && prior.sourceReference().equals(source)
                    && prior.reason().equals(why)) {
                return qualityHold(actor, entityId, holdId);
            }
            throw new IllegalArgumentException("Release reference already belongs to another request.");
        }
        BigDecimal remaining = hold.originalQuantity().subtract(hold.releasedQuantity());
        if (baseQuantity.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("Release exceeds the remaining held quantity of "
                    + remaining.toPlainString() + " " + sku.unitCode() + ".");
        }
        int changed = jdbc.update("UPDATE inventory_balance SET quality_held = quality_held - ? WHERE entity_id = ? "
                        + "AND bin_id = ? AND sku_id = ? AND batch_id = ? AND quality_held >= ?",
                baseQuantity, entityId, hold.binId(), hold.skuId(), hold.batchId(), baseQuantity);
        if (changed != 1) {
            throw new IllegalStateException("Held balance is inconsistent with the hold history.");
        }
        BigDecimal released = hold.releasedQuantity().add(baseQuantity);
        jdbc.update("UPDATE inventory_quality_hold SET released_quantity = ?, status = ? WHERE entity_id = ? AND id = ?",
                released, released.compareTo(hold.originalQuantity()) == 0 ? "RELEASED" : "PARTIAL",
                entityId, holdId);
        insertHoldEvent(entityId, holdId, holdEvents(entityId, holdId).size() + 1, "RELEASE", ref,
                baseQuantity, source, why, actor);
        audit(actor, "Inventory quality hold released: " + hold.holdReference() + " / " + ref);
        return qualityHold(actor, entityId, holdId);
    }

    @Override
    public InventoryQualityHold qualityHold(Actor actor, long entityId, long holdId) {
        authorizeRead(actor, entityId);
        HoldRow row = holdRow(entityId, holdId);
        CatalogSku sku = catalog.sku(actor, entityId, row.skuId());
        String binCode = jdbc.queryForObject("SELECT code FROM inventory_bin WHERE entity_id = ? AND id = ?",
                String.class, entityId, row.binId());
        return new InventoryQualityHold(row.id(), entityId, row.holdReference(), row.skuId(), sku.sku(),
                row.binId(), binCode, row.batchCode(), sku.unitCode(), row.originalQuantity(),
                row.releasedQuantity(), row.originalQuantity().subtract(row.releasedQuantity()),
                row.status(), row.sourceReference(), row.reason(), holdEvents(entityId, holdId));
    }

    private HoldRow holdRow(long entityId, long holdId) {
        return jdbc.query("SELECT h.*, bt.batch_code FROM inventory_quality_hold h JOIN inventory_batch bt "
                        + "ON bt.entity_id = h.entity_id AND bt.sku_id = h.sku_id AND bt.id = h.batch_id "
                        + "WHERE h.entity_id = ? AND h.id = ?",
                (rs, row) -> new HoldRow(rs.getLong("id"), rs.getString("hold_reference"), rs.getLong("bin_id"),
                        rs.getLong("sku_id"), rs.getLong("batch_id"), rs.getString("batch_code"),
                        rs.getBigDecimal("original_quantity"), rs.getBigDecimal("released_quantity"),
                        rs.getString("status"), rs.getString("source_reference"), rs.getString("reason")),
                entityId, holdId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Quality hold not found in this entity."));
    }

    private List<InventoryQualityHoldEvent> holdEvents(long entityId, long holdId) {
        return jdbc.query("SELECT * FROM inventory_quality_hold_event WHERE entity_id = ? AND hold_id = ? "
                        + "ORDER BY revision",
                (rs, row) -> new InventoryQualityHoldEvent(rs.getInt("revision"), rs.getString("event_type"),
                        rs.getString("reference"), rs.getBigDecimal("quantity"), rs.getString("source_reference"),
                        rs.getString("reason"), rs.getString("actor"), rs.getTimestamp("event_at").toInstant()),
                entityId, holdId);
    }

    private void insertHoldEvent(long entityId, long holdId, int revision, String type, String reference,
                                 BigDecimal quantity, String source, String reason, Actor actor) {
        jdbc.update("INSERT INTO inventory_quality_hold_event (entity_id, hold_id, revision, event_type, "
                        + "reference, quantity, source_reference, reason, actor) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, holdId, revision, type, reference, quantity, source, reason, actor.id());
    }

    /** Maps the caller's batch selector to the stored batch code for the SKU's tracking policy. */
    private static String holdBatchCode(CatalogSku sku, String batchCode) {
        return switch (sku.trackingPolicy()) {
            case BULK -> {
                if (!BULK_BATCH.equals(batchCode)) {
                    throw new IllegalArgumentException("Bulk stock is held with batch code " + BULK_BATCH + ".");
                }
                yield BULK_BATCH;
            }
            case LOT -> requiredLotCode(batchCode);
            case SERIAL -> serial(batchCode);
        };
    }

    private record HoldRow(long id, String holdReference, long binId, long skuId, long batchId,
                           String batchCode, BigDecimal originalQuantity, BigDecimal releasedQuantity,
                           String status, String sourceReference, String reason) {}

    @Override
    @Transactional
    public void setReorderPoint(Actor actor, long entityId, long binId, long skuId, BigDecimal threshold) {
        authorizeWrite(actor, entityId);
        lockEntity(entityId);
        bin(actor, entityId, binId, false);
        CatalogSku sku = requireSku(actor, entityId, skuId, false);
        if (threshold == null) {
            jdbc.update("DELETE FROM inventory_reorder_point WHERE entity_id = ? AND bin_id = ? AND sku_id = ?",
                    entityId, binId, skuId);
            audit(actor, "Inventory reorder threshold cleared for " + sku.sku());
            return;
        }
        BigDecimal value = nonnegativeQuantity(threshold, "reorder threshold");
        ensureSkuSnapshot(entityId, sku);
        jdbc.update("MERGE INTO inventory_reorder_point (entity_id, bin_id, sku_id, threshold, changed_by) "
                        + "KEY (entity_id, bin_id, sku_id) VALUES (?, ?, ?, ?, ?)",
                entityId, binId, skuId, value, actor.id());
        audit(actor, "Inventory reorder threshold set for " + sku.sku() + ": " + value);
    }

    @Override
    public InventoryPage<InventoryBalance> searchStock(Actor actor, long entityId, String text,
                                                        Long warehouseId, Long binId, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        // Reorder-only rows must be filtered, sorted and paged with physical/transit rows.
        List<InventoryBalance> rows = jdbc.query("WITH stock_rows AS (SELECT s.sku_id, s.sku_code, s.product_name, s.unit_code, "
                        + "w.id AS warehouse_id, w.code AS warehouse_code, b.bin_id, bn.code AS bin_code, "
                        + "bt.batch_code, bt.serial_code, b.on_hand, b.reserved, b.quality_held, "
                        + "b.on_hand - b.reserved - b.quality_held AS available, COALESCE(t.in_transit, 0) AS in_transit, "
                        + "rp.threshold FROM inventory_balance b JOIN inventory_bin bn "
                        + "ON bn.entity_id = b.entity_id AND bn.id = b.bin_id "
                        + "JOIN inventory_warehouse w ON w.entity_id = bn.entity_id AND w.id = bn.warehouse_id "
                        + "JOIN inventory_sku_snapshot s ON s.entity_id = b.entity_id AND s.sku_id = b.sku_id "
                        + "JOIN inventory_batch bt ON bt.entity_id = b.entity_id AND bt.sku_id = b.sku_id "
                        + "AND bt.id = b.batch_id LEFT JOIN inventory_reorder_point rp "
                        + "ON rp.entity_id = b.entity_id AND rp.bin_id = b.bin_id AND rp.sku_id = b.sku_id "
                        + "LEFT JOIN (SELECT a.entity_id, tr.destination_bin_id, a.sku_id, a.batch_id, "
                        + "SUM(a.quantity) AS in_transit FROM inventory_transfer_allocation a "
                        + "JOIN inventory_transfer tr ON tr.entity_id = a.entity_id AND tr.id = a.transfer_id "
                        + "WHERE tr.status = 'DISPATCHED' GROUP BY a.entity_id, tr.destination_bin_id, "
                        + "a.sku_id, a.batch_id) t ON t.entity_id = b.entity_id AND t.destination_bin_id = b.bin_id "
                        + "AND t.sku_id = b.sku_id AND t.batch_id = b.batch_id "
                        + "WHERE b.entity_id = ? AND (b.on_hand > 0 OR b.reserved > 0 OR t.in_transit > 0) "
                        + "), all_rows AS (SELECT * FROM stock_rows UNION ALL "
                        + "SELECT s.sku_id, s.sku_code, s.product_name, s.unit_code, "
                        + "w.id, w.code, r.bin_id, bn.code, '', CAST(NULL AS VARCHAR(60)), "
                        + "CAST(0 AS DECIMAL(24,6)), CAST(0 AS DECIMAL(24,6)), "
                        + "CAST(0 AS DECIMAL(24,6)), CAST(0 AS DECIMAL(24,6)), CAST(0 AS DECIMAL(24,6)), r.threshold "
                        + "FROM inventory_reorder_point r JOIN inventory_sku_snapshot s "
                        + "ON s.entity_id = r.entity_id AND s.sku_id = r.sku_id "
                        + "JOIN inventory_bin bn ON bn.entity_id = r.entity_id AND bn.id = r.bin_id "
                        + "JOIN inventory_warehouse w ON w.entity_id = bn.entity_id AND w.id = bn.warehouse_id "
                        + "WHERE r.entity_id = ? AND NOT EXISTS (SELECT 1 FROM stock_rows x "
                        + "WHERE x.sku_id = r.sku_id AND x.bin_id = r.bin_id)) "
                        + "SELECT * FROM all_rows WHERE (LOCATE(LOWER(?), LOWER(sku_code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(product_name)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(bin_code)) > 0) "
                        + "AND (? IS NULL OR warehouse_id = ?) AND (? IS NULL OR bin_id = ?) "
                        + "ORDER BY sku_code, warehouse_code, bin_code, batch_code LIMIT ? OFFSET ?",
                (rs, row) -> new InventoryBalance(rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("unit_code"), rs.getLong("warehouse_id"),
                        rs.getString("warehouse_code"), rs.getLong("bin_id"), rs.getString("bin_code"),
                        rs.getString("batch_code"), rs.getString("serial_code"), rs.getBigDecimal("on_hand"),
                        rs.getBigDecimal("reserved"), rs.getBigDecimal("quality_held"),
                        rs.getBigDecimal("available"), rs.getBigDecimal("in_transit"), rs.getBigDecimal("threshold")),
                entityId, entityId, text, text, text, warehouseId, warehouseId, binId, binId,
                size + 1, (long) page * size);
        boolean hasNext = rows.size() > size && page < 1000;
        return new InventoryPage<>(rows.subList(0, Math.min(size, rows.size())), hasNext);
    }

    @Override
    public InventoryValuation valuation(Actor actor, long entityId, Long warehouseId) {
        authorizeRead(actor, entityId);
        List<Object> args = new ArrayList<>(List.of(entityId));
        String filter = "";
        if (warehouseId != null) {
            warehouse(actor, entityId, warehouseId, false);
            filter = " AND w.id = ?";
            args.add(warehouseId);
        }
        List<InventoryValuationRow> rows = jdbc.query("SELECT s.sku_id, s.sku_code, s.product_name, "
                        + "w.code AS warehouse_code, b.code AS bin_code, "
                        + "COALESCE(SUM(l.quantity_remaining), 0) AS quantity, "
                        + "COALESCE(SUM(l.value_remaining), 0) AS total_value "
                        + "FROM inventory_fifo_layer l JOIN inventory_sku_snapshot s "
                        + "ON s.entity_id = l.entity_id AND s.sku_id = l.sku_id "
                        + "JOIN inventory_bin b ON b.entity_id = l.entity_id AND b.id = l.bin_id "
                        + "JOIN inventory_warehouse w ON w.entity_id = b.entity_id AND w.id = b.warehouse_id "
                        + "WHERE l.entity_id = ? AND l.quantity_remaining > 0" + filter
                        + " GROUP BY s.sku_id, s.sku_code, s.product_name, w.code, b.code "
                        + "ORDER BY s.sku_code, w.code, b.code",
                (rs, row) -> new InventoryValuationRow(rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("warehouse_code"), rs.getString("bin_code"),
                        rs.getBigDecimal("quantity"), rs.getBigDecimal("total_value")), args.toArray());
        BigDecimal total = rows.stream().map(InventoryValuationRow::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new InventoryValuation(total, rows);
    }

    /** Builds a complete, bounded end-of-day value series from one repeatable-read movement snapshot. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public InventoryValuationSeries valuationByDay(Actor actor, long entityId,
                                                    LocalDate startsOn, LocalDate endsOn) {
        String currency = platform.legalEntity(actor, entityId).currency();
        validateValuationRange(startsOn, endsOn);
        List<MovementChange> changes = valuationMovementChanges(entityId);
        TreeMap<LocalDate, BigDecimal> valueChangesByDay = new TreeMap<>();
        Map<StockIdentity, InventoryPosition> historicalPositions = new HashMap<>();
        Map<StockIdentity, InventoryPosition> movementPositions = new HashMap<>();
        for (MovementChange change : changes) {
            StockIdentity identity = new StockIdentity(change.skuId(), change.batchId());
            InventoryPosition previous = historicalPositions.getOrDefault(identity, InventoryPosition.ZERO);
            InventoryPosition current = previous.add(change.quantityChange(), change.valueChange());
            if (current.quantity().signum() < 0 || current.value().signum() < 0) {
                return incompleteValuation(startsOn, endsOn, currency);
            }
            historicalPositions.put(identity, current);
            movementPositions.merge(identity,
                    new InventoryPosition(change.quantityChange(), change.valueChange()), InventoryPosition::add);
            valueChangesByDay.merge(change.date(), change.valueChange(), BigDecimal::add);
        }
        if (!movementEvidenceReconciles(entityId, movementPositions)) {
            return incompleteValuation(startsOn, endsOn, currency);
        }

        BigDecimal value = BigDecimal.ZERO.setScale(2);
        for (Map.Entry<LocalDate, BigDecimal> change : valueChangesByDay.headMap(startsOn, false).entrySet()) {
            value = value.add(change.getValue());
        }
        List<InventoryValuationDay> days = new ArrayList<>();
        long dayCount = ChronoUnit.DAYS.between(startsOn, endsOn) + 1;
        for (int day = 0; day < dayCount; day++) {
            LocalDate date = startsOn.plusDays(day);
            value = value.add(valueChangesByDay.getOrDefault(date, BigDecimal.ZERO));
            days.add(new InventoryValuationDay(date, value.setScale(2, RoundingMode.HALF_UP)));
        }
        return new InventoryValuationSeries(startsOn, endsOn, currency,
                InventoryValuationCompleteness.COMPLETE, days);
    }

    /** Reads each posted movement's dated net on-hand quantity and immutable extended cost. */
    private List<MovementChange> valuationMovementChanges(long entityId) {
        return jdbc.query("SELECT m.movement_date, l.sku_id, l.batch_id, "
                        + "SUM((" + MOVEMENT_DIRECTION + ") * l.quantity) AS quantity_change, "
                        + "SUM((" + MOVEMENT_DIRECTION + ") * l.extended_cost) AS value_change "
                        + "FROM inventory_movement m JOIN inventory_movement_line l "
                        + "ON l.entity_id = m.entity_id AND l.movement_id = m.id "
                        + "WHERE m.entity_id = ? AND m.status = 'POSTED' "
                        + "GROUP BY m.movement_date, l.sku_id, l.batch_id "
                        + "ORDER BY m.movement_date, l.sku_id, l.batch_id",
                (rs, row) -> new MovementChange(rs.getDate("movement_date").toLocalDate(),
                        rs.getLong("sku_id"), rs.getLong("batch_id"),
                        rs.getBigDecimal("quantity_change"), rs.getBigDecimal("value_change")), entityId);
    }

    /** Confirms movement totals match current balances and remaining FIFO layers for every stock identity. */
    private boolean movementEvidenceReconciles(long entityId,
                                                Map<StockIdentity, InventoryPosition> movementPositions) {
        Map<StockIdentity, InventoryPosition> balances = jdbc.query("SELECT sku_id, batch_id, "
                        + "SUM(on_hand) AS quantity FROM inventory_balance WHERE entity_id = ? "
                        + "GROUP BY sku_id, batch_id",
                (rs, row) -> Map.entry(new StockIdentity(rs.getLong("sku_id"), rs.getLong("batch_id")),
                        new InventoryPosition(rs.getBigDecimal("quantity"), BigDecimal.ZERO)), entityId)
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Map<StockIdentity, InventoryPosition> layers = jdbc.query("SELECT sku_id, batch_id, "
                        + "SUM(quantity_remaining) AS quantity, SUM(value_remaining) AS layer_value "
                        + "FROM inventory_fifo_layer WHERE entity_id = ? GROUP BY sku_id, batch_id",
                (rs, row) -> Map.entry(new StockIdentity(rs.getLong("sku_id"), rs.getLong("batch_id")),
                        new InventoryPosition(rs.getBigDecimal("quantity"), rs.getBigDecimal("layer_value"))), entityId)
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        Set<StockIdentity> identities = new HashSet<>(movementPositions.keySet());
        identities.addAll(balances.keySet());
        identities.addAll(layers.keySet());
        for (StockIdentity identity : identities) {
            InventoryPosition movement = movementPositions.getOrDefault(identity, InventoryPosition.ZERO);
            InventoryPosition balance = balances.getOrDefault(identity, InventoryPosition.ZERO);
            InventoryPosition layer = layers.getOrDefault(identity, InventoryPosition.ZERO);
            if (movement.quantity().compareTo(balance.quantity()) != 0
                    || balance.quantity().compareTo(layer.quantity()) != 0
                    || movement.value().compareTo(layer.value()) != 0) {
                return false;
            }
        }
        return true;
    }

    /** Creates an explicit incomplete result without exposing unproven daily amounts. */
    private static InventoryValuationSeries incompleteValuation(LocalDate startsOn, LocalDate endsOn,
                                                                  String currency) {
        return new InventoryValuationSeries(startsOn, endsOn, currency,
                InventoryValuationCompleteness.INCOMPLETE, List.of());
    }

    /** Rejects missing, reversed or oversized inclusive daily valuation intervals. */
    private static void validateValuationRange(LocalDate startsOn, LocalDate endsOn) {
        if (startsOn == null || endsOn == null || startsOn.isAfter(endsOn)
                || ChronoUnit.DAYS.between(startsOn, endsOn) >= MAX_VALUATION_DAYS) {
            throw new IllegalArgumentException("Inventory valuation requires an inclusive interval of 1–366 days.");
        }
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<InventoryCategoryValue> valuationByCategory(Actor actor, long entityId, Long warehouseId) {
        InventoryValuation valuation = valuation(actor, entityId, warehouseId);
        if (valuation.totalValue().signum() == 0) {
            return List.of();
        }

        Map<String, CatalogCategory> categories = new HashMap<>();
        for (CatalogCategory category : catalog.categories(actor, entityId)) {
            categories.put(category.code(), category);
        }
        Map<Long, CatalogSku> skus = new HashMap<>();
        Map<String, BigDecimal> valuesByCategory = new TreeMap<>();
        Map<String, String> namesByCategory = new HashMap<>();
        for (InventoryValuationRow row : valuation.rows()) {
            CatalogSku sku = skus.computeIfAbsent(row.skuId(), skuId -> catalog.sku(actor, entityId, skuId));
            String categoryCode = sku.categoryCode();
            String categoryName;
            if (categoryCode == null || categoryCode.isBlank()) {
                categoryCode = "UNCATEGORIZED";
                categoryName = "Uncategorized";
            } else {
                CatalogCategory category = categories.get(categoryCode);
                if (category == null) {
                    throw new IllegalStateException("Inventory SKU refers to a missing Catalog category.");
                }
                categoryName = category.name();
            }
            String previousName = namesByCategory.putIfAbsent(categoryCode, categoryName);
            if (previousName != null && !previousName.equals(categoryName)) {
                throw new IllegalStateException("Inventory category identity has conflicting Catalog names.");
            }
            valuesByCategory.merge(categoryCode, row.value(), BigDecimal::add);
        }

        BigDecimal categoryTotal = valuesByCategory.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        if (categoryTotal.compareTo(valuation.totalValue()) != 0) {
            throw new IllegalStateException("Inventory category values do not reconcile to FIFO valuation.");
        }
        return valuesByCategory.entrySet().stream()
                .map(entry -> new InventoryCategoryValue(entry.getKey(), namesByCategory.get(entry.getKey()),
                        entry.getValue().setScale(2, RoundingMode.HALF_UP),
                        entry.getValue().divide(valuation.totalValue(), 4, RoundingMode.HALF_UP)))
                .toList();
    }

    @Override
    public InventoryPage<InventoryMovement> searchMovements(Actor actor, long entityId, String text,
                                                             int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        List<Long> ids = jdbc.queryForList("SELECT m.id FROM inventory_movement m "
                        + "WHERE m.entity_id = ? AND (LOCATE(LOWER(?), LOWER(m.reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(m.source_reference)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(m.description)) > 0 "
                        + "OR EXISTS (SELECT 1 FROM inventory_movement_line l "
                        + "WHERE l.entity_id = m.entity_id AND l.movement_id = m.id "
                        + "AND LOCATE(LOWER(?), LOWER(l.sku_code)) > 0)) "
                        + "ORDER BY m.movement_date DESC, m.id DESC LIMIT ? OFFSET ?",
                Long.class, entityId, text, text, text, text, size + 1, (long) page * size);
        boolean hasNext = ids.size() > size && page < 1000;
        List<InventoryMovement> movements = ids.subList(0, Math.min(size, ids.size())).stream()
                .map(id -> movement(actor, entityId, id)).toList();
        return new InventoryPage<>(movements, hasNext);
    }

    @Override
    public InventoryMovement movement(Actor actor, long entityId, long movementId) {
        authorizeRead(actor, entityId);
        return loadMovement(entityId, movementId);
    }

    /** Loads a movement after the enclosing public operation has checked entity access. */
    private InventoryMovement loadMovement(long entityId, long movementId) {
        MovementHeader header = jdbc.query("SELECT * FROM inventory_movement WHERE entity_id = ? AND id = ?",
                (rs, row) -> new MovementHeader(rs.getLong("id"), rs.getLong("entity_id"),
                        rs.getString("reference"), rs.getString("source_type"), rs.getString("source_reference"),
                        rs.getDate("movement_date").toLocalDate(), rs.getString("status"),
                        rs.getString("description")), entityId, movementId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory movement not found."));
        List<InventoryMovementLine> lines = movementLines(entityId, movementId);
        return new InventoryMovement(header.id(), header.entityId(), header.reference(), header.sourceType(),
                header.sourceReference(), header.date(), header.status(), header.description(), lines);
    }

    private List<InventoryMovementLine> movementLines(long entityId, long movementId) {
        return jdbc.query("SELECT l.*, fb.code AS from_code, tb.code AS to_code FROM inventory_movement_line l "
                        + "LEFT JOIN inventory_bin fb ON fb.entity_id = l.entity_id AND fb.id = l.from_bin_id "
                        + "LEFT JOIN inventory_bin tb ON tb.entity_id = l.entity_id AND tb.id = l.to_bin_id "
                        + "WHERE l.entity_id = ? AND l.movement_id = ? ORDER BY l.line_number",
                (rs, row) -> new InventoryMovementLine(rs.getInt("line_number"), rs.getLong("sku_id"),
                        rs.getString("sku_code"), rs.getString("product_name"), rs.getString("unit_code"),
                        rs.getObject("from_bin_id", Long.class), rs.getString("from_code"),
                        rs.getObject("to_bin_id", Long.class), rs.getString("to_code"),
                        rs.getString("batch_code"), rs.getString("serial_code"), rs.getBigDecimal("quantity"),
                        rs.getBigDecimal("unit_cost"), rs.getBigDecimal("extended_cost"), rs.getString("memo")),
                entityId, movementId);
    }

    @Override
    public InventoryPage<InventoryTraceEntry> traceBatch(Actor actor, long entityId, long skuId,
                                                         String batchCode, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch("", page, size);
        String code = batchCode == null ? "" : batchCode.strip();
        if (code.isEmpty() || code.length() > 60) {
            throw new IllegalArgumentException("A canonical batch code of 1–60 characters is required.");
        }
        long id = batchId(entityId, skuId, code);
        BatchHeader batch = batch(entityId, skuId, id);
        String currency = platform.legalEntity(actor, entityId).currency();
        List<InventoryTraceEntry> rows = jdbc.query("SELECT m.id AS trace_movement_id, m.reference, m.source_type, "
                        + "m.source_reference, m.movement_date, m.description, l.*, fb.code AS from_code, "
                        + "tb.code AS to_code, r.restockable AS return_restockable "
                        + "FROM inventory_movement_line l JOIN inventory_movement m "
                        + "ON m.entity_id = l.entity_id AND m.id = l.movement_id "
                        + "LEFT JOIN inventory_bin fb ON fb.entity_id = l.entity_id AND fb.id = l.from_bin_id "
                        + "LEFT JOIN inventory_bin tb ON tb.entity_id = l.entity_id AND tb.id = l.to_bin_id "
                        + "LEFT JOIN inventory_return r ON r.entity_id = m.entity_id AND m.source_type = 'RETURN' "
                        + "AND CAST(r.id AS VARCHAR(80)) = m.source_reference "
                        + "WHERE l.entity_id = ? AND l.sku_id = ? AND l.batch_id = ? "
                        + "ORDER BY m.movement_date DESC, m.id DESC, l.line_number LIMIT ? OFFSET ?",
                (rs, row) -> {
                    Boolean restockable = rs.getObject("return_restockable", Boolean.class);
                    if ("RETURN".equals(rs.getString("source_type")) && restockable == null) {
                        throw new IllegalStateException("Return trace has no recorded disposition.");
                    }
                    InventoryMovementLine line = new InventoryMovementLine(rs.getInt("line_number"),
                            rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("product_name"),
                            rs.getString("unit_code"), rs.getObject("from_bin_id", Long.class),
                            rs.getString("from_code"), rs.getObject("to_bin_id", Long.class), rs.getString("to_code"),
                            rs.getString("batch_code"), rs.getString("serial_code"), rs.getBigDecimal("quantity"),
                            rs.getBigDecimal("unit_cost"), rs.getBigDecimal("extended_cost"), rs.getString("memo"));
                    return new InventoryTraceEntry(entityId, rs.getLong("trace_movement_id"), rs.getString("reference"),
                            rs.getString("source_type"), rs.getString("source_reference"),
                            rs.getDate("movement_date").toLocalDate(), rs.getString("description"),
                            currency, batch.expiresOn(), restockable,
                            rs.getObject("source_issue_movement_id", Long.class),
                            rs.getObject("source_issue_line_number", Integer.class), line);
                }, entityId, skuId, id, size + 1, (long) page * size);
        return page(rows, page, size);
    }

    @Override
    @Transactional
    public InventoryTraceSnapshot openTraceSnapshot(Actor actor, long entityId, Instant asOf) {
        authorizeRead(actor, entityId);
        if (asOf == null) {
            throw new IllegalArgumentException("An Inventory trace cutoff is required.");
        }
        traceCutoff(asOf);
        lockEntity(entityId);
        long movementHighWatermark = jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) "
                + "FROM inventory_movement WHERE entity_id = ?", Long.class, entityId);
        String token = traceSnapshotToken(entityId, asOf, movementHighWatermark);
        return new InventoryTraceSnapshot(entityId, asOf, movementHighWatermark, token);
    }

    @Override
    public InventoryTracePage traceBatch(Actor actor, long entityId, long skuId, String batchCode,
                                         String snapshotToken, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch("", page, size);
        TraceSnapshotClaim snapshot = traceSnapshotClaim(snapshotToken, entityId);
        String code = batchCode == null ? "" : batchCode.strip();
        if (code.isEmpty() || code.length() > 60) {
            throw new IllegalArgumentException("A canonical batch code of 1–60 characters is required.");
        }
        long batchId = batchId(entityId, skuId, code);
        BatchHeader batch = batch(entityId, skuId, batchId);
        String currency = platform.legalEntity(actor, entityId).currency();
        String from = " FROM inventory_movement_line l JOIN inventory_movement m "
                + "ON m.entity_id = l.entity_id AND m.id = l.movement_id "
                + "WHERE l.entity_id = ? AND l.sku_id = ? AND l.batch_id = ? "
                + "AND m.id <= ? AND m.created_at <= ?";
        Timestamp cutoff = traceCutoff(snapshot.asOf());
        long total = jdbc.queryForObject("SELECT COUNT(*)" + from, Long.class, entityId, skuId, batchId,
                snapshot.movementHighWatermark(), cutoff);
        String query = "SELECT m.id AS trace_movement_id, m.reference, m.source_type, m.source_reference, "
                + "m.movement_date, m.description, l.*, fb.code AS from_code, tb.code AS to_code, "
                + "r.restockable AS return_restockable FROM inventory_movement_line l "
                + "JOIN inventory_movement m ON m.entity_id = l.entity_id AND m.id = l.movement_id "
                + "LEFT JOIN inventory_bin fb ON fb.entity_id = l.entity_id AND fb.id = l.from_bin_id "
                + "LEFT JOIN inventory_bin tb ON tb.entity_id = l.entity_id AND tb.id = l.to_bin_id "
                + "LEFT JOIN inventory_return r ON r.entity_id = m.entity_id AND m.source_type = 'RETURN' "
                + "AND CAST(r.id AS VARCHAR(80)) = m.source_reference "
                + "WHERE l.entity_id = ? AND l.sku_id = ? AND l.batch_id = ? "
                + "AND m.id <= ? AND m.created_at <= ? "
                + "ORDER BY m.movement_date DESC, m.id DESC, l.line_number LIMIT ? OFFSET ?";
        List<InventoryTraceEntry> entries = jdbc.query(query, (rs, row) -> {
            Boolean restockable = rs.getObject("return_restockable", Boolean.class);
            if ("RETURN".equals(rs.getString("source_type")) && restockable == null) {
                throw new IllegalStateException("Return trace has no recorded disposition.");
            }
            InventoryMovementLine line = new InventoryMovementLine(rs.getInt("line_number"),
                    rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("product_name"),
                    rs.getString("unit_code"), rs.getObject("from_bin_id", Long.class),
                    rs.getString("from_code"), rs.getObject("to_bin_id", Long.class), rs.getString("to_code"),
                    rs.getString("batch_code"), rs.getString("serial_code"), rs.getBigDecimal("quantity"),
                    rs.getBigDecimal("unit_cost"), rs.getBigDecimal("extended_cost"), rs.getString("memo"));
            return new InventoryTraceEntry(entityId, rs.getLong("trace_movement_id"), rs.getString("reference"),
                    rs.getString("source_type"), rs.getString("source_reference"),
                    rs.getDate("movement_date").toLocalDate(), rs.getString("description"),
                    currency, batch.expiresOn(), restockable,
                    rs.getObject("source_issue_movement_id", Long.class),
                    rs.getObject("source_issue_line_number", Integer.class), line);
        }, entityId, skuId, batchId, snapshot.movementHighWatermark(), cutoff, size, (long) page * size);
        boolean hasNext = page < MAX_TRACE_PAGE && (long) (page + 1) * size < total;
        long maximumRows = (long) (MAX_TRACE_PAGE + 1) * size;
        InventoryTraceCompleteness completeness = total == 0 ? InventoryTraceCompleteness.UNAVAILABLE
                : total > maximumRows ? InventoryTraceCompleteness.INCOMPLETE : InventoryTraceCompleteness.COMPLETE;
        return new InventoryTracePage(entityId, snapshot.asOf(), snapshot.movementHighWatermark(), snapshotToken,
                page, size, total, hasNext, completeness, entries);
    }

    @Override
    public InventoryPage<InventoryLot> searchLots(Actor actor, long entityId, String text, int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        List<InventoryLot> rows = jdbc.query("SELECT b.sku_id, s.sku_code, s.product_name, bt.batch_code, "
                        + "bt.expires_on, b.on_hand, bn.code AS bin_code FROM inventory_balance b "
                        + "JOIN inventory_batch bt ON bt.entity_id = b.entity_id AND bt.sku_id = b.sku_id "
                        + "AND bt.id = b.batch_id JOIN inventory_sku_snapshot s ON s.entity_id = b.entity_id "
                        + "AND s.sku_id = b.sku_id JOIN inventory_bin bn ON bn.entity_id = b.entity_id "
                        + "AND bn.id = b.bin_id WHERE b.entity_id = ? AND bt.tracking_policy = 'LOT' "
                        + "AND b.on_hand > 0 AND (LOCATE(LOWER(?), LOWER(bt.batch_code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(s.sku_code)) > 0 OR LOCATE(LOWER(?), "
                        + "LOWER(s.product_name)) > 0) ORDER BY bt.expires_on, bt.batch_code, s.sku_code, bn.code "
                        + "LIMIT ? OFFSET ?",
                (rs, row) -> new InventoryLot(rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("batch_code"),
                        rs.getDate("expires_on") == null ? null : rs.getDate("expires_on").toLocalDate(),
                        rs.getBigDecimal("on_hand"), rs.getString("bin_code")),
                entityId, text, text, text, size + 1, (long) page * size);
        return page(rows, page, size);
    }

    @Override
    public InventoryPage<InventorySerial> searchSerials(Actor actor, long entityId, String text,
                                                         int page, int size) {
        authorizeRead(actor, entityId);
        validateSearch(text, page, size);
        List<InventorySerial> rows = jdbc.query("SELECT st.sku_id, s.sku_code, s.product_name, "
                        + "st.serial_code, st.status, b.code AS bin_code, st.last_movement_date, "
                        + "st.last_reference FROM inventory_serial_state st JOIN inventory_sku_snapshot s "
                        + "ON s.entity_id = st.entity_id AND s.sku_id = st.sku_id "
                        + "LEFT JOIN inventory_bin b ON b.entity_id = st.entity_id AND b.id = st.current_bin_id "
                        + "WHERE st.entity_id = ? AND (LOCATE(LOWER(?), LOWER(st.serial_code)) > 0 "
                        + "OR LOCATE(LOWER(?), LOWER(s.sku_code)) > 0 OR LOCATE(LOWER(?), "
                        + "LOWER(s.product_name)) > 0) ORDER BY st.serial_code LIMIT ? OFFSET ?",
                (rs, row) -> new InventorySerial(rs.getLong("sku_id"), rs.getString("sku_code"),
                        rs.getString("product_name"), rs.getString("serial_code"), rs.getString("status"),
                        rs.getString("bin_code"), rs.getDate("last_movement_date").toLocalDate(),
                        rs.getString("last_reference")), entityId, text, text, text, size + 1,
                (long) page * size);
        return page(rows, page, size);
    }

    private record MovementHeader(long id, long entityId, String reference, String sourceType,
                                  String sourceReference, LocalDate date, String status, String description) {}

    private static <T> InventoryPage<T> page(List<T> rows, int page, int size) {
        boolean hasNext = rows.size() > size && page < 1000;
        return new InventoryPage<>(rows.subList(0, Math.min(size, rows.size())), hasNext);
    }

    private static String traceSnapshotToken(long entityId, Instant asOf, long movementHighWatermark) {
        String payload = "v1|" + entityId + "|" + movementHighWatermark + "|"
                + asOf.getEpochSecond() + "|" + asOf.getNano();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
    }

    private static TraceSnapshotClaim traceSnapshotClaim(String token, long entityId) {
        if (token == null || token.isBlank() || token.length() > 160) {
            throw new IllegalArgumentException("Inventory trace snapshot token is invalid.");
        }
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(token);
            String[] fields = new String(decoded, StandardCharsets.UTF_8).split("\\|", -1);
            if (fields.length != 5 || !"v1".equals(fields[0])) {
                throw new IllegalArgumentException("Inventory trace snapshot token is invalid.");
            }
            long tokenEntityId = Long.parseLong(fields[1]);
            long movementHighWatermark = Long.parseLong(fields[2]);
            Instant asOf = Instant.ofEpochSecond(Long.parseLong(fields[3]), Integer.parseInt(fields[4]));
            traceCutoff(asOf);
            if (tokenEntityId < 1 || movementHighWatermark < 0 || tokenEntityId != entityId
                    || !traceSnapshotToken(tokenEntityId, asOf, movementHighWatermark).equals(token)) {
                throw new IllegalArgumentException("Inventory trace snapshot token is invalid or foreign.");
            }
            return new TraceSnapshotClaim(asOf, movementHighWatermark);
        } catch (RuntimeException ex) {
            if (ex instanceof IllegalArgumentException illegalArgumentException
                    && illegalArgumentException.getMessage() != null
                    && illegalArgumentException.getMessage().startsWith("Inventory trace snapshot token")) {
                throw illegalArgumentException;
            }
            throw new IllegalArgumentException("Inventory trace snapshot token is invalid.", ex);
        }
    }

    private static Timestamp traceCutoff(Instant asOf) {
        try {
            return Timestamp.from(asOf);
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("Inventory trace cutoff is outside the supported timestamp range.", ex);
        }
    }

    private record TraceSnapshotClaim(Instant asOf, long movementHighWatermark) {}

    private List<ReceiptItem> receiptItems(Actor actor, long entityId, List<StockItemRequest> requests) {
        List<ReceiptItem> items = stockItems(actor, entityId, requests, true);
        Map<Long, Set<String>> receiptSerials = new HashMap<>();
        for (ReceiptItem item : items) {
            for (String serial : item.serials()) {
                requireUniqueReceiptSerial(receiptSerials, item.sku().id(), serial);
            }
        }
        return items;
    }

    /** INV-SERIAL-04: serial uniqueness spans the receipt, while separate SKUs retain separate identities. */
    private static void requireUniqueReceiptSerial(Map<Long, Set<String>> receiptSerials, long skuId, String serial) {
        if (!receiptSerials.computeIfAbsent(skuId, ignored -> new HashSet<>()).add(serial)) {
            throw new IllegalArgumentException("Serial number occurs more than once for this SKU in the receipt: " + serial);
        }
    }

    private List<ReceiptItem> stockItems(Actor actor, long entityId, List<StockItemRequest> requests,
                                         boolean positiveAddition) {
        if (requests == null || requests.isEmpty() || requests.size() > 100) {
            throw new IllegalArgumentException("Enter between one and one hundred inventory lines.");
        }
        List<ReceiptItem> items = new ArrayList<>();
        for (StockItemRequest request : requests) {
            if (request == null) {
                throw new IllegalArgumentException("Inventory lines cannot be null.");
            }
            CatalogSku sku = requireSku(actor, entityId, request.skuId(), positiveAddition);
            BigDecimal quantity = positiveQuantity(request.quantity(), "quantity");
            BigDecimal baseQuantity = convertQuantity(actor, entityId, sku, quantity, request.unitCode());
            List<String> serials = normalizeSerials(request.serialNumbers());
            validateTracking(sku, request.lotCode(), request.expiresOn(), serials, positiveAddition);
            if (sku.trackingPolicy() == TrackingPolicy.SERIAL
                    && baseQuantity.compareTo(BigDecimal.valueOf(serials.size())) != 0) {
                throw new IllegalArgumentException("Serialized quantity must match the supplied serial count.");
            }
            BigDecimal unitCost = positiveAddition ? nonnegativeCost(request.unitCost()) : BigDecimal.ZERO;
            String lotCode = sku.trackingPolicy() == TrackingPolicy.LOT
                    ? requiredLotCode(request.lotCode()) : null;
            String memo = optionalText(request.memo(), 240, "Inventory movement");
            items.add(new ReceiptItem(sku, requiredUnit(request.unitCode()), quantity, baseQuantity,
                    unitCost, lotCode, request.expiresOn(), serials, memo));
        }
        return List.copyOf(items);
    }

    private void validateTracking(CatalogSku sku, String lotCode, LocalDate expiresOn,
                                  List<String> serials, boolean positiveAddition) {
        switch (sku.trackingPolicy()) {
            case BULK -> {
                if (lotCode != null && !lotCode.isBlank() || expiresOn != null || !serials.isEmpty()) {
                    throw new IllegalArgumentException("Bulk stock does not accept lot or serial fields.");
                }
            }
            case LOT -> {
                requiredLotCode(lotCode);
                if (!serials.isEmpty()) {
                    throw new IllegalArgumentException("Lot-tracked stock does not accept serial numbers.");
                }
            }
            case SERIAL -> {
                if (lotCode != null && !lotCode.isBlank() || expiresOn != null) {
                    throw new IllegalArgumentException("Serial-tracked stock does not accept lot fields.");
                }
                if (serials.isEmpty()) {
                    throw new IllegalArgumentException("Provide one serial number per serialized unit.");
                }
            }
        }
    }

    private CatalogSku requireSku(Actor actor, long entityId, long skuId, boolean addition) {
        CatalogSku sku = catalog.sku(actor, entityId, skuId);
        if (sku.entityId() != entityId) {
            throw new IllegalArgumentException("SKU does not belong to this legal entity.");
        }
        if (addition && sku.lifecycle() != CatalogLifecycle.ACTIVE) {
            throw new IllegalArgumentException("Only active catalog SKUs can receive new stock.");
        }
        if (sku.lifecycle() == CatalogLifecycle.DRAFT) {
            throw new IllegalArgumentException("Draft catalog SKUs cannot be used in inventory.");
        }
        return sku;
    }

    private BigDecimal convertQuantity(Actor actor, long entityId, CatalogSku sku,
                                       BigDecimal quantity, String unitCode) {
        positiveQuantity(quantity, "quantity");
        String from = requiredUnit(unitCode);
        BigDecimal base = catalog.convertQuantity(actor, entityId, quantity, from, sku.unitCode());
        BigDecimal normalized = positiveQuantity(base, "base quantity");
        return normalized.setScale(6, RoundingMode.UNNECESSARY);
    }

    private void ensureSkuSnapshot(long entityId, CatalogSku sku) {
        int changed = jdbc.update("UPDATE inventory_sku_snapshot SET sku_code = ?, product_name = ?, "
                        + "unit_code = ?, tracking_policy = ?, lifecycle = ?, updated_at = CURRENT_TIMESTAMP "
                        + "WHERE entity_id = ? AND sku_id = ?",
                sku.sku(), sku.name(), sku.unitCode(), sku.trackingPolicy().name(),
                sku.lifecycle().name(), entityId, sku.id());
        if (changed == 0) {
            jdbc.update("INSERT INTO inventory_sku_snapshot (entity_id, sku_id, sku_code, product_name, "
                            + "unit_code, tracking_policy, lifecycle) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, sku.id(), sku.sku(), sku.name(), sku.unitCode(),
                    sku.trackingPolicy().name(), sku.lifecycle().name());
        }
    }

    private long ensureBatch(long entityId, CatalogSku sku, String batchCode, LocalDate expiresOn,
                             String serialCode, BigDecimal unitCost) {
        String code = requiredBatchCode(batchCode);
        Long existingId = jdbc.query("SELECT id FROM inventory_batch WHERE entity_id = ? AND sku_id = ? "
                        + "AND batch_code = ?",
                (rs, row) -> rs.getLong(1), entityId, sku.id(), code).stream().findFirst().orElse(null);
        if (existingId != null) {
            BatchHeader existing = batch(entityId, sku.id(), existingId);
            if (!Objects.equals(existing.expiresOn(), expiresOn)
                    || !Objects.equals(existing.serialCode(), serialCode)) {
                throw new IllegalArgumentException("Batch code is already registered with different tracking data.");
            }
            jdbc.update("UPDATE inventory_batch SET last_unit_cost = ? WHERE entity_id = ? AND sku_id = ? AND id = ?",
                    unitCost, entityId, sku.id(), existingId);
            return existingId;
        }
        try {
            return insertId("INSERT INTO inventory_batch (entity_id, sku_id, batch_code, tracking_policy, "
                            + "expires_on, serial_code, last_unit_cost) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    entityId, sku.id(), code, sku.trackingPolicy().name(), expiresOn, serialCode, unitCost);
        } catch (DuplicateKeyException ex) {
            throw new IllegalArgumentException("Lot or serial number is already registered for this SKU.", ex);
        }
    }

    private BatchHeader batch(long entityId, long skuId, long batchId) {
        return jdbc.query("SELECT id, batch_code, serial_code, expires_on, last_unit_cost "
                        + "FROM inventory_batch WHERE entity_id = ? AND sku_id = ? AND id = ?",
                (rs, row) -> new BatchHeader(rs.getLong("id"), rs.getString("batch_code"),
                        rs.getString("serial_code"), rs.getDate("expires_on") == null
                                ? null : rs.getDate("expires_on").toLocalDate(),
                        rs.getBigDecimal("last_unit_cost")), entityId, skuId, batchId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory batch not found."));
    }

    private long batchId(long entityId, long skuId, String batchCode) {
        return jdbc.query("SELECT id FROM inventory_batch WHERE entity_id = ? AND sku_id = ? AND batch_code = ?",
                (rs, row) -> rs.getLong(1), entityId, skuId, requiredBatchCode(batchCode)).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory batch not found."));
    }

    private String batchCode(TrackingPolicy policy, String lotCode) {
        return switch (policy) {
            case BULK -> BULK_BATCH;
            case LOT -> requiredLotCode(lotCode);
            case SERIAL -> throw new IllegalArgumentException("Serial stock requires individual serial batches.");
        };
    }

    private void addBalance(long entityId, long binId, long skuId, long batchId,
                            BigDecimal quantity, BigDecimal reserved) {
        int changed = jdbc.update("UPDATE inventory_balance SET on_hand = on_hand + ?, reserved = reserved + ? "
                        + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ? AND batch_id = ?",
                quantity, reserved, entityId, binId, skuId, batchId);
        if (changed == 0) {
            jdbc.update("INSERT INTO inventory_balance (entity_id, bin_id, sku_id, batch_id, on_hand, reserved) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    entityId, binId, skuId, batchId, quantity, reserved);
        }
    }

    private long createLayer(long entityId, long binId, long skuId, long batchId,
                             Long movementId, Integer lineNumber, BigDecimal quantity, BigDecimal unitCost) {
        return createLayerWithValue(entityId, binId, skuId, batchId, movementId, lineNumber,
                quantity, unitCost, money(quantity.multiply(unitCost)));
    }

    private long createLayerWithValue(long entityId, long binId, long skuId, long batchId,
                                      Long movementId, Integer lineNumber, BigDecimal quantity,
                                      BigDecimal unitCost, BigDecimal value) {
        return insertId("INSERT INTO inventory_fifo_layer (entity_id, bin_id, sku_id, batch_id, "
                        + "source_movement_id, source_line_number, quantity_received, quantity_remaining, "
                        + "value_remaining, unit_cost) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, binId, skuId, batchId, movementId, lineNumber, quantity, quantity, value, unitCost);
    }

    private void linkReceiptLayer(long entityId, long layerId, long receiptId, int receiptLineNumber) {
        int changed = jdbc.update("UPDATE inventory_fifo_layer SET source_receipt_id = ?, "
                        + "source_receipt_line_number = ? WHERE entity_id = ? AND id = ? "
                        + "AND source_receipt_id IS NULL AND source_receipt_line_number IS NULL",
                receiptId, receiptLineNumber, entityId, layerId);
        if (changed != 1) {
            throw new IllegalStateException("Inventory FIFO layer could not be linked to its receipt line.");
        }
    }

    private long createMovement(Actor actor, long entityId, String reference, String sourceType,
                                String sourceReference, LocalDate date, String description) {
        return insertId("INSERT INTO inventory_movement (entity_id, reference, source_type, source_reference, "
                        + "movement_date, description, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, movementReference(reference), required(sourceType, 24, "movement type"),
                required(sourceReference, 80, "movement source reference"), requiredDate(date, "movement date"),
                required(description, 240, "movement description"), actor.id());
    }

    private void insertMovementLine(long entityId, long movementId, int lineNumber, CatalogSku sku,
                                    String unitCode, Long fromBinId, Long toBinId, long batchId,
                                    String batchCode, String serialCode, BigDecimal quantity,
                                    BigDecimal unitCost, BigDecimal extendedCost, String memo,
                                    Long sourceIssueId, Integer sourceIssueLine) {
        jdbc.update("INSERT INTO inventory_movement_line (entity_id, movement_id, line_number, sku_id, "
                        + "sku_code, product_name, unit_code, from_bin_id, to_bin_id, batch_id, batch_code, "
                        + "serial_code, quantity, unit_cost, extended_cost, memo, source_issue_movement_id, "
                        + "source_issue_line_number) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, movementId, lineNumber, sku.id(), sku.sku(), sku.name(), requiredUnit(unitCode),
                fromBinId, toBinId, batchId, requiredBatchCode(batchCode), serialCode,
                positiveQuantity(quantity, "movement quantity"), nonnegativeCost(unitCost),
                money(extendedCost), optionalText(memo, 240, "Inventory movement"),
                sourceIssueId, sourceIssueLine);
    }

    private void setSerialState(long entityId, long skuId, long batchId, String serialCode,
                                String status, Long binId, LocalDate date, String reference) {
        if (serialCode == null) {
            return;
        }
        int changed = jdbc.update("UPDATE inventory_serial_state SET status = ?, current_bin_id = ?, "
                        + "last_movement_date = ?, last_reference = ? WHERE entity_id = ? AND sku_id = ? "
                        + "AND batch_id = ?",
                status, binId, date, reference, entityId, skuId, batchId);
        if (changed == 0) {
            jdbc.update("INSERT INTO inventory_serial_state (entity_id, sku_id, batch_id, serial_code, "
                            + "status, current_bin_id, last_movement_date, last_reference) "
                            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, skuId, batchId, serialCode, status, binId, date, reference);
        }
    }

    private List<BatchAllocation> allocateAvailable(Actor actor, long entityId, CatalogSku sku,
                                                     Long binId, BigDecimal quantity, String lotCode,
                                                     List<String> serials, LocalDate date) {
        BigDecimal remaining = positiveQuantity(quantity, "allocation quantity");
        List<BatchAllocation> result = new ArrayList<>();
        if (sku.trackingPolicy() == TrackingPolicy.SERIAL) {
            if (remaining.compareTo(BigDecimal.valueOf(serials.size())) != 0) {
                throw new IllegalArgumentException("Serialized quantity must match the supplied serial count.");
            }
            for (String serial : serials) {
                BatchHeader batch = serialBatch(entityId, sku.id(), serial);
                List<BatchStock> stocks = availableBatches(entityId, sku.id(), binId, null, date);
                BatchStock stock = stocks.stream().filter(item -> item.batchId() == batch.id())
                        .findFirst().orElseThrow(() -> new IllegalArgumentException(
                                "Serial " + serial + " is not available in the selected bin."));
                result.add(new BatchAllocation(stock.binId(), stock.batchId(), BigDecimal.ONE));
            }
            return result;
        }
        if (!serials.isEmpty()) {
            throw new IllegalArgumentException("Only serial-tracked stock accepts serial identifiers.");
        }
        List<BatchStock> stocks = availableBatches(entityId, sku.id(), binId, lotCode, date);
        for (BatchStock stock : stocks) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal take = remaining.min(stock.available());
            result.add(new BatchAllocation(stock.binId(), stock.batchId(), take));
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            throw new IllegalArgumentException("Insufficient unreserved, unexpired stock for " + sku.sku()
                    + "; short by " + remaining.toPlainString() + " " + sku.unitCode() + ".");
        }
        return result;
    }

    private List<BatchStock> availableBatches(long entityId, long skuId, Long binId,
                                               String lotCode, LocalDate date) {
        StringBuilder sql = new StringBuilder("SELECT b.bin_id, b.batch_id, bt.batch_code, bt.serial_code, "
                + "b.on_hand - b.reserved - b.quality_held AS available, bt.expires_on FROM inventory_balance b "
                + "JOIN inventory_batch bt ON bt.entity_id = b.entity_id AND bt.sku_id = b.sku_id "
                + "AND bt.id = b.batch_id JOIN inventory_bin bn ON bn.entity_id = b.entity_id "
                + "AND bn.id = b.bin_id JOIN inventory_warehouse w ON w.entity_id = bn.entity_id "
                + "AND w.id = bn.warehouse_id WHERE b.entity_id = ? AND b.sku_id = ? "
                + "AND bn.active = TRUE AND w.active = TRUE "
                + "AND b.on_hand > b.reserved + b.quality_held AND (bt.expires_on IS NULL OR bt.expires_on >= ?)");
        List<Object> args = new ArrayList<>(List.of(entityId, skuId, date));
        if (binId != null) {
            sql.append(" AND b.bin_id = ?");
            args.add(binId);
        }
        if (lotCode != null) {
            sql.append(" AND bt.batch_code = ?");
            args.add(lotCode);
        }
        sql.append(" ORDER BY CASE WHEN bt.expires_on IS NULL THEN 1 ELSE 0 END, bt.expires_on, "
                + "(SELECT MIN(l.received_at) FROM inventory_fifo_layer l WHERE l.entity_id = b.entity_id "
                + "AND l.bin_id = b.bin_id AND l.sku_id = b.sku_id AND l.batch_id = b.batch_id "
                + "AND l.quantity_remaining > 0), bt.id, b.bin_id");
        return jdbc.query(sql.toString(), (rs, row) -> new BatchStock(rs.getLong("bin_id"),
                rs.getLong("batch_id"), rs.getString("batch_code"), rs.getString("serial_code"),
                rs.getBigDecimal("available"), rs.getDate("expires_on") == null
                        ? null : rs.getDate("expires_on").toLocalDate()), args.toArray());
    }

    private BatchHeader serialBatch(long entityId, long skuId, String serialCode) {
        String serial = serial(serialCode);
        return jdbc.query("SELECT id, batch_code, serial_code, expires_on, last_unit_cost FROM inventory_batch "
                        + "WHERE entity_id = ? AND sku_id = ? AND serial_code = ?",
                (rs, row) -> new BatchHeader(rs.getLong("id"), rs.getString("batch_code"),
                        rs.getString("serial_code"), rs.getDate("expires_on") == null
                                ? null : rs.getDate("expires_on").toLocalDate(),
                        rs.getBigDecimal("last_unit_cost")), entityId, skuId, serial).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Serial number is not registered for this SKU."));
    }

    private List<String> supplierReturnSerials(List<String> serialNumbers) {
        if (serialNumbers == null) {
            throw new IllegalArgumentException("Supplier-return serial selection is required.");
        }
        List<String> serials = serialNumbers.stream().map(value -> serial(value)).toList();
        if (serials.stream().distinct().count() != serials.size()) {
            throw new IllegalArgumentException("Supplier-return serial numbers must be distinct.");
        }
        return serials;
    }

    private List<SupplierReturnSourceLayer> supplierReturnSourceLayers(long entityId, long receiptId,
                                                                        int receiptLineNumber) {
        return jdbc.query("SELECT l.id, l.bin_id, l.sku_id, l.batch_id, b.batch_code, b.serial_code, "
                        + "l.source_movement_id, l.source_line_number, l.quantity_received, l.quantity_remaining, "
                        + "l.value_remaining, l.unit_cost FROM inventory_fifo_layer l "
                        + "JOIN inventory_batch b ON b.entity_id = l.entity_id AND b.sku_id = l.sku_id "
                        + "AND b.id = l.batch_id WHERE l.entity_id = ? AND l.source_receipt_id = ? "
                        + "AND l.source_receipt_line_number = ? ORDER BY l.id",
                (rs, row) -> new SupplierReturnSourceLayer(rs.getLong("id"), rs.getLong("bin_id"),
                        rs.getLong("sku_id"), rs.getLong("batch_id"), rs.getString("batch_code"),
                        rs.getString("serial_code"), rs.getLong("source_movement_id"),
                        rs.getInt("source_line_number"), rs.getBigDecimal("quantity_received"),
                        rs.getBigDecimal("quantity_remaining"), rs.getBigDecimal("value_remaining"),
                        rs.getBigDecimal("unit_cost")), entityId, receiptId, receiptLineNumber);
    }

    private void validateSupplierReturnSourceLayers(InventoryReceipt receipt, InventoryReceiptLine sourceLine,
                                                     InventoryMovement sourceMovement,
                                                     List<SupplierReturnSourceLayer> sourceLayers) {
        BigDecimal received = BigDecimal.ZERO;
        Set<String> serials = new HashSet<>();
        for (SupplierReturnSourceLayer layer : sourceLayers) {
            received = received.add(layer.quantityReceived());
            InventoryMovementLine movementLine = sourceMovement.lines().stream()
                    .filter(line -> line.lineNumber() == layer.sourceMovementLineNumber()).findFirst().orElse(null);
            BigDecimal originalValue = money(layer.quantityReceived().multiply(layer.unitCost()));
            if (layer.sourceMovementId() != sourceMovement.id() || movementLine == null
                    || layer.binId() != receipt.binId() || layer.skuId() != sourceLine.skuId()
                    || layer.quantityRemaining().compareTo(layer.quantityReceived()) > 0
                    || layer.valueRemaining().compareTo(originalValue) > 0
                    || layer.unitCost().compareTo(sourceLine.unitCost()) != 0
                    || movementLine.fromBinId() != null || !Objects.equals(movementLine.toBinId(), receipt.binId())
                    || movementLine.skuId() != sourceLine.skuId()
                    || movementLine.quantity().compareTo(layer.quantityReceived()) != 0
                    || movementLine.unitCost().compareTo(layer.unitCost()) != 0
                    || movementLine.extendedCost().compareTo(originalValue) != 0
                    || !movementLine.batchCode().equals(layer.batchCode())
                    || !Objects.equals(movementLine.serialCode(), layer.serialCode())) {
                throw new IllegalStateException("Receipt-line FIFO source lineage does not match its posted movement.");
            }
            if (layer.serialCode() != null && !serials.add(layer.serialCode())) {
                throw new IllegalStateException("Receipt-line FIFO source lineage repeats a serial layer.");
            }
        }
        if (received.compareTo(sourceLine.baseQuantity()) != 0) {
            throw new IllegalStateException("Receipt-line FIFO source quantities do not reconcile.");
        }
        if (sourceLine.serialNumbers().isEmpty()) {
            String expectedBatch = sourceLine.lotCode() == null ? BULK_BATCH : sourceLine.lotCode();
            if (sourceLayers.size() != 1 || sourceLayers.getFirst().serialCode() != null
                    || !sourceLayers.getFirst().batchCode().equals(expectedBatch)
                    || sourceLayers.getFirst().quantityReceived().compareTo(sourceLine.baseQuantity()) != 0) {
                throw new IllegalStateException("Receipt line has ambiguous original FIFO layers.");
            }
        } else if (sourceLayers.size() != sourceLine.serialNumbers().size()
                || !serials.equals(new HashSet<>(sourceLine.serialNumbers()))
                || sourceLayers.stream().anyMatch(layer -> layer.quantityReceived().compareTo(BigDecimal.ONE) != 0
                || !layer.batchCode().equals(layer.serialCode()))) {
            throw new IllegalStateException("Receipt-line serial FIFO source layers do not reconcile.");
        }
    }

    private List<SupplierReturnSourceLayer> selectSupplierReturnLayers(InventoryReceiptLine sourceLine,
                                                                        BigDecimal quantity,
                                                                        List<String> serials,
                                                                        List<SupplierReturnSourceLayer> layers) {
        if (sourceLine.serialNumbers().isEmpty()) {
            if (!serials.isEmpty()) {
                throw new IllegalArgumentException("Only serialized source lines accept serial selections.");
            }
            if (layers.size() != 1) {
                throw new IllegalStateException("Receipt line has ambiguous original FIFO layers.");
            }
            if (quantity.compareTo(layers.getFirst().quantityRemaining()) > 0) {
                throw new IllegalArgumentException("Supplier return exceeds the remaining original FIFO layer.");
            }
            return layers;
        }
        if (serials.isEmpty() || quantity.compareTo(BigDecimal.valueOf(serials.size())) != 0
                || !new HashSet<>(sourceLine.serialNumbers()).containsAll(serials)) {
            throw new IllegalArgumentException("Serialized supplier-return quantity must match source serials.");
        }
        List<SupplierReturnSourceLayer> selected = layers.stream()
                .filter(layer -> serials.contains(layer.serialCode())).toList();
        if (selected.size() != serials.size()) {
            throw new IllegalArgumentException("Requested serials are not on the original receipt line.");
        }
        return selected;
    }

    private void validateSupplierReturnLayerAvailability(long entityId, SupplierReturnSourceLayer layer,
                                                           BigDecimal quantity) {
        BalanceState balance = jdbc.query("SELECT on_hand, reserved, quality_held FROM inventory_balance "
                        + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ? AND batch_id = ?",
                (rs, row) -> new BalanceState(rs.getBigDecimal("on_hand"), rs.getBigDecimal("reserved"),
                        rs.getBigDecimal("quality_held")), entityId, layer.binId(), layer.skuId(), layer.batchId())
                .stream().findFirst().orElseThrow(() ->
                        new IllegalStateException("Original supplier-return layer has no stock balance."));
        if (balance.reserved().signum() > 0 || balance.held().signum() > 0
                || balance.onHand().compareTo(quantity) < 0
                || balance.onHand().subtract(balance.reserved()).subtract(balance.held()).compareTo(quantity) < 0) {
            throw new IllegalArgumentException("Original supplier-return layer is reserved, held, or unavailable.");
        }
    }

    private CostResult consumeSupplierReturnLayer(long entityId, SupplierReturnSourceLayer layer,
                                                   BigDecimal quantity) {
        validateSupplierReturnLayerAvailability(entityId, layer, quantity);
        if (layer.quantityRemaining().compareTo(quantity) < 0) {
            throw new IllegalArgumentException("Supplier return exceeds the remaining original FIFO layer.");
        }
        BigDecimal previousReturnedQuantity = supplierReturnLayerReturnedQuantity(entityId, layer.id());
        BigDecimal cumulativeReturnedQuantity = previousReturnedQuantity.add(quantity);
        if (previousReturnedQuantity.signum() < 0
                || cumulativeReturnedQuantity.compareTo(layer.quantityReceived()) > 0) {
            throw new IllegalStateException("Supplier-return allocations exceed the original FIFO layer quantity.");
        }
        BigDecimal originalValue = money(layer.quantityReceived().multiply(layer.unitCost()));
        BigDecimal valueBefore = cumulativeSupplierReturnValue(originalValue, previousReturnedQuantity,
                layer.quantityReceived());
        BigDecimal valueAfter = cumulativeSupplierReturnValue(originalValue, cumulativeReturnedQuantity,
                layer.quantityReceived());
        BigDecimal value = valueAfter.subtract(valueBefore);
        int changed = jdbc.update("UPDATE inventory_fifo_layer SET quantity_remaining = quantity_remaining - ?, "
                        + "value_remaining = value_remaining - ? WHERE entity_id = ? AND id = ? "
                        + "AND quantity_remaining >= ? AND value_remaining >= ?",
                quantity, value, entityId, layer.id(), quantity, value);
        if (changed != 1) {
            throw new IllegalStateException("Original supplier-return FIFO layer changed during posting.");
        }
        changed = jdbc.update("UPDATE inventory_balance SET on_hand = on_hand - ? WHERE entity_id = ? "
                        + "AND bin_id = ? AND sku_id = ? AND batch_id = ? AND on_hand >= ? "
                        + "AND on_hand - reserved - quality_held >= ?",
                quantity, entityId, layer.binId(), layer.skuId(), layer.batchId(), quantity, quantity);
        if (changed != 1) {
            throw new IllegalStateException("Inventory balance changed during supplier-return posting.");
        }
        BigDecimal unitCost = value.divide(quantity, 6, RoundingMode.HALF_UP);
        return new CostResult(quantity, value, unitCost);
    }

    private BigDecimal supplierReturnLayerReturnedQuantity(long entityId, long sourceLayerId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(quantity), 0) "
                        + "FROM inventory_supplier_return_allocation WHERE entity_id = ? AND source_layer_id = ?",
                BigDecimal.class, entityId, sourceLayerId);
    }

    private BigDecimal cumulativeSupplierReturnValue(BigDecimal originalValue, BigDecimal cumulativeQuantity,
                                                       BigDecimal originalQuantity) {
        return originalValue.multiply(cumulativeQuantity).divide(originalQuantity, 2, RoundingMode.HALF_UP);
    }

    private CostResult consumeBatch(long entityId, long binId, long skuId, long batchId,
                                    BigDecimal quantity, boolean reserved) {
        BigDecimal qty = positiveQuantity(quantity, "consumption quantity");
        BalanceState balance = jdbc.query("SELECT on_hand, reserved, quality_held FROM inventory_balance "
                        + "WHERE entity_id = ? AND bin_id = ? AND sku_id = ? AND batch_id = ? FOR UPDATE",
                (rs, row) -> new BalanceState(rs.getBigDecimal("on_hand"), rs.getBigDecimal("reserved"),
                        rs.getBigDecimal("quality_held")),
                entityId, binId, skuId, batchId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No stock balance exists for this batch."));
        BigDecimal available = reserved ? balance.reserved()
                : balance.onHand().subtract(balance.reserved()).subtract(balance.held());
        if (available.compareTo(qty) < 0) {
            throw new IllegalArgumentException("Insufficient available quantity in the selected stock batch.");
        }
        BigDecimal remaining = qty;
        BigDecimal value = BigDecimal.ZERO.setScale(2);
        List<LayerState> layers = jdbc.query("SELECT id, quantity_remaining, value_remaining, unit_cost "
                        + "FROM inventory_fifo_layer WHERE entity_id = ? AND bin_id = ? AND sku_id = ? "
                        + "AND batch_id = ? AND quantity_remaining > 0 ORDER BY received_at, id FOR UPDATE",
                (rs, row) -> new LayerState(rs.getLong("id"), rs.getBigDecimal("quantity_remaining"),
                        rs.getBigDecimal("value_remaining"), rs.getBigDecimal("unit_cost")),
                entityId, binId, skuId, batchId);
        for (LayerState layer : layers) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal take = remaining.min(layer.quantity());
            BigDecimal layerValue = take.compareTo(layer.quantity()) == 0 ? layer.value()
                    : money(layer.value().multiply(take).divide(layer.quantity(), 12, RoundingMode.HALF_UP));
            BigDecimal nextQuantity = layer.quantity().subtract(take);
            BigDecimal nextValue = layer.value().subtract(layerValue);
            jdbc.update("UPDATE inventory_fifo_layer SET quantity_remaining = ?, value_remaining = ? WHERE id = ?",
                    nextQuantity, nextValue, layer.id());
            value = value.add(layerValue);
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            throw new IllegalStateException("Inventory quantity and FIFO layers are inconsistent.");
        }
        int changed = jdbc.update("UPDATE inventory_balance SET on_hand = on_hand - ?, "
                        + "reserved = reserved - ? WHERE entity_id = ? AND bin_id = ? AND sku_id = ? "
                        + "AND batch_id = ? AND on_hand >= ? AND reserved >= ?",
                qty, reserved ? qty : BigDecimal.ZERO, entityId, binId, skuId, batchId,
                qty, reserved ? qty : BigDecimal.ZERO);
        if (changed != 1) {
            throw new IllegalStateException("Inventory balance changed during a serialized stock operation.");
        }
        BigDecimal roundedValue = value.setScale(2, RoundingMode.HALF_UP);
        BigDecimal unitCost = roundedValue.divide(qty, 6, RoundingMode.HALF_UP);
        return new CostResult(qty, roundedValue, unitCost);
    }

    private record BalanceState(BigDecimal onHand, BigDecimal reserved, BigDecimal held) {}
    private record LayerState(long id, BigDecimal quantity, BigDecimal value, BigDecimal unitCost) {}
    private record SupplierReturnHeader(long supplierReturnId, long receiptId, int receiptLineNumber,
                                        long movementId, BigDecimal quantity, LocalDate returnedOn, String reason) {}
    private record SupplierReturnSourceLayer(long id, long binId, long skuId, long batchId, String batchCode,
                                             String serialCode, long sourceMovementId,
                                             int sourceMovementLineNumber, BigDecimal quantityReceived,
                                             BigDecimal quantityRemaining, BigDecimal valueRemaining,
                                             BigDecimal unitCost) {}

    private void documentHistory(long entityId, String type, long id, String from, String to,
                                 Actor actor, String reason) {
        Integer revision = jdbc.queryForObject("SELECT COALESCE(MAX(revision), 0) + 1 "
                        + "FROM inventory_document_history WHERE entity_id = ? AND document_type = ? AND document_id = ?",
                Integer.class, entityId, type, id);
        jdbc.update("INSERT INTO inventory_document_history (entity_id, document_type, document_id, revision, "
                        + "from_status, to_status, changed_by, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, type, id, revision, from, to, actor.id(), reason);
    }

    private InventoryMovement findMovement(long entityId, String sourceType, String sourceReference) {
        Long id = jdbc.query("SELECT id FROM inventory_movement WHERE entity_id = ? AND source_type = ? "
                        + "AND source_reference = ?",
                (rs, row) -> rs.getLong(1), entityId, sourceType, sourceReference).stream().findFirst().orElse(null);
        return id == null ? null : loadMovement(entityId, id);
    }

    private SupplierReturnHeader supplierReturnHeader(long entityId, long supplierReturnId) {
        return jdbc.query("SELECT supplier_return_id, inventory_receipt_id, receipt_line_number, movement_id, "
                        + "quantity, returned_on, reason FROM inventory_supplier_return "
                        + "WHERE entity_id = ? AND supplier_return_id = ?",
                (rs, row) -> new SupplierReturnHeader(rs.getLong("supplier_return_id"),
                        rs.getLong("inventory_receipt_id"), rs.getInt("receipt_line_number"),
                        rs.getLong("movement_id"), rs.getBigDecimal("quantity"),
                        rs.getDate("returned_on").toLocalDate(), rs.getString("reason")),
                entityId, supplierReturnId).stream().findFirst().orElse(null);
    }

    private InventorySupplierReturnResult supplierReturnResult(long entityId, SupplierReturnHeader header) {
        InventoryMovement movement = findMovement(entityId, "SUPPLIER_RETURN",
                Long.toString(header.supplierReturnId()));
        if (movement == null || movement.id() != header.movementId()
                || !movement.movementDate().equals(header.returnedOn())
                || !movement.description().equals(header.reason())) {
            throw new IllegalStateException("Supplier-return record has no matching physical movement.");
        }
        List<InventorySupplierReturnAllocation> allocations = jdbc.query(
                "SELECT a.source_layer_id, a.movement_line_number, b.batch_code, b.serial_code, a.quantity, "
                        + "a.unit_cost, a.extended_cost FROM inventory_supplier_return_allocation a "
                        + "JOIN inventory_fifo_layer l ON l.entity_id = a.entity_id "
                        + "AND l.id = a.source_layer_id AND l.source_receipt_id = ? "
                        + "AND l.source_receipt_line_number = ? JOIN inventory_batch b ON b.entity_id = l.entity_id "
                        + "AND b.sku_id = l.sku_id AND b.id = l.batch_id WHERE a.entity_id = ? "
                        + "AND a.supplier_return_id = ? AND a.movement_id = ? ORDER BY a.movement_line_number",
                (rs, row) -> new InventorySupplierReturnAllocation(rs.getLong("source_layer_id"),
                        rs.getInt("movement_line_number"), rs.getString("batch_code"),
                        rs.getString("serial_code"), rs.getBigDecimal("quantity"),
                        rs.getBigDecimal("unit_cost"), rs.getBigDecimal("extended_cost")),
                header.receiptId(), header.receiptLineNumber(), entityId,
                header.supplierReturnId(), header.movementId());
        BigDecimal quantity = BigDecimal.ZERO;
        BigDecimal extendedCost = BigDecimal.ZERO.setScale(2);
        for (InventorySupplierReturnAllocation allocation : allocations) {
            InventoryMovementLine line = movement.lines().stream()
                    .filter(item -> item.lineNumber() == allocation.movementLineNumber()).findFirst().orElse(null);
            if (line == null || line.quantity().compareTo(allocation.quantity()) != 0
                    || line.unitCost().compareTo(allocation.unitCost()) != 0
                    || line.extendedCost().compareTo(allocation.extendedCost()) != 0
                    || !line.batchCode().equals(allocation.batchCode())
                    || !Objects.equals(line.serialCode(), allocation.serialCode())) {
                throw new IllegalStateException("Supplier-return source allocation does not match its movement line.");
            }
            quantity = quantity.add(allocation.quantity());
            extendedCost = extendedCost.add(allocation.extendedCost());
        }
        if (allocations.isEmpty() || allocations.size() != movement.lines().size()
                || quantity.compareTo(header.quantity()) != 0) {
            throw new IllegalStateException("Supplier-return source allocations do not reconcile.");
        }
        return new InventorySupplierReturnResult(entityId, header.supplierReturnId(), header.receiptId(),
                header.receiptLineNumber(), header.movementId(), quantity, extendedCost,
                header.returnedOn(), allocations);
    }

    private void verifySupplierReturnRetry(SupplierReturnHeader prior, InventorySupplierReturnResult result,
                                           long receiptId, int receiptLineNumber, BigDecimal quantity,
                                           LocalDate returnedOn, String reason, List<String> serials) {
        Set<String> priorSerials = result.allocations().stream().map(InventorySupplierReturnAllocation::serialCode)
                .filter(Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        if (prior.receiptId() != receiptId || prior.receiptLineNumber() != receiptLineNumber
                || prior.quantity().compareTo(quantity) != 0 || !prior.returnedOn().equals(returnedOn)
                || !prior.reason().equals(reason) || !priorSerials.equals(new HashSet<>(serials))) {
            throw new IllegalArgumentException("Supplier-return ID already belongs to a different request.");
        }
    }

    /** Identifies an issued physical selection independently of FIFO layer splitting. */
    private record IssueSelection(long skuId, String lotCode, String serialCode, String memo) {}

    /** Rejects a reused issue key unless its normalized physical request matches the event. */
    private void verifyIssueRetry(InventoryMovement prior, long binId, LocalDate date,
                                  String description, List<ReceiptItem> items) {
        Map<Long, TrackingPolicy> policies = new HashMap<>();
        Map<IssueSelection, BigDecimal> expected = new HashMap<>();
        Map<IssueSelection, BigDecimal> actual = new HashMap<>();
        for (ReceiptItem item : items) {
            policies.put(item.sku().id(), item.sku().trackingPolicy());
            if (item.sku().trackingPolicy() == TrackingPolicy.SERIAL) {
                for (String serial : item.serials()) {
                    expected.merge(new IssueSelection(item.sku().id(), null, serial, item.memo()),
                            BigDecimal.ONE, BigDecimal::add);
                }
            } else {
                expected.merge(new IssueSelection(item.sku().id(), item.lotCode(), null, item.memo()),
                        item.baseQuantity(), BigDecimal::add);
            }
        }
        boolean matches = prior.movementDate().equals(date) && prior.description().equals(description);
        for (InventoryMovementLine line : prior.lines()) {
            TrackingPolicy policy = policies.get(line.skuId());
            matches &= Objects.equals(line.fromBinId(), binId) && policy != null;
            actual.merge(new IssueSelection(line.skuId(), policy == TrackingPolicy.LOT
                            ? line.batchCode() : null, line.serialCode(), line.memo()),
                    line.quantity(), BigDecimal::add);
        }
        if (!matches || !expected.keySet().equals(actual.keySet())
                || expected.entrySet().stream().anyMatch(entry ->
                entry.getValue().compareTo(actual.get(entry.getKey())) != 0)) {
            throw new IllegalArgumentException("Issue reference was already used for a different request.");
        }
    }

    /** Compares the effective physical request against immutable adjustment snapshots. */
    private void verifyAdjustmentRetry(InventoryMovement prior, long entityId, long binId, CatalogSku sku,
                                       BigDecimal quantity, int sign, BigDecimal unitCost, LocalDate date,
                                       String lotCode, LocalDate expiresOn, List<String> serials, String reason) {
        boolean matches = prior.movementDate().equals(date);
        Set<String> actualSerials = new HashSet<>();
        BigDecimal actualQuantity = BigDecimal.ZERO;
        for (InventoryMovementLine line : prior.lines()) {
            matches &= line.skuId() == sku.id() && line.memo().equals(reason);
            matches &= sign > 0 ? Objects.equals(line.toBinId(), binId) && line.fromBinId() == null
                    : Objects.equals(line.fromBinId(), binId) && line.toBinId() == null;
            actualQuantity = actualQuantity.add(line.quantity());
            if (sign > 0) {
                matches &= line.unitCost().compareTo(unitCost) == 0;
            }
            if (sku.trackingPolicy() == TrackingPolicy.LOT) {
                matches &= Objects.equals(line.batchCode(), lotCode);
                if (sign > 0 && line.skuId() == sku.id()) {
                    BatchHeader original = batch(entityId, sku.id(), batchId(entityId, sku.id(), line.batchCode()));
                    matches &= Objects.equals(original.expiresOn(), expiresOn);
                }
            }
            if (line.serialCode() != null) {
                actualSerials.add(line.serialCode());
            }
        }
        if (!matches || actualQuantity.compareTo(quantity) != 0 || !actualSerials.equals(new HashSet<>(serials))) {
            throw new IllegalArgumentException("Adjustment reference was already used for a different request.");
        }
    }

    private InventoryWarehouse warehouse(Actor actor, long entityId, long warehouseId, boolean activeRequired) {
        InventoryWarehouse warehouse = jdbc.query("SELECT * FROM inventory_warehouse WHERE entity_id = ? AND id = ?",
                WAREHOUSE_ROW, entityId, warehouseId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory warehouse not found."));
        if (activeRequired && !warehouse.active()) {
            throw new IllegalArgumentException("The selected inventory warehouse is inactive.");
        }
        return warehouse;
    }

    private InventoryBin bin(Actor actor, long entityId, long binId, boolean activeRequired) {
        InventoryBin bin = jdbc.query("SELECT b.*, w.code AS warehouse_code FROM inventory_bin b "
                        + "JOIN inventory_warehouse w ON w.entity_id = b.entity_id AND w.id = b.warehouse_id "
                        + "WHERE b.entity_id = ? AND b.id = ?",
                BIN_ROW, entityId, binId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Inventory bin not found."));
        if (activeRequired && (!bin.active() || !warehouse(actor, entityId, bin.warehouseId(), true).active())) {
            throw new IllegalArgumentException("The selected inventory bin or warehouse is inactive.");
        }
        return bin;
    }

    private void authorizeRead(Actor actor, long entityId) {
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may change inventory.");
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
            throw new IllegalStateException("Database did not return an inventory identifier.");
        }
        return id.longValue();
    }

    private void audit(Actor actor, String message) {
        platform.recordAuditEvent(actor, message);
    }

    private static BigDecimal positiveQuantity(BigDecimal value, String field) {
        if (value == null || value.signum() <= 0 || value.scale() > 6 || value.compareTo(MAX_QUANTITY) > 0) {
            throw new IllegalArgumentException(field + " must be positive, at most " + MAX_QUANTITY
                    + ", with at most six decimal places.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal nonnegativeQuantity(BigDecimal value, String field) {
        if (value == null || value.signum() < 0 || value.scale() > 6 || value.compareTo(MAX_QUANTITY) > 0) {
            throw new IllegalArgumentException(field + " must be nonnegative, at most " + MAX_QUANTITY
                    + ", with at most six decimal places.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    private static BigDecimal nonnegativeCost(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.scale() > 6 || value.compareTo(MAX_UNIT_COST) > 0) {
            throw new IllegalArgumentException("Unit cost must be nonnegative, at most " + MAX_UNIT_COST
                    + ", with at most six decimal places.");
        }
        return value.setScale(6, RoundingMode.UNNECESSARY);
    }

    /**
     * Preserves cent rounding and checks the existing per-layer/line persistence bound.
     * @param value exact value before the established HALF_UP cent rounding
     * @return representable rounded value; aggregate reports do not use this scalar limit
     * @throws IllegalArgumentException if the rounded value cannot fit a captured layer or line
     */
    private static BigDecimal money(BigDecimal value) {
        BigDecimal rounded = value.setScale(2, RoundingMode.HALF_UP);
        if (rounded.abs().compareTo(MAX_LINE_VALUE) > 0) {
            throw new IllegalArgumentException("Inventory line value exceeds " + MAX_LINE_VALUE + ".");
        }
        return rounded;
    }

    /**
     * Validates generated physical event keys without narrowing accepted business reference lengths.
     * @param value derived reference, including its source prefix or event suffix
     * @return canonical event reference fitting the existing 40-character column
     * @throws IllegalArgumentException if the generated value is malformed or too long
     */
    private static String movementReference(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!MOVEMENT_REFERENCE.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Movement reference must contain 1–40 uppercase letters, digits, '_' or '-'.");
        }
        return normalized;
    }

    private static String code(String value, String field) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(normalized).matches()) {
            throw new IllegalArgumentException(field + " must contain 1–20 uppercase letters, digits, '_' or '-'.");
        }
        return normalized;
    }

    private static String requiredLotCode(String value) {
        String normalized = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!LOT.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Lot code must contain 1–60 uppercase letters, digits, '.', '_' or '-'.");
        }
        return normalized;
    }

    private static String requiredBatchCode(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Inventory batch code is required.");
        }
        return value;
    }

    /** Uses the receipt lot grammar for optional reservation and issue selections. */
    private static String optionalLotCode(String value) {
        return value == null || value.isBlank() ? null : requiredLotCode(value);
    }

    private static String serial(String value) {
        String normalized = value == null ? "" : value.strip();
        if (!SERIAL.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Serial number must contain 1–60 letters, digits, '.', '_' or '-'.");
        }
        return normalized;
    }

    private static List<String> normalizeSerials(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> serials = values.stream().map(JdbcInventoryService::serial).toList();
        if (new HashSet<>(serials).size() != serials.size()) {
            throw new IllegalArgumentException("Serial numbers must be unique within a movement line.");
        }
        return serials;
    }

    private static String requiredUnit(String value) {
        String unit = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        if (!unit.matches("[A-Z0-9][A-Z0-9_-]{0,11}")) {
            throw new IllegalArgumentException("A valid Catalog unit code is required.");
        }
        return unit;
    }

    private static String required(String value, int maxLength, String field) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.isEmpty() || normalized.length() > maxLength) {
            throw new IllegalArgumentException(field + " is required and must be at most " + maxLength + " characters.");
        }
        return normalized;
    }

    private static String optionalText(String value, int maxLength, String fallback) {
        String normalized = value == null ? "" : value.strip();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException("Inventory memo must be at most " + maxLength + " characters.");
        }
        return normalized.isEmpty() ? fallback : normalized;
    }

    private static LocalDate requiredDate(LocalDate value, String field) {
        if (value == null) {
            throw new IllegalArgumentException(field + " is required.");
        }
        return value;
    }

    private static void validateSearch(String text, int page, int size) {
        if (text == null || text.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Invalid inventory search filters.");
        }
    }

    private static String optionalStatus(String status, Set<String> allowed) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalized = status.strip().toUpperCase(Locale.ROOT);
        if (!allowed.contains(normalized)) {
            throw new IllegalArgumentException("Invalid inventory document status.");
        }
        return normalized;
    }

    private <T> InventoryPage<T> documentPage(List<Long> ids, int size, int page, Function<Long, T> lookup) {
        boolean hasNext = ids.size() > size && page < 1000;
        List<T> documents = ids.subList(0, Math.min(size, ids.size())).stream().map(lookup).toList();
        return new InventoryPage<>(documents, hasNext);
    }

    /** Entity-scoped SKU/batch identity used to reconcile on-hand evidence. */
    private record StockIdentity(long skuId, long batchId) {}

    /** Quantity and carrying value used while reconstructing and checking stock positions. */
    private record InventoryPosition(BigDecimal quantity, BigDecimal value) {
        private static final InventoryPosition ZERO = new InventoryPosition(BigDecimal.ZERO, BigDecimal.ZERO);

        /** Adds signed movement deltas without rounding stored source values. */
        private InventoryPosition add(BigDecimal quantityChange, BigDecimal valueChange) {
            return new InventoryPosition(quantity.add(quantityChange), value.add(valueChange));
        }

        /** Adds another position's exact quantity and carrying value. */
        private InventoryPosition add(InventoryPosition other) {
            return add(other.quantity(), other.value());
        }
    }

    /** Signed, per-date movement totals for one SKU/batch identity. */
    private record MovementChange(LocalDate date, long skuId, long batchId,
                                  BigDecimal quantityChange, BigDecimal valueChange) {}
}
