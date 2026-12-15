// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Persisted immutable effective-dated route for one Catalog SKU.
 *
 * @param id persisted routing revision identifier
 * @param skuId Catalog SKU identifier
 * @param outputUnitCode Catalog base unit of the routed SKU
 * @param revisionCode normalized revision label
 * @param effectiveFrom inclusive start date
 * @param effectiveThrough inclusive end date, or null when open-ended
 * @param operations immutable ordered operation snapshots
 */
public record RoutingRevision(long id, long skuId, String outputUnitCode, String revisionCode,
                              LocalDate effectiveFrom, LocalDate effectiveThrough,
                              List<RoutingOperation> operations) {
    /** Creates a valid immutable routing revision snapshot. */
    public RoutingRevision {
        Objects.requireNonNull(outputUnitCode, "outputUnitCode");
        Objects.requireNonNull(revisionCode, "revisionCode");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(operations, "operations");
        outputUnitCode = BomComponent.normalizeUnitCode(outputUnitCode);
        revisionCode = revisionCode.trim().toUpperCase(Locale.ROOT);
        if (id < 1 || skuId < 1 || !revisionCode.matches("[A-Z0-9][A-Z0-9._-]{0,39}")
                || (effectiveThrough != null && effectiveThrough.isBefore(effectiveFrom))) {
            throw new IllegalArgumentException("Routing revision identity or effective dates are invalid");
        }
        List<RoutingOperation> ordered = new ArrayList<>(operations);
        ordered.sort(java.util.Comparator.comparingInt(RoutingOperation::sequence));
        Set<Integer> sequences = new HashSet<>();
        for (RoutingOperation operation : ordered) {
            Objects.requireNonNull(operation, "operation");
            if (!sequences.add(operation.sequence())) {
                throw new IllegalArgumentException("Routing operation sequences must be unique");
            }
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("Routing revision must contain at least one operation");
        }
        operations = List.copyOf(ordered);
    }

    /**
     * Creates the immutable route snapshot consumed by the deterministic scheduler.
     * @return the selected route without persistence metadata
     */
    public RoutingSnapshot snapshot() {
        return new RoutingSnapshot(skuId, outputUnitCode, revisionCode, operations);
    }
}