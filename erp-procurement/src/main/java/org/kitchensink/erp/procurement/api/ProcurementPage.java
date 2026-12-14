// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.util.List;

/** Immutable bounded page of procurement records. */
public record ProcurementPage<T>(List<T> entries, long total, int page, int size, boolean hasNext) {
    /** Copies result rows defensively. */
    public ProcurementPage {
        entries = List.copyOf(entries);
    }
}
