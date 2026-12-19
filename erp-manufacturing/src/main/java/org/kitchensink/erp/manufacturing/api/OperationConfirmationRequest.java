// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable request for accepting actual time on one frozen work-order operation.
 *
 * @param requestKey entity-local idempotency key
 * @param operationSequence frozen routing operation sequence
 * @param actualMinutes minutes reported by the authorized confirmer
 * @param confirmedOn date used to select the effective work-center rate
 */
public record OperationConfirmationRequest(String requestKey, int operationSequence,
                                           BigDecimal actualMinutes, LocalDate confirmedOn) {
    private static final BigDecimal MAX_ACTUAL_MINUTES = new BigDecimal("1000000");

    /** Validates and normalizes a stable confirmation request.
     *
     * @throws NullPointerException if a required value is null
     * @throws IllegalArgumentException if the key, operation, minutes, or date is invalid
     */
    public OperationConfirmationRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(actualMinutes, "actualMinutes");
        Objects.requireNonNull(confirmedOn, "confirmedOn");
        requestKey = requestKey.trim();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || operationSequence < 1) {
            throw new IllegalArgumentException("Operation confirmation identity is invalid");
        }
        if (actualMinutes.scale() > 3 || Math.abs((long) actualMinutes.scale()) > 120
                || actualMinutes.precision() > 120 || actualMinutes.signum() < 0
                || actualMinutes.compareTo(MAX_ACTUAL_MINUTES) > 0) {
            throw new IllegalArgumentException("Actual minutes must be between 0 and 1000000 with at most 3 decimals");
        }
    }
}