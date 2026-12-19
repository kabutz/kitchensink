// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped commands and queries for append-only work-center cost rates. */
public interface WorkCenterRateService {
    /** Creates an immutable effective-dated rate and appends its audit event atomically.
     * An exact request-key retry returns the original row; changed content under that key fails.
     *
     * @param actor administrator creating the rate
     * @param entityId owning legal entity
     * @param request stable retry key and effective rate values
     * @return persisted rate snapshot in the entity's functional currency
     * @throws IllegalArgumentException for invalid content, a foreign work center or conflicting date/key
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    WorkCenterRate createRate(Actor actor, long entityId, WorkCenterRateRequest request);

    /** Reads the most recent rate effective on the requested date without falling back to a later row.
     *
     * @param actor persona with access to the entity
     * @param entityId owning legal entity
     * @param workCenterId owning work-center identifier
     * @param on date for which the effective rate is requested
     * @return the row with the greatest effective date not after {@code on}
     * @throws IllegalArgumentException if the work center is foreign/missing or no rate is effective
     * @throws SecurityException if the actor cannot access the entity
     */
    WorkCenterRate rateInForce(Actor actor, long entityId, long workCenterId, LocalDate on);
}