// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import org.kitchensink.erp.foundation.api.Actor;

import java.util.List;

/**
 * Immutable metadata for one module's shared-shell navigation entry.
 * @param id stable application-wide entry identifier
 * @param moduleId owning module identifier
 * @param group shell section
 * @param order position within the section
 * @param label visible navigation label
 * @param href internal landing route, or null for an unavailable entry
 * @param iconKey identifier in the bundled icon sprite
 * @param pageRoutePatterns exact MVC patterns belonging to this entry
 * @param minimumRole lowest local role allowed to see the entry
 * @param availability whether an implemented destination exists
 */
public record NavigationEntry(
        String id,
        String moduleId,
        NavigationGroup group,
        int order,
        String label,
        String href,
        String iconKey,
        List<String> pageRoutePatterns,
        Actor.Role minimumRole,
        NavigationAvailability availability) {

    /**
     * Copies the registered page patterns so later provider changes cannot alter this entry.
     * @param id stable application-wide entry identifier
     * @param moduleId owning module identifier
     * @param group shell section
     * @param order position within the section
     * @param label visible navigation label
     * @param href internal landing route, or null for an unavailable entry
     * @param iconKey identifier in the bundled icon sprite
     * @param pageRoutePatterns exact MVC patterns belonging to this entry
     * @param minimumRole lowest local role allowed to see the entry
     * @param availability whether an implemented destination exists
     */
    public NavigationEntry {
        pageRoutePatterns = List.copyOf(pageRoutePatterns);
    }
}