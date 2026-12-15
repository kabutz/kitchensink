// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.math.BigDecimal;

/** Shipped, not-yet-invoiced order quantity offered to the future Receivables module. */
public record SalesBillingLine(long orderId, String orderReference, long accountId,
                               String accountName, int lineNumber, long skuId, String skuCode,
                               BigDecimal shippedQuantity, BigDecimal invoicedQuantity,
                               BigDecimal billableQuantity, BigDecimal unitPrice, String currency) {}
