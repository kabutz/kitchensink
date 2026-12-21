// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.ModuleNavigationContributor;
import org.kitchensink.erp.platform.api.NavigationEntry;
import org.kitchensink.erp.platform.api.NavigationGroup;
import org.kitchensink.erp.platform.api.NavigationRegistry;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;
import org.kitchensink.erp.subscriptions.api.SubscriptionPage;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationBatchItemRequest;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationBatchPreview;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJob;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJobService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingBatchItemRequest;
import org.kitchensink.erp.workflow.api.SubscriptionBillingBatchPreview;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJob;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJobService;
import org.kitchensink.erp.workflow.config.WorkflowConfiguration;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.ui.ExtendedModelMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Verifies Workflow job navigation, server-held previews, entity binding, and recovery guards. */
class WorkflowJobsControllerTest {
    private static final Actor ADMIN = new Actor("admin", Actor.Role.ADMIN);
    private static final Actor VIEWER = new Actor("viewer", Actor.Role.VIEWER);
    private static final LegalEntity ENTITY = new LegalEntity(1, "WFJ", "Fictional Workflow entity", "EUR");
    private static final Instant NOW = Instant.parse("2026-06-15T10:00:00Z");

    private final PlatformService platform = mock(PlatformService.class);
    private final SubscriptionService subscriptions = mock(SubscriptionService.class);
    private final AssetService assets = mock(AssetService.class);
    private final SubscriptionBillingJobService subscriptionJobs = mock(SubscriptionBillingJobService.class);
    private final FixedAssetDepreciationJobService assetJobs = mock(FixedAssetDepreciationJobService.class);
    private WorkflowJobsController controller;

    @BeforeEach
    void setUp() {
        controller = new WorkflowJobsController(platform, subscriptions, assets, subscriptionJobs, assetJobs);
        when(platform.localActor("admin")).thenReturn(ADMIN);
        when(platform.localActor("viewer")).thenReturn(VIEWER);
        when(platform.legalEntity(ADMIN, 1)).thenReturn(ENTITY);
        when(platform.legalEntity(ADMIN, 2)).thenReturn(new LegalEntity(2, "OTHER", "Other entity", "EUR"));
    }

    @Test
    void registersOnlyTheNormalAdminJobPagesInManagementNavigation() {
        ModuleNavigationContributor contributor = new WorkflowConfiguration().workflowJobsNavigationContributor();
        NavigationEntry entry = contributor.navigationEntries().getFirst();
        NavigationRegistry registry = new NavigationRegistry(List.of(contributor));

        assertEquals("workflow-jobs", entry.id());
        assertEquals("workflow", entry.moduleId());
        assertEquals(NavigationGroup.MANAGEMENT, entry.group());
        assertEquals(1, entry.order());
        assertEquals("/workflow/jobs", entry.href());
        assertEquals(List.of("/workflow/jobs", "/workflow/jobs/{family}",
                "/workflow/jobs/{family}/{jobId}"), entry.pageRoutePatterns());
        assertEquals(entry, registry.entryForPageRoute("/workflow/jobs").orElseThrow());
        assertEquals(entry, registry.entryForPageRoute("/workflow/jobs/{family}").orElseThrow());
        assertEquals(entry, registry.entryForPageRoute("/workflow/jobs/{family}/{jobId}").orElseThrow());
        assertTrue(registry.navigationEntries(VIEWER).isEmpty());
    }

    @Test
    void subscriptionPreviewKeepsExactInputsServerSideAndBindsRunToSelectedEntity() {
        MockHttpSession session = adminSession();
        SubscriptionBillingPreview sourcePreview = new SubscriptionBillingPreview(101, 501, "SUB-E2E-1",
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), LocalDate.of(2026, 7, 1),
                BigDecimal.ZERO, new BigDecimal("100.00"), "EUR", "PREVIEW");
        SubscriptionBillingSource source = new SubscriptionBillingSource(1, 601, sourcePreview,
                "SUBSCRIPTION-1-101");
        SubscriptionBillingBatchItemRequest request = new SubscriptionBillingBatchItemRequest(101, "US", "STANDARD");
        SubscriptionBillingBatchPreview preview = new SubscriptionBillingBatchPreview(List.of(
                new SubscriptionBillingBatchPreview.Item(1, source, "US", "STANDARD",
                        SubscriptionBillingBatchPreview.Readiness.READY, "Ready", null)));
        when(subscriptions.searchBillingPreviews(ADMIN, 1, "", 0, 20))
                .thenReturn(new SubscriptionPage<>(List.of(sourcePreview), 1, false));
        when(subscriptionJobs.previewBatch(ADMIN, 1, List.of(request))).thenReturn(preview);

        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("previewIds", "101");
        form.add("countryCode_101", "US");
        form.add("taxCategoryCode_101", "STANDARD");
        String location = controller.preview("subscription-billing", form, session,
                new RedirectAttributesModelMap());
        assertTrue(location.startsWith("redirect:/workflow/jobs/subscription-billing?batchKey=WFJ-"));
        String batchKey = location.substring(location.indexOf("batchKey=") + "batchKey=".length());

        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("workflow/jobs/subscription-billing",
                controller.family("subscription-billing", "", 0, null, batchKey, session, model));
        assertEquals(preview, model.get("pendingPreview"));
        assertEquals(batchKey, model.get("pendingRequestKey"));
        assertEquals(Boolean.TRUE, model.get("pendingRunnable"));

