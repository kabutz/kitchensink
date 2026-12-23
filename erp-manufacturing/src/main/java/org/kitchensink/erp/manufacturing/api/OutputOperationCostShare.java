// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Exact-cent portion of one authoritative operation allocation assigned to output or residual WIP.
 *
 * @param allocationId Manufacturing operation-cost allocation identifier
 * @param amount exact assigned amount in functional currency
 */
public record OutputOperationCostShare(long allocationId, BigDecimal amount) {
    /** Validates one persisted non-negative exact-cent share. */
    public OutputOperationCostShare {
        Objects.requireNonNull(amount, "amount");
        if (allocationId < 1 || amount.signum() < 0 || amount.scale() > 2) {
            throw new IllegalArgumentException("Persisted operation-cost share is invalid");
        }
    }
}