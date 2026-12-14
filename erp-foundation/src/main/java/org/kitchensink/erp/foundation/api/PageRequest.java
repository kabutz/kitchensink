// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.foundation.api;

/**
 * A bounded, zero-based page request shared by public query contracts.
 *
 * @param page zero-based page index, from 0 through 1000
 * @param size requested page size, from 1 through 100
 */
public record PageRequest(int page, int size) {
    /**
     * Creates a bounded page request.
     *
     * @throws IllegalArgumentException if page or size is outside its supported range
     */
    public PageRequest {
        if (page < 0 || page > 1000) {
            throw new IllegalArgumentException("Page must be between 0 and 1000");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
    }
}
