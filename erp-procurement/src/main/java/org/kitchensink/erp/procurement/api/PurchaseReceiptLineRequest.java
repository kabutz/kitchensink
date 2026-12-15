// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Quantity accepted for one numbered purchase-order line on a supplier delivery. */
public record PurchaseReceiptLineRequest(int orderLineNumber, BigDecimal quantity, String unitCode,
                                         String lotCode, String supplierSerial) {}
