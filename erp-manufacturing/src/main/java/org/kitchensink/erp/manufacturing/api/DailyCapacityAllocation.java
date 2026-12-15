// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Positive minutes tentatively allocated to an operation on one work-center date.
 *
 * @param operatingDate date of the allocation
 * @param minutes positive operation minutes assigned to the date
 */
public record DailyCapacityAllocation(LocalDate operatingDate, BigDecimal minutes) {
    /** Creates a positive date-level minute allocation. */
    public DailyCapacityAllocation {
        Objects.requireNonNull(operatingDate, "operatingDate");
        Objects.requireNonNull(minutes, "minutes");
        if (minutes.signum() <= 0) {
            throw new IllegalArgumentException("Daily allocated minutes must be positive");
        }
    }
}