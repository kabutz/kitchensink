// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** Persisted effective-dated work-center labor and overhead rates.
 *
 * @param id immutable row identifier
 * @param entityId owning legal entity
 * @param workCenterId owning work center
 * @param effectiveFrom inclusive first date for the rates
 * @param currency entity functional ISO currency code
 * @param hourlyRate hourly labor rate
 * @param overheadPercent overhead absorption percentage of direct labor
 * @param recordedAt UTC instant when the row was created
 * @param recordedBy administrator who created the row
 */
public record WorkCenterRate(long id, long entityId, long workCenterId, LocalDate effectiveFrom,
                             String currency, BigDecimal hourlyRate, BigDecimal overheadPercent,
                             Instant recordedAt, String recordedBy) {
    /** Validates the persisted snapshot's required values and identifiers.
     *
     * @throws NullPointerException if a required snapshot value is null
     * @throws IllegalArgumentException if an identifier or currency is invalid
     */
    public WorkCenterRate {
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(hourlyRate, "hourlyRate");
        Objects.requireNonNull(overheadPercent, "overheadPercent");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(recordedBy, "recordedBy");
        if (id < 1 || entityId < 1 || workCenterId < 1 || !currency.matches("[A-Z]{3}")
                || recordedBy.isBlank()) {
            throw new IllegalArgumentException("Persisted work-center rate snapshot is invalid");
        }
    }
}