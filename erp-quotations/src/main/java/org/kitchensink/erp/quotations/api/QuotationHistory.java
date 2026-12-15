// SPDX-License-Identifier: AGPL-3.0-or-later
// AI-generated educational example. Not production software.
package org.kitchensink.erp.quotations.api;

import java.time.Instant;

/** Append-only revision lifecycle event. */
public record QuotationHistory(int revisionNumber, QuotationStatus status, String note,
                               String changedBy, Instant changedAt) {}
