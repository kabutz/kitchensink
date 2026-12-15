// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable selected routing revision for one Catalog SKU.
 *
 * @param skuId Catalog identifier of the routed SKU
 * @param outputUnitCode Catalog base unit of the routed SKU
 * @param revisionCode selected routing revision label
 * @param operations immutable ordered operations
 */
public record RoutingSnapshot(long skuId, String outputUnitCode, String revisionCode,
                              List<RoutingOperation> operations) {
    /**
     * Creates a non-empty routing snapshot with unique, sequence-sorted operations.
     *
     * @param skuId Catalog identifier of the routed SKU
     * @param outputUnitCode Catalog base unit of the routed SKU
     * @param revisionCode selected routing revision label
     * @param operations immutable ordered operations
     * @throws IllegalArgumentException if identity, revision or operations are invalid
     * @throws NullPointerException if a required value is null
     */
    public RoutingSnapshot {
        Objects.requireNonNull(outputUnitCode, "outputUnitCode");
        Objects.requireNonNull(revisionCode, "revisionCode");
        Objects.requireNonNull(operations, "operations");
        if (skuId < 1) {
            throw new IllegalArgumentException("Routing SKU must be positive");
        }
        outputUnitCode = BomComponent.normalizeUnitCode(outputUnitCode);
        revisionCode = revisionCode.trim();
        if (revisionCode.isEmpty()) {
            throw new IllegalArgumentException("Routing revision code must not be blank");
        }
        List<RoutingOperation> ordered = new ArrayList<>(operations);
        ordered.sort(Comparator.comparingInt(RoutingOperation::sequence));
        Set<Integer> sequences = new HashSet<>();
        for (RoutingOperation operation : ordered) {
            if (!sequences.add(operation.sequence())) {
                throw new IllegalArgumentException("Routing operation sequences must be unique");
            }
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("Routing snapshot must contain at least one operation");
        }
        operations = List.copyOf(ordered);
    }
}