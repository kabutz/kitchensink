// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.storefront.api;

import java.math.BigDecimal;

/** Active B2C-published Catalog item with a live informational stock snapshot. */
public record StorefrontItem(long skuId, String sku, String name, String categoryCode,
                             String unitCode, BigDecimal weightGrams, BigDecimal available) {}
