// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Idempotent cancellation explanation for a preventive-maintenance plan.
 *
 * @param requestKey stable command key unique within the plan
 * @param reason operator explanation retained in history
 */
public record MaintenancePlanCommandRequest(String requestKey, String reason) {
    /** Validates and normalizes the cancellation command. */
    public MaintenancePlanCommandRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(reason, "reason");
        requestKey = requestKey.trim();
        reason = reason.trim();
        if (requestKey.isEmpty() || requestKey.length() > 80 || reason.isEmpty() || reason.length() > 160
                || hasControls(requestKey) || hasControls(reason)) {
            throw new IllegalArgumentException("Maintenance plan cancellation request is invalid");
        }
    }

    private static boolean hasControls(String value) {
        return value.codePoints().anyMatch(Character::isISOControl);
    }
}