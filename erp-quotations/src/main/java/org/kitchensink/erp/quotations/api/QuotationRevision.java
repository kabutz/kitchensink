// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;

/** Immutable revision state and selected-alternative commercial summary. */
public record QuotationRevision(long quoteId, int revisionNumber, QuotationStatus status,
                                LocalDate validThrough, long priceBookId, String currency,
                                String countryCode, String selectedAlternative, String creditStatus,
                                BigDecimal subtotal, BigDecimal discount, BigDecimal discountPercent,
                                BigDecimal netAmount, BigDecimal taxAmount, BigDecimal requiredTotal,
                                BigDecimal estimatedCost, BigDecimal marginPercent, String decisionNote,
                                String changedBy, Instant changedAt) {}
