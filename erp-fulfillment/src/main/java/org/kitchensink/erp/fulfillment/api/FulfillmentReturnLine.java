// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;

/** Quarantined return quantity and recorded inspection result. */
public record FulfillmentReturnLine(int lineNumber, int salesLineNumber, String skuCode,
                                    String description, BigDecimal quantity,
                                    ReturnCondition condition, String inspectionNotes) {}
