// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.util.List;

/** Bounded quotation search result. */
public record QuotationPage<T>(List<T> entries, int page, int size, long total, boolean hasNext) {
    /** Defensively copies the page entries. */
    public QuotationPage {
        entries = List.copyOf(entries);
    }
}
