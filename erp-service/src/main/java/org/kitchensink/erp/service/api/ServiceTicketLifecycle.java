// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Pure allowed-transition rules for Service tickets.
 *
 * <p>Allowed transitions are {@code OPEN -> IN_PROGRESS/CANCELLED},
 * {@code IN_PROGRESS -> WAITING_FOR_PARTS/COMPLETED_NO_PARTS/COMPLETED_WITH_PARTS},
 * {@code WAITING_FOR_PARTS -> IN_PROGRESS}, and
 * {@code COMPLETED_NO_PARTS -> OPEN}. Parts completion is guarded by persisted billable evidence.</p>
 */
public final class ServiceTicketLifecycle {
    /** Creates a stateless transition calculator. */
    public ServiceTicketLifecycle() {}

    /** Resolves a requested transition or rejects an invalid state/command pair.
     * @param state current persisted state
     * @param command explicit ticket command
     * @return resulting persisted state
     * @throws IllegalArgumentException when the transition is not permitted
     */
    public ServiceTicketState transition(ServiceTicketState state, ServiceTicketCommand command) {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(command, "command");
        ServiceTicketState next = switch (command) {
            case START_WORK -> state == ServiceTicketState.OPEN ? ServiceTicketState.IN_PROGRESS : null;
            case WAIT_FOR_PARTS -> state == ServiceTicketState.IN_PROGRESS
                    ? ServiceTicketState.WAITING_FOR_PARTS : null;
            case RESUME_WORK -> state == ServiceTicketState.WAITING_FOR_PARTS
                    ? ServiceTicketState.IN_PROGRESS : null;
            case COMPLETE_NO_PARTS -> state == ServiceTicketState.IN_PROGRESS
                    ? ServiceTicketState.COMPLETED_NO_PARTS : null;
            case COMPLETE_WITH_PARTS -> state == ServiceTicketState.IN_PROGRESS
                    ? ServiceTicketState.COMPLETED_WITH_PARTS : null;
            case REOPEN -> state == ServiceTicketState.COMPLETED_NO_PARTS ? ServiceTicketState.OPEN : null;
            case CANCEL -> state == ServiceTicketState.OPEN ? ServiceTicketState.CANCELLED : null;
        };
        if (next == null) {
            throw new IllegalArgumentException("Service ticket command is not allowed from " + state);
        }
        return next;
    }
}