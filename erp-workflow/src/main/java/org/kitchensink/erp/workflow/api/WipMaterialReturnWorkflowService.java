// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Atomically records an explicit unused-material return, its Inventory disposition, and its WIP journal. */
public interface WipMaterialReturnWorkflowService {
    /** Returns one exact WIP-linked issue line after persisting its immutable authorization event.
     * Workflow normalizes the reference and reason before hashing or key lookup, and Inventory supplies the
     * authoritative allocated source cost. Restockable returns debit Inventory; non-restockable returns debit
     * production scrap expense. The Workflow event, physical movement, journal or durable zero-cent result, and
     * audit record share one {@code REQUIRED} transaction. Lock order is legal entity, then Inventory source line.
     * Exact canonical retries replay the saved result, including after the posting period is closed; changed reuse
     * conflicts. This command does not edit output reports or reverse a previously received finished good.
     *
     * @param actor administrator authorized for the entity
     * @param entityId owning legal entity
     * @param request one physical return request
     * @return durable Workflow, Inventory, and optional Accounting evidence
     * @throws IllegalArgumentException for invalid or conflicting request/source evidence or quantity over-allocation
     * @throws IllegalStateException when an owner returns inconsistent evidence or a required verifier is unavailable
     * @throws SecurityException when the actor cannot post for the entity
     */
    WipMaterialReturnResult returnWipMaterial(Actor actor, long entityId, WipMaterialReturnRequest request);
}