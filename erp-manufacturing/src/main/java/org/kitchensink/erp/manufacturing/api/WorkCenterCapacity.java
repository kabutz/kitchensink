// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Daily available and already-committed work-center minutes supplied by the owning workflow.
 *
 * @param workCenterId opaque work-center identifier
 * @param operatingDate calendar date of the capacity window
 * @param capacityMinutes total capacity before existing commitments
 * @param committedMinutes minutes already committed to existing work
 */
public record WorkCenterCapacity(long workCenterId, LocalDate operatingDate, BigDecimal capacityMinutes,
                                 BigDecimal committedMinutes) {
    /**
     * Creates one non-negative capacity window; committed minutes may exceed capacity to reflect overload.
     *
     * @param workCenterId opaque work-center identifier
     * @param operatingDate calendar date of the capacity window
     * @param capacityMinutes total capacity before existing commitments
     * @param committedMinutes minutes already committed to existing work
     * @throws IllegalArgumentException if identity or minute values are invalid
     * @throws NullPointerException if a required value is null
     */
    public WorkCenterCapacity {
        Objects.requireNonNull(operatingDate, "operatingDate");
        Objects.requireNonNull(capacityMinutes, "capacityMinutes");
        Objects.requireNonNull(committedMinutes, "committedMinutes");
        if (workCenterId < 1 || capacityMinutes.signum() < 0 || committedMinutes.signum() < 0) {
            throw new IllegalArgumentException("Work-center capacity identity and minutes must be non-negative");
        }
    }
}