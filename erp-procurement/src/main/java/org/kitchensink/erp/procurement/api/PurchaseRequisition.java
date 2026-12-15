// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.LocalDate;
import java.util.List;

/** Requisition header and immutable line snapshots. */
public record PurchaseRequisition(long id, long entityId, String reference, LocalDate requiredBy,
                                  String currency, String status, String decisionNote,
                                  List<PurchaseRequisitionLine> lines) {
    /** Copies line records defensively. */
    public PurchaseRequisition {
        lines = List.copyOf(lines);
    }
}
