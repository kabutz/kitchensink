// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.web;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.pricing.internal.PricingTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Covers rendered pricing screens and the local form/PRG workflow. */
@SpringBootTest(classes = PricingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:pricing_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/catalog/db/migration,"
                + "classpath:META-INF/kitchensink/pricing/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(PricingTestCsrfAdvice.class)
class PricingWebTest {
    @Autowired MockMvc mvc;

    /** Renders the configuration and simulator workflows without external services. */
    @Test
    void rendersPricingScreensAndCreatesConfigurationWithPrg() throws Exception {
        mvc.perform(get("/pricing").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Pricing workbench")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Dated tax rules")));
        mvc.perform(get("/pricing/simulate").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Non-posting price simulator")));
        mvc.perform(post("/pricing/tax-categories").sessionAttr("persona", "admin")
                        .param("code", "WEB-TAX").param("name", "Web tax"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pricing#tax-fx"));
        mvc.perform(get("/pricing").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-TAX")));
    }
}
