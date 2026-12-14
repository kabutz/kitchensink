// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * A page of notifications ordered by descending identifier.
 * @param entries immutable page contents
 * @param hasNext whether another accessible page existed when queried
 */
public record NotificationPage(List<Notification> entries, boolean hasNext) {
    /**
     * Makes a defensive copy of the entries.
     * @param entries page contents
     * @param hasNext whether another accessible page exists
     */
    public NotificationPage {
        entries = List.copyOf(entries);
    }
}
