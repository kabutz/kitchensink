// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Immutable classification snapshot captured when a Service ticket is opened.
 *
 * @param mappingStatus whether the issue code was explicitly classified
 * @param mappingRevision entity-local mapping revision, or {@code null} when unresolved
 * @param requirements ordered immutable skill requirements, empty for an explicit no-skill or unresolved result
 */
public record ServiceTicketSkillSnapshot(MappingStatus mappingStatus, String mappingRevision,
                                         List<ServiceTicketSkillRequirement> requirements) {
    private static final int MAX_REQUIREMENTS = 20;

    /** Copies, orders and validates the snapshot without exposing mutable caller state. */
    public ServiceTicketSkillSnapshot {
        Objects.requireNonNull(mappingStatus, "mappingStatus");
        Objects.requireNonNull(requirements, "requirements");
        requirements = requirements.stream().sorted(Comparator.comparing(
                ServiceTicketSkillRequirement::skillReference)).toList();
        if (requirements.size() > MAX_REQUIREMENTS
                || requirements.stream().map(ServiceTicketSkillRequirement::skillReference).distinct().count()
                != requirements.size()) {
            throw new IllegalArgumentException("Service ticket skill snapshot requirements are invalid");
        }
        if (mappingStatus == MappingStatus.UNRESOLVED) {
            if (mappingRevision != null || !requirements.isEmpty()) {
                throw new IllegalArgumentException("An unresolved ticket skill snapshot cannot contain a revision");
            }
        } else if (mappingRevision == null || !mappingRevision.matches("[1-9][0-9]*")) {
            throw new IllegalArgumentException("A resolved ticket skill snapshot requires a positive revision");
        } else {
            try {
                Long.parseLong(mappingRevision);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Resolved ticket skill snapshot revision exceeds its supported range",
                        exception);
            }
        }
    }

    /** Classification state captured for the ticket. */
    public enum MappingStatus {
        /** The issue code has an explicit mapping, including an explicit empty requirement list. */
        RESOLVED,
        /** No published mapping contains the issue code; booking must not treat it as no-skill. */
        UNRESOLVED
    }
}