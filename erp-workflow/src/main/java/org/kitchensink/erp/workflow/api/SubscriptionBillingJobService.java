// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Previews, executes and recovers explicit batches of persisted Subscription renewal previews. */
public interface SubscriptionBillingJobService {
    /**
     * Reads the selected sources and tax-rule readiness without creating a job, invoice, journal or result.
     * @param actor administrator invoking the preview
     * @param entityId owning legal entity
     * @param items unique entity-scoped preview IDs and explicit tax inputs
     * @return deterministic source and tax-readiness rows
     * @throws IllegalArgumentException for an empty, oversized, duplicate or invalid selection
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    SubscriptionBillingBatchPreview previewBatch(Actor actor, long entityId,
                                                  List<SubscriptionBillingBatchItemRequest> items);

    /**
     * Creates and runs a durable job; each preview's invoice, journal and successful item result commit atomically,
     * while a failed item is recorded without undoing earlier completed previews. An exact entity/request-key retry
     * returns the original job; the same key with changed normalized inputs is rejected. Use {@link #recoverBillingJob}
     * to retry failed or interrupted items.
     *
     * @param actor administrator invoking the batch
     * @param entityId owning legal entity
     * @param requestKey stable entity-scoped idempotency key for this selected set
     * @param items explicit preview IDs and per-preview tax inputs
     * @return the durable job and its current item outcomes
     * @throws IllegalArgumentException for invalid selection, request key or changed-key replay
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    SubscriptionBillingJob executeBatch(Actor actor, long entityId, String requestKey,
                                         List<SubscriptionBillingBatchItemRequest> items);

    /**
     * Reads one durable same-entity job and all item outcomes.
     * @param actor administrator inspecting the job
     * @param entityId owning legal entity
     * @param jobId durable job identifier
     * @return persisted job and item outcomes
     * @throws IllegalArgumentException when the job does not belong to this entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    SubscriptionBillingJob billingJob(Actor actor, long entityId, long jobId);

    /**
     * Retries only pending, running or failed items using their stored preview IDs and tax inputs.
     * @param actor administrator invoking recovery
     * @param entityId owning legal entity
     * @param jobId durable job identifier
     * @return updated persisted job and item outcomes
     * @throws IllegalArgumentException when the job does not belong to this entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    SubscriptionBillingJob recoverBillingJob(Actor actor, long entityId, long jobId);
}