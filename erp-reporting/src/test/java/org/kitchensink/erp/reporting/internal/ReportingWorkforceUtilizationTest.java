// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.WorkforceUtilizationStatus;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies Reporting composition, denominator handling, employee paging and access across all formats. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_workforce_utilization_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingWorkforceUtilizationTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate MONDAY = LocalDate.of(2028, 11, 6);
    private static final LocalDate TUESDAY = MONDAY.plusDays(1);
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Paris");
    private static final String LIMITATION = "current time zone";
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();
    private static final AtomicInteger REFERENCE_SEQUENCE = new AtomicInteger();

    @Autowired private PlatformService platform;
    @Autowired private WorkforceService workforce;
    @Autowired private ReportingService reporting;
    @Autowired private MockMvc mockMvc;

    /** Composes exact summary/detail source values and keeps HTML, print, and CSV entity-scoped. */
    @Test
    void summarizesApprovedLeaveReversalsAndOverPlanAndProtectsEveryOutput() throws Exception {
        long entityId = createEntity("EUR");
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional utilization team");
        long regularEmployee = createEmployee(entityId, teamId, "Fictional regular employee");
        long overPlanEmployee = createEmployee(entityId, teamId, "Fictional over-plan employee");
        long unplannedEmployee = createEmployee(entityId, teamId, "=SUM(1,1)");
        long lastEntityEmployee = unplannedEmployee;
        for (int index = 0; index < 48; index++) {
            lastEntityEmployee = createEmployee(entityId, teamId, "Fictional page employee " + index);
        }

        schedule(entityId, regularEmployee, MONDAY);
        schedule(entityId, regularEmployee, TUESDAY);
        schedule(entityId, overPlanEmployee, MONDAY);
        var leave = workforce.requestLeave(ADMIN, entityId, regularEmployee, reference("LEAVE"),
                TUESDAY, TUESDAY, "Fictional approved weekday leave", reference("LEAVE-KEY"));
        workforce.decideLeave(ADMIN, entityId, leave.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional leave approved");
        approveHours(entityId, regularEmployee, MONDAY, new BigDecimal("4.00"));
        var reversed = approveHours(entityId, regularEmployee, MONDAY, new BigDecimal("2.00"));
        workforce.reverseApprovedTimeEntry(ADMIN, entityId, reversed.id(), "Fictional duplicate entry",
                reference("REVERSAL-KEY"));
        approveHours(entityId, overPlanEmployee, MONDAY, new BigDecimal("11.00"));
        approveHours(entityId, unplannedEmployee, MONDAY, new BigDecimal("2.00"));

        long otherEntityId = createEntity("GBP");
        long otherTeamId = workforce.createTeam(ADMIN, otherEntityId, reference("TEAM"), "Other entity team");
        long otherEmployee = createEmployee(otherEntityId, otherTeamId, "Other entity employee");
        schedule(otherEntityId, otherEmployee, MONDAY);
        approveHours(otherEntityId, otherEmployee, MONDAY, new BigDecimal("8.00"));

        var source = workforce.workforceUtilizationTotals(ADMIN, entityId, MONDAY, TUESDAY);
        var report = reporting.workforceUtilization(ADMIN, entityId, MONDAY, TUESDAY);
        assertEquals(86_400, report.scheduledSeconds());
        assertEquals(28_800, report.approvedLeaveScheduledSeconds());
        assertEquals(57_600, report.availableSeconds());
        assertEquals(61_200, report.approvedWorkedSeconds());
        assertEquals(3_600, report.overPlanSeconds());
        assertEquals(new BigDecimal("106.25"), report.utilizationPercent());
        assertEquals(new BigDecimal("24.0000"), report.scheduledHours());
        assertEquals(new BigDecimal("16.0000"), report.availableHours());
        assertEquals(new BigDecimal("17.0000"), report.approvedWorkedHours());
        assertEquals(new BigDecimal("1.0000"), report.overPlanHours());
        assertEquals(ENTITY_ZONE, report.timeZone());
        assertEquals(source.generatedAt(), report.generatedAt());
        assertEquals(WorkforceUtilizationStatus.CALCULATED, report.status());
        assertTrue(report.limitationNote().contains(LIMITATION));

        var lateEntry = approveHours(entityId, regularEmployee, MONDAY, new BigDecimal("1.00"));
        assertEquals(64_800, reporting.workforceUtilization(ADMIN, entityId, MONDAY, TUESDAY)
                .approvedWorkedSeconds());
        workforce.reverseApprovedTimeEntry(ADMIN, entityId, lateEntry.id(), "Fictional later correction",
                reference("LATE-REVERSAL-KEY"));
        assertEquals(61_200, reporting.workforceUtilization(ADMIN, entityId, MONDAY, TUESDAY)
                .approvedWorkedSeconds());

        var firstPage = reporting.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 0, 50);
        var secondPage = reporting.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 1, 50);
        assertEquals(50, firstPage.rows().size());
        assertTrue(firstPage.hasNext());
        assertFalse(firstPage.hasPrevious());
        assertEquals(1, secondPage.rows().size());
        assertFalse(secondPage.hasNext());
        assertTrue(secondPage.hasPrevious());
        assertEquals(regularEmployee, firstPage.rows().get(0).employeeId());
        assertEquals(lastEntityEmployee, secondPage.rows().getFirst().employeeId());
        assertEquals(new BigDecimal("50.00"), firstPage.rows().get(0).utilizationPercent());
        assertEquals(new BigDecimal("137.50"), firstPage.rows().get(1).utilizationPercent());
        assertEquals(new BigDecimal("3.0000"), firstPage.rows().get(1).overPlanHours());
        var noAvailability = firstPage.rows().get(2);
        assertEquals(0, noAvailability.availableSeconds());
        assertNull(noAvailability.utilizationPercent());
        assertEquals(WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY, noAvailability.status());
        assertFalse(firstPage.rows().stream().anyMatch(row -> row.employeeId() == otherEmployee));

        MockHttpSession adminSession = session("admin", entityId);
        String html = mockMvc.perform(get("/reporting/workforce-utilization").session(adminSession)
                        .param("startsOn", MONDAY.toString()).param("endsOn", TUESDAY.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("106.25%"), html);
        assertTrue(html.contains("NO_SCHEDULED_AVAILABILITY"), html);
        assertTrue(html.contains("=SUM(1,1)"), html);
        assertTrue(html.contains("Next page"), html);

        String print = mockMvc.perform(get("/reporting/workforce-utilization/print").session(adminSession)
                        .param("startsOn", MONDAY.toString()).param("endsOn", TUESDAY.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(print.contains("106.25%"), print);
        assertTrue(print.contains("=SUM(1,1)"), print);
        assertTrue(print.contains("class=\"table-responsive\""), print);
        assertTrue(print.contains("workforce-utilization-detail"), print);

        var csvResponse = mockMvc.perform(get("/reporting/workforce-utilization.csv").session(adminSession)
                        .param("startsOn", MONDAY.toString()).param("endsOn", TUESDAY.toString()))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertTrue(csvResponse.getContentType().contains("text/csv"));
        String csv = csvResponse.getContentAsString();
        assertTrue(csv.contains("106.25"), csv);
        assertTrue(csv.contains("\"'=SUM(1,1)\""), csv);
        assertTrue(csv.contains("NO_SCHEDULED_AVAILABILITY"), csv);

        assertThrows(SecurityException.class,
                () -> reporting.workforceUtilization(VIEWER, entityId, MONDAY, TUESDAY));
        assertThrows(SecurityException.class,
                () -> reporting.workforceUtilizationEmployeePage(VIEWER, entityId, MONDAY, TUESDAY, 0, 50));
        MockHttpSession viewerSession = session("viewer", entityId);
        for (String route : List.of("/reporting/workforce-utilization",
                "/reporting/workforce-utilization/print", "/reporting/workforce-utilization.csv")) {
            mockMvc.perform(get(route).session(viewerSession)
                            .param("startsOn", MONDAY.toString()).param("endsOn", TUESDAY.toString()))
                    .andExpect(status().isForbidden());
        }
        assertThrows(IllegalArgumentException.class,
                () -> reporting.workforceUtilization(ADMIN, entityId, TUESDAY, MONDAY));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 1001, 50));
    }

    /** Keeps an empty entity explicit instead of rendering a fabricated zero-percent utilization rate. */
    @Test
    void emptyEntityReportsNoScheduledAvailabilityAndNoEmployeeRows() {
        long entityId = createEntity("USD");

        var report = reporting.workforceUtilization(ADMIN, entityId, MONDAY, TUESDAY);
        var page = reporting.workforceUtilizationEmployeePage(ADMIN, entityId, MONDAY, TUESDAY, 0, 50);

        assertEquals(0, report.scheduledSeconds());
        assertEquals(0, report.approvedWorkedSeconds());
        assertNull(report.utilizationPercent());
        assertEquals(WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY, report.status());
        assertTrue(page.rows().isEmpty());
        assertFalse(page.hasNext());
    }

    /** Keeps utilization above 100% and over-plan seconds visible after clipping at local midnight. */
    @Test
    void reportsUnclampedUtilizationForAClippedCrossMidnightShift() {
        long entityId = createEntity("EUR");
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Cross-midnight team");
        long employeeId = createEmployee(entityId, teamId, "Fictional cross-midnight employee");
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(MONDAY.minusDays(1), java.time.LocalTime.of(22, 0)),
                LocalDateTime.of(MONDAY, java.time.LocalTime.of(2, 0)));
        approveHours(entityId, employeeId, MONDAY, new BigDecimal("3.00"));

        var report = reporting.workforceUtilization(ADMIN, entityId, MONDAY, MONDAY);

        assertEquals(7_200, report.scheduledSeconds());
        assertEquals(10_800, report.approvedWorkedSeconds());
        assertEquals(new BigDecimal("150.00"), report.utilizationPercent());
        assertEquals(3_600, report.overPlanSeconds());
        assertEquals(new BigDecimal("1.0000"), report.overPlanHours());
    }

    /** Clips wall-clock shifts at local midnights, subtracts only approved leave, and ignores cancellations. */
    @Test
    void clipsCrossMidnightShiftsAndExcludesCanceledShiftsAndUnapprovedLeave() {
        long entityId = createEntity("EUR");
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Boundary utilization team");
        long employeeId = createEmployee(entityId, teamId, "Fictional boundary employee");
        LocalDate boundaryMonday = LocalDate.of(2028, 12, 18);
        LocalDate boundaryTuesday = boundaryMonday.plusDays(1);
        LocalDate boundaryWednesday = boundaryMonday.plusDays(2);
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(boundaryMonday, java.time.LocalTime.of(22, 0)),
                LocalDateTime.of(boundaryTuesday, java.time.LocalTime.of(2, 0)));
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(boundaryTuesday, java.time.LocalTime.of(22, 0)),
                LocalDateTime.of(boundaryWednesday, java.time.LocalTime.of(2, 0)));
        var canceled = workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(boundaryWednesday, java.time.LocalTime.of(13, 0)),
                LocalDateTime.of(boundaryWednesday, java.time.LocalTime.of(16, 0)));
        workforce.cancelShift(ADMIN, entityId, canceled.id(), "Fictional shift canceled");

        var approvedLeave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("LEAVE"),
                boundaryMonday, boundaryMonday, "Approved whole-weekday leave", reference("LEAVE-KEY"));
        workforce.decideLeave(ADMIN, entityId, approvedLeave.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional leave approved");
        workforce.requestLeave(ADMIN, entityId, employeeId, reference("PENDING-LEAVE"),
                boundaryTuesday, boundaryTuesday, "Pending leave does not reduce availability", reference("PENDING-KEY"));
        var rejectedLeave = workforce.requestLeave(ADMIN, entityId, employeeId, reference("REJECTED-LEAVE"),
                boundaryWednesday, boundaryWednesday, "Rejected leave does not reduce availability",
                reference("REJECTED-KEY"));
        workforce.decideLeave(ADMIN, entityId, rejectedLeave.id(), WorkforceApprovalStatus.REJECTED,
                "Fictional leave rejected");

        var monday = reporting.workforceUtilization(ADMIN, entityId, boundaryMonday, boundaryMonday);
        var tuesday = reporting.workforceUtilization(ADMIN, entityId, boundaryTuesday, boundaryTuesday);
        var wednesday = reporting.workforceUtilization(ADMIN, entityId, boundaryWednesday, boundaryWednesday);

        assertEquals(7_200, monday.scheduledSeconds());
        assertEquals(7_200, monday.approvedLeaveScheduledSeconds());
        assertEquals(0, monday.availableSeconds());
        assertEquals(WorkforceUtilizationStatus.NO_SCHEDULED_AVAILABILITY, monday.status());
        assertEquals(14_400, tuesday.scheduledSeconds());
        assertEquals(0, tuesday.approvedLeaveScheduledSeconds());
        assertEquals(14_400, tuesday.availableSeconds());
        assertEquals(7_200, wednesday.scheduledSeconds());
        assertEquals(0, wednesday.approvedLeaveScheduledSeconds());
    }

    private long createEntity(String currency) {
        String code = reference("ENTITY");
        platform.createLegalEntity(ADMIN, code, "Workforce report entity " + code, currency);
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
        platform.setEntityTimeZone(ADMIN, entityId, ENTITY_ZONE.getId());
        return entityId;
    }

    private long createEmployee(long entityId, long teamId, String displayName) {
        return workforce.createEmployee(ADMIN, entityId, teamId, reference("EMPLOYEE"), displayName,
                new BigDecimal("20.0000"), 20);
    }

    private void schedule(long entityId, long employeeId, LocalDate date) {
        workforce.scheduleShift(ADMIN, entityId, employeeId,
                LocalDateTime.of(date, java.time.LocalTime.of(9, 0)),
                LocalDateTime.of(date, java.time.LocalTime.of(17, 0)));
    }

    private org.kitchensink.erp.workforce.api.WorkforceTimeEntry approveHours(
            long entityId, long employeeId, LocalDate workDate, BigDecimal hours) {
        var entry = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), workDate,
                hours, null, null, reference("TIME-KEY"));
        return workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional time approved");
    }

    private static String reference(String prefix) {
        return prefix + "-" + REFERENCE_SEQUENCE.incrementAndGet();
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}