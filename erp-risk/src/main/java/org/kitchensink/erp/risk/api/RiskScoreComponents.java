// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/** Component scores 0–100 and weighted total; illustrative only. */
public record RiskScoreComponents(BigDecimal creditComponent, BigDecimal supplierComponent,
                                  BigDecimal overdueComponent, BigDecimal fxComponent,
                                  BigDecimal inventoryComponent, BigDecimal incidentComponent,
                                  BigDecimal weightedScore, RiskBand band,
                                  boolean missingInput, String missingInputNote) {}
