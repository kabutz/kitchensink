// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Complete immutable revision content and stable retry key for BOM creation.
 *
 * @param requestKey entity-local idempotency key
 * @param parentSkuId Catalog parent SKU identifier
 * @param revisionCode entity-local revision label for this parent SKU
 * @param effectiveFrom inclusive start date
 * @param effectiveThrough inclusive end date, or null when open-ended
 * @param components component lines expressed in each component SKU's Catalog base unit
 */
public record BomRevisionRequest(String requestKey, long parentSkuId, String revisionCode,
                                 LocalDate effectiveFrom, LocalDate effectiveThrough,
                                 List<BomComponent> components) {
    private static final int MAX_DECIMAL_PRECISION = 120;
    private static final int MAX_ABS_SCALE = 120;

    /** Validates and normalizes a complete revision snapshot. */
    public BomRevisionRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(revisionCode, "revisionCode");
        Objects.requireNonNull(effectiveFrom, "effectiveFrom");
        Objects.requireNonNull(components, "components");
        requestKey = requestKey.trim();
        revisionCode = revisionCode.trim().toUpperCase(Locale.ROOT);
        if (!requestKey.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,79}") || parentSkuId < 1
                || !revisionCode.matches("[A-Z0-9][A-Z0-9._-]{0,39}")
                || (effectiveThrough != null && effectiveThrough.isBefore(effectiveFrom))) {
            throw new IllegalArgumentException("BOM request identity, revision code or effective dates are invalid");
        }
        List<BomComponent> ordered = new ArrayList<>(components);
        ordered.sort(java.util.Comparator.comparingInt(BomComponent::lineNumber));
        Set<Integer> lineNumbers = new HashSet<>();
        for (BomComponent component : ordered) {
            Objects.requireNonNull(component, "component");
            if (!lineNumbers.add(component.lineNumber())) {
                throw new IllegalArgumentException("BOM component line numbers must be unique");
            }
            requirePersistableDecimal(component.quantityPer());
            requirePersistableDecimal(component.expectedScrapFraction());
        }
        if (ordered.isEmpty()) {
            throw new IllegalArgumentException("A BOM revision must contain at least one component");
        }
        components = List.copyOf(ordered);
    }

    private static void requirePersistableDecimal(BigDecimal value) {
        if (value.precision() > MAX_DECIMAL_PRECISION || Math.abs((long) value.scale()) > MAX_ABS_SCALE) {
            throw new IllegalArgumentException("Persisted BOM quantities support at most 120 digits and scale 120");
        }
    }
}
