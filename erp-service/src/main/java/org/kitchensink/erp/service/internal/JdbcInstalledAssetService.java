// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.fulfillment.api.FulfillmentService;
import org.kitchensink.erp.fulfillment.api.FulfillmentStockEffect;
import org.kitchensink.erp.fulfillment.api.Shipment;
import org.kitchensink.erp.fulfillment.api.StockEffectType;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.InventoryTraceEntry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderLine;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetHistoryEntry;
import org.kitchensink.erp.service.api.InstalledAssetPage;
import org.kitchensink.erp.service.api.InstalledAssetRegistrationRequest;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.InstalledAssetSnapshot;
import org.kitchensink.erp.service.api.WarrantyCoverageCalculator;
import org.kitchensink.erp.service.api.WarrantyCoverageResult;
import org.kitchensink.erp.service.api.WarrantyEvaluationRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for evidence-backed installed assets and non-posting warranty queries. */
public class JdbcInstalledAssetService implements InstalledAssetService {
    private static final String HEADER_COLUMNS = "entity_id, id, request_key, customer_account_id, customer_reference, "
            + "customer_name, sku_id, sku_code, sku_name, serial_code, source_sales_order_id, "
            + "source_sales_order_reference, source_shipment_id, source_shipment_reference, coverage_starts_on, "
            + "coverage_ends_on_inclusive, warranty_evidence_reference, registered_at";
    private static final RowMapper<AssetHeader> HEADER_MAPPER = (rs, row) -> new AssetHeader(
            rs.getLong("entity_id"), rs.getLong("id"), rs.getString("request_key"),
            rs.getLong("customer_account_id"), rs.getString("customer_reference"), rs.getString("customer_name"),
            rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("sku_name"),
            rs.getString("serial_code"), rs.getLong("source_sales_order_id"),
            rs.getString("source_sales_order_reference"), rs.getLong("source_shipment_id"),
            rs.getString("source_shipment_reference"), rs.getDate("coverage_starts_on").toLocalDate(),
            rs.getDate("coverage_ends_on_inclusive").toLocalDate(),
            rs.getString("warranty_evidence_reference"), Instant.parse(rs.getString("registered_at")));

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final CrmService crm;
    private final SalesService sales;
    private final FulfillmentService fulfillment;
    private final InventoryService inventory;
    private final Clock clock;
    private final WarrantyCoverageCalculator warranty = new WarrantyCoverageCalculator();

