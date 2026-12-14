// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.time.Instant;

/** Entity-owned quote header and its current revision. */
public record Quotation(long id, long entityId, String reference, long accountId,
                        String accountName, int currentRevision, QuotationStatus status,
                        Instant createdAt) {}
