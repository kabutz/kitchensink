// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.catalog.api.CatalogLifecycle;
import org.kitchensink.erp.catalog.api.CatalogService;
import org.kitchensink.erp.catalog.api.TrackingPolicy;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.inventory.api.InventoryCategoryValue;
import org.kitchensink.erp.inventory.api.InventoryService;
import org.kitchensink.erp.inventory.api.StockItemRequest;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

/** Independently checks dashboard source availability, chart totals and linked owner detail pages. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:dashboard_metric_evidence_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class DashboardMetricEvidenceWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate AS_OF = LocalDate.of(2031, 2, 3);
    private static final LocalDate FISCAL_YEAR_START = LocalDate.of(2031, 1, 1);
    private static final LocalDate PERIOD_START = LocalDate.of(2030, 1, 1);
    private static final LocalDate PERIOD_END = LocalDate.of(2032, 12, 31);
    private static final String UNIT = "QA1209-EA";
    private static final String TAX_CATEGORY = "QA1209-VAT";
    private static final Pattern CHART_AMOUNT = Pattern.compile(
            "<td class=\"ks-chart-number\">EUR ([0-9,]+(?:\\.[0-9]{2})?)</td>");

    @Autowired MockMvc mockMvc;
    @Autowired PlatformService platform;
    @Autowired AccountingService accounting;
    @Autowired CatalogService catalog;
    @Autowired CrmService crm;
    @Autowired PricingService pricing;
    @Autowired InventoryService inventory;
    @Autowired ReceivablesService receivables;

    @Test
    void distinguishesUnreportedRevenueFromZeroAndReconcilesChartsToDetailPages() throws Exception {
        LegalEntity entity = createEntity();
        platform.createFiscalPeriod(ADMIN, entity.id(), "QA1209-PERIOD", PERIOD_START, PERIOD_END);
        createLedger(entity);
        MockHttpSession session = dashboardSession(entity);

        int auditEventsBeforeUnreportedDashboard = platform.audit(ADMIN).size();
        String unreportedDashboard = dashboardHtml(session);
        assertFalse(unreportedDashboard.contains("<h3>Revenue YTD</h3>"));
        assertTrue(notReportedLine(unreportedDashboard).contains("Revenue YTD"));
        assertEquals(auditEventsBeforeUnreportedDashboard, platform.audit(ADMIN).size());

        platform.createFiscalYear(ADMIN, entity.id(), "QA1209-FY", FISCAL_YEAR_START,
                LocalDate.of(2031, 12, 31));
        List<CategoryFixture> categories = createInventoryStock(entity);
        createOverdueInvoice(entity);

        List<InventoryCategoryValue> exactCategories = inventory.valuationByCategory(ADMIN, entity.id(), null);
        BigDecimal categoryTotal = exactCategories.stream().map(InventoryCategoryValue::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney("190.00", categoryTotal);
        assertMoney(categoryTotal, inventory.valuation(ADMIN, entity.id(), null).totalValue());
        var agingBuckets = receivables.aging(ADMIN, entity.id(), AS_OF);
        BigDecimal agingTotal = agingBuckets.stream().map(bucket -> bucket.amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney("119.00", agingTotal);

        int auditEventsBeforeDashboard = platform.audit(ADMIN).size();
        String html = dashboardHtml(session);
        String revenueCard = kpiCard(html, "Revenue YTD");
        assertTrue(revenueCard.contains("EUR 0.00"));
        assertFalse(notReportedLine(html).contains("Revenue YTD"));

        String inventoryCard = kpiCard(html, "Inventory Value");
        assertTrue(inventoryCard.contains("EUR 190.00"));
        assertTrue(inventoryCard.contains("href=\"/inventory/valuation\""));
        String inventoryChart = chartFigure(html, "dashboard-inventory-categories");
        assertEquals(0, categoryTotal.compareTo(chartTableAmountTotal(inventoryChart)));
        assertTrue(inventoryChart.contains("EUR 190.00"));
        for (CategoryFixture category : categories) {
            assertTrue(inventoryChart.contains(category.name()), category.name());
            assertTrue(inventoryChart.contains(category.value().toPlainString()), category.name());
        }

        String agingCard = kpiCard(html, "Aging Receivables");
        assertTrue(agingCard.contains("EUR 119.00"));
        assertTrue(agingCard.contains("href=\"/receivables/aging?asOf=" + AS_OF + "\""));
        String agingChart = chartFigure(html, "dashboard-receivables-aging");
        assertEquals(0, agingTotal.compareTo(chartTableAmountTotal(agingChart)));
        assertTrue(agingChart.contains("EUR 119.00"));
        assertEquals(auditEventsBeforeDashboard, platform.audit(ADMIN).size());

        String inventoryDetail = mockMvc.perform(get("/inventory/valuation").session(session))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var inventoryValuation = inventory.valuation(ADMIN, entity.id(), null);
        BigDecimal detailTotal = inventoryValuation.rows().stream().map(row -> row.value())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertMoney(categoryTotal, detailTotal);
        assertTrue(inventoryDetail.contains(inventoryValuation.totalValue().toPlainString()));
        for (var row : inventoryValuation.rows()) {
            assertTrue(inventoryDetail.contains(row.sku() + " - " + row.productName()), row.sku());
            assertTrue(inventoryDetail.contains(row.value().toPlainString()), row.sku());
        }

        String agingDetail = mockMvc.perform(get("/receivables/aging").session(session)
                        .param("asOf", AS_OF.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(agingDetail.contains("DAYS_31_60"));
        assertTrue(agingDetail.contains("119.00"));
        for (var bucket : agingBuckets) {
            assertTrue(agingDetail.contains(bucket.amount().toPlainString()), bucket.code().toString());
        }
        assertEquals(auditEventsBeforeDashboard, platform.audit(ADMIN).size());
    }

    private LegalEntity createEntity() {
        String code = "QA1209-ENTITY";
        platform.createLegalEntity(ADMIN, code, "Dashboard evidence fixture", "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private void createLedger(LegalEntity entity) {
        long receivablesAccount = accounting.createAccount(ADMIN, entity.id(), "1100", "Trade receivables",
                AccountType.ASSET, null);
        long revenueAccount = accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue",
                AccountType.REVENUE, null);
        long outputTaxAccount = accounting.createAccount(ADMIN, entity.id(), "2200", "Output VAT",
                AccountType.LIABILITY, null);
        accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.ACCOUNTS_RECEIVABLE, receivablesAccount);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.REVENUE, revenueAccount);
        accounting.mapAccount(ADMIN, entity.id(), AccountRole.OUTPUT_VAT, outputTaxAccount);
    }

    private List<CategoryFixture> createInventoryStock(LegalEntity entity) {
        catalog.createUnit(ADMIN, entity.id(), UNIT, "QA acceptance each", "COUNT", BigDecimal.ONE);
        catalog.createFamily(ADMIN, entity.id(), "QA1209-FAMILY", "Dashboard category fixtures");
        List<CategoryFixture> categories = List.of(
                new CategoryFixture("QA1209-CAT-A", "QA1209 category A", "QA1209-SKU-A", "40.00"),
                new CategoryFixture("QA1209-CAT-B", "QA1209 category B", "QA1209-SKU-B", "60.00"),
                new CategoryFixture("QA1209-CAT-C", "QA1209 category C", "QA1209-SKU-C", "90.00"));
        List<StockItemRequest> receiptLines = new ArrayList<>();
        for (CategoryFixture category : categories) {
            catalog.createCategory(ADMIN, entity.id(), category.code(), category.name(), null);
            long skuId = catalog.createProduct(ADMIN, entity.id(), category.sku(), category.name() + " item",
                    "QA1209-FAMILY", category.code(), UNIT, TrackingPolicy.BULK,
                    null, null, null, null, null, Map.of());
            catalog.changeLifecycle(ADMIN, entity.id(), skuId, CatalogLifecycle.ACTIVE);
            receiptLines.add(new StockItemRequest(skuId, BigDecimal.ONE, UNIT, category.value(),
                    null, null, List.of(), "Dashboard category fixture"));
        }
        long warehouseId = inventory.createWarehouse(ADMIN, entity.id(), "QA1209-WH", "Dashboard fixture warehouse", null);
        long binId = inventory.createBin(ADMIN, entity.id(), warehouseId, "QA1209-BIN", "Dashboard fixture bin");
        long receiptId = inventory.createReceipt(ADMIN, entity.id(), "QA1209-RECEIPT", binId, AS_OF,
                "Dashboard category fixture", receiptLines);
        inventory.postReceipt(ADMIN, entity.id(), receiptId);
        return categories;
    }

    private void createOverdueInvoice(LegalEntity entity) {
        String suffix = Long.toString(entity.id());
        long customerId = crm.createAccount(ADMIN, entity.id(), "QA1209-CUSTOMER-" + suffix,
                "Dashboard receivables customer", org.kitchensink.erp.crm.api.AccountType.ORGANIZATION,
                null, "QA1209-AR-CUSTOMER-" + suffix, null);
        pricing.createTaxCategory(ADMIN, entity.id(), TAX_CATEGORY, "Dashboard evidence VAT");
        pricing.createTaxRule(ADMIN, entity.id(), TAX_CATEGORY, new BigDecimal("19.00"), false,
                LocalDate.of(2030, 1, 1), LocalDate.of(2032, 12, 31));
        receivables.configurePaymentTerms(ADMIN, entity.id(), 0);
        long invoiceId = receivables.createManualInvoice(ADMIN, entity.id(), "QA1209-AGING-" + suffix,
                "QA1209-AGING-SOURCE-" + suffix, customerId, "EUR", AS_OF.minusDays(50), "DE",
                List.of(new ManualInvoiceLineRequest(null, "Dashboard aging evidence", BigDecimal.ONE,
                        new BigDecimal("100.00"), TAX_CATEGORY)));
        receivables.postInvoice(ADMIN, entity.id(), invoiceId);
    }

    private String dashboardHtml(MockHttpSession session) throws Exception {
        return mockMvc.perform(get("/dashboard").session(session)
                        .param("startsOn", FISCAL_YEAR_START.toString())
                        .param("endsOn", AS_OF.toString())
                        .param("asOf", AS_OF.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static MockHttpSession dashboardSession(LegalEntity entity) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());
        return session;
    }

    private static String notReportedLine(String html) {
        int start = html.indexOf("<p class=\"ks-dashboard-not-reported\"");
        if (start < 0) {
            return "";
        }
        int end = html.indexOf("</p>", start);
        assertTrue(end > start, "not-reported line should be complete");
        return html.substring(start, end);
    }

    private static String kpiCard(String html, String title) {
        int titleIndex = html.indexOf("<h3>" + title + "</h3>");
        assertTrue(titleIndex >= 0, title + " KPI is rendered");
        int start = html.lastIndexOf("<article", titleIndex);
        int end = html.indexOf("</article>", titleIndex);
        assertTrue(start >= 0 && end > titleIndex, title + " KPI article is complete");
        return html.substring(start, end);
    }

    private static String chartFigure(String html, String chartId) {
        int heading = html.indexOf("id=\"" + chartId + "-heading\"");
        assertTrue(heading >= 0, chartId + " chart heading is rendered");
        int start = html.lastIndexOf("<figure", heading);
        int end = html.indexOf("</figure>", heading);
        assertTrue(start >= 0 && end > heading, chartId + " figure is complete");
        return html.substring(start, end + "</figure>".length());
    }

    private static BigDecimal chartTableAmountTotal(String figure) {
        int bodyStart = figure.indexOf("<tbody>");
        int bodyEnd = figure.indexOf("</tbody>", bodyStart);
        assertTrue(bodyStart >= 0 && bodyEnd > bodyStart, "chart exact-values table is rendered");
        Matcher matcher = CHART_AMOUNT.matcher(figure.substring(bodyStart, bodyEnd));
        BigDecimal total = BigDecimal.ZERO;
        while (matcher.find()) {
            total = total.add(new BigDecimal(matcher.group(1).replace(",", "")));
        }
        return total;
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual));
    }

    private static void assertMoney(BigDecimal expected, BigDecimal actual) {
        assertEquals(0, expected.compareTo(actual));
    }

    private record CategoryFixture(String code, String name, String sku, BigDecimal value) {
        private CategoryFixture(String code, String name, String sku, String value) {
            this(code, name, sku, new BigDecimal(value));
        }
    }
}