// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quality.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class InspectionSamplingCalculatorTest {
    private final InspectionSamplingCalculator calculator = new InspectionSamplingCalculator();
    private final InspectionSamplingPolicy policy = new InspectionSamplingPolicy(5, 1, 3);

    @Test
    void keepsPartialSampleInProgress() {
        InspectionFinding finding = calculator.evaluate(request(100, "LOT-1", 10, 2, 1, policy));

        assertEquals(5, finding.sampleUnits());
        assertEquals(InspectionSampleStatus.IN_PROGRESS, finding.status());
    }

    @Test
    void acceptsCompletedSampleAtAcceptanceBoundary() {
        InspectionFinding finding = calculator.evaluate(request(100, "LOT-2", 10, 5, 1, policy));

        assertEquals(InspectionSampleStatus.SAMPLE_ACCEPTABLE, finding.status());
    }

    @Test
    void rejectsAsSoonAsRejectionNumberIsReached() {
        InspectionFinding finding = calculator.evaluate(request(100, "LOT-3", 10, 3, 3, policy));

        assertEquals(InspectionSampleStatus.SAMPLE_REJECTED, finding.status());
    }

    @Test
    void rejectsCompletedSampleBetweenAcceptanceAndRejectionNumbers() {
        InspectionFinding finding = calculator.evaluate(request(100, "LOT-4", 10, 5, 2, policy));

        assertEquals(InspectionSampleStatus.SAMPLE_REJECTED, finding.status());
    }

    @Test
    void performsFullCensusAndTightensAcceptanceForSmallLots() {
        InspectionSamplingPolicy largeLotPolicy = new InspectionSamplingPolicy(5, 4, 5);

        InspectionFinding partial = calculator.evaluate(request(100, "LOT-5", 2, 1, 1, largeLotPolicy));
        InspectionFinding complete = calculator.evaluate(request(100, "LOT-5", 2, 2, 2, largeLotPolicy));

        assertEquals(2, partial.sampleUnits());
        assertEquals(InspectionSampleStatus.IN_PROGRESS, partial.status());
        assertEquals(InspectionSampleStatus.SAMPLE_REJECTED, complete.status());
    }

    @Test
    void rejectsInvalidPolicyLotAndObservationCounts() {
        assertThrows(IllegalArgumentException.class, () -> new InspectionSamplingPolicy(0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new InspectionSamplingPolicy(5, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new InspectionSamplingPolicy(5, 2, 2));
        assertThrows(IllegalArgumentException.class, () -> new InspectionSamplingPolicy(5, 1, 6));
        assertThrows(IllegalArgumentException.class, () -> request(0, "LOT-6", 1, 0, 0, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, "LOT-6", 0, 0, 0, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, "LOT-6", 10, 1, 2, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, "LOT-6", 10, 6, 0, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, "LOT-6", 10, 0, 1, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, " ", 10, 0, 0, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, "LOT-6", 10, -1, 0, policy));
        assertThrows(IllegalArgumentException.class, () -> request(100, "LOT-6", 10, 1, -1, policy));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(0, "LOT-6", 5,
                5, 0, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, " ", 5,
                5, 0, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 0,
                1, 0, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                0, 0, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                5, -1, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                5, 6, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                5, 1, -1, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                5, 1, 2, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 1,
                2, 0, 0, InspectionSampleStatus.IN_PROGRESS));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                5, 2, 0, InspectionSampleStatus.SAMPLE_ACCEPTABLE));
        assertThrows(IllegalArgumentException.class, () -> new InspectionFinding(100, "LOT-6", 5,
                5, 0, 0, InspectionSampleStatus.SAMPLE_ACCEPTABLE));
    }

    private InspectionSampleRequest request(long entityId, String lotReference, long lotUnits,
                                            int inspectedUnits, int defects, InspectionSamplingPolicy policy) {
        return new InspectionSampleRequest(entityId, lotReference, lotUnits, inspectedUnits, defects, policy);
    }
}