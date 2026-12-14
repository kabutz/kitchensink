// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dated coupon code with an immutable discount definition and lifecycle. */
public record PricingCoupon(long id, long entityId, String code, String name, DiscountKind discountKind,
                            BigDecimal discountValue, LocalDate startsOn, LocalDate endsOn,
                            PricingStatus status) {}
