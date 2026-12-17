// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Minimal immutable receipt-line evidence used by a Quality inspection plan; no cost or other receipt lines.
 *
 * @param entityId owning legal entity
 * @param receiptId Inventory receipt identifier
 * @param receiptReference Inventory receipt reference
 * @param receiptStatus verified source status
 * @param lineNumber Inventory receipt line number
 * @param skuId Inventory-owned Catalog SKU identifier
 * @param skuCode SKU code snapshot
 * @param productName product name snapshot
 * @param unitCode receipt quantity unit
 * @param quantity receipt line quantity
 * @param baseQuantity Inventory-converted base quantity
 * @param lotCode exact lot identifier, or {@code null}
 * @param expiresOn lot expiry date, or {@code null}
 * @param serialNumbers immutable serial evidence
 */
public record QualityReceiptLineSnapshot(long entityId, long receiptId, String receiptReference,
                                         String receiptStatus, int lineNumber, long skuId,
                                         String skuCode, String productName, String unitCode,
                                         BigDecimal quantity, BigDecimal baseQuantity, String lotCode,
                                         LocalDate expiresOn, List<String> serialNumbers) {
    /** Validates and defensively copies immutable posted receipt evidence.
     *
     * @throws NullPointerException if a required value is {@code null}
     * @throws IllegalArgumentException if identity or quantity evidence is invalid
     */
    public QualityReceiptLineSnapshot {
        Objects.requireNonNull(receiptReference, "receiptReference");
        Objects.requireNonNull(receiptStatus, "receiptStatus");
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(productName, "productName");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(baseQuantity, "baseQuantity");
        Objects.requireNonNull(serialNumbers, "serialNumbers");
        serialNumbers = List.copyOf(serialNumbers);
        if (entityId < 1 || receiptId < 1 || lineNumber < 1 || skuId < 1
                || !"POSTED".equals(receiptStatus) || receiptReference.isBlank() || skuCode.isBlank()
                || productName.isBlank() || unitCode.isBlank() || quantity.signum() <= 0
                || baseQuantity.signum() <= 0 || serialNumbers.stream().anyMatch(String::isBlank)
                || serialNumbers.stream().distinct().count() != serialNumbers.size()) {
            throw new IllegalArgumentException("Quality receipt-line snapshot is invalid.");
        }
    }
}