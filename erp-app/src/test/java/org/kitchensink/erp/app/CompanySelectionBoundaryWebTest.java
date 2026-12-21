// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountType;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies direct exports and print views retain the selected company boundary. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:company_selection_boundary_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class CompanySelectionBoundaryWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final String FORBIDDEN_FIGURE = "876.54";
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();
    private static final List<DirectRead> DIRECT_READS = List.of(
            new DirectRead("/accounting/reports.csv", Map.of("report", "trial-balance", "endsOn", DATE.toString())),
            new DirectRead("/reporting/project-margin.csv", Map.of("status", "ACTIVE", "page", "0")),
            new DirectRead("/reporting/financial-dashboard.csv", financialDashboardParameters()),
            new DirectRead("/reporting/inventory-aging.csv", Map.of("asOf", DATE.toString())),
            new DirectRead("/reporting/overdue-balances.csv", Map.of("asOf", DATE.toString())),
            new DirectRead("/quotations/1/proposal", Map.of()),
            new DirectRead("/receivables/invoices/1/print", Map.of()),
            new DirectRead("/reporting/project-margin/print", Map.of("status", "ACTIVE", "page", "0")),
            new DirectRead("/reporting/financial-dashboard/print", financialDashboardParameters()),
            new DirectRead("/reporting/inventory-aging/print", Map.of("asOf", DATE.toString())),
            new DirectRead("/reporting/overdue-balances/print", Map.of("asOf", DATE.toString())));

    @Autowired MockMvc mockMvc;
    @Autowired PlatformService platform;
    @Autowired AccountingService accounting;
    @Autowired ReportingService reporting;

    @Test
    void everyCsvAndPrintRouteRejectsAForbiddenSelectedCompanyWithoutReturningFigures() throws Exception {
        LegalEntity forbiddenEntity = createEntityWithFinancialFigure();
        platform.setViewerEntityAccess(ADMIN, forbiddenEntity.id(), false);

        for (DirectRead directRead : DIRECT_READS) {
            MockHttpSession session = session("viewer", forbiddenEntity.id());
            MockHttpServletRequestBuilder request = get(directRead.path()).session(session);
            directRead.parameters().forEach(request::param);
            MvcResult result = mockMvc.perform(request).andExpect(status().isForbidden()).andReturn();
            String body = result.getResponse().getContentAsString();

            assertFalse(body.contains(FORBIDDEN_FIGURE),
                    directRead.path() + " must not disclose the forbidden company's figures");
            assertEquals(forbiddenEntity.id(), session.getAttribute("entityId"),
                    directRead.path() + " must not replace the forbidden company selection");
        }
        assertEquals(11, DIRECT_READS.size(), "Keep every CSV and print route covered");
    }

    private LegalEntity createEntityWithFinancialFigure() {
        String code = "QA-CB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Company boundary test " + code, "EUR");
        LegalEntity entity = platform.legalEntities(ADMIN).stream()
                .filter(candidate -> candidate.code().equals(code)).findFirst().orElseThrow();
        platform.createFiscalPeriod(ADMIN, entity.id(), "FY-CB-" + entity.id(),
                DATE.minusYears(1), DATE.plusYears(1));
        long cash = accounting.createAccount(ADMIN, entity.id(), "1000", "Cash", AccountType.ASSET, null);
        long revenue = accounting.createAccount(ADMIN, entity.id(), "4000", "Revenue", AccountType.REVENUE, null);
        accounting.postBalanced(ADMIN, entity.id(), "QA-CB-J-" + entity.id(),
                "QA-EXPORT", "QA-CB-SRC-" + entity.id(), DATE,
                "Company boundary sentinel", List.of(
                        line(cash, FORBIDDEN_FIGURE, "0.00"),
                        line(revenue, "0.00", FORBIDDEN_FIGURE)));
        assertEquals(new BigDecimal(FORBIDDEN_FIGURE),
                reporting.financialDashboard(ADMIN, entity.id(), DATE, DATE, DATE).profitAndLoss().total());
        return entity;
    }

    private static JournalLineRequest line(long accountId, String debit, String credit) {
        return new JournalLineRequest(accountId, new BigDecimal(debit), new BigDecimal(credit), null,
                "Company boundary sentinel");
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

    private static Map<String, String> financialDashboardParameters() {
        return Map.of("startsOn", DATE.toString(), "endsOn", DATE.toString(), "asOf", DATE.toString());
    }

    private record DirectRead(String path, Map<String, String> parameters) {
    }
}