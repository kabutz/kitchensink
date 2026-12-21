// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.Objects;

/** Aggregate Service SLA evidence for the active-ticket population at one measurement instant.
 *
 * @param entityId owning legal entity
 * @param openedAtFromInclusive inclusive lower bound for ticket opening instants
 * @param openedAtBeforeExclusive exclusive upper bound for ticket opening instants
 * @param measuredAt common instant used to evaluate every eligible ticket
 * @param sourceSnapshotAt instant Service began reading its consistent source snapshot
 * @param eligibleTicketCount active tickets in the interval and no later than the measurement instant
 * @param breachedTicketCount eligible tickets whose elapsed business time strictly exceeds their target
 */
public record ServiceSlaBacklogSnapshot(long entityId, Instant openedAtFromInclusive,
                                        Instant openedAtBeforeExclusive, Instant measuredAt,
                                        Instant sourceSnapshotAt, long eligibleTicketCount,
                                        long breachedTicketCount) {
    /** Creates a validated, aggregate-only source result.
     *
     * @throws NullPointerException if a required instant is null
     * @throws IllegalArgumentException if the entity, interval, or counts are invalid
     */
    public ServiceSlaBacklogSnapshot {
        Objects.requireNonNull(openedAtFromInclusive, "openedAtFromInclusive");
        Objects.requireNonNull(openedAtBeforeExclusive, "openedAtBeforeExclusive");
        Objects.requireNonNull(measuredAt, "measuredAt");
        Objects.requireNonNull(sourceSnapshotAt, "sourceSnapshotAt");
        if (entityId < 1 || !openedAtBeforeExclusive.isAfter(openedAtFromInclusive)
                || eligibleTicketCount < 0 || breachedTicketCount < 0
                || breachedTicketCount > eligibleTicketCount) {
            throw new IllegalArgumentException("Service SLA backlog snapshot is invalid");
        }
    }
}