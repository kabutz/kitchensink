// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Time;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.BusinessHoursCalendar;
import org.kitchensink.erp.service.api.InstalledAsset;
import org.kitchensink.erp.service.api.InstalledAssetService;
import org.kitchensink.erp.service.api.ServiceSlaBacklogSnapshot;
import org.kitchensink.erp.service.api.ServiceSlaCalculator;
import org.kitchensink.erp.service.api.ServiceSlaEvaluation;
import org.kitchensink.erp.service.api.ServiceSlaPolicy;
import org.kitchensink.erp.service.api.ServiceSkillMappingRevision;
import org.kitchensink.erp.service.api.ServiceSkillMappingService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketHistoryEntry;
import org.kitchensink.erp.service.api.ServiceTicketLifecycle;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketPage;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.kitchensink.erp.service.api.ServiceTicketSkillSnapshot;
import org.kitchensink.erp.service.api.ServiceTicketSkillSnapshot.MappingStatus;
import org.kitchensink.erp.service.api.ServiceTicketSlaStatus;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketStateCount;
import org.kitchensink.erp.service.api.ServiceTicketTransitionGuard;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;
import org.kitchensink.erp.service.api.WarrantyCoverageCalculator;
import org.kitchensink.erp.service.api.WarrantyCoverageResult;
import org.kitchensink.erp.service.api.WarrantyEvaluationRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** JDBC persistence adapter for Service tickets, immutable history and SLA monitoring. */
public class JdbcServiceTicketService implements ServiceTicketService, ServiceTicketAsOfOperations {
    private static final String HEADER_COLUMNS = "entity_id, id, request_key, asset_id, customer_account_id, "
            + "customer_reference, customer_name, sku_id, sku_code, sku_name, serial_code, source_sales_order_id, "
            + "source_sales_order_reference, source_shipment_id, source_shipment_reference, issue_code, description, "
            + "opened_at, opened_on, state, warranty_status, warranty_evidence_reference, warranty_coverage_starts_on, "
            + "warranty_coverage_ends_on_inclusive, sla_target_seconds, sla_target_nanos, sla_zone_id, "
            + "sla_opens_at, sla_closes_at, sla_evidence_reference";
    private static final RowMapper<TicketHeader> HEADER_MAPPER = (rs, row) -> new TicketHeader(
            rs.getLong("entity_id"), rs.getLong("id"), rs.getString("request_key"), rs.getLong("asset_id"),
            rs.getLong("customer_account_id"), rs.getString("customer_reference"), rs.getString("customer_name"),
            rs.getLong("sku_id"), rs.getString("sku_code"), rs.getString("sku_name"), rs.getString("serial_code"),
            rs.getLong("source_sales_order_id"), rs.getString("source_sales_order_reference"),
            rs.getLong("source_shipment_id"), rs.getString("source_shipment_reference"), rs.getString("issue_code"),
            rs.getString("description"), Instant.parse(rs.getString("opened_at")), rs.getDate("opened_on").toLocalDate(),
            ServiceTicketState.valueOf(rs.getString("state")),
            org.kitchensink.erp.service.api.WarrantyCoverageStatus.valueOf(rs.getString("warranty_status")),
            rs.getString("warranty_evidence_reference"),
            rs.getDate("warranty_coverage_starts_on").toLocalDate(),
            rs.getDate("warranty_coverage_ends_on_inclusive").toLocalDate(), rs.getLong("sla_target_seconds"),
            rs.getInt("sla_target_nanos"), rs.getString("sla_zone_id"), rs.getTime("sla_opens_at").toLocalTime(),
            rs.getTime("sla_closes_at").toLocalTime(), rs.getString("sla_evidence_reference"));
    private static final String SLA_TICKET_COLUMNS = "id, opened_at, sla_target_seconds, sla_target_nanos, "
            + "sla_zone_id, sla_opens_at, sla_closes_at";
    private static final RowMapper<TicketSlaHeader> SLA_TICKET_MAPPER = (rs, row) -> new TicketSlaHeader(
            rs.getLong("id"), Instant.parse(rs.getString("opened_at")), rs.getLong("sla_target_seconds"),
            rs.getInt("sla_target_nanos"), rs.getString("sla_zone_id"), rs.getTime("sla_opens_at").toLocalTime(),
            rs.getTime("sla_closes_at").toLocalTime());

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final InstalledAssetService installedAssets;
    private final ServiceSkillMappingService skillMappings;
    private final ServiceEntityWriteLock entityWriteLock;
    private final Clock clock;
    private final ObjectProvider<ServiceTicketTransitionGuard> transitionGuards;
    private final ServiceTicketLifecycle lifecycle = new ServiceTicketLifecycle();
    private final WarrantyCoverageCalculator warranty = new WarrantyCoverageCalculator();
    private final ServiceSlaCalculator sla = new ServiceSlaCalculator();

    /** Creates the adapter using Service APIs and an injected clock, without a ticket transition guard. */
    public JdbcServiceTicketService(JdbcTemplate jdbc, PlatformService platform, InstalledAssetService installedAssets,
                                    ServiceSkillMappingService skillMappings, ServiceEntityWriteLock entityWriteLock,
                                    Clock clock) {
        this(jdbc, platform, installedAssets, skillMappings, entityWriteLock, clock, null);
    }

