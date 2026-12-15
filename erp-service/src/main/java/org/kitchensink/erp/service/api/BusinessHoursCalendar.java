// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;

/** Immutable one-window-per-day calendar for business-time SLA calculations.
 *
 * @param zoneId local time zone used to interpret workday windows
 * @param workingDays weekdays on which the window is open
 * @param opensAt local opening time, inclusive
 * @param closesAt local closing time, exclusive for elapsed-time measurement
 * @param holidays dates excluded even when their weekday is normally open
 */
public record BusinessHoursCalendar(ZoneId zoneId, Set<DayOfWeek> workingDays,
                                    LocalTime opensAt, LocalTime closesAt, Set<LocalDate> holidays) {
    /** Creates a non-empty calendar with one same-day work window. */
    public BusinessHoursCalendar {
        if (zoneId == null || workingDays == null || opensAt == null || closesAt == null || holidays == null) {
            throw new NullPointerException("Business-hours calendar values are required");
        }
        if (workingDays.isEmpty() || !closesAt.isAfter(opensAt)) {
            throw new IllegalArgumentException("Calendar requires working days and a positive same-day window");
        }
        workingDays = Set.copyOf(workingDays);
        holidays = Set.copyOf(holidays);
    }
}