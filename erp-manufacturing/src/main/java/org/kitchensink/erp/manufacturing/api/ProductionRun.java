// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Persisted entity-scoped component-issue run and immutable Inventory genealogy.
 *
 * @param id stable production-run identifier
 * @param entityId owning legal entity
 * @param workOrderId persisted work-order identifier
 * @param sequenceNumber one-based sequence within the work order
 * @param requestKey entity-scoped idempotency key
 * @param issueDate Inventory movement business date
 * @param recordedAt UTC persistence instant
 * @param recordedBy stable local persona identifier
 * @param lines immutable verified movement-line snapshots
 */
public record ProductionRun(long id, long entityId, long workOrderId, int sequenceNumber, String requestKey,
                            LocalDate issueDate, Instant recordedAt, String recordedBy,
                            List<ProductionRunLine> lines) {
    /** Defensively copies ordered lines and validates persistent run identity. */
    public ProductionRun {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(issueDate, "issueDate");
        Objects.requireNonNull(recordedAt, "recordedAt");
        Objects.requireNonNull(recordedBy, "recordedBy");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines).stream().sorted(Comparator.comparingInt(ProductionRunLine::lineNumber)).toList();
        if (id < 1 || entityId < 1 || workOrderId < 1 || sequenceNumber < 1
                || !requestKey.matches("[A-Z0-9][A-Z0-9-]{0,11}")
                || recordedBy.isBlank() || recordedBy.length() > 80 || lines.isEmpty()) {
            throw new IllegalArgumentException("Production run identity is invalid");
        }
        Set<String> movementLines = new HashSet<>();
        for (int index = 0; index < lines.size(); index++) {
            ProductionRunLine line = lines.get(index);
            String movementLine = line.movementId() + "-" + line.movementLineNumber();
            if (line.lineNumber() != index + 1 || !movementLines.add(movementLine)) {
                throw new IllegalArgumentException("Production run lines must be ordered and uniquely linked");
            }
        }
    }
}