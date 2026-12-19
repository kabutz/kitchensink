// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

/** Domain conflict raised when a ticket command is blocked by an active external commitment such as an appointment. */
public class ServiceTicketTransitionConflictException extends IllegalStateException {
    private static final long serialVersionUID = 1L;

    /**
     * Creates the conflict.
     *
     * @param message operator-facing explanation
     */
    public ServiceTicketTransitionConflictException(String message) {
        super(message);
    }
}
