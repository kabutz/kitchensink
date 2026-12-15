// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.treasury.api;

import java.math.BigDecimal;
import java.util.List;

/**
 * Non-persisting CSV statement preview: balance and parse problems, plus duplicate
 * {@code externalId}s within the CSV or against already-imported entity lines.
 */
public record StatementCsvPreview(boolean balanced, BigDecimal opening, BigDecimal computedClosing,
                                  BigDecimal declaredClosing, BigDecimal lineSum, int lineCount,
                                  List<StatementCsvPreviewLine> lines, List<String> problems) {
    /** Defensively copies line and problem snapshots. */
    public StatementCsvPreview {
        lines = List.copyOf(lines);
        problems = List.copyOf(problems);
    }
}
