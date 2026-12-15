// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.math.BigDecimal;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceCoveredChargeCalculator;
import org.kitchensink.erp.service.api.ServiceCoveredChargePreview;
import org.kitchensink.erp.service.api.ServiceEstimateCalculator;
import org.kitchensink.erp.service.api.ServiceEstimatePartPreview;
import org.kitchensink.erp.service.api.ServiceEstimatePartRequest;
import org.kitchensink.erp.service.api.ServiceEstimatePreview;
import org.kitchensink.erp.service.api.ServiceEstimateRequest;
import org.kitchensink.erp.service.api.ServiceEstimateReviewStatus;
import org.kitchensink.erp.service.api.ServiceRma;
import org.kitchensink.erp.service.api.ServiceRmaCommand;
import org.kitchensink.erp.service.api.ServiceRmaHistoryEntry;
import org.kitchensink.erp.service.api.ServiceRmaPage;
import org.kitchensink.erp.service.api.ServiceRmaRequest;
import org.kitchensink.erp.service.api.ServiceRmaService;
import org.kitchensink.erp.service.api.ServiceRmaStatus;
import org.kitchensink.erp.service.api.ServiceRmaTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Transactional;

/** JDBC-backed RMA cases using immutable Service ticket snapshots and non-posting estimate allocations. */
public class JdbcServiceRmaService implements ServiceRmaService {
    private static final String RMA_COLUMNS = "id, entity_id, request_key, rma_reference, ticket_id, reason, "
            + "price_evidence_reference, labor_hours, currency, labor_hourly_charge, labor_amount, parts_amount, "
            + "total_amount, warranty_candidate_amount, customer_charge_candidate_amount, review_status, state, "
            + "created_at, updated_at";
    private static final RowMapper<RmaRow> RMA_ROW = (rs, row) -> new RmaRow(rs.getLong("id"),
            rs.getLong("entity_id"), rs.getString("request_key"), rs.getString("rma_reference"),
            rs.getLong("ticket_id"), rs.getString("reason"), rs.getString("price_evidence_reference"),
            decimal(rs.getString("labor_hours")), Currency.getInstance(rs.getString("currency").strip()),
            decimal(rs.getString("labor_hourly_charge")), decimal(rs.getString("labor_amount")),
            decimal(rs.getString("parts_amount")), decimal(rs.getString("total_amount")),
            decimal(rs.getString("warranty_candidate_amount")), decimal(rs.getString("customer_charge_candidate_amount")),
            ServiceEstimateReviewStatus.valueOf(rs.getString("review_status")),
            ServiceRmaStatus.valueOf(rs.getString("state")), Instant.parse(rs.getString("created_at")),
            Instant.parse(rs.getString("updated_at")));
    private static final RowMapper<ServiceEstimatePartPreview> PART_ROW = (rs, row) -> {
        Currency currency = Currency.getInstance(rs.getString("currency").strip());
        ServiceEstimatePartRequest part = new ServiceEstimatePartRequest(rs.getInt("line_number"),
                rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("sku_name"),
                new Quantity(decimal(rs.getString("quantity")), rs.getString("unit_code")),
                new Money(decimal(rs.getString("unit_charge")), currency));
        return new ServiceEstimatePartPreview(part, new Money(decimal(rs.getString("extended_charge")), currency));
    };
    private static final RowMapper<ServiceRmaHistoryEntry> HISTORY_ROW = (rs, row) -> {
        String command = rs.getString("command");
        return new ServiceRmaHistoryEntry(rs.getInt("event_number"), rs.getString("request_key"),
                command == null ? null : ServiceRmaCommand.valueOf(command), status(rs.getString("from_state")),
                ServiceRmaStatus.valueOf(rs.getString("to_state")), rs.getString("detail"),
                rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at")));
    };

    private final JdbcTemplate jdbc;
    private final ServiceEntityWriteLock entityWriteLock;
    private final PlatformService platform;
    private final CatalogService catalog;
    private final ServiceTicketService tickets;
    private final Clock clock;
    private final ServiceEstimateCalculator estimateCalculator = new ServiceEstimateCalculator();
    private final ServiceCoveredChargeCalculator chargeCalculator = new ServiceCoveredChargeCalculator();

    /** Creates the RMA service with Service-owned persistence and public source contracts.
     *
     * @param jdbc transaction-aware JDBC persistence
     * @param entityWriteLock Service entity serialization
     * @param platform entity authorization and shared audit
     * @param catalog same-entity active SKU validation
     * @param tickets public source ticket reads
     * @param clock deterministic event clock
     */
    public JdbcServiceRmaService(JdbcTemplate jdbc, ServiceEntityWriteLock entityWriteLock,
                                 PlatformService platform, CatalogService catalog,
                                 ServiceTicketService tickets, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.entityWriteLock = Objects.requireNonNull(entityWriteLock, "entityWriteLock");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.tickets = Objects.requireNonNull(tickets, "tickets");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ServiceRma openRma(Actor actor, long entityId, ServiceRmaRequest request) {
        Objects.requireNonNull(request, "request");
        authorizeWrite(actor, entityId);
        entityWriteLock.lock(entityId);
        Long existingId = findId("SELECT id FROM service_rma WHERE entity_id = ? AND request_key = ?",
                entityId, request.requestKey());
        if (existingId != null) {
            ServiceRma existing = loadRma(actor, entityId, existingId);
            if (matches(existing, request)) {
                return existing;
            }
            throw new IllegalArgumentException("Service RMA request key was reused with different details.");
        }
        if (findId("SELECT id FROM service_rma WHERE entity_id = ? AND rma_reference = ?",
                entityId, request.reference()) != null) {
            throw new IllegalArgumentException("Service RMA reference is already used in this entity.");
        }

        ServiceTicket ticket = tickets.ticket(actor, entityId, request.ticketId());
        if (ticket.id() != request.ticketId() || ticket.entityId() != entityId
                || ticket.state() == ServiceTicketState.CANCELLED) {
            throw new IllegalArgumentException("A Service RMA requires a non-cancelled ticket in the selected entity.");
        }
        ServiceEstimateRequest requestedEstimate = request.estimate();
        if (!ticket.warrantyCoverage().equals(requestedEstimate.warrantyCoverage())) {
            throw new IllegalArgumentException("RMA estimate must use the ticket's immutable warranty snapshot.");
        }
        Currency entityCurrency = Currency.getInstance(platform.legalEntity(actor, entityId).currency());
        if (!entityCurrency.equals(requestedEstimate.laborHourlyCharge().currency())) {
            throw new IllegalArgumentException("RMA estimate must use the entity's functional currency.");
        }
        List<ServiceEstimatePartRequest> parts = validateParts(actor, entityId, entityCurrency,
                requestedEstimate.parts());
        ServiceEstimatePreview estimate = estimateCalculator.calculate(new ServiceEstimateRequest(
                requestedEstimate.priceEvidenceReference(), ticket.warrantyCoverage(), requestedEstimate.laborHours(),
                requestedEstimate.laborHourlyCharge(), parts));
        ServiceCoveredChargePreview allocation = chargeCalculator.calculate(estimate);
        validateStoredDecimals(estimate, allocation);

        Instant now = clock.instant();
        long id = insertRma(actor, entityId, request, estimate, allocation, now);
        insertParts(entityId, id, estimate.partLines());
        appendEvent(actor, entityId, id, 1, request.requestKey(), null, null,
                ServiceRmaStatus.REQUESTED, request.reason(), now);
        platform.recordAuditEvent(actor, "Opened Service RMA " + request.reference()
                + " for ticket " + ticket.reference());
        return loadRma(actor, entityId, id);
    }

    /** {@inheritDoc} */
    @Override
    public ServiceRma rma(Actor actor, long entityId, long rmaId) {
        authorizeRead(actor, entityId);
        validateRmaId(rmaId);
        return loadRma(actor, entityId, rmaId);
    }

    /** {@inheritDoc} */
    @Override
    public ServiceRmaPage searchRmas(Actor actor, long entityId, String text, ServiceRmaStatus status,
                                     int page, int size) {
        authorizeRead(actor, entityId);
        String queryText = text == null ? "" : text.strip();
        if (queryText.length() > 100 || page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Service RMA search text or page bounds are invalid.");
        }
        String filter = status == null ? null : status.name();
        String from = "FROM service_rma r JOIN service_ticket t ON r.entity_id = t.entity_id AND r.ticket_id = t.id ";
        String where = "WHERE r.entity_id = ? AND (? = '' "
                + "OR LOCATE(LOWER(?), LOWER(r.rma_reference)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER('SRV-' || CAST(t.id AS VARCHAR))) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(t.serial_code)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(t.customer_name)) > 0 "
                + "OR LOCATE(LOWER(?), LOWER(t.sku_code)) > 0) AND (? IS NULL OR r.state = ?)";
        Object[] filters = {entityId, queryText, queryText, queryText, queryText, queryText, queryText, filter, filter};
        long total = count("SELECT COUNT(*) " + from + where, filters);
        List<Long> ids = jdbc.query("SELECT r.id " + from + where + " ORDER BY r.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong(1), concat(filters, size, (long) page * size));
        List<ServiceRma> entries = ids.stream().map(id -> loadRma(actor, entityId, id)).toList();
        return new ServiceRmaPage(entries, total, page, size, (long) (page + 1) * size < total);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional
    public ServiceRma transition(Actor actor, long entityId, long rmaId, ServiceRmaTransitionRequest request) {
        Objects.requireNonNull(request, "request");
        authorizeWrite(actor, entityId);
        validateRmaId(rmaId);
        entityWriteLock.lock(entityId);
        ServiceRma current = loadRma(actor, entityId, rmaId);
        ServiceRmaHistoryEntry prior = current.history().stream()
                .filter(event -> event.requestKey().equals(request.requestKey())).findFirst().orElse(null);
        if (prior != null) {
            if (prior.command() == request.command() && prior.detail().equals(request.detail())) {
                return current;
            }
            throw new IllegalArgumentException("Service RMA command key was reused with different details.");
        }
        ServiceRmaStatus target = target(current.status(), request.command());
        Instant now = clock.instant();
        int updated = jdbc.update("UPDATE service_rma SET state = ?, updated_at = ? "
                        + "WHERE entity_id = ? AND id = ? AND state = ?",
                target.name(), now.toString(), entityId, rmaId, current.status().name());
        if (updated != 1) {
            throw new IllegalStateException("Service RMA changed before its transition could be saved.");
        }
        appendEvent(actor, entityId, rmaId, nextEventNumber(entityId, rmaId), request.requestKey(),
                request.command(), current.status(), target, request.detail(), now);
        platform.recordAuditEvent(actor, "Service RMA " + current.reference() + " changed from "
                + current.status() + " to " + target);
        return loadRma(actor, entityId, rmaId);
    }

    private long insertRma(Actor actor, long entityId, ServiceRmaRequest request,
                           ServiceEstimatePreview estimate, ServiceCoveredChargePreview allocation, Instant now) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("INSERT INTO service_rma "
                    + "(entity_id, request_key, rma_reference, ticket_id, reason, price_evidence_reference, "
                    + "labor_hours, currency, labor_hourly_charge, labor_amount, parts_amount, total_amount, "
                    + "warranty_candidate_amount, customer_charge_candidate_amount, review_status, state, created_by, "
                    + "created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, request.requestKey());
            statement.setString(3, request.reference());
            statement.setLong(4, request.ticketId());
            statement.setString(5, request.reason());
            statement.setString(6, estimate.priceEvidenceReference());
            statement.setString(7, decimal(estimate.laborHours()));
            statement.setString(8, estimate.totalAmount().currency().getCurrencyCode());
            statement.setString(9, decimal(estimate.laborHourlyCharge().amount()));
            statement.setString(10, decimal(estimate.laborAmount().amount()));
            statement.setString(11, decimal(estimate.partsAmount().amount()));
            statement.setString(12, decimal(estimate.totalAmount().amount()));
            statement.setString(13, decimal(allocation.warrantyCoveredCandidateAmount().amount()));
            statement.setString(14, decimal(allocation.customerChargeCandidateAmount().amount()));
            statement.setString(15, allocation.reviewStatus().name());
            statement.setString(16, ServiceRmaStatus.REQUESTED.name());
            statement.setString(17, actor.id());
            statement.setString(18, now.toString());
            statement.setString(19, now.toString());
            return statement;
        }, key);
        Object generatedId = key.getKeys().entrySet().stream()
                .filter(entry -> "id".equalsIgnoreCase(entry.getKey()))
                .map(java.util.Map.Entry::getValue).findFirst().orElse(null);
        if (!(generatedId instanceof Number number) || number.longValue() < 1) {
            throw new IllegalStateException("Database did not return a Service RMA identifier.");
        }
        return number.longValue();
    }

    private void insertParts(long entityId, long rmaId, List<ServiceEstimatePartPreview> parts) {
        for (ServiceEstimatePartPreview line : parts) {
            ServiceEstimatePartRequest part = line.part();
            jdbc.update("INSERT INTO service_rma_part "
                            + "(entity_id, rma_id, line_number, sku_id, sku_code, sku_name, quantity, unit_code, "
                            + "unit_charge, currency, extended_charge) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    entityId, rmaId, part.lineNumber(), part.skuId(), part.skuCode(), part.skuName(),
                    decimal(part.quantity().amount()), part.quantity().unitCode(), decimal(part.unitCharge().amount()),
                    part.unitCharge().currency().getCurrencyCode(), decimal(line.extendedCharge().amount()));
        }
    }

    private void appendEvent(Actor actor, long entityId, long rmaId, int eventNumber, String requestKey,
                             ServiceRmaCommand command, ServiceRmaStatus from, ServiceRmaStatus to,
                             String detail, Instant occurredAt) {
        jdbc.update("INSERT INTO service_rma_event "
                        + "(entity_id, rma_id, event_number, request_key, command, from_state, to_state, detail, "
                        + "actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, rmaId, eventNumber, requestKey, command == null ? null : command.name(),
                from == null ? null : from.name(), to.name(), detail, actor.id(), occurredAt.toString());
    }

    private ServiceRma loadRma(Actor actor, long entityId, long rmaId) {
        RmaRow row = jdbc.query("SELECT " + RMA_COLUMNS + " FROM service_rma WHERE entity_id = ? AND id = ?",
                        RMA_ROW, entityId, rmaId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Service RMA not found."));
        ServiceTicket ticket = tickets.ticket(actor, entityId, row.ticketId());
        if (ticket.id() != row.ticketId() || ticket.entityId() != entityId) {
            throw new IllegalStateException("Service RMA source ticket did not match its stored entity reference.");
        }
        List<ServiceEstimatePartPreview> parts = jdbc.query("SELECT line_number, sku_id, sku_code, sku_name, "
                        + "quantity, unit_code, unit_charge, currency, extended_charge FROM service_rma_part "
                        + "WHERE entity_id = ? AND rma_id = ? ORDER BY line_number",
                PART_ROW, entityId, rmaId);
        Money hourly = new Money(row.laborHourlyCharge(), row.currency());
        Money labor = new Money(row.laborAmount(), row.currency());
        Money partTotal = new Money(row.partsAmount(), row.currency());
        Money total = new Money(row.totalAmount(), row.currency());
        ServiceEstimatePreview estimate = new ServiceEstimatePreview(row.priceEvidenceReference(),
                ticket.warrantyCoverage(), row.reviewStatus(), row.laborHours(), hourly, labor, parts, partTotal, total);
        ServiceCoveredChargePreview allocation = new ServiceCoveredChargePreview(row.reviewStatus(), total,
                new Money(row.warrantyCandidateAmount(), row.currency()),
                new Money(row.customerChargeCandidateAmount(), row.currency()));
        List<ServiceRmaHistoryEntry> history = jdbc.query("SELECT event_number, request_key, command, from_state, "
                        + "to_state, detail, actor_id, occurred_at FROM service_rma_event "
                        + "WHERE entity_id = ? AND rma_id = ? ORDER BY event_number",
                HISTORY_ROW, entityId, rmaId);
        return new ServiceRma(row.id(), row.entityId(), row.requestKey(), row.reference(), ticket, row.reason(),
                estimate, allocation, row.status(), row.createdAt(), row.updatedAt(), history);
    }

    private List<ServiceEstimatePartRequest> validateParts(Actor actor, long entityId, Currency currency,
                                                            List<ServiceEstimatePartRequest> parts) {
        List<ServiceEstimatePartRequest> validated = new ArrayList<>();
        for (ServiceEstimatePartRequest part : parts) {
            CatalogSku sku = catalog.sku(actor, entityId, part.skuId());
            if (sku.entityId() != entityId || sku.id() != part.skuId() || sku.lifecycle() != CatalogLifecycle.ACTIVE
                    || !sku.sku().equals(part.skuCode()) || !sku.name().equals(part.skuName())
                    || !sku.unitCode().equals(part.quantity().unitCode())
                    || !currency.equals(part.unitCharge().currency())) {
                throw new IllegalArgumentException("RMA parts require active same-entity Catalog SKUs and base units.");
            }
            validated.add(part);
        }
        return List.copyOf(validated);
    }

    private static boolean matches(ServiceRma rma, ServiceRmaRequest request) {
        if (!rma.reference().equals(request.reference()) || rma.sourceTicket().id() != request.ticketId()
                || !rma.reason().equals(request.reason())) {
            return false;
        }
        ServiceEstimateRequest input = request.estimate();
        ServiceEstimatePreview stored = rma.estimatePreview();
        if (!input.priceEvidenceReference().equals(stored.priceEvidenceReference())
                || !input.warrantyCoverage().equals(stored.warrantyCoverage())
                || input.laborHours().compareTo(stored.laborHours()) != 0
                || !sameMoney(input.laborHourlyCharge(), stored.laborHourlyCharge())
                || input.parts().size() != stored.partLines().size()) {
            return false;
        }
        for (int index = 0; index < input.parts().size(); index++) {
            if (!samePart(input.parts().get(index), stored.partLines().get(index).part())) {
                return false;
            }
        }
        return true;
    }

    private static boolean samePart(ServiceEstimatePartRequest first, ServiceEstimatePartRequest second) {
        return first.lineNumber() == second.lineNumber() && first.skuId() == second.skuId()
                && first.skuCode().equals(second.skuCode()) && first.skuName().equals(second.skuName())
                && first.quantity().unitCode().equals(second.quantity().unitCode())
                && first.quantity().amount().compareTo(second.quantity().amount()) == 0
                && sameMoney(first.unitCharge(), second.unitCharge());
    }

    private static boolean sameMoney(Money first, Money second) {
        return first.currency().equals(second.currency()) && first.amount().compareTo(second.amount()) == 0;
    }

    private static ServiceRmaStatus target(ServiceRmaStatus from, ServiceRmaCommand command) {
        return switch (command) {
            case AUTHORIZE -> requireFrom(from, ServiceRmaStatus.REQUESTED, ServiceRmaStatus.AUTHORIZED);
            case DECLINE -> requireFrom(from, ServiceRmaStatus.REQUESTED, ServiceRmaStatus.DECLINED);
            case RECORD_RECEIPT -> requireFrom(from, ServiceRmaStatus.AUTHORIZED, ServiceRmaStatus.RECEIVED);
            case CLOSE -> requireFrom(from, ServiceRmaStatus.RECEIVED, ServiceRmaStatus.CLOSED);
        };
    }

    private static ServiceRmaStatus requireFrom(ServiceRmaStatus current, ServiceRmaStatus expected,
                                               ServiceRmaStatus target) {
        if (current != expected) {
            throw new IllegalArgumentException("Service RMA transition is not allowed from " + current + ".");
        }
        return target;
    }

    private int nextEventNumber(long entityId, long rmaId) {
        Integer next = jdbc.queryForObject("SELECT COALESCE(MAX(event_number), 0) + 1 FROM service_rma_event "
                + "WHERE entity_id = ? AND rma_id = ?", Integer.class, entityId, rmaId);
        return Objects.requireNonNull(next, "next event number");
    }

    private Long findId(String sql, Object... args) {
        return jdbc.query(sql, (rs, row) -> rs.getLong("id"), args).stream().findFirst().orElse(null);
    }

    private long count(String sql, Object... args) {
        Long total = jdbc.queryForObject(sql, Long.class, args);
        return total == null ? 0 : total;
    }

    private static Object[] concat(Object[] values, Object... suffix) {
        Object[] result = new Object[values.length + suffix.length];
        System.arraycopy(values, 0, result, 0, values.length);
        System.arraycopy(suffix, 0, result, values.length, suffix.length);
        return result;
    }

    private void authorizeRead(Actor actor, long entityId) {
        if (entityId < 1) {
            throw new IllegalArgumentException("A positive entity identifier is required.");
        }
        platform.legalEntity(actor, entityId);
    }

    private void authorizeWrite(Actor actor, long entityId) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only the local administrator may change Service RMAs.");
        }
        authorizeRead(actor, entityId);
    }

    private static void validateRmaId(long rmaId) {
        if (rmaId < 1) {
            throw new IllegalArgumentException("A positive Service RMA identifier is required.");
        }
    }

    private static String decimal(BigDecimal value) {
        String exact = value.toPlainString();
        if (exact.length() > 100) {
            throw new IllegalArgumentException("RMA estimate decimal exceeds its exact storage bound.");
        }
        return exact;
    }

    private static void validateStoredDecimals(ServiceEstimatePreview estimate,
                                               ServiceCoveredChargePreview allocation) {
        decimal(estimate.laborHours());
        decimal(estimate.laborHourlyCharge().amount());
        decimal(estimate.laborAmount().amount());
        decimal(estimate.partsAmount().amount());
        decimal(estimate.totalAmount().amount());
        decimal(allocation.warrantyCoveredCandidateAmount().amount());
        decimal(allocation.customerChargeCandidateAmount().amount());
        for (ServiceEstimatePartPreview part : estimate.partLines()) {
            decimal(part.part().quantity().amount());
            decimal(part.part().unitCharge().amount());
            decimal(part.extendedCharge().amount());
        }
    }

    private static BigDecimal decimal(String value) {
        return new BigDecimal(value);
    }

    private static ServiceRmaStatus status(String value) {
        return value == null ? null : ServiceRmaStatus.valueOf(value);
    }

    private record RmaRow(long id, long entityId, String requestKey, String reference, long ticketId,
                          String reason, String priceEvidenceReference, BigDecimal laborHours, Currency currency,
                          BigDecimal laborHourlyCharge, BigDecimal laborAmount, BigDecimal partsAmount,
                          BigDecimal totalAmount, BigDecimal warrantyCandidateAmount,
                          BigDecimal customerChargeCandidateAmount, ServiceEstimateReviewStatus reviewStatus,
                          ServiceRmaStatus status, Instant createdAt, Instant updatedAt) {}
}