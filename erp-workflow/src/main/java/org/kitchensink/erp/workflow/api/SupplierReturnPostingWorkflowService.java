// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Coordinates one recorded Procurement supplier return with its linked Payables credit and original-layer issue. */
public interface SupplierReturnPostingWorkflowService {
    /** Posts one return and its single-line return-linked credit atomically through Procurement, Inventory, Payables
     * and Accounting. The source receipt-accrual and AP-invoice journals must remain posted and unreversed; the
     * Inventory value is taken only from the original receipt FIFO layers; a cent-rounded zero-cost return has no
     * return journal, but its source receipt journal must exist. Exact retries return the saved mapping,
     * while another credit for the same return is rejected. Zero-valued and legacy receipt sources fail closed.
     *
     * @param actor administrator performing the coordinated posting
     * @param entityId owning legal entity
     * @param supplierReturnId recorded Procurement return
     * @param creditNoteId draft Payables credit linked to this return
     * @return the durable Procurement/Inventory/Payables/Accounting mapping including source bin and FIFO layers
     * @throws IllegalArgumentException for reversed/posted returns, mismatched sources, unavailable original layers,
     *         closed fiscal periods or conflicting retries
     * @throws IllegalStateException when owner evidence is inconsistent
     * @throws SecurityException when the actor cannot write for the entity
     */
    SupplierReturnPostingResult postSupplierReturnAndCredit(Actor actor, long entityId,
            long supplierReturnId, long creditNoteId);

    /** Reads one persisted entity-owned supplier-return posting.
     * @param actor administrator reading the result
     * @param entityId owning legal entity
     * @param supplierReturnId Procurement return identifier
     * @return the immutable Workflow posting mapping
     * @throws IllegalArgumentException if no Workflow mapping exists
     * @throws SecurityException if the actor cannot access the entity
     */
    SupplierReturnPostingResult supplierReturnPostingResult(Actor actor, long entityId, long supplierReturnId);
}