// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Netting result and preview suggestions for one SKU.
 *
 * @param skuId Catalog identifier of the planned SKU
 * @param unitCode Catalog base unit
 * @param openingAvailable usable supply available on or before the planning date
 * @param confirmedHorizonSupply confirmed supply arriving after the planning date
 * @param grossDemand total gross demand in the horizon
 * @param projectedEnding ending balance after all preview suggestions
 * @param suggestions immutable suggestions in need-date order
 */
public record MrpSkuPlan(long skuId, String unitCode, BigDecimal openingAvailable,
                         BigDecimal confirmedHorizonSupply, BigDecimal grossDemand,
                         BigDecimal projectedEnding, List<MrpOrderSuggestion> suggestions) {
    /** Creates a non-negative, immutable result snapshot with suggestions in need-date order. */
    public MrpSkuPlan {
        Objects.requireNonNull(unitCode, "unitCode");
        Objects.requireNonNull(openingAvailable, "openingAvailable");
        Objects.requireNonNull(confirmedHorizonSupply, "confirmedHorizonSupply");
        Objects.requireNonNull(grossDemand, "grossDemand");
        Objects.requireNonNull(projectedEnding, "projectedEnding");
        Objects.requireNonNull(suggestions, "suggestions");
        if (skuId < 1 || openingAvailable.signum() < 0 || confirmedHorizonSupply.signum() < 0
                || grossDemand.signum() < 0 || projectedEnding.signum() < 0) {
            throw new IllegalArgumentException("MRP plan identity and balances must be non-negative");
        }
        unitCode = BomComponent.normalizeUnitCode(unitCode);
        List<MrpOrderSuggestion> ordered = new ArrayList<>(suggestions);
        ordered.sort(Comparator.comparing(MrpOrderSuggestion::needOn));
        if (ordered.stream().anyMatch(suggestion -> suggestion.skuId() != skuId)) {
            throw new IllegalArgumentException("MRP suggestions must belong to their SKU plan");
        }
        suggestions = List.copyOf(ordered);
    }
}