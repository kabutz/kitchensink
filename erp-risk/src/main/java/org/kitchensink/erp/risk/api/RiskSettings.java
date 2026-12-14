// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/** Entity scoring weights; must sum to 1.000000. */
public record RiskSettings(long entityId, BigDecimal wCredit, BigDecimal wSupplier,
                           BigDecimal wOverdue, BigDecimal wFx, BigDecimal wInventory,
                           BigDecimal wIncident) {}
