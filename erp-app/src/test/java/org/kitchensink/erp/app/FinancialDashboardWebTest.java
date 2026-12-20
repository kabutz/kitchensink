// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.FinancialDashboard;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies that the dashboard renders authoritative, entity-scoped ledger results. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:financial_dashboard_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class FinancialDashboardWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired
    MockMvc mockMvc;

    @Autowired
    PlatformService platform;

    @Autowired
    AccountingService accounting;

    @Autowired
    ReportingService reporting;

    @Test
    void rendersSourceStatementsWithDistinctPnlAndCumulativeResultScopes() throws Exception {
        LegalEntity entity = createEntity();
        Ledger ledger = createLedger(entity);
        post(entity, ledger, "DASHBOARD-PRIOR", DATE.minusDays(1),
                line(ledger.cash(), "40.00", "0.00", "Prior income"),
                line(ledger.revenue(), "0.00", "40.00", "Prior income"));
        post(entity, ledger, "DASHBOARD-INCOME", DATE,
                line(ledger.cash(), "300.00", "0.00", "Selected income"),
                line(ledger.revenue(), "0.00", "300.00", "Selected income"));
        post(entity, ledger, "DASHBOARD-EXPENSE", DATE,
                line(ledger.expense(), "50.00", "0.00", "Selected expense"),
                line(ledger.cash(), "0.00", "50.00", "Selected expense"));

        FinancialDashboard expected = reporting.financialDashboard(ADMIN, entity.id(), DATE, DATE, DATE);
        assertEquals(new BigDecimal("250.00"), expected.profitAndLoss().total());
        var currentResult = expected.balanceSheet().rows().stream()
                .filter(row -> row.accountCode().equals("CURRENT-RESULT"))
                .findFirst().orElseThrow();

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", ADMIN.id());
        session.setAttribute("entityId", entity.id());
        String html = mockMvc.perform(get("/dashboard").session(session)
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertTrue(html.contains(entity.name()));
        assertTrue(html.contains(expected.profitAndLoss().total().toPlainString()));
        assertTrue(html.contains(expected.profitAndLoss().currency() + " 300.00"));
        assertTrue(html.contains(expected.profitAndLoss().currency() + " -50.00"));
        assertTrue(html.contains("Balance check"));
        assertTrue(html.contains("Balanced"));
        assertTrue(html.contains(expected.balanceSheet().currency() + " 0.00"));
        assertTrue(html.contains("<td>CURRENT-RESULT</td>"));
        assertTrue(html.contains("Cumulative through " + DATE));
        assertTrue(html.contains(currentResult.amount().toPlainString()));
        assertTrue(html.contains("Not yet reported"));
        assertTrue(html.contains("Revenue YTD"));
        assertFalse(html.contains("<h3>Revenue YTD</h3>"));
        assertFalse(html.contains("Total assets"));
        assertFalse(html.contains("No reporting data is available"));
    }

    @Test
    void rejectsInvalidFinancialDateRanges() throws Exception {
        mockMvc.perform(get("/dashboard")
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.minusDays(1).toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isBadRequest());
    }

    private LegalEntity createEntity() {
        String code = "DASHBOARD-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Dashboard web test " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private Ledger createLedger(LegalEntity entity) {
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-DASHBOARD-WEB-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE, null),
                accounting.createAccount(ADMIN, entity.id(), "6000", "Expense", AccountType.EXPENSE, null));
    }

    private void post(LegalEntity entity, Ledger ledger, String reference, LocalDate postingDate,
                      JournalLineRequest... lines) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "DASHBOARD-WEB-TEST", reference,
                postingDate, reference, List.of(lines));
    }

    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    private record Ledger(long cash, long revenue, long expense) {
    }
}