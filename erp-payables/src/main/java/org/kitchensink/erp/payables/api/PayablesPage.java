// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.util.List;

/** Page of payables query results with total count and next-page hint. */
public record PayablesPage<T>(List<T> entries, long total, boolean hasNext) {
    /** Defensively copies entries. */
    public PayablesPage {
        entries = List.copyOf(entries);
    }
}
