// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.LocalDate;
import java.util.List;

/** Draftable receipt document; stock and FIFO layers change only when posted. */
public record InventoryReceipt(long id, long entityId, String reference, long binId, String binCode,
                               LocalDate receiptDate, String description, String status,
                               List<InventoryReceiptLine> lines) {
    /** Defensively copies receipt lines. */
    public InventoryReceipt {
        lines = List.copyOf(lines);
    }
}
