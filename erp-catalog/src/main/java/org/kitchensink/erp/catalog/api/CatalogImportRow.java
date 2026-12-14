// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.util.List;

/** Validated CSV line and its issues; line numbers are one-based including the header. */
public record CatalogImportRow(int lineNumber, String sku, String name, boolean valid, List<String> issues) {
    /** Copies validation issues. */
    public CatalogImportRow {
        issues = List.copyOf(issues);
    }
}
