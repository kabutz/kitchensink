// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.platform.api;

import java.util.List;

/**
 * An immutable page of organizational units ordered by reference.
 * @param entries units in this page
 * @param hasNext whether another accessible page exists
 */
public record OrganizationUnitPage(List<OrganizationUnit> entries, boolean hasNext) {
    /**
     * Copies the entries.
     * @param entries units in this page
     * @param hasNext whether another accessible page exists
     */
    public OrganizationUnitPage {
        entries = List.copyOf(entries);
    }
}
