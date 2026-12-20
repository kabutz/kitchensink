// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable genealogy from one output line to an exact production-run input line.
 *
 * @param productionRunId persisted Manufacturing production run
 * @param productionRunLineNumber one-based line number in that run
 * @param movementId verified Inventory issue movement
 * @param movementLineNumber exact Inventory issue movement line
 * @param quantity allocated component quantity in its captured base unit
 */
public record OutputReportInputAllocation(long productionRunId, int productionRunLineNumber,
                                          long movementId, int movementLineNumber, BigDecimal quantity) {
    /** Validates a persisted input allocation. */
    public OutputReportInputAllocation {
        Objects.requireNonNull(quantity, "quantity");
        if (productionRunId < 1 || productionRunLineNumber < 1 || movementId < 1 || movementLineNumber < 1
                || quantity.signum() <= 0) {
            throw new IllegalArgumentException("Persisted output-report input allocation is invalid");
        }
    }
}