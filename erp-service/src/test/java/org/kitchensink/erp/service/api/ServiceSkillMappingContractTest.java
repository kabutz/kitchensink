// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Verifies immutable public boundaries for Service skill mappings and ticket snapshots. */
class ServiceSkillMappingContractTest {
    /** Confirms code normalization, reference trimming, ordering and defensive copies. */
    @Test
    void normalizesAndOrdersMappingValues() {
        List<ServiceTicketSkillRequirement> requirements = new ArrayList<>(List.of(
                requirement("  WELD-TIG  ", "ADVANCED"), requirement("A", "BASIC")));
        ServiceSkillMappingEntry entry = new ServiceSkillMappingEntry(" mechanical_failure ", requirements);
        requirements.clear();

        assertEquals("MECHANICAL_FAILURE", entry.issueCode());
        assertEquals(List.of(requirement("A", "BASIC"), requirement("WELD-TIG", "ADVANCED")),
                entry.requirements());
        assertThrows(UnsupportedOperationException.class,
                () -> entry.requirements().add(requirement("MOTOR", "BASIC")));

        ServiceSkillMappingRevision revision = new ServiceSkillMappingRevision(17, "2",
                List.of(entry, new ServiceSkillMappingEntry("LEAK", List.of())));
        assertEquals(List.of("LEAK", "MECHANICAL_FAILURE"),
                revision.entries().stream().map(ServiceSkillMappingEntry::issueCode).toList());
        assertThrows(UnsupportedOperationException.class,
                () -> revision.entries().add(new ServiceSkillMappingEntry("OTHER", List.of())));
    }

    /** Confirms supported skill references and the exact closed illustrative-level vocabulary. */
    @Test
    void acceptsReferenceBoundariesAndRejectsInvalidReferencesOrLevels() {
        assertEquals("A", requirement("A", "BASIC").skillReference());
        assertEquals("WELD-TIG", requirement("WELD-TIG", "INTERMEDIATE").skillReference());
        assertEquals("ELEC_HV", requirement("ELEC_HV", "ADVANCED").skillReference());
        assertEquals("X".repeat(40), requirement("X".repeat(40), "BASIC").skillReference());
        assertEquals("WELD-TIG", requirement(" WELD-TIG ", "BASIC").skillReference());

        for (String invalid : List.of("", "WELD.TIG", "weld-tig", "-WELD", "_WELD", "X".repeat(41))) {
            assertThrows(IllegalArgumentException.class, () -> requirement(invalid, "BASIC"));
        }
        for (String invalid : List.of("basic", "EXPERT", " BASIC")) {
            assertThrows(IllegalArgumentException.class, () -> requirement("WELD-TIG", invalid));
        }
    }

    /** Confirms duplicate mapping codes/references and over-limit requirement lists are rejected. */
    @Test
    void rejectsDuplicateEntriesAndOverLimitRequirements() {
        ServiceSkillMappingEntry leak = new ServiceSkillMappingEntry("LEAK", List.of());
        assertThrows(IllegalArgumentException.class, () -> new ServiceSkillMappingRevision(17, "1",
                List.of(leak, new ServiceSkillMappingEntry(" leak ", List.of()))));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSkillMappingEntry("LEAK",
                List.of(requirement("WELD-TIG", "BASIC"), requirement("WELD-TIG", "ADVANCED"))));
        List<ServiceTicketSkillRequirement> tooMany = java.util.stream.IntStream.range(0, 21)
                .mapToObj(index -> requirement("SKILL-" + index, "BASIC")).toList();
        assertThrows(IllegalArgumentException.class, () -> new ServiceSkillMappingEntry("LEAK", tooMany));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSkillMappingRevision(0, "1", List.of(leak)));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSkillMappingRevision(17, "01", List.of(leak)));
    }

    /** Preserves the distinction between an explicit no-skill mapping and unresolved classification. */
    @Test
    void distinguishesResolvedEmptySnapshotFromUnresolvedSnapshot() {
        ServiceTicketSkillSnapshot resolved = new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.RESOLVED, "3", List.of());
        ServiceTicketSkillSnapshot unresolved = new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, null, List.of());

        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.RESOLVED, resolved.mappingStatus());
        assertEquals("3", resolved.mappingRevision());
        assertEquals(ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, unresolved.mappingStatus());
        assertNull(unresolved.mappingRevision());
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, "3", List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.RESOLVED, null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.RESOLVED, "9223372036854775808", List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ServiceTicketSkillSnapshot(
                ServiceTicketSkillSnapshot.MappingStatus.UNRESOLVED, null, List.of(requirement("WELD-TIG", "BASIC"))));
    }

    /** Creates one validated public skill requirement. */
    private static ServiceTicketSkillRequirement requirement(String reference, String level) {
        return new ServiceTicketSkillRequirement(reference, level);
    }
}