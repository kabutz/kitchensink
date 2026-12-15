// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;

/** Immutable, non-posting production cost comparison and output quantity reconciliation.
 *
 * @param workOrderReference work-order reference from the request
 * @param plannedOutput planned output quantity
 * @param goodOutput accepted good quantity in the report
 * @param scrappedOutput scrapped quantity in the report
 * @param unreportedPlannedOutput planned quantity not included as good or scrap in this report
 * @param lines category comparisons in {@link ProductionCostCategory} order
 * @param standardCost sum of category standards for reported output
 * @param actualCost sum of caller-supplied actual category amounts
 * @param variance actual cost minus standard cost; positive is unfavorable
 */
public record ProductionCostReport(String workOrderReference, Quantity plannedOutput, Quantity goodOutput,
                                   Quantity scrappedOutput, Quantity unreportedPlannedOutput,
                                   List<ProductionCostLine> lines, Money standardCost,
                                   Money actualCost, Money variance) {
    /** Creates a report and verifies exact output and cost conservation. */
    public ProductionCostReport {
        Objects.requireNonNull(workOrderReference, "workOrderReference");
        Objects.requireNonNull(plannedOutput, "plannedOutput");
        Objects.requireNonNull(goodOutput, "goodOutput");
        Objects.requireNonNull(scrappedOutput, "scrappedOutput");
        Objects.requireNonNull(unreportedPlannedOutput, "unreportedPlannedOutput");
        Objects.requireNonNull(lines, "lines");
        Objects.requireNonNull(standardCost, "standardCost");
        Objects.requireNonNull(actualCost, "actualCost");
        Objects.requireNonNull(variance, "variance");
        workOrderReference = workOrderReference.trim();
        if (workOrderReference.isEmpty() || workOrderReference.length() > 100
                || workOrderReference.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Work-order reference must contain 1 to 100 printable characters");
        }
        lines = List.copyOf(lines);
        if (plannedOutput.amount().signum() <= 0 || goodOutput.amount().signum() < 0
                || scrappedOutput.amount().signum() < 0 || unreportedPlannedOutput.amount().signum() < 0
                || goodOutput.amount().add(scrappedOutput.amount()).signum() <= 0
                || !plannedOutput.unitCode().equals(goodOutput.unitCode())
                || !plannedOutput.unitCode().equals(scrappedOutput.unitCode())
                || !plannedOutput.unitCode().equals(unreportedPlannedOutput.unitCode())
                || plannedOutput.amount().compareTo(goodOutput.amount().add(scrappedOutput.amount())
                .add(unreportedPlannedOutput.amount())) != 0) {
            throw new IllegalArgumentException("Reported and unreported output must conserve the planned quantity");
        }
        if (lines.size() != ProductionCostCategory.values().length
                || !lines.stream().map(ProductionCostLine::category).toList()
                .equals(List.of(ProductionCostCategory.values()))) {
            throw new IllegalArgumentException("Cost report must contain one ordered line for each category");
        }
        Money lineStandardTotal = new Money(java.math.BigDecimal.ZERO, standardCost.currency());
        Money lineActualTotal = new Money(java.math.BigDecimal.ZERO, actualCost.currency());
        for (ProductionCostLine line : lines) {
            lineStandardTotal = lineStandardTotal.add(line.standardCost());
            lineActualTotal = lineActualTotal.add(line.actualCost());
        }
        if (!standardCost.currency().equals(actualCost.currency())
                || !standardCost.currency().equals(variance.currency())
                || lineStandardTotal.amount().compareTo(standardCost.amount()) != 0
                || lineActualTotal.amount().compareTo(actualCost.amount()) != 0
                || actualCost.amount().subtract(standardCost.amount()).compareTo(variance.amount()) != 0) {
            throw new IllegalArgumentException("Production cost totals do not reconcile");
        }
    }
}