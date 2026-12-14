// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** Immutable item identity, price/tax snapshot and reconciled quantities for an order line. */
public record SalesOrderLine(int lineNumber, long skuId, String skuCode, String description,
                             String unitCode, BigDecimal originalQuantity, BigDecimal orderedQuantity,
                             BigDecimal reservedQuantity, BigDecimal shippedQuantity,
                             BigDecimal cancelledQuantity, BigDecimal returnedQuantity,
                             BigDecimal invoicedQuantity, BigDecimal backorderQuantity,
                             BigDecimal unitPrice, BigDecimal subtotal, BigDecimal discount,
                             BigDecimal netAmount, BigDecimal taxAmount, BigDecimal grossAmount,
                             String taxCategory, BigDecimal taxRate, boolean taxInclusive,
                             String priceSource, String negotiationReason, Integer quotationLineNumber) {}
