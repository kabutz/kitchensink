// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * An immutable page of fiscal periods ordered by start date and identifier.
 * @param entries periods in this page
 * @param hasNext whether another accessible page exists
 */
public record FiscalPeriodPage(List<FiscalPeriod> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries periods in this page
     * @param hasNext whether another accessible page exists
     */
    public FiscalPeriodPage {
        entries = List.copyOf(entries);
    }
}
