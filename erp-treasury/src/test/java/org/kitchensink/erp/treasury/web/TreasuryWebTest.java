// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.treasury.internal.TreasuryTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises treasury screens and one administrator write with PRG. */
@SpringBootTest(classes = TreasuryTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:treasury_web;DB_CLOSE_DELAY=-1",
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
                + "classpath:META-INF/kitchensink/treasury/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(TreasuryTestCsrfAdvice.class)
class TreasuryWebTest {
    @Autowired MockMvc mvc;

    /** Renders treasury home/forecast and posts a bank account create with redirect. */
    @Test
    void rendersTreasuryWorkbenchAndCreatesBankAccount() throws Exception {
        mvc.perform(get("/treasury").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Treasury")))
                .andExpect(content().string(containsString("Never connects to a real bank")));
        mvc.perform(get("/treasury/forecast").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ILLUSTRATIVE")));
        mvc.perform(post("/treasury/accounts").sessionAttr("persona", "admin")
                        .param("code", "WEB-EUR")
                        .param("name", "Web Euro Account")
                        .param("currency", "EUR")
                        .param("ibanSimulated", "SIM00WEB000000000001"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/treasury/accounts/*"));
        mvc.perform(get("/treasury").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WEB-EUR")));
    }
}
