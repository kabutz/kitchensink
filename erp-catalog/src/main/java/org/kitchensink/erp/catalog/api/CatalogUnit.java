// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.catalog.api;

import java.math.BigDecimal;

/** Entity-owned unit whose factor expresses one unit in its base dimension. */
public record CatalogUnit(long id, long entityId, String code, String name,
                          String dimension, BigDecimal factorToBase) {}
