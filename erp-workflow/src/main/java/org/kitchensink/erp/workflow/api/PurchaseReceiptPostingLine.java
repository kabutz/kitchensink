// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Immutable line-level result linking a Procurement source line to Inventory and its accrual journal.
 *
 * @param procurementReceiptLineNumber source Procurement line
 * @param inventoryReceiptLineNumber created Inventory receipt line
 * @param inventoryMovementLineNumber posted Inventory movement line
 * @param sourceExtension exact accepted functional-currency amount
 * @param baseQuantity exact Catalog base-unit quantity
 * @param unitCost Inventory cost per base unit
 * @param journalId posted receipt-accrual journal, or null for an explicitly zero-valued source line
 */
public record PurchaseReceiptPostingLine(int procurementReceiptLineNumber, int inventoryReceiptLineNumber,
                                         int inventoryMovementLineNumber, BigDecimal sourceExtension,
                                         BigDecimal baseQuantity, BigDecimal unitCost, Long journalId) {
    /** Validates one durable receipt-line result. */
    public PurchaseReceiptPostingLine {
        Objects.requireNonNull(sourceExtension, "sourceExtension");
        Objects.requireNonNull(baseQuantity, "baseQuantity");
        Objects.requireNonNull(unitCost, "unitCost");
        if (procurementReceiptLineNumber < 1 || inventoryReceiptLineNumber < 1
                || inventoryMovementLineNumber < 1 || sourceExtension.signum() < 0 || sourceExtension.scale() > 2
                || baseQuantity.signum() <= 0 || baseQuantity.scale() > 6
                || unitCost.signum() < 0 || unitCost.scale() > 6
                || (sourceExtension.signum() == 0 && journalId != null)
                || (sourceExtension.signum() > 0 && (journalId == null || journalId < 1))) {
            throw new IllegalArgumentException("Persisted purchase-receipt posting line is invalid.");
        }
    }
}