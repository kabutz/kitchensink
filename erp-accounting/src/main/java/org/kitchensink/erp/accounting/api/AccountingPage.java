// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.accounting.api;

import java.util.List;

/** Bounded zero-based query page. */
public record AccountingPage<T>(List<T> entries, boolean hasNext) {
    /** Copies page entries to prevent caller mutation. */
    public AccountingPage {
        entries = List.copyOf(entries);
    }
}
