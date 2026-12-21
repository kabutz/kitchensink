// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryCategoryValue;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.procurement.api.ProcurementService;
import org.kitchensink.erp.procurement.api.PurchaseOrderLineRequest;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.risk.api.RiskService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.service.api.ServiceTicketService;
import org.kitchensink.erp.service.api.ServiceTicketState;
import org.kitchensink.erp.service.api.ServiceTicketStateCount;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies dashboard metrics using entity-scoped public APIs and source-backed test data. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:dashboard_metrics_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class DashboardMetricsWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate AS_OF = LocalDate.of(2031, 2, 3);
    private static final LocalDate FISCAL_YEAR_START = LocalDate.of(2030, 7, 1);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    PlatformService platform;

    @Autowired
    AccountingService accounting;

    @Autowired
    CatalogService catalog;

    @Autowired
    CrmService crm;

    @Autowired
    PricingService pricing;

    @Autowired
    SalesService sales;

    @Autowired
    ReceivablesService receivables;

    @Autowired
    InventoryService inventory;

    @MockitoSpyBean
    ProcurementService procurement;

    @MockitoSpyBean
    RiskService risk;

    @MockitoBean
    ServiceTicketService serviceTickets;

    @BeforeEach
    void returnZeroServiceTicketCounts() {
        when(serviceTickets.ticketCountsByState(any(Actor.class), anyLong())).thenReturn(
                List.of(ServiceTicketState.values()).stream()
                        .map(state -> new ServiceTicketStateCount(state, 0))
                        .toList());
    }

    @Test
    void rendersOnlyAvailableMetricsAndCountsOpenOrders() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        Ledger ledger = createLedger(entity);
        post(entity, ledger, "DASHBOARD-PRIOR-" + entity.id(), AS_OF.minusYears(1), "60.00");
        post(entity, ledger, "DASHBOARD-CURRENT-" + entity.id(), AS_OF, "100.00");
        SalesSetup salesSetup = createSalesOrders(entity);
        createOverdueReceivable(entity, salesSetup);
        var agingBuckets = receivables.aging(ADMIN, entity.id(), AS_OF);
        BigDecimal agingTotal = agingBuckets.stream().map(bucket -> bucket.amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal overdueTotal = agingBuckets.stream().filter(bucket -> bucket.code() != AgingBucketCode.CURRENT)
                .map(bucket -> bucket.amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(new BigDecimal("119.00"), agingTotal);
        assertEquals(new BigDecimal("119.00"), overdueTotal);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());
        int auditEventsBeforeDashboard = platform.audit(ADMIN).size();
        String html = mockMvc.perform(get("/dashboard").session(session)
                        .param("startsOn", AS_OF.toString())
                        .param("endsOn", AS_OF.toString())
                        .param("asOf", AS_OF.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(kpiCard(html, "Revenue YTD").contains("EUR 200.00"));
        assertTrue(kpiCard(html, "Revenue YTD").contains("+EUR 140.00"));
        assertTrue(kpiCard(html, "Revenue YTD").contains("vs prior year (EUR 60.00)"));
        assertTrue(kpiCard(html, "Open Orders").contains(">2</p>"));
        assertTrue(kpiCard(html, "Open Orders").contains("Includes orders on credit hold"));
        assertTrue(kpiCard(html, "Inventory Value").contains("EUR 0.00"));
        String inventoryChart = chartFigure(html, "dashboard-inventory-categories");
        assertTrue(inventoryChart.contains("No category values are available."));
        assertTrue(inventoryChart.contains("Not applicable"));
        assertFalse(inventoryChart.contains("100.0%"));
        assertFalse(inventoryChart.contains("<svg"));
        assertTrue(kpiCard(html, "Aging Receivables").contains("EUR 119.00"));
        assertTrue(kpiCard(html, "Aging Receivables").contains("overdue EUR 119.00"));
        assertTrue(kpiCard(html, "Aging Receivables").contains("ks-kpi-red"));
        assertTrue(kpiCard(html, "Aging Receivables")
                .contains("href=\"/receivables/aging?asOf=" + AS_OF + "\""));
        assertTrue(kpiCard(html, "Service Tickets").contains(">0</p>"));
        assertTrue(kpiCard(html, "Service Tickets").contains("href=\"/service/tickets\""));
        assertFalse(kpiCard(html, "Service Tickets").contains("ks-kpi-note"));
        assertTrue(html.contains("View exact aging values"));
        assertTrue(html.contains("31–60 days overdue"));
        assertTrue(html.contains("<td class=\"ks-chart-number\">EUR 119.00</td>"));
        assertTrue(html.contains("<th scope=\"row\">Total</th><td class=\"ks-chart-number\">EUR 119.00</td>"));
        assertTrue(html.contains("Current open balances; the selected date sets bucket boundaries"));
        String purchasePipelineCard = kpiCard(html, "Purchase Pipeline");
        assertTrue(purchasePipelineCard.contains(">0</p>"));
        assertTrue(purchasePipelineCard.contains("Net of tax per PO currency; excludes SUBMITTED"));
        assertTrue(purchasePipelineCard.contains("href=\"/procurement/orders\""));
        assertFalse(html.contains("Not yet reported:</strong> <span>Purchase Pipeline"));
        assertFalse(html.contains("Not available to this persona"));
        assertFalse(html.contains("Browse Online Store"));
        assertTrue(html.contains("Balance check"));
        assertEquals(auditEventsBeforeDashboard, platform.audit(ADMIN).size());

        String detailHtml = mockMvc.perform(get("/receivables/aging").session(session)
                        .param("asOf", AS_OF.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(detailHtml.contains("DAYS_31_60"));
        assertTrue(detailHtml.contains("119.00"));
    }

    @Test
    void rendersPurchasePipelinePerCurrencyAndExcludesSubmittedOrdersForSelectedEntity() throws Exception {
        LegalEntity entity = createEntity();
        LegalEntity otherEntity = createEntity();
        PipelineSetup setup = createPipelineSetup(entity);
        PipelineSetup otherSetup = createPipelineSetup(otherEntity);
        pricing.setFxRate(ADMIN, entity.id(), "USD", "EUR", AS_OF, new BigDecimal("0.90000000"));

        long eurOrder = createPurchasePipelineOrder(entity, setup, "DASH-PIPE-EUR", "EUR", "2", "10.00");
        procurement.submitPurchaseOrder(ADMIN, entity.id(), eurOrder);
        procurement.approvePurchaseOrder(setup.approver(), entity.id(), eurOrder, "Dashboard pipeline fixture");

        long usdOrder = createPurchasePipelineOrder(entity, setup, "DASH-PIPE-USD", "USD", "3", "5.50");
        procurement.submitPurchaseOrder(ADMIN, entity.id(), usdOrder);
        procurement.approvePurchaseOrder(setup.approver(), entity.id(), usdOrder, "Dashboard pipeline fixture");
        procurement.acknowledgePurchaseOrder(ADMIN, entity.id(), usdOrder, "DASH-PIPE-ACK", AS_OF);

        long submittedOrder = createPurchasePipelineOrder(entity, setup, "DASH-PIPE-SUBMITTED", "EUR", "10", "100.00");
        procurement.submitPurchaseOrder(ADMIN, entity.id(), submittedOrder);

        long otherEntityOrder = createPurchasePipelineOrder(otherEntity, otherSetup, "DASH-PIPE-OTHER", "EUR",
                "7", "13.00");
        procurement.submitPurchaseOrder(ADMIN, otherEntity.id(), otherEntityOrder);
        procurement.approvePurchaseOrder(otherSetup.approver(), otherEntity.id(), otherEntityOrder,
                "Dashboard pipeline fixture");

        int auditEventsBeforeDashboard = platform.audit(ADMIN).size();
        String html = dashboardHtml(dashboardSession(entity), null);
        String card = kpiCard(html, "Purchase Pipeline");

        assertTrue(card.contains("EUR 20.00 · USD 16.50"));
        assertTrue(card.contains("Net of tax per PO currency; excludes SUBMITTED"));
        assertTrue(card.contains("href=\"/procurement/orders\""));
        assertFalse(card.contains("EUR 36.50"));
        assertFalse(card.contains("1020.00"));
        assertFalse(card.contains("111.00"));
        assertFalse(card.contains("ks-kpi-trend"));
        assertEquals("SUBMITTED", procurement.purchaseOrder(ADMIN, entity.id(), submittedOrder).status());
        assertEquals(auditEventsBeforeDashboard, platform.audit(ADMIN).size());
    }

    @Test
    void reportsPurchasePipelineAsUnavailableWhenSourceRejectsPersona() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        doThrow(new SecurityException("forbidden")).when(procurement).purchasePipeline(ADMIN, entity.id());

        String html = dashboardHtml(dashboardSession(entity), null);

        assertFalse(html.contains("<h3>Purchase Pipeline</h3>"));
        assertTrue(html.contains("Not available to this persona"));
        assertTrue(html.contains("<span>Purchase Pipeline</span>"));
    }

    @Test
    void rendersRiskAlertsWithTrueZeroCountsAndIncidentListLink() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        MockHttpSession session = dashboardSession(entity);

        String html = dashboardHtml(session, null);
        String card = kpiCard(html, "Risk Alerts");

        assertTrue(card.contains(">0</p>"));
        assertTrue(card.contains("LOW: 0 · MEDIUM: 0 · HIGH: 0 · CRITICAL: 0"));
        assertTrue(card.contains("href=\"/risk/incidents\""));
        assertFalse(html.contains("<span>Purchase Pipeline, Risk Alerts</span>"));
    }

    @Test
    void countsOnlyOpenRiskIncidentsInSelectedEntityBySeverityBand() throws Exception {
        LegalEntity entity = createEntity();
        LegalEntity otherEntity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard low incident", "Low severity fixture", 29, AS_OF);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard medium incident one", "Medium fixture", 30, AS_OF);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard medium incident two", "Medium fixture", 59, AS_OF);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard high incident one", "High fixture", 60, AS_OF);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard high incident two", "High fixture", 79, AS_OF);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard critical incident one", "Critical fixture", 80, AS_OF);
        risk.createIncident(ADMIN, entity.id(), null, "Dashboard critical incident two", "Critical fixture", 100,
                AS_OF);
        long closedIncident = risk.createIncident(ADMIN, entity.id(), null, "Dashboard closed incident",
                "Closed fixture", 100, AS_OF);
        risk.closeIncident(ADMIN, entity.id(), closedIncident);
        risk.createIncident(ADMIN, otherEntity.id(), null, "Other entity incident", "Isolation fixture", 100, AS_OF);
        MockHttpSession session = dashboardSession(entity);

        String html = dashboardHtml(session, null);
        String card = kpiCard(html, "Risk Alerts");

        assertTrue(card.contains(">7</p>"));
        assertTrue(card.contains("LOW: 1 · MEDIUM: 2 · HIGH: 2 · CRITICAL: 2"));
        assertTrue(card.contains("href=\"/risk/incidents\""));
    }

    @Test
    void reportsRiskAlertsAsUnavailableWhenSourceRejectsPersona() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        doThrow(new SecurityException("forbidden"))
                .when(risk).openIncidentCountsBySeverity(ADMIN, entity.id());
        MockHttpSession session = dashboardSession(entity);

        String html = dashboardHtml(session, null);

        assertFalse(html.contains("<h3>Risk Alerts</h3>"));
        assertTrue(html.contains("Not available to this persona"));
        assertTrue(html.contains("<span>Risk Alerts</span>"));
        assertFalse(html.contains("<span>Purchase Pipeline, Risk Alerts</span>"));
    }

    @Test
    void rendersServiceTicketsAsEntityScopedSumOfOnlyNonterminalStates() throws Exception {
        LegalEntity entity = createEntity();
        LegalEntity otherEntity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        when(serviceTickets.ticketCountsByState(ADMIN, entity.id())).thenReturn(List.of(
                new ServiceTicketStateCount(ServiceTicketState.OPEN, 2),
                new ServiceTicketStateCount(ServiceTicketState.IN_PROGRESS, 3),
                new ServiceTicketStateCount(ServiceTicketState.WAITING_FOR_PARTS, 5),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_NO_PARTS, 11),
                new ServiceTicketStateCount(ServiceTicketState.COMPLETED_WITH_PARTS, 13),
                new ServiceTicketStateCount(ServiceTicketState.CANCELLED, 17)));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());

        String html = dashboardHtml(session, null);
        String serviceTicketsCard = kpiCard(html, "Service Tickets");

        assertTrue(serviceTicketsCard.contains(">10</p>"));
        assertTrue(serviceTicketsCard.contains("href=\"/service/tickets\""));
        assertFalse(serviceTicketsCard.contains("ks-kpi-note"));
        verify(serviceTickets).ticketCountsByState(ADMIN, entity.id());
        verify(serviceTickets, never()).ticketCountsByState(ADMIN, otherEntity.id());
    }

    @Test
    void listsServiceTicketsAsUnavailableWhenSourceRejectsPersona() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        when(serviceTickets.ticketCountsByState(ADMIN, entity.id())).thenThrow(new SecurityException("forbidden"));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());

        String html = dashboardHtml(session, null);

        assertFalse(html.contains("<h3>Service Tickets</h3>"));
        assertTrue(html.contains("Not available to this persona"));
        assertTrue(html.contains("<span>Service Tickets</span>"));
        assertFalse(html.contains("Not yet reported:</strong> <span>Purchase Pipeline, Service Tickets"));
    }

    @Test
    void rendersAlignedSalesTrendForEachPeriodAndKeepsEntityAndLedgerFilters() throws Exception {
        LegalEntity entity = createEntity();
        LegalEntity otherEntity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        Ledger ledger = createLedger(entity);
        post(entity, ledger, "DASH-TREND-JAN-" + entity.id(), AS_OF.minusMonths(1), "50.00");
        post(entity, ledger, "DASH-TREND-FEB-" + entity.id(), AS_OF, "100.00");
        createSalesOrders(entity);

        platform.createFiscalYear(ADMIN, otherEntity.id(), "DASHBOARD-FY-" + otherEntity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, otherEntity.id(), "DASHBOARD-PERIOD-" + otherEntity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        Ledger otherLedger = createLedger(otherEntity);
        post(otherEntity, otherLedger, "DASH-TREND-OTHER-" + otherEntity.id(), AS_OF, "900.00");
        createSalesOrders(otherEntity);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());
        int auditEventsBeforeDashboard = platform.audit(ADMIN).size();

        String dailyHtml = dashboardHtml(session, null);
        String dailyTrend = trendFigure(dailyHtml);
        assertEquals(31, dailyTrend.split("</tr>", -1).length - 1);
        assertTrue(dailyTrend.contains("Revenue (EUR)"));
        assertTrue(dailyTrend.contains("Orders (orders)"));
        assertTrue(dailyTrend.contains("Feb 3, 2031"));
        assertTrue(dailyTrend.contains("EUR 100.00"));
        assertTrue(dailyTrend.contains("2 orders"));
        assertFalse(dailyTrend.contains("EUR 900.00"));
        assertTrue(dailyHtml.contains("name=\"startsOn\" value=\"" + FISCAL_YEAR_START + "\""));
        assertTrue(dailyHtml.contains("name=\"endsOn\" value=\"" + AS_OF + "\""));
        assertTrue(dailyHtml.contains("name=\"asOf\" value=\"" + AS_OF + "\""));
        assertTrue(kpiCard(dailyHtml, "Revenue YTD").contains("EUR 150.00"));

        String quarterTrend = trendFigure(dashboardHtml(session, "quarter"));
        assertTrue(quarterTrend.contains("Dec 31, 2030–Jan 6, 2031"));
        assertTrue(quarterTrend.contains("Jan 28–Feb 3, 2031"));
        assertTrue(quarterTrend.contains("EUR 50.00"));
        assertTrue(quarterTrend.contains("EUR 100.00"));
        assertTrue(quarterTrend.contains("2 orders"));
        assertEquals(14, quarterTrend.split("</tr>", -1).length - 1);

        String yearTrend = trendFigure(dashboardHtml(session, "12m"));
        assertTrue(yearTrend.contains("Mar 2030"));
        assertTrue(yearTrend.contains("Feb 2031"));
        assertTrue(yearTrend.contains("EUR 50.00"));
        assertTrue(yearTrend.contains("EUR 100.00"));
        assertEquals(13, yearTrend.split("</tr>", -1).length - 1);
        assertEquals(auditEventsBeforeDashboard, platform.audit(ADMIN).size());
    }

    @Test
    void rendersAuthorizedZeroSalesTrendAsRealData() throws Exception {
        LegalEntity entity = createEntity();
        LegalEntity foreignEntity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());

        String trend = trendFigure(dashboardHtml(session, "30d"));

        assertTrue(trend.contains("Revenue (EUR)"));
        assertTrue(trend.contains("Orders (orders)"));
        assertTrue(trend.contains("EUR 0.00"));
        assertTrue(trend.contains("0 orders"));
        assertFalse(trend.contains("No trend data is available."));
    }

    private String dashboardHtml(MockHttpSession session, String period) throws Exception {
        var request = get("/dashboard").session(session)
                .param("startsOn", FISCAL_YEAR_START.toString())
                .param("endsOn", AS_OF.toString())
                .param("asOf", AS_OF.toString());
        if (period != null) {
            request.param("salesTrendPeriod", period);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void rendersTopInventoryCategoriesAndReconcilesOtherWithSelectedEntity() throws Exception {
        LegalEntity entity = createEntity();
        LegalEntity foreignEntity = createEntity();
        platform.createFiscalYear(ADMIN, entity.id(), "DASHBOARD-FY-" + entity.id(), FISCAL_YEAR_START,
                LocalDate.of(2031, 6, 30));
        platform.createFiscalPeriod(ADMIN, entity.id(), "DASHBOARD-PERIOD-" + entity.id(),
                LocalDate.of(2029, 1, 1), LocalDate.of(2031, 12, 31));
        createLedger(entity);
        createInventoryStock(entity, "Category", List.of(new BigDecimal("40.00"), new BigDecimal("60.00"),
                new BigDecimal("100.00"), new BigDecimal("90.00"), new BigDecimal("50.00"),
                new BigDecimal("80.00"), new BigDecimal("70.00")));
        createInventoryStock(foreignEntity, "Foreign category", List.of(new BigDecimal("9999.00")));
        List<InventoryCategoryValue> exactValues = inventory.valuationByCategory(ADMIN, entity.id(), null);
        assertEquals(new BigDecimal("490.00"), exactValues.stream()
                .map(InventoryCategoryValue::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add));

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());
        String html = mockMvc.perform(get("/dashboard").session(session)
                        .param("startsOn", AS_OF.toString())
                        .param("endsOn", AS_OF.toString())
                        .param("asOf", AS_OF.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(kpiCard(html, "Inventory Value").contains("EUR 490.00"));
        String inventoryChart = chartFigure(html, "dashboard-inventory-categories");
        assertTrue(inventoryChart.contains("Category C") && inventoryChart.contains("Category D")
                && inventoryChart.contains("Category F") && inventoryChart.contains("Category G")
                && inventoryChart.contains("Category B"));
        assertFalse(inventoryChart.contains("Category A"));
        assertFalse(inventoryChart.contains("Category E"));
        assertFalse(inventoryChart.contains("Foreign category A"));
        assertTrue(inventoryChart.contains("<th scope=\"row\">Other</th>"));
        assertTrue(inventoryChart.contains("<td class=\"ks-chart-number\">EUR 90.00</td>"));
        assertTrue(inventoryChart.contains("<td class=\"ks-chart-number\">EUR 490.00</td>"));
        assertTrue(inventoryChart.contains("18.4%"));
        assertTrue(inventoryChart.contains("View exact category values"));
    }

    private LegalEntity createEntity() {
        String code = "DASHBOARD-METRICS-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Dashboard metrics " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private PipelineSetup createPipelineSetup(LegalEntity entity) {
        String suffix = Long.toString(entity.id());
        String unitCode = "DASH-PIPE-EA-" + suffix;
        long supplierId = crm.createAccount(ADMIN, entity.id(), "DASH-PIPE-SUP-" + suffix,
                "Dashboard pipeline supplier " + suffix, org.kitchensink.erp.crm.api.AccountType.ORGANIZATION,
                null, null, "DASH-PIPE-VENDOR-" + suffix);
        catalog.createFamily(ADMIN, entity.id(), "DASH-PIPE-FAM-" + suffix,
                "Dashboard pipeline family " + suffix);
        catalog.createCategory(ADMIN, entity.id(), "DASH-PIPE-CAT-" + suffix,
                "Dashboard pipeline category " + suffix, null);
        catalog.createUnit(ADMIN, entity.id(), unitCode, "Dashboard each " + suffix, "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entity.id(), "DASH-PIPE-SKU-" + suffix,
                "Dashboard pipeline item " + suffix, "DASH-PIPE-FAM-" + suffix,
                "DASH-PIPE-CAT-" + suffix, unitCode, TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entity.id(), skuId, CatalogLifecycle.ACTIVE);
        String approverId = "dashboard-pipeline-approver-" + suffix;
        platform.createLocalPersona(ADMIN, approverId, "Dashboard pipeline approver " + suffix, Actor.Role.ADMIN);
        procurement.configure(ADMIN, entity.id(), new BigDecimal("10000.00"), BigDecimal.ZERO);
        return new PipelineSetup(supplierId, skuId, unitCode, platform.localActor(approverId));
    }

    private long createPurchasePipelineOrder(LegalEntity entity, PipelineSetup setup, String reference,
            String currency, String quantity, String unitPrice) {
        return procurement.createPurchaseOrder(ADMIN, entity.id(), reference, setup.supplierId(), currency, AS_OF,
                List.of(new PurchaseOrderLineRequest(setup.skuId(), new BigDecimal(quantity), setup.unitCode(),
                        new BigDecimal(unitPrice), "Dashboard purchase pipeline fixture")));
    }

    private void createInventoryStock(LegalEntity entity, String categoryPrefix, List<BigDecimal> values) {
        String suffix = Long.toString(entity.id());
        String familyCode = "DASHFAM" + suffix;
        catalog.createUnit(ADMIN, entity.id(), "EA", "Each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entity.id(), familyCode, "Dashboard inventory family");
        List<StockItemRequest> lines = new ArrayList<>();
        for (int index = 0; index < values.size(); index++) {
            String categoryCode = "DASHCAT" + suffix + index;
            String categoryName = categoryPrefix + " " + (char) ('A' + index);
            catalog.createCategory(ADMIN, entity.id(), categoryCode, categoryName, null);
            long skuId = catalog.createProduct(ADMIN, entity.id(), "DASHSKU" + suffix + index,
                    categoryName + " item", familyCode, categoryCode, "EA", TrackingPolicy.BULK,
                    null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, entity.id(), skuId, CatalogLifecycle.ACTIVE);
            lines.add(new StockItemRequest(skuId, BigDecimal.ONE, "EA", values.get(index), null, null,
                    List.of(), "Dashboard category valuation"));
        }
        long warehouseId = inventory.createWarehouse(ADMIN, entity.id(), "DASHWH" + suffix,
                "Dashboard inventory warehouse", null);
        long binId = inventory.createBin(ADMIN, entity.id(), warehouseId, "MAIN", "Main bin");
        long receiptId = inventory.createReceipt(ADMIN, entity.id(), "DASHRCV" + suffix, binId, AS_OF,
                "Dashboard category valuation", lines);
        inventory.postReceipt(ADMIN, entity.id(), receiptId);
    }

    private Ledger createLedger(LegalEntity entity) {
        long receivablesAccount = accounting.createAccount(ADMIN, entity.id(), "1100", "Trade receivables",
                AccountType.ASSET, null);
        long revenueAccount = accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE,
                null);
        long outputTaxAccount = accounting.createAccount(ADMIN, entity.id(), "2200", "Output tax",
                AccountType.LIABILITY, null);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.ACCOUNTS_RECEIVABLE, receivablesAccount);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.REVENUE, revenueAccount);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.OUTPUT_VAT, outputTaxAccount);
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                revenueAccount);
    }

    private void post(LegalEntity entity, Ledger ledger, String reference, LocalDate date, String amount) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "DASHBOARD-METRICS", reference, date, reference,
                List.of(new JournalLineRequest(ledger.cash(), new BigDecimal(amount), BigDecimal.ZERO, null, reference),
                        new JournalLineRequest(ledger.revenue(), BigDecimal.ZERO, new BigDecimal(amount), null,
                                reference)));
    }

    private SalesSetup createSalesOrders(LegalEntity entity) {
        String suffix = Long.toString(entity.id());
        String categoryCode = "DASH-CAT-" + suffix;
        String taxCode = "DASH-TAX-" + suffix;
        long customerId = crm.createAccount(ADMIN, entity.id(), "DASH-CUST-" + suffix,
                "Dashboard customer " + suffix, org.kitchensink.erp.crm.api.AccountType.ORGANIZATION, null,
                "DASH-CUSTOMER-" + suffix, null);
        catalog.createFamily(ADMIN, entity.id(), "DASH-FAM-" + suffix, "Dashboard family " + suffix);
        catalog.createCategory(ADMIN, entity.id(), categoryCode, "Dashboard category " + suffix, null);
        catalog.createUnit(ADMIN, entity.id(), "EA", "Each", "COUNT", BigDecimal.ONE);
        long skuId = catalog.createProduct(ADMIN, entity.id(), "DASH-SKU-" + suffix,
                "Dashboard item " + suffix, "DASH-FAM-" + suffix, categoryCode, "EA", TrackingPolicy.BULK,
                null, null, null, null, null, Map.of());
        catalog.changeLifecycle(ADMIN, entity.id(), skuId, CatalogLifecycle.ACTIVE);
        pricing.createTaxCategory(ADMIN, entity.id(), taxCode, "Dashboard tax " + suffix);
        pricing.createTaxRule(ADMIN, entity.id(), taxCode, new BigDecimal("19.0000"), false,
                LocalDate.of(2030, 1, 1), LocalDate.of(2032, 12, 31));
        pricing.setShippingRule(ADMIN, entity.id(), PricingChannel.B2C, "DE", "EUR",
                BigDecimal.ZERO, BigDecimal.ZERO, null, taxCode);
        long bookId = pricing.createPriceBook(ADMIN, entity.id(), "DASH-BOOK-" + suffix,
                "Dashboard book " + suffix, PricingChannel.B2C, "EUR", null, BigDecimal.ZERO);
        pricing.setBookItem(ADMIN, entity.id(), bookId, skuId, new BigDecimal("100.00"), taxCode);
        pricing.changePriceBookStatus(ADMIN, entity.id(), bookId, PricingStatus.ACTIVE);

        long onHoldOrder = createOrder(entity.id(), customerId, bookId, skuId, "DASH-ONHOLD-" + suffix);
        sales.submitOrder(ADMIN, entity.id(), onHoldOrder);
        assertEquals(SalesOrderStatus.ON_HOLD, sales.order(ADMIN, entity.id(), onHoldOrder).status());
        long draftOrder = createOrder(entity.id(), customerId, bookId, skuId, "DASH-DRAFT-" + suffix);
        assertEquals(SalesOrderStatus.DRAFT, sales.order(ADMIN, entity.id(), draftOrder).status());

        crm.setCreditStatus(ADMIN, entity.id(), customerId, CreditStatus.APPROVED);
        long openOrder = createOrder(entity.id(), customerId, bookId, skuId, "DASH-OPEN-" + suffix);
        sales.submitOrder(ADMIN, entity.id(), openOrder);
        assertEquals(SalesOrderStatus.OPEN, sales.order(ADMIN, entity.id(), openOrder).status());
        long cancelledOrder = createOrder(entity.id(), customerId, bookId, skuId, "DASH-CANCEL-" + suffix);
        sales.submitOrder(ADMIN, entity.id(), cancelledOrder);
        sales.cancelRemaining(ADMIN, entity.id(), cancelledOrder, "Dashboard metric test cancellation.");
        assertEquals(SalesOrderStatus.CANCELLED, sales.order(ADMIN, entity.id(), cancelledOrder).status());
        return new SalesSetup(customerId, taxCode);
    }

    private void createOverdueReceivable(LegalEntity entity, SalesSetup salesSetup) {
        receivables.configurePaymentTerms(ADMIN, entity.id(), 0);
        String reference = "DASHBOARD-AR-" + entity.id();
        long invoiceId = receivables.createManualInvoice(ADMIN, entity.id(), reference, reference + "-SOURCE",
                salesSetup.customerId(), "EUR", AS_OF.minusDays(50), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Dashboard overdue receivable", BigDecimal.ONE,
                        new BigDecimal("100.00"), salesSetup.taxCode())));
        receivables.postInvoice(ADMIN, entity.id(), invoiceId);
    }

    private static MockHttpSession dashboardSession(LegalEntity entity) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());
        return session;
    }

    private long createOrder(long entityId, long customerId, long bookId, long skuId, String reference) {
        return sales.createOrder(ADMIN, entityId, reference, customerId, bookId, AS_OF, "DE",
                List.of(new SalesOrderLineRequest(skuId, BigDecimal.ONE, null, null)));
    }

    private static String kpiCard(String html, String title) {
        int titleIndex = html.indexOf("<h3>" + title + "</h3>");
        assertTrue(titleIndex >= 0, title + " KPI is rendered");
        int start = html.lastIndexOf("<article", titleIndex);
        int end = html.indexOf("</article>", titleIndex);
        assertTrue(start >= 0 && end > titleIndex, title + " KPI article is complete");
        return html.substring(start, end);
    }

    private static String trendFigure(String html) {
        int heading = html.indexOf("id=\"dashboard-sales-trend-heading\"");
        assertTrue(heading >= 0, "sales trend chart heading is rendered");
        int start = html.lastIndexOf("<figure", heading);
        int end = html.indexOf("</figure>", heading);
        assertTrue(start >= 0 && end > heading, "sales trend chart figure is complete");    
        return html.substring(start, end + "</figure>".length());
    }

    private static String chartFigure(String html, String chartId) {
        int heading = html.indexOf("id=\"" + chartId + "-heading\"");
        assertTrue(heading >= 0, chartId + " chart heading is rendered");
        int start = html.lastIndexOf("<figure", heading);
        int end = html.indexOf("</figure>", heading);
        assertTrue(start >= 0 && end > heading, chartId + " figure is complete");
        return html.substring(start, end + "</figure>".length());
    }

    private record Ledger(long cash, long revenue) {
    }

    private record SalesSetup(long customerId, String taxCode) {
    }

    private record PipelineSetup(long supplierId, long skuId, String unitCode, Actor approver) {
    }
}