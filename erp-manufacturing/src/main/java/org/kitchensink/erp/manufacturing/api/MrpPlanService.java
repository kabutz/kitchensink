// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped persistence for caller-supplied MRP planning snapshots and non-posting suggestions. */
public interface MrpPlanService {
    /**
     * Nets the supplied snapshots and atomically persists the immutable result and planned-order suggestions.
     * Exact request-key retries return the original run; changed content with that key is rejected.
     * Suggestions do not create or change Inventory, Procurement, work-order or accounting records.
     *
     * @param actor administrator creating the run
     * @param entityId owning legal entity
     * @param request stable retry key and caller-supplied MRP snapshots
     * @return the persisted result and suggestions
     * @throws IllegalArgumentException for invalid snapshots, SKU ownership or changed retry content
     * @throws SecurityException when the actor is not an administrator
     */
    MrpPlanRun createPlan(Actor actor, long entityId, MrpPlanRunRequest request);

    /**
     * Reads one run and all its entity-owned suggestions and history.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param planRunId persisted run identifier
     * @return the immutable run snapshot
     * @throws IllegalArgumentException if the identifier is invalid or absent for this entity
     */
    MrpPlanRun plan(Actor actor, long entityId, long planRunId);

    /**
     * Searches by an optional inclusive range of planning dates with bounded pagination.
     * Both date bounds must be null or both supplied.
     * @param actor persona with access to the owning entity
     * @param entityId owning legal entity
     * @param fromAsOf optional inclusive first planning date
     * @param throughAsOf optional inclusive last planning date
     * @param page zero-based page, from 0 through 1000
     * @param size page size, from 1 through 100
     * @return runs ordered by planning date and identifier, newest first
     * @throws IllegalArgumentException if the date range or page bounds are invalid
     */
    MrpPlanRunPage searchPlans(Actor actor, long entityId, LocalDate fromAsOf, LocalDate throughAsOf,
                               int page, int size);
}