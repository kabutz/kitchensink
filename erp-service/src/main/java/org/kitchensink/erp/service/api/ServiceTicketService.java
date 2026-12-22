// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped Service ticket persistence, history, completion and SLA monitoring. */
public interface ServiceTicketService {
    /** Opens a ticket for a registered asset and snapshots warranty and evidenced SLA terms.
     * @param actor administrator opening the ticket
     * @param entityId owning legal entity
     * @param request asset, issue and SLA evidence
     * @return persisted ticket and initial history
     * @throws IllegalArgumentException for invalid, missing, foreign, or changed idempotency content
     * @throws SecurityException when the actor is not an administrator
     */
    ServiceTicket openTicket(Actor actor, long entityId, ServiceTicketOpenRequest request);

    /** Opens the ticket with the requested historical opening date and real recording timestamp.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param request public ticket-opening evidence
     * @param openedOn business date in the supplied calendar zone
     * @return the persisted ticket
     * @throws IllegalArgumentException if the request or date is invalid, future-dated, or conflicts with a retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket openTicketAsOf(Actor actor, long entityId, ServiceTicketOpenRequest request, LocalDate openedOn);

    /** Reads one entity-owned ticket.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param ticketId persisted ticket ID
     * @return immutable ticket and history
     * @throws IllegalArgumentException when no entity-owned ticket exists
     */
    ServiceTicket ticket(Actor actor, long entityId, long ticketId);

    /** Searches by literal ticket reference, customer/SKU, serial, issue or source reference.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring
     * @param state optional state name
     * @param page zero-based page, 0 through 1000
     * @param size page size, 1 through 100
     * @return bounded ordered result page
     */
    ServiceTicketPage searchTickets(Actor actor, long entityId, String text, String state, int page, int size);

    /** Reads the current number of tickets in every state for one legal entity.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @return immutable counts in {@link ServiceTicketState} enum order, including zero-count states
     * @throws IllegalArgumentException when the legal entity does not exist
     * @throws SecurityException when the actor cannot access the entity
     */
    List<ServiceTicketStateCount> ticketCountsByState(Actor actor, long entityId);

    /** Applies an allowed transition and appends exactly one immutable event.
     * @param actor administrator changing ticket state
     * @param entityId owning legal entity
     * @param ticketId persisted ticket ID
     * @param request idempotent command and required explanation
     * @return ticket after the command or exact retry
     * @throws IllegalArgumentException for invalid state/command, missing ticket or changed retry content
     * @throws SecurityException when the actor is not an administrator
     */
    ServiceTicket transition(Actor actor, long entityId, long ticketId, ServiceTicketTransitionRequest request);

    /** Applies a lifecycle command with its historical business date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param request lifecycle command and idempotency key
     * @param businessDate event date in the ticket calendar zone
     * @return the persisted ticket after the event or exact retry
     * @throws IllegalArgumentException if the command or date is invalid, out of order, or conflicts with a retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket transitionAsOf(Actor actor, long entityId, long ticketId,
                                 ServiceTicketTransitionRequest request, LocalDate businessDate);

    /** Validates an explicit business date against ticket opening, calendar and latest known event dates.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted ticket ID
     * @param businessDate proposed business date in the ticket calendar zone
     * @throws IllegalArgumentException if the ticket does not exist or the date precedes opening, is in the future,
     *                                  or moves backwards
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    void validateAsOfBusinessDate(Actor actor, long entityId, long ticketId, LocalDate businessDate);

    /** Completes a ticket with parts only after the referenced immutable Service work source exists.
     * @param actor administrator completing the ticket
     * @param entityId owning legal entity
     * @param ticketId ticket to complete
     * @param billableWorkId persisted Service billable-work source proving completion and part lineage
     * @return ticket after the guarded completion event
     * @throws IllegalArgumentException for missing evidence, changed state or foreign ticket/source
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ServiceTicket completeWithParts(Actor actor, long entityId, long ticketId, long billableWorkId);

    /** Completes a ticket against its persisted billable-work source with a historical date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param billableWorkId persisted completed-work source
     * @param businessDate completion event date in the ticket calendar zone
     * @return the persisted completed ticket
     * @throws IllegalArgumentException if the date or completion evidence is invalid or conflicts with the ticket
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket completeWithPartsAsOf(Actor actor, long entityId, long ticketId,
                                        long billableWorkId, LocalDate businessDate);

    /** Appends an idempotent work note without changing ticket state.
     * @param actor administrator recording the note
     * @param entityId owning legal entity
     * @param ticketId persisted ticket ID
     * @param request idempotent note request
     * @return ticket with appended history or exact retry
     */
    ServiceTicket addWorkNote(Actor actor, long entityId, long ticketId, ServiceTicketWorkNoteRequest request);

    /** Appends a work note with its historical business date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId persisted Service ticket
     * @param request note content and idempotency key
     * @param businessDate event date in the ticket calendar zone
     * @return the persisted ticket after the note or exact retry
     * @throws IllegalArgumentException if the note or date is invalid, out of order, or conflicts with a retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceTicket addWorkNoteAsOf(Actor actor, long entityId, long ticketId,
                                  ServiceTicketWorkNoteRequest request, LocalDate businessDate);

    /** Measures the persisted ticket SLA at a caller-selected instant using its stored calendar snapshot.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param ticketId persisted ticket ID
     * @param measuredAt explicit measurement instant
     * @return exact business-time SLA result
     */
    ServiceTicketSlaStatus slaStatus(Actor actor, long entityId, long ticketId, Instant measuredAt);

    /** Reads the active-ticket SLA population and evidence in one consistent Service source snapshot.
     *
     * <p>The opening interval is half-open. Current active states are evaluated at the same explicit measurement
     * instant using each ticket's stored policy and business-hours calendar. Only aggregate counts and source
     * timestamps are returned; this operation does not reconstruct historical ticket states.</p>
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param openedAtFromInclusive inclusive lower bound for ticket opening instants
     * @param openedAtBeforeExclusive exclusive upper bound for ticket opening instants
     * @param measuredAt common instant used to evaluate every eligible ticket
     * @return aggregate counts, interval, measurement instant, and source snapshot time
     * @throws IllegalArgumentException if the entity, interval, or persisted SLA/calendar evidence is invalid
     * @throws SecurityException when the actor cannot access the entity
     * @throws NullPointerException if the actor or a required instant is null
     */
    ServiceSlaBacklogSnapshot slaBacklog(Actor actor, long entityId, Instant openedAtFromInclusive,
                                         Instant openedAtBeforeExclusive, Instant measuredAt);
}