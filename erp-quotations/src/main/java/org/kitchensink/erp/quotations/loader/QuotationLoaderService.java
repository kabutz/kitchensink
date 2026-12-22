// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.loader;

import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;

/** Restricted quotation operations that record historical business dates for the Demo Data module only. */
public interface QuotationLoaderService {
    /**
     * Creates revision 1 with a historical business creation date and prices every alternative on that date.
     * The supplied date cannot be in the future, and validity must include it.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param reference entity-unique quotation reference
     * @param accountId same-entity CRM customer
     * @param createdOn quotation business creation date
     * @param validThrough inclusive revision validity date
     * @param priceBookId active price book
     * @param countryCode two-letter pricing country
     * @param selectedAlternative selected required alternative
     * @param lines immutable line requests for all alternatives
     * @return new quotation identifier
     * @throws IllegalArgumentException if the date, reference, customer, pricing inputs, or lines are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    long createQuoteAsOf(Actor actor, long entityId, String reference, long accountId,
                         LocalDate createdOn, LocalDate validThrough, long priceBookId,
                         String countryCode, String selectedAlternative,
                         List<QuotationLineRequest> lines);

    /**
     * Creates the next revision of an eligible quote using the supplied business date for validation and pricing.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param quoteId quote to revise
     * @param businessDate revision business date, on or after the prior history date and not in the future
     * @param validThrough inclusive revision validity date, on or after {@code businessDate}
     * @param priceBookId active price book
     * @param countryCode two-letter pricing country
     * @param selectedAlternative selected required alternative
     * @param lines immutable line requests for all alternatives
     * @return new revision number
     * @throws IllegalArgumentException if the quote state, date, validity, pricing inputs, or lines are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    int reviseQuoteAsOf(Actor actor, long entityId, long quoteId, LocalDate businessDate,
                        LocalDate validThrough, long priceBookId, String countryCode,
                        String selectedAlternative, List<QuotationLineRequest> lines);

    /**
     * Submits the current draft revision on the supplied business date.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param quoteId quote to submit
     * @param revisionNumber current draft revision
     * @param businessDate nonfuture business date, on or after quotation creation and prior history
     * @throws IllegalArgumentException if the state, date, or inclusive validity boundary is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    void submitRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber, LocalDate businessDate);

    /**
     * Approves the current submitted revision on the supplied business date.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param quoteId quote to approve
     * @param revisionNumber current submitted revision
     * @param businessDate nonfuture business date, on or after quotation creation and prior history
     * @param note reason when discount or margin thresholds are overridden
     * @throws IllegalArgumentException if the state, date, validity, credit, or approval reason is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    void approveRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                             LocalDate businessDate, String note);

    /**
     * Rejects the current submitted revision on the supplied business date.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param quoteId quote to reject
     * @param revisionNumber current submitted revision
     * @param businessDate nonfuture business date, on or after quotation creation and prior history
     * @param reason required rejection explanation
     * @throws IllegalArgumentException if the state, date, or rejection reason is invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    void rejectRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate, String reason);

    /**
     * Accepts the current approved revision on the supplied business date.
     * Expiry remains the existing {@code QuotationService.expireRevision} operation.
     * @param actor administrator performing the load
     * @param entityId owning legal entity
     * @param quoteId quote to accept
     * @param revisionNumber current approved revision
     * @param businessDate nonfuture business date, on or after quotation creation and prior history
     * @param alternativeCode reviewed alternative to accept
     * @param selectedOptionalLineNumbers selected optional lines within that alternative
     * @throws IllegalArgumentException if the state, date, validity, alternative, or optional lines are invalid
     * @throws SecurityException if the actor is not an administrator or cannot access the entity
     */
    void acceptRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                            LocalDate businessDate, String alternativeCode,
                            List<Integer> selectedOptionalLineNumbers);
}