// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.reporting.api;

import java.util.Objects;
import org.kitchensink.erp.platform.api.LegalEntity;
import org.kitchensink.erp.risk.api.ObsoleteInventoryAssessment;

/**
 * One entity's inventory-aging report, retaining the exact Risk-owned assessment values.
 *
 * @param entity authorized legal entity and functional currency
 * @param assessment exact assessment returned by Risk for this entity
 */
public record InventoryAgingReport(LegalEntity entity, ObsoleteInventoryAssessment assessment) {
    /** Ensures the entity context matches the source assessment. */
    public InventoryAgingReport {
        Objects.requireNonNull(entity, "entity");
        Objects.requireNonNull(assessment, "assessment");
        if (entity.id() != assessment.entityId()) {
            throw new IllegalArgumentException("The inventory assessment belongs to another entity.");
        }
    }
}