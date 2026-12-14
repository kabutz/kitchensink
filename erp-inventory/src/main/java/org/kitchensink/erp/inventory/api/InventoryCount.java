// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.LocalDate;
import java.util.List;

/** Bin count sheet with expected quantities captured at creation. */
public record InventoryCount(long id, long entityId, String reference, long binId,
                             String binCode, LocalDate countDate, String status,
                             List<InventoryCountLine> lines) {
    /** Defensively copies count lines. */
    public InventoryCount {
        lines = List.copyOf(lines);
    }
}
