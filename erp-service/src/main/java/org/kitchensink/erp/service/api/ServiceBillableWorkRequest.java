// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.service.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Actual completed Service work to capture against an existing authorization. */
public record ServiceBillableWorkRequest(String requestKey, long authorizationId,
                                         String completionEvidenceReference, LocalDate invoiceDate,
                                         List<Line> lines) {
    /** Actual labor quantity or a trace to one posted Service-linked Inventory issue line. */
    public record Line(int lineNumber, int authorizationLineNumber, BigDecimal actualQuantity,
                       Long servicePartConsumptionId, Integer inventoryMovementLineNumber) {
        /** Validates quantity and requires Inventory references to be supplied together. */
        public Line {
            Objects.requireNonNull(actualQuantity, "actualQuantity");
            boolean hasConsumption = servicePartConsumptionId != null;
            boolean hasMovementLine = inventoryMovementLineNumber != null;
            if (lineNumber < 1 || lineNumber > 1000 || authorizationLineNumber < 1
                    || actualQuantity.signum() <= 0 || actualQuantity.precision() > 28
                    || actualQuantity.scale() > 12
                    || (hasConsumption && servicePartConsumptionId < 1)
                    || (hasMovementLine && inventoryMovementLineNumber < 1)
                    || hasConsumption != hasMovementLine) {
                throw invalid();
            }
        }
    }

    /** Copies and orders the work evidence lines. */
    public ServiceBillableWorkRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(completionEvidenceReference, "completionEvidenceReference");
        Objects.requireNonNull(invoiceDate, "invoiceDate");
        Objects.requireNonNull(lines, "lines");
        requestKey = requestKey.strip().toLowerCase(Locale.ROOT);
        completionEvidenceReference = completionEvidenceReference.strip();
        if (!requestKey.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || !UUID.fromString(requestKey).toString().equals(requestKey) || authorizationId < 1
                || completionEvidenceReference.isEmpty() || completionEvidenceReference.length() > 200
                || lines.isEmpty() || lines.size() > 100) {
            throw invalid();
        }
        lines = lines.stream().map(line -> Objects.requireNonNull(line, "line"))
                .sorted(Comparator.comparingInt(Line::lineNumber)).toList();
        Set<Integer> lineNumbers = new HashSet<>();
        Set<String> movementLines = new HashSet<>();
        for (Line line : lines) {
            if (!lineNumbers.add(line.lineNumber()) || (line.servicePartConsumptionId() != null
                    && !movementLines.add(line.servicePartConsumptionId() + ":"
                    + line.inventoryMovementLineNumber()))) {
                throw new IllegalArgumentException("Service work line references must be unique.");
            }
        }
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Service billable-work request is invalid or outside supported bounds.");
    }
}