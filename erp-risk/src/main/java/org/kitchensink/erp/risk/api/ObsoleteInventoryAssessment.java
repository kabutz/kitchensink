// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Inventory obsolescence using Inventory valuation and movement dates when available.
 * When age cannot be determined for a SKU, the line is included with {@code obsolete=false}
 * and the assessment {@code limitationNote} documents the gap.
 */
public record ObsoleteInventoryAssessment(long entityId, LocalDate asOf, int daysSinceReceipt,
                                          BigDecimal totalValuation, BigDecimal obsoleteValue,
                                          String limitationNote, List<ObsoleteInventoryLine> lines) {
    /** Defensively copies lines. */
    public ObsoleteInventoryAssessment {
        lines = List.copyOf(lines);
    }
}
