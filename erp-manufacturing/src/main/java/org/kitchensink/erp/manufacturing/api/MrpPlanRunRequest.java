// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** Idempotent request to persist one MRP result from caller-supplied snapshots.
 *
 * @param requestKey stable entity-local key for retry detection
 * @param planRequest immutable demand, supply and policy snapshots
 */
public record MrpPlanRunRequest(String requestKey, MrpPlanRequest planRequest) {
    /** Validates and normalizes the retry key. */
    public MrpPlanRunRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(planRequest, "planRequest");
        requestKey = requestKey.trim();
        if (requestKey.isEmpty() || requestKey.length() > 80
                || requestKey.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("MRP request key must contain 1–80 printable characters");
        }
    }
}