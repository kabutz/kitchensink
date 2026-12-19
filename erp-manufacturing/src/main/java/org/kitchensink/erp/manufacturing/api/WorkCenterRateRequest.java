// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable request for one append-only work-center labor and overhead rate row.
 *
 * @param requestKey entity-local idempotency key
 * @param workCenterId owning work-center identifier
 * @param effectiveFrom inclusive first date for the rates
 * @param hourlyRate hourly labor rate in the entity's functional currency
 * @param overheadPercent overhead absorption as a percentage of direct labor
 */
public record WorkCenterRateRequest(String requestKey, long workCenterId, LocalDate effectiveFrom,
                                    BigDecimal hourlyRate, BigDecimal overheadPercent) {
    private static final BigDecimal MAX_HOURLY_RATE = new BigDecimal("1000000");
    private static final BigDecimal MAX_OVERHEAD_PERCENT = new BigDecimal("1000");

    /** Validates and normalizes a stable work-center rate request.
     *
     * @throws NullPointerException if a required value is null
     * @throws IllegalArgumentException if identity, date or rate values are outside the contract
     */
    public WorkCenterRateRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(hourlyRate, "hourlyRate");
        Objects.requireNonNull(overheadPercent, "overheadPercent");
        requestKey = requestKey.trim();
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || workCenterId < 1) {
            throw new IllegalArgumentException("Work-center rate identity is invalid");
        }
        validateDecimal(hourlyRate, "Hourly rate");
        validateDecimal(overheadPercent, "Overhead percentage");
        if (hourlyRate.signum() < 0 || hourlyRate.compareTo(MAX_HOURLY_RATE) >= 0) {
            throw new IllegalArgumentException("Hourly rate must be non-negative and below 1000000");
        }
        if (overheadPercent.signum() < 0 || overheadPercent.compareTo(MAX_OVERHEAD_PERCENT) > 0) {
            throw new IllegalArgumentException("Overhead percentage must be between 0 and 1000 inclusive");
        }
    }

    private static void validateDecimal(BigDecimal value, String name) {
        if (value.scale() > 4 || Math.abs((long) value.scale()) > 120 || value.precision() > 120) {
            throw new IllegalArgumentException(name + " supports at most four decimal places");
        }
    }
}