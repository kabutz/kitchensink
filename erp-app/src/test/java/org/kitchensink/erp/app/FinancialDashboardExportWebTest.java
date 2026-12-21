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

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Verifies that Reporting exports the same authorized statements as its public query. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:financial_dashboard_export_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class FinancialDashboardExportWebTest {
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
    void servesThePublicSnapshotAsHtmlCsvAndPrintableHtml() throws Exception {
        LegalEntity entity = createEntity();
        Ledger ledger = createLedger(entity);
        post(entity, ledger, "EXPORT-PRIOR", DATE.minusDays(1),
                line(ledger.cash(), "40.00", "0.00", "Prior income"),
                line(ledger.revenue(), "0.00", "40.00", "Prior income"));
        post(entity, ledger, "EXPORT-INCOME", DATE,
                line(ledger.cash(), "300.00", "0.00", "Selected income"),
                line(ledger.revenue(), "0.00", "300.00", "Selected income"));
        post(entity, ledger, "EXPORT-EXPENSE", DATE,
                line(ledger.expense(), "50.00", "0.00", "Selected expense"),
                line(ledger.cash(), "0.00", "50.00", "Selected expense"));

        FinancialDashboard expected = reporting.financialDashboard(ADMIN, entity.id(), DATE, DATE, DATE);
        assertEquals(new BigDecimal("250.00"), expected.profitAndLoss().total());
        assertEquals(new BigDecimal("290.00"), expected.balanceSheet().rows().stream()
                .filter(row -> row.accountCode().equals("CURRENT-RESULT"))
                .findFirst().orElseThrow().amount());

        MockHttpSession session = session("admin", entity.id());
        String query = "?startsOn=" + DATE + "&amp;endsOn=" + DATE + "&amp;asOf=" + DATE;
        String page = mockMvc.perform(get("/reporting/financial-dashboard").session(session)
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/financial-dashboard"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/financial-dashboard.csv").session(session)
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/financial-dashboard/print").session(session)
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/financial-dashboard-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains(entity.name()));
        assertTrue(page.contains("Net result"));
        assertTrue(page.contains("250.00"));
        assertTrue(page.contains("Balance check"));
        assertTrue(page.contains("Cumulative through " + DATE));
        assertTrue(page.contains("financial-dashboard.csv" + query));
        assertTrue(page.contains("financial-dashboard/print" + query));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertTrue(csv.contains("NET_RESULT"));
        assertTrue(csv.contains("BALANCE_CHECK"));
        assertTrue(csv.contains("CURRENT-RESULT"));
        assertTrue(csv.contains("250.00"));
        assertTrue(csv.contains("290.00"));
        assertTrue(csv.contains("'=SUM(1,1)"));
        assertTrue(csv.contains("\"\"income\"\""));
        assertTrue(print.contains("CURRENT-RESULT"));
        assertTrue(print.contains("Balance check"));
        assertTrue(print.contains("Cumulative through " + DATE));
        assertFalse(print.contains("<script>alert(1)</script>"));
        assertFalse(print.contains("Source document"));
    }

    @Test
    void rejectsInvalidDatesAndEntitiesForEveryRepresentation() throws Exception {
        LegalEntity entity = createEntity();
        MockHttpSession adminSession = session("admin", entity.id());
        mockMvc.perform(get("/reporting/financial-dashboard")
                        .session(adminSession)
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.minusDays(1).toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isBadRequest());

        Ledger ledger = createLedger(entity);
        post(entity, ledger, "EXPORT-DENIED", DATE,
                line(ledger.cash(), "876.54", "0.00", "Forbidden entity income"),
                line(ledger.revenue(), "0.00", "876.54", "Forbidden entity income"));
        platform.setViewerEntityAccess(ADMIN, entity.id(), false);
        for (String path : List.of("/reporting/financial-dashboard.csv", "/reporting/financial-dashboard/print")) {
            MockHttpSession downloadSession = session("viewer", entity.id());
            String body = mockMvc.perform(get(path).session(downloadSession)
                            .param("startsOn", DATE.toString())
                            .param("endsOn", DATE.toString())
                            .param("asOf", DATE.toString()))
                    .andExpect(status().isForbidden())
                    .andReturn().getResponse().getContentAsString();
            assertFalse(body.contains("876.54"), path + " must not expose the forbidden entity's figures");
            assertEquals(entity.id(), downloadSession.getAttribute("entityId"));
        }

        MockHttpSession viewerSession = session("viewer", entity.id());
        String page = mockMvc.perform(get("/reporting/financial-dashboard").session(viewerSession)
                        .param("startsOn", DATE.toString())
                        .param("endsOn", DATE.toString())
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(page.contains("876.54"), "The dashboard must not expose the forbidden entity's figures");
        assertTrue(page.contains("The previously selected entity is no longer available; "
                + "the default entity is selected."));
        assertEquals(1L, viewerSession.getAttribute("entityId"));
    }

    private LegalEntity createEntity() {
        String code = "EXPORT-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Export web test " + code, "EUR");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }

    private Ledger createLedger(LegalEntity entity) {
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-EXPORT-WEB-" + entity.id(),
                LocalDate.of(2020, 1, 1), LocalDate.of(2040, 12, 31));
        return new Ledger(
                accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null),
                accounting.createAccount(ADMIN, entity.id(), "4000", "=SUM(1,1), \"income\"",
                        AccountType.REVENUE, null),
                accounting.createAccount(ADMIN, entity.id(), "6000", "<script>alert(1)</script>",
                        AccountType.EXPENSE, null));
    }

    private void post(LegalEntity entity, Ledger ledger, String reference, LocalDate postingDate,
                      JournalLineRequest... lines) {
        accounting.postBalanced(ADMIN, entity.id(), reference, "REPORT-EXPORT", reference,
                postingDate, reference, List.of(lines));
    }

    private static JournalLineRequest line(long account, String debit, String credit, String memo) {
        return new JournalLineRequest(account, new BigDecimal(debit), new BigDecimal(credit), null, memo);
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private record Ledger(long cash, long revenue, long expense) {
    }
}