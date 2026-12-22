// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.loader;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;
import org.kitchensink.erp.service.api.ServiceTicket;
import org.kitchensink.erp.service.api.ServiceTicketOpenRequest;
import org.kitchensink.erp.service.api.ServiceTicketTransitionRequest;
import org.kitchensink.erp.service.api.ServiceTicketWorkNoteRequest;

/** Restricted Service operations for loading explicitly dated demo ticket history. */
public interface ServiceTicketLoaderService {
    /** Opens a ticket with an explicit historical business date while retaining the actual opening timestamp.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param request validated installed-asset and SLA evidence
     * @param openedOn historical ticket opening date in the request calendar zone
     * @return the persisted ticket and its initial history
     * @throws IllegalArgumentException if the ticket or date is invalid, future-dated, or conflicts with a retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket openTicketAsOf(Actor actor, long entityId, ServiceTicketOpenRequest request, LocalDate openedOn);

    /** Applies a ticket transition on an explicit business date and retains its actual event timestamp.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket identifier
     * @param request idempotent transition and explanation
     * @param businessDate historical business date in the ticket calendar zone
     * @return the persisted ticket after the transition or exact retry
     * @throws IllegalArgumentException if the transition or date is invalid, out of order, or conflicts with a retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket transitionAsOf(Actor actor, long entityId, long ticketId,
                                 ServiceTicketTransitionRequest request, LocalDate businessDate);

    /** Appends a work note on an explicit business date and retains its actual event timestamp.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket identifier
     * @param request idempotent note content
     * @param businessDate historical business date in the ticket calendar zone
     * @return the persisted ticket after the note or exact retry
     * @throws IllegalArgumentException if the date is invalid, out of order, or conflicts with a retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket addWorkNoteAsOf(Actor actor, long entityId, long ticketId,
                                  ServiceTicketWorkNoteRequest request, LocalDate businessDate);

    /** Issues ticket parts through Inventory using the request's explicit consumed-on date.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId active Service ticket identifier
     * @param request exact parts and historical Inventory movement date
     * @return the persisted Service link and Inventory movement
     * @throws IllegalArgumentException if the ticket, date, stock, or idempotent retry is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServicePartConsumption consumePartsAsOf(Actor actor, long entityId, long ticketId,
                                            ServicePartConsumptionRequest request);

    /** Records completed work on an explicit business date distinct from its invoice date and actual timestamp.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId active Service ticket identifier
     * @param request authorized completed-work evidence
     * @param performedOn historical date on which the work was performed
     * @return the immutable billable-work source and updated ticket
     * @throws IllegalArgumentException if the ticket, date, work evidence, or idempotent retry is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceBillableWork recordCompletionAsOf(Actor actor, long entityId, long ticketId,
                                             ServiceBillableWorkRequest request, LocalDate performedOn);
}