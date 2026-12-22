// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;

/** Immutable cursor metadata for paging physical returns by receipt time.
 *
 * @param entityId owning legal entity
 * @param startsAtInclusive inclusive lower received-time bound
 * @param endsAtExclusive exclusive upper received-time bound
 * @param asOf inclusive source-state cutoff
 * @param returnHighWatermark highest receipt ID visible when this snapshot opened
 * @param historyHighWatermark highest return-history ID visible when this snapshot opened
 * @param snapshotToken opaque cursor binding the entity, interval, cutoff and high-water marks
 */
public record FulfillmentReceivedReturnSnapshot(long entityId, Instant startsAtInclusive,
                                                Instant endsAtExclusive, Instant asOf,
                                                long returnHighWatermark, long historyHighWatermark,
                                                String snapshotToken) {}
