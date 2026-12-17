// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.app;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.risk.api.OverdueBalance;
import org.kitchensink.erp.risk.api.RiskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** Verifies the production app exposes the real Risk overdue result in each Reporting representation. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.datasource.url=jdbc:h2:mem:overdue_balances_web_test;DB_CLOSE_DELAY=-1"
})
@AutoConfigureMockMvc
class OverdueBalancesWebTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();

    @Autowired MockMvc mockMvc;
    @Autowired PlatformService platform;
    @Autowired RiskService risk;
    @Autowired ReportingService reporting;

    /** Uses a no-invoice entity to verify every producer zero bucket is rendered and exported. */
    @Test
    void servesTheRealRiskBucketsAsHtmlCsvAndPrint() throws Exception {
        LegalEntity entity = createEmptyEntity();
        List<OverdueBalance> sourceRows = risk.overdue(ADMIN, entity.id(), DATE);
        var report = reporting.overdueBalances(ADMIN, entity.id(), DATE);

        assertEquals(10, sourceRows.size());
        assertEquals(sourceRows, report.balances());
        assertEquals(List.of("CURRENT", "DAYS_1_30", "DAYS_31_60", "DAYS_61_90", "DAYS_90_PLUS"),
                sourceRows.subList(0, 5).stream().map(OverdueBalance::bucketCode).toList());
        assertEquals(List.of("CURRENT", "DAYS_1_30", "DAYS_31_60", "DAYS_61_90", "DAYS_90_PLUS"),
                sourceRows.subList(5, 10).stream().map(OverdueBalance::bucketCode).toList());
        assertTrue(sourceRows.stream().allMatch(row -> row.amount().signum() == 0
                && row.documentCount() == 0));
        assertEquals(DATE, report.asOf());
        assertTrue(report.receivablesTotal().signum() == 0);
        assertTrue(report.payablesTotal().signum() == 0);

        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", entity.id());
        String page = mockMvc.perform(get("/reporting/overdue-balances")
                        .session(session).param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/overdue-balances"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/overdue-balances.csv")
                        .session(session).param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/overdue-balances/print")
                        .session(session).param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/overdue-balances-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("USD"));
        assertTrue(page.contains("0.00"));
        assertTrue(page.contains("DAYS_90_PLUS"));
        assertTrue(page.contains("not netted"));
        assertTrue(csv.contains("entityFunctionalCurrencyContext"));
        assertEquals(10, csv.lines().filter(line -> line.startsWith("BUCKET,")).count());
        assertTrue(csv.contains("TOTAL"));
        assertTrue(print.contains("USD"));
        assertTrue(print.contains("0.00"));
        assertTrue(print.contains("DAYS_90_PLUS"));
        assertTrue(print.contains("not netted"));
    }

    /** Creates an entity with no documents through Platform's public service. */
    private LegalEntity createEmptyEntity() {
        String code = "OVERDUE-WEB-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Overdue web test " + code, "USD");
        return platform.legalEntities(ADMIN).stream().filter(entity -> entity.code().equals(code))
                .findFirst().orElseThrow();
    }
}