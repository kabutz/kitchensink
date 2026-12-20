// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.util.Objects;

/**
 * Immutable Workflow evidence authorizing one exact disposition payload for one source line.
 *
 * @param classification positively verified source-line classification at authorization time
 * @param workflowEventId authorized Workflow event identifier
 * @param issueMovementId source Inventory issue movement
 * @param issueLineNumber one-based source line within the movement
 * @param kind exact disposition kind authorized by Workflow
 * @param requestHash canonical hash of the authorized event payload
 */
public record InventoryWipDispositionAuthorization(InventoryWipSourceClassification classification,
                                                    long workflowEventId, long issueMovementId,
                                                    int issueLineNumber, String kind, String requestHash) {
    /** Validates immutable authorization evidence returned by Workflow. */
    public InventoryWipDispositionAuthorization {
        Objects.requireNonNull(classification, "classification");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(requestHash, "requestHash");
        if (classification != InventoryWipSourceClassification.LINKED) {
            throw new IllegalArgumentException("Only a linked WIP source can be authorized.");
        }
        if (workflowEventId < 1 || issueMovementId < 1 || issueLineNumber < 1
                || kind.isBlank() || kind.length() > 40 || requestHash.isBlank() || requestHash.length() > 128) {
            throw new IllegalArgumentException("WIP disposition authorization evidence is invalid.");
        }
    }
}