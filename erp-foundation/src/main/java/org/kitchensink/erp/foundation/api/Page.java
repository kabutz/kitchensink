// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

import java.util.List;
import java.util.Objects;

/**
 * An immutable result page for a {@link PageRequest}.
 *
 * @param <T> item type
 * @param items items on this page, defensively copied
 * @param request request that produced this page
 * @param hasNext whether another page is available within the query's bounds
 */
public record Page<T>(List<T> items, PageRequest request, boolean hasNext) {
    /**
     * Creates an immutable page result.
     *
     * @throws NullPointerException if items or request is null
     * @throws IllegalArgumentException if the result contains more items than requested
     */
    public Page {
        items = List.copyOf(Objects.requireNonNull(items, "items"));
        Objects.requireNonNull(request, "request");
        if (items.size() > request.size()) {
            throw new IllegalArgumentException("Page contains more items than requested");
        }
    }
}
