// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * An immutable page of locations ordered by reference.
 * @param entries locations in this page
 * @param hasNext whether another accessible page exists
 */
public record LocationPage(List<Location> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries locations in this page
     * @param hasNext whether another accessible page exists
     */
    public LocationPage {
        entries = List.copyOf(entries);
    }
}
