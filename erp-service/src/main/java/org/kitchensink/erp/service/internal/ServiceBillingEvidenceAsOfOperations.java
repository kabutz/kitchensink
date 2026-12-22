// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.internal;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceBillableWork;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;

/** Internal date-aware completed-work operation used by the Demo Data loader. */
public interface ServiceBillingEvidenceAsOfOperations {
    /** Records completed work with the historical performed-on date.
     * @param actor administrator with entity access
     * @param entityId owning legal entity
     * @param ticketId active Service ticket
     * @param request authorized completed-work evidence
     * @param performedOn business date for the complete work source
     * @return the immutable billable-work source and updated ticket
     */
    ServiceBillableWork recordCompletionAsOf(Actor actor, long entityId, long ticketId,
                                             ServiceBillableWorkRequest request, LocalDate performedOn);
}