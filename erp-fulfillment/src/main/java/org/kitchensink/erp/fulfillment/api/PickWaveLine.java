// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;

/** Immutable order and reservation snapshot on a pick wave. */
public record PickWaveLine(int lineNumber, long salesReservationId, long inventoryReservationId,
                           int salesLineNumber, String skuCode, String description, String unitCode,
                           BigDecimal reservedQuantity, BigDecimal pickedQuantity) {}
