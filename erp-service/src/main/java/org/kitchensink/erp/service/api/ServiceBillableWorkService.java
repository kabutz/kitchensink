// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import org.kitchensink.erp.foundation.api.Actor;

/** Records immutable completed Service work and exposes it for future Workflow coordination. */
public interface ServiceBillableWorkService {
    /** Persists a completion source and its ticket transition atomically; does not create financial documents. */
    ServiceBillableWork recordCompletion(Actor actor, long entityId, long ticketId,
                                         ServiceBillableWorkRequest request);

    /** Reads one same-entity immutable completed-work source and its Service-owned evidence. */
    ServiceBillableWork billableWork(Actor actor, long entityId, long billableWorkId);
}