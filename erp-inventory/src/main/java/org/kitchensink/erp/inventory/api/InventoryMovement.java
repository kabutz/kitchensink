// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Immutable posted inventory event and its item-level trace. */
public record InventoryMovement(long id, long entityId, String reference, String sourceType,
                                String sourceReference, LocalDate movementDate, String status,
                                String description, List<InventoryMovementLine> lines) {
    /** Defensively copies movement lines. */
    public InventoryMovement {
        lines = List.copyOf(lines);
    }
}
