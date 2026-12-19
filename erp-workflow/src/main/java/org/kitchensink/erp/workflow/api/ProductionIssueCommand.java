// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * A complete component-issue run for one work order.
 *
 * @param requestKey entity-scoped retry key of 1–12 characters {@code [A-Z0-9][A-Z0-9-]*}, compared after
 *                   trimming and upper-casing; it also forms the Inventory references {@code MFGI-<key>-<n>}
 * @param issueDate business date of every Inventory issue and of the Manufacturing run
 * @param lines requested issues; at most 99 distinct bins and 100 lines per bin
 */
public record ProductionIssueCommand(String requestKey, LocalDate issueDate, List<ProductionIssueLine> lines) {
    /** Requires all parts and copies the lines. */
    public ProductionIssueCommand {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(issueDate, "issueDate");
        lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
    }
}
