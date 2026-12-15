// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * Entity attachment metadata in descending ID order.
 * @param entries immutable page contents
 * @param hasNext whether another accessible page existed when queried
 */
public record AttachmentPage(List<Attachment> entries, boolean hasNext) {
    /**
     * Makes a defensive copy of page contents.
     * @param entries page contents
     * @param hasNext whether another accessible page exists
     */
    public AttachmentPage {
        entries = List.copyOf(entries);
    }
}
