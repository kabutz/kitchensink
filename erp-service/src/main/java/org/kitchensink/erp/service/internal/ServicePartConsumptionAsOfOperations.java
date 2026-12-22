// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServicePartConsumption;
import org.kitchensink.erp.service.api.ServicePartConsumptionRequest;

/** Internal date-aware parts issue operation used by the Demo Data loader. */
public interface ServicePartConsumptionAsOfOperations {
    /** Issues ticket parts through Inventory using the request's historical movement date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId active Service ticket
     * @param request exact parts and consumed-on date
     * @return the persisted Service link and Inventory movement
     */
    ServicePartConsumption consumePartsAsOf(Actor actor, long entityId, long ticketId,
                                            ServicePartConsumptionRequest request);
}