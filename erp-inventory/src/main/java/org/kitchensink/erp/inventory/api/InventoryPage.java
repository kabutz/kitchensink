// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.util.List;

/** Immutable bounded inventory search results. */
public record InventoryPage<T>(List<T> entries, boolean hasNext) {
    /** Copies the page entries to prevent caller mutation. */
    public InventoryPage {
        entries = List.copyOf(entries);
    }
}
