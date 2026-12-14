// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.crm.api;

import java.util.List;

/** Immutable bounded page returned by CRM searches. */
public record CrmPage<T>(List<T> entries, boolean hasNext) {
    /** Copies entries so callers cannot mutate the result. */
    public CrmPage {
        entries = List.copyOf(entries);
    }
}
