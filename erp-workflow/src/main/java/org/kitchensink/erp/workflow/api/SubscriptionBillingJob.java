// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Durable status and per-preview outcomes for one explicitly submitted Subscription billing batch.
 * @param id durable Workflow job identifier
 * @param entityId owning legal entity
 * @param requestKey entity-scoped idempotency key
 * @param state overall batch lifecycle
 * @param totalItems selected preview count
 * @param invoicedItems successfully invoiced item count
 * @param noChargeItems successful zero-charge item count
 * @param failedItems failed item count
 * @param createdAt persisted creation instant
 * @param updatedAt last persisted job-state change
 * @param items immutable per-preview outcomes in deterministic order
 * @param history append-only job and item state transitions in sequence order
 */
public record SubscriptionBillingJob(long id, long entityId, String requestKey, State state,
                                     int totalItems, int invoicedItems, int noChargeItems, int failedItems,
                                     Instant createdAt, Instant updatedAt, List<Item> items, List<HistoryEntry> history) {
    /** Overall lifecycle of the batch job. */
    public enum State {
        /** Durable request is queued and has not started processing. */
        PENDING,
        /** One or more item transactions are being processed or remain recoverable. */
        RUNNING,
        /** Every item completed as invoiced or no-charge. */
        COMPLETED,
        /** At least one item completed and at least one remains failed. */
        PARTIAL,
        /** No item completed and at least one item failed. */
        FAILED
    }

    /**
     * Outcome of one selected preview; successful invoice IDs refer to the durable Workflow result.
     * @param itemNumber one-based position in this job
     * @param previewId immutable Subscription preview identifier
     * @param state persisted per-item lifecycle
     * @param countryCode explicit stored invoice country, or {@code null} for no-charge inputs
     * @param taxCategoryCode explicit stored Pricing category, or {@code null} for no-charge inputs
     * @param invoiceId posted invoice identifier for an invoiced item
     * @param attempts number of item execution attempts
     * @param failureMessage last failure reason, empty unless failed
     * @param updatedAt last persisted item-state change
     */
    public record Item(int itemNumber, long previewId, ItemState state, String countryCode,
                       String taxCategoryCode, Long invoiceId, int attempts,
                       String failureMessage, Instant updatedAt) {
        /** Validates the persisted item view. */
        public Item {
            if (itemNumber < 1 || previewId < 1 || attempts < 0) {
                throw new IllegalArgumentException("Subscription billing job item identifiers and attempts are invalid.");
            }
            Objects.requireNonNull(state, "state");
            failureMessage = failureMessage == null ? "" : failureMessage;
            Objects.requireNonNull(updatedAt, "updatedAt");
            if (state == ItemState.INVOICED && (invoiceId == null || invoiceId < 1)) {
                throw new IllegalArgumentException("An invoiced job item requires its invoice identifier.");
            }
            if (state != ItemState.INVOICED && invoiceId != null) {
                throw new IllegalArgumentException("Only an invoiced job item may carry an invoice identifier.");
            }
            if ((state == ItemState.FAILED) != !failureMessage.isEmpty()) {
                throw new IllegalArgumentException("Only a failed job item carries a failure message.");
            }
        }
    }

    /** Item-level execution state. */
    public enum ItemState {
        /** Ready for the next execution or recovery attempt. */
        PENDING,
        /** A persisted attempt is in progress and can be safely replayed after restart. */
        RUNNING,
        /** A posted invoice and journal are linked to the preview. */
        INVOICED,
        /** The immutable preview amount was zero; no invoice or journal was created. */
        NO_CHARGE,
        /** This attempt failed and can be retried using the stored tax inputs. */
        FAILED
    }

    /**
     * Append-only audit event for a job-level or item-level status transition.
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
                throw new IllegalArgumentException("Subscription billing history sequence is invalid.");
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
        /** A pending or partial job began processing. */
        JOB_EXECUTION_STARTED,
        /** Recovery restarted a running, partial or failed job. */
        JOB_RECOVERY_STARTED,
        /** A queued item began its first attempt. */
        ITEM_ATTEMPT_STARTED,
        /** A failed or interrupted item began a retry. */
        ITEM_RECOVERY_STARTED,
        /** An invoice was posted for the selected preview. */
        ITEM_INVOICED,
        /** A zero-charge preview completed without an invoice. */
        ITEM_NO_CHARGE,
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
    public SubscriptionBillingJob {
        if (id < 1 || entityId < 1 || totalItems < 1 || invoicedItems < 0 || noChargeItems < 0
                || failedItems < 0 || invoicedItems + noChargeItems + failedItems > totalItems) {
            throw new IllegalArgumentException("Subscription billing job summary is invalid.");
        }
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
        items = List.copyOf(items);
        history = List.copyOf(history);
        if (items.size() != totalItems) throw new IllegalArgumentException("Job item count does not match its header.");
    }
}