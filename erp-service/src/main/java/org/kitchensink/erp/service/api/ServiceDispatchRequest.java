// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Explicit request and caller-supplied roster snapshot for a technician eligibility preview.
 *
 * @param ticketId entity-scoped Service ticket identifier
 * @param startsAt inclusive proposed work start instant
 * @param endsAt exclusive proposed work end instant
 * @param requiredSkillCodes every required uppercase skill code
 * @param technicians caller-supplied technician and booking snapshots
 */
public record ServiceDispatchRequest(long ticketId, Instant startsAt, Instant endsAt,
                                     Set<String> requiredSkillCodes,
                                     List<ServiceTechnicianSnapshot> technicians) {
    /** Copies snapshots in technician-ID order and rejects ambiguous technician identities. */
    public ServiceDispatchRequest {
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(endsAt, "endsAt");
        Objects.requireNonNull(requiredSkillCodes, "requiredSkillCodes");
        Objects.requireNonNull(technicians, "technicians");
        if (ticketId < 1 || !startsAt.isBefore(endsAt) || requiredSkillCodes.isEmpty()
                || requiredSkillCodes.size() > 100 || technicians.size() > 500) {
            throw new IllegalArgumentException("Dispatch request is invalid or outside its supported bounds");
        }
        requiredSkillCodes = ServiceTechnicianSnapshot.immutableSkillCodes(requiredSkillCodes);
        ArrayList<ServiceTechnicianSnapshot> ordered = new ArrayList<>(technicians);
        for (ServiceTechnicianSnapshot technician : ordered) {
            Objects.requireNonNull(technician, "technician");
        }
        ordered.sort(Comparator.comparingLong(ServiceTechnicianSnapshot::technicianId));
        Set<Long> technicianIds = new HashSet<>();
        for (ServiceTechnicianSnapshot technician : ordered) {
            if (!technicianIds.add(technician.technicianId())) {
                throw new IllegalArgumentException("Technician IDs must be unique in a dispatch snapshot");
            }
        }
        technicians = List.copyOf(ordered);
    }
}