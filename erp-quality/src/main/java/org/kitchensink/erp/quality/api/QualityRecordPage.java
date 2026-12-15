// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.List;
import java.util.Objects;

/** Immutable page of entity-scoped quality records.
 *
 * @param entries records in stable order
 * @param total total records matching the query
 * @param page zero-based page number
 * @param size requested page size
 * @param hasNext whether another page exists
 */
public record QualityRecordPage(List<QualityRecord> entries, long total, int page, int size, boolean hasNext) {
    /** Validates and defensively copies one search page.
     *
     * @param entries records in stable order
     * @param total total records matching the query
     * @param page zero-based page number
     * @param size requested page size
     * @param hasNext whether another page exists
     * @throws NullPointerException if {@code entries} is {@code null}
     * @throws IllegalArgumentException if page metadata is inconsistent
     */
    public QualityRecordPage {
        Objects.requireNonNull(entries, "entries");
        entries = List.copyOf(entries);
        if (total < entries.size() || page < 0 || page > 1000 || size < 1 || size > 100
                || hasNext != ((long) (page + 1) * size < total)) {
            throw new IllegalArgumentException("Quality record page metadata is inconsistent.");
        }
    }
}