// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

/** Deterministic maximum sample size and cumulative accept/reject numbers for one inspection.
 *
 * @param sampleUnits maximum units to inspect
 * @param acceptanceNumber largest accepted defect count at sample completion
 * @param rejectionNumber defect count that rejects a sample immediately
 */
public record InspectionSamplingPolicy(int sampleUnits, int acceptanceNumber, int rejectionNumber) {
    /**
     * Creates a policy with an acceptance number strictly below its rejection number.
     *
     * @param sampleUnits maximum units to inspect
     * @param acceptanceNumber largest accepted defect count at sample completion
     * @param rejectionNumber defect count that rejects a sample immediately
     * @throws IllegalArgumentException if the sample or thresholds are inconsistent
     */
    public InspectionSamplingPolicy {
        if (sampleUnits < 1 || acceptanceNumber < 0 || rejectionNumber <= acceptanceNumber
                || rejectionNumber > sampleUnits) {
            throw new IllegalArgumentException("Inspection sample size and acceptance/rejection numbers are invalid");
        }
    }
}