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
import org.kitchensink.erp.pricing.api.PricingBookItem;
import org.kitchensink.erp.pricing.api.PricingChannel;
import org.kitchensink.erp.pricing.api.PricingPriceBook;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingStatus;
import org.kitchensink.erp.receivables.api.AgingBucket;
import org.kitchensink.erp.receivables.api.AgingBucketCode;
import org.kitchensink.erp.receivables.api.ReceivableInvoice;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceSourceType;
import org.kitchensink.erp.receivables.api.ReceivableInvoiceStatus;
import org.kitchensink.erp.receivables.api.ReceivablePayment;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.sales.api.SalesOrder;
import org.kitchensink.erp.sales.api.SalesOrderStatus;
import org.kitchensink.erp.sales.api.SalesService;
import org.kitchensink.erp.storefront.api.StorefrontItem;
import org.kitchensink.erp.storefront.api.StorefrontService;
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

    /** Counts active payment allocations through the public Receivables payment snapshots.
     * @param actor authorized demo operator
     * @param platform entity directory owner
     * @param receivables payment and active-allocation owner
     * @return the number of active invoice allocations across the three seeded entities
     */
    static int activePaymentAllocationCount(Actor actor, PlatformService platform, ReceivablesService receivables) {
        int count = 0;
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-")).toList()) {
            for (int page = 0; ; page++) {
                var payments = receivables.searchPayments(actor, entity.id(), "", null, page, 100);
                count += payments.entries().stream().mapToInt(payment -> payment.allocations().size()).sum();
                if (!payments.hasNext()) break;
            }
        }
        return count;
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
        long subscriptionInvoices = 0;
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
            List<ReceivableInvoice> subInvoices = invoicesForEntity(actor, receivables, entity.id()).stream()
                    .filter(invoice -> invoice.sourceType() == ReceivableInvoiceSourceType.SUBSCRIPTION)
                    .toList();
            assertTrue(subInvoices.stream().allMatch(invoice -> invoice.status() == ReceivableInvoiceStatus.POSTED
                    && !invoice.invoiceDate().isBefore(run.historyStartsOn())
                    && !invoice.invoiceDate().isAfter(run.endDate())), entity.code() + " posted subscription invoice dates");
            subscriptionInvoices += subInvoices.size();
            if (run.profile().testOnly()) {
                List<ReceivableInvoice> openInvoices = invoicesForEntity(actor, receivables, entity.id()).stream()
                        .filter(invoice -> invoice.openBalance().signum() > 0).toList();
                List<ReceivableInvoice> stoppedPayerInvoices = openInvoices.stream()
                        .filter(invoice -> invoice.reference().startsWith("DEMO-AR-STOP-WHL-OPEN-")).toList();
                int expectedStoppedPayerInvoices = entity.code().equals("DEMO-WHOLESALE") ? 4 : 0;
                assertEquals(subInvoices.size() + expectedStoppedPayerInvoices, openInvoices.size(), entity.code()
                        + " open subscription and stopped-payer invoices");
                assertEquals(expectedStoppedPayerInvoices, stoppedPayerInvoices.size(),
                        entity.code() + " stopped-payer invoices remain open");
                assertTrue(openInvoices.stream().allMatch(invoice -> invoice.sourceType()
                                == ReceivableInvoiceSourceType.SUBSCRIPTION || stoppedPayerInvoices.contains(invoice)),
                        entity.code() + " only expected Tiny examples remain open");
                assertEquals(openInvoices.size(), buckets.values().stream().mapToInt(AgingBucket::invoiceCount).sum(),
                        entity.code() + " subscription aging invoice count");
                summary.add(entity.code() + ": " + openInvoices.size() + " open subscription/stopped-payer invoices; "
                        + "receivable control balance " + ledgerReceivables);
                continue;
            }

            BigDecimal overdue = buckets.entrySet().stream().filter(entry -> entry.getKey() != AgingBucketCode.CURRENT)
                    .map(entry -> entry.getValue().amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertTrue(open.signum() > 0, entity.code() + " has open Sales receivables");
            assertTrue(overdue.multiply(BigDecimal.valueOf(100)).compareTo(open.multiply(BigDecimal.TEN)) >= 0,
                    entity.code() + " minimum overdue share");
            assertTrue(overdue.multiply(BigDecimal.valueOf(100)).compareTo(open.multiply(BigDecimal.valueOf(30))) <= 0,
                    entity.code() + " maximum overdue share: overdue=" + overdue + ", totalOpen=" + open);
            assertTrue(buckets.values().stream().allMatch(bucket -> bucket.invoiceCount() > 0),
                    entity.code() + " must populate every standard AR aging bucket");
            summary.add(entity.code() + ": " + buckets + "; total open " + open + " " + entity.currency()
                    + "; overdue " + overdue);
        }
        assertEquals(run.subscriptionInvoices(), subscriptionInvoices, "manifest Subscription invoice count");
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

    /** Verifies Retail B2C Sales orders, posted invoices, calendar coverage and its pre-Christmas revenue peak. */
    static List<String> assertRetailSalesHistory(Actor actor, DemoRun run, PlatformService platform,
                                                SalesService sales, ReceivablesService receivables) {
        LegalEntity retail = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().equals("DEMO-RETAIL")).findFirst().orElseThrow();
        List<SalesOrder> orders = new java.util.ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = sales.searchOrders(actor, retail.id(), "RETAIL-WEB-", null, pageNumber, 100);
            orders.addAll(page.entries());
            if (!page.hasNext()) break;
        }
        assertEquals(retailOrderTarget(run.profile()) - 2, orders.size(), "Retail B2C order count");
        Map<Long, LocalDate> orderDates = new java.util.HashMap<>();
        Map<YearMonth, Integer> ordersByMonth = new TreeMap<>();
        int weekendOrders = 0;
        int preChristmasOrders = 0;
        for (SalesOrder order : orders) {
            assertTrue(order.reference().startsWith("RETAIL-WEB-"));
            assertEquals(org.kitchensink.erp.sales.api.SalesOrderStatus.FULFILLED, order.status(), order.reference());
            assertFalse(order.orderDate().isBefore(run.historyStartsOn()), order.reference());
            assertFalse(order.orderDate().isAfter(run.endDate()), order.reference());
            orderDates.put(order.id(), order.orderDate());
            ordersByMonth.merge(YearMonth.from(order.orderDate()), 1, Integer::sum);
            if (order.orderDate().getDayOfWeek().getValue() > 5) weekendOrders++;
            if (order.orderDate().getMonthValue() == 12 && order.orderDate().getDayOfMonth() <= 24) {
                preChristmasOrders++;
            }
        }

        List<ReceivableInvoice> invoices = new java.util.ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = receivables.searchInvoices(actor, retail.id(), "DEMO-RETAIL-INV-", null, pageNumber, 100);
            invoices.addAll(page.entries());
            if (!page.hasNext()) break;
        }
        assertEquals(orders.size(), invoices.size(), "Retail has one posted invoice per completed B2C order");
        Map<YearMonth, BigDecimal> monthlyRevenue = new TreeMap<>();
        for (ReceivableInvoice invoice : invoices) {
            assertEquals(ReceivableInvoiceStatus.POSTED, invoice.status(), invoice.reference());
            assertEquals(ReceivableInvoiceSourceType.SALES, invoice.sourceType(), invoice.reference());
            assertNotNull(invoice.salesOrderId(), invoice.reference());
            assertTrue(orderDates.containsKey(invoice.salesOrderId()), invoice.reference());
            assertEquals(orderDates.get(invoice.salesOrderId()), invoice.invoiceDate(), invoice.reference());
            assertTrue(invoice.netAmount().signum() > 0, invoice.reference());
            monthlyRevenue.merge(YearMonth.from(invoice.invoiceDate()), invoice.netAmount(), BigDecimal::add);
        }

        if (!run.profile().testOnly()) {
            assertTrue(weekendOrders > 0, "Retail B2C orders include weekend dates");
            assertTrue(preChristmasOrders > 0, "Retail orders include pre-Christmas dates");
            YearMonth firstMonth = YearMonth.from(run.historyStartsOn());
            YearMonth lastMonth = YearMonth.from(run.endDate());
            for (YearMonth month = firstMonth; !month.isAfter(lastMonth); month = month.plusMonths(1)) {
                assertTrue(ordersByMonth.getOrDefault(month, 0) > 0, "Retail has no orders in " + month);
                assertTrue(monthlyRevenue.getOrDefault(month, BigDecimal.ZERO).signum() > 0,
                        "Retail has no posted net revenue in " + month);
            }
            BigDecimal decemberPeak = monthlyRevenue.entrySet().stream()
                    .filter(entry -> entry.getKey().getMonthValue() == 12)
                    .map(Map.Entry::getValue).max(BigDecimal::compareTo)
                    .orElseThrow(() -> new AssertionError("Retail history has no December revenue."));
            BigDecimal otherMonthRevenue = monthlyRevenue.entrySet().stream()
                    .filter(entry -> entry.getKey().getMonthValue() != 12)
                    .map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal otherMonthPeak = monthlyRevenue.entrySet().stream()
                    .filter(entry -> entry.getKey().getMonthValue() != 12)
                    .map(Map.Entry::getValue).max(BigDecimal::compareTo)
                    .orElseThrow(() -> new AssertionError("Retail history has no non-December revenue."));
            long otherMonthCount = monthlyRevenue.keySet().stream()
                    .filter(month -> month.getMonthValue() != 12).count();
            BigDecimal otherMonthAverage = otherMonthRevenue.divide(BigDecimal.valueOf(otherMonthCount), 2,
                    java.math.RoundingMode.HALF_UP);
            assertTrue(decemberPeak.compareTo(otherMonthAverage.multiply(new BigDecimal("1.6"))) > 0,
                    "December net revenue is the visible pre-Christmas peak: " + monthlyRevenue);
            assertTrue(decemberPeak.compareTo(otherMonthPeak) > 0,
                    "December net revenue exceeds every non-December month: " + monthlyRevenue);
        }
        return List.of("DEMO-RETAIL: " + orders.size() + " fulfilled web orders, " + invoices.size()
                + " posted invoices; " + weekendOrders + " weekend orders; " + preChristmasOrders
                + " orders before Christmas; monthly net revenue " + monthlyRevenue);
    }

    /** Checks public Storefront visibility, positive B2C price quotes and available stock for three SKUs. */
    static List<String> assertRetailCatalogHasPricesAndStock(Actor actor, DemoRun run, PlatformService platform,
                                                              StorefrontService storefront, PricingService pricing) {
        LegalEntity retail = platform.legalEntities(actor).stream()
                .filter(entity -> entity.code().equals("DEMO-RETAIL")).findFirst().orElseThrow();
        PricingPriceBook book = pricing.searchPriceBooks(actor, retail.id(), "DEMO-RETAIL", PricingChannel.B2C,
                        PricingStatus.ACTIVE, 0, 10).entries().stream()
                .filter(candidate -> candidate.code().equals("DEMO-RETAIL"))
                .findFirst().orElseThrow(() -> new AssertionError("Retail B2C price book is not active."));
        Map<Long, BigDecimal> prices = new java.util.HashMap<>();
        for (PricingBookItem item : pricing.bookItems(actor, retail.id(), book.id())) {
            prices.put(item.skuId(), item.unitPrice());
        }
        List<StorefrontItem> stocked = new java.util.ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            var page = storefront.searchProducts(actor, retail.id(), "", pageNumber, 100);
            for (StorefrontItem item : page.entries()) {
                if (item.available().signum() > 0 && prices.getOrDefault(item.skuId(), BigDecimal.ZERO).signum() > 0) {
                    stocked.add(item);
                    if (stocked.size() == 3) break;
                }
            }
            if (stocked.size() == 3 || !page.hasNext()) break;
        }
        assertEquals(3, stocked.size(), "At least three published products have price and stock");
        List<String> summary = new java.util.ArrayList<>();
        for (StorefrontItem item : stocked) {
            storefront.setCartQuantity(actor, retail.id(), item.skuId(), BigDecimal.ONE);
            try {
                var quote = storefront.previewCart(actor, retail.id(), null, book.id(), "", retail.currency(), "GB",
                        run.endDate());
                assertEquals(1, quote.lines().size());
                assertEquals(item.skuId(), quote.lines().getFirst().skuId());
                assertTrue(quote.targetMerchandiseNet().signum() > 0, item.sku());
            } finally {
                storefront.removeCartLine(actor, retail.id(), item.skuId());
            }
            summary.add(item.sku() + ": price " + prices.get(item.skuId()) + " " + retail.currency()
                    + ", available " + item.available());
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
                .filter(row -> row.code().equals("DEMO-MFG") || row.code().equals("DEMO-WHOLESALE"))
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
            int companyIndex = entity.code().equals("DEMO-MFG") ? 0 : 1;
            int expectedB2bOrders = expectedB2bSalesOrders(b2bOrderTarget(run.profile(), companyIndex)).values()
                    .stream().mapToInt(Integer::intValue).sum() - 3;
            assertEquals(expectedB2bOrders, b2bOrders, entity.code() + " B2B order count");
            evidence.add(entity.code() + ": " + b2bOrders + " B2B orders inside history dates on weekdays");
        }
        return List.copyOf(evidence);
    }

    /** Expected lifecycle counts for the profile allocation and each company's additional credit-held order. */
    static Map<String, Map<SalesOrderStatus, Integer>> expectedSalesOrderCounts(DemoProfile profile) {
        Map<SalesOrderStatus, Integer> retail = emptySalesOrderCounts();
        retail.put(SalesOrderStatus.DRAFT, 1);
        retail.put(SalesOrderStatus.ON_HOLD, 2);
        retail.put(SalesOrderStatus.FULFILLED, retailOrderTarget(profile) + 1);
        retail.put(SalesOrderStatus.OPEN, 1);
        Map<SalesOrderStatus, Integer> manufacturing = expectedB2bSalesOrders(b2bOrderTarget(profile, 0));
        Map<SalesOrderStatus, Integer> wholesale = expectedB2bSalesOrders(b2bOrderTarget(profile, 1));
        manufacturing = withAdditionalFulfilled(manufacturing, SerialSalesAssetHistoryPart.serialOrderCount(profile));
        wholesale = withAdditionalFulfilled(wholesale, SerialSalesAssetHistoryPart.serialOrderCount(profile));
        return Map.of("DEMO-MFG", manufacturing,
                "DEMO-WHOLESALE", wholesale,
                "DEMO-RETAIL", java.util.Collections.unmodifiableMap(retail));
    }

    /** Expected customer invoices by company, including manual stopped-payer and posted Subscription invoices. */
    static Map<String, Integer> expectedReceivableInvoiceCounts(Actor actor, DemoRun run,
            PlatformService platform, ReceivablesService receivables) {
        int serialOrders = SerialSalesAssetHistoryPart.serialOrderCount(run.profile());
        Map<String, Integer> result = new TreeMap<>(Map.of("DEMO-MFG", completedB2bOrders(run, 0) + serialOrders,
                "DEMO-WHOLESALE", completedB2bOrders(run, 1) + 6 + serialOrders,
                "DEMO-RETAIL", retailOrderTarget(run.profile()) + 1));
        long subscriptionInvoices = 0;
        for (LegalEntity entity : platform.legalEntities(actor).stream()
                .filter(row -> row.code().startsWith("DEMO-")).toList()) {
            int count = (int) invoicesForEntity(actor, receivables, entity.id()).stream()
                    .filter(invoice -> invoice.sourceType() == ReceivableInvoiceSourceType.SUBSCRIPTION
                            && invoice.status() == ReceivableInvoiceStatus.POSTED).count();
            subscriptionInvoices += count;
            result.compute(entity.code(), (code, salesInvoices) -> salesInvoices == null ? count : salesInvoices + count);
        }
        assertEquals(run.subscriptionInvoices(), subscriptionInvoices, "posted Subscription invoice manifest count");
        return java.util.Collections.unmodifiableMap(result);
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

    private static int retailOrderTarget(DemoProfile profile) {
        return (int) Math.round(profile.targets().salesOrders() * 0.45);
    }

    private static Map<SalesOrderStatus, Integer> expectedB2bSalesOrders(int target) {
        int newOrders = target - 2;
        int openOrders = Math.max(0, (int) Math.ceil((double) target * 2 / (52 * 2)) - 1);
        int drafts = Math.max(1, (int) Math.round(newOrders * 0.01));
        int fulfilled = newOrders - openOrders - drafts;
        Map<SalesOrderStatus, Integer> counts = emptySalesOrderCounts();
        counts.put(SalesOrderStatus.DRAFT, drafts + 1);
        counts.put(SalesOrderStatus.ON_HOLD, 2);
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

    private static Map<SalesOrderStatus, Integer> withAdditionalFulfilled(Map<SalesOrderStatus, Integer> current,
                                                                           int additional) {
        Map<SalesOrderStatus, Integer> counts = new EnumMap<>(SalesOrderStatus.class);
        counts.putAll(current);
        counts.merge(SalesOrderStatus.FULFILLED, additional, Integer::sum);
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