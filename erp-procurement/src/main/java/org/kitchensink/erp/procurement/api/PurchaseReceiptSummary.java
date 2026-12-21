// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable receipt-date report for one entity; monetary groups remain separated by source currency and status.
 *
 * @param entityId owning legal entity
 * @param fromDate inclusive first receipt date
 * @param toDate inclusive last receipt date
 * @param receiptCount number of distinct receipts with lines in the interval
 * @param groups supplier, PO, currency and valuation-status aggregates
 */
public record PurchaseReceiptSummary(long entityId, LocalDate fromDate, LocalDate toDate, long receiptCount,
                                     List<PurchaseReceiptSummaryGroup> groups) {
    /** Copies groups defensively and checks the inclusive interval and aggregate identity. */
    public PurchaseReceiptSummary {
        Objects.requireNonNull(fromDate, "fromDate");
        Objects.requireNonNull(toDate, "toDate");
        Objects.requireNonNull(groups, "groups");
        groups = List.copyOf(groups);
        if (entityId < 1 || fromDate.isAfter(toDate) || receiptCount < 0
                || (receiptCount == 0) != groups.isEmpty()) {
            throw new IllegalArgumentException("Purchase receipt summary identity or interval is invalid.");
        }
    }

    /** Returns the number of source receipt lines represented by all groups. */
    public long lineCount() {
        return groups.stream().mapToLong(PurchaseReceiptSummaryGroup::lineCount).sum();
    }

    /** Returns the number of lines with available source-price evidence. */
    public long availableLineCount() {
        return lineCount(PurchaseReceiptValuationStatus.AVAILABLE);
    }

    /** Returns the number of lines with held foreign-currency source-price evidence. */
    public long heldLineCount() {
        return lineCount(PurchaseReceiptValuationStatus.HELD);
    }

    /** Returns the number of historical lines with unavailable source-price evidence. */
    public long unavailableLineCount() {
        return lineCount(PurchaseReceiptValuationStatus.UNAVAILABLE);
    }

    /** Sums line counts for one source valuation state. */
    private long lineCount(PurchaseReceiptValuationStatus status) {
        return groups.stream().filter(group -> group.valuationStatus() == status)
                .mapToLong(PurchaseReceiptSummaryGroup::lineCount).sum();
    }
}