// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketSkillRequirement;
import org.kitchensink.erp.service.api.ServiceTicketSkillSnapshot;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketTransitionGuard;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.workflow.api.ServiceAppointmentBookingRequest;
import org.kitchensink.erp.workflow.api.ServiceAppointmentHistoryEntry;
import org.kitchensink.erp.workflow.api.ServiceAppointmentRelationship;
import org.kitchensink.erp.workflow.api.ServiceAppointmentState;
import org.kitchensink.erp.workflow.api.ServiceAppointmentWorkflowService;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointment;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentRequest;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentSkillRequirement;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentStatus;
import org.kitchensink.erp.workforce.api.WorkforceSkillLevel;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** Books and cancels Service ticket appointments with Workforce and owns the relationship and its history. */
public class ServiceAppointmentWorkflowServiceImpl implements ServiceAppointmentWorkflowService {
    static final String CREATE = "SERVICE_APPOINTMENT_CREATE";
    static final String CANCEL = "SERVICE_APPOINTMENT_CANCEL";
    private static final Pattern KEY = Pattern.compile("[a-z0-9][a-z0-9:_.-]{0,99}");
    private static final int MAX_REASON = 300;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final ServiceTicketService tickets;
    private final WorkforceService workforce;
    private final Clock clock;

