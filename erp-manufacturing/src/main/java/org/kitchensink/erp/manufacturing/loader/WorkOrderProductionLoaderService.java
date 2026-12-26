// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.loader;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.WorkOrder;

/** Restricted historical work-order production operations for the Demo Data module only. */
public interface WorkOrderProductionLoaderService {
    /**
     * Releases a draft on an explicit historical business date while retaining the real processing timestamp.
     * The selected routing revision is the one effective on {@code releaseDate}. An exact retry requires the same
     * normalized reason and date; a future date or conflicting retry is rejected.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param workOrderId persisted draft work-order identifier
     * @param reason required release explanation
     * @param releaseDate release business date, not after the current UTC date
     * @return released immutable work-order snapshot
     * @throws IllegalArgumentException for a missing order, invalid date or reason, conflicting retry, or non-draft
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     * @throws NullPointerException when the actor, reason or release date is null
     */
    WorkOrder releaseAsOf(Actor actor, long entityId, long workOrderId, String reason, LocalDate releaseDate);
}