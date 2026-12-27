// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.demodata.internal;

import java.math.BigDecimal;
import org.kitchensink.erp.demodata.api.DemoProfile;

/** Shared profile-dependent Retail cost basis for matching sales COGS and purchase planning. */
final class DemoProfileFinancialPlan {
    private static final BigDecimal LEGACY_RETAIL_COST_RATE = new BigDecimal("0.48");
    private static final BigDecimal HIGH_VOLUME_RETAIL_COST_RATE = new BigDecimal("0.65");

    private DemoProfileFinancialPlan() {}

    static BigDecimal retailCostRate(DemoProfile profile) {
        return profile == DemoProfile.BIG || profile == DemoProfile.HUGE
                ? HIGH_VOLUME_RETAIL_COST_RATE : LEGACY_RETAIL_COST_RATE;
    }
}