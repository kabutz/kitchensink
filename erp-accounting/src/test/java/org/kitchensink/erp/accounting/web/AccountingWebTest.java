// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.web;

import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.internal.AccountingTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Exercises accounting screens and local form/redirect workflows. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_web_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
@Import(AccountingTestCsrfAdvice.class)
class AccountingWebTest {
    @Autowired MockMvc mvc;

    /** Renders the chart/journal pages and posts an administrator-created account. */
    @Test
    void rendersAccountingWorkbenchAndCreatesAccountWithPrg() throws Exception {
        mvc.perform(get("/accounting").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("General ledger")))
                .andExpect(content().string(containsString("Cash")))
                .andExpect(content().string(containsString("Account mappings")))
                .andExpect(content().string(containsString("ACCOUNTS_RECEIVABLE")));
        mvc.perform(get("/accounting/reports").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Financial statements")));
        mvc.perform(get("/accounting/accruals").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Recurring accrual schedules")));
        mvc.perform(post("/accounting/accounts").sessionAttr("persona", "admin")
                        .param("code", "WEB-ACCOUNT").param("name", "Web account").param("type", "ASSET"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/accounting"));
        mvc.perform(get("/accounting").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WEB-ACCOUNT")));
    }
}
