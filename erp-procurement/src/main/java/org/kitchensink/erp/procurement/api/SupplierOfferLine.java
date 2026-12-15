// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Supplier's quoted quantity and immutable unit-price offer for one SKU. */
public record SupplierOfferLine(long skuId, BigDecimal quantity, String unitCode, BigDecimal unitPrice) {}
