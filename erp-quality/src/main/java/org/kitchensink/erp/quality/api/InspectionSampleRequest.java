// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;

/** Cumulative inspection observations tied to an entity-scoped opaque source-lot reference.
 *
 * @param entityId owning legal entity
 * @param sourceLotReference stable opaque lot/receipt/production reference
 * @param lotUnitCount positive lot quantity in discrete sample units
 * @param inspectedUnits cumulative inspected units
 * @param observedDefects cumulative defective units among those inspected
 * @param policy sample size and thresholds
 */
public record InspectionSampleRequest(long entityId, String sourceLotReference, long lotUnitCount,
                                      int inspectedUnits, int observedDefects,
                                      InspectionSamplingPolicy policy) {
    /**
     * Creates a cumulative sample observation; source ownership must be resolved by a future adapter.
     *
     * @param entityId owning legal entity
     * @param sourceLotReference stable opaque lot/receipt/production reference
     * @param lotUnitCount positive lot quantity in discrete sample units
     * @param inspectedUnits cumulative inspected units
     * @param observedDefects cumulative defective units among those inspected
     * @param policy sample size and thresholds
     * @throws IllegalArgumentException if identity, reference, sample size or observation counts are invalid
     * @throws NullPointerException if a required value is null
     */
    public InspectionSampleRequest {
        Objects.requireNonNull(sourceLotReference, "sourceLotReference");
        Objects.requireNonNull(policy, "policy");
        sourceLotReference = sourceLotReference.trim();
        if (entityId < 1 || sourceLotReference.isEmpty() || lotUnitCount < 1
                || inspectedUnits < 0 || observedDefects < 0 || observedDefects > inspectedUnits) {
            throw new IllegalArgumentException("Inspection identity, lot quantity or cumulative counts are invalid");
        }
        if (inspectedUnits > Math.min(lotUnitCount, policy.sampleUnits())) {
            throw new IllegalArgumentException("Inspected units exceed the effective sample size");
        }
    }
}