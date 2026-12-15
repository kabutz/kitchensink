// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.util.List;

/** One bounded page of products available in the B2C catalog. */
public record StorefrontProductPage(List<StorefrontItem> entries, boolean hasNext) {
    /** Copies entries to keep the page immutable. */
    public StorefrontProductPage {
        entries = List.copyOf(entries);
    }
}
