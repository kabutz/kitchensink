// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * A page of audit events ordered by descending event ID.
 * @param entries immutable page contents
 * @param hasNext whether another accessible page existed when the query ran
 */
public record AuditPage(List<AuditEntry> entries, boolean hasNext) {
    /**
     * Makes a defensive copy of the entries.
     * @param entries page contents
     * @param hasNext whether a further accessible page exists
     */
    public AuditPage {
        entries = List.copyOf(entries);
    }
}
