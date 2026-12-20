// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.ProductionRun;

/**
 * Orchestrates an actual production component issue: Inventory issues the stock and Manufacturing records the
 * verified run, in one transaction.
 */
public interface ProductionRunWorkflowService {
    /**
     * Issues components through Inventory, one movement per bin in ascending bin-ID order, then records the run
     * through Manufacturing. The lock order is {@code legal_entity} → Inventory stock rows → Manufacturing
     * work-order row. Any failure rolls back every movement, run row, work-order event and audit record.
     * An exact retry with the same key returns the stored run without new effects; a changed payload under a used
     * key is rejected.
     *
     * @param actor administrator performing the issue
     * @param entityId legal entity that owns the work order, stock and run
     * @param workOrderId released or in-progress work order
     * @param command request key, business date and per-bin material quantities
     * @return the recorded (or replayed) Manufacturing production run
     * @throws SecurityException if the actor may not write for the entity
     * @throws IllegalArgumentException for invalid input, unknown records, insufficient stock, a quantity above
     *         the remaining requirement, or changed reuse of a request key
     * @throws IllegalStateException if a participant returns a result that contradicts the request
     */
    ProductionRun issueComponents(Actor actor, long entityId, long workOrderId, ProductionIssueCommand command);
}