    /** Creates the adapter using public source contracts and an injected clock. */
    public JdbcInstalledAssetService(JdbcTemplate jdbc, PlatformService platform, CatalogService catalog,
                                     CrmService crm, SalesService sales, FulfillmentService fulfillment,
                                     InventoryService inventory, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.crm = Objects.requireNonNull(crm, "crm");
        this.sales = Objects.requireNonNull(sales, "sales");
        this.fulfillment = Objects.requireNonNull(fulfillment, "fulfillment");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public InstalledAsset registerFromDeliveredShipment(Actor actor, long entityId,
                                                        InstalledAssetRegistrationRequest request) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(request, "request");
        lockEntityForAssetWrite(entityId);

        AssetHeader existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            InstalledAsset persisted = loadAsset(entityId, existing.id());
            if (!matches(persisted, request)) {
                throw new IllegalArgumentException("Installed asset request key was already used with different content");
            }
            return persisted;
        }
        SourceSnapshot source = resolveSource(actor, entityId, request);
        if (findBySerial(entityId, source.sku().id(), request.serialCode()) != null) {
            throw new IllegalArgumentException("This serialized SKU is already registered as installed equipment");
        }
        Instant registeredAt = clock.instant();
        long assetId;
        try {
            assetId = insertAsset(entityId, request, source, actor.id(), registeredAt);
        } catch (DuplicateKeyException exception) {
            AssetHeader concurrent = findByRequestKey(entityId, request.requestKey());
            if (concurrent != null) {
                InstalledAsset persisted = loadAsset(entityId, concurrent.id());
                if (matches(persisted, request)) {
                    return persisted;
                }
                throw new IllegalArgumentException("Installed asset request key was already used with different content",
                        exception);
            }
            throw new IllegalArgumentException("This serialized SKU was registered concurrently", exception);
        }
        insertExclusions(entityId, assetId, request.excludedIssueCodes());
        insertEvent(entityId, assetId, 1, "REGISTERED",
                "Registered from delivered shipment " + source.shipment().reference(), actor.id(), registeredAt);
        platform.recordAuditEvent(actor, "Service asset registered: " + source.sku().sku() + "/" + request.serialCode());
        return loadAsset(entityId, assetId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public InstalledAsset installedAsset(Actor actor, long entityId, long assetId) {
        requireEntityAccess(actor, entityId);
        if (assetId < 1) {
            throw new IllegalArgumentException("Installed asset identifier must be positive");
        }
        return loadAsset(entityId, assetId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public InstalledAssetPage searchInstalledAssets(Actor actor, long entityId, String text, int page, int size) {
        requireEntityAccess(actor, entityId);
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Installed asset search is outside its supported page bounds");
        }
        String filter = text == null ? "" : text.strip();
        if (filter.length() > 100) {
            throw new IllegalArgumentException("Installed asset search text must not exceed 100 characters");
        }
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (!filter.isEmpty()) {
            String pattern = "%" + escapeLike(filter.toUpperCase(Locale.ROOT)) + "%";
            where.append(" AND (UPPER(serial_code) LIKE ? ESCAPE '!' OR UPPER(sku_code) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(sku_name) LIKE ? ESCAPE '!' OR UPPER(customer_reference) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(customer_name) LIKE ? ESCAPE '!' OR UPPER(source_sales_order_reference) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(source_shipment_reference) LIKE ? ESCAPE '!')");
            for (int i = 0; i < 7; i++) {
                parameters.add(pattern);
            }
        }
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size + 1);
        pageParameters.add((long) page * size);
        List<Long> ids = jdbc.query("SELECT id FROM service_installed_asset" + where
                        + " ORDER BY sku_code, serial_code, id LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), pageParameters.toArray());
        boolean hasNext = ids.size() > size;
        List<InstalledAsset> entries = ids.stream().limit(size).map(id -> loadAsset(entityId, id)).toList();
        return new InstalledAssetPage(entries, page, size, hasNext);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public WarrantyCoverageResult evaluateWarranty(Actor actor, long entityId, long assetId,
                                                   LocalDate ticketOpenedOn, String issueCode) {
        InstalledAsset asset = installedAsset(actor, entityId, assetId);
        InstalledAssetSnapshot snapshot = asset.snapshot();
        WarrantyEvaluationRequest request = new WarrantyEvaluationRequest(snapshot.entityId(),
                snapshot.customerAccountId(), snapshot.skuId(), snapshot.serialCode(), ticketOpenedOn, issueCode);
        return warranty.evaluate(snapshot, request);
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may register installed equipment");
        }
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        if (entityId < 1 || platform.legalEntity(actor, entityId).id() != entityId) {
            throw new IllegalArgumentException("Legal entity does not exist");
        }
    }

    private SourceSnapshot resolveSource(Actor actor, long entityId, InstalledAssetRegistrationRequest request) {
        Shipment shipment = fulfillment.shipment(actor, entityId, request.sourceShipmentId());
        if (shipment.entityId() != entityId || shipment.id() != request.sourceShipmentId()
                || !"DELIVERED".equals(shipment.status())) {
            throw new IllegalArgumentException("Installed equipment must come from a delivered shipment in this entity");
        }
        SalesOrder order = sales.order(actor, entityId, shipment.salesOrderId());
        if (order.entityId() != entityId || order.id() != shipment.salesOrderId()
                || !Objects.equals(order.reference(), shipment.salesOrderReference())) {
            throw new IllegalArgumentException("Shipment Sales order reference is inconsistent");
        }
        CrmAccount customer = crm.account(actor, entityId, order.accountId());
        if (customer.entityId() != entityId || customer.id() != order.accountId()
                || customer.reference() == null || customer.reference().isBlank()
                || customer.name() == null || customer.name().isBlank()) {
            throw new IllegalArgumentException("Shipment buyer is not a valid CRM account in this entity");
        }

        List<FulfillmentStockEffect> matchingEffects = fulfillment.shipmentStockEffects(actor, entityId, shipment.id())
                .stream().filter(effect -> request.serialCode().equals(effect.serialCode()))
                .filter(effect -> effect.type() == StockEffectType.SHIPMENT_ISSUE)
                .toList();
        if (matchingEffects.size() != 1) {
            throw new IllegalArgumentException("Shipment does not contain one unique physical issue for this serial");
        }
        FulfillmentStockEffect effect = matchingEffects.getFirst();
        if (effect.entityId() != entityId || effect.shipmentId() != shipment.id() || effect.returnId() != null
                || effect.quantity() == null || effect.quantity().compareTo(BigDecimal.ONE) != 0
                || effect.stockQuantityChange() == null || effect.stockQuantityChange().signum() >= 0
                || effect.sourceIssueMovementId() != effect.inventoryMovementId()
                || effect.sourceIssueMovementLineNumber() != effect.inventoryMovementLineNumber()) {
            throw new IllegalArgumentException("Shipment issue does not match one serialized base unit");
        }
        SalesOrderLine orderLine = order.lines().stream()
                .filter(line -> line.lineNumber() == effect.salesLineNumber() && line.skuId() == effect.skuId())
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Shipment issue does not match a Sales order line"));
        CatalogSku sku = catalog.sku(actor, entityId, effect.skuId());
        if (sku.entityId() != entityId || sku.id() != effect.skuId() || sku.trackingPolicy() != TrackingPolicy.SERIAL
                || !sku.sku().equals(effect.sku()) || !sku.sku().equals(orderLine.skuCode())
                || !sku.unitCode().equals(effect.unitCode()) || !sku.unitCode().equals(orderLine.unitCode())) {
            throw new IllegalArgumentException("Shipment issue, Sales line and serial-tracked Catalog SKU do not match");
        }
        verifyLatestInventoryTrace(actor, entityId, request.serialCode(), sku, effect);
        return new SourceSnapshot(shipment, order, customer, sku);
    }

    private void verifyLatestInventoryTrace(Actor actor, long entityId, String serialCode,
                                            CatalogSku sku, FulfillmentStockEffect effect) {
        List<InventoryTraceEntry> entries = inventory.traceBatch(actor, entityId, sku.id(), serialCode, 0, 100)
                .entries();
        if (entries.isEmpty()) {
            throw new IllegalArgumentException("Inventory has no physical trace for the shipped serial");
        }
        InventoryTraceEntry latest = entries.getFirst();
        InventoryMovementLine line = latest.line();
        if (latest.entityId() != entityId || latest.movementId() != effect.inventoryMovementId()
                || line.lineNumber() != effect.inventoryMovementLineNumber() || line.skuId() != sku.id()
                || !serialCode.equals(line.serialCode()) || line.quantity().compareTo(BigDecimal.ONE) != 0) {
            throw new IllegalArgumentException("The delivered shipment is not the latest Inventory event for this serial");
        }
    }

    private AssetHeader findByRequestKey(long entityId, String requestKey) {
        List<AssetHeader> matches = jdbc.query("SELECT " + HEADER_COLUMNS + " FROM service_installed_asset"
                        + " WHERE entity_id = ? AND request_key = ? FOR UPDATE",
                HEADER_MAPPER, entityId, requestKey);
        return matches.isEmpty() ? null : matches.getFirst();
    }

    private void lockEntityForAssetWrite(long entityId) {
        try {
            jdbc.update("INSERT INTO service_asset_entity_write_lock (entity_id) VALUES (?)", entityId);
        } catch (DuplicateKeyException ignored) {
            // The persistent entity row is the serialization point for all asset registrations in this entity.
        }
        Long lockedEntityId = jdbc.queryForObject("SELECT entity_id FROM service_asset_entity_write_lock"
                + " WHERE entity_id = ? FOR UPDATE", Long.class, entityId);
        if (lockedEntityId == null || lockedEntityId != entityId) {
            throw new IllegalStateException("Could not acquire the Service asset write lock");
        }
    }

    private Long findBySerial(long entityId, long skuId, String serialCode) {
        List<Long> ids = jdbc.query("SELECT id FROM service_installed_asset"
                        + " WHERE entity_id = ? AND sku_id = ? AND serial_code = ?",
                (rs, row) -> rs.getLong("id"), entityId, skuId, serialCode);
        return ids.isEmpty() ? null : ids.getFirst();
    }

    private boolean matches(InstalledAsset existing, InstalledAssetRegistrationRequest request) {
        InstalledAssetSnapshot snapshot = existing.snapshot();
        return snapshot.sourceShipmentId() == request.sourceShipmentId()
                && snapshot.serialCode().equals(request.serialCode())
                && snapshot.coverageStartsOn().equals(request.coverageStartsOn())
                && snapshot.coverageEndsOnInclusive().equals(request.coverageEndsOnInclusive())
                && snapshot.excludedIssueCodes().equals(request.excludedIssueCodes())
                && existing.warrantyEvidenceReference().equals(request.warrantyEvidenceReference());
    }

    private long insertAsset(long entityId, InstalledAssetRegistrationRequest request, SourceSnapshot source,
                             String actorId, Instant registeredAt) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO service_installed_asset"
                    + " (entity_id, request_key, customer_account_id, customer_reference, customer_name, sku_id,"
                    + " sku_code, sku_name, serial_code, source_sales_order_id, source_sales_order_reference,"
                    + " source_shipment_id, source_shipment_reference, coverage_starts_on, coverage_ends_on_inclusive,"
                    + " warranty_evidence_reference, registered_by, registered_at)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    new String[] {"ID"});
            statement.setLong(1, entityId);
            statement.setString(2, request.requestKey());
            statement.setLong(3, source.customer().id());
            statement.setString(4, source.customer().reference());
            statement.setString(5, source.customer().name());
            statement.setLong(6, source.sku().id());
            statement.setString(7, source.sku().sku());
            statement.setString(8, source.sku().name());
            statement.setString(9, request.serialCode());
            statement.setLong(10, source.order().id());
            statement.setString(11, source.order().reference());
            statement.setLong(12, source.shipment().id());
            statement.setString(13, source.shipment().reference());
            statement.setDate(14, Date.valueOf(request.coverageStartsOn()));
            statement.setDate(15, Date.valueOf(request.coverageEndsOnInclusive()));
            statement.setString(16, request.warrantyEvidenceReference());
            statement.setString(17, actorId);
            statement.setString(18, registeredAt.toString());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return an installed asset identifier");
        }
        return generatedId.longValue();
    }

