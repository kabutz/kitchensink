// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountRole;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.internal.AccountingTestApplication;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
@Transactional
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
                .andExpect(content().string(containsString("class=\"ks-app-shell\"")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(containsString("Cash")))
                .andExpect(content().string(containsString("Account mappings")))
                .andExpect(content().string(containsString("Post a batch")))
                .andExpect(content().string(containsString("ACCOUNTS_RECEIVABLE")))
                .andExpect(content().string(containsString("PAYROLL_EXPENSE")))
                .andExpect(content().string(containsString("ILLUSTRATIVE_PAYROLL_WITHHOLDING_PAYABLE")))
                .andExpect(content().string(containsString("NET_PAYROLL_PAYABLE")))
                .andExpect(content().string(containsString("EMPLOYEE_REIMBURSEMENT_EXPENSE")))
                .andExpect(content().string(containsString("EMPLOYEE_REIMBURSEMENT_PAYABLE")))
                .andExpect(content().string(containsString("6100")));
        mvc.perform(get("/accounting/reports").sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Financial statements")))
                .andExpect(content().string(containsString("Balance check:")));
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

    /** Exports live authorized reports and rejects invalid requests or inaccessible entities. */
    @Test
    void exportsReportsWithExactReversalTotalsAndViewerEntityAuthorization() throws Exception {
        Actor admin = platform.localActor("admin");
        LocalDate startsOn = LocalDate.of(2099, 2, 10);
        LocalDate endsOn = startsOn.plusDays(1);
        if (platform.fiscalPeriods(admin, 1).stream().noneMatch(period -> period.name().equals("CSV-WEB-2099"))) {
            platform.createFiscalPeriod(admin, 1, "CSV-WEB-2099", LocalDate.of(2099, 1, 1),
                    LocalDate.of(2099, 12, 31));
        }
        long cash = accounting.requireMappedAccount(admin, 1, AccountRole.CASH).id();
        long revenue = accounting.requireMappedAccount(admin, 1, AccountRole.REVENUE).id();
        List<JournalLineRequest> lines = List.of(
                new JournalLineRequest(cash, new BigDecimal("11.23"), BigDecimal.ZERO, null, "CSV receipt"),
                new JournalLineRequest(revenue, BigDecimal.ZERO, new BigDecimal("11.23"), null, "CSV income"));
        long original = accounting.postBalanced(admin, 1, "CSV-WEB-ORIGINAL", "CSV-WEB", "CSV-WEB-SOURCE",
                startsOn, "CSV report source", lines);
        assertEquals(original, accounting.postBalanced(admin, 1, "CSV-WEB-ORIGINAL", "CSV-WEB", "CSV-WEB-SOURCE",
                startsOn, "CSV report source", lines));
        accounting.createDraft(admin, 1, "CSV-WEB-DRAFT", "MANUAL", "CSV-WEB-DRAFT", startsOn,
                "Draft excluded from reports", List.of(
                        new JournalLineRequest(cash, new BigDecimal("91.17"), BigDecimal.ZERO, null, "Draft cash"),
                        new JournalLineRequest(revenue, BigDecimal.ZERO, new BigDecimal("91.17"), null,
                                "Draft income")));
        accounting.reverseJournal(admin, 1, original, "CSV-WEB-REVERSAL", endsOn, "CSV export reversal");

        String trialBalance = mvc.perform(get("/accounting/reports.csv")
                        .param("report", "trial-balance").param("endsOn", endsOn.toString())
                        .sessionAttr("persona", "viewer"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("text/csv;charset=UTF-8"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(header().string("Content-Disposition",
                        containsString("trial-balance-1-2099-02-11.csv")))
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        assertTrue(trialBalance.contains(
                "TOTAL,1,\"EUR\",\"2099-02-11\",,,\"Totals\",,22.46,22.46,0.00,0.00"), trialBalance);
        assertFalse(trialBalance.contains("91.17"), trialBalance);

        String profitAndLoss = mvc.perform(get("/accounting/reports.csv")
                        .param("report", "profit-and-loss").param("startsOn", startsOn.toString())
                        .param("endsOn", endsOn.toString()).sessionAttr("persona", "viewer"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(profitAndLoss.contains(
                "NET_RESULT,1,\"EUR\",\"2099-02-10\",\"2099-02-11\",,,\"Net income\",0.00"),
                profitAndLoss);

        String balanceSheet = mvc.perform(get("/accounting/reports.csv")
                        .param("report", "balance-sheet").param("endsOn", endsOn.toString())
                        .sessionAttr("persona", "viewer"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(balanceSheet.contains(
                "BALANCE_CHECK,1,\"EUR\",\"\",\"2099-02-11\",,,\"Balance check\",0.00"), balanceSheet);

        mvc.perform(get("/accounting/reports.csv").param("report", "unknown")
                        .sessionAttr("persona", "viewer"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/accounting/reports.csv").param("report", "profit-and-loss")
                        .param("startsOn", endsOn.toString()).param("endsOn", startsOn.toString())
                        .sessionAttr("persona", "viewer"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/accounting/reports.csv").param("report", "trial-balance")
                        .param("endsOn", "not-a-date").sessionAttr("persona", "viewer"))
                .andExpect(status().isBadRequest());

        platform.createLegalEntity(admin, "CSV-WEB-PRIVATE", "Private CSV entity", "USD");
        long privateEntity = platform.legalEntities(admin).stream()
                .filter(entity -> entity.code().equals("CSV-WEB-PRIVATE"))
                .findFirst().orElseThrow().id();
        String selectedEntityCsv = mvc.perform(get("/accounting/reports.csv")
                        .param("report", "trial-balance").param("endsOn", endsOn.toString())
                        .sessionAttr("persona", "admin").sessionAttr("entityId", privateEntity))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(selectedEntityCsv.contains("TOTAL," + privateEntity
                + ",\"USD\",\"2099-02-11\",,,\"Totals\",,0.00,0.00,0.00,0.00"), selectedEntityCsv);
        platform.createLocalPersona(admin, "csv-limited", "CSV Limited Viewer", Actor.Role.VIEWER);
        mvc.perform(get("/accounting/reports.csv").param("report", "trial-balance")
                        .param("endsOn", endsOn.toString()).sessionAttr("persona", "csv-limited")
                        .sessionAttr("entityId", privateEntity))
                .andExpect(status().isForbidden());
    }
}
