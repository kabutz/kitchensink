// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.List;
import java.util.Objects;

/** Immutable bounded page of persisted entity-scoped recall reports.
 *
 * @param entries reports in stable identifier order
 * @param total total reports matching the search
 * @param page zero-based page number
 * @param size requested page size
 */
public record QualityRecallReportPage(List<QualityRecallReport> entries, long total,
                                      int page, int size, boolean hasNext) {
    /** Validates and defensively copies page results. */
    public QualityRecallReportPage {
        Objects.requireNonNull(entries, "entries");
        entries = List.copyOf(entries);
        if (total < entries.size() || page < 0 || page > 1000 || size < 1 || size > 100
                || hasNext != ((long) (page + 1) * size < total)) {
            throw new IllegalArgumentException("Quality recall report page metadata is inconsistent.");
        }
    }
}