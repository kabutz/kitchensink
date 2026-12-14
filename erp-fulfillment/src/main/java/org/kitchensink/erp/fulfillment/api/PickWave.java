// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.time.Instant;
import java.util.List;

/** Entity-owned pick instruction tied to one Sales order and active reservations. */
public record PickWave(long id, long entityId, String reference, long salesOrderId,
                       String salesOrderReference, PickWaveStatus status, Instant createdAt,
                       List<PickWaveLine> lines) {
    /** Defensively copies its immutable line snapshots.
     * @param id wave identifier
     * @param entityId owning legal entity
     * @param reference entity-unique wave reference
     * @param salesOrderId linked Sales order
     * @param salesOrderReference linked order snapshot
     * @param status current lifecycle state
     * @param createdAt creation instant
     * @param lines reserved order lines included in the wave
     */
    public PickWave {
        lines = List.copyOf(lines);
    }
}
