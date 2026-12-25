// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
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
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.InventoryTurnsReport;
import org.kitchensink.erp.reporting.api.InventoryTurnsStatus;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies administrator-only HTML, print, and CSV on-hand inventory turns representations. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_inventory_turns_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(ReportingInventoryTurnsWebTest.WebTestConfiguration.class)
class ReportingInventoryTurnsWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate START = LocalDate.of(2026, 3, 27);
    private static final LocalDate END = LocalDate.of(2026, 3, 30);
    private static final Instant GENERATED_AT = Instant.parse("2032-01-01T00:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Europe/Berlin");
    private static final String PAGE = "/reporting/inventory-turns";
    private static final String CSV = "/reporting/inventory-turns.csv";
    private static final String PRINT = "/reporting/inventory-turns/print";
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;

    @BeforeEach
    void resetReportingService() {
        reset(reporting);
    }

    @Test
    void rendersTheSameInclusivePeriodAndValuesAcrossPagePrintAndFormulaSafeCsv() throws Exception {
        LegalEntity entity = createEntity("=SUM(1,1) <script>turns</script>");
        when(reporting.inventoryTurns(ADMIN, entity.id(), START, END)).thenReturn(calculatedReport(entity));
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get(PAGE).session(session).param("startsOn", START.toString())
                        .param("endsOn", END.toString()))
                .andExpect(status().isOk()).andExpect(view().name("reporting/inventory-turns"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get(CSV).session(session).param("startsOn", START.toString())
                        .param("endsOn", END.toString()))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get(PRINT).session(session).param("startsOn", START.toString())
                        .param("endsOn", END.toString()))
                .andExpect(status().isOk()).andExpect(view().name("reporting/inventory-turns-print"))
                .andReturn().getResponse().getContentAsString();

        for (String output : new String[]{page, csv, print}) {
            assertTrue(output.contains("2026-03-27"));
            assertTrue(output.contains("2026-03-30"));
            assertTrue(output.contains("4500.00"));
            assertTrue(output.contains("9000.00"));
            assertTrue(output.contains("0.50"));
            assertTrue(output.contains("CALCULATED"));
            assertTrue(output.contains("exclude in-transit stock"));
        }
        assertTrue(page.contains("method=\"get\" action=\"/reporting/inventory-turns\""));
        assertTrue(page.contains("inventory-turns.csv?startsOn=" + START + "&amp;endsOn=" + END));
        assertTrue(page.contains("&lt;script&gt;turns&lt;/script&gt;"));
        assertFalse(page.contains("<script>turns</script>"));
        assertTrue(csv.contains("recordType,entityId,entityCode,entityName,currency,startsOn,endsOn"));
        assertTrue(csv.contains("\"'=SUM(1,1) <script>turns</script>\""));
        assertTrue(print.contains("On-hand period turns"));
        verify(reporting, times(3)).inventoryTurns(ADMIN, entity.id(), START, END);
    }

    @Test
    void rendersUndefinedAndUnavailableEvidenceWithoutInventingAZeroRatio() throws Exception {
        LegalEntity entity = createEntity("Turns state test");
        MockHttpSession session = session("admin", entity.id());
        InventoryTurnsReport noDenominator = new InventoryTurnsReport(entity, START, END, ENTITY_ZONE, GENERATED_AT,
                new BigDecimal("4500.00"), BigDecimal.ZERO, null,
                Set.of(InventoryTurnsStatus.NO_INVENTORY_DENOMINATOR),
                "A positive average on-hand value is required; excludes in-transit stock.");
        when(reporting.inventoryTurns(ADMIN, entity.id(), START, END)).thenReturn(noDenominator);

        String[] undefined = renderAll(session);
        for (String output : undefined) {
            assertTrue(output.contains("NO_INVENTORY_DENOMINATOR"));
            assertTrue(output.contains("Not available"));
        }
        assertTrue(undefined[1].contains(",4500.00,0,\"Not available\",\"NO_INVENTORY_DENOMINATOR\","));
        assertUnavailableRatio(undefined[0]);
        assertUnavailableRatio(undefined[2]);

        reset(reporting);
        InventoryTurnsReport unavailable = new InventoryTurnsReport(entity, START, END, ENTITY_ZONE, GENERATED_AT,
                null, null, null, Set.of(InventoryTurnsStatus.UNAVAILABLE),
                "Required source history is unavailable; excludes in-transit stock.");
        when(reporting.inventoryTurns(ADMIN, entity.id(), START, END)).thenReturn(unavailable);
        String[] missing = renderAll(session);
        for (String output : missing) {
            assertTrue(output.contains("UNAVAILABLE"));
            assertTrue(output.contains("Required source history is unavailable"));
        }
        assertTrue(missing[1].contains("\"Not available\",\"Not available\",\"Not available\""));
        assertUnavailableRatio(missing[0]);
        assertUnavailableRatio(missing[2]);
    }

    @Test
    void defaultsTheFormToEntityLocalYearToDateAndProtectsEveryRoute() throws Exception {
        LegalEntity entity = createEntity("Turns authorization test");
        platform.setEntityTimeZone(ADMIN, entity.id(), "America/Los_Angeles");
        MockHttpSession adminSession = session("admin", entity.id());
        String form = mockMvc.perform(get(PAGE).session(adminSession))
                .andExpect(status().isOk()).andExpect(view().name("reporting/inventory-turns"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(form.contains("value=\"2031-01-01\""));
        assertTrue(form.contains("value=\"2031-12-31\""));
        verifyNoInteractions(reporting);

        when(reporting.inventoryTurns(eq(ADMIN), eq(entity.id()), eq(END), eq(START)))
                .thenThrow(new IllegalArgumentException("Date range must be ordered."));
        when(reporting.inventoryTurns(eq(ADMIN), eq(entity.id()), eq(START), isNull()))
                .thenThrow(new IllegalArgumentException("Both inclusive dates are required."));
        for (String path : new String[]{PAGE, CSV, PRINT}) {
            mockMvc.perform(get(path).session(adminSession).param("startsOn", END.toString())
                            .param("endsOn", START.toString()))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(get(PAGE).session(adminSession).param("startsOn", START.toString()))
                .andExpect(status().isBadRequest());

        when(reporting.inventoryTurns(eq(VIEWER), eq(entity.id()), any(), any()))
                .thenThrow(new SecurityException("Only administrators may view on-hand turns."));
        MockHttpSession viewerSession = session("viewer", entity.id());
        mockMvc.perform(get(PAGE).session(viewerSession)).andExpect(status().isForbidden());
        for (String path : new String[]{PAGE, CSV, PRINT}) {
            mockMvc.perform(get(path).session(viewerSession).param("startsOn", START.toString())
                            .param("endsOn", END.toString()))
                    .andExpect(status().isForbidden());
        }
    }

    private String[] renderAll(MockHttpSession session) throws Exception {
        return new String[]{render(PAGE, session), render(CSV, session), render(PRINT, session)};
    }

    private String render(String path, MockHttpSession session) throws Exception {
        return mockMvc.perform(get(path).session(session).param("startsOn", START.toString())
                        .param("endsOn", END.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static void assertUnavailableRatio(String html) {
        int label = html.indexOf("On-hand period turns");
        int unavailable = html.indexOf(">Not available</td>", label);
        assertTrue(label >= 0 && unavailable > label);
    }

    private LegalEntity createEntity(String name) {
        String code = "TURNS-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, name, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private static InventoryTurnsReport calculatedReport(LegalEntity entity) {
        return new InventoryTurnsReport(entity, START, END, ENTITY_ZONE, GENERATED_AT,
                new BigDecimal("4500.00"), new BigDecimal("9000.00"), new BigDecimal("0.50"),
                Set.of(InventoryTurnsStatus.CALCULATED),
                "Time-weighted on-hand FIFO carrying value; exclude in-transit stock.");
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class WebTestConfiguration {
        @Bean
        @Primary
        ReportingService inventoryTurnsWebTestReportingService() {
            return mock(ReportingService.class);
        }
    }
}