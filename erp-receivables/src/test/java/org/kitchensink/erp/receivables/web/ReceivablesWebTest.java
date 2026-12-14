// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.receivables.internal.ReceivablesTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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
@Import(ReceivablesTestCsrfAdvice.class)
class ReceivablesWebTest {
    @Autowired MockMvc mvc;

    /** Renders index/aging and posts payment-terms update with redirect. */
    @Test
    void rendersReceivablesWorkbenchAndSavesPaymentTerms() throws Exception {
        mvc.perform(get("/receivables").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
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
}
