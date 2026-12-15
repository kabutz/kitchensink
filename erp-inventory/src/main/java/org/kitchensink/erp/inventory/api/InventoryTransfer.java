// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.LocalDate;
import java.util.List;

/** Stock transfer whose dispatched quantities remain visible in transit until received. */
public record InventoryTransfer(long id, long entityId, String reference, long sourceBinId,
                                String sourceBinCode, long destinationBinId, String destinationBinCode,
                                LocalDate transferDate, String description, String status,
                                List<InventoryTransferLine> lines) {
    /** Defensively copies transfer lines. */
    public InventoryTransfer {
        lines = List.copyOf(lines);
    }
}
