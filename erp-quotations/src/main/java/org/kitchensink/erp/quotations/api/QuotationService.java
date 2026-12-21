// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;

/** Entity-scoped customer quotation, revision, review and conversion-eligibility operations. */
public interface QuotationService {
    /** Reads approval thresholds, returning the documented defaults when none are stored. */
    QuotationPolicy policy(Actor actor, long entityId);

    /** Sets the discount approval ceiling and minimum estimated gross margin. */
    void configure(Actor actor, long entityId, BigDecimal discountApprovalPercent, BigDecimal minimumMarginPercent);

    /** Creates quote revision 1 and snapshots pricing for all supplied alternatives. */
    long createQuote(Actor actor, long entityId, String reference, long accountId, LocalDate validThrough,
                     long priceBookId, String countryCode, String selectedAlternative,
                     List<QuotationLineRequest> lines);

    /** Creates the next immutable revision after a rejected, expired or approved revision. */
    int reviseQuote(Actor actor, long entityId, long quoteId, LocalDate validThrough,
                    long priceBookId, String countryCode, String selectedAlternative,
                    List<QuotationLineRequest> lines);

    /** Reads a quote header and its current revision. */
    Quotation quote(Actor actor, long entityId, long quoteId);

    /** Reads one revision and its immutable line snapshots. */
    QuotationRevision revision(Actor actor, long entityId, long quoteId, int revisionNumber);

    /** Reads line snapshots for one revision in stable line-number order. */
    List<QuotationLine> lines(Actor actor, long entityId, long quoteId, int revisionNumber);

    /** Reads immutable comparison summaries for all alternatives in one revision. */
    List<QuotationAlternative> alternatives(Actor actor, long entityId, long quoteId, int revisionNumber);

    /** Reads immutable lines captured when the customer accepted the quote. */
    List<QuotationConversionLine> acceptedLines(Actor actor, long entityId, long quoteId);

    /** Searches quotes by reference or customer with optional lifecycle status. */
    QuotationPage<Quotation> searchQuotes(Actor actor, long entityId, String text,
                                          QuotationStatus status, int page, int size);

    /**
     * Reads accepted quotations whose ACCEPTED history event falls in the half-open UTC instant range.
     * Pages are ordered by acceptance time and then quote ID; the accepted revision, currency and accepted total
     * are returned without reading another module's tables.
     * @param actor authorized reader
     * @param entityId owning legal entity
     * @param acceptedFromInclusive first included acceptance event instant
     * @param acceptedBeforeExclusive first excluded acceptance event instant
     * @param page zero-based page, from 0 through 1000
     * @param size page size from 1 through 100
     * @return one bounded, deterministically ordered page and the full matching count
     * @throws IllegalArgumentException if the actor, entity, range, page or size is invalid
     * @throws SecurityException if the actor cannot read quotations in this entity
     */
    QuotationPage<AcceptedQuotation> acceptedQuotes(Actor actor, long entityId,
                                                     Instant acceptedFromInclusive, Instant acceptedBeforeExclusive,
                                                     int page, int size);

    /** Reads append-only revision lifecycle events. */
    List<QuotationHistory> history(Actor actor, long entityId, long quoteId);

    /** Submits the current draft revision for approval. */
    void submitRevision(Actor actor, long entityId, long quoteId, int revisionNumber);

    /** Approves a submitted revision; a reason is required to override discount or margin thresholds. */
    void approveRevision(Actor actor, long entityId, long quoteId, int revisionNumber, String note);

    /** Rejects a submitted revision with a required reason. */
    void rejectRevision(Actor actor, long entityId, long quoteId, int revisionNumber, String reason);

    /** Expires an approved revision when the supplied business date is after its valid-through date. */
    void expireRevision(Actor actor, long entityId, long quoteId, int revisionNumber, LocalDate businessDate);

    /**
     * Cancels the current unaccepted revision on the configured business date.
     * An approved revision past its inclusive valid-through date must be expired first; accepted and superseded
     * revisions cannot be cancelled. An exact retry with the same reason is a no-op; a changed retry is rejected.
     *
     * @param actor administrator recording cancellation
     * @param entityId owning legal entity
     * @param quoteId quote whose current revision is withdrawn
     * @param reason required cancellation explanation
     * @throws IllegalArgumentException if the current revision cannot be cancelled or the retry differs
     * @throws SecurityException if the actor is not an administrator
     */
    void cancelQuote(Actor actor, long entityId, long quoteId, String reason);

    /**
     * Accepts only the current approved, unexpired revision and snapshots one alternative with its required
     * and selected optional lines. An exact committed retry with the same revision, alternative and optional-line
     * selection is a no-op; a changed retry is rejected without adding acceptance, history or audit effects.
     *
     * @param actor administrator recording acceptance
     * @param entityId owning legal entity
     * @param quoteId quote whose current revision is accepted
     * @param revisionNumber current revision being accepted
     * @param alternativeCode reviewed alternative to accept
     * @param selectedOptionalLineNumbers optional line numbers to include
     * @throws IllegalArgumentException if the revision is invalid or expired, or acceptance differs from an
     *                                    existing accepted selection
     * @throws SecurityException if the actor is not an administrator
     */
    void acceptRevision(Actor actor, long entityId, long quoteId, int revisionNumber,
                        String alternativeCode, List<Integer> selectedOptionalLineNumbers);

    /** Records partial or full accepted quantities as order-eligible without reserving stock or creating an order. */
    QuotationConversion recordConversion(Actor actor, long entityId, long quoteId, String reference,
                                         List<QuotationConversionLineRequest> lines);

    /** Reads an idempotent conversion-eligibility record. */
    QuotationConversion conversion(Actor actor, long entityId, long conversionId);

    /** Lists non-reserving conversion eligibility records for one accepted quote. */
    List<QuotationConversion> conversions(Actor actor, long entityId, long quoteId);
}
