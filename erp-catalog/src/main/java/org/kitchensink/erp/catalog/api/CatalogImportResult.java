// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.util.List;

/** Dry-run or completed CSV import report. */
public record CatalogImportResult(boolean dryRun, int createdCount, List<CatalogImportRow> rows) {
    /** Copies result rows. */
    public CatalogImportResult {
        rows = List.copyOf(rows);
    }
}
