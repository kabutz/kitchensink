// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;
import java.util.List;

/** Immutable bounded page of physical return receipts in one source snapshot.
 *
 * @param entityId owning legal entity
 * @param startsAtInclusive inclusive lower received-time bound
 * @param endsAtExclusive exclusive upper received-time bound
 * @param asOf inclusive source-state cutoff
 * @param returnHighWatermark highest receipt ID in the snapshot
 * @param historyHighWatermark highest return-history ID in the snapshot
 * @param snapshotToken opaque cursor to use for every page in this snapshot
 * @param page zero-based page number
 * @param size requested page size
 * @param total exact count of matching receipts
 * @param hasNext whether another page is available within the page bound
 * @param complete whether the complete cohort is available within the page bound
 * @param entries immutable physical receipt headers and lines
 */
public record FulfillmentReceivedReturnCohortPage(long entityId, Instant startsAtInclusive,
                                                  Instant endsAtExclusive, Instant asOf,
                                                  long returnHighWatermark, long historyHighWatermark,
                                                  String snapshotToken, int page, int size, long total,
                                                  boolean hasNext, boolean complete,
                                                  List<FulfillmentReceivedReturn> entries) {
    /** Copies entries to prevent caller mutation. */
    public FulfillmentReceivedReturnCohortPage {
        entries = List.copyOf(entries);
    }
}
