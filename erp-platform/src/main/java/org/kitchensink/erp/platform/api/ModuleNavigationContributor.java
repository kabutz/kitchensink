// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/** Supplies a module's complete navigation metadata; Platform applies role visibility. */
public interface ModuleNavigationContributor {
    /**
     * Returns this module's entries without filtering for the current actor.
     * @return navigation metadata for this module
     */
    List<NavigationEntry> navigationEntries();
}