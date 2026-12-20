// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/** Immutable evidence that an authorized user accepted actual time for a frozen work-order operation.
 *
 * @param id stable confirmation identifier
 * @param entityId owning legal entity
 * @param workOrderId confirmed work order
 * @param operationSequence frozen routing operation sequence
 * @param workCenterId work center captured by the frozen operation
 * @param actualMinutes accepted actual minutes
 * @param confirmedOn date used to select the effective work-center rate
 * @param currency entity functional currency copied from the applied rate
 * @param hourlyRateApplied effective hourly rate copied at confirmation
 * @param overheadPercentApplied effective overhead percentage copied at confirmation
 * @param laborAllocationId generated labor allocation identifier
 * @param laborAmount rounded labor amount in exact cents
 * @param overheadAllocationId generated overhead allocation identifier
 * @param overheadAmount rounded overhead amount in exact cents
 * @param confirmedAt UTC confirmation timestamp
 * @param confirmedBy authorized actor identifier
 * @param reversal immutable reversal evidence, if this confirmation was reversed
 */
public record OperationConfirmation(long id, long entityId, long workOrderId, int operationSequence,
                                     long workCenterId, BigDecimal actualMinutes, LocalDate confirmedOn,
                                     String currency, BigDecimal hourlyRateApplied, BigDecimal overheadPercentApplied,
                                     long laborAllocationId, BigDecimal laborAmount, long overheadAllocationId,
                                     BigDecimal overheadAmount, Instant confirmedAt, String confirmedBy,
                                     Optional<OperationReversal> reversal) {
    /** Validates the persisted confirmation snapshot and its two immutable allocation references. */
    public OperationConfirmation {
        Objects.requireNonNull(actualMinutes, "actualMinutes");
        Objects.requireNonNull(confirmedOn, "confirmedOn");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(hourlyRateApplied, "hourlyRateApplied");
        Objects.requireNonNull(overheadPercentApplied, "overheadPercentApplied");
        Objects.requireNonNull(laborAmount, "laborAmount");
        Objects.requireNonNull(overheadAmount, "overheadAmount");
        Objects.requireNonNull(confirmedAt, "confirmedAt");
        Objects.requireNonNull(confirmedBy, "confirmedBy");
        Objects.requireNonNull(reversal, "reversal");
        if (id < 1 || entityId < 1 || workOrderId < 1 || operationSequence < 1 || workCenterId < 1
                || laborAllocationId < 1 || overheadAllocationId < 1 || laborAllocationId == overheadAllocationId
                || !currency.matches("[A-Z]{3}") || actualMinutes.signum() < 0
                || hourlyRateApplied.signum() < 0 || overheadPercentApplied.signum() < 0
                || laborAmount.signum() < 0 || overheadAmount.signum() < 0 || confirmedBy.isBlank()) {
            throw new IllegalArgumentException("Persisted operation confirmation is invalid");
        }
    }
}