// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.math.BigDecimal;

/** Packaging option with an optional barcode and exact base-unit quantity. */
public record CatalogPackaging(long id, long entityId, long skuId, String code, String name,
                               BigDecimal unitsPerPackage, String barcode,
                               BigDecimal lengthMm, BigDecimal widthMm, BigDecimal heightMm,
                               BigDecimal weightGrams) {}
