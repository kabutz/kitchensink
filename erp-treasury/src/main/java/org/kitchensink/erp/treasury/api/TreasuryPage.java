// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.util.List;

/** Bounded page of treasury search results. */
public record TreasuryPage<T>(List<T> entries, int page, int size, boolean hasNext) {
    /** Defensively copies page entries. */
    public TreasuryPage {
        entries = List.copyOf(entries);
    }
}
