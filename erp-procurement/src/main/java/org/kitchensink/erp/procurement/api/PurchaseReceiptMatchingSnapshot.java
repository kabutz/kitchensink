// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable purchasing evidence for matching one recorded receipt without reading mutable PO prices.
 *
 * @param entityId owning legal entity
 * @param receiptId recorded Procurement receipt
 * @param purchaseOrderId source purchase order
 * @param purchaseOrderReference purchase-order reference snapshot
 * @param supplierId entity-owned CRM supplier identity
 * @param supplierName supplier name captured on the purchase order
 * @param sourceKey Procurement command retry key
 * @param reference supplier receipt reference
 * @param receivedOn receipt date
 * @param currency source currency when price evidence is available, otherwise null for legacy receipts
 * @param lines immutable receipt-time source-line evidence
 */
public record PurchaseReceiptMatchingSnapshot(long entityId, long receiptId, long purchaseOrderId,
                                              String purchaseOrderReference, long supplierId,
                                              String supplierName, String sourceKey, String reference,
                                              LocalDate receivedOn, String currency,
                                              List<PurchaseReceiptMatchingSnapshotLine> lines) {
    /** Copies lines defensively and checks that every available line agrees with the snapshot currency. */
    public PurchaseReceiptMatchingSnapshot {
        Objects.requireNonNull(purchaseOrderReference, "purchaseOrderReference");
        Objects.requireNonNull(supplierName, "supplierName");
        Objects.requireNonNull(sourceKey, "sourceKey");
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(receivedOn, "receivedOn");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines);
        if (entityId < 1 || receiptId < 1 || purchaseOrderId < 1 || supplierId < 1
                || purchaseOrderReference.isBlank() || supplierName.isBlank() || sourceKey.isBlank()
                || reference.isBlank() || lines.isEmpty()
                || (currency != null && !currency.matches("[A-Z]{3}"))) {
            throw new IllegalArgumentException("Receipt matching snapshot identity is invalid.");
        }
        if (lines.stream().anyMatch(line -> line.currency() != null && !line.currency().equals(currency))) {
            throw new IllegalArgumentException("Receipt matching lines must share their snapshotted currency.");
        }
        if (currency == null && lines.stream().anyMatch(
                line -> line.valuationStatus() != PurchaseReceiptValuationStatus.UNAVAILABLE)) {
            throw new IllegalArgumentException("Available receipt evidence requires a snapshot currency.");
        }
    }
}