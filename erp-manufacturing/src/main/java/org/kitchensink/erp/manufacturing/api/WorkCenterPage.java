// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.List;
import java.util.Objects;

/** Bounded entity-scoped page of work centers.
 *
 * @param entries selected work-center snapshots
 * @param page zero-based page number
 * @param size requested page size
 * @param hasNext whether another page exists
 */
public record WorkCenterPage(List<WorkCenter> entries, int page, int size, boolean hasNext) {
    /** Creates an immutable page with bounded metadata. */
    public WorkCenterPage {
        Objects.requireNonNull(entries, "entries");
        entries = List.copyOf(entries);
        if (page < 0 || page > 1000 || size < 1 || size > 100 || entries.size() > size) {
            throw new IllegalArgumentException("Work-center page is outside its supported bounds");
        }
    }
}