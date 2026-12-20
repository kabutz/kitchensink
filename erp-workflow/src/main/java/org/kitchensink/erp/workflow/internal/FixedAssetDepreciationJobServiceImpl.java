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
import org.kitchensink.erp.assets.api.AssetService;
import org.kitchensink.erp.assets.api.DepreciationPreview;
import org.kitchensink.erp.assets.api.DepreciationPreviewStatus;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.platform.api.PlatformService;
import org.kitchensink.erp.workflow.api.FixedAssetChargeResult;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationBatchItemRequest;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationBatchPreview;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJob;
import org.kitchensink.erp.workflow.api.FixedAssetDepreciationJobService;
import org.kitchensink.erp.workflow.api.FixedAssetPostingWorkflowService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Durable fixed-asset depreciation jobs; each item delegates its financial effect to the existing atomic posting. */
public class FixedAssetDepreciationJobServiceImpl implements FixedAssetDepreciationJobService {
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Z0-9][A-Z0-9_-]{0,59}");
    private static final int MAX_ITEMS = 100;
    private static final int MAX_FAILURE_MESSAGE = 500;

    private final JdbcTemplate jdbc;
    private final PlatformService platform;
    private final AssetService assets;
    private final FixedAssetPostingWorkflowService postings;
    private final Clock clock;
    private final TransactionTemplate independent;

    /**
     * Creates the durable job coordinator using the shared Workflow transaction manager.
     * @param jdbc transaction-aware Workflow-owned job persistence
     * @param platform entity authorization, audit trail and serialization boundary
     * @param assets read-only source of persisted depreciation previews
     * @param postings existing atomic fixed-asset posting operation
     * @param transactions shared transaction manager for item-level commits
     * @param clock controlled source for job, item and history timestamps
     */
    public FixedAssetDepreciationJobServiceImpl(JdbcTemplate jdbc, PlatformService platform, AssetService assets,
                                                FixedAssetPostingWorkflowService postings,
                                                PlatformTransactionManager transactions, Clock clock) {
        this.jdbc = Objects.requireNonNull(jdbc);
        this.platform = Objects.requireNonNull(platform);
        this.assets = Objects.requireNonNull(assets);
        this.postings = Objects.requireNonNull(postings);
        this.clock = Objects.requireNonNull(clock);
        independent = new TransactionTemplate(Objects.requireNonNull(transactions));
        independent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** {@inheritDoc} */
    @Override
    public FixedAssetDepreciationBatchPreview previewBatch(Actor actor, long entityId,
                                                           List<FixedAssetDepreciationBatchItemRequest> items) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        LegalEntity entity = platform.legalEntity(actor, entityId);
        List<FixedAssetDepreciationBatchItemRequest> selected = normalizeSelection(items);
        List<FixedAssetDepreciationBatchPreview.Item> preview = new ArrayList<>(selected.size());
        for (int index = 0; index < selected.size(); index++) {
            preview.add(previewItem(actor, entity, index + 1, selected.get(index)));
        }
        return new FixedAssetDepreciationBatchPreview(preview);
    }

    /** {@inheritDoc} */
    @Override
    public FixedAssetDepreciationJob executeBatch(Actor actor, long entityId, String requestKey,
                                                  List<FixedAssetDepreciationBatchItemRequest> items) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        String key = normalizeRequestKey(requestKey);
        platform.legalEntity(actor, entityId);
        List<FixedAssetDepreciationBatchItemRequest> selected = normalizeSelection(items);
        String hash = requestHash(selected);
        Registration registration = independent.execute(status -> createOrReadJob(actor, entityId, key,
                hash, selected));
        if (registration == null) {
            throw new IllegalStateException("Fixed-asset depreciation job registration returned no result.");
        }
        if (registration.created()) processJob(actor, entityId, registration.jobId());
        return job(actor, entityId, registration.jobId());
    }

    /** {@inheritDoc} */
    @Override
    public FixedAssetDepreciationJob job(Actor actor, long entityId, long jobId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(jobId, "Fixed-asset depreciation job");
        platform.legalEntity(actor, entityId);
        JobHeader header = findJob(entityId, jobId);
        if (header == null) {
            throw new IllegalArgumentException("Fixed-asset depreciation job does not exist for this entity.");
        }
        List<FixedAssetDepreciationJob.Item> items = jdbc.query("SELECT item_number, asset_id, preview_id, state, "
                        + "amount, currency, posting_date, charge_id, journal_id, journal_reference, source_reference, "
                        + "asset_evidence_id, attempts, failure_message, updated_at "
                        + "FROM workflow_fixed_asset_depreciation_job_item WHERE entity_id = ? AND job_id = ? "
                        + "ORDER BY item_number",
                (rs, row) -> new FixedAssetDepreciationJob.Item(rs.getInt("item_number"), rs.getLong("asset_id"),
                        rs.getLong("preview_id"), FixedAssetDepreciationJob.ItemState.valueOf(rs.getString("state")),
                        rs.getBigDecimal("amount"), rs.getString("currency"),
                        rs.getObject("posting_date", LocalDate.class), rs.getObject("charge_id", Long.class),
                        rs.getObject("journal_id", Long.class), rs.getString("journal_reference"),
                        rs.getString("source_reference"), rs.getObject("asset_evidence_id", Long.class),
                        rs.getInt("attempts"), rs.getString("failure_message"),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant()), entityId, jobId);
        List<FixedAssetDepreciationJob.HistoryEntry> history = jdbc.query(
                "SELECT id, item_number, event_type, from_state, to_state, detail, actor_id, occurred_at "
                        + "FROM workflow_fixed_asset_depreciation_job_history WHERE entity_id = ? AND job_id = ? "
                        + "ORDER BY id",
                (rs, row) -> new FixedAssetDepreciationJob.HistoryEntry(rs.getLong("id"),
                        rs.getObject("item_number", Integer.class),
                        FixedAssetDepreciationJob.EventType.valueOf(rs.getString("event_type")),
                        rs.getString("from_state"), rs.getString("to_state"), rs.getString("detail"),
                        rs.getString("actor_id"), rs.getObject("occurred_at", OffsetDateTime.class).toInstant()),
                entityId, jobId);
        int posted = count(items, FixedAssetDepreciationJob.ItemState.POSTED);
        int failed = count(items, FixedAssetDepreciationJob.ItemState.FAILED);
        return new FixedAssetDepreciationJob(header.id(), header.entityId(), header.requestKey(),
                FixedAssetDepreciationJob.State.valueOf(header.state()), header.itemCount(), posted, failed,
                header.createdAt(), header.updatedAt(), items, history);
    }

    /** {@inheritDoc} */
    @Override
    public FixedAssetDepreciationJob recoverJob(Actor actor, long entityId, long jobId) {
        requireAdministrator(actor);
        requirePositive(entityId, "Legal entity");
        requirePositive(jobId, "Fixed-asset depreciation job");
        platform.legalEntity(actor, entityId);
        if (findJob(entityId, jobId) == null) {
            throw new IllegalArgumentException("Fixed-asset depreciation job does not exist for this entity.");
        }
        processJob(actor, entityId, jobId);
        return job(actor, entityId, jobId);
    }

    private FixedAssetDepreciationBatchPreview.Item previewItem(Actor actor, LegalEntity entity, int itemNumber,
                                                                 FixedAssetDepreciationBatchItemRequest request) {
        List<DepreciationPreview> previews;
        try {
            previews = assets.depreciationPreviews(actor, entity.id(), request.assetId());
        } catch (IllegalArgumentException missingAsset) {
            return missingPreview(itemNumber, request);
        }
        DepreciationPreview preview = previews.stream().filter(candidate -> candidate.id() == request.previewId())
                .findFirst().orElse(null);
        if (preview == null || preview.entityId() != entity.id() || preview.assetId() != request.assetId()) {
            return missingPreview(itemNumber, request);
        }
        if (preview.depreciationAmount().signum() < 0) {
            throw new IllegalStateException("Assets returned a negative depreciation preview amount.");
        }
        FixedAssetDepreciationBatchPreview.Readiness readiness;
        String detail;
        if (preview.status() != DepreciationPreviewStatus.APPROVED_PREVIEW) {
            readiness = FixedAssetDepreciationBatchPreview.Readiness.NOT_APPROVED;
            detail = "The depreciation preview has not been approved by Assets.";
        } else if (preview.depreciationAmount().signum() == 0) {
            readiness = FixedAssetDepreciationBatchPreview.Readiness.ZERO_CHARGE;
            detail = "The approved preview has no positive charge to post.";
        } else {
            readiness = FixedAssetDepreciationBatchPreview.Readiness.READY;
            detail = "";
        }
        return new FixedAssetDepreciationBatchPreview.Item(itemNumber, request.assetId(), request.previewId(),
                readiness, preview.depreciationAmount(), entity.currency(), preview.periodEndsOn(), detail);
    }

    private FixedAssetDepreciationBatchPreview.Item missingPreview(int itemNumber,
                                                                    FixedAssetDepreciationBatchItemRequest request) {
        return new FixedAssetDepreciationBatchPreview.Item(itemNumber, request.assetId(), request.previewId(),
                FixedAssetDepreciationBatchPreview.Readiness.NOT_FOUND, null, null, null,
                "The selected preview does not belong to this asset and legal entity.");
    }

    /** Creates one immutable selected set under the entity serialization lock or returns an exact replay. */
    private Registration createOrReadJob(Actor actor, long entityId, String requestKey, String hash,
                                         List<FixedAssetDepreciationBatchItemRequest> items) {
        lockEntity(entityId);
        Registration existing = findJobByRequestKey(entityId, requestKey);
        if (existing != null) {
            if (!hash.equals(existing.requestHash())) {
                throw new IllegalArgumentException(
                        "A different fixed-asset depreciation batch already uses this request key.");
            }
            return existing;
        }

        long jobId = insertJob(entityId, requestKey, hash, actor.id(), items.size());
        OffsetDateTime now = utcNow();
        for (int index = 0; index < items.size(); index++) {
            FixedAssetDepreciationBatchItemRequest item = items.get(index);
            jdbc.update("INSERT INTO workflow_fixed_asset_depreciation_job_item (entity_id, job_id, item_number, "
                            + "asset_id, preview_id, state, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?)",
                    entityId, jobId, index + 1, item.assetId(), item.previewId(), now, now);
        }
        appendHistory(entityId, jobId, null, FixedAssetDepreciationJob.EventType.JOB_CREATED,
                null, "PENDING", "Created a " + items.size() + "-item fixed-asset depreciation job.", actor.id());
        platform.recordAuditEvent(actor, "Fixed-asset depreciation job " + jobId + " created with "
                + items.size() + " selected preview(s).");
        return new Registration(jobId, hash, true);
    }

    private long insertJob(long entityId, String requestKey, String hash, String actorId, int itemCount) {
        KeyHolder key = new GeneratedKeyHolder();
        OffsetDateTime now = utcNow();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO workflow_fixed_asset_depreciation_job "
                            + "(entity_id, request_key, request_hash, state, item_count, created_by, created_at, "
                            + "updated_at) VALUES (?, ?, ?, 'PENDING', ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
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
            throw new IllegalStateException("Fixed-asset depreciation job did not receive an identifier.");
        }
        return number.longValue();
    }

    private Registration findJobByRequestKey(long entityId, String requestKey) {
        return jdbc.query("SELECT id, request_hash FROM workflow_fixed_asset_depreciation_job "
                        + "WHERE entity_id = ? AND request_key = ?",
                (rs, row) -> new Registration(rs.getLong("id"), rs.getString("request_hash"), false),
                entityId, requestKey).stream().findFirst().orElse(null);
    }

    /** Processes each pending or recoverable item in its own transaction. */
    private void processJob(Actor actor, long entityId, long jobId) {
        if (!markJobRunning(actor, entityId, jobId)) return;
        List<JobItemRow> items = jdbc.query("SELECT item_number, asset_id, preview_id, state "
                        + "FROM workflow_fixed_asset_depreciation_job_item WHERE entity_id = ? AND job_id = ? "
                        + "ORDER BY item_number",
                (rs, row) -> new JobItemRow(rs.getInt("item_number"), rs.getLong("asset_id"),
                        rs.getLong("preview_id"), rs.getString("state")), entityId, jobId);
        for (JobItemRow item : items) {
            if (!item.state().equals("PENDING") && !item.state().equals("RUNNING")
                    && !item.state().equals("FAILED")) {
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
            if (header == null) {
                throw new IllegalArgumentException("Fixed-asset depreciation job does not exist for this entity.");
            }
            if (header.state().equals(FixedAssetDepreciationJob.State.COMPLETED.name())) return false;
            OffsetDateTime now = utcNow();
            jdbc.update("UPDATE workflow_fixed_asset_depreciation_job SET state = 'RUNNING', updated_at = ? "
                    + "WHERE entity_id = ? AND id = ?", now, entityId, jobId);
            FixedAssetDepreciationJob.EventType event = header.state().equals("PENDING")
                    ? FixedAssetDepreciationJob.EventType.JOB_EXECUTION_STARTED
                    : FixedAssetDepreciationJob.EventType.JOB_RECOVERY_STARTED;
            appendHistory(entityId, jobId, null, event, header.state(), "RUNNING",
                    "Job execution started.", actor.id());
            platform.recordAuditEvent(actor, "Fixed-asset depreciation job " + jobId + " started or resumed.");
            return true;
        });
        return Boolean.TRUE.equals(started);
    }

    private boolean markItemRunning(Actor actor, long entityId, long jobId, int itemNumber) {
        Boolean started = independent.execute(status -> {
            List<ItemStatus> rows = jdbc.query("SELECT state, attempts FROM "
                            + "workflow_fixed_asset_depreciation_job_item WHERE entity_id = ? AND job_id = ? "
                            + "AND item_number = ? FOR UPDATE",
                    (rs, row) -> new ItemStatus(rs.getString("state"), rs.getInt("attempts")),
                    entityId, jobId, itemNumber);
            if (rows.isEmpty()) throw new IllegalStateException("Fixed-asset depreciation job item is missing.");
            ItemStatus item = rows.getFirst();
            if (item.state().equals("POSTED")) return false;
            int attempt = item.attempts() + 1;
            OffsetDateTime now = utcNow();
            jdbc.update("UPDATE workflow_fixed_asset_depreciation_job_item SET state = 'RUNNING', attempts = ?, "
                            + "failure_message = NULL, updated_at = ? WHERE entity_id = ? AND job_id = ? "
                            + "AND item_number = ?",
                    attempt, now, entityId, jobId, itemNumber);
            FixedAssetDepreciationJob.EventType event = item.state().equals("PENDING")
                    ? FixedAssetDepreciationJob.EventType.ITEM_ATTEMPT_STARTED
                    : FixedAssetDepreciationJob.EventType.ITEM_RECOVERY_STARTED;
            appendHistory(entityId, jobId, itemNumber, event, item.state(), "RUNNING",
                    "Posting attempt " + attempt + " started.", actor.id());
            platform.recordAuditEvent(actor, "Fixed-asset depreciation job " + jobId + " item "
                    + itemNumber + " attempt " + attempt + " started.");
            return true;
        });
        return Boolean.TRUE.equals(started);
    }

    /** Commits the posted charge result and item history with the delegated posting transaction. */
    private void postOneItem(Actor actor, long entityId, long jobId, JobItemRow item) {
        independent.executeWithoutResult(status -> {
            FixedAssetChargeResult charge = postings.postDepreciation(actor, entityId, item.assetId(), item.previewId());
            validateCharge(charge, entityId, item);
            OffsetDateTime now = utcNow();
            int changed = jdbc.update("UPDATE workflow_fixed_asset_depreciation_job_item SET state = 'POSTED', "
                            + "amount = ?, currency = ?, posting_date = ?, charge_id = ?, journal_id = ?, "
                            + "journal_reference = ?, source_reference = ?, asset_evidence_id = ?, "
                            + "failure_message = NULL, updated_at = ? WHERE entity_id = ? AND job_id = ? "
                            + "AND item_number = ? AND state = 'RUNNING'",
                    charge.amount(), charge.currency(), charge.postingDate(), charge.id(), charge.journalId(),
                    charge.journalReference(), charge.sourceReference(), charge.assetEvidenceId(), now,
                    entityId, jobId, item.itemNumber());
            if (changed != 1) throw new IllegalStateException("Fixed-asset depreciation job item changed during posting.");
            appendHistory(entityId, jobId, item.itemNumber(), FixedAssetDepreciationJob.EventType.ITEM_POSTED,
                    "RUNNING", "POSTED", "Depreciation charge " + charge.id() + " posted with journal "
                            + charge.journalReference() + ".", actor.id());
            platform.recordAuditEvent(actor, "Fixed-asset depreciation job " + jobId + " item "
                    + item.itemNumber() + " posted charge " + charge.id() + ".");
        });
    }

    private void validateCharge(FixedAssetChargeResult charge, long entityId, JobItemRow item) {
        if (charge == null || charge.entityId() != entityId || charge.assetId() != item.assetId()
                || charge.previewId() != item.previewId() || !"DEPRECIATION".equals(charge.eventType())
                || charge.amount() == null || charge.amount().signum() <= 0 || charge.currency() == null
                || charge.currency().isBlank() || charge.postingDate() == null || charge.id() < 1
                || charge.journalId() < 1 || charge.journalReference() == null
                || charge.journalReference().isBlank() || charge.sourceReference() == null
                || charge.sourceReference().isBlank() || charge.assetEvidenceId() < 1) {
            throw new IllegalStateException("Fixed-asset posting returned inconsistent depreciation evidence.");
        }
    }

    private void recordItemFailure(Actor actor, long entityId, long jobId, int itemNumber, String message) {
        independent.executeWithoutResult(status -> {
            OffsetDateTime now = utcNow();
            int changed = jdbc.update("UPDATE workflow_fixed_asset_depreciation_job_item SET state = 'FAILED', "
                            + "amount = NULL, currency = NULL, posting_date = NULL, charge_id = NULL, journal_id = NULL, "
                            + "journal_reference = NULL, source_reference = NULL, asset_evidence_id = NULL, "
                            + "failure_message = ?, updated_at = ? WHERE entity_id = ? AND job_id = ? "
                            + "AND item_number = ? AND state = 'RUNNING'",
                    message, now, entityId, jobId, itemNumber);
            if (changed == 1) {
                appendHistory(entityId, jobId, itemNumber, FixedAssetDepreciationJob.EventType.ITEM_FAILED,
                        "RUNNING", "FAILED", message, actor.id());
                platform.recordAuditEvent(actor, "Fixed-asset depreciation job " + jobId + " item "
                        + itemNumber + " failed.");
            }
        });
    }

    private void finishJob(Actor actor, long entityId, long jobId) {
        independent.executeWithoutResult(status -> {
            List<String> itemStates = jdbc.queryForList("SELECT state FROM "
                    + "workflow_fixed_asset_depreciation_job_item WHERE entity_id = ? AND job_id = ?",
                    String.class, entityId, jobId);
            long posted = itemStates.stream().filter("POSTED"::equals).count();
            long failed = itemStates.stream().filter("FAILED"::equals).count();
            long unfinished = itemStates.stream().filter(state -> state.equals("PENDING") || state.equals("RUNNING"))
                    .count();
            String state = unfinished > 0 ? "RUNNING" : failed == 0 ? "COMPLETED"
                    : posted == 0 ? "FAILED" : "PARTIAL";
            JobHeader header = findJob(entityId, jobId);
            if (header == null) {
                throw new IllegalArgumentException("Fixed-asset depreciation job does not exist for this entity.");
            }
            if (!header.state().equals(state)) {
                OffsetDateTime now = utcNow();
                jdbc.update("UPDATE workflow_fixed_asset_depreciation_job SET state = ?, updated_at = ? "
                        + "WHERE entity_id = ? AND id = ?", state, now, entityId, jobId);
                FixedAssetDepreciationJob.EventType event = switch (state) {
                    case "COMPLETED" -> FixedAssetDepreciationJob.EventType.JOB_COMPLETED;
                    case "PARTIAL" -> FixedAssetDepreciationJob.EventType.JOB_PARTIAL;
                    case "FAILED" -> FixedAssetDepreciationJob.EventType.JOB_FAILED;
                    default -> null;
                };
                if (event != null) {
                    appendHistory(entityId, jobId, null, event, header.state(), state,
                            "Job finished with " + posted + " posted and " + failed + " failed item(s).", actor.id());
                    platform.recordAuditEvent(actor, "Fixed-asset depreciation job " + jobId + " finished as "
                            + state + ".");
                }
            }
        });
    }

    private JobHeader findJob(long entityId, long jobId) {
        return jdbc.query("SELECT id, entity_id, request_key, request_hash, state, item_count, created_at, updated_at "
                        + "FROM workflow_fixed_asset_depreciation_job WHERE entity_id = ? AND id = ?",
                (rs, row) -> new JobHeader(rs.getLong("id"), rs.getLong("entity_id"), rs.getString("request_key"),
                        rs.getString("request_hash"), rs.getString("state"), rs.getInt("item_count"),
                        rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                        rs.getObject("updated_at", OffsetDateTime.class).toInstant()),
                entityId, jobId).stream().findFirst().orElse(null);
    }

    private void appendHistory(long entityId, long jobId, Integer itemNumber,
                               FixedAssetDepreciationJob.EventType eventType, String fromState,
                               String toState, String detail, String actorId) {
        String boundedDetail = detail == null ? "" : detail.substring(0, Math.min(detail.length(), MAX_FAILURE_MESSAGE));
        jdbc.update("INSERT INTO workflow_fixed_asset_depreciation_job_history (entity_id, job_id, item_number, "
                        + "event_type, from_state, to_state, detail, actor_id, occurred_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                entityId, jobId, itemNumber, eventType.name(), fromState, toState, boundedDetail, actorId, utcNow());
    }

    private OffsetDateTime utcNow() {
        return clock.instant().atOffset(ZoneOffset.UTC);
    }

    private List<FixedAssetDepreciationBatchItemRequest> normalizeSelection(
            List<FixedAssetDepreciationBatchItemRequest> items) {
        if (items == null || items.isEmpty() || items.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("Select between one and one hundred depreciation previews.");
        }
        Set<Selection> selected = new HashSet<>();
        for (FixedAssetDepreciationBatchItemRequest item : items) {
            if (item == null || !selected.add(new Selection(item.assetId(), item.previewId()))) {
                throw new IllegalArgumentException("A depreciation preview may appear only once per asset in a batch.");
            }
        }
        return items.stream().sorted(Comparator.comparingLong(FixedAssetDepreciationBatchItemRequest::assetId)
                .thenComparingLong(FixedAssetDepreciationBatchItemRequest::previewId)).toList();
    }

    private String requestHash(List<FixedAssetDepreciationBatchItemRequest> items) {
        StringBuilder canonical = new StringBuilder();
        for (FixedAssetDepreciationBatchItemRequest item : items) {
            canonical.append(item.assetId()).append('|').append(item.previewId()).append('\n');
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Required SHA-256 is unavailable.", exception);
        }
    }

    private String normalizeRequestKey(String requestKey) {
        String normalized = requestKey == null ? "" : requestKey.strip().toUpperCase(Locale.ROOT);
        if (!REQUEST_KEY.matcher(normalized).matches()) {
            throw new IllegalArgumentException(
                    "A request key of one to sixty letters, digits, hyphens or underscores is required.");
        }
        return normalized;
    }

    private String failureMessage(RuntimeException failure) {
        String detail = failure.getMessage() == null || failure.getMessage().isBlank()
                ? "Posting attempt failed." : failure.getMessage().strip();
        String message = failure.getClass().getSimpleName() + ": " + detail;
        return message.length() <= MAX_FAILURE_MESSAGE ? message : message.substring(0, MAX_FAILURE_MESSAGE);
    }

    private void lockEntity(long entityId) {
        jdbc.queryForObject("SELECT id FROM legal_entity WHERE id = ? FOR UPDATE", Long.class, entityId);
    }

    private int count(List<FixedAssetDepreciationJob.Item> items, FixedAssetDepreciationJob.ItemState state) {
        return Math.toIntExact(items.stream().filter(item -> item.state() == state).count());
    }

    private void requireAdministrator(Actor actor) {
        if (actor == null || actor.role() != Actor.Role.ADMIN) {
            throw new SecurityException("Only administrators may run fixed-asset depreciation jobs.");
        }
    }

    private void requirePositive(long identifier, String label) {
        if (identifier < 1) throw new IllegalArgumentException(label + " identifier must be positive.");
    }

    private record Registration(long jobId, String requestHash, boolean created) {}

    private record JobHeader(long id, long entityId, String requestKey, String requestHash, String state,
                             int itemCount, Instant createdAt, Instant updatedAt) {}

    private record JobItemRow(int itemNumber, long assetId, long previewId, String state) {}

    private record ItemStatus(String state, int attempts) {}

    private record Selection(long assetId, long previewId) {}
}