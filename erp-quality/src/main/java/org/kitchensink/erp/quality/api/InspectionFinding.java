// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;

/** Immutable sample finding; it records a rule result but never changes stock availability.
 *
 * @param entityId owning legal entity
 * @param sourceLotReference opaque source-lot reference
 * @param lotUnitCount discrete lot size
 * @param sampleUnits effective sample size
 * @param inspectedUnits cumulative inspection count
 * @param observedDefects cumulative defective units
 * @param status sample-only evaluation status
 */
public record InspectionFinding(long entityId, String sourceLotReference, long lotUnitCount,
                                int sampleUnits, int inspectedUnits, int observedDefects,
                                InspectionSampleStatus status) {
    /** Creates a valid sample evaluation snapshot. */
    public InspectionFinding {
        Objects.requireNonNull(sourceLotReference, "sourceLotReference");
        Objects.requireNonNull(status, "status");
        sourceLotReference = sourceLotReference.trim();
        if (entityId < 1 || sourceLotReference.isEmpty() || lotUnitCount < 1
                || sampleUnits < 1 || sampleUnits > lotUnitCount
                || inspectedUnits < 0 || inspectedUnits > sampleUnits
                || observedDefects < 0 || observedDefects > inspectedUnits
                || (status == InspectionSampleStatus.SAMPLE_ACCEPTABLE && inspectedUnits != sampleUnits)) {
            throw new IllegalArgumentException("Inspection finding identity, counts or status are invalid");
        }
    }
}