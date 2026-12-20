// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Entity-scoped Inventory movement header and line evidence exposed without an Inventory module dependency.
 *
 * @param id Inventory movement identifier
 * @param entityId owning legal entity
 * @param reference immutable Inventory movement reference
 * @param sourceType Inventory source type
 * @param sourceReference Inventory source reference
 * @param movementDate Inventory posting date
 * @param status immutable Inventory movement status
 * @param description immutable Inventory description
 * @param lines immutable movement-line evidence in line-number order
 */
public record ProductionIssueSnapshot(long id, long entityId, String reference, String sourceType,
                                      String sourceReference, LocalDate movementDate, String status,
                                      String description, List<ProductionIssueLineSnapshot> lines) {
    /** Defensively copies and orders lines while validating the movement identity. */
    public ProductionIssueSnapshot {
        Objects.requireNonNull(reference, "reference");
        Objects.requireNonNull(sourceType, "sourceType");
        Objects.requireNonNull(sourceReference, "sourceReference");
        Objects.requireNonNull(movementDate, "movementDate");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(lines, "lines");
        lines = List.copyOf(lines).stream().sorted(Comparator.comparingInt(ProductionIssueLineSnapshot::lineNumber))
                .toList();
        if (id < 1 || entityId < 1 || reference.isBlank() || reference.length() > 40
                || sourceType.isBlank() || sourceType.length() > 24 || sourceReference.isBlank()
                || sourceReference.length() > 80 || status.isBlank() || status.length() > 10
                || description.isBlank() || description.length() > 240 || lines.isEmpty()) {
            throw new IllegalArgumentException("Production issue movement evidence is invalid");
        }
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).lineNumber() != index + 1) {
                throw new IllegalArgumentException("Production issue movement lines must be contiguous and ordered");
            }
        }
    }
}