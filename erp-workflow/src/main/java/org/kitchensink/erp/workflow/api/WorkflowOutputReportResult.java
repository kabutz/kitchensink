// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.kitchensink.erp.manufacturing.api.OutputDisposition;
import org.kitchensink.erp.manufacturing.api.OutputReport;

/** Persisted Manufacturing output report and its optional good-output Inventory receipt mapping.
 *
 * @param report accepted immutable Manufacturing report
 * @param finishedOutputPosting Inventory receipt and source-line mapping, absent when the report has no good lines
 */
public record WorkflowOutputReportResult(OutputReport report,
                                         Optional<FinishedOutputPostingResult> finishedOutputPosting) {
    /** Validates that any persisted receipt belongs only to good lines of this report. */
    public WorkflowOutputReportResult {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(finishedOutputPosting, "finishedOutputPosting");
        boolean hasGoodOutput = report.lines().stream()
                .anyMatch(line -> line.disposition() == OutputDisposition.GOOD);
        if (hasGoodOutput != finishedOutputPosting.isPresent()) {
            throw new IllegalArgumentException("A finished-output receipt must exist exactly when good output exists.");
        }
        if (finishedOutputPosting.isPresent()) {
            FinishedOutputPostingResult posting = finishedOutputPosting.orElseThrow();
            if (posting.entityId() != report.entityId() || posting.outputEventId() != report.id()) {
                throw new IllegalArgumentException("Finished-output receipt does not belong to this report.");
            }
            Set<Integer> goodLines = new HashSet<>();
            report.lines().stream().filter(line -> line.disposition() == OutputDisposition.GOOD)
                    .forEach(line -> goodLines.add(line.lineNumber()));
            Set<Integer> postedLines = new HashSet<>();
            posting.lines().forEach(line -> {
                if (!goodLines.contains(line.outputLineNumber())) {
                    throw new IllegalArgumentException("Scrap and rework lines cannot enter finished-goods stock.");
                }
                postedLines.add(line.outputLineNumber());
            });
            if (!postedLines.equals(goodLines)) {
                throw new IllegalArgumentException("Every good output line must map to the Inventory receipt.");
            }
        }
    }
}