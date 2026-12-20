// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.inventory.api;

import java.util.Objects;

/**
 * Immutable classification and canonical Workflow provenance for an Inventory issue line.
 *
 * @param classification trusted classification; absence of persisted Inventory provenance is UNKNOWN
 * @param workOrderId linked Manufacturing work order, present only for LINKED
 * @param productionRunId linked production run, present only for LINKED
 * @param materialLineNumber linked frozen material line, present only for LINKED
 * @param workflowEventId Workflow event establishing the link, present only for LINKED
 */
public record InventoryWipSourceResolution(InventoryWipSourceClassification classification,
                                            Long workOrderId, Long productionRunId,
                                            Integer materialLineNumber, Long workflowEventId) {
    /** Validates that link identifiers are complete only for a LINKED classification. */
    public InventoryWipSourceResolution {
        Objects.requireNonNull(classification, "classification");
        boolean hasLinkIdentity = workOrderId != null || productionRunId != null
                || materialLineNumber != null || workflowEventId != null;
        if (classification == InventoryWipSourceClassification.LINKED) {
            if (workOrderId == null || workOrderId < 1 || productionRunId == null || productionRunId < 1
                    || materialLineNumber == null || materialLineNumber < 1
                    || workflowEventId == null || workflowEventId < 1) {
                throw new IllegalArgumentException("A linked WIP source requires complete positive Workflow identifiers.");
            }
        } else if (hasLinkIdentity) {
            throw new IllegalArgumentException("An unlinked or unknown WIP source cannot carry Workflow identifiers.");
        }
    }
}