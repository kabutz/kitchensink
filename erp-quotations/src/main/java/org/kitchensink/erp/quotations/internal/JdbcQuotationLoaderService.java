// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.internal;

import java.time.LocalDate;
import java.util.List;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.quotations.api.QuotationLineRequest;
import org.kitchensink.erp.quotations.loader.QuotationLoaderService;
import org.springframework.transaction.annotation.Transactional;

/** Transactional adapter that keeps loader-only operations off the ordinary quotation service proxy. */
public class JdbcQuotationLoaderService implements QuotationLoaderService {
    private final JdbcQuotationService quotations;

    public JdbcQuotationLoaderService(JdbcQuotationService quotations) {
        this.quotations = quotations;
    }

    @Override
    @Transactional
    public long createQuoteAsOf(Actor actor, long entityId, String reference, long accountId,
                                LocalDate createdOn, LocalDate validThrough, long priceBookId,
                                String countryCode, String selectedAlternative,
                                List<QuotationLineRequest> lines) {
        return quotations.createQuoteAsOf(actor, entityId, reference, accountId, createdOn, validThrough,
                priceBookId, countryCode, selectedAlternative, lines);
    }

    @Override
    @Transactional
    public int reviseQuoteAsOf(Actor actor, long entityId, long quoteId, LocalDate businessDate,
                               LocalDate validThrough, long priceBookId, String countryCode,
                               String selectedAlternative, List<QuotationLineRequest> lines) {
        return quotations.reviseQuoteAsOf(actor, entityId, quoteId, businessDate, validThrough, priceBookId,
                countryCode, selectedAlternative, lines);
    }

    @Override
    @Transactional
    public void submitRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                                   LocalDate businessDate) {
        quotations.submitRevisionAsOf(actor, entityId, quoteId, revisionNumber, businessDate);
    }

    @Override
    @Transactional
    public void approveRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                                    LocalDate businessDate, String note) {
        quotations.approveRevisionAsOf(actor, entityId, quoteId, revisionNumber, businessDate, note);
    }

    @Override
    @Transactional
    public void rejectRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                                   LocalDate businessDate, String reason) {
        quotations.rejectRevisionAsOf(actor, entityId, quoteId, revisionNumber, businessDate, reason);
    }

    @Override
    @Transactional
    public void acceptRevisionAsOf(Actor actor, long entityId, long quoteId, int revisionNumber,
                                   LocalDate businessDate, String alternativeCode,
                                   List<Integer> selectedOptionalLineNumbers) {
        quotations.acceptRevisionAsOf(actor, entityId, quoteId, revisionNumber, businessDate, alternativeCode,
                selectedOptionalLineNumbers);
    }
}