// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

/** Configurable tax grouping referenced by price book items and shipping rules. */
public record PricingTaxCategory(long id, long entityId, String code, String name) {}
