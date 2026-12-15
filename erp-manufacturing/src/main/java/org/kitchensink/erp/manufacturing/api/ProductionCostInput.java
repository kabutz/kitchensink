// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** Standard unit cost and caller-reported actual total for one production cost category.
 *
 * @param standardCostPerUnit standard amount per reported output unit
 * @param actualCost actual amount attributed to the same report
 */
public record ProductionCostInput(Money standardCostPerUnit, Money actualCost) {
    /**
     * Creates a category input; the two amounts must use one currency and be non-negative.
     *
     * @throws IllegalArgumentException if the costs are negative or use different currencies
     * @throws NullPointerException if a required value is null
     */
    public ProductionCostInput {
        Objects.requireNonNull(standardCostPerUnit, "standardCostPerUnit");
        Objects.requireNonNull(actualCost, "actualCost");
        if (standardCostPerUnit.amount().signum() < 0 || actualCost.amount().signum() < 0
                || !standardCostPerUnit.currency().equals(actualCost.currency())) {
            throw new IllegalArgumentException("Production costs must be non-negative and use the same currency");
        }
    }
}