// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Append-only hold or release event.
 *
 * @param revision 1-based event number within the hold; revision 1 is the {@code HOLD} event
 * @param eventType {@code HOLD} or {@code RELEASE}
 * @param reference the hold reference or the partial-release reference
 * @param quantity positive base-unit quantity of this event
 */
public record InventoryQualityHoldEvent(int revision, String eventType, String reference,
                                        BigDecimal quantity, String sourceReference, String reason,
                                        String actor, Instant eventAt) {}
