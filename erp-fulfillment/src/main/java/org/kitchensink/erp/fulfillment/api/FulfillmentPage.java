// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.util.List;

/** Bounded, zero-based fulfillment search result. */
public record FulfillmentPage<T>(List<T> entries, long total, boolean hasNext) {
    /** Defensively copies the page entries.
     * @param entries rows on this page
     * @param total total matching rows
     * @param hasNext whether a later page exists
     */
    public FulfillmentPage {
        entries = List.copyOf(entries);
    }
}
