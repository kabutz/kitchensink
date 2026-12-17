// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.internal;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.reporting.api.OverdueBalancesReport;
import org.kitchensink.erp.reporting.api.ReportingService;
import org.kitchensink.erp.risk.api.OverdueBalance;
import org.kitchensink.erp.risk.api.RiskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Verifies Risk delegation, separate totals, selected-entity security, and matching report representations. */
@SpringBootTest(classes = ReportingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:reporting_overdue_balances_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class ReportingOverdueBalancesTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2031, 2, 3);
    private static final String ZONE = "Pacific/Kiritimati";
    private static final AtomicInteger ENTITY_SEQUENCE = new AtomicInteger();
    private static final String LIMITATION_NOTE = "Amounts are producer-reported open balances with no "
            + "currency conversion. Legacy foreign-currency invoices may exist; AR and AP are shown separately "
            + "and are not netted.";

    @Autowired private MockMvc mockMvc;
    @Autowired private PlatformService platform;
    @Autowired private ReportingService reporting;
    @Autowired private RiskService risk;

    /** Clears interactions from previous cases sharing this Spring test context. */
    @BeforeEach
    void resetRiskService() {
        reset(risk);
    }

    /** Retains every Risk row and sums its AR and AP amounts independently in a read snapshot. */
    @Test
    void delegatesExactRowsAndComputesSeparateTotalsInsideRepeatableRead() {
        LegalEntity entity = createEntity("EUR");
        List<OverdueBalance> sourceRows = bucketRows();
        when(risk.overdue(ADMIN, entity.id(), DATE)).thenAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertEquals(Connection.TRANSACTION_REPEATABLE_READ,
                    TransactionSynchronizationManager.getCurrentTransactionIsolationLevel());
            return sourceRows;
        });

        OverdueBalancesReport report = reporting.overdueBalances(ADMIN, entity.id(), DATE);

        assertEquals(entity, report.entity());
        assertEquals(DATE, report.asOf());
        assertEquals(sourceRows, report.balances());
        assertEquals(sourceRows.subList(0, 5), report.receivables());
        assertEquals(sourceRows.subList(5, 10), report.payables());
        assertEquals(new BigDecimal("150.00"), report.receivablesTotal());
        assertEquals(new BigDecimal("100.00"), report.payablesTotal());
        assertEquals(3L, report.receivablesDocumentCount());
        assertEquals(2L, report.payablesDocumentCount());
        assertEquals("1–30 days past due", report.bucketLabel(sourceRows.get(1)));
        assertEquals("More than 90 days past due", report.bucketLabel(new OverdueBalance(
                "AP", "DAYS_90_PLUS", BigDecimal.ZERO, 0)));
        assertEquals("FUTURE_BUCKET", report.bucketLabel(new OverdueBalance(
                "AP", "FUTURE_BUCKET", BigDecimal.ZERO, 0)));
        assertEquals(LIMITATION_NOTE, report.limitationNote());
        assertThrows(UnsupportedOperationException.class,
                () -> report.balances().add(sourceRows.getFirst()));
        verify(risk).overdue(ADMIN, entity.id(), DATE);
        verifyNoMoreInteractions(risk);
    }

    /** Missing dates and inaccessible entities fail before Risk is queried. */
    @Test
    void rejectsMissingDateAndInaccessibleEntity() {
        LegalEntity entity = createEntity("GBP");

        assertThrows(IllegalArgumentException.class, () -> reporting.overdueBalances(ADMIN, entity.id(), null));
        platform.setViewerEntityAccess(ADMIN, entity.id(), false);
        assertThrows(SecurityException.class, () -> reporting.overdueBalances(VIEWER, entity.id(), DATE));

        verifyNoInteractions(risk);
    }

    /** HTML, CSV and print share the session entity, date, exact rows, totals and limitation. */
    @Test
    void rendersSelectedEntityAsHtmlCsvAndPrintWithFormulaSafeText() throws Exception {
        LegalEntity selected = createEntity("GBP");
        LegalEntity other = createEntity("USD");
        platform.setEntityTimeZone(ADMIN, selected.id(), ZONE);
        platform.renameLegalEntity(ADMIN, selected.id(), "=SUM(1,1), <script>alert(1)</script>");
        when(risk.overdue(eq(VIEWER), eq(selected.id()), any(LocalDate.class))).thenReturn(bucketRows());
        MockHttpSession session = session("viewer", selected.id());

        LocalDate dateBeforeRequest = LocalDate.now(ZoneId.of(ZONE));
        String defaultPage = mockMvc.perform(get("/reporting/overdue-balances")
                        .session(session)
                        .param("entityId", Long.toString(other.id())))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/overdue-balances"))
                .andReturn().getResponse().getContentAsString();
        LocalDate dateAfterRequest = LocalDate.now(ZoneId.of(ZONE));
        LocalDate defaultDate = defaultPage.contains(dateBeforeRequest.toString())
                ? dateBeforeRequest : dateAfterRequest;
        assertTrue(defaultPage.contains(defaultDate.toString()));
        verify(risk).overdue(VIEWER, selected.id(), defaultDate);

        clearInvocations(risk);
        String page = mockMvc.perform(get("/reporting/overdue-balances")
                        .session(session)
                        .param("entityId", Long.toString(other.id()))
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/overdue-balances"))
                .andReturn().getResponse().getContentAsString();
        String csv = mockMvc.perform(get("/reporting/overdue-balances.csv")
                        .session(session)
                        .param("entityId", Long.toString(other.id()))
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andReturn().getResponse().getContentAsString();
        String print = mockMvc.perform(get("/reporting/overdue-balances/print")
                        .session(session)
                        .param("entityId", Long.toString(other.id()))
                        .param("asOf", DATE.toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("reporting/overdue-balances-print"))
                .andReturn().getResponse().getContentAsString();

        assertTrue(page.contains("=SUM(1,1)"));
        assertTrue(page.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertFalse(page.contains("<script>alert(1)</script>"));
        assertFalse(page.contains(other.name()));
        assertTrue(page.contains("Functional currency context (not applied to producer amounts):"));
        assertTrue(page.contains("150.00"));
        assertTrue(page.contains("100.00"));
        assertTrue(page.contains("0.00"));
        assertTrue(page.contains("Accounts receivable (AR)"));
        assertTrue(page.contains("Accounts payable (AP)"));
        assertTrue(page.contains("CURRENT"));
        assertTrue(page.contains("DAYS_1_30"));
        assertTrue(page.contains("1–30 days past due"));
        assertTrue(page.contains("Legacy foreign-currency invoices may exist"));
        assertTrue(page.contains("overdue-balances.csv?asOf=" + DATE));
        assertTrue(csv.contains("entityFunctionalCurrencyContext"));
        assertEquals(10, csv.lines().filter(line -> line.startsWith("BUCKET,")).count());
        assertTrue(csv.contains("\"'=SUM(1,1), <script>alert(1)</script>\""));
        assertTrue(csv.contains("\"1–30 days past due\""));
        assertTrue(csv.contains("150.00"));
        assertTrue(csv.contains("100.00"));
        assertTrue(csv.contains("not netted"));
        assertTrue(print.contains("=SUM(1,1)"));
        assertTrue(print.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertTrue(print.contains("Functional currency context (not applied to producer amounts):"));
        assertTrue(print.contains("150.00"));
        assertTrue(print.contains("100.00"));
        assertTrue(print.contains("DAYS_90_PLUS"));
        assertTrue(print.contains("not netted"));
        verify(risk, org.mockito.Mockito.times(3)).overdue(VIEWER, selected.id(), DATE);
        verifyNoMoreInteractions(risk);
    }

    /** A zero-valued producer result remains zero and has no invented bucket rows. */
    @Test
    void preservesEmptyRiskResultAndZeroTotals() {
        LegalEntity entity = createEntity("USD");
        when(risk.overdue(ADMIN, entity.id(), DATE)).thenReturn(List.of());

        OverdueBalancesReport report = reporting.overdueBalances(ADMIN, entity.id(), DATE);

        assertTrue(report.balances().isEmpty());
        assertTrue(report.receivables().isEmpty());
        assertTrue(report.payables().isEmpty());
        assertEquals(BigDecimal.ZERO, report.receivablesTotal());
        assertEquals(BigDecimal.ZERO, report.payablesTotal());
        assertEquals(0L, report.receivablesDocumentCount());
        assertEquals(0L, report.payablesDocumentCount());
        String csv = OverdueBalancesCsv.render(report);
        assertEquals(0, csv.lines().filter(line -> line.startsWith("BUCKET,")).count());
        assertTrue(csv.contains("TOTAL,"));
    }

    /** CSV text escaping covers formulas, leading controls/whitespace, BOMs, empty cells, and quotes. */
    @Test
    void csvTextEscapingProtectsSpreadsheetCells() {
        assertEquals("\"plain text\"", OverdueBalancesCsv.text("plain text"));
        assertEquals("\"\"", OverdueBalancesCsv.text(""));
        assertEquals("\"\"", OverdueBalancesCsv.text(null));
        assertEquals("\"'=SUM(1,1)\"", OverdueBalancesCsv.text("=SUM(1,1)"));
        for (String prefix : List.of("+", "-", "@")) {
            assertEquals("\"'" + prefix + "1\"", OverdueBalancesCsv.text(prefix + "1"));
        }
        assertEquals("\"'  =SUM(1,1)\"", OverdueBalancesCsv.text("  =SUM(1,1)"));
        assertEquals("\"'\tformula\"", OverdueBalancesCsv.text("\tformula"));
        assertEquals("\"'\uFEFF=SUM(1,1)\"", OverdueBalancesCsv.text("\uFEFF=SUM(1,1)"));
        assertEquals("\"a\"\"b\"", OverdueBalancesCsv.text("a\"b"));
        assertThrows(NullPointerException.class, () -> OverdueBalancesCsv.render(null));
    }

    /** Denies every representation for an inaccessible session entity and rejects malformed dates. */
    @Test
    void deniesWebRepresentationsAndRejectsMalformedDate() throws Exception {
        LegalEntity entity = createEntity("EUR");
        MockHttpSession session = session("viewer", entity.id());
        List<String> paths = List.of("/reporting/overdue-balances", "/reporting/overdue-balances.csv",
                "/reporting/overdue-balances/print");

        for (String path : paths) {
            mockMvc.perform(get(path).session(session).param("asOf", "not-a-date"))
                    .andExpect(status().isBadRequest());
        }
        platform.setViewerEntityAccess(ADMIN, entity.id(), false);
        for (String path : paths) {
            mockMvc.perform(get(path).session(session).param("asOf", DATE.toString()))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(risk);
    }

    /** Creates an entity and grants the selected viewer explicit read access. */
    private LegalEntity createEntity(String currency) {
        String code = "REPORT-OVERDUE-" + ENTITY_SEQUENCE.incrementAndGet();
        platform.createLegalEntity(ADMIN, code, "Overdue test " + code, currency);
        LegalEntity entity = platform.legalEntities(ADMIN).stream().filter(candidate -> candidate.code().equals(code))
                .findFirst().orElseThrow();
        platform.setViewerEntityAccess(ADMIN, entity.id(), true);
        return entity;
    }

    /** Provides fixed producer rows with nonzero and zero AR and AP buckets. */
    private static List<OverdueBalance> bucketRows() {
        return List.of(
                new OverdueBalance("AR", "CURRENT", new BigDecimal("100.00"), 2),
                new OverdueBalance("AR", "DAYS_1_30", new BigDecimal("50.00"), 1),
                new OverdueBalance("AR", "DAYS_31_60", new BigDecimal("0.00"), 0),
                new OverdueBalance("AR", "DAYS_61_90", new BigDecimal("0.00"), 0),
                new OverdueBalance("AR", "DAYS_90_PLUS", new BigDecimal("0.00"), 0),
                new OverdueBalance("AP", "CURRENT", new BigDecimal("75.00"), 1),
                new OverdueBalance("AP", "DAYS_1_30", new BigDecimal("25.00"), 1),
                new OverdueBalance("AP", "DAYS_31_60", new BigDecimal("0.00"), 0),
                new OverdueBalance("AP", "DAYS_61_90", new BigDecimal("0.00"), 0),
                new OverdueBalance("AP", "DAYS_90_PLUS", new BigDecimal("0.00"), 0));
    }

    /** Creates a local persona and selected-entity session for Reporting routes. */
    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }
}