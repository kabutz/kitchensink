// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

/** Immutable event in an installed asset's Service-owned history.
 *
 * @param eventNumber stable order within the asset history
 * @param eventType business event name
 * @param detail immutable event explanation
 * @param actorId local persona that recorded the event
 * @param occurredAt deterministic event timestamp
 */
public record InstalledAssetHistoryEntry(int eventNumber, String eventType, String detail,
                                         String actorId, Instant occurredAt) {
    /** Creates a validated immutable asset history event. */
    public InstalledAssetHistoryEntry {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (eventNumber < 1 || eventType.isBlank() || detail.isBlank() || actorId.isBlank()) {
            throw new IllegalArgumentException("Installed asset history entry is invalid");
        }
    }
}