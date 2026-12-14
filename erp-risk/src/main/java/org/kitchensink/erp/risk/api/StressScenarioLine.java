// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/** One component before/after stress haircuts. */
public record StressScenarioLine(String componentCode, BigDecimal baseValue,
                                 BigDecimal stressedValue, String note) {}
