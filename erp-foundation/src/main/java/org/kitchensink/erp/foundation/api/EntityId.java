// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

/**
 * Identifies a persisted legal entity across module boundaries.
 *
 * @param value positive database identifier
 */
public record EntityId(long value) {
    /**
     * Creates an identifier for a persisted entity.
     *
     * @throws IllegalArgumentException if the value is not positive
     */
    public EntityId {
        if (value <= 0) {
            throw new IllegalArgumentException("Entity ID must be positive");
        }
    }
}
