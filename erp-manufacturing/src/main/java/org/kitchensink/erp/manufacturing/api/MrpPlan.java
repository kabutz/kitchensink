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

/** Immutable MRP preview for an inclusive planning horizon, ordered by Catalog SKU ID.
 *
 * @param asOf inclusive planning start date
 * @param through inclusive planning end date
 * @param skuPlans sorted results for SKUs referenced by demand or supply
 */
public record MrpPlan(LocalDate asOf, LocalDate through, List<MrpSkuPlan> skuPlans) {
    /** Creates a sorted, immutable MRP result. */
    public MrpPlan {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(through, "through");
        Objects.requireNonNull(skuPlans, "skuPlans");
        if (through.isBefore(asOf)) {
            throw new IllegalArgumentException("MRP horizon end must be on or after its start");
        }
        List<MrpSkuPlan> ordered = new ArrayList<>(skuPlans);
        ordered.sort(Comparator.comparingLong(MrpSkuPlan::skuId));
        Set<Long> skuIds = new HashSet<>();
        for (MrpSkuPlan plan : ordered) {
            if (!skuIds.add(plan.skuId())) {
                throw new IllegalArgumentException("MRP SKU plans must have unique SKU identifiers");
            }
        }
        skuPlans = List.copyOf(ordered);
    }
}