// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Verifies defensive copies and validation on public production-run contracts. */
class WorkOrderProductionContractsTest {
    private static final LocalDate DATE = LocalDate.of(2026, 4, 5);
    private static final Instant RECORDED_AT = Instant.parse("2026-04-05T10:00:00Z");

    /** Confirms issue evidence and caller selections are immutable and canonicalized. */
    @Test
    void copiesAndOrdersMovementEvidenceAndSelections() {
        List<ProductionIssueLineSnapshot> issueLines = new ArrayList<>(List.of(
                issueLine(2, "BATCH-B", "2"), issueLine(1, "BATCH-A", "1")));
        ProductionIssueSnapshot issue = new ProductionIssueSnapshot(70, 1, "MFGI-RUN-1", "ISSUE", "WO-30",
                DATE, "POSTED", "Issue evidence", issueLines);
        issueLines.clear();
        assertEquals(List.of(1, 2), issue.lines().stream().map(ProductionIssueLineSnapshot::lineNumber).toList());

        List<ComponentIssueSelection> selections = new ArrayList<>(List.of(
                new ComponentIssueSelection(2, 70, 2), new ComponentIssueSelection(1, 70, 1)));
        ComponentIssueRunRequest request = new ComponentIssueRunRequest("RUN-1", DATE, selections);
        selections.clear();
        assertEquals(List.of(1, 2), request.selections().stream()
                .map(ComponentIssueSelection::issueMovementLineNumber).toList());
        assertThrows(UnsupportedOperationException.class, () -> request.selections().clear());
    }

    /** Confirms key and line-selection bounds needed to form Inventory-safe references. */
    @Test
    void validatesRequestKeyAndUniqueMovementLines() {
        assertEquals("ABCDEFGHIJKL", new ComponentIssueRunRequest("ABCDEFGHIJKL", DATE,
                List.of(new ComponentIssueSelection(1, 70, 1))).requestKey());
        assertThrows(IllegalArgumentException.class, () -> new ComponentIssueRunRequest("ABCDEFGHIJKLM", DATE,
                List.of(new ComponentIssueSelection(1, 70, 1))));
        assertThrows(IllegalArgumentException.class, () -> new ComponentIssueRunRequest("bad key", DATE,
                List.of(new ComponentIssueSelection(1, 70, 1))));
        assertThrows(IllegalArgumentException.class, () -> new ComponentIssueRunRequest("RUN-1", DATE, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new ComponentIssueRunRequest("RUN-1", DATE,
                List.of(new ComponentIssueSelection(1, 70, 1), new ComponentIssueSelection(2, 70, 1))));
        assertThrows(IllegalArgumentException.class, () -> new ComponentIssueSelection(0, 70, 1));
    }

    /** Confirms Inventory movement descriptions remain within the 240-character publication boundary. */
    @Test
    void acceptsMaximumInventoryDescriptionAndRejectsOverlengthEvidence() {
        ProductionIssueSnapshot atLimit = new ProductionIssueSnapshot(70, 1, "MFGI-RUN-1", "ISSUE", "WO-30",
                DATE, "POSTED", "D".repeat(240), List.of(issueLine(1, "BATCH-A", "1")));
        assertEquals(240, atLimit.description().length());
        assertThrows(IllegalArgumentException.class, () -> new ProductionIssueSnapshot(71, 1,
                "MFGI-RUN-2", "ISSUE", "WO-30", DATE, "POSTED", "D".repeat(241),
                List.of(issueLine(1, "BATCH-A", "1"))));
    }

    /** Confirms run records and pages retain ordered immutable snapshots and reject invalid lines. */
    @Test
    void copiesRunLinesAndValidatesRunPageBounds() {
        List<ProductionRunLine> lines = new ArrayList<>(List.of(runLine(2, 2, 70, 2), runLine(1, 1, 70, 1)));
        ProductionRun run = new ProductionRun(90, 1, 30, 1, "RUN-1", DATE, RECORDED_AT, "admin", lines);
        lines.clear();
        assertEquals(List.of(1, 2), run.lines().stream().map(ProductionRunLine::lineNumber).toList());
        assertEquals(List.of(run), new ProductionRunPage(List.of(run), 0, 1, false).entries());
        assertThrows(UnsupportedOperationException.class, () -> run.lines().clear());
        assertThrows(IllegalArgumentException.class, () -> new ProductionRunPage(List.of(), -1, 1, false));
        assertThrows(IllegalArgumentException.class, () -> new ProductionRunPage(List.of(), 0, 101, false));
        assertThrows(IllegalArgumentException.class, () -> new ProductionRun(0, 1, 30, 1, "RUN-1", DATE,
                RECORDED_AT, "admin", List.of(runLine(1, 1, 70, 1))));
        assertThrows(IllegalArgumentException.class, () -> issueLine(1, "BATCH-A", "0"));
        assertThrows(IllegalArgumentException.class, () -> new ProductionIssueLineSnapshot(1, 10, "S".repeat(41),
                "EA", 20L, "BIN-20", null, null, "BATCH-A", null, BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE));
    }

    /** Builds a valid issue-line value for public-contract tests. */
    private static ProductionIssueLineSnapshot issueLine(int lineNumber, String batch, String quantity) {
        return new ProductionIssueLineSnapshot(lineNumber, 10, "COMP-10", "ea", 20L, "BIN-20", null, null,
                batch, null, new BigDecimal(quantity), new BigDecimal("2.50"), new BigDecimal("5.00"));
    }

    /** Builds a valid persisted run-line value for public-contract tests. */
    private static ProductionRunLine runLine(int lineNumber, int materialLine, long movementId, int movementLine) {
        return new ProductionRunLine(lineNumber, materialLine, movementId, movementLine, 10, "COMP-10", "EA",
                20, "BIN-20", "BATCH-A", null, BigDecimal.ONE, new BigDecimal("2.50"), new BigDecimal("2.50"));
    }
}