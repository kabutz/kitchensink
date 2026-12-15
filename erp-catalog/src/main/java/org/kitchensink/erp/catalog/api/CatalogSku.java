// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.math.BigDecimal;

/** Sellable product variant and stable entity-unique SKU. */
public record CatalogSku(long id, long entityId, long productId, String sku, String variantKey,
                         String name, String familyCode, String categoryCode, String unitCode,
                         TrackingPolicy trackingPolicy, CatalogLifecycle lifecycle,
                         BigDecimal lengthMm, BigDecimal widthMm, BigDecimal heightMm,
                         BigDecimal weightGrams) {}
