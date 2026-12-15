// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Explicit technician ID, skill codes and booking snapshots for one dispatch preview.
 *
 * @param technicianId caller-resolved technician identity
 * @param skillCodes uppercase skill codes evidenced by the caller
 * @param bookings existing half-open bookings evidenced by the caller
 */
public record ServiceTechnicianSnapshot(long technicianId, Set<String> skillCodes,
                                        List<ServiceTechnicianBooking> bookings) {
    private static final Pattern SKILL_CODE = Pattern.compile("[A-Z][A-Z0-9_-]{0,39}");

    /** Validates and defensively copies immutable skill and booking snapshots. */
    public ServiceTechnicianSnapshot {
        Objects.requireNonNull(skillCodes, "skillCodes");
        Objects.requireNonNull(bookings, "bookings");
        if (technicianId < 1 || skillCodes.size() > 100 || bookings.size() > 2_000) {
            throw new IllegalArgumentException("Technician snapshot is invalid or outside its supported bounds");
        }
        skillCodes = immutableSkillCodes(skillCodes);
        ArrayList<ServiceTechnicianBooking> copiedBookings = new ArrayList<>();
        TreeSet<String> bookingReferences = new TreeSet<>();
        for (ServiceTechnicianBooking booking : bookings) {
            Objects.requireNonNull(booking, "booking");
            if (!bookingReferences.add(booking.reference())) {
                throw new IllegalArgumentException("Technician booking references must be unique");
            }
            copiedBookings.add(booking);
        }
        bookings = List.copyOf(copiedBookings);
    }

    static Set<String> immutableSkillCodes(Set<String> values) {
        TreeSet<String> normalized = new TreeSet<>();
        for (String value : values) {
            Objects.requireNonNull(value, "skillCode");
            String code = value.strip();
            if (!SKILL_CODE.matcher(code).matches() || !normalized.add(code)) {
                throw new IllegalArgumentException("Skill codes must be unique uppercase business codes");
            }
        }
        return Collections.unmodifiableSet(normalized);
    }
}