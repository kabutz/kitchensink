// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable link from one accepted output-report line to one posted Inventory movement line.
 *
 * @param outputLineNumber stable line number within the output event
 * @param inventoryReceiptLineNumber request line in the posted Inventory receipt
 * @param inventoryMovementLineNumber resulting physical movement line
 * @param skuId entity-owned finished Catalog SKU
 * @param baseQuantity exact received quantity in the SKU's base unit
 * @param unitCost Inventory FIFO unit cost in the base unit
 * @param extendedCost rounded Inventory movement-line value
 * @param lotCode produced lot identity, when applicable
 * @param expiresOn produced lot expiry, when present
 * @param serialCode produced serial identity, when applicable
 */
public record FinishedOutputPostingLine(int outputLineNumber, int inventoryReceiptLineNumber,
                                        int inventoryMovementLineNumber, long skuId, BigDecimal baseQuantity,
                                        BigDecimal unitCost, BigDecimal extendedCost, String lotCode,
                                        LocalDate expiresOn, String serialCode) {
    /** Validates one durable source-to-Inventory movement link. */
    public FinishedOutputPostingLine {
        Objects.requireNonNull(baseQuantity, "baseQuantity");
        Objects.requireNonNull(unitCost, "unitCost");
        Objects.requireNonNull(extendedCost, "extendedCost");
        if (outputLineNumber < 1 || inventoryReceiptLineNumber < 1 || inventoryMovementLineNumber < 1 || skuId < 1
                || baseQuantity.signum() <= 0 || baseQuantity.scale() > 6 || unitCost.signum() < 0
                || unitCost.scale() > 6 || extendedCost.signum() < 0 || extendedCost.scale() > 2
                || (lotCode != null && lotCode.isBlank()) || (serialCode != null && serialCode.isBlank())
                || (lotCode != null && serialCode != null) || (serialCode != null
                && (baseQuantity.compareTo(BigDecimal.ONE) != 0 || expiresOn != null))) {
            throw new IllegalArgumentException("Finished-output posting line is invalid.");
        }
    }
}