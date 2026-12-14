// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.time.Instant;
import java.util.List;

/** Idempotent, non-reserving record of accepted quote quantities eligible for sales conversion. */
public record QuotationConversion(long id, String reference, long quoteId, int revisionNumber,
                                  String status, Instant createdAt, List<QuotationConversionLine> lines) {
    /** Defensively copies conversion lines. */
    public QuotationConversion {
        lines = List.copyOf(lines);
    }
}
