// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Duration;
import java.util.Objects;

/** Exact business-time elapsed/remaining result and strict-after-boundary breach state.
 *
 * @param elapsedBusinessTime business duration between opening and measurement
 * @param targetBusinessTime configured positive SLA target
 * @param remainingBusinessTime target minus elapsed, floored at zero
 * @param breached true only when elapsed business time exceeds the target
 */
public record ServiceSlaEvaluation(Duration elapsedBusinessTime, Duration targetBusinessTime,
                                   Duration remainingBusinessTime, boolean breached) {
    /** Creates a result with internally consistent elapsed, target and remaining durations. */
    public ServiceSlaEvaluation {
        Objects.requireNonNull(elapsedBusinessTime, "elapsedBusinessTime");
        Objects.requireNonNull(targetBusinessTime, "targetBusinessTime");
        Objects.requireNonNull(remainingBusinessTime, "remainingBusinessTime");
        if (elapsedBusinessTime.isNegative() || targetBusinessTime.isZero() || targetBusinessTime.isNegative()
                || remainingBusinessTime.isNegative()) {
            throw new IllegalArgumentException("SLA evaluation durations are invalid");
        }
        Duration expectedRemaining = targetBusinessTime.compareTo(elapsedBusinessTime) > 0
                ? targetBusinessTime.minus(elapsedBusinessTime) : Duration.ZERO;
        if (!remainingBusinessTime.equals(expectedRemaining)
                || breached != (elapsedBusinessTime.compareTo(targetBusinessTime) > 0)) {
            throw new IllegalArgumentException("SLA evaluation result is inconsistent with its durations");
        }
    }
}