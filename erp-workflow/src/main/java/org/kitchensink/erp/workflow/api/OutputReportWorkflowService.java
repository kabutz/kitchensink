// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.workflow.api;

import java.time.LocalDate;
import org.kitchensink.erp.foundation.api.Actor;
import org.kitchensink.erp.manufacturing.api.OutputReportRequest;

/** Atomically coordinates explicit Manufacturing output allocations, cost evidence and accepted finished output. */
public interface OutputReportWorkflowService {
    /** Records one immutable output report and posts only its good lines to finished-goods Inventory.
     * Explicit material allocations are processed in stable source-line order through Inventory; unallocated input
     * remains WIP, while scrap and rework never enter finished-goods stock. The accepted report, operation-cost marks,
     * optional good-output receipt, durable request link and audit event share one {@code REQUIRED} transaction.
     * Lock order is legal entity, sorted Inventory source lines, then Manufacturing work-order row.
     *
     * An exact request-key retry returns the saved report and receipt mapping without new effects. Reusing the key
     * with changed report content, destination bin or receipt date is rejected. Reports without good output are
     * persisted without an Inventory receipt. This operation does not accept existing receipt links or perform WIP
     * returns; post-receipt compensation is not supported.
     *
     * @param actor administrator authorized for the entity
     * @param entityId owning legal entity
     * @param workOrderId in-progress routed Manufacturing work order
     * @param request complete output quantities, source allocations and cost shares
     * @param destinationBinId active Inventory bin for any good output
     * @param receiptDate physical receipt date, no earlier than the report business date
     * @return durable Manufacturing report and optional finished-output receipt mapping
     * @throws IllegalArgumentException for invalid, foreign, conflicting or unavailable evidence, or changed key reuse
     * @throws IllegalStateException when a participant returns inconsistent evidence
     * @throws SecurityException when the actor cannot post for the entity
     */
    WorkflowOutputReportResult recordOutputReport(Actor actor, long entityId, long workOrderId,
                                                  OutputReportRequest request, long destinationBinId,
                                                  LocalDate receiptDate);
}