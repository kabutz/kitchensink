// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workforce.internal;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointment;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentRequest;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentSkillRequirement;
import org.kitchensink.erp.workforce.api.WorkforceServiceAppointmentStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.kitchensink.erp.workforce.api.WorkforceShift;
import org.kitchensink.erp.workforce.api.WorkforceSkillLevel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Verifies Workforce-owned service appointment booking, replay, availability and concurrency behavior. */
@SpringBootTest(classes = WorkforceTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:workforce_appointment_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.aop.proxy-target-class=false"
})
class WorkforceServiceAppointmentTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDateTime NINE = LocalDateTime.of(2029, 2, 5, 9, 0);

    @Autowired
    private WorkforceService workforce;
    @Autowired
    private PlatformService platform;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void booksReadsAndReplaysExactKeyWithoutDuplicatingRecords() {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        WorkforceServiceAppointmentRequest request = f.request("book-" + id(), 7, NINE.plusHours(1),
                NINE.plusHours(3), skill("SKL-A", WorkforceSkillLevel.INTERMEDIATE));
        f.assess("SKL-A", WorkforceSkillLevel.ADVANCED, LocalDate.of(2028, 12, 1), null);

        WorkforceServiceAppointment booked = workforce.createServiceAppointment(ADMIN, f.entityId, request);

        assertEquals(WorkforceServiceAppointmentStatus.BOOKED, booked.status());
        assertEquals(7, booked.serviceTicketId());
        assertEquals("UTC", booked.zoneId().getId());
        assertEquals(request.startsAt().toInstant(ZoneOffset.UTC), booked.startInstant());
        assertEquals(List.of(skill("SKL-A", WorkforceSkillLevel.INTERMEDIATE)), booked.requiredSkills());
        assertEquals(booked, workforce.serviceAppointment(ADMIN, f.entityId, booked.id()));
        assertEquals(booked, workforce.serviceAppointment(VIEWER, f.entityId, booked.id()));
        assertEquals(booked, workforce.createServiceAppointment(ADMIN, f.entityId, request));
        assertEquals(1, count("workforce_service_appointment", f.entityId));
        assertEquals(1, count("workforce_service_appointment_skill", f.entityId));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request(request.externalKey(), 8, NINE.plusHours(1), NINE.plusHours(3))));
        assertThrows(SecurityException.class, () -> workforce.createServiceAppointment(VIEWER, f.entityId, request));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.serviceAppointment(ADMIN, newEntity(), booked.id()));
    }

    @Test
    void rejectsNonCanonicalKeysAndMalformedRequests() {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        for (String key : new String[] {null, "", " key", "Upper", "-bad", "x".repeat(101)}) {
            assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                    f.request(key, 1, NINE, NINE.plusHours(1))));
        }
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId, null));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("ok-" + id(), 0, NINE, NINE.plusHours(1))));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("ok-" + id(), 1, NINE, NINE)));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("ok-" + id(), 1, NINE, NINE.plusHours(1), skill("SKL-A", WorkforceSkillLevel.BASIC),
                        skill("SKL-A", WorkforceSkillLevel.BASIC))));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                new WorkforceServiceAppointmentRequest("ok-" + id(), 1, f.employeeId, "rev", null,
                        NINE, null, NINE.plusHours(1), null)));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, newEntity(),
                f.request("ok-" + id(), 1, NINE, NINE.plusHours(1))));
        assertEquals(0, count("workforce_service_appointment", f.entityId));
    }

    @Test
    void enforcesSkillLevelEffectiveDateAndInclusiveExpiry() {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        LocalDate appointmentDate = NINE.toLocalDate();
        // Missing evidence and the explicit no-skill mapping.
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED, workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("none-" + id(), 1, NINE, NINE.plusHours(1))).status());
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("missing-" + id(), 2, NINE.plusHours(2), NINE.plusHours(3),
                        skill("SKL-A", WorkforceSkillLevel.BASIC))));
        f.assess("SKL-A", WorkforceSkillLevel.BASIC, LocalDate.of(2028, 12, 1), appointmentDate.minusDays(1));
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("expired-" + id(), 2, NINE.plusHours(2), NINE.plusHours(3),
                        skill("SKL-A", WorkforceSkillLevel.BASIC))));
        f.assess("SKL-A", WorkforceSkillLevel.BASIC, LocalDate.of(2028, 12, 2), appointmentDate);
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("low-" + id(), 2, NINE.plusHours(2), NINE.plusHours(3),
                        skill("SKL-A", WorkforceSkillLevel.INTERMEDIATE))));
        // validUntil equal to the local end date is accepted.
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED, workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("boundary-" + id(), 2, NINE.plusHours(2), NINE.plusHours(3),
                        skill("SKL-A", WorkforceSkillLevel.BASIC))).status());
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("other-" + id(), 3, NINE.plusHours(4), NINE.plusHours(5),
                        skill("SKL-B", WorkforceSkillLevel.BASIC))));
    }

    @Test
    void requiresWhollyContainingScheduledShiftAndRejectsOverlapButAllowsAdjacent() {
        Fixture f = fixture();
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("noshift-" + id(), 1, NINE, NINE.plusHours(1))));
        WorkforceShift shift = f.shift(NINE, NINE.plusHours(8));
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("partial-" + id(), 1, NINE.plusHours(7), NINE.plusHours(9))));
        WorkforceServiceAppointment first = workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("a-" + id(), 1, NINE, NINE.plusHours(2)));
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("b-" + id(), 2, NINE.plusHours(1), NINE.plusHours(3))));
        WorkforceServiceAppointment adjacent = workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("c-" + id(), 2, NINE.plusHours(2), NINE.plusHours(3)));
        assertNotEquals(first.id(), adjacent.id());
        // The appointment neither consumes nor alters the generic shift.
        assertEquals(shift, workforce.shifts(ADMIN, f.entityId).getFirst());
        // A ticket may have only one active appointment, even for another employee.
        Fixture other = f.sameEntityEmployee();
        other.shift(NINE, NINE.plusHours(8));
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                other.request("d-" + id(), 1, NINE, NINE.plusHours(1))));
        // Cancellation releases both the interval and the ticket.
        workforce.cancelServiceAppointment(ADMIN, f.entityId, first.id(), "cancel-" + id(), "Customer moved");
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED, workforce.createServiceAppointment(ADMIN,
                f.entityId, other.request("e-" + id(), 1, NINE, NINE.plusHours(1))).status());
    }

    @Test
    void submittedOrApprovedLeaveBlocksBookingButRejectedLeaveDoesNot() {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        var leave = workforce.requestLeave(ADMIN, f.entityId, f.employeeId, "LV-" + id().toUpperCase(),
                NINE.toLocalDate(), NINE.toLocalDate(), "Fictional leave", "leave-" + id());
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("l1-" + id(), 1, NINE, NINE.plusHours(1))));
        workforce.decideLeave(ADMIN, f.entityId, leave.id(), WorkforceApprovalStatus.APPROVED, "ok");
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("l2-" + id(), 1, NINE, NINE.plusHours(1))));
        Fixture g = fixture();
        g.shift(NINE, NINE.plusHours(8));
        var rejected = workforce.requestLeave(ADMIN, g.entityId, g.employeeId, "LV-" + id().toUpperCase(),
                NINE.toLocalDate(), NINE.toLocalDate(), "Fictional leave", "leave-" + id());
        workforce.decideLeave(ADMIN, g.entityId, rejected.id(), WorkforceApprovalStatus.REJECTED, "no");
        assertEquals(WorkforceServiceAppointmentStatus.BOOKED, workforce.createServiceAppointment(ADMIN,
                g.entityId, g.request("l3-" + id(), 1, NINE, NINE.plusHours(1))).status());
    }

    @Test
    void bookedAppointmentBlocksLeaveShiftCancellationAndDeactivationUntilCancelled() {
        Fixture f = fixture();
        WorkforceShift shift = f.shift(NINE, NINE.plusHours(8));
        WorkforceServiceAppointment booked = workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("b-" + id(), 1, NINE, NINE.plusHours(1)));
        var pending = workforce.requestLeave(ADMIN, f.entityId, f.employeeId, "LV-" + id().toUpperCase(),
                NINE.toLocalDate().plusDays(7), NINE.toLocalDate().plusDays(7), "Fictional later leave",
                "leave-" + id());
        long auditBefore = count("workforce_history", f.entityId);

        assertThrows(IllegalStateException.class, () -> workforce.requestLeave(ADMIN, f.entityId, f.employeeId,
                "LV-" + id().toUpperCase(), NINE.toLocalDate(), NINE.toLocalDate(), "Fictional clash",
                "leave-" + id()));
        assertThrows(IllegalStateException.class, () -> workforce.cancelShift(ADMIN, f.entityId, shift.id(), "no"));
        assertThrows(IllegalStateException.class,
                () -> workforce.deactivateEmployee(ADMIN, f.entityId, f.employeeId, "no"));
        assertEquals(auditBefore, count("workforce_history", f.entityId));
        assertEquals("SCHEDULED", workforce.shifts(ADMIN, f.entityId).getFirst().status().name());

        // Approving a pending request that conflicts is rejected; rejecting it is allowed.
        Fixture g = fixture();
        g.shift(NINE, NINE.plusHours(8));
        var clash = workforce.requestLeave(ADMIN, g.entityId, g.employeeId, "LV-" + id().toUpperCase(),
                NINE.toLocalDate(), NINE.toLocalDate(), "Fictional leave first", "leave-" + id());
        workforce.decideLeave(ADMIN, g.entityId, clash.id(), WorkforceApprovalStatus.REJECTED, "free the day");
        workforce.createServiceAppointment(ADMIN, g.entityId, g.request("g-" + id(), 1, NINE, NINE.plusHours(1)));
        assertEquals(WorkforceApprovalStatus.SUBMITTED, pending.status());

        workforce.cancelServiceAppointment(ADMIN, f.entityId, booked.id(), "cx-" + id(), "Cancelled by test");
        assertEquals(WorkforceApprovalStatus.APPROVED, workforce.decideLeave(ADMIN, f.entityId, workforce
                .requestLeave(ADMIN, f.entityId, f.employeeId, "LV-" + id().toUpperCase(), NINE.toLocalDate(),
                        NINE.toLocalDate(), "Fictional ok now", "leave-" + id()).id(),
                WorkforceApprovalStatus.APPROVED, "ok").status());
    }

    @Test
    void approvingLeaveThatCoversBookedAppointmentIsRejectedButRejectionIsAllowed() {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        workforce.createServiceAppointment(ADMIN, f.entityId, f.request("ap-" + id(), 1, NINE, NINE.plusHours(1)));
        // The service itself refuses such a submission, so seed a legacy submitted request directly.
        jdbc.update("""
                INSERT INTO workforce_leave_request (entity_id, employee_id, reference, starts_on, ends_on,
                    leave_days, reason, status, idempotency_key, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, 1, 'Legacy leave', 'SUBMITTED', ?, 'admin', CURRENT_TIMESTAMP)
                """, f.entityId, f.employeeId, "LV-" + id().toUpperCase(), NINE.toLocalDate(), NINE.toLocalDate(),
                "legacy-" + id());
        long leaveId = workforce.leaveRequests(ADMIN, f.entityId).getFirst().id();
        long historyBefore = count("workforce_history", f.entityId);

        assertThrows(IllegalStateException.class, () -> workforce.decideLeave(ADMIN, f.entityId, leaveId,
                WorkforceApprovalStatus.APPROVED, "approve"));
        assertEquals(WorkforceApprovalStatus.SUBMITTED, workforce.leaveRequests(ADMIN, f.entityId).getFirst().status());
        assertEquals(historyBefore, count("workforce_history", f.entityId));
        assertEquals(WorkforceApprovalStatus.REJECTED, workforce.decideLeave(ADMIN, f.entityId, leaveId,
                WorkforceApprovalStatus.REJECTED, "reject").status());
    }

    @Test
    void cancellationRetainsHistoryAndDistinguishesExactAndConflictingReplays() {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        WorkforceServiceAppointment booked = workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("b-" + id(), 1, NINE, NINE.plusHours(1)));
        String key = "cancel-" + id();
        assertThrows(IllegalArgumentException.class,
                () -> workforce.cancelServiceAppointment(ADMIN, f.entityId, booked.id(), key, " "));
        assertThrows(SecurityException.class,
                () -> workforce.cancelServiceAppointment(VIEWER, f.entityId, booked.id(), key, "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> workforce.cancelServiceAppointment(ADMIN, f.entityId, 999_999, key, "Reason"));
        WorkforceServiceAppointment cancelled =
                workforce.cancelServiceAppointment(ADMIN, f.entityId, booked.id(), key, "Customer request");

        assertEquals(WorkforceServiceAppointmentStatus.CANCELLED, cancelled.status());
        assertEquals("Customer request", cancelled.cancelReason());
        assertEquals(key, cancelled.cancelKey());
        assertEquals(booked.createKey(), cancelled.createKey());
        assertEquals(cancelled, workforce.cancelServiceAppointment(ADMIN, f.entityId, booked.id(), key,
                "Customer request"));
        assertThrows(IllegalArgumentException.class, () -> workforce.cancelServiceAppointment(ADMIN, f.entityId,
                booked.id(), key, "Different reason"));
        assertThrows(IllegalStateException.class, () -> workforce.cancelServiceAppointment(ADMIN, f.entityId,
                booked.id(), "other-" + id(), "Customer request"));
        // The original create key still replays the retained record, which now shows its cancelled state.
        assertEquals(cancelled, workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request(booked.createKey(), 1, NINE, NINE.plusHours(1))));
        assertEquals(2, jdbc.queryForObject("""
                SELECT COUNT(*) FROM workforce_history WHERE entity_id = ? AND record_type = 'SERVICE_APPT'
                """, Integer.class, f.entityId));
    }

    @Test
    void resolvesEntityTimeZoneOffsetsGapsAndRepeatedLocalTimes() {
        Fixture f = fixture();
        platform.setEntityTimeZone(ADMIN, f.entityId, "Europe/Zurich");
        LocalDateTime gapDay = LocalDateTime.of(2029, 3, 25, 0, 0);
        f.shift(gapDay, gapDay.plusHours(10));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("gap-" + id(), 1, gapDay.plusHours(2).plusMinutes(30), gapDay.plusHours(4))));
        WorkforceServiceAppointment spring = workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("spring-" + id(), 1, gapDay.plusHours(1), gapDay.plusHours(4)));
        assertEquals(ZoneOffset.ofHours(1), spring.startOffset());
        assertEquals(ZoneOffset.ofHours(2), spring.endOffset());
        assertEquals(java.time.Duration.ofHours(2), java.time.Duration.between(spring.startInstant(),
                spring.endInstant()));
        assertEquals("Europe/Zurich", spring.zoneId().getId());

        LocalDateTime repeatDay = LocalDateTime.of(2029, 10, 28, 0, 0);
        // Shift bounds that fall inside the repeated hour are ambiguous and fail closed.
        f.shift(repeatDay.plusHours(2).plusMinutes(30), repeatDay.plusHours(8));
        assertThrows(IllegalStateException.class, () -> workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("amb-shift-" + id(), 2, repeatDay.plusHours(4), repeatDay.plusHours(5))));
        Fixture g = fixture();
        platform.setEntityTimeZone(ADMIN, g.entityId, "Europe/Zurich");
        g.shift(repeatDay.plusHours(3), repeatDay.plusHours(10));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, g.entityId,
                g.request("amb-" + id(), 1, repeatDay.plusHours(2).plusMinutes(30), repeatDay.plusHours(4))));
        assertThrows(IllegalArgumentException.class, () -> workforce.createServiceAppointment(ADMIN, g.entityId,
                g.request("bad-off-" + id(), 1, repeatDay.plusHours(4), ZoneOffset.ofHours(5),
                        repeatDay.plusHours(5), null)));
        // Shift starts at 03:00 local (after the repeat); an appointment at 03:00-04:00 uses +01:00.
        WorkforceServiceAppointment autumn = workforce.createServiceAppointment(ADMIN, g.entityId,
                g.request("autumn-" + id(), 2, repeatDay.plusHours(3), null, repeatDay.plusHours(4), null));
        assertEquals(ZoneOffset.ofHours(1), autumn.startOffset());
        // A later zone change does not move the persisted appointment.
        platform.setEntityTimeZone(ADMIN, g.entityId, "Asia/Tokyo");
        WorkforceServiceAppointment reloaded = workforce.serviceAppointment(ADMIN, g.entityId, autumn.id());
        assertEquals(autumn, reloaded);
        assertEquals("Europe/Zurich", reloaded.zoneId().getId());
        assertEquals(autumn.startInstant(), reloaded.startInstant());
    }

    @Test
    void explicitOffsetSelectsRepeatedLocalTimeForAppointment() {
        Fixture f = fixture();
        platform.setEntityTimeZone(ADMIN, f.entityId, "Europe/Zurich");
        LocalDateTime day = LocalDateTime.of(2029, 10, 28, 0, 0);
        // Shift 03:00-11:00 (unambiguous) cannot contain a repeated-hour appointment, so book 04:00 with offsets.
        f.shift(day.plusHours(3), day.plusHours(11));
        WorkforceServiceAppointment booked = workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request("off-" + id(), 1, day.plusHours(4), ZoneOffset.ofHours(1), day.plusHours(5), null));
        assertEquals(ZoneOffset.ofHours(1), booked.startOffsetInput());
        assertNull(booked.endOffsetInput());
    }

    @Test
    void concurrentOverlappingBookingsHaveExactlyOneWinner() throws Exception {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        List<Callable<Object>> tasks = List.of(
                () -> book(f, "race-a-" + id(), 1), () -> book(f, "race-b-" + id(), 2),
                () -> book(f, "race-c-" + id(), 3));
        int winners = 0;
        for (Object result : race(tasks)) {
            if (result instanceof WorkforceServiceAppointment) {
                winners++;
            } else {
                assertTrue(result instanceof IllegalStateException, String.valueOf(result));
            }
        }
        assertEquals(1, winners);
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM workforce_service_appointment WHERE entity_id = ? AND status = 'BOOKED'
                """, Integer.class, f.entityId));
    }

    @Test
    void concurrentSameTicketDifferentEmployeesHaveExactlyOneWinner() throws Exception {
        Fixture f = fixture();
        Fixture other = f.sameEntityEmployee();
        f.shift(NINE, NINE.plusHours(8));
        other.shift(NINE, NINE.plusHours(8));
        int winners = 0;
        for (Object result : race(List.<Callable<Object>>of(
                () -> workforce.createServiceAppointment(ADMIN, f.entityId, f.request("t-a-" + id(), 9, NINE,
                        NINE.plusHours(1))),
                () -> workforce.createServiceAppointment(ADMIN, f.entityId, other.request("t-b-" + id(), 9, NINE,
                        NINE.plusHours(1)))))) {
            if (result instanceof WorkforceServiceAppointment) {
                winners++;
            } else {
                assertTrue(result instanceof IllegalStateException, String.valueOf(result));
            }
        }
        assertEquals(1, winners);
    }

    @Test
    void concurrentBookingAndLeaveSubmissionHaveOnePermittedWinner() throws Exception {
        Fixture f = fixture();
        f.shift(NINE, NINE.plusHours(8));
        List<Object> results = race(List.of(
                () -> book(f, "bl-" + id(), 1),
                () -> workforce.requestLeave(ADMIN, f.entityId, f.employeeId, "LV-" + id().toUpperCase(),
                        NINE.toLocalDate(), NINE.toLocalDate(), "Fictional racing leave", "leave-" + id())));
        long successes = results.stream().filter(r -> !(r instanceof Exception)).count();
        assertEquals(1, successes, results.toString());
        results.stream().filter(r -> r instanceof Exception)
                .forEach(r -> assertTrue(r instanceof IllegalStateException, r.toString()));
    }

    private WorkforceServiceAppointment book(Fixture f, String key, long ticket) {
        return workforce.createServiceAppointment(ADMIN, f.entityId,
                f.request(key, ticket, NINE.plusHours(1), NINE.plusHours(3)));
    }

    private List<Object> race(List<Callable<Object>> tasks) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        try {
            CountDownLatch ready = new CountDownLatch(tasks.size());
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Object>> futures = tasks.stream().map(task -> executor.submit(() -> {
                ready.countDown();
                go.await(10, TimeUnit.SECONDS);
                try {
                    return task.call();
                } catch (Exception ex) {
                    return ex;
                }
            })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            go.countDown();
            List<Object> results = new java.util.ArrayList<>();
            for (Future<Object> future : futures) {
                try {
                    results.add(future.get(30, TimeUnit.SECONDS));
                } catch (ExecutionException ex) {
                    results.add(ex.getCause());
                }
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private static WorkforceServiceAppointmentSkillRequirement skill(String reference, WorkforceSkillLevel level) {
        return new WorkforceServiceAppointmentSkillRequirement(reference, level);
    }

    private int count(String table, long entityId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE entity_id = ?", Integer.class, entityId);
    }

    private static String id() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private long newEntity() {
        String code = "AP-" + id().toUpperCase();
        platform.createLegalEntity(ADMIN, code, "Fictional appointment test entity", "EUR");
        return platform.searchLegalEntities(ADMIN, code, 0, 10).entries().getFirst().id();
    }

    private Fixture fixture() {
        long entityId = newEntity();
        long teamId = workforce.createTeam(ADMIN, entityId, "TEAM-" + id().toUpperCase(), "Fictional team");
        return new Fixture(entityId, teamId, employee(entityId, teamId));
    }

    private long employee(long entityId, long teamId) {
        return workforce.createEmployee(ADMIN, entityId, teamId, "EMP-" + id().toUpperCase(),
                "Fictional Example " + id(), new java.math.BigDecimal("20.0000"), 20);
    }

    private final class Fixture {
        private final long entityId;
        private final long teamId;
        private final long employeeId;

        private Fixture(long entityId, long teamId, long employeeId) {
            this.entityId = entityId;
            this.teamId = teamId;
            this.employeeId = employeeId;
        }

        private Fixture sameEntityEmployee() {
            return new Fixture(entityId, teamId, employee(entityId, teamId));
        }

        private WorkforceShift shift(LocalDateTime start, LocalDateTime end) {
            return workforce.scheduleShift(ADMIN, entityId, employeeId, start, end);
        }

        private void assess(String skill, WorkforceSkillLevel level, LocalDate on, LocalDate until) {
            workforce.recordSkillAssessment(ADMIN, entityId, employeeId, skill, "Fictional skill", level, on, until,
                    "assess-" + id());
        }

        private WorkforceServiceAppointmentRequest request(String key, long ticket, LocalDateTime start,
                                                           LocalDateTime end,
                                                           WorkforceServiceAppointmentSkillRequirement... skills) {
            return new WorkforceServiceAppointmentRequest(key, ticket, employeeId, "rev-1", List.of(skills),
                    start, null, end, null);
        }

        private WorkforceServiceAppointmentRequest request(String key, long ticket, LocalDateTime start,
                                                           ZoneOffset startOffset, LocalDateTime end,
                                                           ZoneOffset endOffset) {
            return new WorkforceServiceAppointmentRequest(key, ticket, employeeId, "rev-1", List.of(),
                    start, startOffset, end, endOffset);
        }
    }
}
