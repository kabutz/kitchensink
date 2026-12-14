// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** Persisted MRP suggestion, not a purchase order or released manufacturing work order.
 *
 * @param id stable entity-local planned-order identifier
 * @param planRunId owning persisted planning run
 * @param sequenceNumber stable order within the run
 * @param state planning-only state
 * @param suggestion immutable netting output
 */
public record MrpPlannedOrder(long id, long planRunId, int sequenceNumber, MrpPlannedOrderState state,
                              MrpOrderSuggestion suggestion) {
    /** Validates the persisted suggestion identity and planning-only state. */
    public MrpPlannedOrder {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(suggestion, "suggestion");
        if (id < 1 || planRunId < 1 || sequenceNumber < 1 || state != MrpPlannedOrderState.PLANNED) {
            throw new IllegalArgumentException("Persisted MRP planned order identity or state is invalid");
        }
    }
}