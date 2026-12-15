// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable Service RMA opening or transition event.
 *
 * @param eventNumber stable event order
 * @param requestKey create/transition idempotency key
 * @param command transition command, or {@code null} for the opening event
 * @param fromStatus prior state, or {@code null} for the opening event
 * @param toStatus resulting state
 * @param detail immutable reason or operator explanation
 * @param actorId local persona that recorded the event
 * @param occurredAt event instant
 */
public record ServiceRmaHistoryEntry(int eventNumber, String requestKey, ServiceRmaCommand command,
                                     ServiceRmaStatus fromStatus, ServiceRmaStatus toStatus,
                                     String detail, String actorId, Instant occurredAt) {
    /** Validates one immutable RMA event.
     *
     * @param eventNumber stable event order
     * @param requestKey create/transition idempotency key
     * @param command transition command, or {@code null} for the opening event
     * @param fromStatus prior state, or {@code null} for the opening event
     * @param toStatus resulting state
     * @param detail immutable reason or operator explanation
     * @param actorId local persona that recorded the event
     * @param occurredAt event instant
     * @throws NullPointerException if required values are {@code null}
     * @throws IllegalArgumentException if the event shape is inconsistent
     */
    public ServiceRmaHistoryEntry {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(toStatus, "toStatus");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        boolean opening = fromStatus == null;
        if (eventNumber < 1 || requestKey.isBlank() || detail.isBlank() || actorId.isBlank()
                || opening != (command == null) || (opening && toStatus != ServiceRmaStatus.REQUESTED)) {
            throw new IllegalArgumentException("Service RMA history event is invalid.");
        }
    }
}