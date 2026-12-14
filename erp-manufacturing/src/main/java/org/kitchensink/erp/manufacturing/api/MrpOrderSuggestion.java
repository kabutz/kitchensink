// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Non-persisted planned-order preview resulting from one dated net shortage.
 *
 * @param skuId Catalog identifier of the planned SKU
 * @param unitCode Catalog base unit
 * @param sourcingMethod policy classification; no order is created
 * @param quantity positive lot-sized suggested quantity
 * @param shortageBeforeOrder positive shortage before applying the suggestion
 * @param needOn date on which the supply must be available
 * @param releaseOn requested release date after calendar-day lead time
 * @param expedite true when release date is before the planning date
 * @param sourceReferences sorted demand source lines that caused this suggestion
 */
public record MrpOrderSuggestion(long skuId, String unitCode, MrpSourcingMethod sourcingMethod,
                                 BigDecimal quantity, BigDecimal shortageBeforeOrder, LocalDate needOn,
                                 LocalDate releaseOn, boolean expedite, List<String> sourceReferences) {
    /** Creates an immutable, positive suggestion and sorted source-reference snapshot. */
    public MrpOrderSuggestion {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(sourcingMethod, "sourcingMethod");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(shortageBeforeOrder, "shortageBeforeOrder");
        Objects.requireNonNull(needOn, "needOn");
        Objects.requireNonNull(releaseOn, "releaseOn");
        Objects.requireNonNull(sourceReferences, "sourceReferences");
        if (skuId < 1 || quantity.signum() <= 0 || shortageBeforeOrder.signum() <= 0) {
            throw new IllegalArgumentException("MRP suggestion identity, quantity and shortage must be positive");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        sourceReferences = sourceReferences.stream().map(String::trim).sorted().toList();
        if (sourceReferences.stream().anyMatch(String::isEmpty)) {
            throw new IllegalArgumentException("MRP suggestion source references must not be blank");
        }
    }
}