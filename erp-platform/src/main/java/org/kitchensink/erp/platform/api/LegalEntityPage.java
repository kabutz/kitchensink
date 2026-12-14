// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * An immutable page of accessible legal entities ordered by reference.
 * @param entries entities in this page
 * @param hasNext whether another accessible page exists
 */
public record LegalEntityPage(List<LegalEntity> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries entities in this page
     * @param hasNext whether another accessible page exists
     */
    public LegalEntityPage {
        entries = List.copyOf(entries);
    }
}
