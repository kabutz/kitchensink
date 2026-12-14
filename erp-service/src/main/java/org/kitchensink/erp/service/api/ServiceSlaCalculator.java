// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Objects;

/** Pure business-time measurement for one service-level interval. */
public final class ServiceSlaCalculator {
    /** Creates a stateless business-time calculator. */
    public ServiceSlaCalculator() {
    }

    /**
     * Measures scheduled business time and compares it with an SLA target.
     *
     * <p>Each working date contributes the intersection of the instant interval and its local window, unless
     * the date is a holiday. Local boundaries use {@link LocalDate#atTime(java.time.LocalTime)} followed by
     * {@link ZonedDateTime#ofLocal(java.time.LocalDateTime, java.time.ZoneId, java.time.ZoneOffset)} with a null
     * preferred offset, matching Java's standard zone resolution for gaps and overlaps. The target boundary is
     * still within SLA; a breach begins only after elapsed business time is strictly greater than the target.</p>
     *
     * @param openedAt service interval start instant
     * @param measuredAt instant at which elapsed SLA time is evaluated
     * @param policy positive target business duration
     * @param calendar time zone, working weekdays, daily window and holiday set
     * @return exact elapsed/remaining business durations and breach state
     * @throws IllegalArgumentException if measuredAt precedes openedAt
     * @throws NullPointerException if a required input is null
     */
    public ServiceSlaEvaluation evaluate(Instant openedAt, Instant measuredAt,
                                        ServiceSlaPolicy policy, BusinessHoursCalendar calendar) {
        Objects.requireNonNull(openedAt, "openedAt");
        Objects.requireNonNull(measuredAt, "measuredAt");
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(calendar, "calendar");
        if (measuredAt.isBefore(openedAt)) {
            throw new IllegalArgumentException("SLA measurement instant must not precede ticket opening");
        }
        Duration elapsed = businessTimeBetween(openedAt, measuredAt, calendar);
        Duration remaining = policy.targetBusinessTime().compareTo(elapsed) > 0
                ? policy.targetBusinessTime().minus(elapsed) : Duration.ZERO;
        boolean breached = elapsed.compareTo(policy.targetBusinessTime()) > 0;
        return new ServiceSlaEvaluation(elapsed, policy.targetBusinessTime(), remaining, breached);
    }

    private Duration businessTimeBetween(Instant start, Instant end, BusinessHoursCalendar calendar) {
        LocalDate firstDate = start.atZone(calendar.zoneId()).toLocalDate();
        LocalDate lastDate = end.atZone(calendar.zoneId()).toLocalDate();
        Duration total = Duration.ZERO;
        LocalDate date = firstDate;
        while (true) {
            if (calendar.workingDays().contains(date.getDayOfWeek()) && !calendar.holidays().contains(date)) {
                ZonedDateTime localOpen = date.atTime(calendar.opensAt()).atZone(calendar.zoneId());
                ZonedDateTime localClose = date.atTime(calendar.closesAt()).atZone(calendar.zoneId());
                Instant intervalStart = start.isAfter(localOpen.toInstant()) ? start : localOpen.toInstant();
                Instant intervalEnd = end.isBefore(localClose.toInstant()) ? end : localClose.toInstant();
                if (intervalEnd.isAfter(intervalStart)) {
                    total = total.plus(Duration.between(intervalStart, intervalEnd));
                }
            }
            if (date.equals(lastDate)) {
                break;
            }
            date = date.plusDays(1);
        }
        return total;
    }
}