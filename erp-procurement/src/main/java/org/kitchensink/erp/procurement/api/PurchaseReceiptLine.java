// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Received quantity snapshot for one purchase-order line. */
public record PurchaseReceiptLine(int lineNumber, int orderLineNumber, long skuId, String skuCode, BigDecimal quantity,
                                  String unitCode, String lotCode, String supplierSerial) {}
