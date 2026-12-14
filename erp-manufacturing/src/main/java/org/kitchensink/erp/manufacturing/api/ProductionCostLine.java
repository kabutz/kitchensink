// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;

/** One exact category comparison; positive variance means actual cost exceeded standard.
 *
 * @param category category represented by this line
 * @param standardCost standard unit cost multiplied by reported output
 * @param actualCost caller-supplied actual cost for the same report
 * @param variance actual cost minus standard cost; positive is unfavorable
 */
public record ProductionCostLine(ProductionCostCategory category, Money standardCost,
                                 Money actualCost, Money variance) {
    /** Creates a category comparison whose variance equals actual minus standard.
     *
     * @throws IllegalArgumentException if currencies differ or the variance is inconsistent
     * @throws NullPointerException if a required value is null
     */
    public ProductionCostLine {
        Objects.requireNonNull(category, "category");
        Objects.requireNonNull(standardCost, "standardCost");
        Objects.requireNonNull(actualCost, "actualCost");
        Objects.requireNonNull(variance, "variance");
        if (standardCost.amount().signum() < 0 || actualCost.amount().signum() < 0
                || !standardCost.currency().equals(actualCost.currency())
                || !standardCost.currency().equals(variance.currency())
                || actualCost.amount().subtract(standardCost.amount()).compareTo(variance.amount()) != 0) {
            throw new IllegalArgumentException("Cost line currencies and variance must agree");
        }
    }
}