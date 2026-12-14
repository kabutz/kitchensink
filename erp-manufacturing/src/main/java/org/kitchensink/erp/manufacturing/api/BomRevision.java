// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable, dated BOM revision for one catalog SKU. Effective dates include both endpoints.
 *
 * @param id stable revision identifier
 * @param parentSkuId Catalog identifier of the parent SKU
 * @param revisionCode entity-local revision label
 * @param outputUnitCode Catalog base unit of the parent SKU
 * @param effectiveFrom first date on which the revision applies
 * @param effectiveThrough last applicable date, or null when open-ended
 * @param components immutable component lines in line-number order
 */
public record BomRevision(long id, long parentSkuId, String revisionCode, String outputUnitCode,
                          LocalDate effectiveFrom, LocalDate effectiveThrough, List<BomComponent> components) {
    /**
     * Creates a revision snapshot; a null {@code effectiveThrough} means no scheduled end date.
     *
     * @throws IllegalArgumentException if identifiers, dates, code or component lines are invalid
     * @throws NullPointerException if a required value is null
     */
    public BomRevision {
        Objects.requireNonNull(revisionCode, "revisionCode");
        Objects.requireNonNull(outputUnitCode, "outputUnitCode");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(components, "components");
        revisionCode = revisionCode.trim();
        if (id < 1 || parentSkuId < 1 || revisionCode.isEmpty()
                || (effectiveThrough != null && effectiveThrough.isBefore(effectiveFrom))) {
            throw new IllegalArgumentException("BOM revision identity or effective dates are invalid");
        }
        outputUnitCode = BomComponent.normalizeUnitCode(outputUnitCode);
        List<BomComponent> ordered = new ArrayList<>(components);
        ordered.sort(Comparator.comparingInt(BomComponent::lineNumber));
        Set<Integer> lineNumbers = new HashSet<>();
        for (BomComponent component : ordered) {
            if (!lineNumbers.add(component.lineNumber())) {
                throw new IllegalArgumentException("BOM revision line numbers must be unique");
            }
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("A BOM revision must contain at least one component");
        }
        components = List.copyOf(ordered);
    }
}