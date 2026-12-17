// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped receipt inspection plans and cumulative findings; no release or quarantine commands. */
public interface QualityInspectionPlanService {
    /** Opens a plan only for a real, posted, selected-entity Inventory receipt line.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param request receipt, sample policy and criteria evidence
     * @return persisted plan linked to the minimal Quality receipt-line snapshot
     * @throws IllegalArgumentException for missing/foreign/draft receipt, missing line or changed retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    QualityInspectionPlan openPlan(Actor actor, long entityId, QualityInspectionPlanRequest request);

    /** Reads one plan with its immutable Inventory receipt and result history.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param planId Quality plan identifier
     * @return persisted entity-owned plan and evidence
     * @throws IllegalArgumentException if no plan exists in the selected entity
     * @throws SecurityException if the actor cannot access the entity
     */
    QualityInspectionPlan plan(Actor actor, long entityId, long planId);

    /** Searches by Quality reference, Inventory receipt reference, SKU and lot with bounded paging.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring, at most 100 characters
     * @param status optional finding-only plan state
     * @param page zero-based page, 0 through 1000
     * @param size page size, 1 through 100
     * @return stable ordered plan page
     * @throws IllegalArgumentException for invalid filters or bounds
     * @throws SecurityException if the actor cannot access the entity
     */
    QualityInspectionPlanPage searchPlans(Actor actor, long entityId, String text,
                                          QualityInspectionPlanStatus status, int page, int size);

    /** Appends one evidence-backed cumulative finding without changing Inventory availability.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param planId inspection plan identifier
     * @param request cumulative counts, evidence reference and note
     * @return plan with immutable result history and updated finding-only state
     * @throws IllegalArgumentException for decreasing/out-of-range counts, terminal plan or changed retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    QualityInspectionPlan recordResult(Actor actor, long entityId, long planId,
                                       QualityInspectionResultRequest request);
}