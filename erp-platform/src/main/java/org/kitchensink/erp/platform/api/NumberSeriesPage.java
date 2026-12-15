// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * An immutable page of number series ordered by code.
 * @param entries series in this page
 * @param hasNext whether another accessible page exists
 */
public record NumberSeriesPage(List<NumberSeries> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries series in this page
     * @param hasNext whether another accessible page exists
     */
    public NumberSeriesPage {
        entries = List.copyOf(entries);
    }
}
