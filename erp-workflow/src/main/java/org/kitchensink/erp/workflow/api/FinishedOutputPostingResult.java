// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Durable result of one accepted Manufacturing output report posted to Inventory.
 *
 * @param entityId owning legal entity
 * @param outputEventId immutable Manufacturing output-report identifier
 * @param inventoryReceiptId posted Inventory receipt
 * @param inventoryMovementId posted Inventory movement
 * @param destinationBinId shared receipt destination
 * @param receiptDate physical receipt date
 * @param currency entity functional currency
 * @param requestHash canonical accepted-output and destination payload digest
 * @param lines source output-line to Inventory movement-line links in movement order
 */
public record FinishedOutputPostingResult(long entityId, long outputEventId, long inventoryReceiptId,
                                          long inventoryMovementId, long destinationBinId, LocalDate receiptDate,
                                          String currency, String requestHash,
                                          List<FinishedOutputPostingLine> lines) {
    /** Validates and snapshots one persisted finished-output posting. */
    public FinishedOutputPostingResult {
        Objects.requireNonNull(receiptDate, "receiptDate");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(requestHash, "requestHash");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (entityId < 1 || outputEventId < 1 || inventoryReceiptId < 1 || inventoryMovementId < 1
                || destinationBinId < 1 || !currency.matches("[A-Z]{3}")
                || !requestHash.matches("[0-9a-f]{64}") || lines.isEmpty()) {
            throw new IllegalArgumentException("Finished-output posting result is invalid.");
        }
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).inventoryMovementLineNumber() != index + 1) {
                throw new IllegalArgumentException("Finished-output links must follow contiguous movement-line order.");
            }
        }
    }
}