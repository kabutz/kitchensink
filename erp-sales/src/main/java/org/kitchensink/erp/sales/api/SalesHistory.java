// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.sales.api;

import java.time.Instant;

/** Append-only sales-order or return-authorization lifecycle event. */
public record SalesHistory(String documentType, long documentId, String fromStatus, String toStatus,
                           String note, String changedBy, Instant changedAt) {}
