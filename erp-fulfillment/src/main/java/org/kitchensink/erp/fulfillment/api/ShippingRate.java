// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Immutable non-binding carrier-rate simulation in the entity's functional currency.
 * The amount is rounded to the currency minor unit; it is not a payable, payment or journal posting.
 */
public record ShippingRate(long id, String carrier, String service, String currency,
                           BigDecimal amount, String formula, Instant quotedAt) {}
