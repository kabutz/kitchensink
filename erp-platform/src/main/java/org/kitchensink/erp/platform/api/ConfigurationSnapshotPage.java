// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * Completed configuration snapshots ordered by descending run ID.
 * @param entries immutable page contents
 * @param hasNext whether another accessible page existed when queried
 */
public record ConfigurationSnapshotPage(List<ConfigurationSnapshot> entries, boolean hasNext) {
    /**
     * Makes a defensive copy of page contents.
     * @param entries page contents
     * @param hasNext whether another accessible page exists
     */
    public ConfigurationSnapshotPage {
        entries = List.copyOf(entries);
    }
}
