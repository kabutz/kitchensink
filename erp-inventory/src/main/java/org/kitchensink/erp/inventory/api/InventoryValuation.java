// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.util.List;

/** FIFO valuation snapshot for one entity, optionally filtered to a warehouse. */
public record InventoryValuation(BigDecimal totalValue, List<InventoryValuationRow> rows) {
    /** Defensively copies valuation rows. */
    public InventoryValuation {
        rows = List.copyOf(rows);
    }
}
