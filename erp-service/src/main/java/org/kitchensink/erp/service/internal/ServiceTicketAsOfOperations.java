// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;

/** Internal date-aware operations shared by the Service loader and transactional coordinators. */
public interface ServiceTicketAsOfOperations {
    /** Opens the ticket with the requested historical opening date and real recording timestamp.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param request public ticket-opening evidence
     * @param openedOn business date in the supplied calendar zone
     * @return the persisted ticket
     */
    ServiceTicket openTicketAsOf(Actor actor, long entityId, ServiceTicketOpenRequest request, LocalDate openedOn);

    /** Applies a lifecycle command with its historical business date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param request lifecycle command and idempotency key
     * @param businessDate event date in the ticket calendar zone
     * @return the persisted ticket after the event or exact retry
     */
    ServiceTicket transitionAsOf(Actor actor, long entityId, long ticketId,
                                 ServiceTicketTransitionRequest request, LocalDate businessDate);

    /** Appends a work note with its historical business date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param request note content and idempotency key
     * @param businessDate event date in the ticket calendar zone
     * @return the persisted ticket after the note or exact retry
     */
    ServiceTicket addWorkNoteAsOf(Actor actor, long entityId, long ticketId,
                                  ServiceTicketWorkNoteRequest request, LocalDate businessDate);

    /** Completes a ticket against its persisted billable-work source with a historical date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param billableWorkId persisted completed-work source
     * @param businessDate completion event date in the ticket calendar zone
     * @return the persisted completed ticket
     */
    ServiceTicket completeWithPartsAsOf(Actor actor, long entityId, long ticketId,
                                        long billableWorkId, LocalDate businessDate);

    /** Validates an explicit date against ticket opening, calendar and latest known event dates.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param businessDate proposed business date in the ticket calendar zone
     */
    void validateAsOfBusinessDate(Actor actor, long entityId, long ticketId, LocalDate businessDate);
}