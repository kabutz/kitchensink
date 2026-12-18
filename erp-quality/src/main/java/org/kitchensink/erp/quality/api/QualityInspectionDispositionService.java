// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Quality decisions that drive Inventory-owned quality holds; Quality keeps no held-quantity ledger. */
public interface QualityInspectionDispositionService {
    /** Records one quarantine or release decision and applies it through Inventory's public hold API in the
     * caller's transaction.
     *
     * <p>Quarantine is allowed for any plan that is not {@code SAMPLE_ACCEPTABLE}, at most once per plan, and
     * holds the whole receipt line (one hold per serial for serialized stock) in the receipt's bin. Release
     * requires a {@code SAMPLE_ACCEPTABLE} plan and an earlier quarantine, and may be partial; it is allocated
     * over the plan's holds in canonical order. An exact retry returns the original disposition without another
     * Inventory effect; a changed payload under the same key is rejected.
     *
     * @param actor local administrator with access to the entity
     * @param entityId owning legal entity
     * @param planId inspection plan identifier
     * @param request explicit decision, quantity and evidence
     * @return the persisted disposition and its per-hold effects
     * @throws IllegalArgumentException for a missing/foreign plan, disallowed plan state, over-release,
     *         Inventory rejection or changed retry
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    QualityInspectionDisposition record(Actor actor, long entityId, long planId, QualityDispositionRequest request);

    /** Reads a plan's dispositions in order.
     *
     * @param actor recognized local persona with access to the entity
     * @param entityId owning legal entity
     * @param planId inspection plan identifier
     * @return immutable dispositions, oldest first
     * @throws IllegalArgumentException if the plan does not exist in the entity
     * @throws SecurityException if the actor cannot access the entity
     */
    List<QualityInspectionDisposition> dispositions(Actor actor, long entityId, long planId);
}
