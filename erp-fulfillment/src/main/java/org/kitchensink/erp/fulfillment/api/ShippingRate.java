// AI-generated educational example. Not production software.
package org.kitchensink.erp.fulfillment.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Non-binding locally simulated carrier quote, with formula and currency snapshots. */
public record ShippingRate(long id, String carrier, String service, String currency,
                           BigDecimal amount, String formula, Instant quotedAt) {}
