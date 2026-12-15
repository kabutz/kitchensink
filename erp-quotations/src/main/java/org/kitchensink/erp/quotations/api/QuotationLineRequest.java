// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;

/** Requested line in one mutually exclusive quote configuration. */
public record QuotationLineRequest(String alternativeCode, String alternativeName, long skuId,
                                   BigDecimal quantity, String unitCode, boolean optional,
                                   int estimatedLeadDays, BigDecimal estimatedUnitCost) {}
