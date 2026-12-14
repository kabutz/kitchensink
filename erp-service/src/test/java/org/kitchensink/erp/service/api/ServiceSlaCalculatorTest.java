// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ServiceSlaCalculatorTest {
    private final ServiceSlaCalculator calculator = new ServiceSlaCalculator();
    private final BusinessHoursCalendar berlinWeek = new BusinessHoursCalendar(ZoneId.of("Europe/Berlin"),
            Set.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
            LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of());

    @Test
    void targetBoundaryIsMetAndOneSecondAfterIsBreached() {
        Instant opened = Instant.parse("2026-04-06T07:00:00Z");
        ServiceSlaPolicy policy = new ServiceSlaPolicy(Duration.ofHours(2));

        ServiceSlaEvaluation boundary = calculator.evaluate(opened, Instant.parse("2026-04-06T09:00:00Z"),
                policy, berlinWeek);
        ServiceSlaEvaluation after = calculator.evaluate(opened, Instant.parse("2026-04-06T09:00:01Z"),
                policy, berlinWeek);

        assertEquals(Duration.ofHours(2), boundary.elapsedBusinessTime());
        assertEquals(Duration.ZERO, boundary.remainingBusinessTime());
        assertFalse(boundary.breached());
        assertEquals(Duration.ofHours(2).plusSeconds(1), after.elapsedBusinessTime());
        assertTrue(after.breached());
    }

    @Test
    void excludesClosedHoursWeekendsAndConfiguredHolidays() {
        BusinessHoursCalendar calendar = new BusinessHoursCalendar(ZoneId.of("Europe/Berlin"),
                berlinWeek.workingDays(), LocalTime.of(9, 0), LocalTime.of(17, 0),
                Set.of(LocalDate.parse("2026-04-03")));

        ServiceSlaEvaluation result = calculator.evaluate(Instant.parse("2026-04-02T14:30:00Z"),
                Instant.parse("2026-04-06T07:30:00Z"), new ServiceSlaPolicy(Duration.ofHours(3)), calendar);

        assertEquals(Duration.ofHours(1), result.elapsedBusinessTime());
        assertEquals(Duration.ofHours(2), result.remainingBusinessTime());
        assertFalse(result.breached());
    }

    @Test
    void resolvesBusinessWindowsInTheCalendarZoneAcrossDaylightSavingChange() {
        ServiceSlaEvaluation result = calculator.evaluate(Instant.parse("2026-03-27T15:30:00Z"),
                Instant.parse("2026-03-30T07:30:00Z"), new ServiceSlaPolicy(Duration.ofHours(1)), berlinWeek);

        assertEquals(Duration.ofHours(1), result.elapsedBusinessTime());
        assertFalse(result.breached());
    }

    @Test
    void returnsZeroBusinessTimeOutsideTheWorkingCalendar() {
        ServiceSlaEvaluation result = calculator.evaluate(Instant.parse("2026-04-04T08:00:00Z"),
                Instant.parse("2026-04-04T12:00:00Z"), new ServiceSlaPolicy(Duration.ofHours(1)), berlinWeek);
        ServiceSlaEvaluation beforeOpening = calculator.evaluate(Instant.parse("2026-04-06T04:00:00Z"),
                Instant.parse("2026-04-06T05:00:00Z"), new ServiceSlaPolicy(Duration.ofHours(1)), berlinWeek);

        assertEquals(Duration.ZERO, result.elapsedBusinessTime());
        assertEquals(Duration.ofHours(1), result.remainingBusinessTime());
        assertEquals(Duration.ZERO, beforeOpening.elapsedBusinessTime());
    }

    @Test
    void rejectsReversedIntervalsInvalidPoliciesAndInvalidCalendars() {
        assertThrows(IllegalArgumentException.class, () -> calculator.evaluate(
                Instant.parse("2026-04-06T10:00:00Z"), Instant.parse("2026-04-06T09:00:00Z"),
                new ServiceSlaPolicy(Duration.ofHours(1)), berlinWeek));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaPolicy(Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaPolicy(Duration.ofSeconds(-1)));
        assertThrows(NullPointerException.class, () -> new BusinessHoursCalendar(null,
                berlinWeek.workingDays(), LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of()));
        assertThrows(NullPointerException.class, () -> new BusinessHoursCalendar(ZoneId.of("UTC"),
                null, LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of()));
        assertThrows(NullPointerException.class, () -> new BusinessHoursCalendar(ZoneId.of("UTC"),
                Set.of(DayOfWeek.MONDAY), null, LocalTime.of(17, 0), Set.of()));
        assertThrows(NullPointerException.class, () -> new BusinessHoursCalendar(ZoneId.of("UTC"),
                Set.of(DayOfWeek.MONDAY), LocalTime.of(9, 0), null, Set.of()));
        assertThrows(NullPointerException.class, () -> new BusinessHoursCalendar(ZoneId.of("UTC"),
                Set.of(DayOfWeek.MONDAY), LocalTime.of(9, 0), LocalTime.of(17, 0), null));
        assertThrows(IllegalArgumentException.class, () -> new BusinessHoursCalendar(ZoneId.of("UTC"),
                Set.of(), LocalTime.of(9, 0), LocalTime.of(17, 0), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new BusinessHoursCalendar(ZoneId.of("UTC"),
                Set.of(DayOfWeek.MONDAY), LocalTime.of(17, 0), LocalTime.of(9, 0), Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaEvaluation(Duration.ofHours(2),
                Duration.ofHours(1), Duration.ZERO, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaEvaluation(Duration.ofSeconds(-1),
                Duration.ofHours(1), Duration.ofHours(1), false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaEvaluation(Duration.ZERO,
                Duration.ZERO, Duration.ZERO, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaEvaluation(Duration.ZERO,
                Duration.ofSeconds(-1), Duration.ZERO, false));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSlaEvaluation(Duration.ZERO,
                Duration.ofHours(1), Duration.ofSeconds(-1), false));
    }
}