// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Objects;

/** Idempotent request to create a recurring plan for one registered installed asset.
 *
 * @param requestKey stable idempotency key within the entity
 * @param planReference operator-supplied plan reference unique within the entity
 * @param installedAssetId Service installed-asset identifier
 * @param firstDueOn first due date; it may be before today to represent overdue maintenance
 * @param intervalDays positive calendar-day interval, capped at ten years
 * @param evidenceReference cited maintenance agreement or schedule source
 */
public record MaintenancePlanCreateRequest(String requestKey, String planReference, long installedAssetId,
                                           LocalDate firstDueOn, int intervalDays, String evidenceReference) {
    /** Validates and normalizes the creation request. */
    public MaintenancePlanCreateRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(planReference, "planReference");
        Objects.requireNonNull(firstDueOn, "firstDueOn");
        Objects.requireNonNull(evidenceReference, "evidenceReference");
        requestKey = requestKey.trim();
        planReference = planReference.trim();
        evidenceReference = evidenceReference.trim();
        if (requestKey.isEmpty() || requestKey.length() > 80 || hasControls(requestKey)
                || planReference.isEmpty() || planReference.length() > 80 || hasControls(planReference)
                || installedAssetId < 1 || intervalDays < 1 || intervalDays > 3650
                || evidenceReference.isEmpty() || evidenceReference.length() > 160 || hasControls(evidenceReference)) {
            throw new IllegalArgumentException("Maintenance plan creation request is invalid");
        }
    }

    private static boolean hasControls(String value) {
        return value.codePoints().anyMatch(Character::isISOControl);
    }
}