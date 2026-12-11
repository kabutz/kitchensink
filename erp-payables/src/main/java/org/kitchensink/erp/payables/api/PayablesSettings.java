// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.math.BigDecimal;

/** Entity-scoped three-way match tolerances and auto-approval limit. */
public record PayablesSettings(BigDecimal quantityTolerancePercent,
                               BigDecimal priceTolerancePercent,
                               BigDecimal approvalLimit) {}
