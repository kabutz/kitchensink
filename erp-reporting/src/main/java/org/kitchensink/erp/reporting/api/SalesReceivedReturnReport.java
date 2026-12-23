// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Whole-cohort physical return count plus one deterministic page of aggregate-only quantity groups.
 * @param status complete activity, no-activity, or unavailable evidence state
 * @param receivedReturnCount distinct physically received Fulfillment receipts in the full date cohort
 * @param groupCount number of all customer/order/product and unit groups
 * @param page zero-based requested detail page
 * @param size requested detail page size
 * @param hasNext whether a later detail group page exists
 * @param groups deterministic selected page of aggregate-only groups
 * @param sourceAsOf Fulfillment snapshot cutoff, or null when the source was unavailable
 * @param returnHighWatermark Fulfillment receipt watermark, or -1 when unavailable
 * @param historyHighWatermark Fulfillment history watermark, or -1 when unavailable
 * @param snapshotToken opaque Fulfillment token to reuse for the next report page, or null when unavailable
 * @param limitationNote explanation when evidence is unavailable; otherwise empty
 */
public record SalesReceivedReturnReport(SalesReceivedReturnStatus status, long receivedReturnCount,
        long groupCount, int page, int size, boolean hasNext, List<SalesReceivedReturnGroup> groups,
        Instant sourceAsOf, long returnHighWatermark, long historyHighWatermark, String snapshotToken,
        String limitationNote) implements SalesReportSection {
    /** Defensively copies rows and checks full-cohort and page metadata.
     * @throws NullPointerException if required status, collections, or limitation note are missing
     * @throws IllegalArgumentException if evidence state, counts, or page metadata are inconsistent
     */
    public SalesReceivedReturnReport {
        Objects.requireNonNull(status, "status");
        groups = List.copyOf(groups);
        Objects.requireNonNull(limitationNote, "limitationNote");
        if (page < 0 || page > 1000 || size < 1 || size > 100 || groupCount < 0 || receivedReturnCount < 0) {
            throw new IllegalArgumentException("Sales received-return report bounds are invalid.");
        }
        long offset = (long) page * size;
        int expectedPageSize = (int) Math.min(size, Math.max(0, groupCount - offset));
        if (status == SalesReceivedReturnStatus.UNAVAILABLE) {
            if (limitationNote.isBlank() || receivedReturnCount != 0 || groupCount != 0 || !groups.isEmpty()
                    || hasNext || returnHighWatermark < -1 || historyHighWatermark < -1
                    || snapshotToken != null && snapshotToken.isBlank()) {
                throw new IllegalArgumentException("Unavailable received-return evidence cannot include partial totals.");
            }
        } else if (sourceAsOf == null || returnHighWatermark < 0 || historyHighWatermark < 0
                || snapshotToken == null || snapshotToken.isBlank() || !limitationNote.isEmpty()
                || status == SalesReceivedReturnStatus.NO_ACTIVITY && (receivedReturnCount != 0 || groupCount != 0)
                || status == SalesReceivedReturnStatus.CALCULATED && (receivedReturnCount == 0 || groupCount == 0)
                || groups.size() != expectedPageSize
                || hasNext != (page < 1000 && offset + expectedPageSize < groupCount)) {
            throw new IllegalArgumentException("Sales received-return totals, evidence, or page are inconsistent.");
        }
    }

    /** Identifies physically received goods separately from financial credit notes.
     * @return {@link SalesReportSectionType#RECEIVED_RETURN}
     */
    @Override
    public SalesReportSectionType type() {
        return SalesReportSectionType.RECEIVED_RETURN;
    }
}