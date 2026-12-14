// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Supplier-specific SKU reference, price, currency and lead-time snapshot. */
public record SupplierCatalogItem(long id, long supplierId, String supplierName, long skuId,
                                   String skuCode, String description, String supplierItemCode,
                                   String unitCode, BigDecimal unitPrice, String currency, int leadDays) {}
