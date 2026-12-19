// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

/** Caller claim linking a frozen work-order material line to one Inventory movement line.
 *
 * @param materialLineNumber stable line in the persisted work-order BOM snapshot
 * @param issueMovementId Inventory movement identifier to verify through {@link ProductionIssueEvidence}
 * @param issueMovementLineNumber Inventory movement line number to verify through {@link ProductionIssueEvidence}
 */
public record ComponentIssueSelection(int materialLineNumber, long issueMovementId,
                                      int issueMovementLineNumber) {
    /** Validates positive references; the production service independently verifies Inventory evidence. */
    public ComponentIssueSelection {
        if (materialLineNumber < 1 || issueMovementId < 1 || issueMovementLineNumber < 1) {
            throw new IllegalArgumentException("Component issue selection identifiers must be positive");
        }
    }
}