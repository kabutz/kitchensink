// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable date-level capacity allocation for one complete routing operation.
 *
 * @param sequence routing operation sequence
 * @param workCenterId opaque work-center identifier
 * @param requiredMinutes exact setup-plus-run minutes
 * @param startOn earliest allocated date
 * @param finishOn latest allocated date
 * @param dailyAllocations sorted daily minutes that sum to the requirement
 */
public record OperationAllocation(int sequence, long workCenterId, BigDecimal requiredMinutes,
                                  LocalDate startOn, LocalDate finishOn,
                                  List<DailyCapacityAllocation> dailyAllocations) {
    /** Creates a complete allocation whose daily minutes exactly equal its requirement. */
    public OperationAllocation {
        Objects.requireNonNull(requiredMinutes, "requiredMinutes");
        Objects.requireNonNull(startOn, "startOn");
        Objects.requireNonNull(finishOn, "finishOn");
        Objects.requireNonNull(dailyAllocations, "dailyAllocations");
        if (sequence < 1 || workCenterId < 1 || requiredMinutes.signum() <= 0) {
            throw new IllegalArgumentException("Operation allocation identity and required minutes must be positive");
        }
        List<DailyCapacityAllocation> ordered = new ArrayList<>(dailyAllocations);
        ordered.sort(Comparator.comparing(DailyCapacityAllocation::operatingDate));
        if (ordered.isEmpty() || finishOn.isBefore(startOn)
                || !ordered.getFirst().operatingDate().equals(startOn)
                || !ordered.getLast().operatingDate().equals(finishOn)) {
            throw new IllegalArgumentException("Operation allocation dates must match its daily allocations");
        }
        Set<LocalDate> dates = new HashSet<>();
        for (DailyCapacityAllocation allocation : ordered) {
            if (!dates.add(allocation.operatingDate())) {
                throw new IllegalArgumentException("Operation allocations must have unique dates");
            }
        }
        BigDecimal total = ordered.stream().map(DailyCapacityAllocation::minutes).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total.compareTo(requiredMinutes) != 0) {
            throw new IllegalArgumentException("Daily allocations must exactly equal required minutes");
        }
        dailyAllocations = List.copyOf(ordered);
    }
}