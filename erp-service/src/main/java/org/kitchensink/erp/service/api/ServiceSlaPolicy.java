// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Duration;
import java.util.Objects;

/** Positive business-time target for one service-level measurement.
 *
 * @param targetBusinessTime positive target duration
 */
public record ServiceSlaPolicy(Duration targetBusinessTime) {
    /** Creates a positive SLA target duration. */
    public ServiceSlaPolicy {
        Objects.requireNonNull(targetBusinessTime, "targetBusinessTime");
        if (targetBusinessTime.isZero() || targetBusinessTime.isNegative()) {
            throw new IllegalArgumentException("SLA target business time must be positive");
        }
    }
}