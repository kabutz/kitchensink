// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;
import org.kitchensink.erp.foundation.api.Quantity;

/** Caller-supplied snapshot for a non-posting standard-versus-actual production cost preview.
 *
 * @param workOrderReference stable work-order reference
 * @param plannedOutput planned output quantity in the SKU's Catalog base unit
 * @param goodOutput accepted good output in the same base unit
 * @param scrappedOutput scrapped output in the same base unit
 * @param material material standard unit cost and actual report total
 * @param labor labor standard unit cost and actual report total
 * @param overhead overhead standard unit cost and actual report total
 */
public record ProductionCostRequest(String workOrderReference, Quantity plannedOutput, Quantity goodOutput,
                                    Quantity scrappedOutput, ProductionCostInput material,
                                    ProductionCostInput labor, ProductionCostInput overhead) {
    /**
     * Creates a production-cost input snapshot; reported good and scrap quantities must be positive in total
     * and cannot exceed the planned output.
     *
     * @throws IllegalArgumentException if identity, quantity conservation, unit or currency is invalid
     * @throws NullPointerException if a required value is null
     */
    public ProductionCostRequest {
        Objects.requireNonNull(workOrderReference, "workOrderReference");
        Objects.requireNonNull(plannedOutput, "plannedOutput");
        Objects.requireNonNull(goodOutput, "goodOutput");
        Objects.requireNonNull(scrappedOutput, "scrappedOutput");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(labor, "labor");
        Objects.requireNonNull(overhead, "overhead");
        workOrderReference = workOrderReference.trim();
        if (workOrderReference.isEmpty() || workOrderReference.length() > 100
                || workOrderReference.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Work-order reference must contain 1 to 100 printable characters");
        }
        if (plannedOutput.amount().signum() <= 0 || goodOutput.amount().signum() < 0
                || scrappedOutput.amount().signum() < 0) {
            throw new IllegalArgumentException("Planned output must be positive and reported output non-negative");
        }
        Quantity reportedOutput = goodOutput.add(scrappedOutput);
        if (reportedOutput.amount().signum() <= 0
                || reportedOutput.amount().compareTo(plannedOutput.amount()) > 0) {
            throw new IllegalArgumentException("Reported good and scrap output must be positive and no greater than planned");
        }
        if (!plannedOutput.unitCode().equals(goodOutput.unitCode())
                || !plannedOutput.unitCode().equals(scrappedOutput.unitCode())) {
            throw new IllegalArgumentException("Production output quantities must use one base unit");
        }
        if (!material.standardCostPerUnit().currency().equals(labor.standardCostPerUnit().currency())
                || !material.standardCostPerUnit().currency().equals(overhead.standardCostPerUnit().currency())) {
            throw new IllegalArgumentException("Production cost categories must use one currency");
        }
    }
}