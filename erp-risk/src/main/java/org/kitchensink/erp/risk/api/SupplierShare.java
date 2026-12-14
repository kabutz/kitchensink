// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.risk.api;

import java.math.BigDecimal;

/** One supplier's share of open AP plus open PO commitment. */
public record SupplierShare(long supplierAccountId, String supplierReference, String supplierName,
                            BigDecimal openApFunctional, BigDecimal openPoFunctional,
                            BigDecimal totalFunctional, BigDecimal sharePercent) {}
