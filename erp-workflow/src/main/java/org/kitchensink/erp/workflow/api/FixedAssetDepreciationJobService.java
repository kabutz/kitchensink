// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Previews, executes and recovers explicit batches of persisted fixed-asset depreciation previews. */
public interface FixedAssetDepreciationJobService {
    /**
     * Reads the selected Assets previews without creating a job, charge, journal or audit event.
     * @param actor administrator invoking the preview
     * @param entityId owning legal entity
     * @param items unique entity-scoped asset and depreciation-preview pairs
     * @return deterministic source and readiness rows
     * @throws IllegalArgumentException for an empty, oversized, duplicate or invalid selection
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    FixedAssetDepreciationBatchPreview previewBatch(Actor actor, long entityId,
                                                     List<FixedAssetDepreciationBatchItemRequest> items);

    /**
     * Creates and runs a durable job; each preview's posting and successful item result commit atomically, while a
     * failed item is recorded without undoing earlier completed previews. An exact entity/request-key retry returns
     * the original job; changed normalized inputs are rejected. Use {@link #recoverJob} to retry unfinished items.
     * @param actor administrator invoking the batch
     * @param entityId owning legal entity
     * @param requestKey stable entity-scoped idempotency key for this selected set
     * @param items explicit asset and depreciation-preview identifiers
     * @return the durable job and its current item outcomes
     * @throws IllegalArgumentException for an invalid selection, request key or changed-key replay
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    FixedAssetDepreciationJob executeBatch(Actor actor, long entityId, String requestKey,
                                           List<FixedAssetDepreciationBatchItemRequest> items);

    /**
     * Reads one durable same-entity job and all item outcomes.
     * @param actor administrator inspecting the job
     * @param entityId owning legal entity
     * @param jobId durable job identifier
     * @return persisted job and item outcomes
     * @throws IllegalArgumentException when the job does not belong to this entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    FixedAssetDepreciationJob job(Actor actor, long entityId, long jobId);

    /**
     * Retries only pending, interrupted or failed items; posted items are never resubmitted.
     * @param actor administrator invoking recovery
     * @param entityId owning legal entity
     * @param jobId durable job identifier
     * @return updated persisted job and item outcomes
     * @throws IllegalArgumentException when the job does not belong to this entity
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    FixedAssetDepreciationJob recoverJob(Actor actor, long entityId, long jobId);
}