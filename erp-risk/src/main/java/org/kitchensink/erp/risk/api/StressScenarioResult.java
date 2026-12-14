// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Persisted stress scenario snapshot with component lines. */
public record StressScenarioResult(long id, long entityId, String name, LocalDate asOf,
                                   BigDecimal fxShock, BigDecimal overdueHaircut,
                                   BigDecimal obsoleteHaircut, BigDecimal baseScore,
                                   BigDecimal stressedScore, RiskBand band,
                                   String createdBy, Instant createdAt,
                                   List<StressScenarioLine> lines) {
    /** Defensively copies lines. */
    public StressScenarioResult {
        lines = List.copyOf(lines);
    }
}
