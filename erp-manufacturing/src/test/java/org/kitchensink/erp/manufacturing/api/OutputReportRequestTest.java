// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Verifies structural validation and canonical snapshots of accepted-output request values. */
class OutputReportRequestTest {
    @Test
    void operationCostSharesRequirePositiveIdsAndNonNegativeExactCents() {
        assertEquals(new BigDecimal("1.230"), new OutputOperationCostShareRequest(91, new BigDecimal("1.230"))
                .amount());
        assertEquals(BigDecimal.ZERO, new OutputOperationCostShareRequest(91, BigDecimal.ZERO).amount());
        assertThrows(IllegalArgumentException.class,
                () -> new OutputOperationCostShareRequest(0, BigDecimal.ONE));
        assertThrows(IllegalArgumentException.class,
                () -> new OutputOperationCostShareRequest(91, new BigDecimal("-0.01")));
        assertThrows(IllegalArgumentException.class,
                () -> new OutputOperationCostShareRequest(91, new BigDecimal("0.001")));
        assertThrows(NullPointerException.class, () -> new OutputOperationCostShareRequest(91, null));
    }

    @Test
    void lineAndResidualSharesAreSortedAndDistinct() {
        OutputOperationCostShareRequest first = new OutputOperationCostShareRequest(91, new BigDecimal("1.20"));
        OutputOperationCostShareRequest second = new OutputOperationCostShareRequest(92, new BigDecimal("0.80"));
        OutputReportLineRequest line = line(List.of(second, first));
        OutputReportRequest request = new OutputReportRequest("OUTPUT-1", LocalDate.of(2026, 3, 17), List.of(line),
                List.of(92L, 91L), List.of(second, first));

        assertEquals(List.of(first, second), line.operationCostShares());
        assertEquals(List.of(91L, 92L), request.operationAllocationIds());
        assertEquals(List.of(first, second), request.residualWipOperationCostShares());
        assertThrows(IllegalArgumentException.class, () -> line(List.of(first, first)));
        assertThrows(IllegalArgumentException.class, () -> new OutputReportRequest("OUTPUT-2",
                LocalDate.of(2026, 3, 17), List.of(line), List.of(91L), List.of(first, first)));
    }

    @Test
    void trackingIdentityRequiresNormalizedDistinctSerialsAndPreservesTheirOrder() {
        OutputTrackingIdentityRequest identity = new OutputTrackingIdentityRequest(Optional.of("LOT-1"),
                Optional.of(LocalDate.of(2026, 12, 31)), List.of(" SN-2 ", "sn.1"));

        assertEquals(List.of("SN-2", "sn.1"), identity.serialCodes());
        assertThrows(IllegalArgumentException.class,
                () -> new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(), List.of("SN-1", " SN-1 ")));
        assertThrows(IllegalArgumentException.class,
                () -> new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(), List.of("SN/1")));
        assertThrows(NullPointerException.class,
                () -> new OutputTrackingIdentityRequest(null, Optional.empty(), List.of()));
        assertThrows(NullPointerException.class,
                () -> new OutputTrackingIdentityRequest(Optional.empty(), Optional.empty(), null));
    }

    @Test
    void originalConstructorsDefaultToEmptyAcceptedOutputEvidence() {
        OutputReportLineRequest line = new OutputReportLineRequest(52, "EA", BigDecimal.ONE, OutputDisposition.GOOD,
                List.of(), List.of());
        OutputReportRequest request = new OutputReportRequest("OUTPUT-1", LocalDate.of(2026, 3, 17), List.of(line),
                List.of(91L));

        assertEquals(List.of(), line.operationCostShares());
        assertEquals(OutputTrackingIdentityRequest.empty(), line.producedIdentity());
        assertEquals(List.of(), request.residualWipOperationCostShares());
    }

    private OutputReportLineRequest line(List<OutputOperationCostShareRequest> shares) {
        return new OutputReportLineRequest(52, "EA", BigDecimal.ONE, OutputDisposition.GOOD, List.of(), List.of(),
                shares, OutputTrackingIdentityRequest.empty());
    }
}