// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Immutable accepted-quote data selected by the acceptance-event cohort query.
 * @param quoteId entity-scoped quotation identifier
 * @param reference stable quotation reference
 * @param revisionNumber accepted revision number
 * @param acceptedAt timestamp of the ACCEPTED lifecycle event
 * @param currency accepted revision currency
 * @param acceptedTotal accepted amount in the stated currency
 */
public record AcceptedQuotation(long quoteId, String reference, int revisionNumber, Instant acceptedAt,
                                String currency, BigDecimal acceptedTotal) {}