// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/** Difference for one risk component, calculated as compared scenario minus baseline. */
public record RiskScenarioComparisonLine(String componentCode,
                                         BigDecimal baselineBaseValue, BigDecimal comparedBaseValue,
                                         BigDecimal baseDifference,
                                         BigDecimal baselineStressedValue, BigDecimal comparedStressedValue,
                                         BigDecimal stressedDifference) {}