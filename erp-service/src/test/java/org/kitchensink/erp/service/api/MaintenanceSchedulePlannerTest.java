// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MaintenanceSchedulePlannerTest {
    private final MaintenanceSchedulePlanner planner = new MaintenanceSchedulePlanner();
    private static final long ENTITY_ID = 17;

    @Test
    void calculatesFromNextDueDateAndClassifiesInclusivePlanningDate() {
        LocalDate asOf = LocalDate.of(2026, 4, 15);
        MaintenanceScheduleRequest request = new MaintenanceScheduleRequest(ENTITY_ID, asOf,
                LocalDate.of(2026, 4, 29), List.of(
                plan("PM-B", 202, LocalDate.of(2026, 4, 15), 7),
                plan("PM-A", 101, LocalDate.of(2026, 4, 8), 7)));

        MaintenanceSchedulePreview preview = planner.preview(request);

        assertEquals(List.of(
                occurrence("PM-A", 101, "2026-04-08", MaintenanceScheduleStatus.OVERDUE),
                occurrence("PM-A", 101, "2026-04-15", MaintenanceScheduleStatus.DUE),
                occurrence("PM-B", 202, "2026-04-15", MaintenanceScheduleStatus.DUE),
                occurrence("PM-A", 101, "2026-04-22", MaintenanceScheduleStatus.UPCOMING),
                occurrence("PM-B", 202, "2026-04-22", MaintenanceScheduleStatus.UPCOMING),
                occurrence("PM-A", 101, "2026-04-29", MaintenanceScheduleStatus.UPCOMING),
                occurrence("PM-B", 202, "2026-04-29", MaintenanceScheduleStatus.UPCOMING)),
                preview.occurrences());
    }

    @Test
    void includesAnOccurrenceOnTheInclusiveHorizonAndExcludesTheNextOne() {
        MaintenancePlanSnapshot plan = plan("PM-BOUNDARY", 303, LocalDate.of(2026, 4, 11), 10);

        MaintenanceSchedulePreview inclusive = planner.preview(new MaintenanceScheduleRequest(ENTITY_ID,
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 11), List.of(plan)));
        MaintenanceSchedulePreview beforeDue = planner.preview(new MaintenanceScheduleRequest(ENTITY_ID,
                LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 10), List.of(plan)));

        assertEquals(List.of(occurrence("PM-BOUNDARY", 303, "2026-04-11",
                MaintenanceScheduleStatus.UPCOMING)), inclusive.occurrences());
        assertEquals(List.of(), beforeDue.occurrences());
    }

    @Test
    void returnsEmptyForNoPlansOrWhenTheNextDueDateIsAfterTheHorizon() {
        LocalDate asOf = LocalDate.of(2026, 4, 1);

        assertEquals(List.of(), planner.preview(new MaintenanceScheduleRequest(ENTITY_ID, asOf,
                asOf.plusDays(20), List.of())).occurrences());
        assertEquals(List.of(), planner.preview(new MaintenanceScheduleRequest(ENTITY_ID, asOf,
                asOf.plusDays(20), List.of(plan("PM-LATER", 404, asOf.plusDays(21), 21)))).occurrences());
    }

    @Test
    void rejectsMalformedScopeDatesAndPlanCollections() {
        LocalDate asOf = LocalDate.of(2026, 4, 1);
        MaintenancePlanSnapshot plan = plan("PM-VALID", 505, asOf, 7);

        assertThrows(IllegalArgumentException.class,
                () -> new MaintenancePlanSnapshot(0, "PM", 1, asOf, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenancePlanSnapshot(ENTITY_ID, " ", 1, asOf, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenancePlanSnapshot(ENTITY_ID, "PM", 0, asOf, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenancePlanSnapshot(ENTITY_ID, "PM", 1, asOf, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenanceScheduleRequest(0, asOf, asOf, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenanceScheduleRequest(ENTITY_ID, asOf, asOf.minusDays(1), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenanceScheduleRequest(ENTITY_ID, asOf, asOf, List.of(
                        new MaintenancePlanSnapshot(ENTITY_ID + 1, "PM-OTHER", 1, asOf, 1))));
        assertEquals(List.of(occurrence("PM-FUTURE", 1, asOf.plusDays(1).toString(),
                MaintenanceScheduleStatus.UPCOMING)), planner.preview(new MaintenanceScheduleRequest(
                ENTITY_ID, asOf, asOf.plusDays(1), List.of(plan("PM-FUTURE", 1, asOf.plusDays(1), 7))))
                .occurrences());
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenanceScheduleRequest(ENTITY_ID, asOf, asOf, List.of(plan, plan)));
        assertThrows(IllegalArgumentException.class,
                () -> new MaintenanceScheduleRequest(ENTITY_ID, asOf, asOf,
                        java.util.Collections.nCopies(MaintenanceScheduleRequest.MAX_PLANS + 1, plan)));
    }

    @Test
    void rejectsExpansionBeyondOccurrenceBoundBeforeBuildingResults() {
        LocalDate first = LocalDate.of(1900, 1, 1);
        LocalDate last = LocalDate.of(2026, 1, 1);
        MaintenanceScheduleRequest request = new MaintenanceScheduleRequest(ENTITY_ID, first, last,
                List.of(plan("PM-DAILY", 606, first, 1)));

        assertThrows(IllegalArgumentException.class, () -> planner.preview(request));
    }

    @Test
    void defensivelyCopiesSnapshotsAndValidatesPreviewValues() {
        LocalDate asOf = LocalDate.of(2026, 4, 1);
        ArrayList<MaintenancePlanSnapshot> plans = new ArrayList<>(List.of(plan("PM-COPY", 707, asOf, 2)));
        MaintenanceScheduleRequest request = new MaintenanceScheduleRequest(ENTITY_ID, asOf,
                asOf.plusDays(2), plans);
        plans.clear();
        MaintenanceSchedulePreview result = planner.preview(request);

        assertEquals(1, request.plans().size());
        assertThrows(UnsupportedOperationException.class, () -> request.plans().clear());
        assertThrows(UnsupportedOperationException.class, () -> result.occurrences().clear());
        MaintenanceScheduleOccurrence inconsistent = new MaintenanceScheduleOccurrence(ENTITY_ID,
                "PM", 1, asOf, MaintenanceScheduleStatus.UPCOMING);
        assertThrows(IllegalArgumentException.class, () -> new MaintenanceSchedulePreview(ENTITY_ID,
                asOf, asOf.plusDays(2), List.of(inconsistent)));
        assertThrows(IllegalArgumentException.class, () -> new MaintenanceSchedulePreview(ENTITY_ID + 1,
                asOf, asOf.plusDays(2), result.occurrences()));
        assertThrows(IllegalArgumentException.class, () -> new MaintenanceSchedulePreview(ENTITY_ID,
                asOf, asOf, result.occurrences()));
    }

    private MaintenancePlanSnapshot plan(String reference, long assetId, LocalDate nextDueOn,
                                         int intervalDays) {
        return new MaintenancePlanSnapshot(ENTITY_ID, reference, assetId, nextDueOn, intervalDays);
    }

    private MaintenanceScheduleOccurrence occurrence(String reference, long assetId, String dueOn,
                                                     MaintenanceScheduleStatus status) {
        return new MaintenanceScheduleOccurrence(ENTITY_ID, reference, assetId, LocalDate.parse(dueOn), status);
    }
}