    /**
     * Creates the adapter with an optional transition guard consulted before every state change.
     *
     * @param transitionGuards optional guard provider; {@code null} or an empty provider keeps Service-only behavior
     */
    public JdbcServiceTicketService(JdbcTemplate jdbc, PlatformService platform, InstalledAssetService installedAssets,
                                    ServiceSkillMappingService skillMappings, ServiceEntityWriteLock entityWriteLock,
                                    Clock clock, ObjectProvider<ServiceTicketTransitionGuard> transitionGuards) {
        this.transitionGuards = transitionGuards;
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.installedAssets = Objects.requireNonNull(installedAssets, "installedAssets");
        this.skillMappings = Objects.requireNonNull(skillMappings, "skillMappings");
        this.entityWriteLock = Objects.requireNonNull(entityWriteLock, "entityWriteLock");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket openTicket(Actor actor, long entityId, ServiceTicketOpenRequest request) {
        return openTicket(actor, entityId, request, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket openTicketAsOf(Actor actor, long entityId, ServiceTicketOpenRequest request,
                                        LocalDate openedOn) {
        return openTicket(actor, entityId, request, Objects.requireNonNull(openedOn, "openedOn"));
    }

    private ServiceTicket openTicket(Actor actor, long entityId, ServiceTicketOpenRequest request,
                                     LocalDate requestedOpenedOn) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(request, "request");
        entityWriteLock.lock(entityId);

        TicketHeader existing = findByRequestKey(entityId, request.requestKey());
        if (existing != null) {
            ServiceTicket ticket = loadTicket(entityId, existing.id());
            if (!matches(ticket, request)
                    || (requestedOpenedOn != null && !ticket.openedOn().equals(requestedOpenedOn))) {
                throw new IllegalArgumentException("Ticket request key was already used with different content");
            }
            return ticket;
        }

        ServiceTicketSkillSnapshot skillSnapshot = resolveSkillSnapshot(actor, entityId, request.issueCode());
        InstalledAsset asset = installedAssets.installedAsset(actor, entityId, request.assetId());
        Instant openedAt = clock.instant();
        LocalDate openedOn = requestedOpenedOn == null
                ? openedAt.atZone(request.businessHoursCalendar().zoneId()).toLocalDate() : requestedOpenedOn;
        if (openedOn.isAfter(openedAt.atZone(request.businessHoursCalendar().zoneId()).toLocalDate())) {
            throw new IllegalArgumentException("Service ticket opening date cannot be in the future.");
        }
        WarrantyEvaluationRequest coverageRequest = new WarrantyEvaluationRequest(entityId,
                asset.snapshot().customerAccountId(), asset.snapshot().skuId(), asset.snapshot().serialCode(),
                openedOn, request.issueCode());
        WarrantyCoverageResult coverage = warranty.evaluate(asset.snapshot(), coverageRequest);
        long ticketId = insertTicket(entityId, request, asset, openedAt, openedOn, coverage);
        insertSkillSnapshot(entityId, ticketId, skillSnapshot);
        insertCalendar(entityId, ticketId, request.businessHoursCalendar());
        insertEvent(entityId, ticketId, 1, request.requestKey(), "OPENED", null, ServiceTicketState.OPEN,
                "Ticket opened", actor.id(), openedAt, openedOn);
        platform.recordAuditEvent(actor, "Service ticket opened: " + reference(ticketId));
        return loadTicket(entityId, ticketId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ServiceTicket ticket(Actor actor, long entityId, long ticketId) {
        requireEntityAccess(actor, entityId);
        if (ticketId < 1) {
            throw new IllegalArgumentException("Service ticket identifier must be positive");
        }
        return loadTicket(entityId, ticketId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ServiceTicketPage searchTickets(Actor actor, long entityId, String text, String state, int page, int size) {
        requireEntityAccess(actor, entityId);
        if (page < 0 || page > 1000 || size < 1 || size > 100) {
            throw new IllegalArgumentException("Service ticket search is outside its supported page bounds");
        }
        String filter = text == null ? "" : text.strip();
        if (filter.length() > 100) {
            throw new IllegalArgumentException("Service ticket search text must not exceed 100 characters");
        }
        ServiceTicketState requestedState = parseState(state);
        StringBuilder where = new StringBuilder(" WHERE entity_id = ?");
        List<Object> parameters = new ArrayList<>(List.of(entityId));
        if (requestedState != null) {
            where.append(" AND state = ?");
            parameters.add(requestedState.name());
        }
        if (!filter.isEmpty()) {
            String pattern = "%" + escapeLike(filter.toUpperCase(Locale.ROOT)) + "%";
            where.append(" AND (UPPER('SRV-' || CAST(id AS VARCHAR)) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(serial_code) LIKE ? ESCAPE '!' OR UPPER(issue_code) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(customer_reference) LIKE ? ESCAPE '!' OR UPPER(customer_name) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(sku_code) LIKE ? ESCAPE '!' OR UPPER(sku_name) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(source_sales_order_reference) LIKE ? ESCAPE '!'")
                    .append(" OR UPPER(source_shipment_reference) LIKE ? ESCAPE '!')");
            for (int i = 0; i < 9; i++) {
                parameters.add(pattern);
            }
        }
        List<Object> pageParameters = new ArrayList<>(parameters);
        pageParameters.add(size + 1);
        pageParameters.add((long) page * size);
        List<Long> ids = jdbc.query("SELECT id FROM service_ticket" + where
                        + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, row) -> rs.getLong("id"), pageParameters.toArray());
        boolean hasNext = ids.size() > size;
        List<ServiceTicket> entries = ids.stream().limit(size).map(id -> loadTicket(entityId, id)).toList();
        return new ServiceTicketPage(entries, page, size, hasNext);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public List<ServiceTicketStateCount> ticketCountsByState(Actor actor, long entityId) {
        requireEntityAccess(actor, entityId);
        Map<ServiceTicketState, Long> countsByState = new EnumMap<>(ServiceTicketState.class);
        jdbc.query("SELECT state, COUNT(*) AS ticket_count FROM service_ticket WHERE entity_id = ? GROUP BY state",
                        (rs, row) -> new ServiceTicketStateCount(ServiceTicketState.valueOf(rs.getString("state")),
                                rs.getLong("ticket_count")), entityId)
                .forEach(count -> countsByState.put(count.state(), count.count()));
        List<ServiceTicketStateCount> orderedCounts = new ArrayList<>(ServiceTicketState.values().length);
        for (ServiceTicketState state : ServiceTicketState.values()) {
            orderedCounts.add(new ServiceTicketStateCount(state, countsByState.getOrDefault(state, 0L)));
        }
        return List.copyOf(orderedCounts);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket transition(Actor actor, long entityId, long ticketId,
                                   ServiceTicketTransitionRequest request) {
        return transition(actor, entityId, ticketId, request, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket transitionAsOf(Actor actor, long entityId, long ticketId,
                                        ServiceTicketTransitionRequest request, LocalDate businessDate) {
        return transition(actor, entityId, ticketId, request,
                Objects.requireNonNull(businessDate, "businessDate"));
    }

    private ServiceTicket transition(Actor actor, long entityId, long ticketId,
                                     ServiceTicketTransitionRequest request, LocalDate requestedBusinessDate) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(request, "request");
        requirePositiveTicketId(ticketId);
        if (request.command() == ServiceTicketCommand.COMPLETE_WITH_PARTS) {
            throw new IllegalArgumentException("Parts completion requires a persisted billable-work source.");
        }
        assertTransitionAllowed(transitionGuards, actor, entityId, ticketId, request.command());
        entityWriteLock.lock(entityId);
        TicketHeader header = findHeader(entityId, ticketId, true);
        TicketEvent existing = findEventByRequestKey(entityId, ticketId, request.requestKey());
        if (existing != null) {
            if (existing.eventType().equals(request.command().name()) && existing.detail().equals(request.detail())
                    && (requestedBusinessDate == null
                    || existing.businessDate().filter(requestedBusinessDate::equals).isPresent())) {
                return loadTicket(entityId, ticketId);
            }
            throw new IllegalArgumentException("Ticket event request key was already used with different content");
        }
        Instant occurredAt = clock.instant();
        LocalDate businessDate = requestedBusinessDate == null
                ? businessDate(header, occurredAt) : requestedBusinessDate;
        validateBusinessDate(entityId, ticketId, header, businessDate, occurredAt);
        ServiceTicketState next = lifecycle.transition(header.state(), request.command());
        int changed = jdbc.update("UPDATE service_ticket SET state = ? WHERE entity_id = ? AND id = ? AND state = ?",
                next.name(), entityId, ticketId, header.state().name());
        if (changed != 1) {
            throw new IllegalStateException("Service ticket state changed while applying the command");
        }
        insertEvent(entityId, ticketId, nextEventNumber(entityId, ticketId), request.requestKey(),
                request.command().name(), header.state(), next, request.detail(), actor.id(), occurredAt, businessDate);
        platform.recordAuditEvent(actor, "Service ticket " + reference(ticketId) + " transitioned to " + next);
        return loadTicket(entityId, ticketId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket completeWithParts(Actor actor, long entityId, long ticketId, long billableWorkId) {
        return completeWithParts(actor, entityId, ticketId, billableWorkId, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket completeWithPartsAsOf(Actor actor, long entityId, long ticketId, long billableWorkId,
                                               LocalDate businessDate) {
        return completeWithParts(actor, entityId, ticketId, billableWorkId,
                Objects.requireNonNull(businessDate, "businessDate"));
    }

    private ServiceTicket completeWithParts(Actor actor, long entityId, long ticketId, long billableWorkId,
                                            LocalDate requestedBusinessDate) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveTicketId(ticketId);
        if (billableWorkId < 1) {
            throw new IllegalArgumentException("A positive billable-work source identifier is required.");
        }
        assertTransitionAllowed(transitionGuards, actor, entityId, ticketId, ServiceTicketCommand.COMPLETE_WITH_PARTS);
        entityWriteLock.lock(entityId);
        Long sourceCount = jdbc.queryForObject("SELECT COUNT(*) FROM service_billable_work work"
                + " JOIN service_billable_work_line line ON line.entity_id = work.entity_id"
                + " AND line.billable_work_id = work.id WHERE work.entity_id = ? AND work.ticket_id = ?"
                + " AND work.id = ? AND line.service_part_consumption_id IS NOT NULL", Long.class,
                entityId, ticketId, billableWorkId);
        if (sourceCount == null || sourceCount < 1) {
            throw new IllegalArgumentException("Parts completion requires linked Inventory issue evidence.");
        }
        TicketHeader header = findHeader(entityId, ticketId, true);
        String requestKey = "BILLABLE-WORK/" + billableWorkId;
        String detail = "Billable work source " + billableWorkId;
        TicketEvent existing = findEventByRequestKey(entityId, ticketId, requestKey);
        if (existing != null) {
            if (existing.eventType().equals(ServiceTicketCommand.COMPLETE_WITH_PARTS.name())
                    && existing.detail().equals(detail)
                    && (requestedBusinessDate == null
                    || existing.businessDate().filter(requestedBusinessDate::equals).isPresent())) {
                return loadTicket(entityId, ticketId);
            }
            throw new IllegalArgumentException("Billable completion event key was already used differently.");
        }
        Instant occurredAt = clock.instant();
        LocalDate businessDate = requestedBusinessDate == null
                ? businessDate(header, occurredAt) : requestedBusinessDate;
        validateBusinessDate(entityId, ticketId, header, businessDate, occurredAt);
        ServiceTicketState next = lifecycle.transition(header.state(), ServiceTicketCommand.COMPLETE_WITH_PARTS);
        int changed = jdbc.update("UPDATE service_ticket SET state = ? WHERE entity_id = ? AND id = ? AND state = ?",
                next.name(), entityId, ticketId, header.state().name());
        if (changed != 1) {
            throw new IllegalStateException("Service ticket state changed while applying billable completion.");
        }
        insertEvent(entityId, ticketId, nextEventNumber(entityId, ticketId), requestKey,
                ServiceTicketCommand.COMPLETE_WITH_PARTS.name(), header.state(), next, detail, actor.id(),
                occurredAt, businessDate);
        platform.recordAuditEvent(actor, "Service ticket " + reference(ticketId)
                + " completed with billable work " + billableWorkId);
        return loadTicket(entityId, ticketId);
    }

    /**
     * Consults the optional transition guard before any Service lock is taken, preserving the cross-module lock
     * order {@code legal_entity} → guard records → Service entity lock.
     */
    static void assertTransitionAllowed(ObjectProvider<ServiceTicketTransitionGuard> guards, Actor actor,
                                        long entityId, long ticketId, ServiceTicketCommand command) {
        ServiceTicketTransitionGuard guard = guards == null ? null : guards.getIfAvailable();
        if (guard != null) {
            guard.assertAllowed(actor, entityId, ticketId, command);
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket addWorkNote(Actor actor, long entityId, long ticketId, ServiceTicketWorkNoteRequest request) {
        return addWorkNote(actor, entityId, ticketId, request, null);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket addWorkNoteAsOf(Actor actor, long entityId, long ticketId,
                                         ServiceTicketWorkNoteRequest request, LocalDate businessDate) {
        return addWorkNote(actor, entityId, ticketId, request,
                Objects.requireNonNull(businessDate, "businessDate"));
    }

    private ServiceTicket addWorkNote(Actor actor, long entityId, long ticketId,
                                      ServiceTicketWorkNoteRequest request, LocalDate requestedBusinessDate) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(request, "request");
        requirePositiveTicketId(ticketId);
        entityWriteLock.lock(entityId);
        TicketHeader header = findHeader(entityId, ticketId, true);
        TicketEvent existing = findEventByRequestKey(entityId, ticketId, request.requestKey());
        if (existing != null) {
            if (existing.eventType().equals("WORK_NOTE") && existing.detail().equals(request.note())
                    && (requestedBusinessDate == null
                    || existing.businessDate().filter(requestedBusinessDate::equals).isPresent())) {
                return loadTicket(entityId, ticketId);
            }
            throw new IllegalArgumentException("Ticket event request key was already used with different content");
        }
        if (header.state() == ServiceTicketState.CANCELLED) {
            throw new IllegalArgumentException("Cancelled service tickets cannot receive new work notes");
        }
        Instant occurredAt = clock.instant();
        LocalDate businessDate = requestedBusinessDate == null
                ? businessDate(header, occurredAt) : requestedBusinessDate;
        validateBusinessDate(entityId, ticketId, header, businessDate, occurredAt);
        insertEvent(entityId, ticketId, nextEventNumber(entityId, ticketId), request.requestKey(), "WORK_NOTE",
                header.state(), header.state(), request.note(), actor.id(), occurredAt, businessDate);
        platform.recordAuditEvent(actor, "Service ticket work note added: " + reference(ticketId));
        return loadTicket(entityId, ticketId);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public ServiceTicketSlaStatus slaStatus(Actor actor, long entityId, long ticketId, Instant measuredAt) {
        requireEntityAccess(actor, entityId);
        requirePositiveTicketId(ticketId);
        TicketHeader header = findHeader(entityId, ticketId, false);
        BusinessHoursCalendar calendar = loadCalendar(entityId, ticketId, header);
        ServiceSlaPolicy policy = policy(header);
        ServiceSlaEvaluation evaluation = sla.evaluate(header.openedAt(), measuredAt, policy, calendar);
        return new ServiceTicketSlaStatus(ticketId, measuredAt, evaluation);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ServiceSlaBacklogSnapshot slaBacklog(Actor actor, long entityId, Instant openedAtFromInclusive,
                                                Instant openedAtBeforeExclusive, Instant measuredAt) {
        requireEntityAccess(actor, entityId);
        Objects.requireNonNull(openedAtFromInclusive, "openedAtFromInclusive");
        Objects.requireNonNull(openedAtBeforeExclusive, "openedAtBeforeExclusive");
        Objects.requireNonNull(measuredAt, "measuredAt");
        if (!openedAtBeforeExclusive.isAfter(openedAtFromInclusive)) {
            throw new IllegalArgumentException("Service SLA opening interval must be non-empty");
        }

        Instant sourceSnapshotAt = clock.instant();
        List<TicketSlaHeader> headers = jdbc.query("SELECT " + SLA_TICKET_COLUMNS + " FROM service_ticket"
                        + " WHERE entity_id = ? AND state IN (?, ?, ?) ORDER BY id",
                SLA_TICKET_MAPPER, entityId, ServiceTicketState.OPEN.name(), ServiceTicketState.IN_PROGRESS.name(),
                ServiceTicketState.WAITING_FOR_PARTS.name());
        long eligibleTicketCount = 0;
        long breachedTicketCount = 0;
        for (TicketSlaHeader header : headers) {
            // opened_at is ISO text with optional fractional digits; compare parsed Instants for exact boundaries.
            if (header.openedAt().isBefore(openedAtFromInclusive)
                    || !header.openedAt().isBefore(openedAtBeforeExclusive)
                    || header.openedAt().isAfter(measuredAt)) {
                continue;
            }
            BusinessHoursCalendar calendar = loadCalendar(entityId, header.ticketId(), header.zoneId(),
                    header.opensAt(), header.closesAt());
            ServiceSlaPolicy policy = new ServiceSlaPolicy(
                    Duration.ofSeconds(header.targetSeconds(), header.targetNanos()));
            ServiceSlaEvaluation evaluation = sla.evaluate(header.openedAt(), measuredAt, policy, calendar);
            eligibleTicketCount++;
            if (evaluation.breached()) {
                breachedTicketCount++;
            }
        }
        return new ServiceSlaBacklogSnapshot(entityId, openedAtFromInclusive, openedAtBeforeExclusive, measuredAt,
                sourceSnapshotAt, eligibleTicketCount, breachedTicketCount);
    }

    private void requireAdministrator(Actor actor) {
        Objects.requireNonNull(actor, "actor");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator may change service tickets");
        }
    }

    private void requireEntityAccess(Actor actor, long entityId) {
        Objects.requireNonNull(actor, "actor");
        if (entityId < 1 || platform.legalEntity(actor, entityId).id() != entityId) {
            throw new IllegalArgumentException("Legal entity does not exist");
        }
    }

    private void requirePositiveTicketId(long ticketId) {
        if (ticketId < 1) {
            throw new IllegalArgumentException("Service ticket identifier must be positive");
        }
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public void validateAsOfBusinessDate(Actor actor, long entityId, long ticketId, LocalDate businessDate) {
        requireAdministrator(actor);
        requireEntityAccess(actor, entityId);
        requirePositiveTicketId(ticketId);
        Objects.requireNonNull(businessDate, "businessDate");
        TicketHeader header = findHeader(entityId, ticketId, false);
        validateBusinessDate(entityId, ticketId, header, businessDate, clock.instant());
    }

    private void validateBusinessDate(long entityId, long ticketId, TicketHeader header,
                                      LocalDate businessDate, Instant recordedAt) {
        if (businessDate.isBefore(header.openedOn())) {
            throw new IllegalArgumentException("Service ticket business date cannot precede its opening date.");
        }
        ZoneId zone = ZoneId.of(header.slaZoneId());
        if (businessDate.isAfter(recordedAt.atZone(zone).toLocalDate())) {
            throw new IllegalArgumentException("Service ticket business date cannot be in the future.");
        }
        Optional<LocalDate> lastBusinessDate = lastBusinessDate(entityId, ticketId);
        if (lastBusinessDate.isPresent() && businessDate.isBefore(lastBusinessDate.get())) {
            throw new IllegalArgumentException("Service ticket business dates must not move backwards.");
        }
    }

    private Optional<LocalDate> lastBusinessDate(long entityId, long ticketId) {
        return jdbc.query("SELECT business_date FROM service_ticket_event WHERE entity_id = ? AND ticket_id = ?"
                        + " AND business_date IS NOT NULL ORDER BY event_number DESC LIMIT 1",
                (rs, row) -> rs.getDate("business_date").toLocalDate(), entityId, ticketId).stream().findFirst();
    }

    private static LocalDate businessDate(TicketHeader header, Instant at) {
        return at.atZone(ZoneId.of(header.slaZoneId())).toLocalDate();
    }

    private TicketHeader findByRequestKey(long entityId, String requestKey) {
        List<TicketHeader> headers = jdbc.query("SELECT " + HEADER_COLUMNS + " FROM service_ticket"
                        + " WHERE entity_id = ? AND request_key = ? FOR UPDATE",
                HEADER_MAPPER, entityId, requestKey);
        return headers.isEmpty() ? null : headers.getFirst();
    }

    private boolean matches(ServiceTicket ticket, ServiceTicketOpenRequest request) {
        return ticket.assetId() == request.assetId() && ticket.issueCode().equals(request.issueCode())
                && ticket.description().equals(request.description()) && ticket.slaPolicy().equals(request.slaPolicy())
                && ticket.businessHoursCalendar().equals(request.businessHoursCalendar())
                && ticket.slaEvidenceReference().equals(request.slaEvidenceReference());
    }

    private long insertTicket(long entityId, ServiceTicketOpenRequest request, InstalledAsset asset,
                              Instant openedAt, LocalDate openedOn, WarrantyCoverageResult coverage) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO service_ticket"
                    + " (entity_id, request_key, asset_id, customer_account_id, customer_reference, customer_name,"
                    + " sku_id, sku_code, sku_name, serial_code, source_sales_order_id, source_sales_order_reference,"
                    + " source_shipment_id, source_shipment_reference, issue_code, description, opened_at, opened_on,"
                    + " state, warranty_status, warranty_coverage_starts_on, warranty_coverage_ends_on_inclusive,"
                    + " warranty_evidence_reference, sla_target_seconds, sla_target_nanos, sla_zone_id,"
                    + " sla_opens_at, sla_closes_at, sla_evidence_reference)"
                    + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    new String[] {"ID"});
            statement.setLong(1, entityId);
            statement.setString(2, request.requestKey());
            statement.setLong(3, asset.id());
            statement.setLong(4, asset.snapshot().customerAccountId());
            statement.setString(5, asset.customerReference());
            statement.setString(6, asset.customerName());
            statement.setLong(7, asset.snapshot().skuId());
            statement.setString(8, asset.skuCode());
            statement.setString(9, asset.skuName());
            statement.setString(10, asset.snapshot().serialCode());
            statement.setLong(11, asset.snapshot().sourceSalesOrderId());
            statement.setString(12, asset.sourceSalesOrderReference());
            statement.setLong(13, asset.snapshot().sourceShipmentId());
            statement.setString(14, asset.sourceShipmentReference());
            statement.setString(15, request.issueCode());
            statement.setString(16, request.description());
            statement.setString(17, openedAt.toString());
            statement.setDate(18, Date.valueOf(openedOn));
            statement.setString(19, ServiceTicketState.OPEN.name());
            statement.setString(20, coverage.status().name());
            statement.setDate(21, Date.valueOf(coverage.coverageStartsOn()));
            statement.setDate(22, Date.valueOf(coverage.coverageEndsOnInclusive()));
            statement.setString(23, asset.warrantyEvidenceReference());
            statement.setLong(24, request.slaPolicy().targetBusinessTime().getSeconds());
            statement.setInt(25, request.slaPolicy().targetBusinessTime().getNano());
            statement.setString(26, request.businessHoursCalendar().zoneId().getId());
            statement.setTime(27, Time.valueOf(request.businessHoursCalendar().opensAt()));
            statement.setTime(28, Time.valueOf(request.businessHoursCalendar().closesAt()));
            statement.setString(29, request.slaEvidenceReference());
            return statement;
        }, key);
        Number generatedId = key.getKey();
        if (generatedId == null) {
            throw new IllegalStateException("Database did not return a Service ticket identifier");
        }
        return generatedId.longValue();
    }

    /** Resolves the active classification for a new ticket without changing later ticket snapshots. */
    private ServiceTicketSkillSnapshot resolveSkillSnapshot(Actor actor, long entityId, String issueCode) {
        Optional<ServiceSkillMappingRevision> active = skillMappings.activeRevision(actor, entityId);
        if (active.isEmpty()) {
            return unresolvedSkillSnapshot();
        }
        return active.get().entries().stream().filter(entry -> entry.issueCode().equals(issueCode)).findFirst()
                .map(entry -> new ServiceTicketSkillSnapshot(MappingStatus.RESOLVED, active.get().revision(),
                        entry.requirements()))
                .orElseGet(JdbcServiceTicketService::unresolvedSkillSnapshot);
    }

    /** Persists the immutable classification captured for a newly created ticket. */
    private void insertSkillSnapshot(long entityId, long ticketId, ServiceTicketSkillSnapshot snapshot) {
        jdbc.update("INSERT INTO service_ticket_skill_snapshot"
                        + " (entity_id, ticket_id, mapping_status, mapping_revision) VALUES (?, ?, ?, ?)",
                entityId, ticketId, snapshot.mappingStatus().name(), snapshot.mappingRevision());
        for (int index = 0; index < snapshot.requirements().size(); index++) {
            ServiceTicketSkillRequirement requirement = snapshot.requirements().get(index);
            jdbc.update("INSERT INTO service_ticket_skill_snapshot_requirement"
                            + " (entity_id, ticket_id, requirement_number, skill_reference,"
                            + " minimum_illustrative_level) VALUES (?, ?, ?, ?, ?)",
                    entityId, ticketId, index + 1, requirement.skillReference(), requirement.minimumIllustrativeLevel());
        }
    }

    /** Reads the persisted classification snapshot, treating a missing legacy row as unresolved. */
    private ServiceTicketSkillSnapshot loadSkillSnapshot(long entityId, long ticketId) {
        List<SkillSnapshotHeader> headers = jdbc.query("SELECT mapping_status, mapping_revision"
                        + " FROM service_ticket_skill_snapshot WHERE entity_id = ? AND ticket_id = ?",
                (resultSet, row) -> new SkillSnapshotHeader(MappingStatus.valueOf(
                        resultSet.getString("mapping_status")), resultSet.getString("mapping_revision")),
                entityId, ticketId);
        if (headers.isEmpty()) {
            return unresolvedSkillSnapshot();
        }
        SkillSnapshotHeader header = headers.getFirst();
        List<ServiceTicketSkillRequirement> requirements = jdbc.query("SELECT skill_reference,"
                        + " minimum_illustrative_level FROM service_ticket_skill_snapshot_requirement"
                        + " WHERE entity_id = ? AND ticket_id = ? ORDER BY requirement_number",
                (resultSet, row) -> new ServiceTicketSkillRequirement(resultSet.getString("skill_reference"),
                        resultSet.getString("minimum_illustrative_level")), entityId, ticketId);
        return new ServiceTicketSkillSnapshot(header.mappingStatus(), header.mappingRevision(), requirements);
    }

    /** Creates the explicit no-mapping state used for legacy and unmatched issue codes. */
    private static ServiceTicketSkillSnapshot unresolvedSkillSnapshot() {
        return new ServiceTicketSkillSnapshot(MappingStatus.UNRESOLVED, null, List.of());
    }

    private void insertCalendar(long entityId, long ticketId, BusinessHoursCalendar calendar) {
        calendar.workingDays().stream().sorted().forEach(day -> jdbc.update("INSERT INTO service_ticket_working_day"
                        + " (entity_id, ticket_id, day_of_week) VALUES (?, ?, ?)", entityId, ticketId, day.name()));
        calendar.holidays().stream().sorted().forEach(holiday -> jdbc.update("INSERT INTO service_ticket_holiday"
                        + " (entity_id, ticket_id, holiday_date) VALUES (?, ?, ?)",
                entityId, ticketId, Date.valueOf(holiday)));
    }

    private void insertEvent(long entityId, long ticketId, int eventNumber, String requestKey, String eventType,
                             ServiceTicketState fromState, ServiceTicketState toState, String detail,
                             String actorId, Instant occurredAt, LocalDate businessDate) {
        jdbc.update("INSERT INTO service_ticket_event"
                        + " (entity_id, ticket_id, event_number, request_key, event_type, from_state, to_state,"
                        + " detail, actor_id, occurred_at, business_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, ticketId, eventNumber, requestKey, eventType,
                fromState == null ? null : fromState.name(), toState.name(), detail, actorId, occurredAt.toString(),
                Date.valueOf(businessDate));
    }

    private TicketHeader findHeader(long entityId, long ticketId, boolean forUpdate) {
        String sql = "SELECT " + HEADER_COLUMNS + " FROM service_ticket WHERE entity_id = ? AND id = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        try {
            return jdbc.queryForObject(sql, HEADER_MAPPER, entityId, ticketId);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("Service ticket does not exist for this legal entity", exception);
        }
    }

    private TicketEvent findEventByRequestKey(long entityId, long ticketId, String requestKey) {
        List<TicketEvent> events = jdbc.query("SELECT event_number, request_key, event_type, from_state, to_state,"
                        + " detail, actor_id, occurred_at, business_date FROM service_ticket_event"
                        + " WHERE entity_id = ? AND ticket_id = ? AND request_key = ?",
                (rs, row) -> {
                    String fromState = rs.getString("from_state");
                    return new TicketEvent(rs.getInt("event_number"), rs.getString("request_key"),
                            rs.getString("event_type"), fromState == null ? null : ServiceTicketState.valueOf(fromState),
                            ServiceTicketState.valueOf(rs.getString("to_state")), rs.getString("detail"),
                            rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at")),
                            Optional.ofNullable(rs.getDate("business_date")).map(Date::toLocalDate));
                }, entityId, ticketId, requestKey);
        return events.isEmpty() ? null : events.getFirst();
    }

    private int nextEventNumber(long entityId, long ticketId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM service_ticket_event"
                + " WHERE entity_id = ? AND ticket_id = ?", Integer.class, entityId, ticketId);
        if (count == null || count == Integer.MAX_VALUE) {
            throw new IllegalStateException("Service ticket history event number cannot be allocated");
        }
        return count + 1;
    }

    private ServiceTicket loadTicket(long entityId, long ticketId) {
        TicketHeader header = findHeader(entityId, ticketId, false);
        BusinessHoursCalendar calendar = loadCalendar(entityId, ticketId, header);
        List<ServiceTicketHistoryEntry> history = jdbc.query("SELECT event_number, request_key, event_type,"
                        + " from_state, to_state, detail, actor_id, occurred_at, business_date"
                        + " FROM service_ticket_event"
                        + " WHERE entity_id = ? AND ticket_id = ? ORDER BY event_number",
                (rs, row) -> {
                    String fromState = rs.getString("from_state");
                    return new ServiceTicketHistoryEntry(rs.getInt("event_number"), rs.getString("request_key"),
                            rs.getString("event_type"), fromState == null ? null : ServiceTicketState.valueOf(fromState),
                            ServiceTicketState.valueOf(rs.getString("to_state")), rs.getString("detail"),
                            rs.getString("actor_id"), Instant.parse(rs.getString("occurred_at")),
                            Optional.ofNullable(rs.getDate("business_date")).map(Date::toLocalDate));
                }, entityId, ticketId);
        WarrantyCoverageResult coverage = new WarrantyCoverageResult(header.warrantyStatus(),
                header.sourceSalesOrderId(), header.sourceShipmentId(), header.serialCode(), header.issueCode(),
                header.openedOn(), header.warrantyCoverageStartsOn(), header.warrantyCoverageEndsOnInclusive());
        return new ServiceTicket(header.id(), header.entityId(), reference(header.id()), header.assetId(),
                header.customerAccountId(), header.customerReference(), header.customerName(), header.skuId(),
                header.skuCode(), header.skuName(), header.serialCode(), header.sourceSalesOrderId(),
                header.sourceSalesOrderReference(), header.sourceShipmentId(), header.sourceShipmentReference(),
                header.issueCode(), header.description(), header.openedAt(), header.openedOn(), header.state(),
                coverage, header.warrantyEvidenceReference(), policy(header), calendar,
                header.slaEvidenceReference(), history, loadSkillSnapshot(entityId, ticketId));
    }

    private BusinessHoursCalendar loadCalendar(long entityId, long ticketId, TicketHeader header) {
        return loadCalendar(entityId, ticketId, header.slaZoneId(), header.slaOpensAt(), header.slaClosesAt());
    }

    private BusinessHoursCalendar loadCalendar(long entityId, long ticketId, String slaZoneId,
                                               LocalTime opensAt, LocalTime closesAt) {
        Set<DayOfWeek> workingDays = new TreeSet<>(jdbc.query("SELECT day_of_week FROM service_ticket_working_day"
                        + " WHERE entity_id = ? AND ticket_id = ? ORDER BY day_of_week",
                (rs, row) -> DayOfWeek.valueOf(rs.getString("day_of_week")), entityId, ticketId));
        Set<LocalDate> holidays = new TreeSet<>(jdbc.query("SELECT holiday_date FROM service_ticket_holiday"
                        + " WHERE entity_id = ? AND ticket_id = ? ORDER BY holiday_date",
                (rs, row) -> rs.getDate("holiday_date").toLocalDate(), entityId, ticketId));
        return new BusinessHoursCalendar(ZoneId.of(slaZoneId), workingDays, opensAt, closesAt, holidays);
    }

    private ServiceSlaPolicy policy(TicketHeader header) {
        return new ServiceSlaPolicy(Duration.ofSeconds(header.slaTargetSeconds(), header.slaTargetNanos()));
    }

    private ServiceTicketState parseState(String state) {
        if (state == null || state.isBlank()) {
            return null;
        }
        try {
            return ServiceTicketState.valueOf(state.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unknown service ticket state", exception);
        }
    }

    private static String reference(long ticketId) {
        return "SRV-" + ticketId;
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }

    private record TicketEvent(int eventNumber, String requestKey, String eventType,
                               ServiceTicketState fromState, ServiceTicketState toState, String detail,
                               String actorId, Instant occurredAt, Optional<LocalDate> businessDate) {}

    /** Minimal persisted values needed to evaluate SLA without loading customer, asset, or history details.
     *
     * @param ticketId persisted Service ticket identifier
     * @param openedAt opening instant in UTC
     * @param targetSeconds whole seconds in the persisted SLA target
     * @param targetNanos fractional nanoseconds in the persisted SLA target
     * @param zoneId identifier of the persisted calendar time zone
     * @param opensAt local calendar opening time
     * @param closesAt local calendar closing time
     */
    private record TicketSlaHeader(long ticketId, Instant openedAt, long targetSeconds, int targetNanos,
                                   String zoneId, LocalTime opensAt, LocalTime closesAt) {}

    private record SkillSnapshotHeader(MappingStatus mappingStatus, String mappingRevision) {}

    private record TicketHeader(long entityId, long id, String requestKey, long assetId,
                                long customerAccountId, String customerReference, String customerName,
                                long skuId, String skuCode, String skuName, String serialCode,
                                long sourceSalesOrderId, String sourceSalesOrderReference,
                                long sourceShipmentId, String sourceShipmentReference,
                                String issueCode, String description, Instant openedAt, LocalDate openedOn,
                                ServiceTicketState state,
                                org.kitchensink.erp.service.api.WarrantyCoverageStatus warrantyStatus,
                                String warrantyEvidenceReference,
                                LocalDate warrantyCoverageStartsOn, LocalDate warrantyCoverageEndsOnInclusive,
                                long slaTargetSeconds, int slaTargetNanos, String slaZoneId,
                                LocalTime slaOpensAt, LocalTime slaClosesAt, String slaEvidenceReference) {}
}