        session.setAttribute("entityId", 2L);
        RedirectAttributesModelMap mismatch = new RedirectAttributesModelMap();
        assertEquals("redirect:/workflow/jobs/subscription-billing?batchKey=" + batchKey,
                controller.run("subscription-billing", batchKey, session, mismatch));
        assertTrue(mismatch.getFlashAttributes().containsKey("error"));
        verify(subscriptionJobs, never()).executeBatch(ADMIN, 1, batchKey, List.of(request));

        session.setAttribute("entityId", 1L);
        SubscriptionBillingJob job = subscriptionJob(batchKey);
        when(subscriptionJobs.executeBatch(ADMIN, 1, batchKey, List.of(request))).thenReturn(job);
        assertEquals("redirect:/workflow/jobs/subscription-billing/71",
                controller.run("subscription-billing", batchKey, session, new RedirectAttributesModelMap()));
        verify(subscriptionJobs).executeBatch(ADMIN, 1, batchKey, List.of(request));
    }

    @Test
    void fixedAssetPreviewAndRunUseOnlyTheSelectedAssetPreviewPairs() {
        MockHttpSession session = adminSession();
        FixedAssetDepreciationBatchItemRequest request = new FixedAssetDepreciationBatchItemRequest(51, 71);
        FixedAssetDepreciationBatchPreview preview = new FixedAssetDepreciationBatchPreview(List.of(
                new FixedAssetDepreciationBatchPreview.Item(1, 51, 71,
                        FixedAssetDepreciationBatchPreview.Readiness.READY, new BigDecimal("40.00"), "EUR",
                        LocalDate.of(2026, 1, 31), "Approved preview")));
        when(assetJobs.previewBatch(ADMIN, 1, List.of(request))).thenReturn(preview);

        LinkedMultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("items", "51:71");
        String location = controller.preview("fixed-asset-depreciation", form, session,
                new RedirectAttributesModelMap());
        assertTrue(location.startsWith("redirect:/workflow/jobs/fixed-asset-depreciation?batchKey=WFJ-"));
        String batchKey = location.substring(location.indexOf("batchKey=") + "batchKey=".length());
        FixedAssetDepreciationJob job = assetJob(batchKey);
        when(assetJobs.executeBatch(ADMIN, 1, batchKey, List.of(request))).thenReturn(job);

        assertEquals("redirect:/workflow/jobs/fixed-asset-depreciation/72",
                controller.run("fixed-asset-depreciation", batchKey, session, new RedirectAttributesModelMap()));
        verify(assetJobs).executeBatch(ADMIN, 1, batchKey, List.of(request));
    }

    @Test
    void viewerCannotAccessJobScreensAndCompletedJobsCannotBeRecovered() {
        MockHttpSession viewer = new MockHttpSession();
        viewer.setAttribute("persona", "viewer");
        viewer.setAttribute("entityId", 1L);
        ResponseStatusException denied = assertThrows(ResponseStatusException.class,
                () -> controller.home(viewer));
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatusCode());
        verifyNoInteractions(subscriptions, assets, subscriptionJobs, assetJobs);

        MockHttpSession admin = adminSession();
        SubscriptionBillingJob completed = subscriptionJob("WFJ-COMPLETE");
        when(subscriptionJobs.billingJob(ADMIN, 1, completed.id())).thenReturn(completed);
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        assertEquals("redirect:/workflow/jobs/subscription-billing/71",
                controller.recover("subscription-billing", completed.id(), true, admin, redirect));
        assertTrue(redirect.getFlashAttributes().containsKey("error"));
        verify(subscriptionJobs, never()).recoverBillingJob(ADMIN, 1, completed.id());
    }

    private static MockHttpSession adminSession() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute("persona", "admin");
        session.setAttribute("entityId", 1L);
        return session;
    }

    private static SubscriptionBillingJob subscriptionJob(String requestKey) {
        SubscriptionBillingJob.Item item = new SubscriptionBillingJob.Item(1, 101,
                SubscriptionBillingJob.ItemState.INVOICED, "US", "STANDARD", 801L, 1, "", NOW);
        return new SubscriptionBillingJob(71, 1, requestKey, SubscriptionBillingJob.State.COMPLETED,
                1, 1, 0, 0, NOW, NOW, List.of(item), List.of());
    }

    private static FixedAssetDepreciationJob assetJob(String requestKey) {
        FixedAssetDepreciationJob.Item item = new FixedAssetDepreciationJob.Item(1, 51, 71,
                FixedAssetDepreciationJob.ItemState.FAILED, null, null, null, null, null, null, null, null,
                1, "Controlled failure", NOW);
        return new FixedAssetDepreciationJob(72, 1, requestKey, FixedAssetDepreciationJob.State.FAILED,
                1, 0, 1, NOW, NOW, List.of(item), List.of());
    }
}