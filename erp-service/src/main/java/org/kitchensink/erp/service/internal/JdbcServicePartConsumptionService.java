// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryMovement;
import org.kitchensink.erp.inventory.api.InventoryMovementLine;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionPage;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;
import org.kitchensink.erp.service.api.ServicePartConsumptionService;
import org.kitchensink.erp.service.api.ServicePartLineRequest;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** Persists Service-to-Inventory issue links while Inventory remains the physical stock owner. */
public class JdbcServicePartConsumptionService
        implements ServicePartConsumptionService, ServicePartConsumptionAsOfOperations {
    private static final RowMapper<ConsumptionRow> ROW = (rs, row) -> new ConsumptionRow(
            rs.getLong("id"), rs.getLong("entity_id"), rs.getLong("ticket_id"), rs.getString("request_key"),
            rs.getString("payload_fingerprint"), rs.getString("inventory_reference"),
            rs.getLong("inventory_movement_id"), rs.getLong("bin_id"), rs.getDate("consumed_on").toLocalDate(),
            rs.getString("description"), rs.getString("recorded_by"), Instant.parse(rs.getString("recorded_at")));

    private final JdbcTemplate jdbc;
    private final ServiceEntityWriteLock entityWriteLock;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final InventoryService inventory;
    private final ServiceTicketService tickets;
    private final ServiceTicketAsOfOperations ticketAsOfOperations;
    private final Clock clock;

    /** Creates the Service parts coordinator over existing public Catalog, Inventory and ticket contracts.
     *
     * @param jdbc transaction-aware local link persistence
     * @param entityWriteLock shared same-entity Service write lock
     * @param platform entity authorization and shared audit
     * @param catalog public active SKU and unit validation
     * @param inventory sole physical issue and FIFO valuation owner
     * @param tickets public ticket state/history commands
     * @param ticketAsOfOperations internal dated ticket commands
     * @param clock deterministic creation timestamp source
     */
    public JdbcServicePartConsumptionService(JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock,
                                             PlatformService platform, CatalogService catalog,
                                             InventoryService inventory, ServiceTicketService tickets,
                                             ServiceTicketAsOfOperations ticketAsOfOperations, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.entityWriteLock = Objects.requireNonNull(entityWriteLock, "entityWriteLock");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.tickets = Objects.requireNonNull(tickets, "tickets");
        this.ticketAsOfOperations = Objects.requireNonNull(ticketAsOfOperations, "ticketAsOfOperations");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ServicePartConsumption consumeParts(Actor actor, long entityId, long ticketId,
                                               ServicePartConsumptionRequest request) {
        return consumeParts(actor, entityId, ticketId, request, false);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ServicePartConsumption consumePartsAsOf(Actor actor, long entityId, long ticketId,
                                                   ServicePartConsumptionRequest request) {
        return consumeParts(actor, entityId, ticketId, request, true);
    }

    private ServicePartConsumption consumeParts(Actor actor, long entityId, long ticketId,
                                                ServicePartConsumptionRequest request, boolean asOf) {
        Objects.requireNonNull(request, "request");
        authorizeWrite(actor, entityId);
        validateTicketId(ticketId);
        entityWriteLock.lock(entityId);
        Long existingId = findId("SELECT id FROM service_part_consumption "
                + "WHERE entity_id = ? AND request_key = ?", entityId, request.requestKey());
        if (existingId != null) {
            ConsumptionRow existing = findRow(entityId, ticketId, existingId);
            if (existing.ticketId() != ticketId || existing.binId() != request.binId()
                    || !existing.consumedOn().equals(request.consumedOn())
                    || !existing.description().equals(request.description())
                    || !existing.payloadFingerprint().equals(payloadFingerprint(entityId, ticketId, request))) {
                throw new IllegalArgumentException("Service parts request key was reused with different details.");
            }
            return assemble(actor, existing);
        }

        ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
        if (ticket.state() == ServiceTicketState.CANCELLED
                || ticket.state() == ServiceTicketState.COMPLETED_NO_PARTS
                || ticket.state() == ServiceTicketState.COMPLETED_WITH_PARTS) {
            throw new IllegalArgumentException("Parts cannot be issued against a cancelled or completed ticket.");
        }
        if (asOf) {
            ticketAsOfOperations.validateAsOfBusinessDate(actor, entityId, ticketId, request.consumedOn());
        }
        validateParts(actor, entityId, request.lines());
        Long referenceSequence = jdbc.queryForObject("SELECT NEXT VALUE FOR service_part_inventory_reference_seq",
                Long.class);
        if (referenceSequence == null || referenceSequence < 1) {
            throw new IllegalStateException("Database did not return a Service parts reference sequence.");
        }
        String inventoryReference = inventoryReference(referenceSequence);
        InventoryMovement movement = inventory.issue(actor, entityId, inventoryReference, request.binId(),
                request.consumedOn(), request.description(), inventoryLines(request));
        validateMovement(movement, entityId, inventoryReference, request);

        if (ticket.state() == ServiceTicketState.OPEN || ticket.state() == ServiceTicketState.WAITING_FOR_PARTS) {
            ServiceTicketCommand command = ticket.state() == ServiceTicketState.OPEN
                    ? ServiceTicketCommand.START_WORK : ServiceTicketCommand.RESUME_WORK;
            ServiceTicketTransitionRequest transitionRequest = new ServiceTicketTransitionRequest(
                    "parts-" + request.requestKey(), command, "Inventory parts issued: " + inventoryReference);
            if (asOf) {
                ticketAsOfOperations.transitionAsOf(actor, entityId, ticketId, transitionRequest,
                        request.consumedOn());
            } else {
                tickets.transition(actor, entityId, ticketId, transitionRequest);
            }
        }

        Instant recordedAt = clock.instant();
        long id = insertConsumption(actor, entityId, ticketId, request, inventoryReference, movement, recordedAt);
        platform.recordAuditEvent(actor, "Issued Inventory parts for Service ticket " + ticket.reference());
        return consumption(actor, entityId, ticketId, id);
    }


    /** {@inheritDoc} */
    @Override
    public ServicePartConsumption consumption(Actor actor, long entityId, long ticketId, long consumptionId) {
        authorizeRead(actor, entityId);
        validateTicketId(ticketId);
        validateConsumptionId(consumptionId);
        return assemble(actor, findRow(entityId, ticketId, consumptionId));
    }

    /** {@inheritDoc} */
    @Override
    public ServicePartConsumptionPage history(Actor actor, long entityId, long ticketId, int page, int size) {
        authorizeRead(actor, entityId);
        validateTicketId(ticketId);
        validatePage(page, size);
        tickets.ticket(actor, entityId, ticketId);
        long total = count("SELECT COUNT(*) FROM service_part_consumption WHERE entity_id = ? AND ticket_id = ?",
                entityId, ticketId);
        List<Long> ids = jdbc.query("SELECT id FROM service_part_consumption WHERE entity_id = ? AND ticket_id = ? "
                        + "ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), entityId, ticketId, size, (long) page * size);
        List<ServicePartConsumption> entries = ids.stream()
                .map(id -> assemble(actor, findRow(entityId, ticketId, id))).toList();
        return new ServicePartConsumptionPage(entries, total, page, size, (long) (page + 1) * size < total);
    }

    private long insertConsumption(Actor actor, long entityId, long ticketId,
                                   ServicePartConsumptionRequest request, String inventoryReference,
                                   InventoryMovement movement,
                                   Instant recordedAt) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO service_part_consumption "
                    + "(entity_id, ticket_id, request_key, payload_fingerprint, inventory_reference, "
                    + "inventory_movement_id, bin_id, consumed_on, description, recorded_by, recorded_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    java.sql.Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setLong(2, ticketId);
            statement.setString(3, request.requestKey());
            statement.setString(4, payloadFingerprint(entityId, ticketId, request));
            statement.setString(5, inventoryReference);
            statement.setLong(6, movement.id());
            statement.setLong(7, request.binId());
            statement.setDate(8, java.sql.Date.valueOf(request.consumedOn()));
            statement.setString(9, request.description());
            statement.setString(10, actor.id());
            statement.setString(11, recordedAt.toString());
            return statement;
        }, key);
        Object generatedId = key.getKeys().entrySet().stream()
                .filter(entry -> "id".equalsIgnoreCase(entry.getKey()))
                .map(java.util.Map.Entry::getValue).findFirst().orElse(null);
        if (!(generatedId instanceof Number number) || number.longValue() < 1) {
            throw new IllegalStateException("Database did not return a Service parts link identifier.");
        }
        return number.longValue();
    }

    private ServicePartConsumption assemble(Actor actor, ConsumptionRow row) {
        tickets.ticket(actor, row.entityId(), row.ticketId());
        InventoryMovement movement = inventory.movement(actor, row.entityId(), row.inventoryMovementId());
        return new ServicePartConsumption(row.id(), row.entityId(), row.ticketId(), row.requestKey(),
                row.inventoryReference(), row.inventoryMovementId(), row.binId(), row.consumedOn(),
                row.description(), row.recordedBy(), row.recordedAt(), movement);
    }

    private ConsumptionRow findRow(long entityId, long ticketId, long consumptionId) {
        return jdbc.query("SELECT id, entity_id, ticket_id, request_key, inventory_reference, "
                        + "payload_fingerprint, inventory_movement_id, bin_id, consumed_on, description, "
                        + "recorded_by, recorded_at "
                        + "FROM service_part_consumption WHERE entity_id = ? AND ticket_id = ? AND id = ?",
                ROW, entityId, ticketId, consumptionId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Service parts consumption not found."));
    }

    private Long findId(String sql, Object... args) {
        return jdbc.query(sql, (rs, row) -> rs.getLong("id"), args).stream().findFirst().orElse(null);
    }

    private List<StockItemRequest> inventoryLines(ServicePartConsumptionRequest request) {
        return request.lines().stream().map(line -> new StockItemRequest(line.skuId(), line.quantity(),
                line.unitCode(), null, line.lotCode(), null, line.serialNumbers(), line.memo())).toList();
    }

    private static String payloadFingerprint(long entityId, long ticketId,
                                             ServicePartConsumptionRequest request) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            updateLong(digest, entityId);
            updateLong(digest, ticketId);
            updateField(digest, request.requestKey());
            updateLong(digest, request.binId());
            updateField(digest, request.consumedOn().toString());
            updateField(digest, request.description());
            updateLong(digest, request.lines().size());
            for (ServicePartLineRequest line : request.lines()) {
                updateLong(digest, line.skuId());
                updateField(digest, line.quantity().stripTrailingZeros().toPlainString());
                updateField(digest, line.unitCode());
                updateNullableField(digest, line.lotCode());
                updateLong(digest, line.serialNumbers().size());
                line.serialNumbers().forEach(serial -> updateField(digest, serial));
                updateNullableField(digest, line.memo());
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable for Service parts idempotency.", exception);
        }
    }

    private static void updateNullableField(MessageDigest digest, String value) {
        updateField(digest, value == null ? "N" : "V" + value);
    }

    private static void updateLong(MessageDigest digest, long value) {
        digest.update(ByteBuffer.allocate(Long.BYTES).putLong(value).array());
    }

    private static void updateField(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private static String inventoryReference(long sequence) {
        String reference = "SVP" + Long.toString(sequence, Character.MAX_RADIX).toUpperCase(Locale.ROOT);
        if (reference.length() > 20) {
            throw new IllegalStateException("Service parts inventory reference exceeded its supported length.");
        }
        return reference;
    }

    private void validateParts(Actor actor, long entityId, List<ServicePartLineRequest> lines) {
        for (ServicePartLineRequest line : lines) {
            CatalogSku sku = catalog.sku(actor, entityId, line.skuId());
            if (sku.entityId() != entityId || sku.id() != line.skuId()
                    || sku.lifecycle() != CatalogLifecycle.ACTIVE
                    || catalog.convertQuantity(actor, entityId, line.quantity(), line.unitCode(), sku.unitCode())
                    .signum() <= 0) {
                throw new IllegalArgumentException("Service parts require active same-entity Catalog SKUs and units.");
            }
        }
    }

    private static void validateMovement(InventoryMovement movement, long entityId, String reference,
                                         ServicePartConsumptionRequest request) {
        if (movement.entityId() != entityId || !movement.reference().equals(reference)
                || !"ISSUE".equals(movement.sourceType()) || !"POSTED".equals(movement.status())
                || !movement.movementDate().equals(request.consumedOn())
                || movement.lines().isEmpty() || movement.lines().stream().anyMatch(line -> !fromBin(line, request.binId()))) {
            throw new IllegalStateException("Inventory returned a movement that does not match the Service request.");
        }
    }

    private static boolean fromBin(InventoryMovementLine line, long binId) {
        return line.fromBinId() != null && line.fromBinId() == binId && line.toBinId() == null;
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive entity identifier is required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may issue Service parts.");
        }
        authorizeRead(actor, entityId);
    }

    private static void validateTicketId(long ticketId) {
        if (ticketId < 1) {
            throw new IllegalArgumentException("A positive Service ticket identifier is required.");
        }
    }

    private static void validateConsumptionId(long consumptionId) {
        if (consumptionId < 1) {
            throw new IllegalArgumentException("A positive Service parts link identifier is required.");
        }
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Service parts history page is outside its supported bounds.");
        }
    }

    private long count(String sql, Object... args) {
        Long total = jdbc.queryForObject(sql, Long.class, args);
        return total == null ? 0 : total;
    }

    private record ConsumptionRow(long id, long entityId, long ticketId, String requestKey,
                                  String payloadFingerprint,
                                  String inventoryReference, long inventoryMovementId, long binId,
                                  LocalDate consumedOn, String description, String recordedBy,
                                  Instant recordedAt) {}
}