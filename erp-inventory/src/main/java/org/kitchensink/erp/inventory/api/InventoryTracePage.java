// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.time.Instant;
import java.util.List;

/** Immutable bounded page of exact-identity movement evidence at one snapshot cutoff.
 *
 * @param entityId owning legal entity
 * @param asOf inclusive recorded-time cutoff bound by the snapshot token
 * @param movementHighWatermark highest entity movement ID bound by the snapshot token
 * @param snapshotToken opaque cursor to use for every page in this snapshot
 * @param page zero-based page number
 * @param size requested page size
 * @param total exact count of matching movement lines at this snapshot
 * @param hasNext whether another page is available within the page bound
 * @param completeness whether the full matching result is available within the bounds
 * @param entries immutable physical movement lines in deterministic order
 */
public record InventoryTracePage(long entityId, Instant asOf, long movementHighWatermark,
                                 String snapshotToken, int page, int size, long total, boolean hasNext,
                                 InventoryTraceCompleteness completeness, List<InventoryTraceEntry> entries) {
    /** Copies entries to prevent caller mutation. */
    public InventoryTracePage {
        entries = List.copyOf(entries);
    }
}