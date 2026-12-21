// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.Instant;
import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.foundation.api.Page;
import org.kitchensink.erp.foundation.api.PageRequest;

/** Atomically converts one persisted Subscription renewal preview into one posted invoice or a no-charge result. */
public interface SubscriptionBillingWorkflowService {
    /** Bills a Subscription preview at most once.
     * The invoice uses the Receivables {@code SUBSCRIPTION} source type, the producer source key, one summary
     * line for the preview's pre-tax amount, {@code preview.dueOn()} as invoice date and an exclusive Pricing
     * rule effective on that date. Invoice creation, posting and the Workflow result commit or roll back together.
     * A zero preview records an immutable {@code NO_CHARGE} result without an invoice, tax or journal.
     * An exact retry returns the stored result without posting again; a different country or tax category rejects.
     *
     * @param actor administrator invoking Workflow
     * @param entityId selected legal entity
     * @param previewId persisted same-entity Subscription renewal preview
     * @param countryCode explicit two-letter country snapshot, ignored only for a zero preview
     * @param taxCategoryCode explicit Pricing tax category, ignored only for a zero preview
     * @return posted invoice result or durable no-charge result
     * @throws IllegalArgumentException for an ineligible source, missing/inclusive tax input or conflicting retry
     * @throws IllegalStateException when the Receivables snapshot does not match the source
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    SubscriptionBillingResult billPreview(Actor actor, long entityId, long previewId,
                                          String countryCode, String taxCategoryCode);

    /** Reads the stored result for one same-entity preview.
     * @param actor administrator requesting the result
     * @param entityId selected legal entity
     * @param previewId persisted Subscription preview identifier
     * @return saved invoice or no-charge result
     * @throws IllegalArgumentException if the preview has no stored result
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    SubscriptionBillingResult subscriptionBillingResult(Actor actor, long entityId, long previewId);

    /** Searches persisted Subscription billing outcomes using an inclusive invoice-date range and recorded-time
     * cutoff. The search is scoped to one entity, includes posted invoice snapshots for {@code INVOICED} outcomes
     * and no invoice for {@code NO_CHARGE}, and never runs a billing job. Pages are ordered by invoice date and
     * preview identifier.
     *
     * @param actor administrator requesting the outcomes
     * @param entityId selected legal entity
     * @param fromInvoiceDate inclusive first invoice date (the preview due date for no-charge outcomes)
     * @param throughInvoiceDate inclusive last invoice date
     * @param recordedAtOrBefore inclusive cutoff for the immutable Workflow result-recorded instant
     * @param pageRequest bounded zero-based page request
     * @return one immutable page of matching outcomes
     * @throws IllegalArgumentException if the entity or date range is invalid
     * @throws NullPointerException if pageRequest is null
     * @throws SecurityException when the actor is not an administrator or cannot access the entity
     */
    Page<SubscriptionBillingResult> searchSubscriptionBillingResults(Actor actor, long entityId,
            LocalDate fromInvoiceDate, LocalDate throughInvoiceDate, Instant recordedAtOrBefore,
            PageRequest pageRequest);
}
