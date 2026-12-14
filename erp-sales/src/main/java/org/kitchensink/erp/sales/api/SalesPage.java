// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.util.List;

/** Bounded, zero-based search result. */
public record SalesPage<T>(List<T> entries, long total, boolean hasNext) {
    /** Defensively copies page entries. */
    public SalesPage {
        entries = List.copyOf(entries);
    }
}
