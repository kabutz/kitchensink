// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.util.List;

/** Immutable bounded catalog page. */
public record CatalogPage<T>(List<T> entries, boolean hasNext) {
    /** Copies entries so callers cannot mutate the result. */
    public CatalogPage {
        entries = List.copyOf(entries);
    }
}
