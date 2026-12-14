// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.risk.internal.RiskTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises risk screens and one administrator write with PRG. */
@SpringBootTest(classes = RiskTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:risk_web;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/receivables/db/migration,"
                + "classpath:META-INF/kitchensink/payables/db/migration,"
                + "classpath:META-INF/kitchensink/treasury/db/migration,"
                + "classpath:META-INF/kitchensink/risk/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(RiskTestCsrfAdvice.class)
class RiskWebTest {
    @Autowired MockMvc mvc;

    /** Renders risk home/FX/obsolete and posts a risk item create with redirect. */
    @Test
    void rendersRiskWorkbenchAndCreatesItem() throws Exception {
        mvc.perform(get("/risk").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Risk")))
                .andExpect(content().string(containsString("illustrative")))
                .andExpect(content().string(containsString("FX sensitivity")))
                .andExpect(content().string(containsString("Obsolete inventory")));
        mvc.perform(get("/risk/concentration").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Supplier concentration")));
        mvc.perform(get("/risk/fx").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FX sensitivity")));
        mvc.perform(get("/risk/obsolete").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Obsolete inventory")));
        mvc.perform(post("/risk/items").sessionAttr("persona", "admin")
                        .param("category", "CREDIT")
                        .param("title", "Web risk item")
                        .param("description", "Created from web test")
                        .param("inherentLikelihood", "40")
                        .param("inherentImpact", "50"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/risk/items/*"));
        mvc.perform(get("/risk").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Web risk item")));
    }
}
