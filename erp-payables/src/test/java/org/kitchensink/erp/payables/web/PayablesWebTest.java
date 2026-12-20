// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.payables.internal.PayablesTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises payables screens and one administrator write with PRG. */
@SpringBootTest(classes = PayablesTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:payables_web;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration,"
                + "classpath:META-INF/kitchensink/inventory/db/migration,"
                + "classpath:META-INF/kitchensink/procurement/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class PayablesWebTest {
    @Autowired MockMvc mvc;

    /** Renders index/aging and posts settings update with redirect. */
    @Test
    void rendersPayablesWorkbenchAndSavesSettings() throws Exception {
        mvc.perform(get("/payables").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(containsString("Payables")))
                .andExpect(content().string(containsString("Match settings")));
        mvc.perform(get("/payables/aging").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("AP aging")));
        mvc.perform(get("/payables/proposals").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Payment proposals")));
        mvc.perform(get("/payables/statements").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supplier statement")));
        mvc.perform(post("/payables/settings").sessionAttr("persona", "admin")
                        .param("quantityTolerancePercent", "2.5")
                        .param("priceTolerancePercent", "1.0")
                        .param("approvalLimit", "5000.00"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/payables"));
        mvc.perform(get("/payables").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("5000.00")));
    }
}
