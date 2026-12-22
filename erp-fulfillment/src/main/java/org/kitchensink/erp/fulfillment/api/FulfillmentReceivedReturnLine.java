// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;

/** Physical received quantity with SKU, description and unit snapshots copied from its linked Sales order line. */
public record FulfillmentReceivedReturnLine(int receiptLineNumber, int salesLineNumber,
                                           String skuCode, String description, String unitCode,
                                           BigDecimal quantity) {}
