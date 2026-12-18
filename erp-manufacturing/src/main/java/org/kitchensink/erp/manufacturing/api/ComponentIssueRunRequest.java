// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Complete selection for one immutable, entity-scoped component-issue run.
 *
 * @param requestKey stable 1–12 character uppercase idempotency key
 * @param issueDate Inventory movement business date
 * @param selections selected work-order material and Inventory movement lines
 */
public record ComponentIssueRunRequest(String requestKey, LocalDate issueDate,
                                       List<ComponentIssueSelection> selections) {
    /** Validates the reference-safe key and takes an ordered immutable selection snapshot. */
    public ComponentIssueRunRequest {
        Objects.requireNonNull(requestKey, "requestKey");
        Objects.requireNonNull(issueDate, "issueDate");
        Objects.requireNonNull(selections, "selections");
        selections = List.copyOf(selections).stream().sorted(Comparator
                .comparingInt(ComponentIssueSelection::materialLineNumber)
                .thenComparingLong(ComponentIssueSelection::issueMovementId)
                .thenComparingInt(ComponentIssueSelection::issueMovementLineNumber)).toList();
        if (!requestKey.matches("[A-Z0-9][A-Z0-9-]{0,11}") || selections.isEmpty()) {
            throw new IllegalArgumentException("Component issue run request is invalid");
        }
        Set<String> selectedMovementLines = new HashSet<>();
        for (ComponentIssueSelection selection : selections) {
            String movementLine = selection.issueMovementId() + "-" + selection.issueMovementLineNumber();
            if (!selectedMovementLines.add(movementLine)) {
                throw new IllegalArgumentException("An Inventory movement line can be selected only once per run");
            }
        }
    }
}