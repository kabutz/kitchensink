// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.pricing.api.PricingService;
import org.kitchensink.erp.pricing.api.PricingTaxRule;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingPreview;
import org.kitchensink.erp.subscriptions.api.SubscriptionBillingSource;
import org.kitchensink.erp.subscriptions.api.SubscriptionService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingBatchItemRequest;
import org.kitchensink.erp.workflow.api.SubscriptionBillingBatchPreview;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJob;
import org.kitchensink.erp.workflow.api.SubscriptionBillingJobService;
import org.kitchensink.erp.workflow.api.SubscriptionBillingResult;
import org.kitchensink.erp.workflow.api.SubscriptionBillingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Durable selected-preview billing jobs; each financial effect delegates to the existing single-preview workflow. */
public class SubscriptionBillingJobServiceImpl implements SubscriptionBillingJobService {
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,59}");
    private static final int MAX_ITEMS = 100;
    private static final int MAX_CATEGORY = 30;
    private static final int MAX_FAILURE_MESSAGE = 500;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final PricingService pricing;
    private final SubscriptionService subscriptions;
    private final SubscriptionBillingWorkflowService billing;
    private final Clock clock;
    private final TransactionTemplate independent;

    /**
     * Creates the durable job coordinator using the shared Workflow transaction manager.
     * @param jdbc transaction-aware Workflow-owned job persistence
     * @param platform entity authorization and transaction serialization
     * @param pricing invoice-date tax-rule reads
     * @param subscriptions immutable renewal preview source
     * @param billing existing atomic invoice-and-journal operation
     * @param transactions shared transaction manager for item-level commits
     * @param clock controlled source for job, item and history timestamps
     */
    public SubscriptionBillingJobServiceImpl(JdbcTemplate jdbc, PlatformService platform, PricingService pricing,
                                             SubscriptionService subscriptions,
                                             SubscriptionBillingWorkflowService billing,
                                             PlatformTransactionManager transactions, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.pricing = Objects.requireNonNull(pricing);
        this.subscriptions = Objects.requireNonNull(subscriptions);
        this.billing = Objects.requireNonNull(billing);
        this.clock = Objects.requireNonNull(clock);
        independent = new TransactionTemplate(Objects.requireNonNull(transactions));
        independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** {@inheritDoc} */
    @Override
    public SubscriptionBillingBatchPreview previewBatch(Actor actor, long entityId,
                                                         List<SubscriptionBillingBatchItemRequest> items) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        List<SubscriptionBillingBatchItemRequest> selected = normalizeSelection(items);
        List<SubscriptionBillingBatchPreview.Item> preview = new ArrayList<>(selected.size());
        for (int index = 0; index < selected.size(); index++) {
            preview.add(previewItem(actor, entity, index + 1, selected.get(index)));
        }
        return new SubscriptionBillingBatchPreview(preview);
    }

    /** {@inheritDoc} */
    @Override
    public SubscriptionBillingJob executeBatch(Actor actor, long entityId, String requestKey,
                                               List<SubscriptionBillingBatchItemRequest> items) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        String key = normalizeRequestKey(requestKey);
        platform.legalEntity(actor, entityId);
        SubscriptionBillingBatchPreview preview = previewBatch(actor, entityId, items);
        String hash = requestHash(preview.items());
        Registration registration = independent.execute(status -> createOrReadJob(actor, entityId, key,
                hash, preview.items()));
        if (registration == null) throw new IllegalStateException("Subscription billing job registration returned no result.");
        if (registration.created()) processJob(actor, entityId, registration.jobId());
        return billingJob(actor, entityId, registration.jobId());
    }

    /** {@inheritDoc} */
    @Override
    public SubscriptionBillingJob billingJob(Actor actor, long entityId, long jobId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(jobId, "Subscription billing job");
        platform.legalEntity(actor, entityId);
        JobHeader header = findJob(entityId, jobId);
        if (header == null) throw new IllegalArgumentException("Subscription billing job does not exist for this entity.");
        List<SubscriptionBillingJob.Item> items = jdbc.query("SELECT item_number, preview_id, state, country_code, "
                        + "tax_category_code, invoice_id, attempts, failure_message, updated_at "
                        + "FROM workflow_subscription_billing_job_item WHERE entity_id = ? AND job_id = ? "
                        + "ORDER BY item_number",
                (rs, row) -> new SubscriptionBillingJob.Item(rs.getInt("item_number"), rs.getLong("preview_id"),
                        SubscriptionBillingJob.ItemState.valueOf(rs.getString("state")), rs.getString("country_code"),
                        rs.getString("tax_category_code"), rs.getObject("invoice_id", Long.class),
                        rs.getInt("attempts"), rs.getString("failure_message"),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant()), entityId, jobId);
        List<SubscriptionBillingJob.HistoryEntry> history = jdbc.query("SELECT id, item_number, event_type, "
                        + "from_state, to_state, detail, actor_id, occurred_at "
                        + "FROM workflow_subscription_billing_job_history WHERE entity_id = ? AND job_id = ? ORDER BY id",
                (rs, row) -> new SubscriptionBillingJob.HistoryEntry(rs.getLong("id"),
                        rs.getObject("item_number", Integer.class),
                        SubscriptionBillingJob.EventType.valueOf(rs.getString("event_type")),
                        rs.getString("from_state"), rs.getString("to_state"), rs.getString("detail"),
                        rs.getString("actor_id"), rs.getObject("occurred_at", OffsetDateTime.class).toInstant()),
                entityId, jobId);
        int invoiced = count(items, SubscriptionBillingJob.ItemState.INVOICED);
        int noCharge = count(items, SubscriptionBillingJob.ItemState.NO_CHARGE);
        int failed = count(items, SubscriptionBillingJob.ItemState.FAILED);
        return new SubscriptionBillingJob(header.id(), header.entityId(), header.requestKey(),
                SubscriptionBillingJob.State.valueOf(header.state()), header.itemCount(), invoiced, noCharge, failed,
                header.createdAt(), header.updatedAt(), items, history);
    }

    /** {@inheritDoc} */
    @Override
    public SubscriptionBillingJob recoverBillingJob(Actor actor, long entityId, long jobId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(jobId, "Subscription billing job");
        platform.legalEntity(actor, entityId);
        if (findJob(entityId, jobId) == null) {
            throw new IllegalArgumentException("Subscription billing job does not exist for this entity.");
        }
        processJob(actor, entityId, jobId);
        return billingJob(actor, entityId, jobId);
    }

    private SubscriptionBillingBatchPreview.Item previewItem(Actor actor, LegalEntity entity, int itemNumber,
                                                              SubscriptionBillingBatchItemRequest request) {
        SubscriptionBillingSource source = subscriptions.resolveBillingSource(actor, entity.id(), request.previewId());
        SubscriptionBillingPreview preview = source.preview();
        validateSource(source, entity, request.previewId());
        if (preview.amount().signum() == 0) {
            SubscriptionBillingResult existing = existingResult(actor, entity.id(), preview.id());
            return new SubscriptionBillingBatchPreview.Item(itemNumber, source, null, null,
                    existing == null ? SubscriptionBillingBatchPreview.Readiness.NO_CHARGE
                            : SubscriptionBillingBatchPreview.Readiness.ALREADY_PROCESSED,
                    "", existing);
        }

        String country = normalizeCountry(request.countryCode());
        String category = normalizeCategory(request.taxCategoryCode());
        SubscriptionBillingResult existing = existingResult(actor, entity.id(), preview.id());
        if (existing != null) {
            if (existing.invoiced() && country.equals(existing.countryCode())
                    && category.equals(existing.taxCategoryCode())) {
                return new SubscriptionBillingBatchPreview.Item(itemNumber, source, country, category,
                        SubscriptionBillingBatchPreview.Readiness.ALREADY_PROCESSED, "", existing);
            }
            return new SubscriptionBillingBatchPreview.Item(itemNumber, source, country, category,
                    SubscriptionBillingBatchPreview.Readiness.INPUT_CONFLICT,
                    "The preview already has a result with different tax inputs.", existing);
        }

        String taxIssue = taxRuleIssue(actor, entity.id(), category, preview.dueOn());
        return new SubscriptionBillingBatchPreview.Item(itemNumber, source, country, category,
                taxIssue == null ? SubscriptionBillingBatchPreview.Readiness.READY
                        : SubscriptionBillingBatchPreview.Readiness.TAX_RULE_REQUIRED,
                taxIssue == null ? "" : taxIssue, null);
    }

    private Registration createOrReadJob(Actor actor, long entityId, String requestKey, String hash,
                                         List<SubscriptionBillingBatchPreview.Item> items) {
        lockEntity(entityId);
        Registration existing = findJobByRequestKey(entityId, requestKey);
        if (existing != null) {
            if (!hash.equals(existing.requestHash())) {
                throw new IllegalArgumentException("A different Subscription billing batch already uses this request key.");
            }
            return existing;
        }

        long jobId = insertJob(entityId, requestKey, hash, actor.id(), items.size());
        OffsetDateTime now = utcNow();
        for (SubscriptionBillingBatchPreview.Item item : items) {
            jdbc.update("INSERT INTO workflow_subscription_billing_job_item (entity_id, job_id, item_number, "
                            + "preview_id, country_code, tax_category_code, state, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)",
                    entityId, jobId, item.itemNumber(), item.source().preview().id(), item.countryCode(),
                    item.taxCategoryCode(), now, now);
        }
        appendHistory(entityId, jobId, null, SubscriptionBillingJob.EventType.JOB_CREATED,
                null, "PENDING", "Created a " + items.size() + "-item Subscription billing job.", actor.id());
        platform.recordAuditEvent(actor, "Subscription billing job " + jobId + " created with "
                + items.size() + " selected preview(s).");
        return new Registration(jobId, hash, true);
    }

    private long insertJob(long entityId, String requestKey, String hash, String actorId, int itemCount) {
        KeyHolder key = new GeneratedKeyHolder();
        OffsetDateTime now = utcNow();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO workflow_subscription_billing_job "
                    + "(entity_id, request_key, request_hash, state, item_count, created_by, created_at, updated_at) "
                    + "VALUES (?, ?, ?, 'PENDING', ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, entityId);
            statement.setString(2, requestKey);
            statement.setString(3, hash);
            statement.setInt(4, itemCount);
            statement.setString(5, actorId);
            statement.setObject(6, now);
            statement.setObject(7, now);
            return statement;
        }, key);
        Object generated = key.getKeys().entrySet().stream()
                .filter(entry -> entry.getKey().equalsIgnoreCase("id"))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        if (!(generated instanceof Number number)) {
            throw new IllegalStateException("Subscription billing job did not receive an identifier.");
        }
        return number.longValue();
    }

    private Registration findJobByRequestKey(long entityId, String requestKey) {
        return jdbc.query("SELECT id, request_hash FROM workflow_subscription_billing_job "
                        + "WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> new Registration(rs.getLong("id"), rs.getString("request_hash"), false),
                entityId, requestKey).stream().findFirst().orElse(null);
    }

    private void processJob(Actor actor, long entityId, long jobId) {
        if (!markJobRunning(actor, entityId, jobId)) return;
        List<JobItemRow> items = jdbc.query("SELECT item_number, preview_id, country_code, tax_category_code, state "
                        + "FROM workflow_subscription_billing_job_item WHERE entity_id = ? AND job_id = ? "
                        + "ORDER BY item_number",
                (rs, row) -> new JobItemRow(rs.getInt("item_number"), rs.getLong("preview_id"),
                        rs.getString("country_code"), rs.getString("tax_category_code"), rs.getString("state")),
                entityId, jobId);
        for (JobItemRow item : items) {
            if (!item.state().equals("PENDING") && !item.state().equals("RUNNING") && !item.state().equals("FAILED")) {
                continue;
            }
            if (!markItemRunning(actor, entityId, jobId, item.itemNumber())) continue;
            try {
                postOneItem(actor, entityId, jobId, item);
            } catch (RuntimeException failure) {
                recordItemFailure(actor, entityId, jobId, item.itemNumber(), failureMessage(failure));
            }
        }
        finishJob(actor, entityId, jobId);
    }

    private boolean markJobRunning(Actor actor, long entityId, long jobId) {
        Boolean started = independent.execute(status -> {
            JobHeader header = findJob(entityId, jobId);
            if (header == null) throw new IllegalArgumentException("Subscription billing job does not exist for this entity.");
            if (header.state().equals(SubscriptionBillingJob.State.COMPLETED.name())) return false;
            OffsetDateTime now = utcNow();
            jdbc.update("UPDATE workflow_subscription_billing_job SET state = 'RUNNING', updated_at = ? "
                    + "WHERE entity_id = ? AND id = ?", now, entityId, jobId);
            SubscriptionBillingJob.EventType event = header.state().equals("PENDING")
                    ? SubscriptionBillingJob.EventType.JOB_EXECUTION_STARTED
                    : SubscriptionBillingJob.EventType.JOB_RECOVERY_STARTED;
            appendHistory(entityId, jobId, null, event, header.state(), "RUNNING",
                    "Job execution started.", actor.id());
            platform.recordAuditEvent(actor, "Subscription billing job " + jobId + " started or resumed.");
            return true;
        });
        return Boolean.TRUE.equals(started);
    }

    private boolean markItemRunning(Actor actor, long entityId, long jobId, int itemNumber) {
        Boolean started = independent.execute(status -> {
            List<String> states = jdbc.queryForList("SELECT state FROM workflow_subscription_billing_job_item "
                    + "WHERE entity_id = ? AND job_id = ? AND item_number = ? FOR UPDATE",
                    String.class, entityId, jobId, itemNumber);
            if (states.isEmpty()) throw new IllegalStateException("Subscription billing job item is missing.");
            String fromState = states.getFirst();
            if (fromState.equals("INVOICED") || fromState.equals("NO_CHARGE")) return false;
            int attempt = jdbc.queryForObject("SELECT attempts FROM workflow_subscription_billing_job_item "
                    + "WHERE entity_id = ? AND job_id = ? AND item_number = ?", Integer.class,
                    entityId, jobId, itemNumber) + 1;
            OffsetDateTime now = utcNow();
            jdbc.update("UPDATE workflow_subscription_billing_job_item SET state = 'RUNNING', attempts = ?, "
                            + "failure_message = NULL, updated_at = ? WHERE entity_id = ? AND job_id = ? "
                            + "AND item_number = ?",
                    attempt, now, entityId, jobId, itemNumber);
            SubscriptionBillingJob.EventType event = fromState.equals("PENDING")
                    ? SubscriptionBillingJob.EventType.ITEM_ATTEMPT_STARTED
                    : SubscriptionBillingJob.EventType.ITEM_RECOVERY_STARTED;
            appendHistory(entityId, jobId, itemNumber, event, fromState, "RUNNING",
                    "Billing attempt " + attempt + " started.", actor.id());
            platform.recordAuditEvent(actor, "Subscription billing job " + jobId + " item "
                    + itemNumber + " attempt " + attempt + " started.");
            return true;
        });
        return Boolean.TRUE.equals(started);
    }

    private void postOneItem(Actor actor, long entityId, long jobId, JobItemRow item) {
        independent.executeWithoutResult(status -> {
            SubscriptionBillingResult result = billing.billPreview(actor, entityId, item.previewId(),
                    item.countryCode(), item.taxCategoryCode());
            String state = result.invoiced() ? "INVOICED" : "NO_CHARGE";
            Long invoiceId = result.invoice() == null ? null : result.invoice().id();
            OffsetDateTime now = utcNow();
            int changed = jdbc.update("UPDATE workflow_subscription_billing_job_item SET state = ?, invoice_id = ?, "
                            + "failure_message = NULL, updated_at = ? "
                            + "WHERE entity_id = ? AND job_id = ? AND item_number = ? AND state = 'RUNNING'",
                    state, invoiceId, now, entityId, jobId, item.itemNumber());
            if (changed == 1) {
                SubscriptionBillingJob.EventType event = result.invoiced()
                        ? SubscriptionBillingJob.EventType.ITEM_INVOICED
                        : SubscriptionBillingJob.EventType.ITEM_NO_CHARGE;
                String detail = result.invoiced() ? "Invoice " + invoiceId + " posted."
                        : "Zero-charge preview recorded without an invoice.";
                appendHistory(entityId, jobId, item.itemNumber(), event, "RUNNING", state, detail, actor.id());
                platform.recordAuditEvent(actor, "Subscription billing job " + jobId + " item "
                        + item.itemNumber() + (result.invoiced() ? " invoiced." : " recorded no charge."));
            }
        });
    }

    private void recordItemFailure(Actor actor, long entityId, long jobId, int itemNumber, String message) {
        independent.executeWithoutResult(status -> {
            OffsetDateTime now = utcNow();
            int changed = jdbc.update("UPDATE workflow_subscription_billing_job_item "
                            + "SET state = 'FAILED', invoice_id = NULL, failure_message = ?, updated_at = ? "
                            + "WHERE entity_id = ? AND job_id = ? AND item_number = ? AND state = 'RUNNING'",
                    message, now, entityId, jobId, itemNumber);
            if (changed == 1) {
                appendHistory(entityId, jobId, itemNumber, SubscriptionBillingJob.EventType.ITEM_FAILED,
                        "RUNNING", "FAILED", message, actor.id());
                platform.recordAuditEvent(actor, "Subscription billing job " + jobId + " item "
                        + itemNumber + " failed.");
            }
        });
    }

    private void finishJob(Actor actor, long entityId, long jobId) {
        independent.executeWithoutResult(status -> {
            List<JobItemRow> items = jdbc.query("SELECT state FROM workflow_subscription_billing_job_item "
                            + "WHERE entity_id = ? AND job_id = ?",
                    (rs, row) -> new JobItemRow(0, 0, null, null, rs.getString("state")), entityId, jobId);
            long successful = items.stream().filter(item -> item.state().equals("INVOICED")
                    || item.state().equals("NO_CHARGE")).count();
            long failed = items.stream().filter(item -> item.state().equals("FAILED")).count();
            long unfinished = items.stream().filter(item -> item.state().equals("PENDING")
                    || item.state().equals("RUNNING")).count();
            String state = unfinished > 0 ? "RUNNING" : failed == 0 ? "COMPLETED"
                    : successful == 0 ? "FAILED" : "PARTIAL";
            JobHeader header = findJob(entityId, jobId);
            if (header == null) throw new IllegalArgumentException("Subscription billing job does not exist for this entity.");
            if (!header.state().equals(state)) {
                OffsetDateTime now = utcNow();
                jdbc.update("UPDATE workflow_subscription_billing_job SET state = ?, updated_at = ? "
                        + "WHERE entity_id = ? AND id = ?", state, now, entityId, jobId);
                SubscriptionBillingJob.EventType event = switch (state) {
                    case "COMPLETED" -> SubscriptionBillingJob.EventType.JOB_COMPLETED;
                    case "PARTIAL" -> SubscriptionBillingJob.EventType.JOB_PARTIAL;
                    case "FAILED" -> SubscriptionBillingJob.EventType.JOB_FAILED;
                    default -> null;
                };
                if (event != null) {
                    appendHistory(entityId, jobId, null, event, header.state(), state,
                            "Job finished with " + successful + " successful and " + failed + " failed item(s).",
                            actor.id());
                    platform.recordAuditEvent(actor, "Subscription billing job " + jobId + " finished as " + state + ".");
                }
            }
        });
    }

    private JobHeader findJob(long entityId, long jobId) {
        return jdbc.query("SELECT id, entity_id, request_key, request_hash, state, item_count, created_at, updated_at "
                        + "FROM workflow_subscription_billing_job WHERE entity_id = ? AND id = ?",
                (rs, row) -> new JobHeader(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("request_key"),
                        rs.getString("request_hash"), rs.getString("state"), rs.getInt("item_count"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant()),
                entityId, jobId).stream().findFirst().orElse(null);
    }

    private void appendHistory(long entityId, long jobId, Integer itemNumber,
                               SubscriptionBillingJob.EventType eventType, String fromState,
                               String toState, String detail, String actorId) {
        String boundedDetail = detail == null ? "" : detail.substring(0, Math.min(detail.length(), MAX_FAILURE_MESSAGE));
        jdbc.update("INSERT INTO workflow_subscription_billing_job_history (entity_id, job_id, item_number, "
                        + "event_type, from_state, to_state, detail, actor_id, occurred_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, jobId, itemNumber, eventType.name(), fromState, toState, boundedDetail, actorId, utcNow());
    }

    private OffsetDateTime utcNow() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }

    private SubscriptionBillingResult existingResult(Actor actor, long entityId, long previewId) {
        try {
            return billing.subscriptionBillingResult(actor, entityId, previewId);
        } catch (IllegalArgumentException missingResult) {
            return null;
        }
    }

    private void validateSource(SubscriptionBillingSource source, LegalEntity entity, long previewId) {
        SubscriptionBillingPreview preview = source.preview();
        if (source.entityId() != entity.id() || preview.id() != previewId || source.accountId() < 1
                || !"PREVIEW".equals(preview.status())
                || !source.sourceKey().equals("SUBSCRIPTION-" + entity.id() + "-" + previewId)
                || !preview.currency().equals(entity.currency()) || preview.amount().signum() < 0
                || preview.amount().scale() > 2) {
            throw new IllegalArgumentException("Subscription preview is not eligible for same-entity invoicing.");
        }
    }

    private String taxRuleIssue(Actor actor, long entityId, String category, LocalDate invoiceDate) {
        PricingTaxRule rule;
        try {
            rule = pricing.taxRule(actor, entityId, category, invoiceDate);
        } catch (IllegalArgumentException unavailable) {
            return unavailable.getMessage() == null || unavailable.getMessage().isBlank()
                    ? "No matching invoice-date Pricing tax rule exists for the subscription."
                    : unavailable.getMessage();
        }
        if (rule == null || rule.id() < 1 || !rule.categoryCode().equals(category)
                || invoiceDate.isBefore(rule.startsOn()) || rule.endsOn() != null && invoiceDate.isAfter(rule.endsOn())) {
            return "No matching invoice-date Pricing tax rule exists for the subscription.";
        }
        return rule.inclusive() ? "Subscription amounts require an exclusive Pricing tax rule." : null;
    }

    private List<SubscriptionBillingBatchItemRequest> normalizeSelection(List<SubscriptionBillingBatchItemRequest> items) {
        if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("Select between one and one hundred Subscription previews.");
        }
        Set<Long> previewIds = new HashSet<>();
        for (SubscriptionBillingBatchItemRequest item : items) {
            if (item == null || !previewIds.add(item.previewId())) {
                throw new IllegalArgumentException("A Subscription preview may appear only once in a billing batch.");
            }
        }
        return items.stream().sorted(Comparator.comparingLong(SubscriptionBillingBatchItemRequest::previewId)).toList();
    }

    private String requestHash(List<SubscriptionBillingBatchPreview.Item> items) {
        StringBuilder canonical = new StringBuilder();
        for (SubscriptionBillingBatchPreview.Item item : items) {
            canonical.append(item.source().preview().id()).append('|');
            appendField(canonical, item.countryCode());
            appendField(canonical, item.taxCategoryCode());
            canonical.append('\n');
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Required SHA-256 is unavailable.", exception);
        }
    }

    private void appendField(StringBuilder canonical, String value) {
        if (value == null) {
            canonical.append("-1:");
            return;
        }
        canonical.append(value.length()).append(':').append(value);
    }

    private String normalizeRequestKey(String requestKey) {
        String normalized = requestKey == null ? "" : requestKey.strip().toUpperCase(Locale.ROOT);
        if (!REQUEST_KEY.matcher(normalized).matches()) {
            throw new IllegalArgumentException("A request key of one to sixty letters, digits, hyphens or underscores is required.");
        }
        return normalized;
    }

    private String normalizeCountry(String countryCode) {
        String normalized = countryCode == null ? "" : countryCode.strip().toUpperCase(Locale.ROOT);
        if (!COUNTRY.matcher(normalized).matches()) {
            throw new IllegalArgumentException("An explicit two-letter invoice country is required.");
        }
        return normalized;
    }

    private String normalizeCategory(String categoryCode) {
        String normalized = categoryCode == null ? "" : categoryCode.strip();
        if (normalized.isEmpty() || normalized.length() > MAX_CATEGORY) {
            throw new IllegalArgumentException("An explicit Pricing tax category is required.");
        }
        return normalized;
    }

    private String failureMessage(RuntimeException failure) {
        String detail = failure.getMessage() == null || failure.getMessage().isBlank()
                ? "Billing attempt failed." : failure.getMessage().strip();
        String message = failure.getClass().getSimpleName() + ": " + detail;
        return message.length() <= MAX_FAILURE_MESSAGE ? message : message.substring(0, MAX_FAILURE_MESSAGE);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private int count(List<SubscriptionBillingJob.Item> items, SubscriptionBillingJob.ItemState state) {
        return Math.toIntExact(items.stream().filter(item -> item.state() == state).count());
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may run Subscription billing jobs.");
        }
    }

    private void requirePositive(long identifier, String label) {
        if (identifier < 1) throw new IllegalArgumentException(label + " identifier must be positive.");
    }


    private record Registration(long jobId, String requestHash, boolean created) {}

    private record JobHeader(long id, long entityId, String requestKey, String requestHash, String state,
                             int itemCount, Instant createdAt, Instant updatedAt) {}

    private record JobItemRow(int itemNumber, long previewId, String countryCode, String taxCategoryCode, String state) {}
}