// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.pricing.api;

import java.time.Instant;

/** Immutable lifecycle transition for a price book, promotion or coupon. */
public record PricingStatusEvent(String fromStatus, String toStatus, String changedBy, Instant changedAt) {}
