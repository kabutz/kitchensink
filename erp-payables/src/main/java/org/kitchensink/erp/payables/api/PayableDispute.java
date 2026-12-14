// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.payables.api;

import java.time.Instant;

/** Entity-scoped dispute opened against a supplier invoice. */
public record PayableDispute(long id, long entityId, long invoiceId, String reason,
                             PayableDisputeStatus status, String resolutionNote,
                             String openedBy, Instant openedAt, String resolvedBy,
                             Instant resolvedAt) {}
