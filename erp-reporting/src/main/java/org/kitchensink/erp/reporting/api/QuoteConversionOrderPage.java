// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.time.Instant;
import java.util.List;

/** One accepted quote's bounded Sales-order drilldown in an independent read snapshot.
 * @param entityId owning legal entity
 * @param quoteId accepted quotation identifier
 * @param quoteReference stable quotation reference
 * @param acceptedRevision accepted revision whose linked orders are shown
 * @param acceptedAt timestamp of the ACCEPTED lifecycle event
 * @param asOf inclusive Sales order creation cutoff supplied by the caller
 * @param generatedAt snapshot-start instant for this detail request
 * @param page zero-based detail page
 * @param size requested page size
 * @param totalOrders full number of linked orders in the observation window
 * @param hasNext whether another order detail page exists
 * @param orders matching Sales orders ordered by creation instant and order ID
 */
public record QuoteConversionOrderPage(long entityId, long quoteId, String quoteReference,
                                       int acceptedRevision, Instant acceptedAt, Instant asOf,
                                       Instant generatedAt, int page, int size, long totalOrders,
                                       boolean hasNext, List<QuoteConversionOrderRow> orders) {
    /** Defensively copies the displayed order rows. */
    public QuoteConversionOrderPage {
        orders = List.copyOf(orders);
    }
}