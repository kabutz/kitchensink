// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * Immutable page of readiness runs.
 * @param entries newest runs first
 * @param hasNext whether another accessible page exists
 */
public record ConfigurationReadinessPage(List<ConfigurationReadiness> entries, boolean hasNext) {
    /**
     * Copies the entries to prevent caller modification.
     * @param entries page entries
     * @param hasNext whether another accessible page exists
     */
    public ConfigurationReadinessPage {
        entries = List.copyOf(entries);
    }
}
