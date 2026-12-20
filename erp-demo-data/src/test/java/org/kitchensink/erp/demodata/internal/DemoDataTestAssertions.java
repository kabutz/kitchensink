// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.kitchensink.erp.catalog.api.CatalogPage;
import org.kitchensink.erp.catalog.api.CatalogSku;
import org.kitchensink.erp.crm.api.CrmAccount;
import org.kitchensink.erp.crm.api.CrmAccountPage;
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
    private static final Set<String> COUNTABLE_TABLES = Set.of("catalog_sku", "catalog_category", "workforce_employee");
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