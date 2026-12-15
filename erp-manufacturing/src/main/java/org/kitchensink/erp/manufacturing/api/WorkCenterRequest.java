// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.Locale;
import java.util.Objects;

/** Normalized code and display name for a new entity-owned work center.
 *
 * @param code unique reference within the legal entity
 * @param name display name
 */
public record WorkCenterRequest(String code, String name) {
    /** Validates and normalizes a work-center reference.
     *
     * @throws IllegalArgumentException if code or name is invalid
     * @throws NullPointerException if a required value is null
     */
    public WorkCenterRequest {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(name, "name");
        code = code.trim().toUpperCase(Locale.ROOT);
        name = name.trim();
        if (!code.matches("[A-Z0-9][A-Z0-9._-]{0,39}") || name.isEmpty() || name.length() > 120
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Work-center code and name are invalid");
        }
    }
}