// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Verifies deterministic skill matching, half-open booking boundaries and defensive snapshot validation. */
class ServiceDispatchPlannerTest {
    private static final Instant START = Instant.parse("2026-12-14T09:00:00Z");
    private static final Instant END = Instant.parse("2026-12-14T10:00:00Z");
    private final ServiceDispatchPlanner planner = new ServiceDispatchPlanner();

    /** SRV-DISPATCH-01: every requested skill is required and the lowest available technician ID wins. */
    @Test
    void selectsLowestIdTechnicianWithAllSkillsRegardlessOfInputOrder() {
        ServiceTechnicianSnapshot higherId = technician(12, Set.of("HVAC", "ELECTRICAL"));
        ServiceTechnicianSnapshot lowerId = technician(3, Set.of("HVAC", "ELECTRICAL", "REFRIGERATION"));
        ServiceDispatchPreview preview = planner.preview(request(Set.of("HVAC", "ELECTRICAL"),
                List.of(higherId, lowerId)));

        assertEquals(ServiceDispatchStatus.ASSIGNABLE, preview.status());
        assertEquals(3L, preview.technicianId());
        assertEquals(START, preview.startsAt());
        assertEquals(END, preview.endsAt());
    }

    /** SRV-DISPATCH-02: adjacent half-open intervals are available; an actual intersection is not. */
    @Test
    void allowsExactBookingBoundariesAndRejectsOverlappingAvailability() {
        ServiceTechnicianSnapshot adjacentBookings = new ServiceTechnicianSnapshot(7, Set.of("HVAC"), List.of(
                booking("BEFORE", START.minusSeconds(3_600), START), booking("AFTER", END, END.plusSeconds(3_600))));
        ServiceDispatchPreview available = planner.preview(request(Set.of("HVAC"), List.of(adjacentBookings)));
        assertEquals(ServiceDispatchStatus.ASSIGNABLE, available.status());

        ServiceTechnicianSnapshot overlapping = new ServiceTechnicianSnapshot(7, Set.of("HVAC"),
                List.of(booking("OVERLAP", START.minusSeconds(1), START.plusSeconds(1))));
        ServiceDispatchPreview unavailable = planner.preview(request(Set.of("HVAC"), List.of(overlapping)));
        assertEquals(ServiceDispatchStatus.NO_AVAILABLE_TECHNICIAN, unavailable.status());
        assertNull(unavailable.technicianId());
    }

    /** SRV-DISPATCH-03: distinguish missing skills from a fully booked skilled roster. */
    @Test
    void classifiesMissingSkillsAndAcceptsAnUnskilledSnapshot() {
        ServiceTechnicianSnapshot unskilled = technician(1, Set.of());
        ServiceTechnicianSnapshot partialSkills = technician(2, Set.of("HVAC"));
        ServiceDispatchPreview noSkills = planner.preview(request(Set.of("HVAC", "ELECTRICAL"),
                List.of(unskilled, partialSkills)));
        assertEquals(ServiceDispatchStatus.NO_SKILLED_TECHNICIAN, noSkills.status());

        ServiceTechnicianSnapshot fullySkilledButBusy = new ServiceTechnicianSnapshot(3,
                Set.of("HVAC", "ELECTRICAL"), List.of(booking("BUSY", START, END)));
        ServiceDispatchPreview busy = planner.preview(request(Set.of("HVAC", "ELECTRICAL"),
                List.of(unskilled, fullySkilledButBusy)));
        assertEquals(ServiceDispatchStatus.NO_AVAILABLE_TECHNICIAN, busy.status());
    }

    /** SRV-DISPATCH-CONTRACT-01: constructors reject invalid identities, time ranges and skill snapshots. */
    @Test
    void rejectsInvalidDispatchInputsAndInconsistentResultSnapshots() {
        assertThrows(NullPointerException.class, () -> planner.preview(null));
        assertThrows(IllegalArgumentException.class, () -> booking(" ", START, END));
        assertThrows(IllegalArgumentException.class, () -> booking("BOOKING", END, START));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTechnicianSnapshot(0, Set.of("HVAC"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTechnicianSnapshot(1, Set.of("hvac"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceTechnicianSnapshot(1, Set.of("HVAC", " HVAC "), List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTechnicianSnapshot(1, Set.of("HVAC"),
                List.of(booking("SAME", START, END), booking("SAME", END, END.plusSeconds(1)))));
        assertThrows(IllegalArgumentException.class,
                () -> request(Set.of(" "), List.of(technician(1, Set.of("HVAC")))));
        assertThrows(IllegalArgumentException.class,
                () -> request(Set.of("HVAC"), List.of(technician(1, Set.of("HVAC")), technician(1, Set.of("HVAC")))));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceDispatchRequest(1, START, START, Set.of("HVAC"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceDispatchRequest(0, START, END, Set.of("HVAC"), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceDispatchPreview(1, START, END, ServiceDispatchStatus.ASSIGNABLE, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceDispatchPreview(1, START, END, ServiceDispatchStatus.NO_AVAILABLE_TECHNICIAN, 1L));
    }

    /** SRV-DISPATCH-CONTRACT-02: returned roster and skill snapshots cannot be mutated by callers. */
    @Test
    void sortsAndDefensivelyCopiesCallerSnapshots() {
        ArrayList<ServiceTechnicianSnapshot> roster = new ArrayList<>(List.of(
                technician(8, Set.of("HVAC")), technician(2, Set.of("HVAC"))));
        ServiceDispatchRequest request = request(Set.of("HVAC"), roster);
        roster.clear();

        assertEquals(List.of(2L, 8L), request.technicians().stream()
                .map(ServiceTechnicianSnapshot::technicianId).toList());
        assertThrows(UnsupportedOperationException.class, () -> request.technicians().clear());
        assertThrows(UnsupportedOperationException.class, () -> request.requiredSkillCodes().clear());
        assertThrows(UnsupportedOperationException.class, () -> request.technicians().getFirst().skillCodes().clear());
    }

    private ServiceDispatchRequest request(Set<String> skills, List<ServiceTechnicianSnapshot> technicians) {
        return new ServiceDispatchRequest(42, START, END, skills, technicians);
    }

    private ServiceTechnicianSnapshot technician(long id, Set<String> skills) {
        return new ServiceTechnicianSnapshot(id, skills, List.of());
    }

    private ServiceTechnicianBooking booking(String reference, Instant startsAt, Instant endsAt) {
        return new ServiceTechnicianBooking(reference, startsAt, endsAt);
    }
}