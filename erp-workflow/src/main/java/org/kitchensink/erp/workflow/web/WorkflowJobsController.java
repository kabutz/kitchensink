// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.web;

import jakarta.servlet.http.HttpSession;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.kitchensink.erp.assets.api.Asset;
import org.kitchensink.erp.assets.api.AssetPage;
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.AssetStatus;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Serves the administrator screens for the two durable Workflow job families. */
@Controller
@RequestMapping("/workflow/jobs")
public final class WorkflowJobsController {
    private static final String PENDING_BATCHES = WorkflowJobsController.class.getName() + ".pendingBatches";
    private static final int PAGE_SIZE = 20;
    private static final int MAX_ITEMS = 100;
    private static final int MAX_SELECTED_ASSETS = 10;
    private static final int MAX_PENDING_BATCHES = 10;

    private final PlatformService platform;
    private final SubscriptionService subscriptions;
    private final AssetService assets;
    private final SubscriptionBillingJobService subscriptionJobs;
    private final FixedAssetDepreciationJobService assetJobs;

    /** Creates the Workflow-owned job screens using only public owner APIs.
     * @param platform local session identity and entity authorization
     * @param subscriptions public source-preview reads
     * @param assets public source-asset and preview reads
     * @param subscriptionJobs durable Subscription batch operations
     * @param assetJobs durable fixed-asset batch operations
     */
    public WorkflowJobsController(PlatformService platform, SubscriptionService subscriptions, AssetService assets,
                                  SubscriptionBillingJobService subscriptionJobs,
                                  FixedAssetDepreciationJobService assetJobs) {
        this.platform = platform;
        this.subscriptions = subscriptions;
        this.assets = assets;
        this.subscriptionJobs = subscriptionJobs;
        this.assetJobs = assetJobs;
    }

    /** Displays the available job families.
     * @param session current local selection
     * @return Workflow jobs landing page
     */
    @GetMapping
    public String home(HttpSession session) {
        selection(session);
        return "workflow/jobs/index";
    }

    /** Displays one family, its public source selectors and any pending read-only batch preview.
     * @param family selected job family path
     * @param search bounded source search text
     * @param page zero-based source page
     * @param selectedAssetIds selected assets whose depreciation previews should be listed
     * @param batchKey optional server-side preview key
     * @param session current local selection and pending run intents
     * @param model rendered page model
     * @return family source and preview page
     */
    @GetMapping("/{family}")
    public String family(@PathVariable String family, @RequestParam(defaultValue = "") String search,
                         @RequestParam(defaultValue = "0") int page,
                         @RequestParam(required = false) List<Long> selectedAssetIds,
                         @RequestParam(required = false) String batchKey,
                         HttpSession session, Model model) {
        Selection selection = selection(session);
        JobFamily jobFamily = JobFamily.fromPath(family);
        requirePage(page);
        model.addAttribute("search", search);
        model.addAttribute("page", page);
        model.addAttribute("batchKey", batchKey);
        if (jobFamily == JobFamily.SUBSCRIPTION_BILLING) {
            SubscriptionPage<SubscriptionBillingPreview> previewPage = subscriptions.searchBillingPreviews(
                    selection.actor(), selection.entity().id(), search, page, PAGE_SIZE);
            model.addAttribute("sourcePreviews", previewPage.entries());
            model.addAttribute("sourcePage", previewPage);
            SubscriptionPendingBatch pending = (SubscriptionPendingBatch) pendingForDisplay(session, batchKey,
                    selection, jobFamily, model);
            model.addAttribute("pendingPreview", pending == null ? null : pending.preview());
            model.addAttribute("pendingRequestKey", pending == null ? null : pending.requestKey());
            model.addAttribute("pendingRunnable", pending != null && pending.runnable());
            return "workflow/jobs/subscription-billing";
        }

        AssetPage<Asset> assetPage = assets.searchAssets(selection.actor(), selection.entity().id(), search,
                AssetStatus.IN_SERVICE, page, PAGE_SIZE);
        model.addAttribute("sourceAssets", assetPage.entries());
        model.addAttribute("sourcePage", assetPage);
        model.addAttribute("selectedAssetIds", selectedAssetIds == null ? List.of() : selectedAssetIds);
        model.addAttribute("assetPreviewGroups", selectedAssetPreviews(selection, selectedAssetIds));
        AssetPendingBatch pending = (AssetPendingBatch) pendingForDisplay(session, batchKey, selection,
                jobFamily, model);
        model.addAttribute("pendingPreview", pending == null ? null : pending.preview());
        model.addAttribute("pendingRequestKey", pending == null ? null : pending.requestKey());
        model.addAttribute("pendingRunnable", pending != null && pending.runnable());
        return "workflow/jobs/fixed-asset-depreciation";
    }

