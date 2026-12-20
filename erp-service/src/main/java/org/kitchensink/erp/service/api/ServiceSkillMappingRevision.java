// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Immutable full classification mapping published for one legal entity.
 *
 * @param entityId owning legal entity
 * @param revision entity-local positive decimal revision identifier
 * @param entries complete issue-code classification set for this revision
 */
public record ServiceSkillMappingRevision(long entityId, String revision, List<ServiceSkillMappingEntry> entries) {
    /** Copies entries into issue-code order and validates the revision identity. */
    public ServiceSkillMappingRevision {
        Objects.requireNonNull(revision, "revision");
        Objects.requireNonNull(entries, "entries");
        entries = List.copyOf(entries).stream().sorted(Comparator.comparing(ServiceSkillMappingEntry::issueCode))
                .toList();
        if (entityId < 1 || !revision.matches("[1-9][0-9]*")
                || entries.stream().map(ServiceSkillMappingEntry::issueCode).distinct().count() != entries.size()) {
            throw new IllegalArgumentException("Service skill mapping revision is invalid");
        }
        try {
            Long.parseLong(revision);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Service skill mapping revision exceeds its supported range", exception);
        }
    }
}