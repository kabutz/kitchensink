// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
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
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrderLineRequest;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
        assertTrue(kpiCard(html, "Aging Receivables").contains("EUR 119.00"));
        assertTrue(kpiCard(html, "Aging Receivables").contains("overdue EUR 119.00"));
        assertTrue(kpiCard(html, "Aging Receivables").contains("ks-kpi-red"));
        assertTrue(kpiCard(html, "Aging Receivables")
                .contains("href=\"/receivables/aging?asOf=" + AS_OF + "\""));
        assertTrue(html.contains("View exact aging values"));
        assertTrue(html.contains("31–60 days overdue"));
        assertTrue(html.contains("<td class=\"ks-chart-number\">EUR 119.00</td>"));
        assertTrue(html.contains("<th scope=\"row\">Total</th><td class=\"ks-chart-number\">EUR 119.00</td>"));
        assertTrue(html.contains("Current open balances; the selected date sets bucket boundaries"));
        assertTrue(html.contains("Purchase Pipeline, Service Tickets, Risk Alerts"));
        assertFalse(html.contains("<h3>Service Tickets</h3>"));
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

    private LegalEntity createEntity() {
        String code = "DASHBOARD-METRICS-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Dashboard metrics " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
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

    private record Ledger(long cash, long revenue) {
    }

    private record SalesSetup(long customerId, String taxCode) {
    }
}