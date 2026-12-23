// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

/** Complete idempotent request for one immutable partial output report.
 *
 * @param requestKey stable entity-local idempotency key
 * @param businessDate production business date
 * @param lines output lines in the caller's meaningful request order
 * @param operationAllocationIds authoritative Manufacturing labor/overhead allocation identifiers
 * @param residualWipOperationCostShares explicit operation-cost shares retained in residual WIP
 */
public record OutputReportRequest(String requestKey, LocalDate businessDate, List<OutputReportLineRequest> lines,
                                  List<Long> operationAllocationIds,
                                  List<OutputOperationCostShareRequest> residualWipOperationCostShares) {
    private static final Comparator<OutputOperationCostShareRequest> COST_SHARE_ORDER =
            Comparator.comparingLong(OutputOperationCostShareRequest::allocationId);

    /** Validates the request identity and snapshots identifiers and residual shares in canonical order. */
    public OutputReportRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(businessDate, "businessDate");
        Objects.requireNonNull(lines, "lines");
        Objects.requireNonNull(operationAllocationIds, "operationAllocationIds");
        Objects.requireNonNull(residualWipOperationCostShares, "residualWipOperationCostShares");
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
        residualWipOperationCostShares = List.copyOf(residualWipOperationCostShares).stream()
                .sorted(COST_SHARE_ORDER).toList();
        List<Long> residualAllocationIds = new ArrayList<>();
        for (OutputOperationCostShareRequest share : residualWipOperationCostShares) {
            residualAllocationIds.add(share.allocationId());
        }
        if (new TreeSet<>(residualAllocationIds).size() != residualAllocationIds.size()) {
            throw new IllegalArgumentException("An operation allocation can appear only once in residual WIP shares");
        }
    }

    /** Preserves the original request shape for existing callers without accepted-output evidence. */
    public OutputReportRequest(String requestKey, LocalDate businessDate, List<OutputReportLineRequest> lines,
                               List<Long> operationAllocationIds) {
        this(requestKey, businessDate, lines, operationAllocationIds, List.of());
    }
}