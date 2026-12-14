// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.LocalDate;
import java.util.List;

/** Recorded supplier delivery; inventory posting is intentionally deferred to Workflow. */
public record PurchaseReceipt(long id, long purchaseOrderId, String reference, String sourceKey,
                              LocalDate receivedOn, String status, List<PurchaseReceiptLine> lines) {
    /** Copies line records defensively. */
    public PurchaseReceipt {
        lines = List.copyOf(lines);
    }
}
