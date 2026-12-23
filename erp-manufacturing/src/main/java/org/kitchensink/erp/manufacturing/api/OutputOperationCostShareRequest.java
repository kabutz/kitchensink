// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Assigns an exact non-negative cent amount from one operation allocation to output or residual WIP.
 *
 * @param allocationId authoritative Manufacturing operation-cost allocation identifier
 * @param amount amount assigned, represented exactly in cents
 */
public record OutputOperationCostShareRequest(long allocationId, BigDecimal amount) {
    /** Validates one explicit operation-cost share without resolving or reading the authoritative allocation. */
    public OutputOperationCostShareRequest {
        Objects.requireNonNull(amount, "amount");
        if (allocationId < 1 || amount.signum() < 0) {
            throw new IllegalArgumentException("Output operation-cost share is invalid");
        }
        try {
            amount.movePointRight(2).toBigIntegerExact();
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Output operation-cost share must be an exact cent amount", exception);
        }
    }
}