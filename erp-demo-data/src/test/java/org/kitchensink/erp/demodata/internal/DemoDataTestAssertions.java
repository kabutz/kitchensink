// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.EnumMap;
import java.util.regex.Pattern;
import org.kitchensink.erp.catalog.api.CatalogPage;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAccountPage;
import org.kitchensink.erp.crm.api.CreditStatus;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.TrialBalanceRow;
import org.kitchensink.erp.demodata.api.DemoProfile;
import org.kitchensink.erp.demodata.api.DemoRun;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.receivables.api.AgingBucket;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.util.HtmlUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Helpers for per-company demo counts and review of rendered first-page master-data lists. */
final class DemoDataTestAssertions {
    private static final Set<String> COUNTABLE_TABLES = Set.of("catalog_sku", "catalog_category", "workforce_employee",
            "sales_order", "receivables_invoice", "receivables_payment");
    private static final Pattern NUMBERED_FILLER = Pattern.compile(
            "(?i)\\b(?:customer|supplier|product)(?:\\s+model)?\\s+\\d+\\b");

    private DemoDataTestAssertions() {}

    /** Counts one master-data table for each seeded company. */
    static Map<String, Integer> countsByCompany(JdbcTemplate jdbc, String table) {
        if (!COUNTABLE_TABLES.contains(table)) throw new IllegalArgumentException("Unsupported count table: " + table);
        String sql = "SELECT e.code, COUNT(r.id) AS record_count FROM legal_entity e "
                + "LEFT JOIN " + table + " r ON r.entity_id = e.id "
                + "WHERE e.code IN ('DEMO-MFG', 'DEMO-WHOLESALE', 'DEMO-RETAIL') "
                + "GROUP BY e.code ORDER BY e.code";
        return jdbc.query(sql, rs -> {
            Map<String, Integer> counts = new TreeMap<>();
            while (rs.next()) counts.put(rs.getString("code"), rs.getInt("record_count"));
            return java.util.Collections.unmodifiableMap(counts);
        });
    }

    /** Counts customers or suppliers for each seeded company. */
    static Map<String, Integer> accountCountsByCompany(JdbcTemplate jdbc, boolean customers) {
        String identifier = customers ? "customer_identifier" : "supplier_identifier";
        String sql = "SELECT e.code, COUNT(a.id) AS record_count FROM legal_entity e "
                + "LEFT JOIN crm_account a ON a.entity_id = e.id AND a." + identifier + " IS NOT NULL "
                + "WHERE e.code IN ('DEMO-MFG', 'DEMO-WHOLESALE', 'DEMO-RETAIL') "
                + "GROUP BY e.code ORDER BY e.code";
        return jdbc.query(sql, rs -> {
            Map<String, Integer> counts = new TreeMap<>();
            while (rs.next()) counts.put(rs.getString("code"), rs.getInt("record_count"));
            return java.util.Collections.unmodifiableMap(counts);
        });
    }

    /** Counts the distinct categories that actually have a product in each seeded company. */
    static Map<String, Integer> populatedCategoriesByCompany(JdbcTemplate jdbc) {
        String sql = "SELECT e.code, COUNT(DISTINCT c.id) AS record_count FROM legal_entity e "
                + "JOIN catalog_sku s ON s.entity_id = e.id "
                + "JOIN catalog_product p ON p.entity_id = s.entity_id AND p.id = s.product_id "
                + "JOIN catalog_category c ON c.entity_id = p.entity_id AND c.id = p.category_id "
                + "WHERE e.code IN ('DEMO-MFG', 'DEMO-WHOLESALE', 'DEMO-RETAIL') "
                + "GROUP BY e.code ORDER BY e.code";
        return jdbc.query(sql, rs -> {
            Map<String, Integer> counts = new TreeMap<>();
            while (rs.next()) counts.put(rs.getString("code"), rs.getInt("record_count"));
            return java.util.Collections.unmodifiableMap(counts);
        });
    }