    /** Previews the selected Subscription sources without registering or executing a job.
     * @param form submitted preview IDs and per-preview tax inputs
     * @param session current local selection and pending run intents
     * @param redirect POST/redirect/GET attributes
     * @return redirect to the preview page
     */
    @PostMapping("/{family}/preview")
    public String preview(@PathVariable String family, @RequestParam MultiValueMap<String, String> form,
                          HttpSession session,
                          RedirectAttributes redirect) {
        JobFamily jobFamily = JobFamily.fromPath(family);
        Selection selection = selection(session);
        String batchKey;
        try {
            batchKey = requestKey();
            if (jobFamily == JobFamily.SUBSCRIPTION_BILLING) {
                List<SubscriptionBillingBatchItemRequest> items = subscriptionItems(form);
                SubscriptionBillingBatchPreview preview = subscriptionJobs.previewBatch(selection.actor(),
                        selection.entity().id(), items);
                storePending(session, new SubscriptionPendingBatch(selection.entity().id(), batchKey, items,
                        preview, subscriptionRunReady(preview)));
            } else {
                List<FixedAssetDepreciationBatchItemRequest> items = assetItems(form);
                FixedAssetDepreciationBatchPreview preview = assetJobs.previewBatch(selection.actor(),
                        selection.entity().id(), items);
                storePending(session, new AssetPendingBatch(selection.entity().id(), batchKey, items,
                        preview, assetRunReady(preview)));
            }
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return familyRedirect(jobFamily);
        } catch (SecurityException ex) {
            throw denied(ex);
        }
        return familyRedirect(jobFamily) + "?batchKey=" + batchKey;
    }

    /** Executes the exact server-held selection and stable key from a preview.
     * @param family selected job family
     * @param requestKey server-generated run-intent key
     * @param session current local selection and pending run intents
     * @param redirect POST/redirect/GET attributes
     * @return redirect to the persisted job detail
     */
    @PostMapping("/{family}/run")
    public String run(@PathVariable String family, @RequestParam String requestKey, HttpSession session,
                      RedirectAttributes redirect) {
        JobFamily jobFamily = JobFamily.fromPath(family);
        Selection selection = selection(session);
        try {
            PendingBatch pending = requirePending(session, requestKey, selection, jobFamily);
            if (!pending.runnable()) {
                throw new IllegalStateException("The preview contains items that are not ready to run.");
            }
            long jobId;
            if (pending instanceof SubscriptionPendingBatch subscriptionPending) {
                SubscriptionBillingJob job = subscriptionJobs.executeBatch(selection.actor(), selection.entity().id(),
                        subscriptionPending.requestKey(), subscriptionPending.items());
                jobId = job.id();
            } else if (pending instanceof AssetPendingBatch assetPending) {
                FixedAssetDepreciationJob job = assetJobs.executeBatch(selection.actor(), selection.entity().id(),
                        assetPending.requestKey(), assetPending.items());
                jobId = job.id();
            } else {
                throw new IllegalStateException("The pending Workflow preview is unavailable.");
            }
            return detailRedirect(jobFamily, jobId);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            return familyRedirect(jobFamily) + "?batchKey=" + requestKey;
        } catch (SecurityException ex) {
            throw denied(ex);
        }
    }

