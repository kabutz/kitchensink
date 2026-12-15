// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * An immutable page of local personas ordered by identifier.
 * @param entries personas in this page
 * @param hasNext whether another accessible page exists
 */
public record LocalPersonaPage(List<LocalPersona> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries personas in this page
     * @param hasNext whether another accessible page exists
     */
    public LocalPersonaPage {
        entries = List.copyOf(entries);
    }
}
