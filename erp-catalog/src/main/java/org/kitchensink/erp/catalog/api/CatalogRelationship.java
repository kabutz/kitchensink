// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.math.BigDecimal;

/** Directed SKU relation; bundle component quantity is measured in component base units. */
public record CatalogRelationship(long id, long entityId, long sourceSkuId, long targetSkuId,
                                  RelationshipType type, BigDecimal componentQuantity,
                                  String note) {}
