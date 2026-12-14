// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.util.List;

/** Cart owned by one local persona in one legal entity. */
public record StorefrontCart(List<StorefrontCartLine> lines) {
    /** Copies lines to keep the cart snapshot immutable. */
    public StorefrontCart {
        lines = List.copyOf(lines);
    }
}
