// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import org.kitchensink.erp.fulfillment.api.StockEffectType;

/** One inspected return effect linked to its exact source shipment issue and saved COGS outcome.
 *
 * @param sequenceNumber stable within the Workflow return result
 * @param shipmentId original Fulfillment shipment
 * @param salesLineNumber source Sales line
 * @param returnMovementId physical Fulfillment return movement
 * @param returnMovementLineNumber physical return movement line
 * @param sourceIssueMovementId original Inventory issue movement
 * @param sourceIssueMovementLineNumber original Inventory issue line
 * @param skuId original Catalog SKU identity
 * @param skuCode original movement SKU code
 * @param unitCode original base unit
 * @param batchCode original Inventory batch/lot, or null for untracked stock
 * @param serialCode original serial identity, or null for nonserialized stock
 * @param quantity physically returned quantity, including scrapped goods
 * @param stockQuantityChange on-hand quantity change, zero for scrap
 * @param stockValueChange Inventory value restored by this effect, zero for scrap
 * @param currency entity functional currency
 * @param movementDate physical disposition date
 * @param binId disposition destination bin
 * @param effectType RETURN_RESTOCK or RETURN_SCRAP
 * @param sourcePostingStatus saved original shipment COGS posting outcome
 * @param sourceCogsJournalId original shipment-line COGS journal, null only for NO_VALUE
 * @param sourceCogsAmount original posted shipment-line COGS amount
 */
public record CustomerReturnPostingLine(int sequenceNumber, long shipmentId, int salesLineNumber,
        long returnMovementId, int returnMovementLineNumber, long sourceIssueMovementId,
        int sourceIssueMovementLineNumber, long skuId, String skuCode, String unitCode,
        String batchCode, String serialCode, BigDecimal quantity, BigDecimal stockQuantityChange,
        BigDecimal stockValueChange, String currency, LocalDate movementDate, long binId,
        StockEffectType effectType, MovementCostPostingStatus sourcePostingStatus,
        Long sourceCogsJournalId, BigDecimal sourceCogsAmount) {
    /** Validates one durable return/source line association. */
    public CustomerReturnPostingLine {
        Objects.requireNonNull(skuCode, "skuCode");
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(stockQuantityChange, "stockQuantityChange");
        Objects.requireNonNull(stockValueChange, "stockValueChange");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(movementDate, "movementDate");
        Objects.requireNonNull(effectType, "effectType");
        Objects.requireNonNull(sourcePostingStatus, "sourcePostingStatus");
        Objects.requireNonNull(sourceCogsAmount, "sourceCogsAmount");
        if (sequenceNumber < 1 || shipmentId < 1 || salesLineNumber < 1 || returnMovementId < 1
                || returnMovementLineNumber < 1 || sourceIssueMovementId < 1
                || sourceIssueMovementLineNumber < 1 || skuId < 1 || skuCode.isBlank()
                || unitCode.isBlank() || batchCode != null && batchCode.length() > 60
                || quantity.signum() <= 0 || quantity.scale() > 6
                || stockQuantityChange.signum() < 0 || stockQuantityChange.compareTo(quantity) > 0
                || stockValueChange.signum() < 0 || stockValueChange.scale() > 2
                || stockValueChange.compareTo(sourceCogsAmount) > 0
                || sourceCogsAmount.signum() < 0 || sourceCogsAmount.scale() > 2
                || !currency.matches("[A-Z]{3}") || binId < 1
                || batchCode != null && batchCode.length() > 60
                || serialCode != null && serialCode.length() > 60
                || effectType != StockEffectType.RETURN_RESTOCK && effectType != StockEffectType.RETURN_SCRAP
                || sourcePostingStatus == MovementCostPostingStatus.POSTED
                && (sourceCogsJournalId == null || sourceCogsJournalId < 1 || sourceCogsAmount.signum() <= 0)
                || sourcePostingStatus == MovementCostPostingStatus.NO_VALUE
                && (sourceCogsJournalId != null || sourceCogsAmount.signum() != 0
                || stockValueChange.signum() != 0)) {
            throw new IllegalArgumentException("Persisted customer-return posting line is invalid.");
        }
        if (effectType == StockEffectType.RETURN_RESTOCK
                && stockQuantityChange.compareTo(quantity) != 0
                || effectType == StockEffectType.RETURN_SCRAP
                && (stockQuantityChange.signum() != 0 || stockValueChange.signum() != 0)) {
            throw new IllegalArgumentException("Customer-return restock/scrap value is inconsistent.");
        }
    }
}