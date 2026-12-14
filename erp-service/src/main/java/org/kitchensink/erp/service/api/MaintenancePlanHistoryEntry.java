// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Immutable plan creation, completion or cancellation event.
 *
 * @param eventNumber stable event order within the plan
 * @param requestKey idempotency key for the command
 * @param eventType recorded lifecycle event
 * @param fromState prior state, absent only on creation
 * @param toState resulting plan state
 * @param completedOn date asserted for a completion event
 * @param detail cited evidence or cancellation explanation
 * @param actorId local persona that recorded the event
 * @param occurredAt UTC event timestamp
 */
public record MaintenancePlanHistoryEntry(int eventNumber, String requestKey, MaintenancePlanEventType eventType,
                                          Optional<MaintenancePlanState> fromState,
                                          MaintenancePlanState toState, Optional<LocalDate> completedOn,
                                          String detail, String actorId, Instant occurredAt) {
    /** Validates an immutable lifecycle event and its state/date combination. */
    public MaintenancePlanHistoryEntry {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(fromState, "fromState");
        Objects.requireNonNull(toState, "toState");
        Objects.requireNonNull(completedOn, "completedOn");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        boolean validState = switch (eventType) {
            case CREATED -> fromState.isEmpty() && toState == MaintenancePlanState.ACTIVE && completedOn.isEmpty();
            case COMPLETED -> fromState.orElse(null) == MaintenancePlanState.ACTIVE
                    && toState == MaintenancePlanState.ACTIVE && completedOn.isPresent();
            case CANCELLED -> fromState.orElse(null) == MaintenancePlanState.ACTIVE
                    && toState == MaintenancePlanState.CANCELLED && completedOn.isEmpty();
        };
        if (eventNumber < 1 || requestKey.isBlank() || requestKey.length() > 80 || detail.isBlank()
                || detail.length() > 160 || actorId.isBlank() || !validState) {
            throw new IllegalArgumentException("Maintenance plan history event is invalid");
        }
    }
}