    /**
     * Creates the coordinator. The guard is a mandatory dependency so booking cannot be exposed unless Service
     * ticket transitions are protected by it.
     *
     * @param jdbc transaction-aware access for locks and Workflow-owned records
     * @param platform entity authorization and audit
     * @param tickets public Service ticket reads and transitions
     * @param workforce public appointment commands
     * @param guard the Service transition guard over the same records
     * @param clock timestamp source for relationship history
     */
    public ServiceAppointmentWorkflowServiceImpl(JdbcTemplate jdbc, PlatformService platform,
                                                 ServiceTicketService tickets, WorkforceService workforce,
                                                 ServiceTicketTransitionGuard guard, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
        this.platform = Objects.requireNonNull(platform, "platform");
        this.tickets = Objects.requireNonNull(tickets, "tickets");
        this.workforce = Objects.requireNonNull(workforce, "workforce");
        Objects.requireNonNull(guard, "Service ticket transition guard is required for appointment booking");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceAppointmentRelationship bookServiceAppointment(Actor actor, long entityId, long ticketId,
                                                                 ServiceAppointmentBookingRequest request) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(ticketId, "Service ticket");
        Objects.requireNonNull(request, "Service appointment booking request is required.");
        requirePositive(request.employeeId(), "Employee");
        if (request.startsAt() == null || request.endsAt() == null) {
            throw new IllegalArgumentException("Appointment start and end are required.");
        }
        String key = canonicalKey(request.externalKey());
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        Stored replay = storedBy("create_key", entityId, key);
        if (replay != null) {
            if (replay.ticketId() != ticketId || replay.employeeId() != request.employeeId()
                    || !replay.startsAt().equals(request.startsAt()) || !replay.endsAt().equals(request.endsAt())
                    || !Objects.equals(replay.startOffset(), request.startOffset())
                    || !Objects.equals(replay.endOffset(), request.endOffset())) {
                throw new IllegalArgumentException("Appointment key was already used with a different booking.");
            }
            return relationship(replay);
        }

        lockTicket(entityId, ticketId, true);
        if (storedActive(entityId, ticketId) != null) {
            throw new IllegalStateException("Service ticket SRV-" + ticketId
                    + " already has an active appointment; cancel it before booking another.");
        }
        ServiceTicket ticket = tickets.ticket(actor, entityId, ticketId);
        if (ticket.entityId() != entityId) {
            throw new IllegalArgumentException("Service ticket does not belong to the selected legal entity.");
        }
        if (ticket.state() != ServiceTicketState.OPEN && ticket.state() != ServiceTicketState.IN_PROGRESS) {
            throw new IllegalStateException("Only OPEN or IN_PROGRESS Service tickets can receive an appointment.");
        }
        ServiceTicketSkillSnapshot skills = ticket.skillSnapshot();
        if (skills == null || skills.mappingStatus() != ServiceTicketSkillSnapshot.MappingStatus.RESOLVED) {
            throw new IllegalStateException("Service ticket has no resolved required-skill snapshot.");
        }
        List<WorkforceServiceAppointmentSkillRequirement> required = skills.requirements().stream()
                .map(ServiceAppointmentWorkflowServiceImpl::workforceRequirement).toList();

        WorkforceServiceAppointment appointment = workforce.createServiceAppointment(actor, entityId,
                new WorkforceServiceAppointmentRequest(key, ticketId, request.employeeId(),
                        skills.mappingRevision(), required, request.startsAt(), request.startOffset(),
                        request.endsAt(), request.endOffset()));
        if (appointment.entityId() != entityId || appointment.serviceTicketId() != ticketId
                || appointment.employeeId() != request.employeeId() || !key.equals(appointment.createKey())
                || appointment.status() != WorkforceServiceAppointmentStatus.BOOKED
                || !skills.mappingRevision().equals(appointment.skillMappingRevision())
                || !required.equals(appointment.requiredSkills())) {
            throw new IllegalStateException("Workforce appointment does not match the requested booking.");
        }

        Instant now = clock.instant();
        jdbc.update("INSERT INTO workflow_service_appointment (entity_id, ticket_id, active_ticket_id, "
                        + "appointment_id, employee_id, starts_at, start_offset, ends_at, end_offset, state, "
                        + "create_key, created_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)",
                entityId, ticketId, ticketId, appointment.id(), request.employeeId(),
                request.startsAt(), offsetId(request.startOffset()),
                request.endsAt(), offsetId(request.endOffset()), key, actor.id(), utc(now));
        Stored stored = storedBy("create_key", entityId, key);
        appendHistory(stored, CREATE, key, ServiceAppointmentState.ACTIVE, null, actor, now);
        platform.recordAuditEvent(actor, "Workflow booked Workforce appointment " + appointment.id()
                + " for employee " + request.employeeId() + " on Service ticket SRV-" + ticketId + ".");
        return relationship(stored);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceAppointmentRelationship cancelServiceAppointment(Actor actor, long entityId, long ticketId,
                                                                   String externalKey, String reason) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(ticketId, "Service ticket");
        String key = canonicalKey(externalKey);
        if (reason == null || reason.trim().isEmpty() || reason.trim().length() > MAX_REASON) {
            throw new IllegalArgumentException("A cancellation reason of at most " + MAX_REASON
                    + " characters is required.");
        }
        String note = reason.trim();
        platform.legalEntity(actor, entityId);
        lockEntity(entityId);

        Stored replay = storedBy("cancel_key", entityId, key);
        if (replay != null) {
            if (replay.ticketId() != ticketId || !note.equals(replay.cancelReason())) {
                throw new IllegalArgumentException("Cancellation key was already used with a different request.");
            }
            return relationship(replay);
        }

        if (!lockTicket(entityId, ticketId, false)) {
            throw new IllegalArgumentException("Service ticket SRV-" + ticketId + " has no appointment.");
        }
        Stored active = storedActive(entityId, ticketId);
        if (active == null) {
            throw new IllegalStateException("Service ticket SRV-" + ticketId + " has no active appointment.");
        }
        WorkforceServiceAppointment cancelled = workforce.cancelServiceAppointment(actor, entityId,
                active.appointmentId(), key, note);
        if (cancelled.id() != active.appointmentId()
                || cancelled.status() != WorkforceServiceAppointmentStatus.CANCELLED
                || !key.equals(cancelled.cancelKey())) {
            throw new IllegalStateException("Workforce cancellation does not match the active appointment.");
        }

        Instant now = clock.instant();
        int changed = jdbc.update("UPDATE workflow_service_appointment SET state = 'CANCELLED', active_ticket_id = NULL, "
                        + "cancel_key = ?, cancel_reason = ?, cancelled_by = ?, cancelled_at = ? "
                        + "WHERE id = ? AND state = 'ACTIVE'",
                key, note, actor.id(), utc(now), active.id());
        if (changed != 1) {
            throw new IllegalStateException("Service appointment relationship changed during cancellation.");
        }
        Stored stored = storedBy("cancel_key", entityId, key);
        appendHistory(stored, CANCEL, key, ServiceAppointmentState.CANCELLED, note, actor, now);
        platform.recordAuditEvent(actor, "Workflow cancelled Workforce appointment " + active.appointmentId()
                + " on Service ticket SRV-" + ticketId + ".");
        return relationship(stored);
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public ServiceAppointmentRelationship serviceAppointment(Actor actor, long entityId, long ticketId) {
        requirePositive(entityId, "Legal entity");
        requirePositive(ticketId, "Service ticket");
        platform.legalEntity(actor, entityId);
        List<Stored> rows = jdbc.query("SELECT * FROM workflow_service_appointment WHERE entity_id = ? "
                + "AND ticket_id = ? ORDER BY CASE WHEN state = 'ACTIVE' THEN 0 ELSE 1 END, id DESC LIMIT 1",
                ROW, entityId, ticketId);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Service ticket SRV-" + ticketId + " has no appointment.");
        }
        return relationship(rows.getFirst());
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ServiceTicket transitionTicket(Actor actor, long entityId, long ticketId,
                                          ServiceTicketTransitionRequest request) {
        return tickets.transition(actor, entityId, ticketId, request);
    }

    /**
     * Normalizes a caller key exactly once: trim, lower-case with {@code Locale.ROOT}, then validate.
     *
     * @param externalKey caller key
     * @return canonical key passed unchanged to Workforce
     */
    static String canonicalKey(String externalKey) {
        String key = externalKey == null ? "" : externalKey.strip().toLowerCase(Locale.ROOT);
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException(
                    "Appointment key must be 1–100 letters, digits or :_.- characters, starting with a letter or digit.");
        }
        return key;
    }

