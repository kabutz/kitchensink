// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.projects.api;

import java.util.List;

/**
 * Immutable bounded page returned by Projects searches.
 * @param <T> result type
 * @param entries rows in stable ID order
 * @param hasNext whether another page exists
 */
public record ProjectPage<T>(List<T> entries, boolean hasNext) {
    /** Defensively copies the page entries. */
    public ProjectPage {
        entries = List.copyOf(entries);
    }
}