    /** Displays one same-entity persisted job and its append-only history.
     * @param family selected job family
     * @param jobId durable job identifier
     * @param session current local selection
     * @param model rendered page model
     * @return persisted job detail page
     */
    @GetMapping("/{family}/{jobId}")
    public String detail(@PathVariable String family, @PathVariable long jobId,
                         HttpSession session, Model model) {
        JobFamily jobFamily = JobFamily.fromPath(family);
        Selection selection = selection(session);
        try {
            if (jobFamily == JobFamily.SUBSCRIPTION_BILLING) {
                SubscriptionBillingJob job = subscriptionJobs.billingJob(selection.actor(), selection.entity().id(),
                        jobId);
                model.addAttribute("subscriptionJob", job);
                model.addAttribute("recoverable", subscriptionRecoverable(job));
                return "workflow/jobs/subscription-billing-detail";
            }
            FixedAssetDepreciationJob job = assetJobs.job(selection.actor(), selection.entity().id(), jobId);
            model.addAttribute("assetJob", job);
            model.addAttribute("recoverable", assetRecoverable(job));
            return "workflow/jobs/fixed-asset-depreciation-detail";
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow job was not found.", ex);
        } catch (SecurityException ex) {
            throw denied(ex);
        }
    }

    /** Recovers only unfinished items after the operator explicitly confirms the saved job ID.
     * @param family selected job family
     * @param jobId durable job identifier
     * @param confirmed explicit recovery confirmation
     * @param session current local selection
     * @param redirect POST/redirect/GET attributes
     * @return redirect to the updated persisted job detail
     */
    @PostMapping("/{family}/{jobId}/recover")
    public String recover(@PathVariable String family, @PathVariable long jobId,
                          @RequestParam(defaultValue = "false") boolean confirmed, HttpSession session,
                          RedirectAttributes redirect) {
        JobFamily jobFamily = JobFamily.fromPath(family);
        Selection selection = selection(session);
        if (!confirmed) {
            redirect.addFlashAttribute("error", "Confirm recovery before retrying unfinished job items.");
            return detailRedirect(jobFamily, jobId);
        }
        try {
            if (jobFamily == JobFamily.SUBSCRIPTION_BILLING) {
                SubscriptionBillingJob current = subscriptionJobs.billingJob(selection.actor(),
                        selection.entity().id(), jobId);
                if (!subscriptionRecoverable(current)) {
                    throw new IllegalStateException("This Subscription job has no unfinished items to recover.");
                }
                SubscriptionBillingJob job = subscriptionJobs.recoverBillingJob(selection.actor(),
                        selection.entity().id(), jobId);
                redirect.addFlashAttribute("message", "Recovery attempted; stored job state is " + job.state() + ".");
            } else {
                FixedAssetDepreciationJob current = assetJobs.job(selection.actor(), selection.entity().id(), jobId);
                if (!assetRecoverable(current)) {
                    throw new IllegalStateException("This fixed-asset job has no unfinished items to recover.");
                }
                FixedAssetDepreciationJob job = assetJobs.recoverJob(selection.actor(), selection.entity().id(), jobId);
                redirect.addFlashAttribute("message", "Recovery attempted; stored job state is " + job.state() + ".");
            }
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow job was not found.", ex);
        } catch (IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        } catch (SecurityException ex) {
            throw denied(ex);
        }
        return detailRedirect(jobFamily, jobId);
    }

