// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Persisted comparison history entry over two immutable scenario snapshots. */
public record RiskScenarioComparison(long id, long entityId, StressScenarioResult baselineScenario,
                                     StressScenarioResult comparedScenario,
                                     BigDecimal baseScoreDifference, BigDecimal stressedScoreDifference,
                                     String createdBy, Instant createdAt,
                                     List<RiskScenarioComparisonLine> lines) {
    /** Defensively copies component differences. */
    public RiskScenarioComparison {
        lines = List.copyOf(lines);
    }
}