// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.receivables.api;

import java.util.List;

/** Bounded, zero-based search result. */
public record ReceivablesPage<T>(List<T> entries, long total, boolean hasNext) {
    /** Defensively copies page entries. */
    public ReceivablesPage {
        entries = List.copyOf(entries);
    }
}
