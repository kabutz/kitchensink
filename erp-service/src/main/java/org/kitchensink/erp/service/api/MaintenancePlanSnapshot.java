// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.Objects;

/** Caller-supplied snapshot of a recurring maintenance plan and its installed asset.
 *
 * @param entityId owning legal entity asserted by the caller
 * @param planReference stable opaque plan reference unique in one preview
 * @param installedAssetId Service installed-asset identifier asserted by the caller
 * @param lastCompletedOn date of the latest completed maintenance
 * @param intervalDays positive recurrence interval in calendar days
 */
public record MaintenancePlanSnapshot(long entityId, String planReference, long installedAssetId,
                                      LocalDate lastCompletedOn, int intervalDays) {
    /** Validates the explicit plan snapshot without resolving its ownership or persistence. */
    public MaintenancePlanSnapshot {
        Objects.requireNonNull(planReference, "planReference");
        Objects.requireNonNull(lastCompletedOn, "lastCompletedOn");
        planReference = planReference.trim();
        if (entityId < 1 || installedAssetId < 1 || planReference.isEmpty() || planReference.length() > 100
                || planReference.codePoints().anyMatch(Character::isISOControl) || intervalDays < 1) {
            throw new IllegalArgumentException("Maintenance plan snapshot is invalid");
        }
    }
}
