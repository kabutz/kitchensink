// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workforce.api.WorkforceApprovalStatus;
import org.kitchensink.erp.workforce.api.WorkforceService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Independently checks workforce report drilldown, output agreement, and web boundaries. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_workforce_utilization_independent_qa;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/projects/db/migration,"
                + "classpath:META-INF/kitchensink/workforce/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingWorkforceUtilizationIndependentQaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2028, 11, 6);
    private static final List<String> REPORT_ROUTES = List.of("/reporting/workforce-utilization",
            "/reporting/workforce-utilization/print", "/reporting/workforce-utilization.csv");
    private static final int PAGE_SIZE = 50;

    @Autowired private PlatformService platform;
    @Autowired private WorkforceService workforce;
    @Autowired private MockMvc mockMvc;

    private String suffix;
    private int sequence;

    @BeforeEach
    void setUp() {
        suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        sequence = 0;
    }

    @Test
    void laterPageSummaryAndDetailAgreeAcrossHtmlPrintAndCsvWithoutForeignEntityRows() throws Exception {
        long entityId = createEntity();
        long teamId = workforce.createTeam(ADMIN, entityId, reference("TEAM"), "Fictional report team " + suffix);
        String firstPageEmployee = "Fictional first-page employee " + suffix;
        createEmployee(entityId, teamId, firstPageEmployee);
        for (int index = 1; index < PAGE_SIZE; index++) {
            createEmployee(entityId, teamId, "Fictional idle employee " + index + " " + suffix);
        }

        String drilldownReference = reference("EMP");
        String drilldownName = "Fictional drilldown employee " + suffix;
        long drilldownEmployee = createEmployee(entityId, teamId, drilldownReference, drilldownName);
        workforce.scheduleShift(ADMIN, entityId, drilldownEmployee,
                LocalDateTime.of(DATE, LocalTime.of(9, 0)), LocalDateTime.of(DATE, LocalTime.of(17, 0)));
        approveHours(entityId, drilldownEmployee, new BigDecimal("6.00"));

        long otherEntityId = createEntity();
        long otherTeamId = workforce.createTeam(ADMIN, otherEntityId, reference("TEAM"),
                "Fictional foreign report team " + suffix);
        String foreignName = "FOREIGN-ENTITY-SENTINEL-" + suffix;
        long foreignEmployee = createEmployee(otherEntityId, otherTeamId, foreignName);
        workforce.scheduleShift(ADMIN, otherEntityId, foreignEmployee,
                LocalDateTime.of(DATE, LocalTime.of(9, 0)), LocalDateTime.of(DATE, LocalTime.of(11, 0)));
        approveHours(otherEntityId, foreignEmployee, BigDecimal.ONE);

        MockHttpSession adminSession = session("admin", entityId);
        String firstPage = mockMvc.perform(get(REPORT_ROUTES.getFirst()).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()).param("page", "0"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(firstPage.contains("Next page"), firstPage);
        assertTrue(firstPage.contains(firstPageEmployee), firstPage);
        assertFalse(firstPage.contains(drilldownName), firstPage);
        assertFalse(firstPage.contains(foreignName), firstPage);

        String secondPage = mockMvc.perform(get(REPORT_ROUTES.getFirst()).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()).param("page", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get(REPORT_ROUTES.get(1)).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()).param("page", "1"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var csvResponse = mockMvc.perform(get(REPORT_ROUTES.get(2)).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()).param("page", "1"))
                .andExpect(status().isOk()).andReturn().getResponse();
        assertTrue(csvResponse.getContentType().contains("text/csv"));
        String csv = csvResponse.getContentAsString();

        for (String output : List.of(secondPage, print)) {
            assertTrue(output.contains(drilldownName), output);
            assertTrue(output.contains("8.0000"), output);
            assertTrue(output.contains("6.0000"), output);
            assertTrue(output.contains("75.00%"), output);
            assertFalse(output.contains(firstPageEmployee), output);
            assertFalse(output.contains(foreignName), output);
        }

        String[] csvRecords = csv.strip().split("\\R");
        assertEquals(3, csvRecords.length);
        String[] summary = csvRecords[1].split(",", -1);
        assertEquals("REPORT", summary[0]);
        assertEquals(Long.toString(entityId), summary[1]);
        assertEquals(DATE.toString(), summary[4]);
        assertEquals(DATE.toString(), summary[5]);
        assertEquals("1", summary[8]);
        assertEquals(Integer.toString(PAGE_SIZE), summary[9]);
        assertEquals("false", summary[10]);
        assertEquals("28800", summary[14]);
        assertEquals("0", summary[15]);
        assertEquals("28800", summary[16]);
        assertEquals("21600", summary[17]);
        assertEquals("0", summary[18]);
        assertEquals("8.0000", summary[19]);
        assertEquals("0.0000", summary[20]);
        assertEquals("8.0000", summary[21]);
        assertEquals("6.0000", summary[22]);
        assertEquals("75.00", summary[23]);
        assertEquals("0.0000", summary[24]);
        assertEquals("CALCULATED", summary[25]);

        String[] detail = csvRecords[2].split(",", -1);
        assertEquals("EMPLOYEE", detail[0]);
        assertEquals(Long.toString(entityId), detail[1]);
        assertEquals("1", detail[8]);
        assertEquals(Integer.toString(PAGE_SIZE), detail[9]);
        assertEquals("false", detail[10]);
        assertEquals(Long.toString(drilldownEmployee), detail[11]);
        assertEquals(drilldownReference, csvText(detail[12]));
        assertEquals(drilldownName, csvText(detail[13]));
        assertEquals("28800", detail[14]);
        assertEquals("0", detail[15]);
        assertEquals("28800", detail[16]);
        assertEquals("21600", detail[17]);
        assertEquals("0", detail[18]);
        assertEquals("8.0000", detail[19]);
        assertEquals("0.0000", detail[20]);
        assertEquals("8.0000", detail[21]);
        assertEquals("6.0000", detail[22]);
        assertEquals("75.00", detail[23]);
        assertEquals("0.0000", detail[24]);
        assertEquals("CALCULATED", detail[25]);
        assertFalse(csv.contains(foreignName), csv);
    }

    @Test
    void emptyOutputUsesUndefinedUtilizationAndAllReportRoutesValidateAccessAndParameters() throws Exception {
        long entityId = createEntity();
        MockHttpSession adminSession = session("admin", entityId);
        String html = mockMvc.perform(get(REPORT_ROUTES.getFirst()).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get(REPORT_ROUTES.get(1)).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get(REPORT_ROUTES.get(2)).session(adminSession)
                        .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        for (String output : List.of(html, print)) {
            assertTrue(output.contains("NO_SCHEDULED_AVAILABILITY"), output);
            assertTrue(output.contains("Not available"), output);
            assertTrue(output.contains("No employees are available for this entity."), output);
            assertFalse(output.contains("0.00%"), output);
            assertFalse(output.contains("NaN"), output);
        }
        String[] emptyRecords = csv.strip().split("\\R");
        assertEquals(2, emptyRecords.length);
        String[] emptySummary = emptyRecords[1].split(",", -1);
        assertEquals("REPORT", emptySummary[0]);
        assertEquals("0", emptySummary[14]);
        assertEquals("0", emptySummary[16]);
        assertEquals("0", emptySummary[17]);
        assertEquals("", emptySummary[23]);
        assertEquals("NO_SCHEDULED_AVAILABILITY", emptySummary[25]);

        MockHttpSession viewerSession = session("viewer", entityId);
        MockHttpSession unknownPersonaSession = session("unrecognized", entityId);
        for (String route : REPORT_ROUTES) {
            mockMvc.perform(get(route).session(viewerSession)
                            .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(route).session(unknownPersonaSession)
                            .param("startsOn", DATE.toString()).param("endsOn", DATE.toString()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(route).session(adminSession)
                            .param("startsOn", DATE.plusDays(1).toString()).param("endsOn", DATE.toString()))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get(route).session(adminSession)
                            .param("startsOn", DATE.toString()).param("endsOn", DATE.toString())
                            .param("page", "1001"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(get(REPORT_ROUTES.getFirst()).session(adminSession)
                        .param("startsOn", "not-a-date").param("endsOn", DATE.toString()))
                .andExpect(status().isBadRequest());
    }

    private long createEntity() {
        String entityCode = reference("REPORT");
        platform.createLegalEntity(ADMIN, entityCode, "Fictional reporting QA entity " + suffix, "EUR");
        long entityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals(entityCode)).findFirst().orElseThrow().id();
        platform.setEntityTimeZone(ADMIN, entityId, "Europe/Paris");
        return entityId;
    }

    private long createEmployee(long entityId, long teamId, String displayName) {
        return createEmployee(entityId, teamId, reference("EMP"), displayName);
    }

    private long createEmployee(long entityId, long teamId, String employeeReference, String displayName) {
        return workforce.createEmployee(ADMIN, entityId, teamId, employeeReference, displayName,
                new BigDecimal("20.0000"), 20);
    }

    private void approveHours(long entityId, long employeeId, BigDecimal hours) {
        var entry = workforce.recordTimeEntry(ADMIN, entityId, employeeId, reference("TIME"), DATE,
                hours, null, null, reference("KEY"));
        workforce.decideTimeEntry(ADMIN, entityId, entry.id(), WorkforceApprovalStatus.APPROVED,
                "Fictional QA-approved time");
    }

    private String reference(String prefix) {
        return prefix + "-" + suffix + "-" + ++sequence;
    }

    private static String csvText(String cell) {
        if (cell.startsWith("\"") && cell.endsWith("\"")) {
            return cell.substring(1, cell.length() - 1).replace("\"\"", "\"");
        }
        return cell;
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}