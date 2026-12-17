// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.util.List;

/**
 * Immutable bounded page returned by CRM searches.
 *
 * @param <T> type of each record returned by the search
 * @param entries results on this page, copied into an immutable list
 * @param hasNext whether another page is available for the same search
 */
public record CrmPage<T>(List<T> entries, boolean hasNext) {
    /** Copies entries so callers cannot mutate the result. */
    public CrmPage {
        entries = List.copyOf(entries);
    }
}
