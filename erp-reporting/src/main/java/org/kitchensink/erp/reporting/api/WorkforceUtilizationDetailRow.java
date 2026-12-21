// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.util.Objects;

/** One administrator-only employee row from the bounded Workforce detail page.
 * @param employeeId stable Workforce employee identifier
 * @param reference fictional entity-scoped employee reference
 * @param displayName fictional employee label
 * @param scheduledSeconds wall-clock seconds from scheduled shifts
 * @param approvedLeaveScheduledSeconds scheduled weekday seconds covered by approved leave
 * @param availableSeconds scheduled seconds remaining after approved leave
 * @param approvedWorkedSeconds approved time-entry seconds less full reversals
 * @param overPlanSeconds approved-worked seconds above available scheduled seconds
 * @param scheduledHours scheduled seconds rounded to four decimal places for display
 * @param approvedLeaveScheduledHours approved-leave seconds rounded to four decimal places for display
 * @param availableHours available seconds rounded to four decimal places for display
 * @param approvedWorkedHours approved-worked seconds rounded to four decimal places for display
 * @param utilizationPercent percentage rounded to two decimal places, or {@code null} without availability
 * @param overPlanHours over-plan seconds rounded to four decimal places for display
 * @param status calculated state, including the zero-denominator case
 */
public record WorkforceUtilizationDetailRow(long employeeId, String reference, String displayName,
        long scheduledSeconds, long approvedLeaveScheduledSeconds, long availableSeconds,
        long approvedWorkedSeconds, long overPlanSeconds, BigDecimal scheduledHours,
        BigDecimal approvedLeaveScheduledHours, BigDecimal availableHours, BigDecimal approvedWorkedHours,
        BigDecimal utilizationPercent, BigDecimal overPlanHours, WorkforceUtilizationStatus status) {
    /** Validates the bounded detail row and its derived availability.
     * @throws IllegalArgumentException if an identity or source value is invalid
     */
    public WorkforceUtilizationDetailRow {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(displayName, "displayName");
        Objects.requireNonNull(scheduledHours, "scheduledHours");
        Objects.requireNonNull(approvedLeaveScheduledHours, "approvedLeaveScheduledHours");
        Objects.requireNonNull(availableHours, "availableHours");
        Objects.requireNonNull(approvedWorkedHours, "approvedWorkedHours");
        Objects.requireNonNull(overPlanHours, "overPlanHours");
        Objects.requireNonNull(status, "status");
        if (employeeId < 1 || reference.isBlank() || scheduledSeconds < 0 || approvedLeaveScheduledSeconds < 0
                || approvedLeaveScheduledSeconds > scheduledSeconds
                || availableSeconds != scheduledSeconds - approvedLeaveScheduledSeconds
                || approvedWorkedSeconds < 0 || overPlanSeconds != Math.max(0, approvedWorkedSeconds - availableSeconds)
                || ((status == WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY)
                != (availableSeconds == 0 && utilizationPercent == null))
                || ((status == WorkforceUtilizationStatus.CALCULATED)
                != (availableSeconds > 0 && utilizationPercent != null))) {
            throw new IllegalArgumentException("Invalid workforce utilization detail values.");
        }
    }
}