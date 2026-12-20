// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.treasury.internal.TreasuryTestApplication;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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
class TreasuryWebTest {
    @Autowired MockMvc mvc;
    @Autowired PlatformService platform;

    /** Renders treasury home/forecast/charges/batches and posts account + charge creates. */
    @Test
    void rendersTreasuryWorkbenchAndCreatesBankAccount() throws Exception {
        Actor admin = platform.localActor("admin");
        if (platform.fiscalPeriods(admin, 1).stream().noneMatch(period -> period.name().equals("FY24"))) {
            platform.createFiscalPeriod(admin, 1, "FY24", LocalDate.of(2024, 1, 1),
                    LocalDate.of(2024, 12, 31));
        }
        mvc.perform(get("/treasury").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(containsString("Treasury")))
                .andExpect(content().string(containsString("Never connects to a real bank")))
                .andExpect(content().string(containsString("Charges")))
                .andExpect(content().string(containsString("Batches")))
                .andExpect(content().string(containsString("FX differences")))
                .andExpect(content().string(containsString("Preview")));
        mvc.perform(get("/treasury/forecast").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ILLUSTRATIVE")));
        mvc.perform(get("/treasury/charges").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Bank charges")));
        mvc.perform(get("/treasury/batches").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Payment batches")));
        mvc.perform(get("/treasury/fx-differences").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("FX / exchange differences")));
        String accountLocation = mvc.perform(post("/treasury/accounts").sessionAttr("persona", "admin")
                        .param("code", "WEB-EUR")
                        .param("name", "Web Euro Account")
                        .param("currency", "EUR")
                        .param("ibanSimulated", "SIM00WEB000000000001"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/treasury/accounts/*"))
                .andReturn().getResponse().getRedirectedUrl();
        String accountId = accountLocation.substring(accountLocation.lastIndexOf('/') + 1);
        mvc.perform(get("/treasury").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WEB-EUR")));
        mvc.perform(post("/treasury/charges").sessionAttr("persona", "admin")
                        .param("bankAccountId", accountId)
                        .param("reference", "WEB-CHG-1")
                        .param("sourceKey", "web-charge-1")
                        .param("amount", "12.50")
                        .param("chargeDate", "2024-06-01"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("/treasury/charges/*"));
        mvc.perform(get("/treasury/charges").sessionAttr("persona", "admin"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("WEB-CHG-1")));
        String csv = """
                bookingDate,valueDate,amount,currency,counterparty,reference,externalId
                2024-06-01,2024-06-01,10.00,EUR,Customer,WEB-PAY,EXT-WEB-1
                """;
        mvc.perform(post("/treasury/statements/preview").sessionAttr("persona", "viewer")
                        .param("bankAccountId", accountId)
                        .param("statementReference", "WEB-STMT-1")
                        .param("statementDate", "2024-06-01")
                        .param("openingBalance", "0.00")
                        .param("closingBalance", "10.00")
                        .param("csvContent", csv)
                        .param("sourceKey", "web-stmt-1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Statement CSV preview")))
                .andExpect(content().string(containsString("Yes")));
    }
}
