// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.service.api.ServiceBillableWorkRequest;

/** Atomically converts one completed Service source into one Receivables invoice or a no-charge result. */
public interface ServiceBillingWorkflowService {
    /** Completes Service work and posts at most one Receivables invoice in the same transaction.
     * It resolves current Pricing tax rules at the immutable Service invoice date and preserves each rule ID.
     * An exact request-key retry returns the Service-owned durable invoice/no-charge result.
     *
     * @param actor administrator invoking Workflow
     * @param entityId selected legal entity
     * @param ticketId same-entity in-progress Service ticket
     * @param requestKey UUID identifying this completion request; it must match the request value
     * @param request approved authorization and actual completed work
     * @return posted invoice and line correspondence, or a no-charge result without an invoice
     * @throws IllegalArgumentException for an ineligible source, invalid tax mapping or conflicting result
     * @throws IllegalStateException when source or invoice snapshots are inconsistent
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    ServiceBillingResult completeAndBillServiceWork(Actor actor, long entityId, long ticketId,
                                                    String requestKey, ServiceBillableWorkRequest request);

    /** Reads the completed billing result for one same-entity Service work source.
     * @param actor administrator requesting the result
     * @param entityId selected legal entity
     * @param billableWorkId completed Service work identifier
     * @return saved invoice or no-charge result
     * @throws IllegalArgumentException if no completed billing result exists
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceBillingResult serviceBillingResult(Actor actor, long entityId, long billableWorkId);
}