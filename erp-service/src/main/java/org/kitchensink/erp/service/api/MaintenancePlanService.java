// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped preventive-maintenance plans with audited lifecycle and non-posting schedule previews. */
public interface MaintenancePlanService {
    /** Creates an active plan for an existing entity-owned installed asset.
     * Exact request-key retries return the original plan; changed retries fail.
     * @param actor administrator creating the plan
     * @param entityId owning legal entity
     * @param request plan identity, interval, first due date and evidence reference
     * @return persisted plan and creation history
     * @throws IllegalArgumentException for missing/foreign assets, invalid or duplicate content
     * @throws SecurityException when the actor is not an administrator
     */
    MaintenancePlan createPlan(Actor actor, long entityId, MaintenancePlanCreateRequest request);

    /** Reads one entity-owned plan with its immutable history.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param planId Service maintenance-plan identifier
     * @return persisted plan
     */
    MaintenancePlan plan(Actor actor, long entityId, long planId);

    /** Searches entity-owned plans by reference, asset serial or SKU with bounded pagination.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param text optional literal substring, at most 100 characters
     * @param state optional exact lifecycle state, or null for all states
     * @param page zero-based page, 0 through 1000
     * @param size page size, 1 through 100
     * @return ordered immutable result page
     */
    MaintenancePlanPage searchPlans(Actor actor, long entityId, String text, MaintenancePlanState state,
                                    int page, int size);

    /** Records a completion assertion and advances the next due date by the plan interval.
     * Exact command retries return the current plan; later completion dates must increase monotonically.
     * This records no work order, parts use, charge or asset-history event.
     * @param actor administrator recording completion
     * @param entityId owning legal entity
     * @param planId plan identifier
     * @param request completion date and cited evidence
     * @return plan with updated due date and appended history
     */
    MaintenancePlan recordCompletion(Actor actor, long entityId, long planId,
                                     MaintenancePlanCompletionRequest request);

    /** Cancels an active plan; the append-only plan remains searchable but leaves future schedule previews.
     * Exact command retries return the current plan.
     * @param actor administrator cancelling the plan
     * @param entityId owning legal entity
     * @param planId plan identifier
     * @param request idempotent command and retained explanation
     * @return cancelled plan and appended history
     */
    MaintenancePlan cancelPlan(Actor actor, long entityId, long planId, MaintenancePlanCommandRequest request);

    /** Previews due dates for persisted active plans without creating work or external effects.
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param asOf inclusive classification date
     * @param throughDate inclusive horizon
     * @return deterministic due-date preview
     */
    MaintenanceSchedulePreview previewSchedule(Actor actor, long entityId, LocalDate asOf, LocalDate throughDate);
}