    private static WorkforceServiceAppointmentSkillRequirement workforceRequirement(
            ServiceTicketSkillRequirement requirement) {
        return new WorkforceServiceAppointmentSkillRequirement(requirement.skillReference(),
                WorkforceSkillLevel.valueOf(requirement.minimumIllustrativeLevel()));
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    /** Locks the ticket serialization row, creating it first when requested; returns whether it exists. */
    private boolean lockTicket(long entityId, long ticketId, boolean create) {
        String select = "SELECT ticket_id FROM workflow_service_ticket_serialization "
                + "WHERE entity_id = ? AND ticket_id = ? FOR UPDATE";
        if (!jdbc.queryForList(select, Long.class, entityId, ticketId).isEmpty()) {
            return true;
        }
        if (!create) {
            return false;
        }
        // Creation is serialized by the legal_entity lock already held by every writer of this table.
        jdbc.update("INSERT INTO workflow_service_ticket_serialization (entity_id, ticket_id) VALUES (?, ?)",
                entityId, ticketId);
        return !jdbc.queryForList(select, Long.class, entityId, ticketId).isEmpty();
    }

    private Stored storedBy(String keyColumn, long entityId, String key) {
        List<Stored> rows = jdbc.query("SELECT * FROM workflow_service_appointment WHERE entity_id = ? AND "
                + keyColumn + " = ?", ROW, entityId, key);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Stored storedActive(long entityId, long ticketId) {
        List<Stored> rows = jdbc.query("SELECT * FROM workflow_service_appointment WHERE entity_id = ? "
                + "AND active_ticket_id = ?", ROW, entityId, ticketId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private void appendHistory(Stored stored, String operation, String key, ServiceAppointmentState state,
                               String detail, Actor actor, Instant now) {
        Integer next = jdbc.queryForObject("SELECT COALESCE(MAX(sequence_number), 0) + 1 FROM "
                + "workflow_service_appointment_history WHERE relationship_id = ?", Integer.class, stored.id());
        jdbc.update("INSERT INTO workflow_service_appointment_history (entity_id, relationship_id, sequence_number, "
                        + "operation, canonical_key, state, detail, actor_id, recorded_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                stored.entityId(), stored.id(), next, operation, key, state.name(), detail, actor.id(), utc(now));
    }

    private ServiceAppointmentRelationship relationship(Stored stored) {
        List<ServiceAppointmentHistoryEntry> history = jdbc.query("SELECT * FROM workflow_service_appointment_history "
                        + "WHERE relationship_id = ? ORDER BY sequence_number",
                (rs, row) -> new ServiceAppointmentHistoryEntry(rs.getInt("sequence_number"), rs.getString("operation"),
                        rs.getString("canonical_key"), ServiceAppointmentState.valueOf(rs.getString("state")),
                        rs.getString("detail"), rs.getString("actor_id"),
                        rs.getObject("recorded_at", OffsetDateTime.class).toInstant()), stored.id());
        return new ServiceAppointmentRelationship(stored.id(), stored.entityId(), stored.ticketId(),
                stored.appointmentId(), stored.employeeId(), stored.startsAt(), stored.startOffset(), stored.endsAt(),
                stored.endOffset(), stored.state(), stored.createKey(), stored.createdBy(), stored.createdAt(),
                stored.cancelKey(), stored.cancelReason(), stored.cancelledBy(), stored.cancelledAt(), history);
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static String offsetId(ZoneOffset offset) {
        return offset == null ? null : offset.getId();
    }

    private static ZoneOffset offset(String id) {
        return id == null ? null : ZoneOffset.of(id);
    }

    private static Instant instant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    private static void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only an administrator can change Service appointments.");
        }
    }

    private static void requirePositive(long value, String label) {
        if (value < 1) {
            throw new IllegalArgumentException(label + " identifier must be positive.");
        }
    }

    private static final RowMapper<Stored> ROW = (rs, row) -> new Stored(rs.getLong("id"), rs.getLong("entity_id"),
            rs.getLong("ticket_id"), rs.getLong("appointment_id"), rs.getLong("employee_id"),
            rs.getObject("starts_at", LocalDateTime.class), offset(rs.getString("start_offset")),
            rs.getObject("ends_at", LocalDateTime.class), offset(rs.getString("end_offset")),
            ServiceAppointmentState.valueOf(rs.getString("state")), rs.getString("create_key"),
            rs.getString("created_by"), instant(rs.getObject("created_at", OffsetDateTime.class)),
            rs.getString("cancel_key"), rs.getString("cancel_reason"), rs.getString("cancelled_by"),
            instant(rs.getObject("cancelled_at", OffsetDateTime.class)));

    private record Stored(long id, long entityId, long ticketId, long appointmentId, long employeeId,
                          LocalDateTime startsAt, ZoneOffset startOffset, LocalDateTime endsAt,
                          ZoneOffset endOffset, ServiceAppointmentState state, String createKey, String createdBy,
                          Instant createdAt, String cancelKey, String cancelReason, String cancelledBy,
                          Instant cancelledAt) {
    }
}
