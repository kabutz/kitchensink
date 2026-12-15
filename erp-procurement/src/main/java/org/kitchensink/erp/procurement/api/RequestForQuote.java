// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.time.LocalDate;
import java.util.List;

/** Competitive sourcing event and its requested SKU snapshots. */
public record RequestForQuote(long id, String reference, long requisitionId, LocalDate closesOn,
                              String status, List<PurchaseRequisitionLine> lines,
                              List<Long> invitedSupplierIds) {
    /** Copies snapshots and invited supplier identifiers defensively. */
    public RequestForQuote {
        lines = List.copyOf(lines);
        invitedSupplierIds = List.copyOf(invitedSupplierIds);
    }
}
