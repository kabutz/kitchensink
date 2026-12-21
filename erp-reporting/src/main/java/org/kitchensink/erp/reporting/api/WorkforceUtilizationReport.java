// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import org.kitchensink.erp.platform.api.LegalEntity;

/** Entity-wide workforce utilization for one inclusive period, with exact source seconds and display values.
 * @param entity authorized legal entity
 * @param startsOn inclusive first local date
 * @param endsOn inclusive final local date
 * @param timeZone current entity zone used for local shift boundaries
 * @param generatedAt Workforce source-snapshot generation instant
 * @param scheduledSeconds wall-clock seconds from scheduled shifts intersecting the range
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
 * @param limitationNote current-state and wall-clock interpretation note
 */
public record WorkforceUtilizationReport(LegalEntity entity, LocalDate startsOn, LocalDate endsOn,
        ZoneId timeZone, Instant generatedAt, long scheduledSeconds, long approvedLeaveScheduledSeconds,
        long availableSeconds, long approvedWorkedSeconds, long overPlanSeconds, BigDecimal scheduledHours,
        BigDecimal approvedLeaveScheduledHours, BigDecimal availableHours, BigDecimal approvedWorkedHours,
        BigDecimal utilizationPercent, BigDecimal overPlanHours, WorkforceUtilizationStatus status,
        String limitationNote) {
    /** Validates the report's source values and preserves a nullable percentage for zero availability. */
    public WorkforceUtilizationReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(startsOn, "startsOn");
        Objects.requireNonNull(endsOn, "endsOn");
        Objects.requireNonNull(timeZone, "timeZone");
        Objects.requireNonNull(generatedAt, "generatedAt");
        Objects.requireNonNull(scheduledHours, "scheduledHours");
        Objects.requireNonNull(approvedLeaveScheduledHours, "approvedLeaveScheduledHours");
        Objects.requireNonNull(availableHours, "availableHours");
        Objects.requireNonNull(approvedWorkedHours, "approvedWorkedHours");
        Objects.requireNonNull(overPlanHours, "overPlanHours");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (entity.id() < 1 || endsOn.isBefore(startsOn) || scheduledSeconds < 0
                || approvedLeaveScheduledSeconds < 0 || approvedLeaveScheduledSeconds > scheduledSeconds
                || availableSeconds != scheduledSeconds - approvedLeaveScheduledSeconds
                || approvedWorkedSeconds < 0 || overPlanSeconds != Math.max(0, approvedWorkedSeconds - availableSeconds)
                || ((status == WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY)
                != (availableSeconds == 0 && utilizationPercent == null))
                || ((status == WorkforceUtilizationStatus.CALCULATED)
                != (availableSeconds > 0 && utilizationPercent != null))
                || limitationNote.isBlank()) {
            throw new IllegalArgumentException("Invalid workforce utilization report values.");
        }
    }
}