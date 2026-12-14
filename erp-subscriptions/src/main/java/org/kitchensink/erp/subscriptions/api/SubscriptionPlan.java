// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.math.BigDecimal;

/**
 * An immutable recurring-service plan and its minimum usage commitment.
 *
 * @param id persisted plan ID
 * @param code entity-unique plan code
 * @param name display name
 * @param currency ISO currency code
 * @param monthlyFee recurring monthly base fee
 * @param includedUnits usage quantity included in the monthly fee
 * @param feePerUnit charge per unit above the included quantity
 * @param minimumCommitment minimum monthly charge before proration
 */
public record SubscriptionPlan(long id, String code, String name, String currency,
                               BigDecimal monthlyFee, BigDecimal includedUnits,
                               BigDecimal feePerUnit, BigDecimal minimumCommitment) {
}
