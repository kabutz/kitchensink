// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable entity-scoped partial production-output report and its genealogy links.
 *
 * @param id generated report identity
 * @param entityId owning legal entity
 * @param workOrderId owning work order
 * @param sequenceNumber one-based sequence within the work order
 * @param requestKey stable entity-local idempotency key
 * @param requestFingerprint SHA-256 fingerprint of canonical caller payload
 * @param businessDate production business date
 * @param recordedAt UTC time at which the report was accepted
 * @param recordedBy actor that created the report
 * @param operationAllocationIds explicit Manufacturing cost-allocation evidence IDs
 * @param lines immutable output lines in original request order
 * @param residualWipOperationCostShares exact operation-cost shares retained in residual WIP
 */
public record OutputReport(long id, long entityId, long workOrderId, int sequenceNumber, String requestKey,
                           String requestFingerprint, LocalDate businessDate, Instant recordedAt, String recordedBy,
                           List<Long> operationAllocationIds, List<OutputReportLine> lines,
                           List<OutputOperationCostShare> residualWipOperationCostShares) {
    /** Validates and snapshots one persisted output report. */
    public OutputReport {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(requestFingerprint, "requestFingerprint");
        Objects.requireNonNull(businessDate, "businessDate");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(operationAllocationIds, "operationAllocationIds");
        Objects.requireNonNull(lines, "lines");
        Objects.requireNonNull(residualWipOperationCostShares, "residualWipOperationCostShares");
        operationAllocationIds = List.copyOf(operationAllocationIds);
        lines = List.copyOf(lines);
        residualWipOperationCostShares = List.copyOf(residualWipOperationCostShares);
        if (id < 1 || entityId < 1 || workOrderId < 1 || sequenceNumber < 1 || requestKey.isBlank()
                || !requestFingerprint.matches("[0-9a-f]{64}") || recordedBy.isBlank()
                || operationAllocationIds.isEmpty() || lines.isEmpty()) {
            throw new IllegalArgumentException("Persisted output report is invalid");
        }
        Set<Long> operationIds = new HashSet<>(operationAllocationIds);
        if (operationIds.size() != operationAllocationIds.size()) {
            throw new IllegalArgumentException("Persisted operation-allocation IDs must be unique");
        }
        Set<Long> sharedOperationIds = new HashSet<>();
        for (OutputReportLine line : lines) {
            for (OutputOperationCostShare share : line.operationCostShares()) {
                if (!operationIds.contains(share.allocationId())) {
                    throw new IllegalArgumentException("Output-line share references an unlinked operation allocation");
                }
                sharedOperationIds.add(share.allocationId());
            }
        }
        Set<Long> residualOperationIds = new HashSet<>();
        for (OutputOperationCostShare share : residualWipOperationCostShares) {
            if (!operationIds.contains(share.allocationId()) || !residualOperationIds.add(share.allocationId())) {
                throw new IllegalArgumentException("Residual WIP share references an invalid operation allocation");
            }
            sharedOperationIds.add(share.allocationId());
        }
        if (!sharedOperationIds.isEmpty() && !sharedOperationIds.equals(operationIds)) {
            throw new IllegalArgumentException("Persisted operation-cost shares omit a linked allocation");
        }
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).lineNumber() != index + 1) {
                throw new IllegalArgumentException("Output-report lines must be contiguous and ordered");
            }
        }
    }

    /** Preserves the original immutable report shape for existing callers and stored rows. */
    public OutputReport(long id, long entityId, long workOrderId, int sequenceNumber, String requestKey,
                        String requestFingerprint, LocalDate businessDate, Instant recordedAt, String recordedBy,
                        List<Long> operationAllocationIds, List<OutputReportLine> lines) {
        this(id, entityId, workOrderId, sequenceNumber, requestKey, requestFingerprint, businessDate, recordedAt,
                recordedBy, operationAllocationIds, lines, List.of());
    }
}