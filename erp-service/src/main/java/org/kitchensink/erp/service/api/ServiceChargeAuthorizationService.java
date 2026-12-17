// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Persists approved customer charge/coverage evidence owned by Service. */
public interface ServiceChargeAuthorizationService {
    /** Records immutable approval and address/currency snapshots for a ticket. */
    ServiceChargeAuthorization authorize(Actor actor, long entityId, long ticketId,
                                         ServiceChargeAuthorizationRequest request);

    /** Reads one authorization in the selected entity. */
    ServiceChargeAuthorization authorization(Actor actor, long entityId, long authorizationId);
}