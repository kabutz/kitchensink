// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Current count of Service tickets in one state for an entity.
 * @param state current persisted state
 * @param count nonnegative number of tickets currently in the state
 */
public record ServiceTicketStateCount(ServiceTicketState state, long count) {
    /** Validates the state and nonnegative count.
     * @param state current persisted state
     * @param count nonnegative number of tickets currently in the state
     * @throws NullPointerException when state is null
     * @throws IllegalArgumentException when count is negative
     */
    public ServiceTicketStateCount {
        Objects.requireNonNull(state, "state");
        if (count < 0) {
            throw new IllegalArgumentException("Service ticket state count must not be negative");
        }
    }
}