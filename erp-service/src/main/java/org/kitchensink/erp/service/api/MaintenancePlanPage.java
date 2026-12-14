// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.List;
import java.util.Objects;

/** Bounded immutable entity-scoped page of maintenance plans.
 *
 * @param entries selected plans and immutable histories
 * @param page zero-based page number
 * @param size requested page size
 * @param hasNext whether another page exists
 */
public record MaintenancePlanPage(List<MaintenancePlan> entries, int page, int size, boolean hasNext) {
    /** Creates an immutable page with bounded metadata. */
    public MaintenancePlanPage {
        Objects.requireNonNull(entries, "entries");
        entries = List.copyOf(entries);
        if (page < 0 || page > 1000 || size < 1 || size > 100 || entries.size() > size) {
            throw new IllegalArgumentException("Maintenance plan page is outside its supported bounds");
        }
    }
}