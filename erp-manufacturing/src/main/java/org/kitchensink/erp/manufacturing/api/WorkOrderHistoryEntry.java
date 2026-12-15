// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable audit-friendly state event for a persisted draft work order.
 *
 * @param eventNumber one-based sequence within the work order
 * @param fromState previous state, or null for initial draft creation
 * @param toState resulting state
 * @param reason cancellation reason, or null for initial draft creation
 * @param actorId stable local persona identifier
 * @param occurredAt UTC event timestamp
 */
public record WorkOrderHistoryEntry(int eventNumber, WorkOrderState fromState, WorkOrderState toState,
                                    String reason, String actorId, Instant occurredAt) {
    /** Validates the only persisted transitions supported by the draft-only service. */
    public WorkOrderHistoryEntry {
        Objects.requireNonNull(toState, "toState");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (actorId.isBlank() || actorId.length() > 80
                || (eventNumber == 1 && (fromState != null || toState != WorkOrderState.DRAFT || reason != null))
                || (eventNumber == 2 && (fromState != WorkOrderState.DRAFT || toState != WorkOrderState.CANCELLED
                || reason == null || reason.isBlank() || reason.length() > 240
                || reason.codePoints().anyMatch(Character::isISOControl)))
                || (eventNumber != 1 && eventNumber != 2)) {
            throw new IllegalArgumentException("Work-order history event is invalid");
        }
    }
}