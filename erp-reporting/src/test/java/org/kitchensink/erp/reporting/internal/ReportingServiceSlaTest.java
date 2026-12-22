// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.ServiceSlaExposureStatus;
import org.kitchensink.erp.service.api.ServiceSlaBacklogSnapshot;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies aggregate Service SLA date conversion, denominator states, authorization and output agreement. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_service_sla_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingServiceSlaTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final Instant GENERATED_AT = Instant.parse("2026-03-30T10:00:00Z");
    private static final LocalDate DST_DATE = LocalDate.of(2026, 3, 29);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;
    @Autowired private ServiceTicketService serviceTickets;
    @Autowired @Qualifier("reportingTestClock") private ReportingTestClock clock;
    @Autowired private MockMvc mockMvc;

    @BeforeEach
    void resetSources() {
        reset(serviceTickets);
        clock.setInstant(GENERATED_AT);
    }

    /** Converts local dates over a DST boundary once and keeps HTML, print and CSV aggregate-only. */
    @Test
    void convertsInclusiveLocalDatesAndKeepsAllRepresentationsAligned() throws Exception {
        long entityId = createEntity("=SUM(1,1)");
        Instant from = DST_DATE.atStartOfDay(BERLIN).toInstant();
        Instant before = DST_DATE.plusDays(1).atStartOfDay(BERLIN).toInstant();
        ServiceSlaBacklogSnapshot source = new ServiceSlaBacklogSnapshot(entityId, from, before, GENERATED_AT,
                GENERATED_AT.minusSeconds(1), 2, 1);
        when(serviceTickets.slaBacklog(eq(ADMIN), eq(entityId), eq(from), eq(before), eq(GENERATED_AT)))
                .thenReturn(source);

        var report = reporting.serviceSlaExposure(ADMIN, entityId, DST_DATE, DST_DATE);

        assertEquals(BERLIN, report.timeZone());
        assertEquals(from, report.openedAtFromInclusive());
        assertEquals(before, report.openedAtBeforeExclusive());
        assertEquals(GENERATED_AT, report.generatedAt());
        assertEquals(source.sourceSnapshotAt(), report.sourceSnapshotAt());
        assertEquals(2, report.eligibleOpenTicketCount());
        assertEquals(1, report.breachedOpenTicketCount());
        assertEquals(1, report.withinTargetOpenTicketCount());
        assertEquals(new BigDecimal("50.00"), report.breachRatePercent());
        assertEquals(ServiceSlaExposureStatus.CALCULATED, report.status());
        verify(serviceTickets).slaBacklog(ADMIN, entityId, from, before, GENERATED_AT);

        MockHttpSession session = session("admin", entityId);
        String initial = mockMvc.perform(get("/reporting/service-sla").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(initial.contains("Choose an inclusive opening-date range"), initial);
        assertFalse(initial.contains("Eligible open tickets</th>"), initial);

        String html = mockMvc.perform(get("/reporting/service-sla").session(session)
                        .param("startsOn", DST_DATE.toString()).param("endsOn", DST_DATE.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(html.contains("50.00%"), html);
        assertTrue(html.contains("<td>2</td>"), html);
        assertFalse(html.contains("ticketReference"), html);
        assertTrue(html.contains("=SUM(1,1)"), html);

        String print = mockMvc.perform(get("/reporting/service-sla/print").session(session)
                        .param("startsOn", DST_DATE.toString()).param("endsOn", DST_DATE.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(print.contains("50.00%"), print);
        assertTrue(print.contains("Service source snapshot"), print);

        String csv = mockMvc.perform(get("/reporting/service-sla.csv").session(session)
                        .param("startsOn", DST_DATE.toString()).param("endsOn", DST_DATE.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains("\"'=SUM(1,1)\""), csv);
        assertTrue(csv.contains("50.00"), csv);
        assertFalse(csv.contains("ticketId"), csv);
    }

    /** A zero eligible denominator is explicitly not applicable; invalid input never queries Service. */
    @Test
    void reportsEmptyCohortAndRejectsUnauthorizedOrFutureDates() throws Exception {
        long entityId = createEntity("Empty cohort");
        LocalDate date = LocalDate.of(2026, 3, 30);
        Instant from = date.atStartOfDay(BERLIN).toInstant();
        Instant before = date.plusDays(1).atStartOfDay(BERLIN).toInstant();
        ServiceSlaBacklogSnapshot empty = new ServiceSlaBacklogSnapshot(entityId, from, before, GENERATED_AT,
                GENERATED_AT.minusSeconds(1), 0, 0);
        when(serviceTickets.slaBacklog(eq(ADMIN), eq(entityId), eq(from), eq(before), eq(GENERATED_AT)))
                .thenReturn(empty);

        var report = reporting.serviceSlaExposure(ADMIN, entityId, date, date);

        assertEquals(ServiceSlaExposureStatus.NO_ELIGIBLE_TICKETS, report.status());
        assertNull(report.breachRatePercent());
        assertEquals(0, report.eligibleOpenTicketCount());

        MockHttpSession session = session("admin", entityId);
        String page = mockMvc.perform(get("/reporting/service-sla").session(session)
                        .param("startsOn", date.toString()).param("endsOn", date.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(page.contains("NO_ELIGIBLE_TICKETS") && page.contains("No eligible open tickets"), page);
        assertTrue(page.contains("—"), page);
        String print = mockMvc.perform(get("/reporting/service-sla/print").session(session)
                        .param("startsOn", date.toString()).param("endsOn", date.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(print.contains("NO_ELIGIBLE_TICKETS") && print.contains("—"), print);
        String csv = mockMvc.perform(get("/reporting/service-sla.csv").session(session)
                        .param("startsOn", date.toString()).param("endsOn", date.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(csv.contains(",0,0,,NO_ELIGIBLE_TICKETS\r\n"), csv);

        assertThrows(SecurityException.class, () -> reporting.serviceSlaExposure(VIEWER, entityId, date, date));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.serviceSlaExposure(ADMIN, entityId, date, date.plusDays(1)));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.serviceSlaExposure(ADMIN, entityId, date.plusDays(1), date));
        assertThrows(IllegalArgumentException.class,
                () -> reporting.serviceSlaExposure(ADMIN, entityId, null, date));
        verify(serviceTickets, Mockito.times(4)).slaBacklog(ADMIN, entityId, from, before, GENERATED_AT);
        verifyNoMoreInteractions(serviceTickets);
    }

    /** Every SLA route denies viewers before the Service aggregate is queried. */
    @Test
    void serviceSlaRoutesRejectNonAdministrators() throws Exception {
        long entityId = createEntity("Private SLA cohort");
        MockHttpSession session = session("viewer", entityId);

        mockMvc.perform(get("/reporting/service-sla").session(session)
                        .param("startsOn", DST_DATE.toString()).param("endsOn", DST_DATE.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/service-sla/print").session(session)
                        .param("startsOn", DST_DATE.toString()).param("endsOn", DST_DATE.toString()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/service-sla.csv").session(session)
                        .param("startsOn", DST_DATE.toString()).param("endsOn", DST_DATE.toString()))
                .andExpect(status().isForbidden());
        verifyNoMoreInteractions(serviceTickets);
    }

    /** Reporting rejects an owner snapshot for another entity or measurement interval. */
    @Test
    void rejectsMismatchedServiceSnapshotInsteadOfReinterpretingIt() {
        long entityId = createEntity("Snapshot entity");
        LocalDate date = LocalDate.of(2026, 3, 29);
        Instant from = date.atStartOfDay(BERLIN).toInstant();
        Instant before = date.plusDays(1).atStartOfDay(BERLIN).toInstant();
        ServiceSlaBacklogSnapshot foreign = new ServiceSlaBacklogSnapshot(entityId + 1, from, before, GENERATED_AT,
                GENERATED_AT.minusSeconds(1), 1, 0);
        when(serviceTickets.slaBacklog(eq(ADMIN), eq(entityId), eq(from), eq(before), eq(GENERATED_AT)))
                .thenReturn(foreign);

        assertThrows(IllegalStateException.class,
                () -> reporting.serviceSlaExposure(ADMIN, entityId, date, date));
    }

    private long createEntity(String name) {
        String code = "RPT-SLA-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, name, "EUR");
        long entityId = platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow().id();
        platform.setEntityTimeZone(ADMIN, entityId, BERLIN.getId());
        return entityId;
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}