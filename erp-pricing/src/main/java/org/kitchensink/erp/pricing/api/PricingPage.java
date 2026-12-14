// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.util.List;

/** Bounded result page for pricing configuration searches. */
public record PricingPage<T>(List<T> entries, boolean hasNext) {
    /** Defensively copies the entries. */
    public PricingPage {
        entries = List.copyOf(entries);
    }
}
