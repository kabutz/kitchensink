// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.procurement.api;

import java.math.BigDecimal;
import java.time.Instant;

/** Persisted comparison result with rationale and selected bid snapshot. */
public record SourcingDecision(long id, long rfqId, long selectedBidId, long supplierId,
                               String supplierName, BigDecimal quotedTotal, String rationale,
                               Instant decidedAt) {}
