// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.List;
import java.util.Objects;
import org.kitchensink.erp.foundation.api.Money;
import org.kitchensink.erp.foundation.api.Quantity;

/** Deterministic production standard-versus-actual cost and output conservation preview. */
public final class ProductionCostCalculator {
    /** Creates a stateless production cost calculator. */
    public ProductionCostCalculator() {
    }

    /**
     * Compares category actual costs with standard costs for good plus scrapped output.
     * No currency rounding, inventory mutation, WIP posting or accounting journal is performed.
     *
     * @param request validated work-order and cost snapshots
     * @return exact cost variance and planned/reported quantity reconciliation
     * @throws NullPointerException if request is null
     */
    public ProductionCostReport calculate(ProductionCostRequest request) {
        Objects.requireNonNull(request, "request");
        Quantity reportedOutput = request.goodOutput().add(request.scrappedOutput());
        Quantity unreportedOutput = request.plannedOutput().subtract(reportedOutput);
        Money standardMaterial = request.material().standardCostPerUnit().multiply(reportedOutput.amount());
        Money standardLabor = request.labor().standardCostPerUnit().multiply(reportedOutput.amount());
        Money standardOverhead = request.overhead().standardCostPerUnit().multiply(reportedOutput.amount());
        List<ProductionCostLine> lines = List.of(
                line(ProductionCostCategory.MATERIAL, standardMaterial, request.material().actualCost()),
                line(ProductionCostCategory.LABOR, standardLabor, request.labor().actualCost()),
                line(ProductionCostCategory.OVERHEAD, standardOverhead, request.overhead().actualCost()));
        Money standardTotal = standardMaterial.add(standardLabor).add(standardOverhead);
        Money actualTotal = request.material().actualCost().add(request.labor().actualCost())
                .add(request.overhead().actualCost());
        return new ProductionCostReport(request.workOrderReference(), request.plannedOutput(), request.goodOutput(),
                request.scrappedOutput(), unreportedOutput, lines, standardTotal, actualTotal,
                actualTotal.subtract(standardTotal));
    }

    private ProductionCostLine line(ProductionCostCategory category, Money standard, Money actual) {
        return new ProductionCostLine(category, standard, actual, actual.subtract(standard));
    }
}