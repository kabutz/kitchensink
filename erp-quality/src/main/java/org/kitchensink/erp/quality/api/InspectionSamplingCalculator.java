// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import java.util.Objects;

/** Pure, deterministic inspection sample-size and cumulative acceptance calculation. */
public final class InspectionSamplingCalculator {
    /** Creates a stateless inspection sampling calculator. */
    public InspectionSamplingCalculator() {
    }

    /**
     * Evaluates cumulative observations against a deterministic sample policy.
     *
     * <p>Effective sample size is the smaller of lot units and policy sample units. For a smaller full-census
     * lot, the acceptance number is clamped to at most {@code effective sample size - 1}; the rejection
     * threshold is clamped to the effective sample size. Reaching the rejection threshold rejects immediately.
     * Otherwise, incomplete samples remain in progress; a completed sample is acceptable when defects do not
     * exceed its effective acceptance number. These rules are illustrative and are not an industry standard.</p>
     *
     * @param request lot size, cumulative observations and policy
     * @return sample finding only; no quarantine or release effect is performed
     * @throws NullPointerException if the request is null
     */
    public InspectionFinding evaluate(InspectionSampleRequest request) {
        Objects.requireNonNull(request, "request");
        int sampleUnits = (int) Math.min(request.lotUnitCount(), request.policy().sampleUnits());
        int acceptanceNumber = Math.min(request.policy().acceptanceNumber(), sampleUnits - 1);
        int rejectionNumber = Math.min(request.policy().rejectionNumber(), sampleUnits);
        InspectionSampleStatus status;
        if (request.observedDefects() >= rejectionNumber) {
            status = InspectionSampleStatus.SAMPLE_REJECTED;
        } else if (request.inspectedUnits() < sampleUnits) {
            status = InspectionSampleStatus.IN_PROGRESS;
        } else if (request.observedDefects() > acceptanceNumber) {
            status = InspectionSampleStatus.SAMPLE_REJECTED;
        } else {
            status = InspectionSampleStatus.SAMPLE_ACCEPTABLE;
        }
        return new InspectionFinding(request.entityId(), request.sourceLotReference(), request.lotUnitCount(),
                sampleUnits, request.inspectedUnits(), request.observedDefects(), status);
    }
}