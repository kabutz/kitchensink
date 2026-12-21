// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.math.BigDecimal;
import java.time.Instant;

/** One accepted quote on the selected, acceptance-time-ordered report page.
 * @param quoteId entity-scoped accepted quotation identifier
 * @param reference stable quotation reference
 * @param revisionNumber immutable accepted revision
 * @param acceptedAt timestamp of the ACCEPTED lifecycle event
 * @param maturityAt first instant at which the full 30-day observation window has elapsed
 * @param currency accepted quote currency; amounts across currencies are not combined
 * @param acceptedTotal accepted amount in the stated currency
 * @param matured whether the observation window is complete at the report's {@code asOf}
 * @param hasOrderWithin30Days whether Sales has a linked order in the observed 30-day window
 */
public record QuoteConversionRow(long quoteId, String reference, int revisionNumber, Instant acceptedAt,
                                 Instant maturityAt, String currency, BigDecimal acceptedTotal,
                                 boolean matured, boolean hasOrderWithin30Days) {}