    private void insertExclusions(long entityId, long assetId, Set<String> exclusions) {
        exclusions.stream().sorted().forEach(code -> jdbc.update("INSERT INTO service_installed_asset_exclusion"
                        + " (entity_id, asset_id, issue_code) VALUES (?, ?, ?)", entityId, assetId, code));
    }

    private void insertEvent(long entityId, long assetId, int eventNumber, String eventType, String detail,
                             String actorId, Instant occurredAt) {
        jdbc.update("INSERT INTO service_installed_asset_event"
                        + " (entity_id, asset_id, event_number, event_type, detail, actor_id, occurred_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)",
                entityId, assetId, eventNumber, eventType, detail, actorId, occurredAt.toString());
    }

    private InstalledAsset loadAsset(long entityId, long assetId) {
        AssetHeader header = findHeader(entityId, assetId, false);
        Set<String> exclusions = Set.copyOf(jdbc.query("SELECT issue_code FROM service_installed_asset_exclusion"
                        + " WHERE entity_id = ? AND asset_id = ? ORDER BY issue_code",
                (rs, row) -> rs.getString("issue_code"), entityId, assetId));
        List<InstalledAssetHistoryEntry> history = jdbc.query("SELECT event_number, event_type, detail, actor_id, occurred_at"
                        + " FROM service_installed_asset_event WHERE entity_id = ? AND asset_id = ? ORDER BY event_number",
                (rs, row) -> new InstalledAssetHistoryEntry(rs.getInt("event_number"), rs.getString("event_type"),
                        rs.getString("detail"), rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at"))),
                entityId, assetId);
        InstalledAssetSnapshot snapshot = new InstalledAssetSnapshot(header.entityId(), header.customerAccountId(),
                header.skuId(), header.serialCode(), header.sourceSalesOrderId(), header.sourceShipmentId(),
                header.coverageStartsOn(), header.coverageEndsOnInclusive(), exclusions);
        return new InstalledAsset(header.id(), snapshot, header.customerReference(), header.customerName(),
                header.skuCode(), header.skuName(), header.sourceSalesOrderReference(),
                header.sourceShipmentReference(), header.warrantyEvidenceReference(), header.registeredAt(), history);
    }

    private AssetHeader findHeader(long entityId, long assetId, boolean forUpdate) {
        String sql = "SELECT " + HEADER_COLUMNS + " FROM service_installed_asset WHERE entity_id = ? AND id = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        try {
            return jdbc.queryForObject(sql, HEADER_MAPPER, entityId, assetId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Installed asset does not exist for this legal entity", exception);
        }
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record SourceSnapshot(Shipment shipment, SalesOrder order, CrmAccount customer, CatalogSku sku) {}

    private record AssetHeader(long entityId, long id, String requestKey, long customerAccountId,
                               String customerReference, String customerName, long skuId, String skuCode,
                               String skuName, String serialCode, long sourceSalesOrderId,
                               String sourceSalesOrderReference, long sourceShipmentId,
                               String sourceShipmentReference, LocalDate coverageStartsOn,
                               LocalDate coverageEndsOnInclusive, String warrantyEvidenceReference,
                               Instant registeredAt) {}
}