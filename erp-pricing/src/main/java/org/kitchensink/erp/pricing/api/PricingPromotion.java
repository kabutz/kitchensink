// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Dated automatic discount with deterministic priority and explicit stacking permission. */
public record PricingPromotion(long id, long entityId, String code, String name, Long skuId,
                               DiscountKind discountKind, BigDecimal discountValue, int priority,
                               boolean stackable, LocalDate startsOn, LocalDate endsOn, PricingStatus status) {}
