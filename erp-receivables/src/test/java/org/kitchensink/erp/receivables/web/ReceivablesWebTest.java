// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.receivables.api.ManualInvoiceLineRequest;
import org.kitchensink.erp.receivables.api.ReceivablesService;
import org.kitchensink.erp.receivables.internal.ReceivablesTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises receivables screens and one administrator write with PRG. */
@SpringBootTest(classes = ReceivablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:receivables_web;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/quotations/db/migration,"
                + "classpath:META-INF/kitchensink/sales/db/migration,"
                + "classpath:META-INF/kitchensink/fulfillment/db/migration,"
                + "classpath:META-INF/kitchensink/receivables/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReceivablesWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2030, 6, 15);

    @Autowired MockMvc mvc;
    @Autowired CrmService crm;
    @Autowired PricingService pricing;
    @Autowired ReceivablesService receivables;

    /** Renders index/aging and posts payment-terms update with redirect. */
    @Test
    void rendersReceivablesWorkbenchAndSavesPaymentTerms() throws Exception {
        mvc.perform(get("/receivables").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(containsString("Receivables")))
                .andExpect(content().string(containsString("Payment terms")))
                .andExpect(content().string(containsString("Statements")))
                .andExpect(content().string(containsString("Dunning")))
                .andExpect(content().string(containsString("Create pro forma")));
        mvc.perform(get("/receivables/aging").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AR aging")));
        mvc.perform(post("/receivables/settings/terms").sessionAttr("persona", "admin")
                        .param("netDays", "45"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/receivables"));
        mvc.perform(get("/receivables").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("45")));
    }

    /** Renders statement and dunning screens for VIEWER. */
    @Test
    void rendersStatementAndDunningPages() throws Exception {
        mvc.perform(get("/receivables/statements").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Customer statement")));
        mvc.perform(get("/receivables/dunning").sessionAttr("persona", "viewer")
                        .param("asOf", "2030-06-15"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dunning simulation")))
                .andExpect(content().string(containsString("L1")));
    }

    /** Renders subscription invoice detail and lists its source with existing filters. */
    @Test
    void invoiceDetailAndListPreserveExistingFilters() throws Exception {
        long customerId = crm.createAccount(ADMIN, 1, "WEB-SUB-CUSTOMER", "Web Subscription Customer",
                AccountType.ORGANIZATION, null, "WEB-SUB-CUSTOMER-ID", null);
        pricing.createTaxCategory(ADMIN, 1, "WEB-SUB-VAT", "Web subscription VAT");
        pricing.createTaxRule(ADMIN, 1, "WEB-SUB-VAT", new BigDecimal("20"), false,
                LocalDate.of(2020, 1, 1), LocalDate.of(2099, 12, 31));
        String reference = "WEB-SUB-INVOICE";
        long invoiceId = receivables.createSubscriptionInvoice(
                ADMIN, 1, reference, "WEB-SUB-SOURCE-KEY", customerId,
                "EUR", DATE, "DE", List.of(new ManualInvoiceLineRequest(null, "Subscription service",
                        BigDecimal.ONE, new BigDecimal("100.00"), "WEB-SUB-VAT")));

        mvc.perform(get("/receivables/invoices/" + invoiceId).sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString(
                        "<title>Invoice " + reference + " · KitchenSink ERP</title>")));
        mvc.perform(get("/receivables").sessionAttr("persona", "viewer")
                        .param("text", reference).param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Source")))
                .andExpect(content().string(containsString("SUBSCRIPTION")))
                .andExpect(content().string(containsString(reference)));
    }
}
