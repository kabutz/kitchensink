// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.quality.api.QualityDefectSnapshot;
import org.kitchensink.erp.quality.api.QualityRecordStatus;
import org.kitchensink.erp.quality.api.QualityService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies the administrator-only HTML, print, and CSV quality-defects experience. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_quality_defects_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingQualityDefectsWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate STARTS_ON = LocalDate.of(2026, 3, 27);
    private static final LocalDate ENDS_ON = LocalDate.of(2026, 3, 30);
    private static final Instant GENERATED_AT = Instant.parse("2026-03-31T10:00:00Z");
    private static final Instant SOURCE_SNAPSHOT_AT = GENERATED_AT.plusSeconds(5);
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();
    private static final String[] REPRESENTATIONS = {
            "/reporting/quality-defects", "/reporting/quality-defects.csv", "/reporting/quality-defects/print"
    };

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private QualityService quality;
    @Autowired @Qualifier("reportingTestClock") private ReportingTestClock reportingClock;

    @BeforeEach
    void resetQualityAndClock() {
        reset(quality);
        reportingClock.setInstant(GENERATED_AT);
    }

    @Test
    void rendersTheSameAggregateInHtmlPrintAndFormulaSafeCsv() throws Exception {
        String unsafeEntityName = "=SUM(1,1) <script>alert(1)</script>";
        LegalEntity entity = createEntity(unsafeEntityName);
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        stubSnapshot(entity.id(), 4, caseStatuses(2, 1, 1, 0, 0), 11, 4, 3, 2);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get(REPRESENTATIONS[0]).session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andExpect(view().name("reporting/quality-defects"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get(REPRESENTATIONS[1]).session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get(REPRESENTATIONS[2]).session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andExpect(view().name("reporting/quality-defects-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Quality defects and failed inspections"));
        assertTrue(page.contains("36.36%"));
        assertTrue(page.contains("66.67%"));
        assertTrue(page.contains("4"));
        assertTrue(page.contains("11"));
        assertTrue(page.contains("3"));
        assertTrue(page.contains("2"));
        assertTrue(page.contains("2026-03-26T23:00:00Z"));
        assertTrue(page.contains("2026-03-30T22:00:00Z"));
        assertTrue(page.contains("UNDER_REVIEW"));
        assertTrue(page.contains("as of"));
        assertTrue(page.contains("quality-defects.csv?startsOn=" + STARTS_ON + "&amp;endsOn=" + ENDS_ON));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertFalse(page.contains("CASE-SECRET"));
        assertTrue(page.contains("method=\"get\" action=\"/reporting/quality-defects\""));
        assertFalse(page.contains("action=\"/reporting/quality-defects\" method=\"post\""));

        assertTrue(csv.contains("entityId,entityCode,entityName,startsOn,endsOn,timeZone"));
        assertTrue(csv.contains("\"'=SUM(1,1) <script>alert(1)</script>\""));
        assertTrue(csv.contains("36.36"));
        assertTrue(csv.contains("66.67"));
        assertTrue(csv.contains("casesUnderReviewAtSnapshot"));
        assertFalse(csv.contains("CASE-SECRET"));
        assertEquals(24, csvColumnCount(csv.split("\\r\\n")[0]));
        assertEquals(24, csvColumnCount(csv.split("\\r\\n")[1]));

        assertTrue(print.contains("Quality defects and failed inspections"));
        assertTrue(print.contains("36.36%"));
        assertTrue(print.contains("66.67%"));
        assertTrue(print.contains("2026-03-26T23:00:00Z"));
        assertTrue(print.contains("2026-03-30T22:00:00Z"));
        assertTrue(print.contains("UNDER_REVIEW"));
        assertFalse(print.contains("<script>alert(1)</script>"));
        assertFalse(print.contains("CASE-SECRET"));
        verify(quality, times(3)).qualityDefectSnapshot(eq(ADMIN), eq(entity.id()),
                eq(Instant.parse("2026-03-26T23:00:00Z")), eq(Instant.parse("2026-03-30T22:00:00Z")),
                eq(GENERATED_AT));
    }

    @Test
    void showsTheRequiredDateFormWithoutReadingQuality() throws Exception {
        LegalEntity entity = createEntity("Quality date form " + ENTITY_SEQUENCE.get());
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get(REPRESENTATIONS[0]).session(session))
                .andExpect(status().isOk()).andExpect(view().name("reporting/quality-defects"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Choose an inclusive entity-local date range"));
        assertTrue(page.contains("name=\"startsOn\""));
        assertTrue(page.contains("name=\"endsOn\""));
        assertTrue(page.contains("method=\"get\" action=\"/reporting/quality-defects\""));
        assertFalse(page.contains("action=\"/reporting/quality-defects\" method=\"post\""));
        verifyNoInteractions(quality);
    }

    @Test
    void keepsTheObservedSampleMeasureWhenNoTerminalDecisionsExist() throws Exception {
        LegalEntity entity = createEntity("Quality open sample " + ENTITY_SEQUENCE.incrementAndGet());
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        stubSnapshot(entity.id(), 2, caseStatuses(1, 1, 0, 0, 0), 5, 1, 0, 0);

        String page = mockMvc.perform(get(REPRESENTATIONS[0]).session(session("admin", entity.id()))
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("20.00%"));
        assertTrue(page.contains("NO_TERMINAL_SAMPLE_DECISIONS"));
        assertTrue(page.contains("No terminal sample decisions"));
        assertFalse(page.contains("NO_QUALITY_ACTIVITY"));
        verify(quality).qualityDefectSnapshot(eq(ADMIN), eq(entity.id()), any(Instant.class), any(Instant.class),
                eq(GENERATED_AT));
    }

    @Test
    void showsBothIndependentEmptyStatesAndNoActivityWithoutInventingZeroRates() throws Exception {
        LegalEntity entity = createEntity("Quality empty " + ENTITY_SEQUENCE.incrementAndGet());
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        stubSnapshot(entity.id(), 0, caseStatuses(0, 0, 0, 0, 0), 0, 0, 0, 0);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get(REPRESENTATIONS[0]).session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get(REPRESENTATIONS[1]).session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get(REPRESENTATIONS[2]).session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        for (String output : new String[]{page, csv, print}) {
            assertTrue(output.contains("NO_INSPECTED_UNITS"));
            assertTrue(output.contains("NO_TERMINAL_SAMPLE_DECISIONS"));
            assertTrue(output.contains("NO_QUALITY_ACTIVITY"));
            assertFalse(output.contains("0.00%"));
        }
        assertTrue(page.contains("No inspected sample units"));
        assertTrue(page.contains("No terminal sample decisions"));
        verify(quality, times(3)).qualityDefectSnapshot(eq(ADMIN), eq(entity.id()), any(Instant.class),
                any(Instant.class), eq(GENERATED_AT));
    }

    @Test
    void validatesDatesAndDeniesNonAdministratorsForEveryRepresentation() throws Exception {
        LegalEntity entity = createEntity("Quality validation " + ENTITY_SEQUENCE.incrementAndGet());
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        MockHttpSession adminSession = session("admin", entity.id());
        for (String path : REPRESENTATIONS) {
            mockMvc.perform(get(path).session(adminSession)
                            .param("startsOn", ENDS_ON.toString()).param("endsOn", STARTS_ON.toString()))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get(path).session(adminSession).param("startsOn", STARTS_ON.toString()))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get(path).session(adminSession)
                            .param("startsOn", STARTS_ON.toString()).param("endsOn", "2026-04-01"))
                    .andExpect(status().isBadRequest());
            mockMvc.perform(get(path).session(session("viewer", entity.id()))
                            .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get(REPRESENTATIONS[0]).session(session("viewer", entity.id())))
                .andExpect(status().isForbidden());
        verifyNoInteractions(quality);
    }

    private LegalEntity createEntity(String name) {
        String code = "REPORT-QUALITY-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, name, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private void stubSnapshot(long entityId, long cases, Map<QualityRecordStatus, Long> statuses,
            long inspected, long defects, long terminal, long rejected) {
        when(quality.qualityDefectSnapshot(eq(ADMIN), eq(entityId), any(Instant.class), any(Instant.class),
                any(Instant.class))).thenAnswer(invocation -> new QualityDefectSnapshot(entityId,
                        invocation.getArgument(2), invocation.getArgument(3), invocation.getArgument(4),
                        SOURCE_SNAPSHOT_AT, cases, statuses, inspected, defects, terminal, rejected));
    }

    private static Map<QualityRecordStatus, Long> caseStatuses(long open, long underReview,
            long actionRequired, long resolved, long closed) {
        return Map.of(QualityRecordStatus.OPEN, open, QualityRecordStatus.UNDER_REVIEW, underReview,
                QualityRecordStatus.ACTION_REQUIRED, actionRequired, QualityRecordStatus.RESOLVED, resolved,
                QualityRecordStatus.CLOSED, closed);
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private static int csvColumnCount(String record) {
        int columns = 1;
        boolean quoted = false;
        for (int index = 0; index < record.length(); index++) {
            char current = record.charAt(index);
            if (current == '"') {
                if (quoted && index + 1 < record.length() && record.charAt(index + 1) == '"') {
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (current == ',' && !quoted) {
                columns++;
            }
        }
        return columns;
    }
}