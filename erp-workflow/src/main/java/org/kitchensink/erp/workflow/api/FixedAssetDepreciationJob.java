// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Durable status and per-preview outcomes for one explicitly submitted fixed-asset depreciation batch.
 * @param id durable Workflow job identifier
 * @param entityId owning legal entity
 * @param requestKey entity-scoped idempotency key
 * @param state overall batch lifecycle
 * @param totalItems selected preview count
 * @param postedItems successfully posted item count
 * @param failedItems failed item count
 * @param createdAt persisted creation instant
 * @param updatedAt last persisted job-state change
 * @param items immutable per-preview outcomes in deterministic order
 * @param history append-only job and item state transitions in sequence order
 */
public record FixedAssetDepreciationJob(long id, long entityId, String requestKey, State state, int totalItems,
                                        int postedItems, int failedItems, Instant createdAt, Instant updatedAt,
                                        List<Item> items, List<HistoryEntry> history) {
    /** Overall lifecycle of the batch job. */
    public enum State {
        /** Durable request is queued and has not started processing. */
        PENDING,
        /** One or more items are being processed or remain recoverable. */
        RUNNING,
        /** Every selected preview was posted successfully. */
        COMPLETED,
        /** At least one preview posted and at least one remains failed. */
        PARTIAL,
        /** No preview posted successfully and at least one item failed. */
        FAILED
    }

    /** Persisted outcome of one selected depreciation preview.
     * @param itemNumber one-based position in this job
     * @param assetId selected entity-owned asset
     * @param previewId immutable Assets depreciation preview identifier
     * @param state persisted per-item lifecycle
     * @param amount exact amount returned by the posting workflow, or {@code null} unless posted
     * @param currency functional currency, or {@code null} unless posted
     * @param postingDate exact approved preview month-end, or {@code null} unless posted
     * @param chargeId Workflow charge identifier, or {@code null} unless posted
     * @param journalId Accounting journal identifier, or {@code null} unless posted
     * @param journalReference exact Accounting journal reference, or {@code null} unless posted
     * @param sourceReference exact Accounting source reference, or {@code null} unless posted
     * @param assetEvidenceId Assets ledger evidence identifier, or {@code null} unless posted
     * @param attempts number of item execution attempts
     * @param failureMessage last failure reason, empty unless failed
     * @param updatedAt last persisted item-state change
     */
    public record Item(int itemNumber, long assetId, long previewId, ItemState state, BigDecimal amount,
                       String currency, LocalDate postingDate, Long chargeId, Long journalId,
                       String journalReference, String sourceReference, Long assetEvidenceId,
                       int attempts, String failureMessage, Instant updatedAt) {
        /** Validates the persisted item view. */
        public Item {
            if (itemNumber < 1 || assetId < 1 || previewId < 1 || attempts < 0) {
                throw new IllegalArgumentException("Fixed-asset depreciation job item identifiers are invalid.");
            }
            Objects.requireNonNull(state, "state");
            failureMessage = failureMessage == null ? "" : failureMessage;
            Objects.requireNonNull(updatedAt, "updatedAt");
            boolean posted = state == ItemState.POSTED;
            if (posted && (amount == null || amount.signum() <= 0 || currency == null || postingDate == null
                    || chargeId == null || chargeId < 1 || journalId == null || journalId < 1
                    || journalReference == null || journalReference.isBlank()
                    || sourceReference == null || sourceReference.isBlank()
                    || assetEvidenceId == null || assetEvidenceId < 1)) {
                throw new IllegalArgumentException("A posted depreciation item requires its exact charge evidence.");
            }
            if (!posted && (amount != null || currency != null || postingDate != null || chargeId != null
                    || journalId != null || journalReference != null || sourceReference != null
                    || assetEvidenceId != null)) {
                throw new IllegalArgumentException("Only a posted depreciation item may carry charge evidence.");
            }
            if ((state == ItemState.FAILED) != !failureMessage.isEmpty()) {
                throw new IllegalArgumentException("Only a failed depreciation item carries a failure message.");
            }
        }
    }

    /** Item-level execution state. */
    public enum ItemState {
        /** Ready for first execution or recovery after an interrupted request. */
        PENDING,
        /** A persisted attempt is in progress and can be safely replayed after restart. */
        RUNNING,
        /** The approved preview was posted and its exact charge evidence is stored. */
        POSTED,
        /** This attempt failed and can be retried without resubmitting posted items. */
        FAILED
    }

    /** Append-only audit event for a job-level or item-level status transition.
     * @param sequence database order within the durable job history
     * @param itemNumber one-based item number, or {@code null} for a job-level event
     * @param eventType operation recorded
     * @param fromState prior lifecycle state, or {@code null} for job creation
     * @param toState lifecycle state after the event
     * @param detail bounded explanatory detail
     * @param actorId administrator who initiated the operation
     * @param occurredAt timestamp from the controlled Workflow clock
     */
    public record HistoryEntry(long sequence, Integer itemNumber, EventType eventType, String fromState,
                               String toState, String detail, String actorId, Instant occurredAt) {
        /** Validates the persisted transition view. */
        public HistoryEntry {
            if (sequence < 1 || itemNumber != null && itemNumber < 1) {
                throw new IllegalArgumentException("Fixed-asset depreciation history sequence is invalid.");
            }
            Objects.requireNonNull(eventType, "eventType");
            Objects.requireNonNull(toState, "toState");
            detail = detail == null ? "" : detail;
            Objects.requireNonNull(actorId, "actorId");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    /** Event type recorded for a job or item lifecycle transition. */
    public enum EventType {
        /** A new durable request was accepted. */
        JOB_CREATED,
        /** A queued job began processing. */
        JOB_EXECUTION_STARTED,
        /** Recovery restarted a running, partial or failed job. */
        JOB_RECOVERY_STARTED,
        /** A pending item began its first attempt. */
        ITEM_ATTEMPT_STARTED,
        /** A failed or interrupted item began a retry. */
        ITEM_RECOVERY_STARTED,
        /** The fixed-asset depreciation preview was posted. */
        ITEM_POSTED,
        /** An item attempt failed and can be retried. */
        ITEM_FAILED,
        /** Every selected item completed. */
        JOB_COMPLETED,
        /** Some items completed while others remain failed. */
        JOB_PARTIAL,
        /** Every item failed. */
        JOB_FAILED
    }

    /** Validates and defensively copies the job view. */
    public FixedAssetDepreciationJob {
        if (id < 1 || entityId < 1 || totalItems < 1 || postedItems < 0 || failedItems < 0
                || postedItems + failedItems > totalItems) {
            throw new IllegalArgumentException("Fixed-asset depreciation job summary is invalid.");
        }
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        items = List.copyOf(items);
        history = List.copyOf(history);
        if (items.size() != totalItems) {
            throw new IllegalArgumentException("Job item count does not match its header.");
        }
    }
}