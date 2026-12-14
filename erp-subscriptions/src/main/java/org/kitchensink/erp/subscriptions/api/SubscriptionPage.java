// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.subscriptions.api;

import java.util.List;

/** Immutable bounded page of subscription query results. */
public record SubscriptionPage<T>(List<T> entries, long total, boolean hasNext) {
    /**
     * Copies the result rows.
     *
     * @param entries rows on the page
     * @param total total matching rows
     * @param hasNext whether another page exists
     */
    public SubscriptionPage {
        entries = List.copyOf(entries);
    }
}
