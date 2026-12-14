// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Idempotent ticket state command with a required operator explanation.
 *
 * @param requestKey stable per-ticket command key
 * @param command explicit allowed state command
 * @param detail reason or work summary retained in ticket history
 */
public record ServiceTicketTransitionRequest(String requestKey, ServiceTicketCommand command, String detail) {
    /** Normalizes key and explanation, then validates the transition request. */
    public ServiceTicketTransitionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(detail, "detail");
        requestKey = requestKey.strip();
        detail = detail.strip();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._/-]{0,79}")
                || detail.isEmpty() || detail.length() > 500) {
            throw new IllegalArgumentException("Service ticket transition request is invalid");
        }
    }
}