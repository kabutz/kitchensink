// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.RecurringRevenueBilling;
import org.kitchensink.erp.reporting.api.RecurringRevenueMrr;
import org.kitchensink.erp.reporting.api.RecurringRevenueReport;
import org.kitchensink.erp.reporting.api.RecurringRevenueReportRequest;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.annotation.DirtiesContext;

/** Verifies the recurring-revenue page, print view and formula-safe CSV from one report result. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_recurring_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(ReportingRecurringRevenueWebTest.RecurringRevenueWebTestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ReportingRecurringRevenueWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate MRR_AS_OF = LocalDate.of(2032, 5, 30);
    private static final LocalDate BILLING_FROM = LocalDate.of(2032, 5, 1);
    private static final LocalDate BILLING_THROUGH = LocalDate.of(2032, 5, 31);
    private static final Instant BILLING_AS_OF = Instant.parse("2032-05-31T12:00:00Z");
    private static final Instant GENERATED_AT = Instant.parse("2032-06-01T12:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Pacific/Kiritimati");
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;
    @Autowired @Qualifier("reportingTestClock") private ReportingTestClock reportingClock;

    @BeforeEach
    void resetReportServiceAndClock() {
        reset(reporting);
        reportingClock.setInstant(GENERATED_AT);
    }

    /** Keeps one immutable billing cutoff and aggregate payload across all three representations. */
    @Test
    void rendersTheAggregateAcrossPageCsvAndPrint() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        RecurringRevenueReport report = calculatedReport(entity);
        when(reporting.recurringRevenueReport(eq(ADMIN), eq(entity.id()), any())).thenReturn(report);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(reportRequest("/reporting/recurring-revenue").session(session))
                .andExpect(status().isOk()).andExpect(view().name("reporting/recurring-revenue"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(reportRequest("/reporting/recurring-revenue.csv").session(session))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(reportRequest("/reporting/recurring-revenue/print").session(session))
                .andExpect(status().isOk()).andExpect(view().name("reporting/recurring-revenue-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Contracted monthly run-rate"));
        assertTrue(page.contains("Posted Subscription billings"));
        assertTrue(page.contains("40.00"));
        assertTrue(page.contains("34.00"));
        assertTrue(page.contains("Workflow outcomes and Receivables adjustments included through"));
        assertTrue(page.contains("Service-period span in included Workflow billing previews"));
        assertTrue(page.contains("billingAsOf=2032-05-31"));
        assertTrue(page.contains("=SUM(1,1)"));

        assertTrue(csv.contains("recordType,entityId,entityCode,entityName,currency,mrrAsOfDate"));
        assertTrue(csv.contains("netBillingsNetAmount,netBillingsTaxAmount,netBillingsGrossAmount"));
        assertTrue(csv.contains("servicePeriodStart,servicePeriodEnd"));
        assertTrue(csv.contains("\"'=SUM(1,1)\""));
        assertTrue(csv.contains("40.00"));
        assertTrue(csv.contains("34.00"));
        String[] csvRecords = csv.split("\\r\\n");
        assertEquals(2, csvRecords.length);
        assertEquals(35, csvColumnCount(csvRecords[0]));
        assertEquals(35, csvColumnCount(csvRecords[1]));

        assertTrue(print.contains("Contracted run-rate"));
        assertTrue(print.contains("Posted Subscription billings"));
        assertTrue(print.contains("Service-period span in included Workflow billing previews"));
        assertTrue(print.contains("40.00"));
        assertTrue(print.contains("34.00"));
        assertTrue(print.contains("adjustment journals have since been reversed"));
        assertFalse(print.contains("<script>"));

        var captor = org.mockito.ArgumentCaptor.forClass(RecurringRevenueReportRequest.class);
        verify(reporting, times(3)).recurringRevenueReport(eq(ADMIN), eq(entity.id()), captor.capture());
        for (RecurringRevenueReportRequest request : captor.getAllValues()) {
            assertEquals(MRR_AS_OF, request.mrrAsOfDate());
            assertEquals(BILLING_FROM, request.billingFromDate());
            assertEquals(BILLING_THROUGH, request.billingThroughDate());
            assertEquals(BILLING_AS_OF, request.billingAsOf());
        }
    }

    /** Requires administrator access before any report route delegates to the Reporting service. */
    @Test
    void deniesViewerOnPageCsvAndPrint() throws Exception {
        LegalEntity entity = createEntity();
        MockHttpSession session = session("viewer", entity.id());
        mockMvc.perform(get("/reporting/recurring-revenue").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/recurring-revenue.csv").session(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reporting/recurring-revenue/print").session(session))
                .andExpect(status().isForbidden());
    }

    private LegalEntity createEntity() {
        String code = "RPT-RECUR-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "=SUM(1,1)", "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private static RecurringRevenueReport calculatedReport(LegalEntity entity) {
        var mrr = new RecurringRevenueMrr("EUR", 2, new BigDecimal("40.00"), new BigDecimal("480.00"),
                new BigDecimal("20.00"), RecurringRevenueMrr.AverageStatus.CALCULATED);
        var billings = new RecurringRevenueBilling("EUR", 1, new BigDecimal("40.00"), new BigDecimal("8.00"),
                new BigDecimal("48.00"), 1, BILLING_FROM, BILLING_THROUGH, 1,
                new BigDecimal("10.00"), new BigDecimal("2.00"),
                new BigDecimal("12.00"), 1, new BigDecimal("4.00"), new BigDecimal("0.80"),
                new BigDecimal("4.80"), new BigDecimal("34.00"), new BigDecimal("6.80"),
                new BigDecimal("40.80"), 1);
        return new RecurringRevenueReport(entity, ENTITY_ZONE, MRR_AS_OF, BILLING_FROM, BILLING_THROUGH,
                BILLING_AS_OF, GENERATED_AT, mrr, billings, "Contract run-rate; posted document-date subledger.");
    }

    private static MockHttpServletRequestBuilder reportRequest(String path) {
        return get(path).param("mrrAsOfDate", MRR_AS_OF.toString())
                .param("billingFromDate", BILLING_FROM.toString())
                .param("billingThroughDate", BILLING_THROUGH.toString())
                .param("billingAsOf", BILLING_AS_OF.toString());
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
        assertFalse(quoted);
        return columns;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RecurringRevenueWebTestConfiguration {
        @Bean
        @Primary
        ReportingService recurringRevenueWebTestService() {
            return mock(ReportingService.class);
        }
    }
}