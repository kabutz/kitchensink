// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/** Immutable, inclusive MRP planning horizon and caller-supplied snapshots.
 *
 * @param asOf inclusive planning start date
 * @param through inclusive planning end date
 * @param demands dated gross requirements
 * @param supplies usable on-hand and confirmed supply snapshots
 * @param policies one sourcing and lot-sizing policy per referenced SKU
 */
public record MrpPlanRequest(LocalDate asOf, LocalDate through, List<MrpDemand> demands,
                             List<MrpSupply> supplies, List<MrpPolicy> policies) {
    /**
     * Creates a planning request; inputs are defensively copied and never loaded from another module.
     *
     * @param asOf inclusive planning start date
     * @param through inclusive planning end date
     * @param demands dated gross requirements
     * @param supplies usable on-hand and confirmed supply snapshots
     * @param policies one sourcing and lot-sizing policy per referenced SKU
     * @throws IllegalArgumentException if the horizon is reversed
     * @throws NullPointerException if a required value or list is null
     */
    public MrpPlanRequest {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(through, "through");
        Objects.requireNonNull(demands, "demands");
        Objects.requireNonNull(supplies, "supplies");
        Objects.requireNonNull(policies, "policies");
        if (through.isBefore(asOf)) {
            throw new IllegalArgumentException("MRP horizon end must be on or after its start");
        }
        demands = List.copyOf(demands);
        supplies = List.copyOf(supplies);
        policies = List.copyOf(policies);
    }
}