// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;

/** Sales-owned evidence that an accepted quote produced an order within its observation window.
 * @param quoteId entity-scoped quotation identifier
 * @param revisionNumber accepted revision that Sales orders must reference
 * @param acceptedAt timestamp of the ACCEPTED lifecycle event
 * @param hasOrderWithin30Days whether at least one linked order was created within the observed 30-day window
 */
public record SalesQuoteConversionSummary(long quoteId, int revisionNumber, Instant acceptedAt,
                                          boolean hasOrderWithin30Days) {}