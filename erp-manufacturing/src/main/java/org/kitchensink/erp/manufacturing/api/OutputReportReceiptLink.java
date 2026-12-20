// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable Inventory-owned facts for one receipt line linked to good output.
 *
 * @param movementId posted Inventory receipt movement
 * @param movementLineNumber receipt movement line
 * @param skuId Inventory SKU identity
 * @param skuCode Inventory SKU snapshot
 * @param unitCode captured Catalog base unit
 * @param quantity exact received base quantity
 * @param currency owning entity's functional currency
 * @param unitCost Inventory-supplied FIFO unit-cost evidence
 * @param extendedCost Inventory-supplied FIFO extended-cost evidence
 * @param movementDate Inventory receipt business date
 * @param destinationBinId receipt destination bin
 * @param destinationBinCode destination-bin snapshot
 * @param batchCode Inventory lot or serialized batch identity
 * @param serialCode serial identity, if present
 */
public record OutputReportReceiptLink(long movementId, int movementLineNumber, long skuId, String skuCode,
                                      String unitCode, BigDecimal quantity, String currency, BigDecimal unitCost,
                                      BigDecimal extendedCost, LocalDate movementDate, long destinationBinId,
                                      String destinationBinCode, String batchCode, String serialCode) {
    /** Validates the exact Inventory receipt facts retained by Manufacturing. */
    public OutputReportReceiptLink {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(unitCost, "unitCost");
        Objects.requireNonNull(extendedCost, "extendedCost");
        Objects.requireNonNull(movementDate, "movementDate");
        Objects.requireNonNull(destinationBinCode, "destinationBinCode");
        Objects.requireNonNull(batchCode, "batchCode");
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        if (movementId < 1 || movementLineNumber < 1 || skuId < 1 || skuCode.isBlank() || skuCode.length() > 40
                || unitCode.length() > 12 || quantity.signum() <= 0 || !currency.matches("[A-Z]{3}")
                || unitCost.signum() < 0 || extendedCost.signum() < 0 || destinationBinId < 1
                || destinationBinCode.isBlank() || destinationBinCode.length() > 40 || batchCode.isBlank()
                || batchCode.length() > 60 || (serialCode != null && (serialCode.isBlank()
                || serialCode.length() > 60))) {
            throw new IllegalArgumentException("Persisted output-report receipt link is invalid");
        }
    }
}