// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/**
 * Illustrative risk component scores and their weighted total; this is not a predictive model.
 * Component and total values are rounded to four decimal places using HALF_UP. Missing-input
 * codes are stable and sorted in {@code missingInputNote}; unavailable FX amounts are excluded
 * from the affected calculations and source failures are not converted to zero scores.
 *
 * @param creditComponent worst customer exposure component, 0–100
 * @param supplierComponent supplier concentration component, 0–100
 * @param overdueComponent non-current AR/AP component, 0–100
 * @param fxComponent illustrative currency sensitivity component, 0–100
 * @param inventoryComponent obsolete inventory value component, 0–100
 * @param incidentComponent maximum open incident severity, 0–100
 * @param weightedScore sum of configured component weights multiplied by component values
 * @param band score band using thresholds 30, 60 and 80
 * @param missingInput whether any input is absent or unavailable
 * @param missingInputNote stable explanation of absent or unavailable inputs
 */
public record RiskScoreComponents(BigDecimal creditComponent, BigDecimal supplierComponent,
                                  BigDecimal overdueComponent, BigDecimal fxComponent,
                                  BigDecimal inventoryComponent, BigDecimal incidentComponent,
                                  BigDecimal weightedScore, RiskBand band,
                                  boolean missingInput, String missingInputNote) {}
