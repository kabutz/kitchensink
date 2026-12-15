// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.util.List;

/** One bounded page of checkouts owned by the current local persona. */
public record StorefrontCheckoutPage(List<StorefrontCheckout> entries, boolean hasNext) {
    /** Copies entries to keep the page immutable. */
    public StorefrontCheckoutPage {
        entries = List.copyOf(entries);
    }
}
