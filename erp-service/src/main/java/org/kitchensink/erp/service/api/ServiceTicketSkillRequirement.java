// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;
import java.util.Set;

/** Immutable Service-owned skill requirement copied into a ticket snapshot.
 *
 * @param skillReference stable Workforce-compatible skill code
 * @param minimumIllustrativeLevel closed Service-owned illustrative level token
 */
public record ServiceTicketSkillRequirement(String skillReference, String minimumIllustrativeLevel) {
    private static final Set<String> LEVELS = Set.of("BASIC", "INTERMEDIATE", "ADVANCED");

    /** Trims surrounding whitespace and validates the exact stored reference and level token. */
    public ServiceTicketSkillRequirement {
        Objects.requireNonNull(skillReference, "skillReference");
        Objects.requireNonNull(minimumIllustrativeLevel, "minimumIllustrativeLevel");
        skillReference = skillReference.strip();
        if (!skillReference.matches("[A-Z0-9][A-Z0-9_-]{0,39}")
                || !LEVELS.contains(minimumIllustrativeLevel)) {
            throw new IllegalArgumentException("Service ticket skill requirement is invalid");
        }
    }
}