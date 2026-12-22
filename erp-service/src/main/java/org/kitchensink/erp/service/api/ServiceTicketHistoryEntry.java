// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Immutable state-change or work-note event in a Service ticket history.
 *
 * @param eventNumber stable event order
 * @param requestKey command/note idempotency key
 * @param eventType OPENED, a lifecycle command, or WORK_NOTE
 * @param fromState prior state, absent only on the opening event
 * @param toState resulting/current state
 * @param detail immutable explanation or note
 * @param actorId local persona that recorded the event
 * @param occurredAt UTC event instant
 * @param businessDate optional business date; empty only for legacy events with unknown dates
 */
public record ServiceTicketHistoryEntry(int eventNumber, String requestKey, String eventType,
                                        ServiceTicketState fromState, ServiceTicketState toState,
                                        String detail, String actorId, Instant occurredAt,
                                        Optional<LocalDate> businessDate) {
    /** Creates a validated immutable history event. */
    public ServiceTicketHistoryEntry {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(toState, "toState");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(businessDate, "businessDate");
        if (eventNumber < 1 || requestKey.isBlank() || eventType.isBlank() || detail.isBlank() || actorId.isBlank()) {
            throw new IllegalArgumentException("Service ticket history event is invalid");
        }
    }

    /** Creates a legacy-compatible event whose business date is unknown.
     * @param eventNumber stable event order
     * @param requestKey command/note idempotency key
     * @param eventType OPENED, a lifecycle command, or WORK_NOTE
     * @param fromState prior state, absent only on the opening event
     * @param toState resulting/current state
     * @param detail immutable explanation or note
     * @param actorId local persona that recorded the event
     * @param occurredAt UTC event instant
     */
    public ServiceTicketHistoryEntry(int eventNumber, String requestKey, String eventType,
                                     ServiceTicketState fromState, ServiceTicketState toState,
                                     String detail, String actorId, Instant occurredAt) {
        this(eventNumber, requestKey, eventType, fromState, toState, detail, actorId, occurredAt, Optional.empty());
    }
}