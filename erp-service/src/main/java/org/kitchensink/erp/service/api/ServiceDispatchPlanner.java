// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.Objects;

/** Deterministic, non-persisting skill and booking-overlap eligibility calculation. */
public final class ServiceDispatchPlanner {
    /** Creates the stateless dispatch preview rule. */
    public ServiceDispatchPlanner() {}

    /**
     * Selects the lowest-ID technician with all required skills and no overlapping booking.
     * Intervals are half-open: a booking ending at the proposed start or beginning at its end is available.
     * This preview does not load or verify an authoritative roster, persist an assignment, or reserve time.
     *
     * @param request ticket interval, required skills and explicit caller-built roster snapshots
     * @return deterministic eligibility result; null technician ID means no candidate is eligible
     * @throws NullPointerException if request is null
     */
    public ServiceDispatchPreview preview(ServiceDispatchRequest request) {
        Objects.requireNonNull(request, "request");
        boolean hasSkilledTechnician = false;
        for (ServiceTechnicianSnapshot technician : request.technicians()) {
            if (!technician.skillCodes().containsAll(request.requiredSkillCodes())) {
                continue;
            }
            hasSkilledTechnician = true;
            boolean overlaps = technician.bookings().stream().anyMatch(booking ->
                    booking.startsAt().isBefore(request.endsAt())
                            && request.startsAt().isBefore(booking.endsAt()));
            if (!overlaps) {
                return new ServiceDispatchPreview(request.ticketId(), request.startsAt(), request.endsAt(),
                        ServiceDispatchStatus.ASSIGNABLE, technician.technicianId());
            }
        }
        ServiceDispatchStatus status = hasSkilledTechnician
                ? ServiceDispatchStatus.NO_AVAILABLE_TECHNICIAN : ServiceDispatchStatus.NO_SKILLED_TECHNICIAN;
        return new ServiceDispatchPreview(request.ticketId(), request.startsAt(), request.endsAt(), status, null);
    }
}