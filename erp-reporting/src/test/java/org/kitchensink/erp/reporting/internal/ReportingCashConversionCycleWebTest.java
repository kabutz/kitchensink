// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.CashConversionCycleReport;
import org.kitchensink.erp.reporting.api.CashConversionCycleValue;
import org.kitchensink.erp.reporting.api.CashConversionMetric;
import org.kitchensink.erp.reporting.api.CashConversionStatus;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies administrator-only HTML, print, and formula-safe CSV representations. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_cash_conversion_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(ReportingCashConversionCycleWebTest.WebTestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReportingCashConversionCycleWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate START = LocalDate.of(2030, 1, 1);
    private static final LocalDate END = LocalDate.of(2030, 1, 30);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;

    /** Clears mock interactions shared by the test application context. */
    @BeforeEach
    void resetReportingService() {
        reset(reporting);
    }

    /** Renders the same accepted inputs and component values on the shell page, standalone print, and CSV. */
    @Test
    void rendersTheReportAcrossPagePrintAndCsv() throws Exception {
        LegalEntity entity = createEntity();
        CashConversionCycleReport report = availableReport(entity, START, END);
        when(reporting.cashConversionCycle(ADMIN, entity.id(), START, END)).thenReturn(report);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get("/reporting/cash-conversion-cycle").param("startsOn", START.toString())
                        .param("endsOn", END.toString()).session(session))
                .andExpect(status().isOk()).andExpect(view().name("reporting/cash-conversion-cycle"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/cash-conversion-cycle.csv").param("startsOn", START.toString())
                        .param("endsOn", END.toString()).session(session))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/cash-conversion-cycle/print")
                        .param("startsOn", START.toString()).param("endsOn", END.toString()).session(session))
                .andExpect(status().isOk()).andExpect(view().name("reporting/cash-conversion-cycle-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Cash conversion cycle"));
        assertTrue(page.contains("DSO = average gross mapped A/R"));
        assertTrue(page.contains("2.50"));
        assertTrue(page.contains("8.50"));
        assertTrue(page.contains("startsOn=2030-01-01"));
        assertTrue(csv.contains("recordType,entityId,entityCode,entityName,currency,startsOn,endsOn"));
        assertTrue(csv.contains("\"DSO\",\"AVAILABLE\""));
        assertTrue(csv.contains("\"CCC\",\"AVAILABLE\""));
        assertTrue(csv.contains("8.50"));
        assertTrue(print.contains("DSO + DIO"));
        assertTrue(print.contains("8.50"));
        verify(reporting, times(3)).cashConversionCycle(ADMIN, entity.id(), START, END);
    }

    /** Shows source-specific unavailable reasons and withholds the combined cycle in every representation. */
    @Test
    void rendersUnavailableReasonWithoutPartialCycle() throws Exception {
        LegalEntity entity = createEntity();
        CashConversionCycleReport report = unavailableDioReport(entity);
        when(reporting.cashConversionCycle(ADMIN, entity.id(), START, END)).thenReturn(report);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get("/reporting/cash-conversion-cycle").param("startsOn", START.toString())
                        .param("endsOn", END.toString()).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/cash-conversion-cycle.csv").param("startsOn", START.toString())
                        .param("endsOn", END.toString()).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/cash-conversion-cycle/print")
                        .param("startsOn", START.toString()).param("endsOn", END.toString()).session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Mapped COGS flow is zero; DIO is unavailable."));
        assertTrue(page.contains("CCC is unavailable because DIO"));
        assertTrue(csv.contains("\"DIO\",\"UNAVAILABLE\""));
        assertTrue(csv.contains("\"CCC\",\"UNAVAILABLE\""));
        assertTrue(csv.contains("Mapped COGS flow is zero"));
        assertTrue(print.contains("CCC is unavailable because DIO"));
        assertTrue(page.contains("UNAVAILABLE"));
    }

    /** Defaults the date interval from the selected entity's local calendar rather than UTC. */
    @Test
    void defaultsToEntityLocalYearToDate() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), "America/Los_Angeles");
        LocalDate localToday = LocalDate.of(2031, 12, 31);
        LocalDate localYearStart = LocalDate.of(2031, 1, 1);
        when(reporting.cashConversionCycle(ADMIN, entity.id(), localYearStart, localToday))
                .thenReturn(availableReport(entity, localYearStart, localToday));

        String page = mockMvc.perform(get("/reporting/cash-conversion-cycle")
                        .session(session("admin", entity.id())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("2031-01-01"));
        assertTrue(page.contains("2031-12-31"));
        verify(reporting).cashConversionCycle(ADMIN, entity.id(), localYearStart, localToday);
    }

    /** Forbids viewer access to the page and both exports before querying Reporting. */
    @Test
    void forbidsNonAdministratorOnEveryRoute() throws Exception {
        MockHttpSession session = session("viewer", 1L);

        mockMvc.perform(get("/reporting/cash-conversion-cycle").session(session)).andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/cash-conversion-cycle.csv").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/cash-conversion-cycle/print").session(session))
                .andExpect(status().isForbidden());
    }

    private LegalEntity createEntity() {
        String code = "CCC-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Cash conversion web test", "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private static CashConversionCycleReport availableReport(LegalEntity entity, LocalDate startsOn, LocalDate endsOn) {
        long periodDays = ChronoUnit.DAYS.between(startsOn, endsOn) + 1;
        return new CashConversionCycleReport(entity, startsOn, endsOn, periodDays,
                metric("40.00", "80.00", "60.00", "720.00", "2.50"),
                metric("60.00", "180.00", "120.00", "400.00", "9.00"),
                metric("20.00", "40.00", "30.00", "300.00", "3.00"),
                new CashConversionCycleValue(CashConversionStatus.AVAILABLE, new BigDecimal("8.50"), null),
                "Uses current mappings in entity functional currency.");
    }

    private static CashConversionCycleReport unavailableDioReport(LegalEntity entity) {
        CashConversionMetric dio = new CashConversionMetric(new BigDecimal("60.00"), new BigDecimal("180.00"),
                new BigDecimal("120.00"), BigDecimal.ZERO, null, CashConversionStatus.UNAVAILABLE,
                "Mapped COGS flow is zero; DIO is unavailable.");
        return new CashConversionCycleReport(entity, START, END, 30,
                metric("40.00", "80.00", "60.00", "720.00", "2.50"), dio,
                metric("20.00", "40.00", "30.00", "300.00", "3.00"),
                new CashConversionCycleValue(CashConversionStatus.UNAVAILABLE, null,
                        "CCC is unavailable because DIO: Mapped COGS flow is zero; DIO is unavailable."),
                "Uses current mappings in entity functional currency.");
    }

    private static CashConversionMetric metric(String opening, String closing, String average,
            String flow, String days) {
        return new CashConversionMetric(new BigDecimal(opening), new BigDecimal(closing), new BigDecimal(average),
                new BigDecimal(flow), new BigDecimal(days), CashConversionStatus.AVAILABLE, null);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class WebTestConfiguration {
        @Bean
        @Primary
        ReportingService cashConversionCycleWebTestReportingService() {
            return mock(ReportingService.class);
        }
    }
}