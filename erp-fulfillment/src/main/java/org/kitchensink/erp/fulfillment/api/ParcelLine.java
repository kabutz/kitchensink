// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;

/** Quantity of one picked order line placed in a parcel. */
public record ParcelLine(int waveLineNumber, String skuCode, String description,
                         String unitCode, BigDecimal quantity) {}