    private List<Map<String, Object>> selectedAssetPreviews(Selection selection, List<Long> assetIds) {
        if (assetIds == null || assetIds.isEmpty()) {
            return List.of();
        }
        if (assetIds.size() > MAX_SELECTED_ASSETS || new HashSet<>(assetIds).size() != assetIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select at most ten distinct in-service assets at a time.");
        }
        List<Map<String, Object>> groups = new ArrayList<>();
        for (Long assetId : assetIds) {
            if (assetId == null || assetId < 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Asset identifiers must be positive.");
            }
            Asset asset;
            List<DepreciationPreview> previews;
            try {
                asset = assets.asset(selection.actor(), selection.entity().id(), assetId);
                if (asset.status() != AssetStatus.IN_SERVICE) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                            "Only in-service assets can supply depreciation previews.");
                }
                previews = assets.depreciationPreviews(selection.actor(), selection.entity().id(), asset.id());
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Selected asset was not found.", ex);
            }
            groups.add(Map.of("asset", asset, "previews", previews));
        }
        return List.copyOf(groups);
    }

    private List<SubscriptionBillingBatchItemRequest> subscriptionItems(MultiValueMap<String, String> form) {
        List<String> ids = form.get("previewIds");
        requireSelectionSize(ids);
        Set<Long> unique = new HashSet<>();
        List<SubscriptionBillingBatchItemRequest> items = new ArrayList<>(ids.size());
        for (String idValue : ids) {
            long id = positiveId(idValue, "Subscription preview");
            if (!unique.add(id)) {
                throw new IllegalArgumentException("Subscription preview IDs must be unique.");
            }
            items.add(new SubscriptionBillingBatchItemRequest(id, optionalText(form, "countryCode_" + id),
                    optionalText(form, "taxCategoryCode_" + id)));
        }
        return List.copyOf(items);
    }

    private List<FixedAssetDepreciationBatchItemRequest> assetItems(MultiValueMap<String, String> form) {
        List<String> values = form.get("items");
        requireSelectionSize(values);
        Set<String> unique = new HashSet<>();
        List<FixedAssetDepreciationBatchItemRequest> items = new ArrayList<>(values.size());
        for (String value : values) {
            String[] identifiers = value == null ? new String[0] : value.split(":", -1);
            if (identifiers.length != 2 || !unique.add(value)) {
                throw new IllegalArgumentException("Select unique asset and depreciation preview pairs.");
            }
            items.add(new FixedAssetDepreciationBatchItemRequest(
                    positiveId(identifiers[0], "Asset"), positiveId(identifiers[1], "Depreciation preview")));
        }
        return List.copyOf(items);
    }

    private static void requireSelectionSize(List<String> values) {
        if (values == null || values.isEmpty()) {
            throw new IllegalArgumentException("Select at least one source preview.");
        }
        if (values.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("A Workflow batch may contain at most 100 source previews.");
        }
    }

    private static long positiveId(String value, String label) {
        if (value == null) {
            throw new IllegalArgumentException(label + " ID must be a positive number.");
        }
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Report the same bounded input error for nonnumeric and nonpositive IDs.
        }
        throw new IllegalArgumentException(label + " ID must be a positive number.");
    }

    private static String optionalText(MultiValueMap<String, String> form, String name) {
        List<String> values = form.get(name);
        if (values == null || values.isEmpty()) {
            return null;
        }
        if (values.size() != 1) {
            throw new IllegalArgumentException("Provide one value for " + name + ".");
        }
        String value = values.getFirst();
        return value == null || value.isBlank() ? null : value.strip();
    }

    private PendingBatch pendingForDisplay(HttpSession session, String requestKey, Selection selection,
                                           JobFamily family, Model model) {
        if (requestKey == null || requestKey.isBlank()) {
            return null;
        }
        try {
            return requirePending(session, requestKey, selection, family);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute("error", ex.getMessage());
            return null;
        }
    }

    private PendingBatch requirePending(HttpSession session, String requestKey, Selection selection,
                                        JobFamily family) {
        Object pending;
        synchronized (session) {
            pending = pendingBatches(session).get(requestKey);
        }
        if (!(pending instanceof PendingBatch batch) || !batch.requestKey().equals(requestKey)
                || batch.family() != family) {
            throw new IllegalArgumentException("The preview is no longer available. Select sources and preview again.");
        }
        if (batch.entityId() != selection.entity().id()) {
            throw new IllegalStateException("The selected entity changed after preview. Preview the batch again.");
        }
        return batch;
    }

    private void storePending(HttpSession session, PendingBatch pending) {
        synchronized (session) {
            LinkedHashMap<String, Object> batches = pendingBatches(session);
            batches.put(pending.requestKey(), pending);
            while (batches.size() > MAX_PENDING_BATCHES) {
                batches.remove(batches.keySet().iterator().next());
            }
        }
    }

    @SuppressWarnings("unchecked")
    private LinkedHashMap<String, Object> pendingBatches(HttpSession session) {
        Object existing = session.getAttribute(PENDING_BATCHES);
        if (existing instanceof LinkedHashMap<?, ?> batches) {
            return (LinkedHashMap<String, Object>) batches;
        }
        LinkedHashMap<String, Object> batches = new LinkedHashMap<>();
        session.setAttribute(PENDING_BATCHES, batches);
        return batches;
    }

    private Selection selection(HttpSession session) {
        Object selectedPersona = session.getAttribute("persona");
        Actor actor = platform.localActor(selectedPersona instanceof String id ? id : "viewer");
        if (actor.role() != Actor.Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Workflow batch operations require administrator access.");
        }
        Object selectedEntity = session.getAttribute("entityId");
        long entityId = selectedEntity instanceof Number number ? number.longValue() : 1L;
        if (entityId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select a valid legal entity.");
        }
        LegalEntity entity;
        try {
            entity = platform.legalEntity(actor, entityId);
        } catch (SecurityException ex) {
            throw denied(ex);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
        return new Selection(actor, entity);
    }

    private static boolean subscriptionRunReady(SubscriptionBillingBatchPreview preview) {
        return !preview.items().isEmpty() && preview.items().stream().allMatch(item ->
                item.readiness() == SubscriptionBillingBatchPreview.Readiness.READY
                        || item.readiness() == SubscriptionBillingBatchPreview.Readiness.NO_CHARGE);
    }

    private static boolean assetRunReady(FixedAssetDepreciationBatchPreview preview) {
        return !preview.items().isEmpty() && preview.items().stream().allMatch(item ->
                item.readiness() == FixedAssetDepreciationBatchPreview.Readiness.READY);
    }

    private static boolean subscriptionRecoverable(SubscriptionBillingJob job) {
        return job.items().stream().anyMatch(item -> item.state() == SubscriptionBillingJob.ItemState.PENDING
                || item.state() == SubscriptionBillingJob.ItemState.RUNNING
                || item.state() == SubscriptionBillingJob.ItemState.FAILED);
    }

    private static boolean assetRecoverable(FixedAssetDepreciationJob job) {
        return job.items().stream().anyMatch(item -> item.state() == FixedAssetDepreciationJob.ItemState.PENDING
                || item.state() == FixedAssetDepreciationJob.ItemState.RUNNING
                || item.state() == FixedAssetDepreciationJob.ItemState.FAILED);
    }

    private static void requirePage(int page) {
        if (page < 0 || page > 1000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be between 0 and 1000.");
        }
    }

    private static String requestKey() {
        return "WFJ-" + UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
    }

    private static String familyRedirect(JobFamily family) {
        return "redirect:/workflow/jobs/" + family.path();
    }

    private static String detailRedirect(JobFamily family, long jobId) {
        return "redirect:/workflow/jobs/" + family.path() + "/" + jobId;
    }

    private static ResponseStatusException denied(SecurityException exception) {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, exception.getMessage(), exception);
    }

    private enum JobFamily {
        SUBSCRIPTION_BILLING("subscription-billing"),
        FIXED_ASSET_DEPRECIATION("fixed-asset-depreciation");

        private final String path;

        JobFamily(String path) {
            this.path = path;
        }

        private String path() {
            return path;
        }

        private static JobFamily fromPath(String path) {
            for (JobFamily family : values()) {
                if (family.path.equals(path)) {
                    return family;
                }
            }
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow job family was not found.");
        }
    }

    private record Selection(Actor actor, LegalEntity entity) {}


    private interface PendingBatch {
        JobFamily family();
        long entityId();
        String requestKey();
        boolean runnable();
    }

    private record SubscriptionPendingBatch(long entityId, String requestKey,
                                            List<SubscriptionBillingBatchItemRequest> items,
                                            SubscriptionBillingBatchPreview preview, boolean runnable)
            implements PendingBatch {
        private SubscriptionPendingBatch {
            items = List.copyOf(items);
        }

        @Override
        public JobFamily family() {
            return JobFamily.SUBSCRIPTION_BILLING;
        }
    }

    private record AssetPendingBatch(long entityId, String requestKey,
                                     List<FixedAssetDepreciationBatchItemRequest> items,
                                     FixedAssetDepreciationBatchPreview preview, boolean runnable)
            implements PendingBatch {
        private AssetPendingBatch {
            items = List.copyOf(items);
        }

        @Override
        public JobFamily family() {
            return JobFamily.FIXED_ASSET_DEPRECIATION;
        }
    }
}