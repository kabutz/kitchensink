// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable audit-friendly state event for a persisted work order.
 *
 * @param eventNumber one-based sequence within the work order
 * @param fromState previous state, or null for initial draft creation
 * @param toState resulting state
 * @param reason release/cancellation/production-start reason, or null for creation and completion
 * @param actorId stable local persona identifier
 * @param occurredAt UTC event timestamp
 * @param releaseBusinessDate optional business date for the RELEASED transition; null for legacy releases and other
 *     events
 */
public record WorkOrderHistoryEntry(int eventNumber, WorkOrderState fromState, WorkOrderState toState,
                                    String reason, String actorId, Instant occurredAt,
                                    LocalDate releaseBusinessDate) {
    /** Preserves the original constructor for callers without persisted release-date evidence. */
    public WorkOrderHistoryEntry(int eventNumber, WorkOrderState fromState, WorkOrderState toState,
                                 String reason, String actorId, Instant occurredAt) {
        this(eventNumber, fromState, toState, reason, actorId, occurredAt, null);
    }

    /** Validates persisted draft, release, cancellation, production-start and completion transitions. */
    public WorkOrderHistoryEntry {
        Objects.requireNonNull(toState, "toState");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        boolean validTransition = switch (eventNumber) {
            case 1 -> fromState == null && toState == WorkOrderState.DRAFT && reason == null;
            case 2 -> fromState == WorkOrderState.DRAFT
                    && (toState == WorkOrderState.CANCELLED || toState == WorkOrderState.RELEASED)
                    && validReason(reason);
            case 3 -> fromState == WorkOrderState.RELEASED && toState == WorkOrderState.IN_PROGRESS
                    && validReason(reason);
            case 4 -> fromState == WorkOrderState.IN_PROGRESS && toState == WorkOrderState.COMPLETED
                    && reason == null;
            default -> false;
        };
        boolean invalidReleaseDate = releaseBusinessDate != null
                && (eventNumber != 2 || toState != WorkOrderState.RELEASED);
        if (actorId.isBlank() || actorId.length() > 80 || !validTransition || invalidReleaseDate) {
            throw new IllegalArgumentException("Work-order history event is invalid");
        }
    }

    /** Validates printable nonblank transition reasons within the persisted column limit. */
    private static boolean validReason(String reason) {
        return reason != null && !reason.isBlank() && reason.length() <= 240
                && reason.codePoints().noneMatch(Character::isISOControl);
    }
}