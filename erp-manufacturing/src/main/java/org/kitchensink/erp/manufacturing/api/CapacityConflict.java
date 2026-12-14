// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Capacity shortage that prevents one operation from being fully scheduled.
 *
 * @param sequence blocked routing operation sequence
 * @param workCenterId opaque work-center identifier
 * @param requiredMinutes exact operation load
 * @param availableMinutes free capacity by the operation deadline
 * @param shortageMinutes required minus available minutes
 */
public record CapacityConflict(int sequence, long workCenterId, BigDecimal requiredMinutes,
                               BigDecimal availableMinutes, BigDecimal shortageMinutes) {
    /** Creates a consistent positive capacity-conflict snapshot. */
    public CapacityConflict {
        Objects.requireNonNull(requiredMinutes, "requiredMinutes");
        Objects.requireNonNull(availableMinutes, "availableMinutes");
        Objects.requireNonNull(shortageMinutes, "shortageMinutes");
        if (sequence < 1 || workCenterId < 1 || requiredMinutes.signum() <= 0
                || availableMinutes.signum() < 0 || shortageMinutes.signum() <= 0
                || requiredMinutes.subtract(availableMinutes).compareTo(shortageMinutes) != 0) {
            throw new IllegalArgumentException("Capacity conflict identity and shortage values are inconsistent");
        }
    }
}