// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.assets.api;

import java.util.List;

/**
 * Immutable bounded asset search page.
 * @param <T> result type
 * @param entries rows in stable ID order
 * @param hasNext whether a following page exists
 */
public record AssetPage<T>(List<T> entries, boolean hasNext) {
    /** Defensively copies page entries. */
    public AssetPage {
        entries = List.copyOf(entries);
    }
}