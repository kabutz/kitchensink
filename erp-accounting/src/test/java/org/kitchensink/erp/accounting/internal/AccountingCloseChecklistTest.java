// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.accounting.api.AccountingService;
import org.kitchensink.erp.accounting.api.JournalLineRequest;
import org.kitchensink.erp.accounting.api.CloseChecklistStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.web.servlet.MockMvc;

/** Verifies read-only close checks and exact source-to-Accounting-journal drilldown. */
@SpringBootTest(classes = AccountingTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:accounting_close_checklist_test;DB_CLOSE_DELAY=-1",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/accounting/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class AccountingCloseChecklistTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate DATE = LocalDate.of(2040, 5, 20);
    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired private MockMvc mockMvc;
    @Autowired private AccountingService accounting;
    @Autowired private PlatformService platform;

    private long fiscalPeriodId;
    private String suffix;

    /** Creates one open Platform period for the read-only checklist assertions. */
    @BeforeEach
    void createFiscalPeriod() {
        suffix = Integer.toString(RUN.incrementAndGet());
        String periodName = "ACCT-CHECK-2040";
        if (platform.fiscalPeriods(ADMIN, 1).stream().noneMatch(period -> period.name().equals(periodName))) {
            platform.createFiscalPeriod(ADMIN, 1, periodName, LocalDate.of(2040, 1, 1),
                    LocalDate.of(2040, 12, 31));
        }
        fiscalPeriodId = platform.fiscalPeriods(ADMIN, 1).stream()
                .filter(period -> period.name().equals(periodName)).findFirst().orElseThrow().id();
    }

    /** Shows real draft blockers, exact source journals, and that reading never closes either period. */
    @Test
    void reportsDraftBlockersAndExactSourceJournalsWithoutMutatingCloseState() throws Exception {
        List<Long> accountIds = accounting.accounts(ADMIN, 1, false).stream().map(account -> account.id()).toList();
        long draftId = accounting.createDraft(ADMIN, 1, "CHECK-DRAFT-" + suffix, "MANUAL",
                "CHECK-DRAFT-SOURCE-" + suffix, DATE, "Checklist draft",
                balancedLines(accountIds, "Checklist draft"));
        long postedId = accounting.postBalanced(ADMIN, 1, "CHECK-POSTED-" + suffix, "MANUAL",
                "CHECK-SOURCE-" + suffix, DATE, "Checklist posted journal",
                balancedLines(accountIds, "Checklist posted"));

        var checklist = accounting.periodCloseChecklist(ADMIN, 1, fiscalPeriodId, 0, 1);

        assertEquals(CloseChecklistStatus.DRAFT_JOURNALS_REMAIN, checklist.status());
        assertEquals(1L, checklist.draftJournalCount());
        assertEquals(1L, checklist.postedJournalCount());
        assertTrue(checklist.journalPage().hasNext());
        assertFalse(checklist.period().closed());
        assertNull(checklist.accountingClose());
        assertFalse(checklist.workflowEvidenceAvailable());
        assertTrue(checklist.workflowEvidenceNote().contains("No Workflow close/job evidence adapter is available"));

        var drilldown = accounting.sourceJournals(ADMIN, 1, "MANUAL", "CHECK-SOURCE-" + suffix, 0, 10);
        assertEquals(1L, drilldown.totalJournalCount());
        assertEquals("MANUAL", drilldown.sourceType());
        assertEquals("CHECK-SOURCE-" + suffix, drilldown.sourceReference());
        assertEquals(postedId, drilldown.journals().entries().getFirst().id());
        assertFalse(drilldown.ownerEvidenceAvailable());
        assertTrue(drilldown.limitationNote().contains("No Workflow close/job evidence adapter is available"));
        assertTrue(accounting.sourceJournals(ADMIN, 1, "MANUAL", "MISSING-" + suffix, 0, 10)
                .journals().entries().isEmpty());

        MockHttpSession session = session("admin", 1);
        String indexTemplate = new ClassPathResource(
                "META-INF/kitchensink/templates/accounting/index.html").getContentAsString(StandardCharsets.UTF_8);
        assertTrue(indexTemplate.contains("/accounting/periods/{id}/checklist"));
        String checklistPage = mockMvc.perform(get("/accounting/periods/" + fiscalPeriodId + "/checklist")
                        .session(session).param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("accounting/close-checklist"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(checklistPage.contains("Draft journals: <span>1</span>"));
        assertTrue(checklistPage.contains("/accounting/source-journals?sourceType=MANUAL"));
        assertTrue(checklistPage.contains("do not establish cross-module close completeness"));
        assertFalse(checklistPage.contains("Close period now"));
        String sourcePage = mockMvc.perform(get("/accounting/source-journals").session(session)
                        .param("sourceType", "MANUAL").param("sourceReference", "CHECK-SOURCE-" + suffix))
                .andExpect(status().isOk())
                .andExpect(view().name("accounting/source-journals"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(sourcePage.contains("CHECK-POSTED-" + suffix));
        assertTrue(sourcePage.contains("No source-owner evidence adapter is registered"));

        accounting.cancelDraft(ADMIN, 1, draftId, "Checklist cancellation for regression test");
        var clear = accounting.periodCloseChecklist(ADMIN, 1, fiscalPeriodId, 0, 10);
        assertEquals(CloseChecklistStatus.ACCOUNTING_CHECKS_CLEAR, clear.status());
        assertEquals(0L, clear.draftJournalCount());
        assertNull(clear.accountingClose());
        assertFalse(clear.workflowEvidenceAvailable());
    }

    /** Invalid page bounds and inaccessible entity scope fail without exposing journal data. */
    @Test
    void rejectsInvalidPagingAndInaccessibleSourceQueries() {
        assertThrows(IllegalArgumentException.class,
                () -> accounting.periodCloseChecklist(ADMIN, 1, fiscalPeriodId, -1, 20));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.periodCloseChecklist(ADMIN, 1, fiscalPeriodId, 0, 101));
        assertThrows(IllegalArgumentException.class,
                () -> accounting.sourceJournals(ADMIN, 1, "bad/type", "SOURCE", 0, 20));

        platform.createLegalEntity(ADMIN, "CHECK-OTHER-" + suffix, "Other Checklist Entity", "USD");
        long otherEntityId = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("CHECK-OTHER-" + suffix)).findFirst().orElseThrow().id();
        platform.setViewerEntityAccess(ADMIN, otherEntityId, false);
        assertThrows(SecurityException.class, () -> accounting.periodCloseChecklist(
                VIEWER, otherEntityId, fiscalPeriodId, 0, 20));
        assertThrows(SecurityException.class, () -> accounting.sourceJournals(
                VIEWER, otherEntityId, "MANUAL", "SOURCE", 0, 20));
    }

    private List<JournalLineRequest> balancedLines(List<Long> accounts, String memo) {
        long debitAccount = accounts.getFirst();
        long creditAccount = accounts.get(1);
        return List.of(new JournalLineRequest(debitAccount, new BigDecimal("12.00"), BigDecimal.ZERO,
                        null, memo),
                new JournalLineRequest(creditAccount, BigDecimal.ZERO, new BigDecimal("12.00"), null, memo));
    }

    private static MockHttpSession session(String persona, long entityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", entityId);
        return session;
    }

}