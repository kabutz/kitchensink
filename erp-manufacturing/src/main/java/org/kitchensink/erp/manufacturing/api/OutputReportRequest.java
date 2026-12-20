// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/** Complete idempotent request for one immutable partial output report.
 *
 * @param requestKey stable entity-local idempotency key
 * @param businessDate production business date
 * @param lines output lines in the caller's meaningful request order
 * @param operationAllocationIds authoritative Manufacturing labor/overhead allocation identifiers
 */
public record OutputReportRequest(String requestKey, LocalDate businessDate, List<OutputReportLineRequest> lines,
                                  List<Long> operationAllocationIds) {
    /** Validates the request identity and snapshots operation identifiers in canonical order. */
    public OutputReportRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(businessDate, "businessDate");
        Objects.requireNonNull(lines, "lines");
        Objects.requireNonNull(operationAllocationIds, "operationAllocationIds");
        lines = List.copyOf(lines);
        List<Long> requestedIds = new ArrayList<>(operationAllocationIds);
        if (requestedIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Operation allocation identifiers must be positive and distinct");
        }
        TreeSet<Long> sortedIds = new TreeSet<>(requestedIds);
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || lines.isEmpty()
                || requestedIds.isEmpty() || sortedIds.size() != requestedIds.size()
                || sortedIds.first() < 1) {
            throw new IllegalArgumentException("Output-report request is invalid");
        }
        operationAllocationIds = List.copyOf(sortedIds);
    }
}