// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;

/** Requested Catalog SKU and positive quantity in its configured stock unit. */
public record PricingQuoteLineRequest(long skuId, BigDecimal quantity) {}
