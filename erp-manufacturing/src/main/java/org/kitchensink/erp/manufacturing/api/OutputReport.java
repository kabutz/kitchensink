// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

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
 */
public record OutputReport(long id, long entityId, long workOrderId, int sequenceNumber, String requestKey,
                           String requestFingerprint, LocalDate businessDate, Instant recordedAt, String recordedBy,
                           List<Long> operationAllocationIds, List<OutputReportLine> lines) {
    /** Validates and snapshots one persisted output report. */
    public OutputReport {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(requestFingerprint, "requestFingerprint");
        Objects.requireNonNull(businessDate, "businessDate");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(operationAllocationIds, "operationAllocationIds");
        Objects.requireNonNull(lines, "lines");
        operationAllocationIds = List.copyOf(operationAllocationIds);
        lines = List.copyOf(lines);
        if (id < 1 || entityId < 1 || workOrderId < 1 || sequenceNumber < 1 || requestKey.isBlank()
                || !requestFingerprint.matches("[0-9a-f]{64}") || recordedBy.isBlank()
                || operationAllocationIds.isEmpty() || lines.isEmpty()) {
            throw new IllegalArgumentException("Persisted output report is invalid");
        }
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).lineNumber() != index + 1) {
                throw new IllegalArgumentException("Output-report lines must be contiguous and ordered");
            }
        }
    }
}