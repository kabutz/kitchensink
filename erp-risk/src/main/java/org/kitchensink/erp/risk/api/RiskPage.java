// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.util.List;

/** Bounded page of risk records. */
public record RiskPage<T>(List<T> entries, boolean hasNext) {
    /** Defensively copies entries. */
    public RiskPage {
        entries = List.copyOf(entries);
    }
}
