// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.internal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.crm.api.AccountType;
import org.kitchensink.erp.crm.api.CrmService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Verifies read-only due-period summaries and their operator-facing workbench behavior. */
@SpringBootTest(classes = SubscriptionTestApplication.class, properties = {
        "spring.datasource.url=jdbc:h2:mem:subscriptions_due_queue_test;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.flyway.locations=classpath:META-INF/kitchensink/db/migration,"
                + "classpath:META-INF/kitchensink/crm/db/migration,"
                + "classpath:META-INF/kitchensink/subscriptions/db/migration",
        "spring.thymeleaf.prefix=classpath:/META-INF/kitchensink/templates/",
        "spring.aop.proxy-target-class=false"
})
@AutoConfigureMockMvc
class SubscriptionDueQueueTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LocalDate JANUARY_31 = LocalDate.of(2024, 1, 31);
    private static final LocalDate FEBRUARY_28 = LocalDate.of(2024, 2, 28);
    private static final LocalDate FEBRUARY_29 = LocalDate.of(2024, 2, 29);
    private static final LocalDate APRIL_1 = LocalDate.of(2024, 4, 1);
    private int customerSequence;

    @Autowired
    private SubscriptionService subscriptions;
    @Autowired
    private PlatformService platform;
    @Autowired
    private CrmService crm;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MockMvc mvc;
    @Autowired
    private SubscriptionTestApplication.TestClock clock;

    @BeforeEach
    void setClock() {
        clock.setDate(APRIL_1);
        customerSequence = 0;
    }

    /** Verifies leap-year catch-up and a one-day cancellation period without read side effects. */
    @Test
    @Transactional
    void readOnlyQueueMatchesLeapYearCatchUpAndCancellationRun() {
        clock.setDate(JANUARY_31);
        long planId = createPlan("DUE-QUEUE-PLAN");
        long regularId = createContract("DUE-REGULAR", planId, JANUARY_31);
        long cancellingId = createContract("DUE-CANCEL", planId, JANUARY_31);
        subscriptions.cancelContract(ADMIN, 1, cancellingId, FEBRUARY_29, "End after first cycle");
        createContract("DUE-FUTURE", planId, APRIL_1.plusDays(1));
        clock.setDate(APRIL_1);

        int previewsBefore = count("SELECT COUNT(*) FROM subscription_billing_preview WHERE entity_id = 1");
        int historyBefore = count("SELECT COUNT(*) FROM subscription_history "
                + "WHERE entity_id = 1 AND event_type = 'PREVIEW_CREATED'");
        int noticesBefore = count("SELECT COUNT(*) FROM local_notification WHERE entity_id = 1");
        int auditsBefore = platform.audit(ADMIN).size();
        var regularBefore = subscriptions.contract(VIEWER, 1, regularId);
        var cancellingBefore = subscriptions.contract(VIEWER, 1, cancellingId);

        assertTrue(subscriptions.searchDueContracts(VIEWER, 1, FEBRUARY_28, "DUE-", 0, 10)
                .entries().isEmpty());

        var queue = subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "DUE-", 0, 10);
        assertEquals(2, queue.total());
        assertEquals("DUE-CANCEL", queue.entries().getFirst().contractReference());
        var cancellation = queue.entries().getFirst();
        assertEquals(JANUARY_31, cancellation.oldestUnpreviewedPeriod());
        assertEquals(FEBRUARY_29, cancellation.dueOrFinalDate());
        assertEquals(2, cancellation.duePeriodCount());
        var regular = queue.entries().get(1);
        assertEquals("DUE-REGULAR", regular.contractReference());
        assertEquals(JANUARY_31, regular.oldestUnpreviewedPeriod());
        assertEquals(FEBRUARY_29, regular.dueOrFinalDate());
        assertEquals(2, regular.duePeriodCount());

        assertEquals(previewsBefore,
                count("SELECT COUNT(*) FROM subscription_billing_preview WHERE entity_id = 1"));
        assertEquals(historyBefore, count("SELECT COUNT(*) FROM subscription_history "
                + "WHERE entity_id = 1 AND event_type = 'PREVIEW_CREATED'"));
        assertEquals(noticesBefore, count("SELECT COUNT(*) FROM local_notification WHERE entity_id = 1"));
        assertEquals(auditsBefore, platform.audit(ADMIN).size());
        assertEquals(regularBefore.nextBillingDate(), subscriptions.contract(VIEWER, 1, regularId)
                .nextBillingDate());
        assertEquals(cancellingBefore.status(), subscriptions.contract(VIEWER, 1, cancellingId)
                .status());

        int expectedPreviews = queue.entries().stream().mapToInt(row -> row.duePeriodCount()).sum();
        assertEquals(4, expectedPreviews);
        assertEquals(expectedPreviews, subscriptions.previewRenewals(ADMIN, 1, APRIL_1));
        var cancellationPreviews = subscriptions.searchBillingPreviews(VIEWER, 1, "DUE-CANCEL", 0, 10);
        assertEquals(2, cancellationPreviews.total());
        assertTrue(cancellationPreviews.entries().stream().anyMatch(preview ->
                preview.periodStart().equals(FEBRUARY_29) && preview.periodEnd().equals(FEBRUARY_29)
                        && preview.dueOn().equals(FEBRUARY_29)));
        assertTrue(subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "DUE-", 0, 10)
                .entries().isEmpty());
        assertEquals(0, subscriptions.previewRenewals(ADMIN, 1, APRIL_1));
        assertEquals(expectedPreviews,
                count("SELECT COUNT(*) FROM subscription_billing_preview WHERE entity_id = 1"));
    }

    /** Verifies literal reference search, deterministic paging and entity-scoped results. */
    @Test
    @Transactional
    void searchIsLiteralPagedStableAndEntityScoped() {
        long planId = createPlan("DUE-PAGING-PLAN");
        createContract("QUEUE-C", planId, JANUARY_31);
        createContract("QUEUE-A", planId, JANUARY_31);
        createContract("QUEUE-B", planId, JANUARY_31);
        createContract("LIT%_REF", planId, JANUARY_31);
        createContract("LITabREF", planId, JANUARY_31);

        var first = subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "QUEUE-", 0, 1);
        var second = subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "QUEUE-", 1, 1);
        var third = subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "QUEUE-", 2, 1);
        assertEquals(3, first.total());
        assertEquals("QUEUE-A", first.entries().getFirst().contractReference());
        assertTrue(first.hasNext());
        assertEquals("QUEUE-B", second.entries().getFirst().contractReference());
        assertTrue(second.hasNext());
        assertEquals("QUEUE-C", third.entries().getFirst().contractReference());
        assertFalse(third.hasNext());

        var literal = subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "lit%_", 0, 10);
        assertEquals(1, literal.total());
        assertEquals("LIT%_REF", literal.entries().getFirst().contractReference());

        platform.createLegalEntity(ADMIN, "DUE-OTHER", "Other due queue entity", "EUR");
        long otherEntity = platform.legalEntities(ADMIN).stream()
                .filter(entity -> entity.code().equals("DUE-OTHER"))
                .findFirst()
                .orElseThrow()
                .id();
        assertTrue(subscriptions.searchDueContracts(ADMIN, otherEntity, APRIL_1, "QUEUE-", 0, 10)
                .entries().isEmpty());
        assertTrue(subscriptions.searchDueContracts(VIEWER, otherEntity, APRIL_1, "QUEUE-", 0, 10)
                .entries().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchDueContracts(VIEWER, 1, null, "", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchDueContracts(VIEWER, 1, APRIL_1.plusDays(1), "", 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, null, 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> subscriptions.searchDueContracts(VIEWER, 1, APRIL_1, "", 0, 0));
    }

    /** Verifies viewer rendering, viewer write denial and administrator retry behavior. */
    @Test
    @Transactional
    void viewerCanReadRenderedQueueButCannotPostAndGenerationRechecksIt() throws Exception {
        long planId = createPlan("DUE-WEB-PLAN");
        long contractId = createContract("WEB-DUE-CONTRACT", planId, LocalDate.of(2024, 3, 1));

        mvc.perform(get("/subscriptions")
                        .param("dueAsOf", APRIL_1.toString())
                        .param("dueText", "WEB-DUE")
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", 1L))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Contracts due for preview")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("WEB-DUE-CONTRACT")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "href=\"/subscriptions/contracts/" + contractId + "\"")));

        mvc.perform(post("/subscriptions/renewals/preview")
                        .param("throughDate", APRIL_1.toString())
                        .sessionAttr("persona", "viewer")
                        .sessionAttr("entityId", 1L))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/subscriptions"))
                .andExpect(flash().attribute("error", "Administrator persona required"));
        assertEquals(0, count("SELECT COUNT(*) FROM subscription_billing_preview WHERE entity_id = 1"));

        mvc.perform(post("/subscriptions/renewals/preview")
                        .param("throughDate", APRIL_1.toString())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message", "1 new renewal preview(s) created. No invoice was posted."));
        mvc.perform(post("/subscriptions/renewals/preview")
                        .param("throughDate", APRIL_1.toString())
                        .sessionAttr("persona", "admin")
                        .sessionAttr("entityId", 1L))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message", "0 new renewal preview(s) created. No invoice was posted."));
        assertEquals(1, count("SELECT COUNT(*) FROM subscription_billing_preview WHERE entity_id = 1"));
    }

    /** Creates the shared terms used by due-queue scenarios. */
    private long createPlan(String code) {
        return subscriptions.createPlan(ADMIN, 1, code, "Due queue plan", new BigDecimal("31.00"),
                "EUR", BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    /** Creates a distinct customer contract for one due-queue scenario. */
    private long createContract(String reference, long planId, LocalDate startsOn) {
        String customerReference = "DUE-CUSTOMER-" + ++customerSequence;
        long accountId = crm.createAccount(ADMIN, 1, customerReference, "Due queue customer",
                AccountType.ORGANIZATION, null, customerReference + "-ID", null);
        return subscriptions.createContract(ADMIN, 1, reference, accountId, planId, startsOn);
    }

    /** Counts rows for a side-effect assertion. */
    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}