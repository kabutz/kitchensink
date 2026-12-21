// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.time.LocalDate;
import java.util.List;

/**
 * Immutable entity-scoped subscription contracts and effective rates as of one inclusive business date.
 *
 * @param entityId owning legal entity
 * @param asOfDate inclusive date represented by the snapshot
 * @param currency entity functional currency shared by every rate in the snapshot
 * @param contracts contracts active at the close of {@code asOfDate}, ordered by contract identifier
 */
public record SubscriptionContractSnapshot(long entityId, LocalDate asOfDate, String currency,
                                           List<SubscriptionContractSnapshotEntry> contracts) {
    /**
     * Copies the entries to keep the returned snapshot immutable.
     *
     * @param entityId owning legal entity
     * @param asOfDate inclusive date represented by the snapshot
     * @param currency entity functional currency shared by every rate in the snapshot
     * @param contracts contracts active at the close of {@code asOfDate}, ordered by contract identifier
     */
    public SubscriptionContractSnapshot {
        contracts = List.copyOf(contracts);
    }
}