// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.kitchensink.erp.foundation.api.Actor;

/** Records immutable completed Service work and exposes it for future Workflow coordination. */
public interface ServiceBillableWorkService {
    /** Persists a completion source and its ticket transition atomically; does not create financial documents. */
    ServiceBillableWork recordCompletion(Actor actor, long entityId, long ticketId,
                                         ServiceBillableWorkRequest request);

    /** Records completed work on an explicit business date distinct from its invoice date and actual timestamp.
     * @param actor administrator with access to the entity
     * @param entityId owning legal entity
     * @param ticketId active Service ticket
     * @param request authorized completed-work evidence
     * @param performedOn historical date on which the work was performed
     * @return the immutable billable-work source and updated ticket
     * @throws IllegalArgumentException if the ticket, date, work evidence, or idempotent retry is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    ServiceBillableWork recordCompletionAsOf(Actor actor, long entityId, long ticketId,
                                             ServiceBillableWorkRequest request, LocalDate performedOn);

    /** Reads one same-entity immutable completed-work source and its Service-owned evidence. */
    ServiceBillableWork billableWork(Actor actor, long entityId, long billableWorkId);

    /**
     * Persists the single immutable Receivables link for a chargeable work source.
     * The caller must first verify the same-entity posted SERVICE invoice and its source key.
     * Exact retries return the saved link; a changed invoice or mapping is rejected.
     *
     * @param actor administrator performing the Workflow handoff
     * @param entityId owning entity
     * @param billableWorkId completed-work source
     * @param invoiceId posted Receivables invoice
     * @param sourceKey source-owned stable key
     * @param lines exact Service-to-Receivables line and tax-rule mapping
     * @return existing or newly persisted immutable link
     * @throws IllegalArgumentException if the source, invoice identity or line mapping conflicts
     * @throws SecurityException if the actor is not an administrator
     */
    ServiceBillableInvoiceLink linkInvoice(Actor actor, long entityId, long billableWorkId,
                                           long invoiceId, String sourceKey,
                                           List<ServiceBillableInvoiceLink.Line> lines);

    /** Persists the authorized no-invoice outcome when every completed-work extension is zero.
     * @param actor administrator performing the Workflow handoff
     * @param entityId owning entity
     * @param billableWorkId completed-work source
     * @param sourceKey source-owned stable key
     * @return existing or newly persisted no-charge evidence
     * @throws IllegalArgumentException if any source line has a nonzero charge or a link already conflicts
     * @throws SecurityException if the actor is not an administrator
     */
    ServiceBillableInvoiceLink recordNoCharge(Actor actor, long entityId, long billableWorkId,
                                              String sourceKey);

    /** Reads the immutable billing outcome for one same-entity work source.
     * @param actor persona with access to the entity
     * @param entityId owning entity
     * @param billableWorkId completed-work source
     * @return the invoice or no-charge result, if Workflow has processed the source
     */
    Optional<ServiceBillableInvoiceLink> invoiceLink(Actor actor, long entityId, long billableWorkId);
}