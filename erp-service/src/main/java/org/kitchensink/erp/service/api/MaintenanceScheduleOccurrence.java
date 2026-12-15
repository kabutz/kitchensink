// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Objects;

/** One calculated recurrence date; it is not a service ticket or work order.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param planReference source plan reference
 * @param installedAssetId Service installed-asset identifier asserted by the caller
 * @param dueOn inclusive calculated maintenance due date
 * @param status classification relative to the preview's planning date
 */
public record MaintenanceScheduleOccurrence(long entityId, String planReference, long installedAssetId,
                                            LocalDate dueOn, MaintenanceScheduleStatus status) {
    /** Validates the immutable calculated occurrence. */
    public MaintenanceScheduleOccurrence {
        Objects.requireNonNull(planReference, "planReference");
        Objects.requireNonNull(dueOn, "dueOn");
        Objects.requireNonNull(status, "status");
        planReference = planReference.trim();
        if (entityId < 1 || installedAssetId < 1 || planReference.isEmpty() || planReference.length() > 100
                || planReference.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Maintenance occurrence identity is invalid");
        }
    }
}
