// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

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
 */
public record ServiceTicketHistoryEntry(int eventNumber, String requestKey, String eventType,
                                        ServiceTicketState fromState, ServiceTicketState toState,
                                        String detail, String actorId, Instant occurredAt) {
    /** Creates a validated immutable history event. */
    public ServiceTicketHistoryEntry {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(toState, "toState");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (eventNumber < 1 || requestKey.isBlank() || eventType.isBlank() || detail.isBlank() || actorId.isBlank()) {
            throw new IllegalArgumentException("Service ticket history event is invalid");
        }
    }
}