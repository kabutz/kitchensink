// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/**
 * Persisted entity scoring weights; the six values must sum to 1.000000 within 0.000001.
 * Defaults are 0.250000 for credit, 0.200000 each for supplier and overdue, 0.150000 for FX,
 * and 0.100000 each for inventory and incidents.
 *
 * @param entityId legal entity owning these weights
 * @param wCredit weight for customer credit exposure
 * @param wSupplier weight for supplier concentration
 * @param wOverdue weight for overdue AR and AP
 * @param wFx weight for foreign-currency sensitivity
 * @param wInventory weight for obsolete inventory
 * @param wIncident weight for open incident severity
 */
public record RiskSettings(long entityId, BigDecimal wCredit, BigDecimal wSupplier,
                           BigDecimal wOverdue, BigDecimal wFx, BigDecimal wInventory,
                           BigDecimal wIncident) {}
