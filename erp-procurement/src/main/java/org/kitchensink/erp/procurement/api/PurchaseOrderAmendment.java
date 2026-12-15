// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Immutable before/after snapshot for one purchase-order line amendment. */
public record PurchaseOrderAmendment(long id, int lineNumber, BigDecimal oldQuantity, BigDecimal oldUnitPrice,
                                     BigDecimal newQuantity, BigDecimal newUnitPrice, String reason,
                                     String changedBy, Instant changedAt) {}
