// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;

/** Requested Catalog SKU and positive quantity in its configured stock unit. */
public record PricingQuoteLineRequest(long skuId, BigDecimal quantity) {}