    /** Checks actual AR aging and the specified 10–30% overdue share for each demo entity. */
    static List<String> assertReceivableAging(Actor actor, DemoRun run,
                                              PlatformService platform, ReceivablesService receivables,
                                              AccountingService accounting) {
        List<String> summary = new java.util.ArrayList<>();
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(LegalEntity::code)).toList()) {
            Map<AgingBucketCode, AgingBucket> buckets = new EnumMap<>(AgingBucketCode.class);
            for (AgingBucket bucket : receivables.aging(actor, entity.id(), run.endDate())) {
                buckets.put(bucket.code(), bucket);
            }
            for (AgingBucketCode code : AgingBucketCode.values()) {
                assertTrue(buckets.containsKey(code), entity.code() + " aging bucket missing: " + code);
            }
            BigDecimal open = buckets.values().stream().map(AgingBucket::amount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal ledgerReceivables = accounting.trialBalance(actor, entity.id(), run.endDate()).stream()
                    .filter(row -> row.accountCode().equals("1100"))
                    .map(row -> row.debitTotal().subtract(row.creditTotal()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, open.compareTo(ledgerReceivables), entity.code() + " Receivables/ledger reconciliation");
            if (entity.code().equals("DEMO-RETAIL") || run.profile().testOnly()) {
                assertTrue(buckets.values().stream().allMatch(bucket -> bucket.invoiceCount() == 0
                        && bucket.amount().compareTo(BigDecimal.ZERO) == 0), entity.code() + " has no B2B receivables");
                summary.add(entity.code() + ": no open B2B receivables");
                continue;
            }

            BigDecimal overdue = buckets.entrySet().stream().filter(entry -> entry.getKey() != AgingBucketCode.CURRENT)
                    .map(entry -> entry.getValue().amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertTrue(open.signum() > 0, entity.code() + " has open B2B receivables");
            assertTrue(overdue.multiply(BigDecimal.valueOf(100)).compareTo(open.multiply(BigDecimal.TEN)) >= 0,
                    entity.code() + " minimum overdue share");
            assertTrue(overdue.multiply(BigDecimal.valueOf(100)).compareTo(open.multiply(BigDecimal.valueOf(30))) <= 0,
                    entity.code() + " maximum overdue share");
            assertTrue(buckets.values().stream().allMatch(bucket -> bucket.invoiceCount() > 0),
                    entity.code() + " must populate every standard AR aging bucket");
            summary.add(entity.code() + ": " + buckets + "; total open " + open + " " + entity.currency()
                    + "; overdue " + overdue);
        }
        return List.copyOf(summary);
    }

    /** Verifies posted B2B net revenue appears in every history month for the loadable profiles. */
    static List<String> assertMonthlyB2bRevenue(Actor actor, DemoRun run,
                                                PlatformService platform, ReceivablesService receivables) {
        List<String> summary = new java.util.ArrayList<>();
        YearMonth firstMonth = YearMonth.from(run.historyStartsOn());
        YearMonth lastMonth = YearMonth.from(run.endDate());
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(LegalEntity::code)).toList()) {
            Map<YearMonth, BigDecimal> monthlyRevenue = new TreeMap<>();
            for (ReceivableInvoice invoice : invoicesForEntity(actor, receivables, entity.id())) {
                if (invoice.sourceType() != ReceivableInvoiceSourceType.SALES
                        || !invoice.reference().startsWith("DEMO-B2B-INV-")) continue;
                assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status());
                assertEquals(entity.currency(), invoice.currency());
                assertFalse(invoice.invoiceDate().isBefore(run.historyStartsOn()));
                assertFalse(invoice.invoiceDate().isAfter(run.endDate()));
                assertTrue(invoice.invoiceDate().getDayOfWeek().getValue() <= 5, invoice.reference());
                monthlyRevenue.merge(YearMonth.from(invoice.invoiceDate()), invoice.netAmount(), BigDecimal::add);
            }
            if (entity.code().equals("DEMO-RETAIL")) {
                assertTrue(monthlyRevenue.isEmpty(), "Retail has no B2B invoice history");
                summary.add(entity.code() + ": no B2B revenue");
                continue;
            }
            if (run.profile().testOnly()) {
                summary.add(entity.code() + ": " + monthlyRevenue.size() + " deterministic Tiny invoice month(s)");
                continue;
            }
            for (YearMonth month = firstMonth; !month.isAfter(lastMonth); month = month.plusMonths(1)) {
                BigDecimal revenue = monthlyRevenue.getOrDefault(month, BigDecimal.ZERO);
                assertTrue(revenue.signum() > 0, entity.code() + " has no posted B2B revenue in " + month);
            }
            summary.add(entity.code() + " B2B net revenue by month: " + monthlyRevenue);
        }
        return List.copyOf(summary);
    }

    /** Verifies Wholesale's late-paying B2B account is held and has an invoice over 90 days past due. */
    static void assertWholesaleLatePayer(Actor actor, PlatformService platform, CrmService crm,
                                        ReceivablesService receivables, LocalDate asOf) {
        LegalEntity wholesale = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().equals("DEMO-WHOLESALE")).findFirst().orElseThrow();
        CrmAccount latePayer = null;
        for (int page = 0; ; page++) {
            var accounts = crm.searchAccounts(actor, wholesale.id(), "DEMO-CUST-", page, 100);
            latePayer = accounts.entries().stream()
                    .filter(account -> "DEMO-C-2".equals(account.customerIdentifier())).findFirst().orElse(null);
            if (latePayer != null || !accounts.hasNext()) break;
        }
        assertNotNull(latePayer, "Wholesale late-payer account exists");
        assertEquals(CreditStatus.ON_HOLD, latePayer.creditStatus());
        long customerId = latePayer.id();
        assertTrue(invoicesForEntity(actor, receivables, wholesale.id()).stream()
                .anyMatch(invoice -> invoice.accountId() == customerId
                        && invoice.sourceType() == ReceivableInvoiceSourceType.SALES
                        && invoice.reference().startsWith("DEMO-B2B-INV-")
                        && ChronoUnit.DAYS.between(invoice.dueDate(), asOf) > 90
                        && invoice.openBalance().signum() > 0),
                "Wholesale ON_HOLD customer retains a >90-day B2B invoice balance");
    }

    private static List<ReceivableInvoice> invoicesForEntity(Actor actor, ReceivablesService receivables, long entityId) {
        List<ReceivableInvoice> invoices = new java.util.ArrayList<>();
        for (int page = 0; ; page++) {
            var result = receivables.searchInvoices(actor, entityId, null, null, page, 100);
            invoices.addAll(result.entries());
            if (!result.hasNext()) return List.copyOf(invoices);
        }
    }

    /** Counts every Sales order status per demo entity using the public bounded search operation. */
    static Map<String, Map<SalesOrderStatus, Integer>> salesOrderCountsByCompany(
            Actor actor, PlatformService platform, SalesService sales) {
        Map<String, Map<SalesOrderStatus, Integer>> result = new TreeMap<>();
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(LegalEntity::code)).toList()) {
            Map<SalesOrderStatus, Integer> counts = new EnumMap<>(SalesOrderStatus.class);
            for (SalesOrderStatus state : SalesOrderStatus.values()) counts.put(state, 0);
            for (int pageNumber = 0; ; pageNumber++) {
                var page = sales.searchOrders(actor, entity.id(), null, null, pageNumber, 100);
                for (SalesOrder order : page.entries()) counts.merge(order.status(), 1, Integer::sum);
                if (!page.hasNext()) break;
            }
            result.put(entity.code(), java.util.Collections.unmodifiableMap(counts));
        }
        return java.util.Collections.unmodifiableMap(result);
    }

    /** Verifies every generated B2B order is dated within the history window on a weekday. */
    static List<String> assertB2bSalesOrderDates(Actor actor, DemoRun run,
                                                 PlatformService platform, SalesService sales) {
        Map<String, Map<SalesOrderStatus, Integer>> expected = expectedSalesOrderCounts(run.profile());
        List<String> evidence = new java.util.ArrayList<>();
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-"))
                .sorted(java.util.Comparator.comparing(LegalEntity::code)).toList()) {
            int b2bOrders = 0;
            for (int pageNumber = 0; ; pageNumber++) {
                var page = sales.searchOrders(actor, entity.id(), null, null, pageNumber, 100);
                for (SalesOrder order : page.entries()) {
                    if (!order.reference().startsWith("B2B-")) continue;
                    b2bOrders++;
                    assertFalse(order.orderDate().isBefore(run.historyStartsOn()), order.reference());
                    assertFalse(order.orderDate().isAfter(run.endDate()), order.reference());
                    assertTrue(order.orderDate().getDayOfWeek().getValue() <= 5, order.reference());
                }
                if (!page.hasNext()) break;
            }
            int expectedB2bOrders = expected.get(entity.code()).values().stream().mapToInt(Integer::intValue).sum() - 2;
            assertEquals(expectedB2bOrders, b2bOrders, entity.code() + " B2B order count");
            evidence.add(entity.code() + ": " + b2bOrders + " B2B orders inside history dates on weekdays");
        }
        return List.copyOf(evidence);
    }

    /** Expected lifecycle counts for the profile allocation, including Retail's two master-data orders. */
    static Map<String, Map<SalesOrderStatus, Integer>> expectedSalesOrderCounts(DemoProfile profile) {
        Map<SalesOrderStatus, Integer> retail = emptySalesOrderCounts();
        retail.put(SalesOrderStatus.DRAFT, 1);
        retail.put(SalesOrderStatus.ON_HOLD, 1);
        return Map.of("DEMO-MFG", expectedB2bSalesOrders(b2bOrderTarget(profile, 0)),
                "DEMO-WHOLESALE", expectedB2bSalesOrders(b2bOrderTarget(profile, 1)),
                "DEMO-RETAIL", java.util.Collections.unmodifiableMap(retail));
    }

    /** Expected per-company posted B2B invoice counts for a generated manifest. */
    static Map<String, Integer> expectedReceivableInvoiceCounts(DemoRun run) {
        return Map.of("DEMO-MFG", completedB2bOrders(run, 0),
                "DEMO-WHOLESALE", completedB2bOrders(run, 1), "DEMO-RETAIL", 0);
    }


    private static int completedB2bOrders(DemoRun run, int companyIndex) {
        int target = b2bOrderTarget(run.profile(), companyIndex);
        int newOrders = target - 2;
        int openOrders = Math.max(0, (int) Math.ceil((double) target * 2 / (52 * 2)) - 1);
        int drafts = Math.max(1, (int) Math.round(newOrders * 0.01));
        return newOrders - openOrders - drafts;
    }

    private static int b2bOrderTarget(DemoProfile profile, int companyIndex) {
        return (int) Math.round(profile.targets().salesOrders() * (companyIndex == 0 ? 0.15 : 0.40));
    }

    private static Map<SalesOrderStatus, Integer> expectedB2bSalesOrders(int target) {
        int newOrders = target - 2;
        int openOrders = Math.max(0, (int) Math.ceil((double) target * 2 / (52 * 2)) - 1);
        int drafts = Math.max(1, (int) Math.round(newOrders * 0.01));
        int fulfilled = newOrders - openOrders - drafts;
        Map<SalesOrderStatus, Integer> counts = emptySalesOrderCounts();
        counts.put(SalesOrderStatus.DRAFT, drafts + 1);
        counts.put(SalesOrderStatus.ON_HOLD, 1);
        if (openOrders >= 4) {
            counts.put(SalesOrderStatus.OPEN, openOrders - 3);
            counts.put(SalesOrderStatus.PARTIALLY_RESERVED, 1);
            counts.put(SalesOrderStatus.READY_TO_FULFILL, 1);
            counts.put(SalesOrderStatus.PARTIALLY_FULFILLED, 1);
        } else {
            counts.put(SalesOrderStatus.OPEN, openOrders);
        }
        counts.put(SalesOrderStatus.FULFILLED, fulfilled);
        return java.util.Collections.unmodifiableMap(counts);
    }

    private static Map<SalesOrderStatus, Integer> emptySalesOrderCounts() {
        Map<SalesOrderStatus, Integer> counts = new EnumMap<>(SalesOrderStatus.class);
        for (SalesOrderStatus state : SalesOrderStatus.values()) counts.put(state, 0);
        return counts;
    }

    /** Reads and checks the rendered CRM, Catalog and supplier first pages for one company. */
    static String reviewFirstPages(MockMvc mvc, String companyCode, long entityId) throws Exception {
        MvcResult crmResult = mvc.perform(adminPage("/crm/accounts", entityId))
                .andExpect(status().isOk()).andReturn();
        CrmAccountPage accounts = (CrmAccountPage) crmResult.getModelAndView().getModel().get("result");
        List<String> accountNames = accounts.entries().stream().map(CrmAccount::name).toList();
        assertFalse(accountNames.isEmpty(), companyCode + " CRM first page is empty");
        assertNoNumberedFiller(accountNames, companyCode + " CRM first page");
        String crmHtml = crmResult.getResponse().getContentAsString();
        assertTrue(crmHtml.contains(HtmlUtils.htmlEscape(accountNames.getFirst())), companyCode + " CRM page omits its first name");

        MvcResult catalogResult = mvc.perform(adminPage("/catalog", entityId))
                .andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        CatalogPage<CatalogSku> skus = (CatalogPage<CatalogSku>) catalogResult.getModelAndView().getModel().get("skus");
        List<String> skuNames = skus.entries().stream().map(CatalogSku::name).toList();
        assertFalse(skuNames.isEmpty(), companyCode + " Catalog first page is empty");
        assertNoNumberedFiller(skuNames, companyCode + " Catalog first page");
        String catalogHtml = catalogResult.getResponse().getContentAsString();
        assertTrue(catalogHtml.contains(HtmlUtils.htmlEscape(skuNames.getFirst())), companyCode + " Catalog page omits its first name");

        MvcResult procurementResult = mvc.perform(adminPage("/procurement", entityId))
                .andExpect(status().isOk()).andReturn();
        @SuppressWarnings("unchecked")
        List<CrmAccount> suppliers = (List<CrmAccount>) procurementResult.getModelAndView().getModel().get("suppliers");
        List<String> supplierNames = suppliers.stream().map(CrmAccount::name).toList();
        assertNoNumberedFiller(supplierNames, companyCode + " supplier first page");
        String procurementHtml = procurementResult.getResponse().getContentAsString();
        if (!supplierNames.isEmpty()) {
            assertTrue(procurementHtml.contains(HtmlUtils.htmlEscape(supplierNames.getFirst())),
                    companyCode + " supplier page omits its first name");
        }

        MvcResult supplierSearchResult = mvc.perform(adminPage("/crm/accounts", entityId).param("text", "DEMO-SUP"))
                .andExpect(status().isOk()).andReturn();
        CrmAccountPage supplierPage = (CrmAccountPage) supplierSearchResult.getModelAndView().getModel().get("result");
        List<String> supplierSearchNames = supplierPage.entries().stream().map(CrmAccount::name).toList();
        assertFalse(supplierSearchNames.isEmpty(), companyCode + " CRM supplier search is empty");
        assertNoNumberedFiller(supplierSearchNames, companyCode + " CRM supplier first page");
        String supplierHtml = supplierSearchResult.getResponse().getContentAsString();
        assertTrue(supplierHtml.contains(HtmlUtils.htmlEscape(supplierSearchNames.getFirst())),
                companyCode + " CRM supplier page omits its first name");

        String report = companyCode + " CRM: " + firstFive(accountNames) + "\n"
                + companyCode + " Catalog: " + firstFive(skuNames) + "\n"
                + companyCode + " CRM suppliers: " + firstFive(supplierSearchNames) + "\n"
                + companyCode + " Procurement suppliers (first 100 accounts): " + firstFive(supplierNames)
                + " (" + supplierNames.size() + " visible)";
        return report;
    }

    private static void assertNoNumberedFiller(List<String> names, String page) {
        assertTrue(names.stream().noneMatch(name -> NUMBERED_FILLER.matcher(name).find()),
                page + " contains numbered filler: " + names);
    }

    private static MockHttpServletRequestBuilder adminPage(String path, long entityId) {
        return get(path).sessionAttr("persona", "admin").sessionAttr("entityId", entityId)
                .requestAttr("_csrf", Map.of("parameterName", "_csrf", "token", "test-token"));
    }

    private static List<String> firstFive(List<String> names) {
        return names.stream().limit(5).toList();
    }
}