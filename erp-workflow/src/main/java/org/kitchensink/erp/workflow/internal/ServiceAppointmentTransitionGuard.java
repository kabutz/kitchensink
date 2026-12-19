// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceTicketCommand;
import org.kitchensink.erp.service.api.ServiceTicketTransitionConflictException;
import org.kitchensink.erp.service.api.ServiceTicketTransitionGuard;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Blocks Service ticket commands that would leave a ticket with an active appointment outside OPEN/IN_PROGRESS.
 *
 * <p>Reads only Workflow-owned records and never calls Service, so there is no bean cycle or reverse module
 * dependency. Commands that keep the ticket bookable return before any lock is taken; that keeps Service paths
 * which already hold the Service entity lock (such as part consumption starting work) out of the lock order.
 * Blocked-command checks take {@code legal_entity} and then the ticket serialization row, before Service's own
 * entity lock, matching booking and cancellation.
 */
public class ServiceAppointmentTransitionGuard implements ServiceTicketTransitionGuard {
    private final JdbcTemplate jdbc;

    /**
     * Creates the guard.
     *
     * @param jdbc transaction-aware access to Workflow-owned relationship records
     */
    public ServiceAppointmentTransitionGuard(JdbcTemplate jdbc) {
        this.jdbc = Objects.requireNonNull(jdbc, "jdbc");
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(propagation = Propagation.REQUIRED)
    public void assertAllowed(Actor actor, long entityId, long ticketId, ServiceTicketCommand command) {
        Objects.requireNonNull(command, "command");
        if (ServiceTicketTransitionGuard.keepsTicketBookable(command)) {
            return;
        }
        if (jdbc.queryForList("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId)
                .isEmpty()) {
            return; // Service rejects the unknown entity itself.
        }
        if (jdbc.queryForList("SELECT ticket_id FROM workflow_service_ticket_serialization "
                + "WHERE entity_id = ? AND ticket_id = ? FOR UPDATE", Long.class, entityId, ticketId).isEmpty()) {
            return; // Never booked: nothing to protect.
        }
        Long active = jdbc.queryForObject("SELECT COUNT(*) FROM workflow_service_appointment "
                + "WHERE entity_id = ? AND active_ticket_id = ?", Long.class, entityId, ticketId);
        if (active != null && active > 0) {
            throw new ServiceTicketTransitionConflictException("Service ticket SRV-" + ticketId
                    + " has an active appointment; cancel the appointment before applying " + command + ".");
        }
    }
}
