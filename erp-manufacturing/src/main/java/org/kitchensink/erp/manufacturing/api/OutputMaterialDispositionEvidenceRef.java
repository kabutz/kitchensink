// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.manufacturing.api;

import java.math.BigDecimal;
import java.util.Objects;

/** Workflow-generated reference to the Inventory evidence for one output-line material allocation.
 *
 * @param outputLineNumber one-based target line in the parent report request
 * @param workflowEventId stable Workflow event that authorized the allocation
 * @param issueMovementId exact Inventory issue movement
 * @param issueLineNumber one-based Inventory issue line
 * @param baseQuantity exact quantity allocated from the source line
 * @param requestHash canonical hash authorized for this allocation
 */
public record OutputMaterialDispositionEvidenceRef(int outputLineNumber, long workflowEventId,
                                                   long issueMovementId, int issueLineNumber,
                                                   BigDecimal baseQuantity, String requestHash) {
    /** Validates the server-generated evidence reference without accepting a cost amount. */
    public OutputMaterialDispositionEvidenceRef {
        Objects.requireNonNull(baseQuantity, "baseQuantity");
        Objects.requireNonNull(requestHash, "requestHash");
        if (outputLineNumber < 1 || workflowEventId < 1 || issueMovementId < 1 || issueLineNumber < 1
                || baseQuantity.signum() <= 0 || baseQuantity.scale() > 6
                || !requestHash.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Output material evidence reference is invalid");
        }
    }
}