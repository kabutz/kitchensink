// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Links an output line to an exact quantity of one persisted production-run input line.
 *
 * @param productionRunId Manufacturing production run that owns the input line
 * @param productionRunLineNumber one-based line number in that run
 * @param movementId Inventory movement verified when the run was recorded
 * @param movementLineNumber exact Inventory movement line captured by the run
 * @param quantity exact input quantity in the captured component base unit
 */
public record OutputReportInputAllocationRequest(long productionRunId, int productionRunLineNumber,
                                                 long movementId, int movementLineNumber, BigDecimal quantity) {
    /** Validates one explicit run-line and Inventory-line allocation. */
    public OutputReportInputAllocationRequest {
        Objects.requireNonNull(quantity, "quantity");
        if (productionRunId < 1 || productionRunLineNumber < 1 || movementId < 1 || movementLineNumber < 1
                || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Output-report input allocation is invalid");
        }
    }
}