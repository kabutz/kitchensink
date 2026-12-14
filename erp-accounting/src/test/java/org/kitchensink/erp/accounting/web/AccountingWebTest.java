// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.web;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.internal.AccountingTestApplication;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    @Autowired AccountingService accounting;
    @Autowired PlatformService platform;

    /** Renders the chart/journal pages and posts an administrator-created account. */
    @Test
    void rendersAccountingWorkbenchAndCreatesAccountWithPrg() throws Exception {
        mvc.perform(get("/accounting").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("General ledger")))
                .andExpect(content().string(containsString("Cash")))
                .andExpect(content().string(containsString("Account mappings")))
                .andExpect(content().string(containsString("Post a batch")))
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

    /** Posts a batch through the local form and renders its linked journal details. */
    @Test
    void postsAndDisplaysAccountingBatch() throws Exception {
        Actor admin = platform.localActor("admin");
        if (platform.fiscalPeriods(admin, 1).stream().noneMatch(period -> period.name().equals("FY30"))) {
            platform.createFiscalPeriod(admin, 1, "FY30", LocalDate.of(2030, 1, 1), LocalDate.of(2030, 12, 31));
        }
        long cash = accounting.requireMappedAccount(admin, 1, AccountRole.CASH).id();
        long equity = accounting.createAccount(admin, 1, "WEB-BATCH-EQUITY", "Web batch equity",
                AccountType.EQUITY, null);
        var result = mvc.perform(post("/accounting/batches").sessionAttr("persona", "admin")
                        .param("reference", "WEB-BATCH").param("sourceType", "WEB-BATCH")
                        .param("sourceReference", "WEB-BATCH-1").param("date", "2030-06-15")
                        .param("description", "Web batch")
                        .param("journals", "WEB-JOURNAL|WEB|WEB-JOURNAL-1|Web journal|"
                                + cash + ":10.00:0:Cash;" + equity + ":0:10.00:Equity"))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        String redirect = result.getResponse().getRedirectedUrl();
        assertTrue(redirect.startsWith("/accounting/batch/"));
        mvc.perform(get(redirect).sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WEB-BATCH")))
                .andExpect(content().string(containsString("WEB-JOURNAL")));
    }
}
