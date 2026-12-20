// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Complete Service classification for one normalized ticket issue code.
 *
 * @param issueCode normalized Service ticket issue code
 * @param requirements ordered requirements; an empty list explicitly means no skills are required
 */
public record ServiceSkillMappingEntry(String issueCode, List<ServiceTicketSkillRequirement> requirements) {
    private static final int MAX_REQUIREMENTS = 20;

    /** Normalizes the issue code and copies a unique, sorted requirement list. */
    public ServiceSkillMappingEntry {
        Objects.requireNonNull(issueCode, "issueCode");
        Objects.requireNonNull(requirements, "requirements");
        issueCode = issueCode.strip().toUpperCase(Locale.ROOT);
        requirements = List.copyOf(requirements).stream().sorted(Comparator.comparing(
                ServiceTicketSkillRequirement::skillReference)).toList();
        if (!issueCode.matches("[A-Z0-9][A-Z0-9._-]{0,39}")
                || requirements.size() > MAX_REQUIREMENTS
                || requirements.stream().map(ServiceTicketSkillRequirement::skillReference).distinct().count()
                != requirements.size()) {
            throw new IllegalArgumentException("Service skill mapping entry is invalid");
        }
    }
}