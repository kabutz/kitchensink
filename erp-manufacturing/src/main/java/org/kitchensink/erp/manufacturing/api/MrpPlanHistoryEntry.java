// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.util.Objects;

/** Append-only creation history for a persisted MRP plan run.
 *
 * @param eventNumber contiguous event sequence, currently always one
 * @param eventType creation event
 * @param detail bounded explanation of the persisted result
 * @param actorId administrator who created the run
 * @param occurredAt UTC event timestamp
 */
public record MrpPlanHistoryEntry(int eventNumber, MrpPlanEventType eventType, String detail,
                                  String actorId, Instant occurredAt) {
    /** Validates the creation history snapshot. */
    public MrpPlanHistoryEntry {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(detail, "detail");
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        if (eventNumber != 1 || eventType != MrpPlanEventType.CREATED || detail.isBlank() || detail.length() > 240
                || actorId.isBlank() || actorId.length() > 80) {
            throw new IllegalArgumentException("MRP plan history event is invalid");
        }
    }
}