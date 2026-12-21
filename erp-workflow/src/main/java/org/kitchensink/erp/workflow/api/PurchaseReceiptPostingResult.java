// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable receipt-level result for a Workflow-coordinated Procurement posting.
 *
 * @param entityId owning legal entity
 * @param procurementReceiptId source Procurement receipt
 * @param inventoryReceiptId created Inventory receipt
 * @param inventoryMovementId posted Inventory movement
 * @param destinationBinId shared destination bin
 * @param receivedOn source receipt and journal date
 * @param currency entity functional currency
 * @param requestHash canonical hash of the source and destination payload
 * @param lines persisted source-to-Inventory and source-to-journal links
 */
public record PurchaseReceiptPostingResult(long entityId, long procurementReceiptId, long inventoryReceiptId,
                                           long inventoryMovementId, long destinationBinId, LocalDate receivedOn,
                                           String currency, String requestHash,
                                           List<PurchaseReceiptPostingLine> lines) {
    /** Validates and snapshots one persisted posting result. */
    public PurchaseReceiptPostingResult {
        Objects.requireNonNull(receivedOn, "receivedOn");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(requestHash, "requestHash");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (entityId < 1 || procurementReceiptId < 1 || inventoryReceiptId < 1 || inventoryMovementId < 1
                || destinationBinId < 1 || !currency.matches("[A-Z]{3}")
                || !requestHash.matches("[0-9a-f]{64}") || lines.isEmpty() || lines.size() > 100) {
            throw new IllegalArgumentException("Persisted purchase-receipt posting is invalid.");
        }
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).procurementReceiptLineNumber() != index + 1
                    || lines.get(index).inventoryReceiptLineNumber() != index + 1
                    || lines.get(index).inventoryMovementLineNumber() != index + 1) {
                throw new IllegalArgumentException("Purchase-receipt posting lines must be contiguous and ordered.");
            }
        }
    }
}