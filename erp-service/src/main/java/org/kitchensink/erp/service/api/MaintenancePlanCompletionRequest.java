// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Objects;

/** Idempotent operator assertion that a plan's maintenance was completed.
 *
 * @param requestKey stable command key unique within the plan
 * @param completedOn date the maintenance was completed
 * @param evidenceReference cited work record; this does not assert parts or billing effects
 */
public record MaintenancePlanCompletionRequest(String requestKey, LocalDate completedOn,
                                               String evidenceReference) {
    /** Validates and normalizes the completion evidence. */
    public MaintenancePlanCompletionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(completedOn, "completedOn");
        Objects.requireNonNull(evidenceReference, "evidenceReference");
        requestKey = requestKey.trim();
        evidenceReference = evidenceReference.trim();
        if (requestKey.isEmpty() || requestKey.length() > 80 || hasControls(requestKey)
                || evidenceReference.isEmpty() || evidenceReference.length() > 160
                || hasControls(evidenceReference)) {
            throw new IllegalArgumentException("Maintenance completion request is invalid");
        }
    }

    private static boolean hasControls(String value) {
        return value.codePoints().anyMatch(Character::isISOControl);
    }
}