// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Objects;

/** Immutable entity-owned work-center identity.
 *
 * @param id persisted work-center identifier
 * @param code normalized entity-local work-center code
 * @param name display name
 */
public record WorkCenter(long id, String code, String name) {
    /** Creates a work-center snapshot.
     *
     * @throws IllegalArgumentException if identity or text is invalid
     * @throws NullPointerException if a required value is null
     */
    public WorkCenter {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(name, "name");
        if (id < 1 || !code.matches("[A-Z0-9][A-Z0-9._-]{0,39}")
                || name.isBlank() || name.length() > 120 || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Work-center identity is invalid");
        }
        name = name.trim();
    }
}