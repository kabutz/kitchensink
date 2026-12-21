// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Posts an immutable Procurement receipt into Inventory and Accounting as one Workflow transaction. */
public interface PurchaseReceiptPostingWorkflowService {
    /**
     * Posts a recorded receipt with available functional-currency valuation to one Inventory bin and one
     * receipt-accrual journal per nonzero Procurement line. An exact retry returns the saved Inventory, movement,
     * and journal links without new effects; changing the destination or authoritative source payload is rejected.
     *
     * @param actor administrator performing the posting
     * @param entityId owning legal entity
     * @param procurementReceiptId immutable recorded Procurement receipt
     * @param destinationBinId one Inventory destination for every receipt line
     * @return the durable Workflow mapping and its Inventory and Accounting line links
     * @throws IllegalArgumentException for unavailable valuation, invalid units or tracking, conflicting retries,
     *                                  or an invalid source receipt
     * @throws IllegalStateException when a participant returns evidence inconsistent with the source
     * @throws SecurityException when the actor cannot write for the entity
     */
    PurchaseReceiptPostingResult postReceipt(Actor actor, long entityId, long procurementReceiptId,
                                              long destinationBinId);
}