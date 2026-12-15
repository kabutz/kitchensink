// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Idempotent administrator command and explanation for a Service RMA transition.
 *
 * @param requestKey command idempotency key, unique within this RMA history
 * @param command requested transition
 * @param detail required operator explanation
 */
public record ServiceRmaTransitionRequest(String requestKey, ServiceRmaCommand command, String detail) {
    /** Validates and normalizes one RMA command.
     *
     * @param requestKey command idempotency key, unique within this RMA history
     * @param command requested transition
     * @param detail required operator explanation
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if the key or detail exceeds its bound or is blank
     */
    public ServiceRmaTransitionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(command, "command");
        Objects.requireNonNull(detail, "detail");
        requestKey = requestKey.strip();
        detail = detail.strip();
        if (requestKey.isEmpty() || requestKey.length() > 80 || detail.isEmpty() || detail.length() > 240) {
            throw new IllegalArgumentException("Service RMA command key and detail must be bounded and nonblank.");
        }
    }
}