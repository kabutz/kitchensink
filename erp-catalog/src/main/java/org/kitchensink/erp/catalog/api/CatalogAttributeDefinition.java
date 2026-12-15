// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

/** Family-specific SKU attribute definition with optional allowed values. */
public record CatalogAttributeDefinition(long id, long entityId, long familyId, String code, String name,
                                         boolean required, String allowedValues) {}
