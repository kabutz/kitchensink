// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Complete capacity-preview outcome for one draft work order.
 *
 * @param workOrderReference stable work-order reference
 * @param skuId Catalog identifier of the planned SKU
 * @param dueDate requested completion date
 * @param scheduled true only when every route operation fits
 * @param operations complete allocations, empty when unscheduled
 * @param conflicts capacity conflicts, empty when scheduled
 */
public record WorkOrderSchedule(String workOrderReference, long skuId, LocalDate dueDate, boolean scheduled,
                                List<OperationAllocation> operations, List<CapacityConflict> conflicts) {
    /** Creates either a fully scheduled order or an unscheduled order with conflicts and no retained allocations. */
    public WorkOrderSchedule {
        Objects.requireNonNull(workOrderReference, "workOrderReference");
        Objects.requireNonNull(dueDate, "dueDate");
        Objects.requireNonNull(operations, "operations");
        Objects.requireNonNull(conflicts, "conflicts");
        workOrderReference = workOrderReference.trim();
        if (workOrderReference.isEmpty() || skuId < 1) {
            throw new IllegalArgumentException("Work-order schedule identity and reference are invalid");
        }
        operations = List.copyOf(operations);
        conflicts = List.copyOf(conflicts);
        Set<Integer> sequences = new HashSet<>();
        for (OperationAllocation operation : operations) {
            if (!sequences.add(operation.sequence())) {
                throw new IllegalArgumentException("Scheduled routing operation sequences must be unique");
            }
        }
        if ((scheduled && (operations.isEmpty() || !conflicts.isEmpty()))
                || (!scheduled && (!operations.isEmpty() || conflicts.isEmpty()))) {
            throw new IllegalArgumentException("A schedule must be complete or contain conflicts without allocations");
        }
    }
}