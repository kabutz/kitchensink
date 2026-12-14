// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;

/** Requested SKU quantity and planning estimate, before supplier award. */
public record ProcurementRequestLine(long skuId, BigDecimal quantity, String unitCode,
                                     BigDecimal estimatedUnitPrice) {}
