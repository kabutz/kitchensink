// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;

/**
 * Coordinates Service ticket appointments with Workforce in one shared transaction.
 *
 * <p>Workflow validates the ticket and its immutable skill snapshot through the public Service API, books or
 * cancels through the public Workforce API, and owns the relationship and its history. Lock order is
 * {@code legal_entity} → Workflow ticket serialization → Service → Workforce employee.
 */
public interface ServiceAppointmentWorkflowService {
    /**
     * Books an appointment for an OPEN or IN_PROGRESS ticket with a resolved skill snapshot.
     *
     * @param actor administrator
     * @param entityId legal entity that owns the ticket and employee
     * @param ticketId Service ticket
     * @param request employee, window and retry key
     * @return the active relationship; an exact replay returns the original without revalidation
     * @throws SecurityException for a non-administrator
     * @throws IllegalArgumentException for malformed input, a missing or foreign ticket, or a changed replay
     * @throws IllegalStateException for an ineligible ticket, an existing active appointment, or a Workforce conflict
     */
    ServiceAppointmentRelationship bookServiceAppointment(Actor actor, long entityId, long ticketId,
                                                          ServiceAppointmentBookingRequest request);

    /**
     * Cancels the ticket's active appointment.
     *
     * @param actor administrator
     * @param entityId legal entity
     * @param ticketId Service ticket
     * @param externalKey cancellation retry key, normalized once
     * @param reason required operator reason, trimmed, at most 300 characters (the Workforce limit)
     * @return the cancelled relationship; an exact replay returns the prior cancellation
     * @throws IllegalArgumentException for malformed input, a ticket never booked, or a changed replay
     * @throws IllegalStateException when the ticket has no active appointment to cancel
     */
    ServiceAppointmentRelationship cancelServiceAppointment(Actor actor, long entityId, long ticketId,
                                                            String externalKey, String reason);

    /**
     * Reads the ticket's active relationship, or its most recent cancelled one.
     *
     * @param actor actor authorized for the entity
     * @param entityId legal entity
     * @param ticketId Service ticket
     * @return the relationship with history
     * @throws IllegalArgumentException when the ticket has never been booked
     */
    ServiceAppointmentRelationship serviceAppointment(Actor actor, long entityId, long ticketId);

    /**
     * Applies a generic ticket transition inside a Workflow transaction. Service still enforces the appointment
     * guard, so this wrapper is a convenience, not the enforcement point.
     *
     * @param actor administrator
     * @param entityId legal entity
     * @param ticketId Service ticket
     * @param request transition command
     * @return the updated ticket
     */
    ServiceTicket transitionTicket(Actor actor, long entityId, long ticketId, ServiceTicketTransitionRequest request);
}
