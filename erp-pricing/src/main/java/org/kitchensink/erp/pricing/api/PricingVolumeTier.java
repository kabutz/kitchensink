// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;

/** Inclusive lower quantity boundary and unit price for a volume tier. */
public record PricingVolumeTier(BigDecimal minimumQuantity, BigDecimal unitPrice) {}
