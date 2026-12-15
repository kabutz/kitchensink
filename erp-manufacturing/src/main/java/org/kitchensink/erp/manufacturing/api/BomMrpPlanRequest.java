// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Immutable BOM-to-MRP preview inputs supplied by the owning business modules.
 *
 * @param asOf inclusive MRP planning start date
 * @param through inclusive MRP planning end date
 * @param productionRequirements planned finished output and component-required dates
 * @param revisions effective-dated BOM snapshots for the full horizon
 * @param supplies caller-confirmed usable stock and future supply snapshots
 * @param policies one sourcing and lot-sizing policy per referenced component SKU
 */
public record BomMrpPlanRequest(LocalDate asOf, LocalDate through,
                                List<ProductionRequirement> productionRequirements,
                                List<BomRevision> revisions, List<MrpSupply> supplies, List<MrpPolicy> policies) {
    /** Validates the inclusive horizon, unique production references and immutable inputs. */
    public BomMrpPlanRequest {
        Objects.requireNonNull(asOf, "asOf");
        Objects.requireNonNull(through, "through");
        Objects.requireNonNull(productionRequirements, "productionRequirements");
        Objects.requireNonNull(revisions, "revisions");
        Objects.requireNonNull(supplies, "supplies");
        Objects.requireNonNull(policies, "policies");
        if (through.isBefore(asOf)) {
            throw new IllegalArgumentException("MRP horizon end must be on or after its start");
        }
        productionRequirements = List.copyOf(productionRequirements);
        revisions = List.copyOf(revisions);
        supplies = List.copyOf(supplies);
        policies = List.copyOf(policies);
        Set<String> references = new HashSet<>();
        for (ProductionRequirement requirement : productionRequirements) {
            if (requirement.componentsRequiredOn().isBefore(asOf)
                    || requirement.componentsRequiredOn().isAfter(through)
                    || !references.add(requirement.reference())) {
                throw new IllegalArgumentException("Production requirements need unique references within the MRP horizon");
            }
        }
    }
}