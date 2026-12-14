// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Independently checks the zero-acceptance boundary for a one-unit census lot. */
class QualityQaSingleUnitCensusBoundaryTest {
    private static final InspectionSamplingPolicy POLICY = new InspectionSamplingPolicy(5, 1, 3);
    private final InspectionSamplingCalculator calculator = new InspectionSamplingCalculator();

    /** A one-unit lot is fully censused with acceptance zero and rejection on its first defect. */
    @Test
    void oneUnitLotTightensAcceptanceToZeroAndRejectsFirstDefect() {
        InspectionFinding partial = evaluate(0, 0);
        InspectionFinding acceptable = evaluate(1, 0);
        InspectionFinding rejected = evaluate(1, 1);

        assertEquals(1, partial.sampleUnits());
        assertEquals(InspectionSampleStatus.IN_PROGRESS, partial.status());
        assertEquals(1, acceptable.sampleUnits());
        assertEquals(InspectionSampleStatus.SAMPLE_ACCEPTABLE, acceptable.status());
        assertEquals(1, rejected.sampleUnits());
        assertEquals(InspectionSampleStatus.SAMPLE_REJECTED, rejected.status());
    }

    private InspectionFinding evaluate(int inspectedUnits, int observedDefects) {
        return calculator.evaluate(new InspectionSampleRequest(24, "QA-LOT-SINGLE", 1,
                inspectedUnits, observedDefects, POLICY));
    }
}