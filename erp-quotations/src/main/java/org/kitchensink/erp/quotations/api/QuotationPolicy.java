// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.math.BigDecimal;

/** Entity-level thresholds that determine when a quote needs an approval override reason. */
public record QuotationPolicy(BigDecimal discountApprovalPercent, BigDecimal minimumMarginPercent) {}
