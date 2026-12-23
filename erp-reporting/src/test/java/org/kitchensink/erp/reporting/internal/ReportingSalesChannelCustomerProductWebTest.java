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
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReport;
import org.kitchensink.erp.reporting.api.SalesChannelCustomerProductReportRequest;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeGroup;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeMetrics;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeReport;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeStatus;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceCurrencyTotal;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceDimension;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceGroup;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceMetrics;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceReport;
import org.kitchensink.erp.reporting.api.SalesPostedInvoiceStatus;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnDimension;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnGroup;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnReport;
import org.kitchensink.erp.reporting.api.SalesReceivedReturnStatus;
import org.kitchensink.erp.reporting.api.SalesReportRatio;
import org.kitchensink.erp.reporting.api.SalesOrderIntakeDimension;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Verifies the administrator-only Sales report page, print view and formula-safe CSV. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_sales_report_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(ReportingSalesChannelCustomerProductWebTest.SalesReportWebTestConfiguration.class)
class ReportingSalesChannelCustomerProductWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate STARTS_ON = LocalDate.of(2032, 5, 1);
    private static final LocalDate ENDS_ON = LocalDate.of(2032, 5, 31);
    private static final Instant REPORT_GENERATED_AT = Instant.parse("2032-06-01T12:00:00Z");
    private static final Instant REQUEST_GENERATED_AT = Instant.parse("2032-05-31T12:00:00Z");
    private static final ZoneId ENTITY_ZONE = ZoneId.of("Pacific/Kiritimati");
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;
    @Autowired @Qualifier("reportingTestClock") private ReportingTestClock reportingClock;

    @BeforeEach
    void resetReportServiceAndClock() {
        reset(reporting);
        reportingClock.setInstant(REPORT_GENERATED_AT);
    }

    @Test
    void rendersSameAggregateResultAndCarriesSnapshotTokensAcrossRepresentations() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        SalesChannelCustomerProductReport report = calculatedReport(entity, STARTS_ON, ENDS_ON);
        when(reporting.salesChannelCustomerProductReport(eq(ADMIN), eq(entity.id()), any())).thenReturn(report);
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(reportRequest("/reporting/sales-channel-customer-product").session(session))
                .andExpect(status().isOk()).andExpect(view().name("reporting/sales-channel-customer-product"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(reportRequest("/reporting/sales-channel-customer-product.csv").session(session))
                .andExpect(status().isOk()).andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(reportRequest("/reporting/sales-channel-customer-product/print").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/sales-channel-customer-product-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("Posted invoiced Sales · primary financial basis"));
        assertTrue(page.contains("operational, before tax"));
        assertTrue(page.contains("180.00"));
        assertTrue(page.contains("140.00"));
        assertTrue(page.contains("1.00"));
        assertTrue(page.contains("100.00%"));
        assertTrue(page.contains("Sales order cohort watermark"));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertTrue(page.contains("cohortSnapshotToken=cohort-snapshot"));
        assertTrue(page.contains("adjustmentSnapshotToken=adjustment-snapshot"));
        assertTrue(page.contains("receivedReturnSnapshotToken=return-snapshot"));

        assertTrue(csv.contains("recordType,entityId,entityCode,entityName,startsOn,endsOn,timeZone"));
        assertTrue(csv.contains("cohortSnapshotWatermark,adjustmentSnapshotWatermark"));
        assertTrue(csv.contains("fulfillmentHistoryHighWatermark,submittedLineCount"));
        assertTrue(csv.contains("POSTED_INVOICE_CURRENCY"));
        assertTrue(csv.contains("180.00"));
        assertTrue(csv.contains("140.00"));
        assertTrue(csv.contains("1.00"));
        assertTrue(csv.contains("\"'=SUM(1,1)\""));
        assertTrue(csv.contains("\"<script>alert(1)</script>\""));
        for (String record : csv.split("\\r\\n")) {
            assertEquals(45, csvColumnCount(record));
        }

        assertTrue(print.contains("Posted invoiced Sales · primary financial basis"));
        assertTrue(print.contains("Sales adjustment watermark"));
        assertTrue(print.contains("180.00"));
        assertTrue(print.contains("140.00"));
        assertTrue(print.contains("1.00"));
        assertTrue(print.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(print.contains("<script>alert(1)</script>"));

        ArgumentCaptor<SalesChannelCustomerProductReportRequest> requestCaptor =
                ArgumentCaptor.forClass(SalesChannelCustomerProductReportRequest.class);
        verify(reporting, times(3)).salesChannelCustomerProductReport(eq(ADMIN), eq(entity.id()),
                requestCaptor.capture());
        for (SalesChannelCustomerProductReportRequest request : requestCaptor.getAllValues()) {
            assertEquals(STARTS_ON, request.startsOn());
            assertEquals(ENDS_ON, request.endsOn());
            assertEquals(0, request.page());
            assertEquals(25, request.size());
            assertEquals(REQUEST_GENERATED_AT, request.generatedAt());
            assertEquals("prior-cohort", request.cohortSnapshotToken());
            assertEquals("prior-adjustments", request.adjustmentSnapshotToken());
            assertEquals("prior-returns", request.receivedReturnSnapshotToken());
        }
    }

    @Test
    void defaultsToEntityLocalYearToDateAndRendersNoActivityAndUnavailableStates() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        Instant localDateBoundary = Instant.parse("2032-01-01T12:30:00Z");
        reportingClock.setInstant(localDateBoundary);
        when(reporting.salesChannelCustomerProductReport(eq(ADMIN), eq(entity.id()), any()))
                .thenAnswer(invocation -> {
                    SalesChannelCustomerProductReportRequest request = invocation.getArgument(2);
                    return unavailableReport(entity, request.startsOn(), request.endsOn());
                });
        MockHttpSession session = session("admin", entity.id());

        String page = mockMvc.perform(get("/reporting/sales-channel-customer-product").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/sales-channel-customer-product.csv").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/sales-channel-customer-product/print").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("value=\"2032-01-01\""));
        assertTrue(page.contains("value=\"2032-01-02\""));
        assertTrue(page.contains("NO_ACTIVITY"));
        assertTrue(page.contains("UNAVAILABLE"));
        assertTrue(page.contains("Receivables evidence incomplete"));
        assertFalse(page.contains("0 distinct receipts"));
        assertFalse(page.contains("140.00"));
        assertTrue(csv.contains("NO_ACTIVITY"));
        assertTrue(csv.contains("UNAVAILABLE"));
        assertTrue(csv.contains("Fulfillment evidence incomplete"));
        assertFalse(csv.contains("140.00"));
        assertTrue(print.contains("No submitted orders or adjustment events match this period."));
        assertTrue(print.contains("Receivables evidence incomplete"));
        assertFalse(print.contains("0 distinct receipts"));

        ArgumentCaptor<SalesChannelCustomerProductReportRequest> requestCaptor =
                ArgumentCaptor.forClass(SalesChannelCustomerProductReportRequest.class);
        verify(reporting, times(3)).salesChannelCustomerProductReport(eq(ADMIN), eq(entity.id()),
                requestCaptor.capture());
        for (SalesChannelCustomerProductReportRequest request : requestCaptor.getAllValues()) {
            assertEquals(LocalDate.of(2032, 1, 1), request.startsOn());
            assertEquals(LocalDate.of(2032, 1, 2), request.endsOn());
        }
    }

    @Test
    void nextPageLinkPreservesInclusiveDatesAndSourceSnapshotTokens() throws Exception {
        LegalEntity entity = createEntity();
        platform.setEntityTimeZone(ADMIN, entity.id(), ENTITY_ZONE.getId());
        when(reporting.salesChannelCustomerProductReport(eq(ADMIN), eq(entity.id()), any()))
                .thenReturn(pagedReport(entity));

        String page = mockMvc.perform(get("/reporting/sales-channel-customer-product").session(session("admin", entity.id()))
                        .param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertTrue(page.contains(">Next page</a>"));
        assertTrue(page.contains("page=1"));
        assertTrue(page.contains("startsOn=" + STARTS_ON));
        assertTrue(page.contains("endsOn=" + ENDS_ON));
        assertTrue(page.contains("cohortSnapshotToken=cohort-snapshot"));
        assertTrue(page.contains("adjustmentSnapshotToken=adjustment-snapshot"));
        assertTrue(page.contains("receivedReturnSnapshotToken=return-snapshot"));
    }

    @Test
    void deniesNonAdministratorsOnEveryRepresentation() throws Exception {
        MockHttpSession session = session("viewer", 1L);
        for (String path : List.of("/reporting/sales-channel-customer-product",
                "/reporting/sales-channel-customer-product.csv",
                "/reporting/sales-channel-customer-product/print")) {
            mockMvc.perform(get(path).session(session)).andExpect(status().isForbidden());
        }
        verifyNoInteractions(reporting);
    }

    private LegalEntity createEntity() {
        String code = "REPORT-SALES-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Sales report " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private static SalesChannelCustomerProductReport calculatedReport(LegalEntity entity, LocalDate startsOn,
            LocalDate endsOn) {
        SalesOrderIntakeMetrics intakeMetrics = new SalesOrderIntakeMetrics(2, 3, new BigDecimal("180.00"),
                1, new BigDecimal("-10.00"), 1, new BigDecimal("-30.00"), 0, BigDecimal.ZERO);
        var intakeTotal = new SalesOrderIntakeCurrencyTotal("EUR", 0, intakeMetrics);
        var intakeGroup = new SalesOrderIntakeGroup(SalesOrderIntakeDimension.CHANNEL,
                "STOREFRONT_CHECKOUT", "STOREFRONT_CHECKOUT", "=SUM(1,1)", "EUR", intakeMetrics,
                SalesReportRatio.calculated(new BigDecimal("100.00")));
        var orderIntake = new SalesOrderIntakeReport(SalesOrderIntakeStatus.CALCULATED, 2, 0,
                List.of(intakeTotal), 1, 0, 25, false, List.of(intakeGroup), 1, "cohort-snapshot", 2,
                "adjustment-snapshot");

        var postedMetrics = new SalesPostedInvoiceMetrics(new BigDecimal("180.00"), new BigDecimal("50.00"),
                new BigDecimal("10.00"), BigDecimal.ZERO, new BigDecimal("140.00"));
        var postedTotal = new SalesPostedInvoiceCurrencyTotal("EUR", 2, postedMetrics);
        var postedGroup = new SalesPostedInvoiceGroup(SalesPostedInvoiceDimension.CHANNEL, "DIRECT", "DIRECT",
                "Direct", "EUR", postedMetrics, SalesReportRatio.calculated(new BigDecimal("100.00")));
        var postedInvoices = new SalesPostedInvoiceReport(SalesPostedInvoiceStatus.CALCULATED,
                List.of(postedTotal), 1, 0, 25, false, List.of(postedGroup), REPORT_GENERATED_AT, "");

        var returnGroup = new SalesReceivedReturnGroup(SalesReceivedReturnDimension.CUSTOMER, "1", "C-01",
                "<script>alert(1)</script>", "EA", 1, new BigDecimal("1.00"));
        var returns = new SalesReceivedReturnReport(SalesReceivedReturnStatus.CALCULATED, 1, 1, 0, 25, false,
                List.of(returnGroup), REPORT_GENERATED_AT, 1, 1, "return-snapshot", "");
        return new SalesChannelCustomerProductReport(entity.id(), entity.code(), entity.name(), startsOn, endsOn,
                ENTITY_ZONE, REPORT_GENERATED_AT, List.of(orderIntake, postedInvoices, returns));
    }

    private static SalesChannelCustomerProductReport unavailableReport(LegalEntity entity, LocalDate startsOn,
            LocalDate endsOn) {
        var orderIntake = new SalesOrderIntakeReport(SalesOrderIntakeStatus.NO_ACTIVITY, 0, 0, List.of(), 0,
                0, 25, false, List.of(), 0, "empty-cohort", 0, "empty-adjustments");
        var postedInvoices = new SalesPostedInvoiceReport(SalesPostedInvoiceStatus.UNAVAILABLE, List.of(), 0,
                0, 25, false, List.of(), null, "Receivables evidence incomplete.");
        var returns = new SalesReceivedReturnReport(SalesReceivedReturnStatus.UNAVAILABLE, 0, 0, 0, 25, false,
                List.of(), null, -1, -1, null, "Fulfillment evidence incomplete.");
        return new SalesChannelCustomerProductReport(entity.id(), entity.code(), entity.name(), startsOn, endsOn,
                ENTITY_ZONE, REPORT_GENERATED_AT, List.of(orderIntake, postedInvoices, returns));
    }

    private static SalesChannelCustomerProductReport pagedReport(LegalEntity entity) {
        SalesOrderIntakeMetrics orderTotals = new SalesOrderIntakeMetrics(26, 26, new BigDecimal("260.00"),
                0, BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO);
        SalesOrderIntakeMetrics orderGroupMetrics = new SalesOrderIntakeMetrics(1, 1, new BigDecimal("10.00"),
                0, BigDecimal.ZERO, 0, BigDecimal.ZERO, 0, BigDecimal.ZERO);
        List<SalesOrderIntakeGroup> intakeGroups = IntStream.range(0, 25).mapToObj(index ->
                new SalesOrderIntakeGroup(SalesOrderIntakeDimension.CUSTOMER, "customer-" + index,
                        "C-" + index, "Customer " + index, "EUR", orderGroupMetrics,
                        SalesReportRatio.calculated(new BigDecimal("3.85")))).toList();
        var intake = new SalesOrderIntakeReport(SalesOrderIntakeStatus.CALCULATED, 26, 0,
                List.of(new SalesOrderIntakeCurrencyTotal("EUR", 0, orderTotals)), 26, 0, 25, true,
                intakeGroups, 1, "cohort-snapshot", 2, "adjustment-snapshot");

        var invoiceTotals = new SalesPostedInvoiceMetrics(new BigDecimal("260.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("260.00"));
        var invoiceGroupMetrics = new SalesPostedInvoiceMetrics(new BigDecimal("10.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.00"));
        List<SalesPostedInvoiceGroup> invoiceGroups = IntStream.range(0, 25).mapToObj(index ->
                new SalesPostedInvoiceGroup(SalesPostedInvoiceDimension.CUSTOMER, "customer-" + index,
                        "C-" + index, "Customer " + index, "EUR", invoiceGroupMetrics,
                        SalesReportRatio.calculated(new BigDecimal("3.85")))).toList();
        var invoices = new SalesPostedInvoiceReport(SalesPostedInvoiceStatus.CALCULATED,
                List.of(new SalesPostedInvoiceCurrencyTotal("EUR", 26, invoiceTotals)), 26, 0, 25, true,
                invoiceGroups, REPORT_GENERATED_AT, "");

        List<SalesReceivedReturnGroup> returnGroups = IntStream.range(0, 25).mapToObj(index ->
                new SalesReceivedReturnGroup(SalesReceivedReturnDimension.CUSTOMER, "customer-" + index,
                        "C-" + index, "Customer " + index, "EA", 1, BigDecimal.ONE)).toList();
        var returns = new SalesReceivedReturnReport(SalesReceivedReturnStatus.CALCULATED, 26, 26, 0, 25,
                true, returnGroups, REPORT_GENERATED_AT, 26, 26, "return-snapshot", "");
        return new SalesChannelCustomerProductReport(entity.id(), entity.code(), entity.name(), STARTS_ON,
                ENDS_ON, ENTITY_ZONE, REPORT_GENERATED_AT, List.of(intake, invoices, returns));
    }

    private static MockHttpServletRequestBuilder reportRequest(String path) {
        return get(path).param("startsOn", STARTS_ON.toString()).param("endsOn", ENDS_ON.toString())
                .param("page", "0").param("generatedAt", REQUEST_GENERATED_AT.toString())
                .param("cohortSnapshotToken", "prior-cohort")
                .param("adjustmentSnapshotToken", "prior-adjustments")
                .param("receivedReturnSnapshotToken", "prior-returns");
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
    static class SalesReportWebTestConfiguration {
        @Bean
        @Primary
        ReportingService salesReportWebTestService() {
            return mock(ReportingService.class);
        }
    }
}