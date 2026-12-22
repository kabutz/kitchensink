// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.hamcrest.Matchers.containsString;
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

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldRow;
import org.kitchensink.erp.manufacturing.api.ManufacturingYieldSnapshot;
import org.kitchensink.erp.manufacturing.api.WorkOrderProductionService;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies the administrator-only HTML, print, and CSV manufacturing-yield experience. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_manufacturing_yield_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingManufacturingYieldWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate STARTS_ON = LocalDate.of(2031, 12, 1);
    private static final LocalDate ENDS_ON = LocalDate.of(2031, 12, 31);
    private static final Instant GENERATED_AT = Instant.parse("2032-01-01T00:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Pacific/Kiritimati");
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private WorkOrderProductionService manufacturing;
    @Autowired @Qualifier("reportingTestClock") private ReportingTestClock reportingClock;

    @BeforeEach
    void resetManufacturingAndClock() {
        reset(manufacturing);
        reportingClock.setInstant(GENERATED_AT);
    }

    @Test
    void rendersTheSameAggregatesInHtmlPrintAndFormulaSafeCsv() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        List<ManufacturingYieldRow> rows = List.of(
                new ManufacturingYieldRow(10, "=SUM(1,1)", "EA",
                        new BigDecimal("70"), new BigDecimal("10"), new BigDecimal("20")),
                new ManufacturingYieldRow(10, "=SUM(1,1)", "KG",
                        new BigDecimal("1"), new BigDecimal("1"), new BigDecimal("1")),
                new ManufacturingYieldRow(11, "<script>alert(1)</script>", "EA",
                        BigDecimal.ZERO, new BigDecimal("10"), BigDecimal.ZERO));
        returnSnapshot(entity.id(), rows);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get("/reporting/manufacturing-yield").session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andExpect(view().name("reporting/manufacturing-yield"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/manufacturing-yield.csv").session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/manufacturing-yield/print").session(session)
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andExpect(view().name("reporting/manufacturing-yield-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Reported first-pass manufacturing yield"));
        assertTrue(page.contains("70.00%"));
        assertTrue(page.contains("10.00%"));
        assertTrue(page.contains("20.00%"));
        assertTrue(page.contains("33.33%"));
        assertTrue(page.contains("KG"));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertTrue(page.contains("manufacturing-yield.csv?startsOn=" + STARTS_ON
                + "&amp;endsOn=" + ENDS_ON));

        assertTrue(csv.contains("recordType,entityId,entityCode,entityName,startsOn,endsOn,status"));
        assertTrue(csv.contains("\"'=SUM(1,1)\""));
        assertTrue(csv.contains("70.00"));
        assertTrue(csv.contains("33.33"));
        assertTrue(csv.contains("KG"));
        for (String record : csv.split("\\r\\n")) {
            assertEquals(18, csvColumnCount(record));
        }
        assertTrue(print.contains("Reported first-pass manufacturing yield"));
        assertTrue(print.contains("70.00%"));
        assertTrue(print.contains("33.33%"));
        assertTrue(print.contains("KG"));
        assertFalse(print.contains("<script>alert(1)</script>"));
        verify(manufacturing, times(3)).yieldSnapshot(eq(ADMIN), eq(entity.id()), eq(STARTS_ON), eq(ENDS_ON),
                eq(GENERATED_AT));
    }

    @Test
    void defaultsToEntityLocalYearToDateAndExplainsAnEmptyPeriod() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        returnSnapshot(entity.id(), List.of());
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get("/reporting/manufacturing-yield").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/manufacturing-yield.csv").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/manufacturing-yield/print").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("value=\"2032-01-01\""));
        assertTrue(page.contains("NO_REPORTED_OUTPUT"));
        assertTrue(page.contains("Rates are not applicable"));
        assertFalse(page.contains("0.00%"));
        assertTrue(csv.contains("NO_REPORTED_OUTPUT"));
        assertFalse(csv.contains("0.00%"));
        assertTrue(print.contains("NO_REPORTED_OUTPUT"));
        assertTrue(print.contains("Rates are not applicable"));
        assertFalse(print.contains("0.00%"));
        verify(manufacturing, times(3)).yieldSnapshot(eq(ADMIN), eq(entity.id()),
                eq(LocalDate.of(2032, 1, 1)), eq(LocalDate.of(2032, 1, 1)), eq(GENERATED_AT));
    }

    @Test
    void deniesNonAdministratorsOnEveryRepresentation() throws Exception {
        LegalEntity entity = createEntity();
        MockHttpSession session = session("viewer", entity.id());

        for (String path : List.of("/reporting/manufacturing-yield",
                "/reporting/manufacturing-yield.csv", "/reporting/manufacturing-yield/print")) {
            mockMvc.perform(get(path).session(session)
                            .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                    .andExpect(status().isForbidden());
        }
        mockMvc.perform(get("/reporting/manufacturing-yield").session(session).param("startsOn", "not-a-date"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(manufacturing);
    }

    private LegalEntity createEntity() {
        String code = "REPORT-YIELD-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Manufacturing yield " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private void returnSnapshot(long entityId, List<ManufacturingYieldRow> rows) {
        when(manufacturing.yieldSnapshot(eq(ADMIN), eq(entityId), any(LocalDate.class), any(LocalDate.class),
                any(Instant.class))).thenAnswer(invocation -> {
                    LocalDate startsOn = invocation.getArgument(2);
                    LocalDate endsOn = invocation.getArgument(3);
                    Instant generatedAt = invocation.getArgument(4);
                    return new ManufacturingYieldSnapshot(entityId, startsOn, endsOn, generatedAt,
                            generatedAt.plusSeconds(5), rows);
                });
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