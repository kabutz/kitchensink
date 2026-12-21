// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.web;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.LocalPersona;
import org.kitchensink.erp.platform.api.NavigationAvailability;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.platform.api.ShellContext;
import org.kitchensink.erp.workflow.internal.FixedAssetPostingTestApplication;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJob;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJobService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJob;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJobService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.when;

/** Verifies Workflow job views render with their active shell entry and administrator boundary. */
@SpringBootTest(classes = FixedAssetPostingTestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
@Import(WorkflowJobsViewsTest.TestShellContextAdvice.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkflowJobsViewsTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final String MIGRATIONS = "classpath:META-INF/kitchensink/db/migration,"
            + "classpath:META-INF/kitchensink/crm/db/migration,"
            + "classpath:META-INF/kitchensink/catalog/db/migration,"
            + "classpath:META-INF/kitchensink/pricing/db/migration,"
            + "classpath:META-INF/kitchensink/accounting/db/migration,"
            + "classpath:META-INF/kitchensink/assets/db/migration,"
            + "classpath:META-INF/kitchensink/inventory/db/migration,"
            + "classpath:META-INF/kitchensink/procurement/db/migration,"
            + "classpath:META-INF/kitchensink/payables/db/migration,"
            + "classpath:META-INF/kitchensink/receivables/db/migration,"
            + "classpath:META-INF/kitchensink/workforce/db/migration,"
            + "classpath:META-INF/kitchensink/service/db/migration,"
            + "classpath:META-INF/kitchensink/treasury/db/migration,"
            + "classpath:META-INF/kitchensink/subscriptions/db/migration,"
            + "classpath:META-INF/kitchensink/projects/db/migration,"
            + "classpath:META-INF/kitchensink/storefront/db/migration,"
            + "classpath:META-INF/kitchensink/manufacturing/db/migration,"
            + "classpath:META-INF/kitchensink/workflow/db/migration";

    @TempDir
    static Path temporaryDirectory;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SubscriptionBillingJobService subscriptionJobs;

    @MockitoBean
    private FixedAssetDepreciationJobService assetJobs;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:file:"
                + temporaryDirectory.resolve("workflow-jobs-views").toAbsolutePath().normalize()
                + ";DB_CLOSE_ON_EXIT=FALSE;LOCK_TIMEOUT=10000");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.flyway.locations", () -> MIGRATIONS);
        registry.add("spring.thymeleaf.prefix", () -> "classpath:/META-INF/kitchensink/templates/");
        registry.add("spring.flyway.out-of-order", () -> "true");
        registry.add("spring.flyway.validate-on-migrate", () -> "true");
        registry.add("spring.aop.proxy-target-class", () -> "false");
    }

    @BeforeEach
    void configureJobs() {
        when(subscriptionJobs.billingJob(ADMIN, 1, 1001)).thenReturn(subscriptionJob());
        when(assetJobs.job(ADMIN, 1, 1002)).thenReturn(assetJob());
    }

    @Test
    void administratorPagesRenderInSharedShellAndViewerIsForbidden() throws Exception {
        MockHttpSession adminSession = session("admin");
        String[][] pages = {
                {"/workflow/jobs", "Workflow jobs"},
                {"/workflow/jobs/subscription-billing", "Select renewal previews"},
                {"/workflow/jobs/fixed-asset-depreciation", "Select in-service assets"},
                {"/workflow/jobs/subscription-billing/1001", "Subscription billing job"},
                {"/workflow/jobs/fixed-asset-depreciation/1002", "Fixed-asset depreciation job"}
        };

        for (String[] page : pages) {
            MvcResult result = mockMvc.perform(get(page[0]).session(adminSession))
                    .andExpect(status().isOk())
                    .andReturn();
            String html = result.getResponse().getContentAsString();
            assertTrue(html.contains("ks-app-shell"), page[0]);
            assertTrue(html.contains(page[1]), page[0]);
            assertNotNull(result.getModelAndView());
            ShellContext shell = (ShellContext) result.getModelAndView().getModel().get("shell");
            assertNotNull(shell, page[0]);
            assertEquals("workflow-jobs", shell.activeEntry().id(), page[0]);
            if (page[0].endsWith("/1001")) {
                assertTrue(html.contains("NO_CHARGE"), html);
                assertTrue(html.contains("No-charge item completed"), html);
            } else if (page[0].endsWith("/1002")) {
                assertTrue(html.contains("POSTED"), html);
                assertTrue(html.contains("ASSET:701:PERIOD:2026-01"), html);
                assertTrue(html.contains("All items posted"), html);
            }
        }

    }

    private static MockHttpSession session(String persona) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", persona);
        session.setAttribute("entityId", 1L);
        return session;
    }

    private static SubscriptionBillingJob subscriptionJob() {
        Instant now = Instant.parse("2026-06-15T10:00:00Z");
        SubscriptionBillingJob.Item item = new SubscriptionBillingJob.Item(1, 501,
                SubscriptionBillingJob.ItemState.NO_CHARGE, null, null, null, 1, "", now);
        SubscriptionBillingJob.HistoryEntry history = new SubscriptionBillingJob.HistoryEntry(1, null,
                SubscriptionBillingJob.EventType.JOB_COMPLETED, "RUNNING", "COMPLETED", "No-charge item completed",
                "admin", now);
        return new SubscriptionBillingJob(1001, 1, "WFJ-SUB-1001", SubscriptionBillingJob.State.COMPLETED,
                1, 0, 1, 0, now, now, List.of(item), List.of(history));
    }

    private static FixedAssetDepreciationJob assetJob() {
        Instant now = Instant.parse("2026-06-15T10:00:00Z");
        FixedAssetDepreciationJob.Item item = new FixedAssetDepreciationJob.Item(1, 701, 801,
                FixedAssetDepreciationJob.ItemState.POSTED, new BigDecimal("40.00"), "EUR",
                LocalDate.of(2026, 1, 31), 901L, 902L, "FAD25", "ASSET:701:PERIOD:2026-01",
                903L, 1, "", now);
        FixedAssetDepreciationJob.HistoryEntry history = new FixedAssetDepreciationJob.HistoryEntry(1, null,
                FixedAssetDepreciationJob.EventType.JOB_COMPLETED, "RUNNING", "COMPLETED", "All items posted",
                "admin", now);
        return new FixedAssetDepreciationJob(1002, 1, "WFJ-ASSET-1002", FixedAssetDepreciationJob.State.COMPLETED,
                1, 1, 0, now, now, List.of(item), List.of(history));
    }

    @ControllerAdvice
    static final class TestShellContextAdvice {
        private static final NavigationEntry WORKFLOW_ENTRY = new NavigationEntry("workflow-jobs", "workflow",
                NavigationGroup.MANAGEMENT, 1, "Workflow jobs", "/workflow/jobs", "operations",
                List.of("/workflow/jobs", "/workflow/jobs/{family}", "/workflow/jobs/{family}/{jobId}"),
                Actor.Role.ADMIN, NavigationAvailability.AVAILABLE);

        private final PlatformService platform;

        TestShellContextAdvice(PlatformService platform) {
            this.platform = platform;
        }

        @ModelAttribute("shell")
        ShellContext shell(HttpServletRequest request) {
            HttpSession session = request.getSession(false);
            Object selectedPersona = session == null ? null : session.getAttribute("persona");
            String personaId = selectedPersona instanceof String id ? id : "viewer";
            Actor actor = platform.localActor(personaId);
            Object selectedEntity = session == null ? null : session.getAttribute("entityId");
            long entityId = selectedEntity instanceof Number number ? number.longValue() : 1L;
            LegalEntity entity = platform.legalEntity(actor, entityId);
            LocalPersona persona = platform.selectablePersona(actor.id());
            List<NavigationEntry> navigation = actor.role() == Actor.Role.ADMIN ? List.of(WORKFLOW_ENTRY) : List.of();
            NavigationEntry active = actor.role() == Actor.Role.ADMIN ? WORKFLOW_ENTRY : null;
            return new ShellContext(actor, persona, entity, List.of(entity), List.of(persona), 0,
                    active == null ? null : "workflow", active, navigation, null);
        }

        @ModelAttribute("_csrf")
        Map<String, String> csrfToken() {
            return Map.of("parameterName", "_csrf", "token", "workflow-view-test-token");
        }
    }
}