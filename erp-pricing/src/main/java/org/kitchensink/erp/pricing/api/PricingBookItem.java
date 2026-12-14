// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.util.List;

/** Book price and tax category for a same-entity Catalog SKU. */
public record PricingBookItem(long skuId, String sku, String name, BigDecimal unitPrice,
                              String taxCategoryCode, List<PricingVolumeTier> tiers) {
    /** Defensively copies the tier schedule. */
    public PricingBookItem {
        tiers = List.copyOf(tiers);
    }
}
