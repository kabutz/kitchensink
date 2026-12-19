// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import org.kitchensink.erp.foundation.api.Actor;

/**
 * Optional port consulted by every public Service ticket state change before Service takes its own locks.
 *
 * <p>Service owns this interface; a coordinating module (Workflow) may implement it without Service depending on
 * that module. The guard joins the caller's transaction and must not suspend or commit independently. Commands
 * whose target state keeps the ticket bookable ({@code START_WORK}, {@code RESUME_WORK}, {@code REOPEN}) are
 * always permitted; other commands may be rejected with {@link ServiceTicketTransitionConflictException}.
 */
public interface ServiceTicketTransitionGuard {
    /**
     * Rejects a ticket command that would conflict with state owned by the implementing module.
     *
     * @param actor administrator applying the command
     * @param entityId legal entity that owns the ticket
     * @param ticketId Service ticket identifier
     * @param command command Service is about to validate and apply
     * @throws ServiceTicketTransitionConflictException when the command is not currently allowed
     */
    void assertAllowed(Actor actor, long entityId, long ticketId, ServiceTicketCommand command);

    /**
     * Reports whether a command keeps the ticket in an appointment-eligible state.
     *
     * @param command ticket command
     * @return {@code true} for {@code START_WORK}, {@code RESUME_WORK} and {@code REOPEN}
     */
    static boolean keepsTicketBookable(ServiceTicketCommand command) {
        return command == ServiceTicketCommand.START_WORK || command == ServiceTicketCommand.RESUME_WORK
                || command == ServiceTicketCommand.REOPEN;
    }
}
