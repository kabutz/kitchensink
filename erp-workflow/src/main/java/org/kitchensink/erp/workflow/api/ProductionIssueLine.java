// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * One requested component issue: a quantity of one work-order material line taken from one Inventory bin.
 *
 * @param materialLineNumber frozen work-order material line the issued stock consumes
 * @param binId Inventory source bin; all lines of one bin become one Inventory issue movement
 * @param quantity positive quantity in the material line's unit
 * @param lotCode lot selection for a lot-tracked component, otherwise {@code null}
 * @param serialNumbers serial selections for a serial-tracked component, otherwise empty
 */
public record ProductionIssueLine(int materialLineNumber, long binId, BigDecimal quantity, String lotCode,
                                  List<String> serialNumbers) {
    /** Copies serial selections and requires a quantity. */
    public ProductionIssueLine {
        Objects.requireNonNull(quantity, "quantity");
        serialNumbers = serialNumbers == null ? List.of() : List.copyOf(serialNumbers);
    }

    /**
     * Creates an untracked component line.
     *
     * @param materialLineNumber frozen work-order material line
     * @param binId Inventory source bin
     * @param quantity positive quantity in the material line's unit
     */
    public ProductionIssueLine(int materialLineNumber, long binId, BigDecimal quantity) {
        this(materialLineNumber, binId, quantity, null, List.of());
    }
}
